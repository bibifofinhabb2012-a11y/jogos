package br.lancador.app;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Atualização automática (versão 1.1, a mesma do Linear Video 2.7, com respostas para a tela nativa em vez da página). O fluxo do GitHub Actions põe em downloads/ do repositório público
 * o APK (lancador.apk) e lancador.json com versionCode, versionName, tamanho, sha256 e novidades.
 *   verificar(): lê o json e responde ouvinte.verificada(json, erro).
 *   baixar(): baixa o APK (ouvinte.progresso(pct)), confere sha256 e assinatura (tem de ser a do app
 *     instalado) e responde ouvinte.baixada(ok, erro). O APK baixado fica guardado para instalar depois.
 *   instalar(): entrega ao PackageInstaller. Na primeira vez o Android pergunta (o app ainda não é quem instalou
 *     a versão atual); depois, no Android 12 ou mais novo, a atualização entra sem perguntar. O app fecha e o
 *     Instalado avisa por notificação; ao abrir, acabouDeAtualizar() diz a versão e as novidades uma vez.
 * Caminho mudável (como no Ânima): o json pode trazer "apk" (endereço https do APK; senão, lancador.apk ao lado
 * do json) e "proximo" (endereço https do json a usar daqui em diante, guardado no celular). Para mudar de lugar,
 * ponha esses campos em lancador/atualizacao.json (o fluxo junta ao json publicado) e deixe o caminho antigo
 * no ar até todos abrirem o app uma vez. Se o caminho novo cair, o app tenta o de fábrica de novo.
 * A assinatura continua conferida: um caminho novo não consegue instalar um app que não seja este.
 */
class Atualizar {
    private static final String BASE = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/";
    private static final String JSON_PADRAO = BASE + "lancador.json";
    static final String ACAO_RESULTADO = "br.lancador.app.ATUALIZACAO";
    /** Para o resultado da instalação chegar à página aberta. */
    static volatile android.app.Activity telaAberta;
    private final android.app.Activity tela;

    /** Respostas para a tela (sempre na linha principal). */
    interface Ouvinte {
        void verificada(JSONObject j, String erro);
        void progresso(int pct);
        void baixada(boolean ok, String erro);
        void resultado(String tipo, String erro);
    }
    static volatile Ouvinte ouvinte;
    private static void naTela(Runnable r) { new android.os.Handler(android.os.Looper.getMainLooper()).post(r); }
    private JSONObject ultima;
    private volatile boolean baixando = false;

    Atualizar(android.app.Activity tela) { this.tela = tela; telaAberta = tela; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("atualizar", Context.MODE_PRIVATE); }
    private String enderecoJson() { return prefs(tela).getString("json", JSON_PADRAO); }
    private static boolean https(String u) { return u != null && u.startsWith("https://") && u.length() < 500; }
    private File arquivoApk() {
        File pasta = new File(tela.getCacheDir(), "atualizacao");
        if (!pasta.exists()) pasta.mkdirs();
        return new File(pasta, "lancador.apk");
    }

    /** Lê o json do caminho guardado; se esse caminho novo falhar, tenta o caminho de fábrica (e volta a usá-lo se der certo). */
    private JSONObject lerJson() throws Exception {
        String u = enderecoJson();
        try {
            return lerJsonDe(u);
        } catch (Exception e) {
            if (u.equals(JSON_PADRAO)) throw e;
            JSONObject j = lerJsonDe(JSON_PADRAO);
            if (!https(j.optString("proximo", ""))) prefs(tela).edit().remove("json").apply();
            return j;
        }
    }
    private JSONObject lerJsonDe(String u) throws Exception {
        JSONObject j = new JSONObject(new String(ler(u + (u.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis(), 200_000), "UTF-8"));
        String prox = j.optString("proximo", "");
        if (https(prox) && !prox.equals(u)) prefs(tela).edit().putString("json", prox).apply();
        j.put("_de", u);
        return j;
    }
    private String enderecoApk(JSONObject j) {
        String a = j.optString("apk", "");
        if (https(a)) return a;
        String u = j.optString("_de", enderecoJson()); // ao lado do json que respondeu
        return u.substring(0, u.lastIndexOf('/') + 1) + "lancador.apk?v=" + j.optInt("versionCode");
    }

    static int versaoInstalada(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { return 0; }
    }

    /** Wi-Fi ou outra rede sem cobrança por dado. */
    boolean redeLivre() {
        try {
            ConnectivityManager cm = (ConnectivityManager) tela.getSystemService(Context.CONNECTIVITY_SERVICE);
            return cm != null && cm.getActiveNetwork() != null && !cm.isActiveNetworkMetered();
        } catch (Exception e) { return false; }
    }

    /** Já instala sem perguntar? (Android 12 ou mais novo e este app foi quem instalou a versão atual) */
    boolean semPerguntar() {
        if (Build.VERSION.SDK_INT < 31) return false;
        try {
            String quem = tela.getPackageManager().getInstallSourceInfo(tela.getPackageName()).getInstallingPackageName();
            return tela.getPackageName().equals(quem);
        } catch (Exception e) { return false; }
    }

    boolean podeInstalar() {
        return Build.VERSION.SDK_INT < 26 || tela.getPackageManager().canRequestPackageInstalls();
    }

    void verificar() {
        new Thread(() -> {
            try {
                JSONObject j = lerJson();
                j.put("instalada", versaoInstalada(tela));
                j.put("redeLivre", redeLivre());
                j.put("semPerguntar", semPerguntar());
                j.put("podeInstalar", podeInstalar());
                // um APK já baixado e conferido desta mesma versão?
                File apk = arquivoApk();
                j.put("baixada", apk.exists() && j.optInt("versionCode") == prefs(tela).getInt("baixada", 0));
                ultima = j;
                naTela(() -> { if (ouvinte != null) ouvinte.verificada(j, ""); });
            } catch (Exception e) {
                String m = msg(e);
                naTela(() -> { if (ouvinte != null) ouvinte.verificada(null, m); });
            }
        }).start();
    }

    void baixar() {
        if (baixando) return;
        baixando = true;
        new Thread(() -> {
            try {
                if (ultima == null) ultima = lerJson();
                int codigo = ultima.optInt("versionCode");
                File apk = arquivoApk();
                if (!(apk.exists() && codigo == prefs(tela).getInt("baixada", 0))) {
                    prefs(tela).edit().remove("baixada").apply();
                    File parcial = new File(apk.getPath() + ".parte");
                    baixarArquivo(enderecoApk(ultima), parcial, ultima.optLong("tamanho", 0));
                    String esperado = ultima.optString("sha256", "");
                    if (!esperado.isEmpty() && !esperado.equalsIgnoreCase(sha256(parcial))) { parcial.delete(); throw new Exception("o arquivo baixado veio diferente do esperado. Tento de novo depois."); }
                    if (!mesmaAssinatura(parcial)) { parcial.delete(); throw new Exception("a atualização não tem a assinatura deste app. Não instalei."); }
                    apk.delete();
                    if (!parcial.renameTo(apk)) throw new Exception("não consegui guardar o arquivo baixado.");
                    prefs(tela).edit().putInt("baixada", codigo).putString("baixadaNome", ultima.optString("versionName"))
                            .putString("novidades", ultima.optString("novidades", "")).apply();
                }
                naTela(() -> { if (ouvinte != null) ouvinte.baixada(true, ""); });
            } catch (Exception e) {
                String m = msg(e);
                naTela(() -> { if (ouvinte != null) ouvinte.baixada(false, m); });
            } finally {
                baixando = false;
            }
        }).start();
    }

    /** Abre o ajuste "Permitir desta fonte" do Android para este app. */
    void pedirPermissao() {
        tela.runOnUiThread(() -> {
            try { tela.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + tela.getPackageName()))); }
            catch (Exception e) { /* nada */ }
        });
    }

    void instalar() {
        if (!podeInstalar()) {
            pedirPermissao();
            naTela(() -> { if (ouvinte != null) ouvinte.resultado("permissao", ""); });
            return;
        }
        new Thread(() -> {
            PackageInstaller.Session s = null;
            try {
                File apk = arquivoApk();
                if (!apk.exists()) throw new Exception("o arquivo da atualização sumiu. Vou baixar de novo.");
                if (!mesmaAssinatura(apk)) { apk.delete(); throw new Exception("a atualização não tem a assinatura deste app. Não instalei."); }
                PackageInstaller pi = tela.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(tela.getPackageName());
                p.setSize(apk.length());
                if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                int id = pi.createSession(p);
                s = pi.openSession(id);
                try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("base.apk", 0, apk.length())) {
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    s.fsync(out);
                }
                prefs(tela).edit().putInt("instalando", prefs(tela).getInt("baixada", 0)).apply();
                Intent i = new Intent(tela, Resultado.class).setAction(ACAO_RESULTADO);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent pend = PendingIntent.getBroadcast(tela, id, i, flags);
                s.commit(pend.getIntentSender());
                s.close();
                s = null;
            } catch (Exception e) {
                if (s != null) try { s.abandon(); } catch (Exception x) { /* nada */ }
                String m = msg(e);
                naTela(() -> { if (ouvinte != null) ouvinte.resultado("erro", m); });
            }
        }).start();
    }

    /** Ao abrir: se a versão que estava sendo instalada é a de agora, avisa a página uma vez e limpa o arquivo. */
    String acabouDeAtualizar() {
        SharedPreferences pr = prefs(tela);
        int esperando = pr.getInt("instalando", 0);
        if (esperando == 0 || versaoInstalada(tela) < esperando) return "";
        String r = "";
        try { r = new JSONObject().put("versao", pr.getString("baixadaNome", "")).put("novidades", pr.getString("novidades", "")).toString(); }
        catch (Exception e) { /* nada */ }
        pr.edit().remove("instalando").remove("baixada").apply();
        arquivoApk().delete();
        return r;
    }

    /** Resposta do PackageInstaller: pedir confirmação na primeira vez, ou contar o erro à página. */
    public static class Resultado extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            android.app.Activity t = telaAberta;
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirmar = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirmar != null) {
                    confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { (t != null ? t : c).startActivity(confirmar); } catch (Exception e) { /* nada */ }
                }
                naTela(() -> { if (ouvinte != null) ouvinte.resultado("perguntar", ""); });
            } else if (st != PackageInstaller.STATUS_SUCCESS) {
                prefs(c).edit().remove("instalando").apply();
                String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                String tipo = st == PackageInstaller.STATUS_FAILURE_ABORTED ? "cancelada" : "erro";
                String mm = m == null ? "" : m;
                naTela(() -> { if (ouvinte != null) ouvinte.resultado(tipo, mm); });
            }
        }
    }

    /** Depois de atualizar o app fecha; a notificação chama de volta. */
    public static class Instalado extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
            try {
                android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null) return;
                if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new android.app.NotificationChannel("atualizacao", "Atualizações", android.app.NotificationManager.IMPORTANCE_DEFAULT));
                String nome = "";
                try { nome = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { /* nada */ }
                Intent abrir = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                PendingIntent pi = PendingIntent.getActivity(c, 0, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                android.app.Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new android.app.Notification.Builder(c, "atualizacao") : new android.app.Notification.Builder(c);
                b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle("Lançador Acessível atualizado")
                        .setContentText("Agora na versão " + nome + ". Toque para abrir.")
                        .setContentIntent(pi).setAutoCancel(true);
                nm.notify(7, b.build());
            } catch (Exception e) { /* sem permissão de notificação: o app avisa ao abrir */ }
        }
    }

    private static String msg(Exception e) {
        String m = e.getMessage();
        if (e instanceof java.net.UnknownHostException) return "sem internet.";
        if (e instanceof java.net.SocketTimeoutException) return "a internet demorou demais.";
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private HttpURLConnection abrir(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache");
        c.setInstanceFollowRedirects(true);
        int r = c.getResponseCode();
        if (r == 404) throw new Exception("ainda não há informação de versão no site.");
        if (r != 200) throw new Exception("o site respondeu " + r + ".");
        return c;
    }

    private byte[] ler(String url, int max) throws Exception {
        HttpURLConnection c = abrir(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) { out.write(b, 0, n); if (out.size() > max) throw new Exception("resposta grande demais."); }
            return out.toByteArray();
        } finally { c.disconnect(); }
    }

    private void baixarArquivo(String url, File destino, long tamanhoEsperado) throws Exception {
        HttpURLConnection c = abrir(url);
        long total = c.getContentLengthLong();
        if (total <= 0) total = tamanhoEsperado;
        long feito = 0;
        int ultimoPct = -1;
        try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(destino)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n);
                feito += n;
                if (total > 0) {
                    int pct = (int) (feito * 100 / total);
                    if (pct / 10 != ultimoPct / 10) { ultimoPct = pct; final int p = pct; naTela(() -> { if (ouvinte != null) ouvinte.progresso(p); }); }
                }
            }
        } finally { c.disconnect(); }
        if (tamanhoEsperado > 0 && feito != tamanhoEsperado) throw new Exception("o download parou no meio. Tento de novo depois.");
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
        }
        StringBuilder s = new StringBuilder();
        for (byte x : md.digest()) s.append(String.format("%02x", x));
        return s.toString();
    }

    @SuppressWarnings("deprecation")
    private boolean mesmaAssinatura(File apk) {
        try {
            PackageManager pm = tela.getPackageManager();
            Signature[] nova, minha;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo a = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
                PackageInfo b = pm.getPackageInfo(tela.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                if (a == null || a.signingInfo == null || !tela.getPackageName().equals(a.packageName)) return false;
                nova = a.signingInfo.getApkContentsSigners();
                minha = b.signingInfo.getApkContentsSigners();
            } else {
                PackageInfo a = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
                PackageInfo b = pm.getPackageInfo(tela.getPackageName(), PackageManager.GET_SIGNATURES);
                if (a == null || !tela.getPackageName().equals(a.packageName)) return false;
                nova = a.signatures;
                minha = b.signatures;
            }
            return nova != null && minha != null && Arrays.equals(nova, minha);
        } catch (Exception e) { return false; }
    }
}

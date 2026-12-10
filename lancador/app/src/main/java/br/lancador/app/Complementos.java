package br.lancador.app;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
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
 * Mais apps (1.9; chamava "Apps que complementam o Lançador" até a 2.0): apps acessíveis da mesma pessoa, os outros apps deste repositório, para baixar, instalar e atualizar
 * daqui, como a atualização do próprio Lançador (Atualizar.java).
 *   - O json de cada um (downloads/<nome>.json: versionCode, versionName, tamanho, sha256, novidades; "apk" e
 *     "proximo" como no Lançador) diz a versão; os apps sem json só baixam e instalam.
 *   - Antes de instalar: sha256 (quando há json), o pacote do APK tem de ser o esperado e, se o app já está
 *     instalado, a assinatura tem de ser a mesma (o Android também confere).
 *   - PackageInstaller: na primeira vez o Android pergunta (Resultado abre a confirmação). Depois, no Android 12
 *     ou mais novo, quem instalou pode atualizar sem pergunta.
 * O Atendente, o Ânima e o Linear Video também se atualizam sozinhos; aqui é um jeito a mais.
 */
final class Complementos {
    private Complementos() {}

    static final String BASE = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/";

    static final class App {
        final String id, nome, pacote, json, apk, descricao;
        App(String id, String nome, String pacote, String json, String apk, String descricao) {
            this.id = id; this.nome = nome; this.pacote = pacote; this.json = json; this.apk = apk; this.descricao = descricao;
        }
    }

    static final App[] APPS = {
            new App("atendente", "Atendente", AtendenteApp.PACOTE, "atendente.json", "atendente.apk",
                    "Atende os seus clientes no WhatsApp sozinho: menu, pedidos, Pix, comprovantes e envios programados, como a carta do dia e a previsão por signo. Tem perfis prontos, como o do Mago. Ligado ao Lançador, eu falo os pedidos novos e você pode pedir falando: pedidos de hoje, pagou o pedido 12, mande a carta do dia."),
            new App("anima", "Ânima", "br.tarotacessivel.app", "tarot-acessivel.json", "tarot-acessivel.apk",
                    "Tarot virtual: tiragens que viram imagem para mandar ao consulente, baralhos próprios por foto e embaralhar sacudindo."),
            new App("linear", "Linear Video", "br.cenafalada.app", "cena-falada.json", "cena-falada.apk",
                    "Gravador e editor de vídeo acessível, com efeitos, textos, música e narração."),
            new App("orfeu", "Orfeu", "br.orfeu.app", "orfeu.json", "orfeu.apk",
                    "Mecanismo de voz: vozes que rodam no celular, inclusive clonadas, para o TalkBack e os outros apps."),
            new App("figurinhas", "Figurinhas Acessíveis", "br.figurinhas.app", "figurinhas.json", "figurinhas.apk",
                    "Cria figurinhas do WhatsApp com descrição para leitor de tela: a IA descreve a foto, o GIF ou o trecho de vídeo, e quem recebe ouve o que tem na figurinha.")
    };

    static App app(String id) {
        for (App a : APPS) if (a.id.equals(id)) return a;
        return null;
    }

    /** Respostas para a tela (sempre na linha principal). */
    interface Ouvinte {
        void verificada(App a, JSONObject j, String erro);
        void progresso(App a, int pct);
        void resultado(App a, String tipo, String texto);
    }
    static volatile Ouvinte ouvinte;
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static void naTela(Runnable r) { h.post(r); }
    private static volatile String baixando = null;
    static boolean baixando(App a) { return a.id.equals(baixando); }

    // ---------------------------------------------------------------- estado

    static PackageInfo instalado(Context c, App a) {
        try { return c.getPackageManager().getPackageInfo(a.pacote, 0); } catch (Exception e) { return null; }
    }
    static long codigoInstalado(Context c, App a) {
        PackageInfo p = instalado(c, a);
        if (p == null) return 0;
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    /** Versão do site guardada (para o resumo sem esperar a internet). */
    static String versaoVista(Context c, App a) { return prefs(c).getString("v_" + a.id, ""); }
    static long codigoVisto(Context c, App a) { return prefs(c).getLong("c_" + a.id, 0); }
    static boolean temNova(Context c, App a) {
        long inst = codigoInstalado(c, a);
        return inst > 0 && codigoVisto(c, a) > inst;
    }

    static String resumo(Context c, App a) {
        PackageInfo p = instalado(c, a);
        if (p == null) return "não instalado";
        String s = "instalado, versão " + p.versionName;
        if (temNova(c, a)) s += ", há a " + versaoVista(c, a);
        return s;
    }

    private static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("complementos", Context.MODE_PRIVATE); }

    private static File arquivo(Context c, App a) {
        File pasta = new File(c.getCacheDir(), "complementos");
        if (!pasta.exists()) pasta.mkdirs();
        return new File(pasta, a.id + ".apk");
    }

    // ---------------------------------------------------------------- procurar, baixar, instalar

    static void verificar(Context c, App a) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                JSONObject j = lerJson(app, a);
                naTela(() -> { if (ouvinte != null) ouvinte.verificada(a, j, ""); });
            } catch (Exception e) {
                String m = msg(e);
                naTela(() -> { if (ouvinte != null) ouvinte.verificada(a, null, m); });
            }
        }).start();
    }

    private static JSONObject lerJson(Context c, App a) throws Exception {
        if (a.json == null) return new JSONObject();
        String u = prefs(c).getString("j_" + a.id, BASE + a.json);
        JSONObject j;
        try { j = new JSONObject(new String(ler(u + "?t=" + System.currentTimeMillis(), 200_000), "UTF-8")); }
        catch (Exception e) {
            if (u.equals(BASE + a.json)) throw e;
            u = BASE + a.json;
            j = new JSONObject(new String(ler(u + "?t=" + System.currentTimeMillis(), 200_000), "UTF-8"));
            prefs(c).edit().remove("j_" + a.id).apply();
        }
        String prox = j.optString("proximo", "");
        if (https(prox) && !prox.equals(u)) prefs(c).edit().putString("j_" + a.id, prox).apply();
        j.put("_de", u);
        prefs(c).edit().putLong("c_" + a.id, j.optLong("versionCode")).putString("v_" + a.id, j.optString("versionName")).apply();
        return j;
    }

    private static boolean https(String u) { return u != null && u.startsWith("https://") && u.length() < 500; }

    private static String enderecoApk(App a, JSONObject j) {
        String x = j.optString("apk", "");
        if (https(x)) return x;
        String de = j.optString("_de", "");
        String pasta = de.isEmpty() ? BASE : de.substring(0, de.lastIndexOf('/') + 1);
        return pasta + a.apk + "?v=" + (j.has("versionCode") ? j.optLong("versionCode") : System.currentTimeMillis() / 3600_000L);
    }

    static boolean podeInstalar(Context c) { return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls(); }

    static void pedirPermissao(Context c) {
        try { Acoes.abrir(c, new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName()))); }
        catch (Exception e) { /* nada */ }
    }

    /** Baixa a versão do site, confere e entrega ao instalador do Android. */
    static void instalar(Context c, App a) {
        if (baixando != null) { naTela(() -> { if (ouvinte != null) ouvinte.resultado(a, "erro", "Já estou baixando outro app. Espere terminar."); }); return; }
        if (!podeInstalar(c)) {
            pedirPermissao(c);
            naTela(() -> { if (ouvinte != null) ouvinte.resultado(a, "permissao", "Permita instalar apps do Lançador e toque de novo."); });
            return;
        }
        Context app = c.getApplicationContext();
        baixando = a.id;
        new Thread(() -> {
            PackageInstaller.Session s = null;
            try {
                JSONObject j = lerJson(app, a);
                File apk = arquivo(app, a);
                File parte = new File(apk.getPath() + ".parte");
                baixarArquivo(a, enderecoApk(a, j), parte, j.optLong("tamanho", 0));
                String esperado = j.optString("sha256", "");
                if (!esperado.isEmpty() && !esperado.equalsIgnoreCase(sha256(parte))) { parte.delete(); throw new Exception("o arquivo baixado veio diferente do esperado. Tente de novo."); }
                String problema = conferir(app, a, parte);
                if (problema != null) { parte.delete(); throw new Exception(problema); }
                apk.delete();
                if (!parte.renameTo(apk)) throw new Exception("não consegui guardar o arquivo baixado.");
                naTela(() -> { if (ouvinte != null) ouvinte.resultado(a, "instalando", "Baixado. Instalando o " + a.nome + "."); });

                PackageInstaller pi = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(a.pacote);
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
                Intent i = new Intent(app, Resultado.class).putExtra("app", a.id);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                s.commit(PendingIntent.getBroadcast(app, 5000 + id % 1000, i, flags).getIntentSender());
                s.close();
                s = null;
            } catch (Exception e) {
                if (s != null) try { s.abandon(); } catch (Exception x) { /* nada */ }
                baixando = null;
                String m = msg(e);
                naTela(() -> { if (ouvinte != null) ouvinte.resultado(a, "erro", "Não instalei o " + a.nome + ": " + m); });
            }
        }).start();
    }

    /** null se o APK serve; senão, o motivo. */
    @SuppressWarnings("deprecation")
    private static String conferir(Context c, App a, File apk) {
        try {
            PackageManager pm = c.getPackageManager();
            int f = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo novo = pm.getPackageArchiveInfo(apk.getPath(), f);
            if (novo == null || !a.pacote.equals(novo.packageName)) return "o arquivo baixado não é o " + a.nome + ".";
            PackageInfo atual = instalado(c, a);
            if (atual == null) return null;
            atual = pm.getPackageInfo(a.pacote, f);
            Signature[] sn, sa;
            if (Build.VERSION.SDK_INT >= 28) {
                if (novo.signingInfo == null || atual.signingInfo == null) return "não consegui conferir a assinatura.";
                sn = novo.signingInfo.getApkContentsSigners();
                sa = atual.signingInfo.getApkContentsSigners();
            } else { sn = novo.signatures; sa = atual.signatures; }
            if (sn == null || sa == null || !Arrays.equals(sn, sa)) return "a versão do site tem outra assinatura que a instalada. Desinstale o " + a.nome + " e instale de novo.";
            long codNovo = Build.VERSION.SDK_INT >= 28 ? novo.getLongVersionCode() : novo.versionCode;
            if (codNovo < codigoInstalado(c, a)) return "a versão do site é mais velha que a instalada.";
            return null;
        } catch (Exception e) { return "não consegui conferir o arquivo."; }
    }

    /** Resposta do instalador do Android. */
    public static class Resultado extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            App a = app(i.getStringExtra("app"));
            if (a == null) return;
            int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirmar = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirmar != null) {
                    confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { c.startActivity(confirmar); } catch (Exception e) { /* nada */ }
                }
                naTela(() -> { if (ouvinte != null) ouvinte.resultado(a, "perguntar", "O Android vai perguntar se pode instalar o " + a.nome + ". Toque em Instalar."); });
                return;
            }
            baixando = null;
            arquivo(c, a).delete();
            String tipo, texto;
            if (st == PackageInstaller.STATUS_SUCCESS) { tipo = "pronto"; texto = a.nome + " instalado."; }
            else if (st == PackageInstaller.STATUS_FAILURE_ABORTED) { tipo = "cancelada"; texto = "Instalação do " + a.nome + " cancelada."; }
            else {
                String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                tipo = "erro";
                texto = "O Android não instalou o " + a.nome + (m == null ? "." : ": " + m);
            }
            Ouvinte o = ouvinte;
            if (o != null) naTela(() -> o.resultado(a, tipo, texto));
            else Fala.falar(c, texto);
        }
    }

    // ---------------------------------------------------------------- rede

    private static String msg(Exception e) {
        if (e instanceof java.net.UnknownHostException) return "sem internet.";
        if (e instanceof java.net.SocketTimeoutException) return "a internet demorou demais.";
        String m = e.getMessage();
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private static HttpURLConnection abrir(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache");
        c.setInstanceFollowRedirects(true);
        int r = c.getResponseCode();
        if (r == 404) throw new Exception("este app ainda não foi publicado.");
        if (r != 200) throw new Exception("o site respondeu " + r + ".");
        return c;
    }

    private static byte[] ler(String url, int max) throws Exception {
        HttpURLConnection c = abrir(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) { out.write(b, 0, n); if (out.size() > max) throw new Exception("resposta grande demais."); }
            return out.toByteArray();
        } finally { c.disconnect(); }
    }

    private static void baixarArquivo(App a, String url, File destino, long esperado) throws Exception {
        HttpURLConnection c = abrir(url);
        long total = c.getContentLengthLong();
        if (total <= 0) total = esperado;
        long feito = 0;
        int ultimo = -1;
        try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(destino)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n);
                feito += n;
                if (total > 0) {
                    int pct = (int) (feito * 100 / total);
                    if (pct / 25 != ultimo / 25) { ultimo = pct; final int p = pct; naTela(() -> { if (ouvinte != null) ouvinte.progresso(a, p); }); }
                }
            }
        } finally { c.disconnect(); }
        if (esperado > 0 && feito != esperado) throw new Exception("o download parou no meio. Tente de novo.");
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
}

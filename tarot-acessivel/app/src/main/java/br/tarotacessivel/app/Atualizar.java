package br.tarotacessivel.app;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Atualizar o app pelo próprio app. O fluxo do GitHub Actions põe em downloads/ do repositório público
 * o APK e um tarot-acessivel.json com versionCode, versionName, tamanho e sha256. Aqui:
 * verificar() lê o json e compara com a versão instalada; baixar() baixa o APK, confere o sha256 e a
 * assinatura (tem de ser a mesma do app instalado) e abre o instalador do Android, que pergunta se quer atualizar.
 * Respostas para a página: window.atualizacaoVerificada(json, erro), window.atualizacaoProgresso(pct),
 * window.atualizacaoBaixada(ok, erro). erro "permissao": falta deixar o Ânima instalar apps (abre o Ajuste).
 */
class Atualizar {
    private static final String BASE = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/";
    private final MainActivity tela;
    private JSONObject ultima;
    private volatile boolean baixando = false;

    Atualizar(MainActivity tela) { this.tela = tela; }

    int versaoInstalada() {
        try {
            PackageInfo p = tela.getPackageManager().getPackageInfo(tela.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { return 0; }
    }

    void verificar() {
        new Thread(() -> {
            try {
                String texto = new String(ler(BASE + "tarot-acessivel.json?t=" + System.currentTimeMillis(), 200_000, false), "UTF-8");
                JSONObject j = new JSONObject(texto);
                j.put("instalada", versaoInstalada());
                ultima = j;
                tela.js("window.atualizacaoVerificada && window.atualizacaoVerificada(" + JSONObject.quote(j.toString()) + ",'')");
            } catch (Exception e) {
                tela.js("window.atualizacaoVerificada && window.atualizacaoVerificada(''," + JSONObject.quote(msg(e)) + ")");
            }
        }).start();
    }

    void baixar() {
        if (baixando) return;
        if (Build.VERSION.SDK_INT >= 26 && !tela.getPackageManager().canRequestPackageInstalls()) {
            // o Android pede uma vez: permitir que o Ânima instale atualizações
            tela.runOnUiThread(() -> {
                try {
                    tela.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + tela.getPackageName())));
                } catch (Exception e) { }
            });
            tela.js("window.atualizacaoBaixada && window.atualizacaoBaixada(false,'permissao')");
            return;
        }
        baixando = true;
        new Thread(() -> {
            try {
                if (ultima == null) {
                    ultima = new JSONObject(new String(ler(BASE + "tarot-acessivel.json?t=" + System.currentTimeMillis(), 200_000, false), "UTF-8"));
                }
                File pasta = new File(tela.getCacheDir(), "atualizacao");
                if (!pasta.exists()) pasta.mkdirs();
                File apk = new File(pasta, "anima.apk");
                baixarArquivo(BASE + "tarot-acessivel.apk?v=" + ultima.optInt("versionCode"), apk, ultima.optLong("tamanho", 0));
                String esperado = ultima.optString("sha256", "");
                if (!esperado.isEmpty() && !esperado.equalsIgnoreCase(sha256(apk))) throw new Exception("o arquivo baixado veio diferente do esperado. Tente de novo.");
                if (!mesmaAssinatura(apk)) throw new Exception("a atualização não tem a assinatura deste app. Não instalei.");
                Uri u = FileProvider.getUriForFile(tela, "br.tarotacessivel.app.arquivos", apk);
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(u, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                tela.js("window.atualizacaoBaixada && window.atualizacaoBaixada(true,'')");
                tela.runOnUiThread(() -> {
                    try { tela.startActivity(i); }
                    catch (Exception e) { tela.js("window.atualizacaoBaixada && window.atualizacaoBaixada(false," + JSONObject.quote(msg(e)) + ")"); }
                });
            } catch (Exception e) {
                tela.js("window.atualizacaoBaixada && window.atualizacaoBaixada(false," + JSONObject.quote(msg(e)) + ")");
            } finally {
                baixando = false;
            }
        }).start();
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

    private byte[] ler(String url, int max, boolean x) throws Exception {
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
                    if (pct / 10 != ultimoPct / 10) { ultimoPct = pct; tela.js("window.atualizacaoProgresso && window.atualizacaoProgresso(" + pct + ")"); }
                }
            }
        } finally { c.disconnect(); }
        if (tamanhoEsperado > 0 && feito != tamanhoEsperado) throw new Exception("o download parou no meio. Tente de novo.");
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new java.io.FileInputStream(f)) {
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

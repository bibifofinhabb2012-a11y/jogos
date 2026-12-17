package br.brinca.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Iterator;

/**
 * Seletores atualizáveis sem recompilar. Os arquivos de leitura dos sites (web/site.json, comum.js, extrair-*.js) também ficam em
 * downloads/brinca-web/ no repositório, com um versao.json (número da versão e SHA-256 de cada arquivo). Ao abrir, o app compara
 * com o que tem e baixa só se a versão de lá for maior que a embutida no app e a já guardada. Se o site mudar o layout, basta
 * eu corrigir o arquivo e publicar: o app se conserta sozinho. Em Ajustes dá para voltar aos arquivos de fábrica.
 */
class Remoto {
    private static final String BASE = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/brinca-web/";

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("remoto", Context.MODE_PRIVATE); }
    private static File dir(Context c) { return new File(c.getFilesDir(), "web"); }

    static int versaoApp(Context c) {
        try { return (int) c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode(); } catch (Exception e) { return 0; }
    }

    /** Versão dos arquivos que vieram dentro do app. */
    static int versaoEmpacotada(Context c) {
        try { return new JSONObject(lerEmpacotado(c, "versao.json")).optInt("v", 0); } catch (Exception e) { return 0; }
    }

    private static String lerEmpacotado(Context c, String nome) throws Exception {
        InputStream in = c.getAssets().open(nome);
        byte[] b = new byte[in.available()]; in.read(b); in.close();
        return new String(b, "UTF-8");
    }

    /** Versão guardada que está valendo (0 se não há, ou se foi guardada por outra versão do app, ou se não passa da embutida). */
    static int versaoGuardada(Context c) {
        SharedPreferences p = prefs(c);
        if (p.getInt("app", 0) != versaoApp(c)) return 0;     // app novo: os arquivos embutidos são mais novos
        int v = p.getInt("v", 0);
        return v > versaoEmpacotada(c) ? v : 0;
    }

    static int versaoEmUso(Context c) { int g = versaoGuardada(c); return g > 0 ? g : versaoEmpacotada(c); }

    /** O arquivo guardado, se houver e valer; senão o que veio no app. */
    static String ler(Context c, String nome) throws Exception {
        if (versaoGuardada(c) > 0) {
            File f = new File(dir(c), nome);
            if (f.isFile()) {
                try (InputStream in = new java.io.FileInputStream(f)) {
                    ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                    return b.toString("UTF-8");
                }
            }
        }
        return lerEmpacotado(c, nome);
    }

    static void limpar(Context c) {
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) f.delete();
        prefs(c).edit().clear().apply();
        Reg.a("seletores: voltou aos de fábrica");
    }

    interface Resultado { void fim(String texto, boolean mudou); }

    /** Procura versão nova dos arquivos. Roda em segundo plano; devolve o resultado na linha de quem chamar (use post). */
    static void atualizar(Context c, Resultado r) {
        final Context ctx = c.getApplicationContext();
        new Thread(() -> {
            try {
                JSONObject m = new JSONObject(new String(baixar(BASE + "versao.json?t=" + System.currentTimeMillis(), 100_000), "UTF-8"));
                int remota = m.optInt("v", 0), uso = versaoEmUso(ctx);
                if (remota <= uso) { Reg.a("seletores: versão " + uso + " em uso, nada novo"); r.fim("Os seletores já estão na versão mais nova (" + uso + ").", false); return; }
                JSONObject arqs = m.getJSONObject("arquivos");
                File tmp = new File(ctx.getFilesDir(), "web.novo");
                if (tmp.exists()) { File[] x = tmp.listFiles(); if (x != null) for (File f : x) f.delete(); }
                tmp.mkdirs();
                for (Iterator<String> it = arqs.keys(); it.hasNext(); ) {
                    String nome = it.next();
                    if (!nome.matches("[a-z0-9][a-z0-9.-]{0,40}\\.(js|json)")) throw new Exception("nome de arquivo inválido: " + nome);
                    byte[] dados = baixar(BASE + nome + "?v=" + remota, 500_000);
                    String sha = sha256(dados);
                    if (!sha.equalsIgnoreCase(arqs.getString(nome))) throw new Exception("o arquivo " + nome + " veio diferente do esperado");
                    try (FileOutputStream o = new FileOutputStream(new File(tmp, nome))) { o.write(dados); }
                }
                File dest = dir(ctx);
                File[] velhos = dest.listFiles(); if (velhos != null) for (File f : velhos) f.delete();
                dest.mkdirs();
                File[] novos = tmp.listFiles();
                if (novos != null) for (File f : novos) if (!f.renameTo(new File(dest, f.getName()))) throw new Exception("não consegui guardar " + f.getName());
                tmp.delete();
                prefs(ctx).edit().putInt("v", remota).putInt("app", versaoApp(ctx)).apply();
                Reg.a("seletores: atualizados da versão " + uso + " para " + remota);
                r.fim("Seletores atualizados para a versão " + remota + ".", true);
            } catch (Exception e) {
                Reg.a("seletores: não atualizou: " + e);
                r.fim("Não consegui atualizar os seletores. " + (e.getMessage() == null ? e : e.getMessage()), false);
            }
        }, "remoto").start();
    }

    private static byte[] baixar(String url, int max) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", Hls.UA);
        if (c.getResponseCode() != 200) { int cod = c.getResponseCode(); c.disconnect(); throw new Exception("o servidor respondeu " + cod); }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > max) throw new Exception("arquivo grande demais"); }
            return b.toByteArray();
        } finally { c.disconnect(); }
    }

    private static String sha256(byte[] d) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(d)) s.append(String.format("%02x", b));
        return s.toString();
    }
}

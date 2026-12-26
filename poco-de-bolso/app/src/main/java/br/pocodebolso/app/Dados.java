package br.pocodebolso.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** O que o app guarda: ajustes, listas (favoritos, rotinas, desfazer) e relatórios. Tudo fica no aparelho. */
final class Dados {
    private Dados() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("bolso", Context.MODE_PRIVATE); }

    static JSONArray lista(Context c, String nome) {
        try { return new JSONArray(prefs(c).getString("l_" + nome, "[]")); } catch (Exception e) { return new JSONArray(); }
    }
    static void guardar(Context c, String nome, JSONArray l) { prefs(c).edit().putString("l_" + nome, l.toString()).apply(); }

    /** Põe no começo da lista e corta o que passar do limite. */
    static synchronized void juntar(Context c, String nome, Object item, int max) {
        JSONArray v = lista(c, nome), n = new JSONArray();
        n.put(item);
        for (int i = 0; i < v.length() && n.length() < max; i++) n.put(v.opt(i));
        guardar(c, nome, n);
    }
    static synchronized void tirar(Context c, String nome, int i) {
        JSONArray l = lista(c, nome);
        l.remove(i);
        guardar(c, nome, l);
    }
    static List<JSONObject> objetos(Context c, String nome) {
        List<JSONObject> r = new ArrayList<>();
        JSONArray l = lista(c, nome);
        for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null) r.add(l.optJSONObject(i));
        return r;
    }
    static JSONObject obj(Object... p) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i + 1 < p.length; i += 2) o.put((String) p[i], p[i + 1]); } catch (Exception e) { /* chaves fixas */ }
        return o;
    }

    static String agora() { return data(System.currentTimeMillis()); }
    static String data(long t) { return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT).format(new Date(t)); }

    static void anotarDesfazer(Context c, String descricao, String comando) { juntar(c, "desfazer", obj("quando", agora(), "descricao", descricao, "comando", comando), 100); }
    static void historico(Context c, String texto) { juntar(c, "historico", obj("quando", agora(), "texto", texto), 200); }

    // ---------------------------------------------------------------- relatórios

    static final class Relatorio {
        File f; String id, titulo; long quando;
        String texto() { return ler(f); }
    }
    static File pastaRelatorios(Context c) { File p = new File(c.getFilesDir(), "relatorios"); p.mkdirs(); return p; }

    static Relatorio gravar(Context c, String titulo, String texto) {
        String id = Long.toString(System.currentTimeMillis(), 36);
        File f = new File(pastaRelatorios(c), id + ".txt");
        for (int n = 2; f.exists(); n++) f = new File(pastaRelatorios(c), id + "-" + n + ".txt");
        escrever(f, titulo.replace('\n', ' ') + "\n" + texto);
        List<Relatorio> todos = relatorios(c);
        for (int i = 60; i < todos.size(); i++) todos.get(i).f.delete(); // guarda os 60 mais novos
        return abrir(f);
    }
    private static Relatorio abrir(File f) {
        Relatorio r = new Relatorio();
        r.f = f; r.id = f.getName().replace(".txt", ""); r.quando = f.lastModified();
        try (java.io.BufferedReader b = new java.io.BufferedReader(new java.io.InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) { r.titulo = b.readLine(); } catch (Exception e) { r.titulo = null; }
        if (r.titulo == null || r.titulo.isEmpty()) r.titulo = "Relatório";
        return r;
    }
    static List<Relatorio> relatorios(Context c) {
        List<Relatorio> r = new ArrayList<>();
        File[] l = pastaRelatorios(c).listFiles();
        if (l == null) return r;
        Arrays.sort(l, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : l) r.add(abrir(f));
        return r;
    }

    static String ler(File f) {
        try (InputStream in = new FileInputStream(f)) { return new String(tudo(in, 8_000_000), StandardCharsets.UTF_8); } catch (Exception e) { return ""; }
    }
    static byte[] tudo(InputStream in, int max) throws java.io.IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[16384]; int n;
        while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new java.io.IOException("resposta grande demais"); }
        return o.toByteArray();
    }
    static void escrever(File f, String t) {
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(t.getBytes(StandardCharsets.UTF_8)); } catch (Exception e) { /* sem espaço: quem chama confere */ }
    }

    static String motivo(Throwable e) {
        if (e instanceof java.net.UnknownHostException) return "sem internet";
        if (e instanceof java.net.SocketTimeoutException) return "a internet demorou demais";
        String m = e.getMessage();
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }
}

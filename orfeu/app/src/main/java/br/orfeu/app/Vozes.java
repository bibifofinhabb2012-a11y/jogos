package br.orfeu.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * As vozes da pessoa: cada uma é um motor baixado, uma voz dele (ou uma amostra clonada) e os ajustes.
 * Guardadas em files/vozes.json. A voz padrão é a que o TalkBack usa.
 */
final class Vozes {
    private Vozes() {}

    static File arquivo(Context c) { return new File(c.getFilesDir(), "vozes.json"); }

    static synchronized JSONArray lista(Context c) {
        try {
            File f = arquivo(c);
            if (!f.exists()) return new JSONArray();
            return new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) { return new JSONArray(); }
    }

    static synchronized void salvar(Context c, JSONArray l) {
        try {
            File tmp = new File(c.getFilesDir(), "vozes.json.tmp");
            Files.write(tmp.toPath(), l.toString(1).getBytes(StandardCharsets.UTF_8));
            if (!tmp.renameTo(arquivo(c))) Files.write(arquivo(c).toPath(), l.toString(1).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { /* nada */ }
        OrfeuTts.vozesMudaram();
    }

    static JSONObject achar(Context c, String id) {
        JSONArray l = lista(c);
        for (int i = 0; i < l.length(); i++) { JSONObject v = l.optJSONObject(i); if (v != null && id.equals(v.optString("id"))) return v; }
        return null;
    }

    static String padrao(Context c) {
        String p = c.getSharedPreferences("orfeu", 0).getString("padrao", "");
        if (!p.isEmpty() && achar(c, p) != null) return p;
        JSONArray l = lista(c);
        // a primeira voz em português
        for (int i = 0; i < l.length(); i++) {
            JSONObject v = l.optJSONObject(i);
            Catalogo.Modelo m = v == null ? null : Catalogo.achar(v.optString("modelo"));
            if (m != null && m.lingua.startsWith("pt") && Modelos.baixado(c, m)) return v.optString("id");
        }
        return l.length() > 0 ? l.optJSONObject(0).optString("id") : "";
    }

    static void definirPadrao(Context c, String id) { c.getSharedPreferences("orfeu", 0).edit().putString("padrao", id).apply(); OrfeuTts.vozesMudaram(); }

    /** Cria (ou atualiza, se o id já existe) uma voz. */
    static synchronized void por(Context c, JSONObject v) {
        JSONArray l = lista(c), n = new JSONArray();
        boolean trocou = false;
        for (int i = 0; i < l.length(); i++) {
            JSONObject x = l.optJSONObject(i);
            if (x != null && x.optString("id").equals(v.optString("id"))) { n.put(v); trocou = true; } else if (x != null) n.put(x);
        }
        if (!trocou) n.put(v);
        salvar(c, n);
    }

    static synchronized void apagar(Context c, String id) {
        JSONArray l = lista(c), n = new JSONArray();
        for (int i = 0; i < l.length(); i++) {
            JSONObject x = l.optJSONObject(i);
            if (x == null) continue;
            if (x.optString("id").equals(id)) {
                String amostra = x.optString("amostra", "");
                if (!amostra.isEmpty()) new File(amostra).delete();
            } else n.put(x);
        }
        salvar(c, n);
    }

    static String novoId() { return "v" + Long.toString(System.currentTimeMillis(), 36); }

    /** Ao baixar um modelo, cria uma voz para cada voz pronta dele (se ainda não existe). */
    static void criarProntas(Context c, Catalogo.Modelo m) {
        JSONArray l = lista(c);
        for (String[] vz : m.vozes) {
            boolean tem = false;
            for (int i = 0; i < l.length(); i++) {
                JSONObject x = l.optJSONObject(i);
                if (x != null && m.id.equals(x.optString("modelo")) && vz[1].equals(x.optString("falante")) && x.optString("amostra", "").isEmpty()) tem = true;
            }
            if (tem) continue;
            try {
                JSONObject v = new JSONObject();
                v.put("id", "p-" + m.id + "-" + vz[1]);
                v.put("nome", vz[0]);
                v.put("modelo", m.id);
                v.put("falante", vz[1]);
                v.put("ajustes", new JSONObject());
                por(c, v);
            } catch (Exception e) { /* nada */ }
        }
    }

    /** Ajustes guardados na voz (o que faltar fica no neutro). */
    static Efeitos.Ajustes ajustes(JSONObject v) {
        Efeitos.Ajustes a = new Efeitos.Ajustes();
        JSONObject j = v == null ? null : v.optJSONObject("ajustes");
        if (j == null) return a;
        a.velocidade = (float) j.optDouble("velocidade", 1);
        a.tom = (float) j.optDouble("tom", 0);
        a.cabeca = (float) j.optDouble("cabeca", 0);
        a.variacao = (float) j.optDouble("variacao", 100);
        a.respiracao = (float) j.optDouble("respiracao", 0);
        a.aspereza = (float) j.optDouble("aspereza", 0);
        a.volume = (float) j.optDouble("volume", 100);
        a.pausas = (float) j.optDouble("pausas", 100);
        return a;
    }

    static List<JSONObject> comoLista(Context c) {
        List<JSONObject> r = new ArrayList<>();
        JSONArray l = lista(c);
        for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null) r.add(l.optJSONObject(i));
        return r;
    }
}

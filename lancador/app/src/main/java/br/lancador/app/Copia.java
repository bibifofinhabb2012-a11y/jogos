package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Cópia de segurança (1.3): telas, pastas, doca e ajustes num arquivo .json que a pessoa guarda onde quiser
 * (Drive, Downloads...). As chaves da IA ficam de fora: são segredo e não devem ir parar num arquivo.
 * Restaurar troca tudo pelo que está na cópia (apps que não existem neste celular são ignorados).
 */
class Copia {
    /** Preferências que entram na cópia, e as chaves que nunca entram. */
    private static final String[] PREFS = {"ajustes", "visual", "widgets", "ia", "atendimento", "braille"};
    private static final Set<String> SEGREDOS = new HashSet<>(java.util.Arrays.asList("chave", "chave_groq"));

    static String nomeSugerido() {
        return "lancador-copia-" + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(new java.util.Date()) + ".json";
    }

    static void salvar(Activity a, Uri u, String telasJson) {
        try {
            JSONObject o = new JSONObject();
            o.put("lancador", 1);
            o.put("criada", System.currentTimeMillis());
            o.put("telas", new JSONObject(telasJson));
            JSONObject ps = new JSONObject();
            for (String nome : PREFS) ps.put(nome, prefsJson(a.getSharedPreferences(nome, Context.MODE_PRIVATE)));
            o.put("prefs", ps);
            try (OutputStream out = a.getContentResolver().openOutputStream(u, "wt")) {
                if (out == null) throw new Exception("não abriu");
                out.write(o.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            avisar(a, "Cópia guardada. As chaves da IA ficaram de fora, por segurança.");
        } catch (Exception e) { avisar(a, "Não consegui guardar a cópia: " + e.getMessage()); }
    }

    static void abrir(Activity a, Uri u) {
        JSONObject o;
        try (InputStream in = a.getContentResolver().openInputStream(u)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > 8 << 20) throw new Exception("arquivo grande demais"); }
            o = new JSONObject(b.toString("UTF-8"));
            if (o.optInt("lancador") != 1 || o.optJSONObject("telas") == null) throw new Exception("este arquivo não é uma cópia do Lançador");
        } catch (Exception e) { avisar(a, "Não consegui ler a cópia: " + e.getMessage()); return; }
        int telas = o.optJSONObject("telas").optJSONArray("telas") == null ? 0 : o.optJSONObject("telas").optJSONArray("telas").length();
        String quando = o.optLong("criada") > 0 ? " de " + android.text.format.DateUtils.formatDateTime(a, o.optLong("criada"), android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_YEAR) : "";
        new AlertDialog.Builder(a).setTitle("Restaurar a cópia" + quando + "?")
                .setMessage("Tem " + telas + (telas == 1 ? " tela." : " telas.") + " As telas, a doca e os ajustes de agora serão trocados pelos da cópia.")
                .setPositiveButton("Restaurar", (x, k) -> {
                    try {
                        File f = new File(a.getFilesDir(), "telas.json");
                        try (FileOutputStream out = new FileOutputStream(f)) { out.write(o.getJSONObject("telas").toString().getBytes(StandardCharsets.UTF_8)); }
                        JSONObject ps = o.optJSONObject("prefs");
                        if (ps != null) for (String nome : PREFS) {
                            JSONObject p = ps.optJSONObject(nome);
                            if (p != null) restaurarPrefs(a.getSharedPreferences(nome, Context.MODE_PRIVATE), p);
                        }
                        a.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putBoolean("restaurou", true).commit();
                        a.recreate();
                    } catch (Exception e) { avisar(a, "Não consegui restaurar: " + e.getMessage()); }
                }).setNegativeButton("Cancelar", null).show();
    }

    private static JSONObject prefsJson(SharedPreferences p) throws Exception {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            if (SEGREDOS.contains(e.getKey())) continue;
            Object v = e.getValue();
            JSONObject x = new JSONObject();
            if (v instanceof Boolean) x.put("t", "b").put("v", v);
            else if (v instanceof Integer) x.put("t", "i").put("v", v);
            else if (v instanceof Long) x.put("t", "l").put("v", v);
            else if (v instanceof Float) x.put("t", "f").put("v", (double) (Float) v);
            else if (v instanceof String) x.put("t", "s").put("v", v);
            else if (v instanceof Set) { JSONArray a = new JSONArray(); for (Object s : (Set<?>) v) a.put(String.valueOf(s)); x.put("t", "S").put("v", a); }
            else continue;
            o.put(e.getKey(), x);
        }
        return o;
    }

    private static void restaurarPrefs(SharedPreferences p, JSONObject o) {
        SharedPreferences.Editor ed = p.edit();
        // as chaves da IA de agora continuam; o resto vem da cópia
        for (String k : p.getAll().keySet()) if (!SEGREDOS.contains(k)) ed.remove(k);
        java.util.Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (SEGREDOS.contains(k)) continue;
            JSONObject x = o.optJSONObject(k);
            if (x == null) continue;
            switch (x.optString("t")) {
                case "b": ed.putBoolean(k, x.optBoolean("v")); break;
                case "i": ed.putInt(k, x.optInt("v")); break;
                case "l": ed.putLong(k, x.optLong("v")); break;
                case "f": ed.putFloat(k, (float) x.optDouble("v")); break;
                case "s": ed.putString(k, x.optString("v")); break;
                case "S": {
                    Set<String> s = new HashSet<>();
                    JSONArray a = x.optJSONArray("v");
                    if (a != null) for (int i = 0; i < a.length(); i++) s.add(a.optString(i));
                    ed.putStringSet(k, s);
                    break;
                }
            }
        }
        ed.commit();
    }

    private static void avisar(Activity a, String m) {
        new AlertDialog.Builder(a).setMessage(m).setPositiveButton("Fechar", null).show();
    }
}

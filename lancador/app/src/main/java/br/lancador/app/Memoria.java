package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Memória pessoal (1.5): o que a pessoa pede para guardar ("lembra que a chave reserva está na gaveta azul").
 * Vai junto com cada pedido ao Falar com a assistente, que responde "onde está a chave reserva?". Só no celular
 * (e no pedido à IA, como o resto da conversa).
 */
final class Memoria {
    private Memoria() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("memoria", Context.MODE_PRIVATE); }

    static List<JSONObject> lista(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(prefs(c).getString("lista", "[]")); for (int k = 0; k < a.length(); k++) l.add(a.getJSONObject(k)); } catch (Exception e) { /* nada */ }
        return l;
    }

    private static void salvar(Context c, List<JSONObject> l) {
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        prefs(c).edit().putString("lista", a.toString()).apply();
    }

    static synchronized void guardar(Context c, String texto) {
        if (texto == null || texto.trim().isEmpty()) return;
        List<JSONObject> l = lista(c);
        try { l.add(0, new JSONObject().put("texto", texto.trim()).put("quando", System.currentTimeMillis())); } catch (Exception e) { return; }
        while (l.size() > 200) l.remove(l.size() - 1);
        salvar(c, l);
    }

    /** Tira o item mais parecido com o texto. */
    static synchronized boolean esquecer(Context c, String texto) {
        String alvo = Acoes.simples(texto);
        List<JSONObject> l = lista(c);
        for (int k = 0; k < l.size(); k++) {
            String t = Acoes.simples(l.get(k).optString("texto"));
            if (!alvo.isEmpty() && (t.contains(alvo) || alvo.contains(t))) { l.remove(k); salvar(c, l); return true; }
        }
        return false;
    }

    static synchronized void apagar(Context c, int k) { List<JSONObject> l = lista(c); if (k >= 0 && k < l.size()) { l.remove(k); salvar(c, l); } }

    static String paraIA(Context c) {
        StringBuilder s = new StringBuilder();
        for (JSONObject o : lista(c)) {
            s.append("- ").append(android.text.format.DateFormat.format("dd/MM/yyyy", o.optLong("quando"))).append(": ").append(o.optString("texto")).append('\n');
            if (s.length() > 6000) break;
        }
        return s.toString();
    }
}

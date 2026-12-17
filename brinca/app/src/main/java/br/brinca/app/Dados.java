package br.brinca.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Tudo guardado só no aparelho: ajustes, buscas recentes e favoritos. Nada sai daqui. */
class Dados {
    static SharedPreferences p(Context c) { return c.getSharedPreferences("brinca", Context.MODE_PRIVATE); }

    static final String[] NOMES_LETRA = {"Pequena", "Normal", "Grande", "Muito grande"};
    static final float[] ESCALAS = {0.88f, 1f, 1.2f, 1.45f};
    static int letra(Context c) { return Math.max(0, Math.min(3, p(c).getInt("letra", 1))); }
    static boolean idadeOk(Context c) { return p(c).getBoolean("idade", false); }
    static boolean soAudio(Context c) { return p(c).getBoolean("soAudio", true); }
    static boolean proximoAuto(Context c) { return p(c).getBoolean("proximoAuto", true); }
    static boolean guardarBuscas(Context c) { return p(c).getBoolean("guardarBuscas", true); }
    static boolean chacoalhar(Context c) { return p(c).getBoolean("chacoalhar", true); }
    static boolean sairAoSilenciar(Context c) { return p(c).getBoolean("sairAoSilenciar", true); }
    static boolean notifNeutra(Context c) { return p(c).getBoolean("notifNeutra", true); }
    static boolean avisoAlto(Context c) { return p(c).getBoolean("avisoAlto", true); }
    static boolean gestos(Context c) { return p(c).getBoolean("gestos", true); }
    static boolean bloquear(Context c) { return p(c).getBoolean("bloquear", true); }
    static String site(Context c) { return p(c).getString("site", "ph"); }
    static void usarSite(Context c, String id) { p(c).edit().putString("site", id).apply(); }

    static List<String> historico(Context c) {
        List<String> r = new ArrayList<>();
        try { JSONArray a = new JSONArray(p(c).getString("historico", "[]")); for (int i = 0; i < a.length(); i++) r.add(a.getString(i)); }
        catch (Exception e) { /* vazio */ }
        return r;
    }
    static void lembrarBusca(Context c, String t) {
        if (!guardarBuscas(c)) return;
        List<String> h = historico(c);
        h.remove(t); h.add(0, t);
        while (h.size() > 8) h.remove(h.size() - 1);
        p(c).edit().putString("historico", new JSONArray(h).toString()).apply();
    }
    static void limparBuscas(Context c) { p(c).edit().remove("historico").apply(); }

    static List<Item> favoritos(Context c) {
        List<Item> r = new ArrayList<>();
        try { JSONArray a = new JSONArray(p(c).getString("favoritos", "[]")); for (int i = 0; i < a.length(); i++) r.add(Item.de(a.getJSONObject(i))); }
        catch (Exception e) { /* vazio */ }
        return r;
    }
    static boolean ehFavorito(Context c, Item it) { for (Item f : favoritos(c)) if (f.k.equals(it.k)) return true; return false; }
    /** Devolve true se virou favorito, false se saiu. */
    static boolean alternarFavorito(Context c, Item it) {
        List<Item> f = favoritos(c);
        boolean tinha = false;
        for (int i = f.size() - 1; i >= 0; i--) if (f.get(i).k.equals(it.k)) { f.remove(i); tinha = true; }
        if (!tinha) f.add(0, it);
        JSONArray a = new JSONArray();
        for (Item x : f) a.put(x.json());
        p(c).edit().putString("favoritos", a.toString()).apply();
        return !tinha;
    }
}

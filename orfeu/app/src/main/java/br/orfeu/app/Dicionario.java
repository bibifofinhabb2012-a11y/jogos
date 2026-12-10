package br.orfeu.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dicionário de pronúncia: a pessoa ensina como falar uma palavra, sigla ou emoji.
 * Guardado nas preferências "orfeu", chave "dicionario": [{"de":"WhatsApp","para":"uótsap"}].
 */
final class Dicionario {
    private Dicionario() {}

    static JSONArray lista(Context c) {
        try { return new JSONArray(c.getSharedPreferences("orfeu", 0).getString("dicionario", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static void salvar(Context c, JSONArray l) { c.getSharedPreferences("orfeu", 0).edit().putString("dicionario", l.toString()).apply(); }

    static String aplicar(Context c, String t) {
        JSONArray l = lista(c);
        for (int i = 0; i < l.length(); i++) {
            JSONObject e = l.optJSONObject(i);
            if (e == null) continue;
            String de = e.optString("de"), para = e.optString("para");
            if (de.isEmpty()) continue;
            boolean palavra = Character.isLetterOrDigit(de.charAt(0)) && Character.isLetterOrDigit(de.charAt(de.length() - 1));
            Pattern p = Pattern.compile((palavra ? "(?<![\\p{L}\\p{N}])" : "") + Pattern.quote(de) + (palavra ? "(?![\\p{L}\\p{N}])" : ""),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            t = p.matcher(t).replaceAll(Matcher.quoteReplacement(" " + para + " "));
        }
        return t;
    }
}

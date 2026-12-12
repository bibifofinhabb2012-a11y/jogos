package br.dobi.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes guardados do Dobi. */
final class Config {
    private Config() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("dobi", Context.MODE_PRIVATE);
    }

    /** A "chave" de testar sem internet: liga o modo de demonstração (NucleoDemo). */
    static boolean demo(Context c) { return p(c).getBoolean("demo", false); }
    static void demo(Context c, boolean v) { p(c).edit().putBoolean("demo", v).apply(); }

    /** Qual mensageiro a pessoa escolheu: "telegram" (padrão) ou "whatsapp". */
    static String rede(Context c) { return p(c).getString("rede", "telegram"); }
    static void rede(Context c, String v) { p(c).edit().putString("rede", v).apply(); }

    /** Chaves do Telegram (my.telegram.org). NUNCA no repositório: a pessoa cola uma vez e ficam só aqui. */
    static int apiId(Context c) { return p(c).getInt("api_id", 0); }
    static String apiHash(Context c) { return p(c).getString("api_hash", ""); }
    static void chavesTelegram(Context c, int id, String hash) {
        p(c).edit().putInt("api_id", id).putString("api_hash", hash).apply();
    }
    static boolean temChavesTelegram(Context c) { return apiId(c) != 0 && !apiHash(c).isEmpty(); }
}

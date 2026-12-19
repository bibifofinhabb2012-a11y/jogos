package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Apps de banco e de pagamento. Nesses apps o Lançador desliga o Ajudante de verdade (o serviço de acessibilidade),
 * porque o antifraude dos bancos (Nubank, Itaú, Caixa e outros) recusa o acesso quando vê um serviço de
 * acessibilidade de terceiros com poder de ler a tela e tocar — que é exatamente como os golpes de banco agem.
 * Enquanto o banco está aberto, o serviço fica realmente desligado: o celular está limpo de verdade, não disfarçado.
 * O TalkBack continua lendo (os bancos liberam o TalkBack), então a pessoa cega não perde a leitura do banco; perde
 * só as funções extras do Ajudante ali dentro, que é justamente o que o banco não quer ver. Ao sair do banco, o
 * Ajudante volta sozinho pelo Shizuku (o único que consegue religar um serviço de acessibilidade no Android 13+).
 *
 * Isto NÃO é evasão: não escondemos o serviço nem enganamos o banco. Desligamos de fato o que é intrusivo enquanto
 * o banco roda, e religamos depois, com a pessoa sabendo (o ajuste é dela e vem explicado).
 */
class Banco {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("banco", Context.MODE_PRIVATE); }

    /** Bancos e carteiras conhecidos no Brasil. A pessoa pode tirar qualquer um e acrescentar outros apps. */
    static final String[] SEMENTE = {
            "com.nu.production",               // Nubank
            "com.nubank",                      // Nubank (variação)
            "com.itau", "com.itau.empresas",   // Itaú
            "com.bradesco",                    // Bradesco
            "br.com.bb.android",               // Banco do Brasil
            "br.com.gabba.Caixa",              // Caixa
            "br.gov.caixa.tem",                // Caixa Tem
            "com.santander.app",               // Santander
            "br.com.intermedium",              // Inter
            "com.c6bank.app",                  // C6
            "com.original.bank",               // Original
            "br.com.banco.next",               // Next
            "com.neon.app",                    // Neon
            "com.willbank",                    // Will Bank
            "com.picpay",                      // PicPay
            "com.mercadopago.wallet",          // Mercado Pago
            "br.com.uol.ps.myaccount",         // PagBank
            "br.com.sicredi.android",          // Sicredi
            "com.sicoob.sicoobnet",            // Sicoob
            "com.google.android.apps.walletnfcrel", // Google Wallet
            "com.google.android.apps.nbu.paisa.user" // Google Pay
    };

    private static Set<String> extra(Context c) { return new HashSet<>(prefs(c).getStringSet("extra", Collections.<String>emptySet())); }
    private static Set<String> tirados(Context c) { return new HashSet<>(prefs(c).getStringSet("tirados", Collections.<String>emptySet())); }
    private static boolean naSemente(String pacote) { for (String p : SEMENTE) if (p.equals(pacote)) return true; return false; }

    static boolean eBanco(Context c, String pacote) {
        if (pacote == null || pacote.isEmpty()) return false;
        if (tirados(c).contains(pacote)) return false;
        return extra(c).contains(pacote) || naSemente(pacote);
    }

    /** A lista de apps tratados como banco, em ordem. */
    static List<String> lista(Context c) {
        TreeSet<String> s = new TreeSet<>();
        Collections.addAll(s, SEMENTE);
        s.addAll(extra(c));
        s.removeAll(tirados(c));
        return new ArrayList<>(s);
    }

    static void por(Context c, String pacote, boolean banco) {
        Set<String> extra = extra(c), tirados = tirados(c);
        if (banco) { extra.add(pacote); tirados.remove(pacote); }
        else { extra.remove(pacote); if (naSemente(pacote)) tirados.add(pacote); }
        prefs(c).edit().putStringSet("extra", extra).putStringSet("tirados", tirados).apply();
    }

    /** Pausar o Ajudante nos bancos está ligado (padrão: sim). */
    static boolean pausarLigado(Context c) { return prefs(c).getBoolean("pausar", true); }
    static void pausarLigado(Context c, boolean v) { prefs(c).edit().putBoolean("pausar", v).apply(); }

    /** Só pausa (e religa) sozinho quando o Shizuku está pronto, que é quem religa o serviço depois. */
    static boolean pausaAutomatica(Context c) { return pausarLigado(c) && Privilegio.pronto(); }

    /**
     * 2.37: Shizuku ou a depuração (USB/Wi-Fi) ligados enquanto um banco abre. Isto NÃO dá para desligar sozinho:
     * a depuração é o que mantém o próprio Shizuku rodando, então apagá-la na hora derruba a ligação antes do
     * script terminar, e ninguém religa nada depois — nem o Shizuku nem o Ajudante. Só avisa, para a pessoa
     * desligar na mão antes de entrar no banco.
     */
    static String risco(Context c) {
        StringBuilder r = new StringBuilder();
        try { if (android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.ADB_ENABLED, 0) == 1) r.append("depuração USB, "); } catch (Exception e) { /* nada */ }
        try { if (android.provider.Settings.Global.getInt(c.getContentResolver(), "adb_wifi_enabled", 0) == 1) r.append("depuração por Wi-Fi, "); } catch (Exception e) { /* nada */ }
        if (Privilegio.rodando()) r.append("Shizuku, ");
        return r.length() == 0 ? "" : r.substring(0, r.length() - 2);
    }

    /** Avisa, falando, se houver risco (chamar antes ou junto de abrir um banco; silencioso se não houver nada ligado). */
    static void avisarRisco(Context c) {
        String r = risco(c);
        if (!r.isEmpty()) Fala.falar(c, "Atenção: " + r + " ligado. O banco pode acusar fraude; desligue antes de continuar.", true);
    }
}

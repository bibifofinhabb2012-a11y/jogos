package br.argus.app;

import java.text.Normalizer;
import java.util.Locale;

/** Apps de banco e de pagamento: o Argus não testa, não lê e não toca neles. */
final class Restritos {
    private Restritos() { }

    private static final String[] PACOTES = {
        "com.nu.production", "com.itau", "br.com.itau", "com.bradesco", "br.com.bradesco", "br.com.bb.", "com.santander", "br.com.santander",
        "br.com.gabba.caixa", "br.gov.caixa", "br.com.caixa", "br.com.intermedium", "com.picpay", "com.mercadopago", "com.c6bank",
        "br.com.original", "com.btgpactual", "br.com.neon", "com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu",
        "com.paypal", "br.com.uol.ps", "com.samsung.android.spay", "com.mipay", "com.miui.nextpay", "com.xiaomi.payment", "br.com.sicredi",
        "br.com.sicoob", "com.transferwise", "com.binance", "com.nomad", "com.nomadglobal", "com.itaucard", "br.com.digio", "com.ame", "com.recarga",
        "com.revolut", "br.com.stone", "com.stone", "br.com.xp", "com.xp.", "br.com.rico", "br.com.pan", "br.com.bancopan", "br.com.agi",
        "br.com.banrisul", "br.com.safra", "br.com.daycoval", "br.com.bmg", "br.com.ton", "com.sumup", "com.cloudwalk",
    };
    private static final String[] PEDACOS = {"bank", "banco", "wallet", "pagbank", "pagseguro", "carteiradigital"};
    private static final String[] PALAVRAS = {"banco", "bank", "banking", "wallet", "carteira", "pagamento", "pagamentos", "pix", "pay", "nubank", "picpay"};

    static boolean banco(String pacote, String nome) {
        String p = pacote == null ? "" : pacote.toLowerCase(Locale.ROOT);
        for (String s : PACOTES) if (p.equals(s) || p.startsWith(s.endsWith(".") ? s : s + ".") || (s.length() > 10 && p.startsWith(s))) return true;
        for (String s : PEDACOS) if (p.contains(s)) return true;
        for (String w : semAcento(nome).split("[^a-z0-9]+")) {
            for (String s : PALAVRAS) if (w.equals(s)) return true;
            if (w.endsWith("bank")) return true;
        }
        return false;
    }

    static String semAcento(String s) {
        return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    /** Nome de pasta sem acento nem espaço, para o adb não tropeçar. */
    static String paraPasta(String nome, String pacote) {
        String s = semAcento(nome).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 40) s = s.substring(0, 40).replaceAll("-+$", "");
        return s.isEmpty() ? pacote : s;
    }
}

package br.dobi.app;

import android.content.Context;

/**
 * Escolhe o núcleo do mensageiro, conforme a rede escolhida e a "chave" de testar sem internet.
 * - Chave de demonstração ligada (Config.demo): sempre o NucleoDemo (sem internet). É a chave que a pessoa pediu.
 * - Telegram: usa NucleoTdlib (biblioteca oficial TDLib) se ela estiver no app; senão cai no demo.
 * - WhatsApp: usa NucleoWhatsapp (não oficial, fase 2) se o módulo estiver presente; senão cai no demo.
 *
 * O resto do app só conhece a interface Nucleo; trocar de rede ou de modo não mexe nas telas.
 */
final class Mensageiros {
    private Mensageiros() {}

    enum Rede {
        TELEGRAM("Telegram"), WHATSAPP("WhatsApp");
        final String nome;
        Rede(String n) { nome = n; }
        static Rede de(String s) { return "whatsapp".equals(s) ? WHATSAPP : TELEGRAM; }
    }

    private static Nucleo instancia;
    private static Rede redeAtual;
    private static boolean demoAtual;

    /** O núcleo de agora, conforme o Config. Recria se a rede ou a chave mudaram. */
    static synchronized Nucleo atual(Context c) {
        Rede r = Rede.de(Config.rede(c));
        boolean demo = Config.demo(c);
        if (instancia == null || r != redeAtual || demo != demoAtual) {
            if (instancia != null) instancia.encerrar();
            instancia = criar(r, demo);
            redeAtual = r;
            demoAtual = demo;
        }
        return instancia;
    }

    /** true se o núcleo de agora é o de verdade (não a demonstração). */
    static boolean real() { return instancia != null && !(instancia instanceof NucleoDemo); }

    static synchronized void reiniciar() {
        if (instancia != null) { instancia.encerrar(); instancia = null; }
    }

    static void manterVivo(Context c) { atual(c); }

    private static Nucleo criar(Rede rede, boolean demo) {
        if (demo) return new NucleoDemo(rede);
        String classe = rede == Rede.WHATSAPP ? "br.dobi.app.NucleoWhatsapp" : "br.dobi.app.NucleoTdlib";
        try {
            Object o = Class.forName(classe).getDeclaredConstructor().newInstance();
            if (o instanceof Nucleo) {
                Nucleo n = (Nucleo) o;
                // o núcleo diz se consegue mesmo (ex.: Telegram sem a libtdjni.so volta SEM_BIBLIOTECA)
                if (n.estado() != Nucleo.Estado.SEM_BIBLIOTECA) return n;
            }
        } catch (Throwable ignorado) {
            // a classe nem está no app ainda: cai na demonstração
        }
        return new NucleoDemo(rede);
    }
}

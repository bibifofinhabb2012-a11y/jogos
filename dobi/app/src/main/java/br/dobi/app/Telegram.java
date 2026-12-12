package br.dobi.app;

import android.content.Context;

/**
 * Dá o núcleo do Telegram para o app. Escolhe sozinho:
 * - se a classe NucleoTdlib existir (biblioteca oficial TDLib já no app), usa ela (conta de verdade);
 * - senão, usa o NucleoDemo (demonstração sem internet), para as telas e o TalkBack já funcionarem.
 *
 * Assim o núcleo real entra na fase 1 só criando NucleoTdlib, sem mexer no resto do app.
 */
final class Telegram {
    private Telegram() {}

    private static Nucleo instancia;

    static synchronized Nucleo nucleo() {
        if (instancia == null) {
            instancia = criar();
        }
        return instancia;
    }

    /** true se o núcleo real (TDLib) está presente; false se estamos na demonstração. */
    static boolean real() {
        return !(nucleo() instanceof NucleoDemo);
    }

    private static Nucleo criar() {
        try {
            Class<?> c = Class.forName("br.dobi.app.NucleoTdlib");
            Object o = c.getDeclaredConstructor().newInstance();
            if (o instanceof Nucleo) return (Nucleo) o;
        } catch (Throwable ignorado) {
            // ainda não há núcleo real: cai na demonstração
        }
        return new NucleoDemo();
    }

    static void reiniciar() {
        if (instancia != null) {
            instancia.encerrar();
            instancia = null;
        }
    }

    // atalho usado pelo serviço para deixar o núcleo vivo
    static void manterVivo(Context c) {
        nucleo();
    }
}

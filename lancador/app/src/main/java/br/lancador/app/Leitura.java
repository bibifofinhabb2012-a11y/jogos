package br.lancador.app;

import android.content.Context;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

/**
 * 2.24: leitura das descrições da Ágata PELO leitor de tela (TalkBack).
 *
 * Quando o Ajudante vê um ícone/botão ou uma figurinha e descreve com a IA, antes a Ágata falava a descrição
 * com a voz dela — e, com o TalkBack ligado, ficavam DUAS vozes falando ao mesmo tempo (a Ágata e o TalkBack),
 * bem confuso. Agora, com um leitor de tela ligado, a Ágata manda a descrição ao leitor como ANÚNCIO de
 * acessibilidade, para o próprio TalkBack ler, na voz e na fila dele — leitura fluida, uma voz só. Sem leitor
 * de tela (ou com a opção desligada), fala normalmente com a voz da Ágata, como antes.
 *
 * Observação: um app de fora não consegue gravar a descrição dentro da árvore do outro app nem no banco de
 * rótulos do TalkBack (o Android não deixa). O anúncio de acessibilidade é o jeito certo e permitido de fazer
 * o leitor falar um texto — é o mesmo que `View.announceForAccessibility`, aqui também sem uma view (pelo
 * AccessibilityManager), para funcionar a partir do serviço, por cima de qualquer app.
 */
final class Leitura {
    private Leitura() {}

    /** Com o leitor ligado, mandar as descrições para o leitor em vez de falar com a voz da Ágata? (padrão: sim) */
    static boolean peloLeitor(Context c) { return Persona.prefs(c).getBoolean("ler_pelo_leitor", true); }
    static void peloLeitor(Context c, boolean v) { Persona.prefs(c).edit().putBoolean("ler_pelo_leitor", v).apply(); }

    /** Há um leitor de tela ativo com exploração por toque (TalkBack e parecidos)? */
    static boolean leitorAtivo(Context c) {
        try {
            AccessibilityManager am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
        } catch (Exception e) { return false; }
    }

    /** Deve mandar ao leitor, em vez de falar com a voz da Ágata? */
    static boolean deveAnunciar(Context c) { return peloLeitor(c) && leitorAtivo(c); }

    /** Diz a descrição: pelo leitor (anúncio) quando dá; senão, com a voz da Ágata. */
    static void dizer(Context c, String texto) {
        if (texto == null || texto.trim().isEmpty()) return;
        if (deveAnunciar(c) && anunciar(c, texto)) return;
        Fala.falar(c, texto);
    }

    /** Numa Activity: usa a view (announceForAccessibility é o jeito mais certo); se não der, cai no gerente. */
    static void dizer(Context c, View v, String texto) {
        if (texto == null || texto.trim().isEmpty()) return;
        if (deveAnunciar(c) && v != null) { try { v.announceForAccessibility(texto); return; } catch (Exception e) { /* cai abaixo */ } }
        if (deveAnunciar(c) && anunciar(c, texto)) return;
        Fala.falar(c, texto);
    }

    /** Manda o texto ao leitor como anúncio de acessibilidade. true se conseguiu enfileirar. */
    static boolean anunciar(Context c, String texto) {
        try {
            AccessibilityManager am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am == null || !am.isEnabled()) return false;
            AccessibilityEvent e = AccessibilityEvent.obtain();
            e.setEventType(AccessibilityEvent.TYPE_ANNOUNCEMENT);
            e.setPackageName(c.getPackageName());
            e.setClassName(Leitura.class.getName());
            e.getText().add(texto);
            am.sendAccessibilityEvent(e);
            return true;
        } catch (Exception e) { return false; }
    }
}

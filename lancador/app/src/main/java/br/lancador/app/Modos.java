package br.lancador.app;

import android.content.Context;

/**
 * 2.35: situações da Ágata, na tela dela. Uma escolha liga um pacote: a pausa do que ela fala ou pergunta sozinha e
 * quem responde as mensagens por você (ninguém, recado, ou atendimento). Só mexe no que já existe em outras telas
 * ({@link Perguntador} pausa; Ausente; Atendimento; Atendente); nada novo roda por trás.
 */
final class Modos {
    private Modos() {}

    /** id, nome, o que faz (lido pelo leitor), pausa (índice de Perguntador.PAUSAS), quem responde. */
    static final String[][] LISTA = {
            {"normal", "Normal", "Ela avisa e pergunta como de costume. Ninguém responde por você.", "0", "ninguem"},
            {"reuniao", "Reunião", "Fica calada por 1 hora. Ninguém responde por você.", "1", "ninguem"},
            {"fora", "Fora", "Ela fala normalmente e o seu recado responde quem te chamar.", "0", "recado"},
            {"dormindo", "Dormindo", "Fica calada até 8 da manhã e o seu recado responde quem te chamar.", "2", "recado"},
            {"atendimento", "Atendimento", "Ela atende os seus clientes no WhatsApp. Fala normalmente com você.", "0", "atendimento"},
    };

    static String atual(Context c) { return Persona.prefs(c).getString("situacao", "normal"); }

    static String[] achar(String id) {
        for (String[] m : LISTA) if (m[0].equals(id)) return m;
        return LISTA[0];
    }

    /** Aplica a situação e guarda qual é. Devolve uma frase para falar. */
    static String aplicar(Context c, String id) { return aplicar(c, id, 0); }

    /**
     * 2.36: o Atendente passa a ser quem responde (situacoes.js). Aqui vale o caminho antigo na hora, e em segundo plano
     * o Atendente é avisado; se ele confirma e está conectado, o Ausente desliga (não responder duas vezes).
     * {@code horas} > 0 faz a situação voltar ao normal sozinha.
     */
    static String aplicar(Context c, String id, int horas) {
        String[] m = achar(id);
        Perguntador.pausar(c, Integer.parseInt(m[3]));
        boolean rec = m[4].equals("recado"), atd = m[4].equals("atendimento");
        if (Ausente.ligado(c) != rec) Ausente.ligar(c, rec);
        if (Atendimento.ligado(c) != atd) Atendimento.prefs(c).edit().putBoolean("ligado", atd).apply();
        String modo = AtendenteApp.modoAtende(c);
        if (modo.equals("agata") || modo.equals("recado")) AtendenteApp.definirModo(c, "robo");
        Persona.prefs(c).edit().putString("situacao", m[0]).apply();
        final Context app = c.getApplicationContext();
        final String idBot = Situacoes.idNoAtendente(m[0]);
        new Thread(() -> Situacoes.escolher(app, idBot, horas), "situacao-escolher").start();
        return "Situação: " + m[1] + ". " + m[2];
    }
}

package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Painel "O que a Ágata está fazendo" (2.31): uma lista só com tudo o que ela faz sozinha, cada coisa com interruptor,
 * mais a pausa geral (só do que fala ou pergunta sozinha; Ajudante, rotinas e agente não entram) e um contador do dia.
 * Os interruptores são os do {@link Leve}: o painel só junta, descreve e conta. Nada de texto de mensagem é guardado aqui.
 */
final class Painel {
    private Painel() {}

    /** id no Leve, bloco, o que faz (lido pelo leitor), tela de detalhes ("" = nenhuma). */
    static final String[][] ITENS = {
            {"perguntar", "Mensagens", "Pergunta se você quer responder quando chega mensagem.", "ia_sozinha"},
            {ModoIA.DESBLOQUEAR, "Mensagens", "Fala um resumo do que chegou quando você desbloqueia o celular.", ""},
            {ModoIA.RESPOSTAS, "Mensagens", "Sugere respostas prontas para você escolher.", ""},
            {Transcricoes.LIGADO, "Mensagens", "Transcreve os áudios do WhatsApp.", ""},
            {Transcricoes.FALAR, "Mensagens", "Fala a transcrição do áudio assim que fica pronta.", ""},
            {"golpe", "Mensagens", "Avisa quando uma mensagem parece golpe.", ""},
            {"fone", "Mensagens", "Fala as mensagens que chegam enquanto você usa fone.", ""},
            {ModoIA.ICONES, "Tela e apps", "Descreve ícones sem nome.", ""},
            {"figurinhas", "Tela e apps", "Descreve figurinhas sozinha, sem você pedir.", ""},
            {"botoes", "Tela e apps", "Dá nome a botões sem nome nos outros apps.", ""},
            {"faz_agente", "Tela e apps", "Faz tarefas dentro dos apps por você, sempre perguntando antes de enviar, pagar ou apagar.", ""},
            {"atendimento", "Atendimento", "Atende clientes no WhatsApp pelo Atendimento.", ""},
    };

    // ---------------------------------------------------------------- contador do dia

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("painel", Context.MODE_PRIVATE); }
    private static String hojeStr() { return new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date()); }

    /** Soma 1 ao contador de hoje. Zera sozinho quando o dia muda. */
    static synchronized void contar(Context c, String id) {
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        if (!hojeStr().equals(p.getString("dia", ""))) { e.clear(); e.putString("dia", hojeStr()); e.putInt("n_" + id, 1); }
        else e.putInt("n_" + id, p.getInt("n_" + id, 0) + 1);
        e.apply();
    }

    static int hoje(Context c, String id) {
        SharedPreferences p = prefs(c);
        return hojeStr().equals(p.getString("dia", "")) ? p.getInt("n_" + id, 0) : 0;
    }

    static String contagem(Context c, String id) {
        if (!id.equals("perguntar")) return "";
        int a = hoje(c, "perguntou"), b = hoje(c, "passou");
        return " Hoje: perguntou " + (a == 1 ? "1 vez" : a + " vezes") + ", deixou passar " + b + ".";
    }

    // ---------------------------------------------------------------- pausa geral

    /** Até quando está pausada, em palavras. */
    static String ate(Context c) {
        long t = Perguntador.pausaAte(c);
        if (!Perguntador.pausado(c)) return "";
        if (t == Long.MAX_VALUE) return "até você religar";
        boolean hoje = new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date(t)).equals(hojeStr());
        return "até " + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(t)).replace(":00", " horas").replace(":", " e ") + (hoje ? "" : " de amanhã");
    }

    // ---------------------------------------------------------------- lista

    static Leve.Item achar(String id) {
        for (Leve.Item i : Leve.itens()) if (i.id.equals(id)) return i;
        return null;
    }

    /** Quantos interruptores do painel (mais os Recursos) estão ligados, e quantos existem. */
    static int[] contas(Context c) {
        int on = 0, tot = 0;
        for (String[] it : ITENS) { Leve.Item i = achar(it[0]); if (i == null) continue; tot++; if (i.ligado(c)) on++; }
        tot += Recursos.LISTA.length; on += Recursos.quantosLigados(c);
        return new int[]{on, tot};
    }

    static List<String> blocos() {
        List<String> b = new ArrayList<>();
        for (String[] it : ITENS) if (!b.contains(it[1])) b.add(it[1]);
        return b;
    }
}

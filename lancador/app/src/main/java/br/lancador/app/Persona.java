package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * A assistente (1.6): nome, jeito de falar, como chamar a pessoa e voz. A pessoa escolhe tudo em Configurações,
 * Assistente. O nome e o jeito vão junto com os pedidos à IA que falam com a pessoa (Falar com a assistente, conversa
 * ao vivo, "quer responder?").
 */
final class Persona {
    private Persona() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("persona", Context.MODE_PRIVATE); }

    static final String[] JEITOS = {"carinhoso", "divertido", "direto", "calmo", "livre"};
    static final String[] NOMES_JEITOS = {"Carinhoso e acolhedor, como amizade próxima", "Divertido e bem-humorado", "Direto e objetivo",
            "Calmo e paciente", "Do meu jeito (eu escrevo)"};
    private static final String[] INSTR_JEITOS = {
            "Fale com carinho e acolhimento, como uma amizade próxima: calor humano, interesse de verdade, humor leve quando cabe.",
            "Fale de um jeito divertido e espontâneo, com bom humor e brincadeiras leves, sem exagerar e sem atrapalhar o que precisa ser feito.",
            "Fale de um jeito direto e objetivo, educado, em frases curtas, sem rodeios.",
            "Fale de um jeito calmo, sereno e paciente, sem pressa, transmitindo tranquilidade.",
            ""};

    /** Vozes: o leitor de tela (TalkBack fala), uma voz instalada no Android, as vozes do Gemini, uma voz do ElevenLabs (pode ser clonada). */
    static final String[] VOZES = {"leitor", "sistema", "gemini", "eleven"};
    static final String[] NOMES_VOZES = {"A do leitor de tela (como antes)", "Uma voz instalada no Android", "Voz natural do Gemini (usa a sua chave)",
            "ElevenLabs: vozes e voz clonada (chave própria)"};
    /** Vozes prontas do Gemini (as mesmas da conversa ao vivo). */
    static final String[] VOZES_GEMINI = {"Aoede", "Kore", "Leda", "Zephyr", "Callirrhoe", "Autonoe", "Despina", "Erinome", "Laomedeia", "Sulafat",
            "Vindemiatrix", "Achernar", "Puck", "Charon", "Fenrir", "Orus", "Enceladus", "Iapetus", "Umbriel", "Algieba", "Algenib", "Rasalgethi",
            "Alnilam", "Schedar", "Gacrux", "Pulcherrima", "Achird", "Zubenelgenubi", "Sadachbia", "Sadaltager"};
    static final String[] DESCRICAO_GEMINI = {"leve e brilhante", "firme", "jovem", "clara", "tranquila", "suave", "macia", "nítida", "animada", "acolhedora",
            "gentil", "delicada", "alegre", "informativa", "empolgada", "firme e grave", "sussurrada", "clara e grave", "descontraída", "macia e grave",
            "rouca", "informativa", "firme", "equilibrada", "madura", "simpática", "amigável", "casual", "conhecedora", "grave e calma"};

    /** 2.2: sem nome escolhido, a assistente se chama Ágata (antes era "Lançador", e parecia outra coisa). */
    static final String NOME_PADRAO = "Ágata";
    static String nome(Context c) { String n = prefs(c).getString("nome", "").trim(); return n.isEmpty() ? NOME_PADRAO : n; }

    /** 2.12: sugestões de nome (o nome é livre; isto é só para escolher rápido). Femininos, masculinos e neutros. */
    static final String[] SUGESTOES_NOME = {"Ágata", "Aurora", "Íris", "Luna", "Nina", "Sofia", "Cora",
            "Theo", "Davi", "Caio", "Léo", "Noah", "Iuri", "Bento",
            "Alex", "Kai", "Sol", "Anis"};

    /** 2.12: gênero da assistente, para as palavras (ligada/ligado) e para ela falar de si no feminino ou masculino. */
    static final String[] NOMES_GENERO = {"Feminino (ela)", "Masculino (ele)"};
    static int genero(Context c) { return prefs(c).getInt("genero", 0) == 1 ? 1 : 0; } // 0 = feminino (padrão), 1 = masculino
    /** Sufixo de gênero: "a" (feminino) ou "o" (masculino). Use como "ligad" + Persona.a(c). */
    static String a(Context c) { return genero(c) == 1 ? "o" : "a"; }
    /** "ela" ou "ele". */
    static String elaEle(Context c) { return genero(c) == 1 ? "ele" : "ela"; }

    /** 2.12: na conversa ao vivo, usar a voz escolhida da assistente (mais lenta) em vez da voz rápida do Gemini. */
    static boolean conversaComVoz(Context c) { return prefs(c).getBoolean("conversa_voz", false); }
    /** A tela da conversa ao vivo, conforme a escolha: a voz da assistente, ou a voz rápida do Gemini (se houver chave). */
    static Class<?> telaConversa(Context c) {
        if (conversaComVoz(c) || IA.chaveGemini(c).isEmpty()) return ConversaVozActivity.class;
        return ConversaActivity.class;
    }
    /** "Falar com Ágata": o nome do botão que chama a assistente. */
    static String falarCom(Context c) { return "Falar com " + nome(c); }
    /** O Ajudante (serviço de acessibilidade), como aparece para a pessoa: "Ágata nos outros apps". */
    static String nosOutrosApps(Context c) { return nome(c) + " nos outros apps"; }
    static boolean temNome(Context c) { return !prefs(c).getString("nome", "").trim().isEmpty(); }
    static String jeito(Context c) { return prefs(c).getString("jeito", "carinhoso"); }
    static String chamarDe(Context c) { return prefs(c).getString("chamar_de", "").trim(); }
    static String voz(Context c) { return prefs(c).getString("voz", "leitor"); }
    static boolean vozPropria(Context c) { return !voz(c).equals("leitor"); }
    static String vozGemini(Context c) { return prefs(c).getString("voz_gemini", "Aoede"); }
    /** O gesto de acessibilidade, o botão de ligar e o bloco abrem: "comando" (Falar com a assistente), "voz" (conversa com a voz dela),
     *  "conversa" (ao vivo) ou "resumo" (o gesto fala o resumo do que chegou; o botão de ligar e o bloco abrem o Falar com a assistente). */
    static String atalho(Context c) { return prefs(c).getString("atalho", "comando"); }
    static Class<?> telaDoAtalho(Context c) {
        if (atalho(c).equals("conversa")) return telaConversa(c);
        return ComandoActivity.class;
    }
    static boolean somAntes(Context c) { return prefs(c).getBoolean("som_antes", true); }

    static int indice(String[] l, String v) { for (int k = 0; k < l.length; k++) if (l[k].equals(v)) return k; return 0; }

    /** O jeito da assistente, para pôr nas instruções da IA. */
    static String instrucao(Context c) {
        StringBuilder s = new StringBuilder("Você se chama ").append(nome(c))
                .append(" e é a assistente pessoal de uma pessoa cega que usa leitor de tela, dentro do Lançador Acessível, no celular dela. ");
        s.append(genero(c) == 1 ? "Fale de si mesmo no masculino. " : "Fale de si mesma no feminino. ");
        int k = indice(JEITOS, jeito(c));
        if (JEITOS[k].equals("livre")) {
            String l = prefs(c).getString("jeito_livre", "").trim();
            if (!l.isEmpty()) s.append("Seu jeito, como a pessoa pediu: ").append(l).append(' ');
        } else s.append(INSTR_JEITOS[k]).append(' ');
        String ch = chamarDe(c);
        if (!ch.isEmpty()) s.append("Chame a pessoa de ").append(ch).append(" de vez em quando, com naturalidade. ");
        s.append("Fale português do Brasil como numa conversa entre pessoas, natural e humano, sem markdown e sem listas. "
                + "Você lembra do que a pessoa contou (memória abaixo, quando houver). Não suponha o gênero da pessoa.");
        return s.toString();
    }
}

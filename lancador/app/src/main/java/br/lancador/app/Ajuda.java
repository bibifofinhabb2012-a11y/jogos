package br.lancador.app;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Ajuda (2.0): o manual do Lançador fica em assets/ajuda.md, dividido em seções ("## Título").
 * A tela Ajuda mostra cada seção como um botão curto; a IA usa o manual inteiro para responder dúvidas
 * (Perguntar sobre o Lançador, e o Falar com a assistente com a ação "ajuda").
 * Os textos longos de explicação ficam aqui, e não nas telas de ajustes.
 */
final class Ajuda {
    private Ajuda() {}

    private static String cache;

    static String texto(Context c) {
        if (cache != null) return cache;
        try (InputStream in = c.getAssets().open("ajuda.md")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            cache = b.toString("UTF-8");
        } catch (Exception e) { cache = ""; }
        return cache;
    }

    /** As seções: {título, texto}. */
    static List<String[]> secoes(Context c) {
        List<String[]> l = new ArrayList<>();
        String titulo = null;
        StringBuilder corpo = new StringBuilder();
        for (String linha : texto(c).split("\n")) {
            if (linha.startsWith("## ")) {
                if (titulo != null) l.add(new String[]{titulo, corpo.toString().trim()});
                titulo = linha.substring(3).trim();
                corpo.setLength(0);
            } else if (titulo != null && !linha.startsWith("# ")) corpo.append(linha).append('\n');
        }
        if (titulo != null) l.add(new String[]{titulo, corpo.toString().trim()});
        return l;
    }

    /** O texto de uma seção pelo título (ou vazio). */
    static String secao(Context c, String titulo) {
        for (String[] s : secoes(c)) if (s[0].equalsIgnoreCase(titulo)) return s[1];
        return "";
    }

    static final String INSTR = "Você responde dúvidas sobre o Lançador Acessível, um lançador de Android para quem usa leitor de tela, "
            + "em português do Brasil. Use só o manual abaixo. Responda curto e direto, dizendo o caminho exato (por exemplo: "
            + "Configurações, IA e assistente, Respostas automáticas). Se o manual não disser, diga que não sabe e sugira onde procurar. "
            + "Não use markdown nem listas com símbolos. Não suponha o gênero de quem pergunta.\n\nMANUAL:\n";

    /** Pergunta à IA com o manual como base. Chamar fora da linha principal. */
    static String responder(Context c, String pergunta) throws Exception {
        List<Object> partes = new ArrayList<>();
        partes.add("Pergunta: " + pergunta);
        return IA.perguntar(c, partes, INSTR + texto(c));
    }
}

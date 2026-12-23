package br.vozdosvox.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Prepara o texto: números por extenso, letras e símbolos pelo nome, pausas na pontuação. */
final class Texto {
    static final int NADA = 0, VIRGULA = 1, DOIS_PONTOS = 2, PONTO = 3;

    /** Ou uma palavra para o tradutor, ou uma pausa. */
    static final class Pedaco {
        final String palavra;
        final int pausa;

        Pedaco(String palavra, int pausa) {
            this.palavra = palavra;
            this.pausa = pausa;
        }
    }

    private static final String[] LETRAS = ("á bê cê dê é éfe gê agá i jota cá éle ême êne ó pê quê érre ésse tê u vê "
            + "dáblio xis ípsilon zê").split(" ");

    private static final String SIMBOLOS = ".ponto|,vírgula|;ponto e vírgula|:dois pontos|?interrogação|!exclamação"
            + "|-traço|_sublinhado|(abre parênteses|)fecha parênteses|[abre colchetes|]fecha colchetes|{abre chaves"
            + "|}fecha chaves|\"aspas|'apóstrofo|@arroba|#jogo da velha|$cifrão|%por cento|&e comercial|*asterisco"
            + "|+mais|=igual|/barra|\\barra invertida|<menor que|>maior que|^circunflexo|~til|`crase|´agudo"
            + "|°grau|ºó|ªá|§parágrafo|€euro|£libra|¿interrogação invertida|¡exclamação invertida| espaço"
            + "|\nnova linha";

    private static final Pattern PARTE = Pattern.compile("[\\p{L}]+|\\d+|\\S");

    private Texto() {
    }

    static String nomeDaLetra(char c) {
        String base = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD);
        char b = Character.toLowerCase(base.charAt(0));
        if (c == 'ç' || c == 'Ç') return "cê cedilha";
        if (b < 'a' || b > 'z') return "";
        String nome = LETRAS[b - 'a'];
        if (base.length() > 1) {
            switch (base.charAt(1)) {
                case '\u0301': return nome + " agudo";
                case '\u0300': return nome + " crase";
                case '\u0302': return nome + " circunflexo";
                case '\u0303': return nome + " til";
                default: break;
            }
        }
        return nome;
    }

    static String nomeDoSimbolo(char c) {
        for (String s : SIMBOLOS.split("\\|")) if (!s.isEmpty() && s.charAt(0) == c) return s.substring(1);
        return "";
    }

    private static void palavras(List<Pedaco> saida, String frase) {
        for (String p : frase.split(" ")) if (!p.isEmpty()) saida.add(new Pedaco(p, NADA));
    }

    static List<Pedaco> preparar(String texto) {
        List<Pedaco> saida = new ArrayList<>();
        texto = Normalizer.normalize(texto, Normalizer.Form.NFC);
        // um caractere sozinho (digitando ou navegando letra por letra): diz o nome
        if (texto.length() == 1 || texto.trim().length() == 1) {
            char c = texto.length() == 1 ? texto.charAt(0) : texto.trim().charAt(0);
            if (Character.isLetter(c)) palavras(saida, nomeDaLetra(c));
            else if (Character.isDigit(c)) palavras(saida, numero(c - '0'));
            else palavras(saida, nomeDoSimbolo(c));
            return saida;
        }
        Matcher m = PARTE.matcher(texto);
        while (m.find()) {
            String t = m.group();
            char c = t.charAt(0);
            if (Character.isLetter(c)) {
                palavra(saida, t);
            } else if (Character.isDigit(c)) {
                digitos(saida, t);
            } else {
                boolean seguido = m.end() < texto.length() && !Character.isWhitespace(texto.charAt(m.end()));
                if (".!?…".indexOf(c) >= 0) {
                    if (seguido && c == '.') palavras(saida, "ponto");
                    else saida.add(new Pedaco(null, PONTO));
                } else if (c == ',') {
                    if (seguido && m.start() > 0 && Character.isDigit(texto.charAt(m.start() - 1))) palavras(saida, "vírgula");
                    else saida.add(new Pedaco(null, VIRGULA));
                } else if (c == ';' || c == ':') {
                    saida.add(new Pedaco(null, DOIS_PONTOS));
                } else if ("@#$%&*+=/\\<>°§€£_".indexOf(c) >= 0) {
                    palavras(saida, nomeDoSimbolo(c));
                }
            }
        }
        return saida;
    }

    private static void palavra(List<Pedaco> saida, String t) {
        StringBuilder limpa = new StringBuilder();
        for (char c : t.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((c >= 'a' && c <= 'z') || "àáâãéêèíóôõúüç".indexOf(c) >= 0) {
                limpa.append(c);
            } else {
                char b = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).charAt(0);
                if (b >= 'a' && b <= 'z') limpa.append(b);
            }
        }
        if (limpa.length() > 0) saida.add(new Pedaco(limpa.toString(), NADA));
    }

    private static void digitos(List<Pedaco> saida, String t) {
        if (t.length() >= 7 || (t.length() > 1 && t.charAt(0) == '0')) {
            for (char c : t.toCharArray()) palavras(saida, numero(Character.digit(c, 10)));
        } else {
            long v = 0;
            for (char c : t.toCharArray()) v = v * 10 + Character.digit(c, 10);
            palavras(saida, numero((int) v));
        }
    }

    private static final String[] ATE19 = ("zero um dois três quatro cinco seis sete oito nove dez onze doze treze "
            + "quatorze quinze dezesseis dezessete dezoito dezenove").split(" ");
    private static final String[] DEZENAS = "x x vinte trinta quarenta cinquenta sessenta setenta oitenta noventa".split(" ");
    private static final String[] CENTENAS = ("x cento duzentos trezentos quatrocentos quinhentos seiscentos setecentos "
            + "oitocentos novecentos").split(" ");

    static String numero(int v) {
        if (v < 0) return "";
        if (v < 20) return ATE19[v];
        if (v < 100) return DEZENAS[v / 10] + (v % 10 == 0 ? "" : " e " + ATE19[v % 10]);
        if (v == 100) return "cem";
        if (v < 1000) return CENTENAS[v / 100] + (v % 100 == 0 ? "" : " e " + numero(v % 100));
        boolean milhao = v >= 1000000;
        int base = milhao ? 1000000 : 1000, alto = v / base, resto = v % base;
        String s = milhao ? numero(alto) + (alto == 1 ? " milhão" : " milhões")
                : (alto == 1 ? "mil" : numero(alto) + " mil");
        if (resto == 0) return s;
        return s + (resto < 100 || (resto < 1000 && resto % 100 == 0) ? " e " : " ") + numero(resto);
    }
}

package br.vozdosvox.app;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tradutor fonético do DOSVOX (dvTradut.pas), de Alexandre Plastino de Carvalho, Sylvia de Oliveira e Cruz
 * e Verônica Lourenço de Herval Costa, orientação e adaptação de José Antonio Borges (NCE/UFRJ).
 * Transforma uma palavra em fonemas usando as regras (regras.rgr) e as exceções (portug.exc).
 */
final class Tradutor {
    private static final String VOGAIS = "aeiouAEIOU";
    private static final String CONSOANTES = "bcdfghjklmnpqrstvwxyzBCDFGHJKLMNPQRSTVWXYZ";
    private static final String ACENTOS = "'`^~\"";

    private static final class Regra {
        String esq, ctx, dir, fon;
    }

    private final Map<Character, List<Regra>> regras = new HashMap<>();
    private final Map<String, String> excecoes = new HashMap<>();

    Tradutor(File arqRegras, File arqExcecoes) throws IOException {
        for (String l : linhas(arqRegras)) {
            if (l.isEmpty() || l.charAt(0) == ';' || l.charAt(0) == '*') continue;
            int a = l.indexOf('('), b = l.indexOf(')', a + 1), c = l.indexOf('=', b + 1);
            if (a < 0 || b <= a + 1 || c < 0) continue;
            int d = l.indexOf('|', c + 1);
            Regra r = new Regra();
            r.esq = l.substring(0, a);
            r.ctx = l.substring(a + 1, b);
            r.dir = l.substring(b + 1, c);
            r.fon = l.substring(c + 1, d < 0 ? l.length() : d);
            regras.computeIfAbsent(r.ctx.charAt(0), k -> new ArrayList<>()).add(r);
        }
        for (String l : linhas(arqExcecoes)) {
            int i = l.indexOf('=');
            if (l.isEmpty() || l.charAt(0) == '*' || i < 0) continue;
            String v = l.substring(i + 1);
            int f = v.indexOf('|');
            excecoes.put(l.substring(0, i), f < 0 ? v : v.substring(0, f));
        }
    }

    private static List<String> linhas(File f) throws IOException {
        List<String> saida = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.ISO_8859_1))) {
            for (String l = r.readLine(); l != null; l = r.readLine()) saida.add(l);
        }
        return saida;
    }

    private static char maiuscula(char c) {
        return c >= 'a' && c <= 'z' ? (char) (c - 32) : c;
    }

    private static boolean vogal(char c) {
        return VOGAIS.indexOf(c) >= 0;
    }

    private static boolean consoante(char c) {
        return CONSOANTES.indexOf(c) >= 0;
    }

    private static boolean acento(char c) {
        return ACENTOS.indexOf(c) >= 0;
    }

    private static String semAcentoLatino(String p) {
        StringBuilder s = new StringBuilder();
        for (char c : p.toCharArray()) {
            switch (c) {
                case 'à': s.append("a`"); break;
                case 'á': s.append("a'"); break;
                case 'â': s.append("a^"); break;
                case 'ã': s.append("a~"); break;
                case 'é': s.append("e'"); break;
                case 'ê': s.append("e^"); break;
                case 'è': s.append("e`"); break;
                case 'í': s.append("i'"); break;
                case 'ó': s.append("o'"); break;
                case 'ô': s.append("o^"); break;
                case 'õ': s.append("o~"); break;
                case 'ú': s.append("u'"); break;
                case 'ü': s.append('u'); break;
                case 'ç': s.append("ss"); break;
                default: s.append(c);
            }
        }
        return s.toString();
    }

    private String excecao(String p) {
        String e = p, tirado = "";
        while (!e.isEmpty()) {
            String v = excecoes.get(e);
            if (v != null) return v + tirado;
            char f = e.charAt(e.length() - 1);
            if (f != 's' && f != 'm') break;
            tirado = f + tirado;
            e = e.substring(0, e.length() - 1);
        }
        return e + tirado;
    }

    private static char em(char[] p, int k) { // posição a partir de 1, como no original
        return k >= 1 && k <= p.length ? p[k - 1] : 0;
    }

    private static String tonica(String texto) {
        char[] p = texto.toCharArray();
        int vogais = 0;
        for (char c : p) {
            if ("'`^~".indexOf(c) >= 0) return texto;
            if (vogal(c)) vogais++;
        }
        if (!(vogais > 1 || (vogais == 1 && p[p.length - 1] == 'l'))) return texto;
        int estado = 0, i = p.length;
        while (i > 0) {
            char c = em(p, i);
            switch (estado) {
                case 0:
                    estado = "nrxlz".indexOf(c) >= 0 ? 1 : c == 'm' ? 2 : "iu".indexOf(c) >= 0 ? 3
                            : c == 's' ? 4 : "aeo".indexOf(c) >= 0 ? 5 : 0;
                    break;
                case 1:
                    if (vogal(c)) estado = 6;
                    break;
                case 2:
                    estado = "iu".indexOf(c) >= 0 ? 3 : "ae".indexOf(c) >= 0 ? 5 : c == 'o' ? 6 : 2;
                    break;
                case 3:
                    estado = consoante(c) || (em(p, i - 1) == 'u' && "qg".indexOf(em(p, i - 2)) >= 0) ? 7 : 6;
                    break;
                case 4:
                    estado = "aeo".indexOf(c) >= 0 ? 5 : "iu".indexOf(c) >= 0 ? 3 : 4;
                    break;
                case 5:
                    estado = "aeo".indexOf(c) >= 0 ? 6 : "iu".indexOf(c) >= 0 ? 8 : 5;
                    break;
                case 6:
                    p[i] = maiuscula(p[i]);
                    return new String(p);
                case 7:
                    if (i + 1 < p.length) p[i + 1] = maiuscula(p[i + 1]);
                    return new String(p);
                default: {
                    char c2 = em(p, i + 2), c3 = em(p, i + 3);
                    boolean sete = consoante(c) || (c == 'u' && "qg".indexOf(em(p, i - 1)) >= 0)
                            || ("lmnrz".indexOf(c2) >= 0 && ((c2 == 'n' && c3 == 'h') || (c2 == 'r' && c3 == 'r')
                            || (consoante(c3) && c3 != 'h')));
                    estado = sete ? 7 : 6;
                }
            }
            i--;
        }
        return new String(p);
    }

    private static boolean casa(char[] p, int i, Regra r) {
        int n = p.length;
        for (int j = 0; j < r.ctx.length(); j++) {
            if (i + j > n || r.ctx.charAt(j) != maiuscula(em(p, i + j))) return false;
        }
        int k = i - 1;
        for (int j = r.esq.length() - 1; j >= 0; j--) {
            char c = r.esq.charAt(j);
            boolean limite = k == 0 || k == n + 1;
            if (c == '%') {
                if (!limite) return false;
            } else if (c == '#') {
                if (limite || (!vogal(em(p, k)) && !acento(em(p, k)))) return false;
                do {
                    k--;
                } while (k != 0 && k != n + 1 && (vogal(em(p, k)) || acento(em(p, k))));
            } else if (c == ']') {
                if (limite || "AOao".indexOf(em(p, k)) < 0) return false;
                k--;
            } else if (c == '_') {
                if (k != 0) {
                    if (vogal(em(p, k))) k--;
                    else if (acento(em(p, k)) && vogal(em(p, k - 1))) k -= 2;
                    else return false;
                }
            } else if (c == '|') {
                if (k == 0 || "nrs".indexOf(em(p, k)) < 0) return false;
                k--;
            } else if (k != 0 && c == maiuscula(em(p, k))) {
                k--;
            } else {
                return false;
            }
        }
        k = i + r.ctx.length();
        for (int j = 0; j < r.dir.length(); j++) {
            char c = r.dir.charAt(j);
            boolean limite = k == 0 || k == n + 1;
            if (c == '[') {
                if (k != n + 1 && (!consoante(em(p, k)) || em(p, k) == 'h')) return false;
            } else if (c == '*') {
                if (limite || !consoante(em(p, k)) || "rl".indexOf(em(p, k)) >= 0) return false;
            } else if (c == '+') {
                if (limite || "EIei".indexOf(em(p, k)) < 0) return false;
                k += acento(em(p, k + 1)) ? 2 : 1;
            } else if (c == '%') {
                if (!limite) return false;
            } else if (c == '#') {
                if (limite || (!vogal(em(p, k)) && !acento(em(p, k)))) return false;
                do {
                    k++;
                } while (k != 0 && k != n + 1 && (vogal(em(p, k)) || acento(em(p, k))));
            } else if (c == '\\') {
                if (k <= n && em(p, k) == 's') k++;
            } else if (c == '&') {
                if (k < n + 1 && "lnmrz".indexOf(em(p, k)) >= 0) k++;
                else return false;
            } else if (k < n + 1 && c == maiuscula(em(p, k))) {
                k++;
            } else {
                return false;
            }
        }
        return true;
    }

    /** Palavra só de letras (minúsculas ou não). Devolve null se só tem consoantes: aí se soletra. */
    String fonemas(String palavra) {
        String p = tonica(excecao(semAcentoLatino(palavra.toLowerCase(java.util.Locale.ROOT))));
        boolean soConsoantes = true;
        for (char c : p.toCharArray()) if (!consoante(c)) soConsoantes = false;
        if (soConsoantes) return null;
        char[] l = p.toCharArray();
        StringBuilder f = new StringBuilder("[");
        int i = 1;
        while (i <= l.length) {
            String seq = " /_" + maiuscula(l[i - 1]);
            int passo = 1;
            List<Regra> lista = regras.get(maiuscula(l[i - 1]));
            if (lista != null) {
                for (Regra r : lista) {
                    if (casa(l, i, r)) {
                        seq = r.fon;
                        passo = r.ctx.length();
                        break;
                    }
                }
            }
            if ("AEIOU".indexOf(l[i - 1]) >= 0) {
                char[] s = seq.toCharArray();
                for (int j = 0; j < s.length; j++) {
                    if (vogal(s[j])) {
                        s[j] = maiuscula(s[j]);
                        break;
                    }
                }
                seq = new String(s);
            }
            f.append(seq);
            i += passo;
            if (i <= l.length) f.append('/');
        }
        return f.append(']').toString();
    }
}

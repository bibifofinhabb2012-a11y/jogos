package br.vozdosvox.app;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Montagem dos difones (dvinter.pas do DOSVOX, NCE/UFRJ): junta os pedaços gravados (8 bits, 11025 Hz)
 * que correspondem aos fonemas. Um Montador por faixa de velocidade do DOSVOX.
 */
final class Montador {
    static final int TAXA = 11025;
    // dvinter só trata estas como consoantes: h, w e y ficam de fora
    private static final String CONS = "bcdfgjklmnpqrstvxz";
    private static final String VOG = "aeiouAEIOU";

    private final int corta, minimo, intervalo;
    private final byte[] sons;
    private final Map<String, int[]> indice = new HashMap<>();
    /** Pedaços gravados pela pessoa, que entram no lugar dos originais. */
    final Map<String, byte[]> meus = new HashMap<>();
    private ByteArrayOutputStream saida;
    private List<Integer> emendas;
    private int forte;

    Montador(File indiceArq, File sonsArq, int corta, int minimo, int intervalo) throws IOException {
        this.corta = corta;
        this.minimo = minimo;
        this.intervalo = intervalo;
        sons = Files.readAllBytes(sonsArq.toPath());
        byte[] ind = Files.readAllBytes(indiceArq.toPath());
        // registro: nome (1 byte de tamanho + 8), tamanho (2), posição (4), em little-endian
        for (int i = 0; i + 15 <= ind.length; i += 15) {
            StringBuilder nome = new StringBuilder();
            for (int k = 0; k < Math.min(ind[i] & 255, 8); k++) nome.append((char) (ind[i + 1 + k] & 255));
            int tam = (ind[i + 9] & 255) | (ind[i + 10] & 255) << 8;
            int pos = (ind[i + 11] & 255) | (ind[i + 12] & 255) << 8 | (ind[i + 13] & 255) << 16 | (ind[i + 14] & 255) << 24;
            indice.put(nome.toString(), new int[]{pos, tam});
        }
        if (indice.isEmpty()) throw new IOException("índice vazio: " + indiceArq.getName());
    }

    /** Nomes dos pedaços do banco, em ordem. */
    List<String> nomes() {
        List<String> n = new ArrayList<>(indice.keySet());
        java.util.Collections.sort(n);
        return n;
    }

    byte[] original(String nome) {
        int[] d = indice.get(nome);
        return d == null ? new byte[0] : java.util.Arrays.copyOfRange(sons, d[0], Math.min(sons.length, d[0] + d[1]));
    }

    /** Som de uma palavra já em fonemas. Em cortes entram as posições onde um difone começa. */
    byte[] palavra(String f, List<Integer> cortes) {
        saida = new ByteArrayOutputStream();
        emendas = cortes == null ? new ArrayList<>() : cortes;
        forte = 1;
        int pf = 0, n = f.length();
        while (pf < n) {
            if (f.charAt(pf) == '[') {
                forte = 1;
                pf++;
            }
            StringBuilder s = new StringBuilder();
            while (pf < n && f.charAt(pf) != ']' && f.charAt(pf) != ' ') {
                if (f.charAt(pf) == '/') {
                    if (s.length() > 8) break;
                } else {
                    s.append(f.charAt(pf));
                }
                pf++;
            }
            pf++;
            silaba(s.toString(), 1.0);
            if (pf > 1 && pf < n && f.charAt(pf - 1) != ' ') {
                for (int i = 0; i < intervalo / 100 * 100; i++) saida.write(0x80);
            }
        }
        return saida.toByteArray();
    }

    private static String maiusculas(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) if (c[i] >= 'a' && c[i] <= 'z') c[i] -= 32;
        return new String(c);
    }

    private boolean difone(String nome, double perc) {
        nome = maiusculas(nome);
        int[] d = indice.get(nome);
        if (d == null) return false;
        byte[] meu = meus.get(nome);
        byte[] fonte = meu != null ? meu : sons;
        int pos = meu != null ? 0 : d[0];
        int inteiro = meu != null ? meu.length : d[1];
        int tam = inteiro;
        if (forte < 2 && nome.length() > 2) {
            tam = inteiro - corta;
            if (tam < minimo) tam = inteiro < minimo ? inteiro : minimo;
        }
        int quanto = Math.max(0, Math.min((int) (tam * perc), fonte.length - pos));
        emendas.add(saida.size());
        saida.write(fonte, pos, quanto);
        return true;
    }

    private void carrega(String nome, double perc) {
        if (nome.startsWith("_") || difone(nome, perc)) return;
        int n = nome.length();
        if (n <= 2) return;
        char fim = nome.charAt(n - 1);
        if (VOG.indexOf(fim) >= 0 || fim == 'w' || fim == 'y') {
            carrega(nome.substring(0, n - 1), perc * 0.9);
            carrega("$" + fim, perc);
        } else if (nome.endsWith("CIRC") && n > 6) {
            carrega(nome.substring(0, n - 5), perc * 0.9);
            carrega("$" + nome.substring(n - 5), perc);
        } else if (nome.endsWith("TIL")) {
            nome = nome.substring(0, n - 3);
            char v = Character.toUpperCase(nome.charAt(nome.length() - 1));
            if (v == 'I' || v == 'U') carrega(nome, perc * 0.9);
            else carrega(nome + "CIRC", perc * 0.9);
            carrega("$nn", 0.9);
        }
    }

    private void falaSilaba(String s, double perc) {
        if (s.startsWith("_")) return;
        boolean tonica = false;
        String nome = "$";
        for (char c : s.toCharArray()) {
            if ("AEIOU".indexOf(c) >= 0) {
                tonica = true;
                forte = 2;
            }
            if (c == '^' || c == '~') {
                carrega(nome + (c == '^' ? "CIRC" : "TIL"), perc);
                nome = "$";
            } else {
                nome += c;
            }
        }
        if (!nome.equals("$")) carrega(nome, perc);
        if (tonica) forte = 0;
    }

    private static boolean cons(char c) {
        return CONS.indexOf(c) >= 0;
    }

    private void silaba(String s, double perc) {
        int n = s.length();
        if (n == 0) return;
        if (n == 1) {
            falaSilaba(s, perc);
            return;
        }
        if (n > 2) {
            String d = s.substring(0, 2);
            if (cons(s.charAt(0)) && cons(s.charAt(1)) && !d.equals("dj") && !d.equals("nh")
                    && !d.equals("rr") && !d.equals("ks") && !s.startsWith("tch")) {
                falaSilaba(s.substring(0, 1), 1.0);
                silaba(s.substring(1), perc);
                return;
            }
            if (s.endsWith("rr")) {
                silaba(s.substring(0, n - 2), perc);
                falaSilaba("rr", perc);
                return;
            }
            if (cons(s.charAt(n - 1))) {
                silaba(s.substring(0, n - 1), perc);
                silaba(s.substring(n - 1), perc);
                return;
            }
        }
        char u = s.charAt(n - 1), p = s.charAt(n - 2);
        if (u == 'y' || u == 'w') {
            if ((VOG.indexOf(p) >= 0 || p == 'w' || p == 'y') && n > 2) {
                silaba(s.substring(0, n - 1), 0.6);
                falaSilaba(s.substring(n - 2), perc);
                return;
            }
            if (p == '~' || p == '^') {
                if (n > 3) {
                    silaba(p == '~' ? s.substring(0, n - 2) + "^" : s.substring(0, n - 1), 0.6);
                    falaSilaba("" + s.charAt(n - 3) + u + p, perc);
                } else if (n == 3) {
                    falaSilaba("" + s.charAt(0) + s.charAt(2) + s.charAt(1), perc);
                }
                return;
            }
        }
        if (!s.equals("_s") && u == 's') {
            silaba(s.substring(0, n - 1), 0.7);
            falaSilaba("s", perc);
            return;
        }
        falaSilaba(s, perc);
    }
}

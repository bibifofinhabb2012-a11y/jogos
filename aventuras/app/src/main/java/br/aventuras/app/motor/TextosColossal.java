package br.aventuras.app.motor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Textos, vocabulário e mapa do Colossal, lidos dos recursos (os ADVPOR do DOSVOX corrigidos). */
final class TextosColossal {
    final String[] longos = new String[141];
    final String[] curtos = new String[141];
    final String[] mensagens = new String[202];
    /** objetos[i][0] é o nome no inventário; [1 + estado] é a descrição. */
    final String[][] objetos = new String[100][];
    final String[] extras = new String[40];
    final Map<String, TreeSet<Integer>> palavras = new HashMap<>();
    final TreeSet<String> ignoradas = new TreeSet<>();
    /** mapa[lugar][k] = {destino, movimento, condição}. */
    final int[][][] mapa = new int[141][][];
    final List<int[]> limites = new ArrayList<>();
    final List<String> avaliacoes = new ArrayList<>();

    private static TextosColossal unico;

    static synchronized TextosColossal pega() {
        if (unico == null) unico = new TextosColossal();
        return unico;
    }

    private TextosColossal() {
        blocos("lugares", longos);
        blocos("curtos", curtos);
        blocos("mensagens", mensagens);
        leObjetos();
        for (String l : linhas("extras")) {
            int p = l.indexOf(' ');
            if (p > 0) extras[Integer.parseInt(l.substring(0, p))] = l.substring(l.indexOf('\'') + 1, l.lastIndexOf('\''));
        }
        for (String l : linhas("palavras")) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#") || l.startsWith("&")) continue;
            String[] p = l.split("\\s+");
            String w = p[0].equals("?") ? "?" : Jogo.simples(p[0]).split(" ")[0];
            int tipo = "MOVSI".indexOf(p[1]);
            if (tipo == 4) {
                ignoradas.add(w);
            } else {
                palavras.computeIfAbsent(w, k -> new TreeSet<>()).add(tipo * 1000 + Integer.parseInt(p[2]));
            }
        }
        int n = 0;
        for (String l : linhas("mapa")) {
            if (l.isEmpty()) continue;
            String[] p = l.split(",");
            int[][] m = new int[p.length][];
            for (int k = 0; k < p.length; k++) {
                int t = Integer.parseInt(p[k]);
                m[k] = new int[]{t / 1000000, t / 1000 % 1000, t % 1000};
            }
            mapa[++n] = m;
        }
        for (String l : linhas("avaliacao")) {
            if (l.isEmpty()) continue;
            int p = l.indexOf(' ');
            limites.add(new int[]{Integer.parseInt(l.substring(0, p))});
            avaliacoes.add(l.substring(p).trim());
        }
    }

    private static List<String> linhas(String nome) {
        List<String> r = new ArrayList<>();
        try (InputStream in = TextosColossal.class.getResourceAsStream("/colossal/" + nome + ".txt")) {
            if (in == null) throw new IllegalStateException("Falta o texto " + nome + ".");
            BufferedReader b = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l; (l = b.readLine()) != null; ) r.add(l);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return r;
    }

    private static void blocos(String nome, String[] destino) {
        int n = 0;
        List<String> atual = new ArrayList<>();
        for (String l : linhas(nome)) {
            if (l.startsWith("#")) {
                if (n > 0) destino[n] = junta(atual);
                n = Integer.parseInt(l.substring(1).trim());
                atual.clear();
            } else {
                atual.add(l.startsWith("*") ? " " + l.substring(1) : l);
            }
        }
        destino[n] = junta(atual);
    }

    private void leObjetos() {
        int n = 0;
        List<String> partes = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        List<String> todas = linhas("objetos");
        todas.add("#0");
        for (String l : todas) {
            if (l.startsWith("#")) {
                if (!atual.isEmpty()) partes.add(junta(atual));
                atual.clear();
                if (n > 0) objetos[n] = partes.toArray(new String[0]);
                partes.clear();
                n = Integer.parseInt(l.substring(1).trim());
            } else {
                if (l.startsWith("/")) {
                    if (!atual.isEmpty()) partes.add(junta(atual));
                    atual.clear();
                    atual.add(l.substring(1));
                } else {
                    // só tira o espaço do recuo (o original comia a primeira letra das linhas sem recuo)
                    atual.add(l.startsWith(" ") ? l.substring(1) : l);
                }
            }
        }
    }

    /** Junta as linhas quebradas do original em parágrafos; linha vazia ou recuada começa outro. */
    static String junta(List<String> linhas) {
        StringBuilder s = new StringBuilder();
        boolean quebra = true;
        for (String l : linhas) {
            if (l.trim().isEmpty() || l.trim().equals(">$<")) {
                quebra = true;
                continue;
            }
            boolean recuada = l.startsWith(" ");
            if (s.length() > 0) s.append(quebra || recuada ? '\n' : ' ');
            s.append(l.trim().replaceAll("\\s+", " "));
            quebra = recuada;
        }
        return s.toString();
    }
}

package br.aventuras.app.motor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guarda e devolve o estado. O mesmo método serve para salvar e para abrir:
 * {@code x = c.i("x", x)} grava o valor atual ou devolve o que estava guardado.
 */
public final class Cofre {
    private final Map<String, String> dados = new LinkedHashMap<>();
    private final boolean gravando;

    public Cofre() {
        gravando = true;
    }

    private Cofre(String texto) {
        gravando = false;
        for (String linha : texto.split("\n")) {
            int p = linha.indexOf('=');
            if (p > 0) dados.put(linha.substring(0, p), abre(linha.substring(p + 1)));
        }
    }

    public static Cofre de(String texto) {
        return new Cofre(texto);
    }

    public String texto() {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, String> e : dados.entrySet()) {
            s.append(e.getKey()).append('=').append(fecha(e.getValue())).append('\n');
        }
        return s.toString();
    }

    private static String fecha(String t) {
        return t.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n");
    }

    private static String abre(String t) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\\' && i + 1 < t.length()) {
                c = t.charAt(++i);
                s.append(c == 'n' ? '\n' : c);
            } else {
                s.append(c);
            }
        }
        return s.toString();
    }

    public String s(String nome, String v) {
        if (gravando) {
            dados.put(nome, v);
            return v;
        }
        String g = dados.get(nome);
        if (g == null) throw new IllegalArgumentException("Falta " + nome + " no jogo salvo.");
        return g;
    }

    public int i(String nome, int v) {
        return Integer.parseInt(s(nome, Integer.toString(v)));
    }

    public long l(String nome, long v) {
        return Long.parseLong(s(nome, Long.toString(v)));
    }

    public boolean b(String nome, boolean v) {
        return i(nome, v ? 1 : 0) != 0;
    }

    public void v(String nome, int[] a) {
        StringBuilder t = new StringBuilder();
        for (int x : a) t.append(t.length() == 0 ? "" : ",").append(x);
        String[] p = s(nome, t.toString()).split(",");
        if (p.length != a.length) throw new IllegalArgumentException("Tamanho errado em " + nome + ".");
        for (int k = 0; k < a.length; k++) a[k] = Integer.parseInt(p[k]);
    }

    public void v(String nome, boolean[] a) {
        int[] n = new int[a.length];
        for (int k = 0; k < n.length; k++) n[k] = a[k] ? 1 : 0;
        v(nome, n);
        for (int k = 0; k < n.length; k++) a[k] = n[k] != 0;
    }

    public void lista(String nome, List<String> itens) {
        int n = i(nome + ".n", itens.size());
        if (n < 0 || n > 100000) throw new IllegalArgumentException("Lista errada em " + nome + ".");
        List<String> nova = new ArrayList<>();
        for (int k = 0; k < n; k++) nova.add(s(nome + "." + k, gravando ? itens.get(k) : ""));
        itens.clear();
        itens.addAll(nova);
    }
}

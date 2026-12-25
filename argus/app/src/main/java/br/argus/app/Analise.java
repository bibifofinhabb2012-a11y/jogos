package br.argus.app;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Regras puras: problemas de acessibilidade, ordem de leitura e comparação de telas. */
final class Analise {
    static final String SEM_ROTULO = "Clicável sem rótulo";
    static final String IMAGEM = "Imagem clicável sem descrição";
    static final String PEQUENO = "Alvo menor que 48 dp";
    static final String REPETIDO = "Rótulo repetido";
    static final String SEM_DICA = "Campo sem dica nem rótulo";
    static final String VAZIA = "Tela sem nada para o leitor de tela";
    static final String[] TIPOS = {SEM_ROTULO, IMAGEM, PEQUENO, REPETIDO, SEM_DICA, VAZIA};

    private Analise() { }

    static String limpo(CharSequence s) {
        return s == null ? "" : s.toString().replaceAll("[\\s\\u00A0\\p{Cntrl}]+", " ").trim();
    }

    static String curto(String s, int max) { return s.length() <= max ? s : s.substring(0, max) + "..."; }

    /** Cada problema é {tipo, detalhe}. */
    static List<String[]> problemas(List<Item> itens) {
        List<String[]> r = new ArrayList<>();
        if (itens.isEmpty()) { r.add(new String[]{VAZIA, "nenhum elemento com texto ou ação"}); return r; }
        Map<String, Integer> rotulos = new LinkedHashMap<>();
        for (Item i : itens) {
            if (i.editavel) {
                if (i.semDica) r.add(new String[]{SEM_DICA, i.id.isEmpty() ? i.tipo : i.tipo + ", id " + i.id});
            } else if (i.clicavel && i.texto.isEmpty()) {
                r.add(new String[]{i.imagem ? IMAGEM : SEM_ROTULO, i.nomeParaProblema()});
            }
            if (!i.clicavel) continue;
            boolean baixo = i.altura < 47.5f && !i.cortadoAltura, estreito = i.largura < 47.5f && !i.cortadoLargura;
            // link no meio de um texto pode ser pequeno
            if ((baixo || estreito) && !i.link)
                r.add(new String[]{PEQUENO, i.nomeParaProblema() + ", " + Math.round(i.largura) + " por " + Math.round(i.altura) + " dp"});
            if (!i.texto.isEmpty() && !i.editavel) rotulos.merge(i.texto, 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> e : rotulos.entrySet())
            if (e.getValue() > 1) r.add(new String[]{REPETIDO, e.getValue() + " elementos clicáveis com o rótulo \"" + curto(e.getKey(), 80) + "\""});
        return r;
    }

    /** Ordem de leitura: a da árvore, respeitando os pares {antes, depois} que o app pediu. */
    static int[] ordenar(int n, List<int[]> pares) {
        List<List<Integer>> sai = new ArrayList<>();
        for (int i = 0; i < n; i++) sai.add(new ArrayList<>());
        int[] espera = new int[n], r = new int[n];
        for (int[] p : pares) if (p[0] != p[1]) { sai.get(p[0]).add(p[1]); espera[p[1]]++; }
        PriorityQueue<Integer> fila = new PriorityQueue<>();
        boolean[] foi = new boolean[n];
        for (int i = 0; i < n; i++) if (espera[i] == 0) fila.add(i);
        int k = 0, proximo = 0;
        while (k < n) {
            if (fila.isEmpty()) { // pedidos em círculo: solta o primeiro que sobrou
                while (foi[proximo]) proximo++;
                fila.add(proximo);
            }
            int i = fila.poll();
            if (foi[i]) continue;
            foi[i] = true;
            r[k++] = i;
            for (int d : sai.get(i)) if (--espera[d] == 0 && !foi[d]) fila.add(d);
        }
        return r;
    }

    /** De 0 a 1: quanto duas telas têm em comum, sem contar os números (relógio, placar). */
    static float semelhanca(Collection<String> a, Collection<String> b) {
        Set<String> x = semNumeros(a), y = semNumeros(b);
        if (x.isEmpty() && y.isEmpty()) return 1f;
        int comuns = 0;
        for (String s : x) if (y.contains(s)) comuns++;
        return comuns / (float) (x.size() + y.size() - comuns);
    }

    private static Set<String> semNumeros(Collection<String> c) {
        Set<String> r = new HashSet<>();
        for (String s : c) r.add(s.replaceAll("[0-9]+", "0"));
        return r;
    }
}

package br.argus.app;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** O que já se sabe do app em teste, e o texto do relatório. Sem classes do Android. */
final class Teste {
    private static final int LIMITE_LETRAS = 600_000, MUDANCAS_POR_TELA = 80;
    static final Locale BR = new Locale("pt", "BR");

    final String pacote, nome, pasta;
    private final String cabecalho;
    private final Date comeco;

    private static final class Tela { int numero, mudancas; Set<String> linhas; }

    private final List<Tela> telas = new ArrayList<>();
    private Tela atual;
    private final StringBuilder historia = new StringBuilder(), marcas = new StringBuilder();
    private boolean cheio;
    private int marcados;
    /** tipo -> detalhe -> telas onde apareceu */
    private final Map<String, Map<String, Set<Integer>>> achados = new LinkedHashMap<>();
    private String ultimoRegistro = "";

    Teste(String pacote, String nome, String pasta, String cabecalho, Date comeco) {
        this.pacote = pacote; this.nome = nome; this.pasta = pasta; this.cabecalho = cabecalho; this.comeco = comeco;
        for (String t : Analise.TIPOS) achados.put(t, new LinkedHashMap<>());
    }

    int telas() { return telas.size(); }
    int marcados() { return marcados; }
    int achados() { int n = 0; for (Map<?, ?> m : achados.values()) n += m.size(); return n; }

    private static String hora(Date d) { return new SimpleDateFormat("HH:mm:ss", BR).format(d); }

    private void contar(String linha) {
        if (cheio) return;
        if (historia.length() + linha.length() > LIMITE_LETRAS) {
            cheio = true;
            historia.append("O relatório ficou grande demais; daqui em diante só entram os problemas.\n");
            return;
        }
        historia.append(linha).append('\n');
    }

    /** Toast, anúncio, toque. Repetição seguida entra uma vez só. */
    void registrar(String oQue, String texto, Date quando) {
        String t = oQue + ": " + Analise.curto(texto, 500);
        if (t.equals(ultimoRegistro)) return;
        ultimoRegistro = t;
        contar(hora(quando) + " " + t);
    }

    /** Recebe uma leitura da tela; devolve true se houve novidade. */
    boolean leu(List<Item> itens, String titulo, boolean soRolou, Date quando) {
        Set<String> linhas = new LinkedHashSet<>();
        for (Item i : itens) linhas.add(Analise.curto(i.linha(), 1500));
        Tela melhor = null;
        float nota = 0;
        if (soRolou && atual != null) melhor = atual;
        else for (Tela t : telas) {
            float s = Analise.semelhanca(t.linhas, linhas);
            if (t == atual) s += 0.05f; // empate fica com a tela em que já se está
            if (s >= 0.6f && s > nota) { nota = s; melhor = t; }
        }
        boolean novidade = false;
        if (melhor == null) {
            Tela t = new Tela();
            t.numero = telas.size() + 1;
            t.linhas = linhas;
            telas.add(t);
            atual = t;
            ultimoRegistro = "";
            contar("\nTela " + t.numero + (titulo.isEmpty() ? "" : ", " + titulo) + ", às " + hora(quando));
            if (itens.isEmpty()) contar("Nada para o leitor de tela.");
            for (Item i : itens) contar(Analise.curto(i.linha(), 1500));
            contar("");
            novidade = true;
        } else {
            if (melhor != atual) {
                contar("\nTela " + melhor.numero + " de novo, às " + hora(quando));
                atual = melhor;
                ultimoRegistro = "";
                novidade = true;
            }
            List<String> entrou = menos(linhas, melhor.linhas), saiu = menos(melhor.linhas, linhas);
            if (!entrou.isEmpty() || !saiu.isEmpty()) {
                if (melhor.mudancas < MUDANCAS_POR_TELA) {
                    melhor.mudancas++;
                    if (!entrou.isEmpty()) contar(hora(quando) + (soRolou ? " Rolou e apareceu: " : " Apareceu: ") + String.join("; ", entrou));
                    if (!saiu.isEmpty() && !soRolou) contar(hora(quando) + " Sumiu: " + String.join("; ", saiu));
                    if (melhor.mudancas == MUDANCAS_POR_TELA) contar("Esta tela muda demais; as próximas mudanças dela não entram.");
                    novidade = true;
                }
                melhor.linhas = linhas;
            }
        }
        for (String[] p : Analise.problemas(itens)) {
            Set<Integer> onde = achados.get(p[0]).get(p[1]);
            if (onde == null) { achados.get(p[0]).put(p[1], onde = new LinkedHashSet<>()); novidade = true; }
            onde.add(atual.numero);
        }
        return novidade;
    }

    private static List<String> menos(Collection<String> a, Collection<String> b) {
        List<String> r = new ArrayList<>(a);
        r.removeAll(b);
        return r;
    }

    int proximaMarca() { return marcados + 1; }

    void marcar(String nota, String foco, String imagem, String semImagem, String arvore, Date quando) {
        marcados++;
        String onde = atual == null ? "" : ", na tela " + atual.numero;
        marcas.append("\nProblema marcado ").append(marcados).append(onde).append(", às ").append(hora(quando)).append('\n');
        marcas.append(nota.isEmpty() ? "Sem nota." : "Nota: " + nota).append('\n');
        if (!foco.isEmpty()) marcas.append("Último foco do leitor de tela: ").append(foco).append('\n');
        marcas.append(imagem == null ? "Sem captura: " + semImagem : "Captura: " + imagem).append('\n');
        marcas.append(arvore.isEmpty() ? "O app testado não estava na tela.\n" : "Árvore da tela:\n" + arvore);
        contar(hora(quando) + " Problema marcado " + marcados + (nota.isEmpty() ? "" : ": " + nota));
    }

    /** aviso: motivo de o relatório estar incompleto, ou vazio. */
    String relatorio(Date fim, String aviso) {
        StringBuilder s = new StringBuilder("Relatório de teste do Argus\n");
        s.append(cabecalho);
        SimpleDateFormat dia = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", BR);
        s.append("Começo: ").append(dia.format(comeco)).append('\n');
        s.append("Fim: ").append(dia.format(fim)).append('\n');
        if (!aviso.isEmpty()) s.append("Aviso: ").append(aviso).append('\n');
        s.append("\nResumo\n");
        s.append("Telas diferentes: ").append(telas.size()).append('\n');
        s.append("Problemas marcados por você: ").append(marcados).append('\n');
        s.append("Problemas achados pelo Argus: ").append(achados()).append('\n');
        for (Map.Entry<String, Map<String, Set<Integer>>> e : achados.entrySet())
            if (!e.getValue().isEmpty()) s.append(e.getKey()).append(": ").append(e.getValue().size()).append('\n');
        s.append("\nProblemas achados\n");
        if (achados() == 0) s.append("Nenhum.\n");
        for (Map.Entry<String, Map<String, Set<Integer>>> e : achados.entrySet())
            for (Map.Entry<String, Set<Integer>> p : e.getValue().entrySet()) {
                String n = p.getValue().toString().replaceAll("[\\[\\]]", "");
                s.append(e.getKey()).append(": ").append(p.getKey()).append(p.getValue().size() > 1 ? ". Telas " : ". Tela ").append(n).append('\n');
            }
        s.append("\nProblemas marcados\n");
        s.append(marcados == 0 ? "Nenhum.\n" : marcas.toString());
        s.append("\nO que aconteceu, na ordem\n").append(historia);
        return s.toString().replaceAll("\n{3,}", "\n\n");
    }

    /** Linha que é título no relatório, para a navegação por títulos do leitor de tela. */
    static boolean titulo(String linha) {
        return linha.equals("Relatório de teste do Argus") || linha.equals("Resumo") || linha.equals("Problemas achados")
            || linha.equals("Problemas marcados") || linha.equals("O que aconteceu, na ordem")
            || linha.matches("(Tela|Problema marcado) \\d+(,| de novo,).* às \\d\\d:\\d\\d:\\d\\d");
    }
}

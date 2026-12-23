package br.aventuras.app.motor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leitor de roteiros ScriptVox (.pro). Segue o dvscript 5.7 do DOSVOX e aceita o que os roteiros mais novos usam:
 * função com parâmetro, "ou" e "e" no "se", ":=" e comentário com duas barras.
 * O que é do Windows (janelas, internet, programas) não existe aqui: o roteiro é avisado e segue.
 */
public final class Roteiro extends Jogo {
    /** De onde vêm o roteiro e os arquivos ao lado dele. Quem usa o motor registra a sua. */
    public interface Biblioteca {
        Roteiro abre(String id);
    }

    public static Biblioteca biblioteca;

    private static final int LIMITE_PASSOS = 3_000_000;
    private static final Pattern ATRIBUI = Pattern.compile("^\\$?[\\p{L}_\\d]+\\s*(\\[[^\\]]*\\])?\\s*:?=.*");
    private static final Pattern CHAMA = Pattern.compile("^([\\p{L}_][\\p{L}\\d_]*)\\s*\\((.*)\\)$");

    /** Problema no roteiro, com linha e motivo. */
    private static final class Erro extends RuntimeException {
        Erro(String m) {
            super(m, null, false, false);
        }
    }

    private static final class Funcao {
        int comeco, fim;
        List<String> parametros = new ArrayList<>();
    }

    private final String id, titulo;
    private final List<String> linhas;
    private final Map<String, String> originais;
    private final Correcoes correcoes;
    private final Map<String, Integer> rotulos = new HashMap<>();
    private final Map<String, Funcao> funcoes = new HashMap<>();
    private final Map<Integer, Integer> senao = new HashMap<>(), fim = new HashMap<>();
    private final Map<String, Boolean> finais = new LinkedHashMap<>();
    private final boolean aventura, bussola;

    // ---- estado
    private int atual, leitura = -1;
    private final Map<String, String> vars = new TreeMap<>();
    private final Map<String, List<String>> listas = new TreeMap<>();
    /** Cada volta: linha; fim da função ou -1; número de laços; parâmetros e valores de antes. */
    private final Deque<String[]> voltas = new ArrayDeque<>();
    private final Deque<String> lacos = new ArrayDeque<>();
    private final Map<String, String> escritos = new TreeMap<>();
    private final Map<String, String[]> abertos = new TreeMap<>();
    private final List<String> menu = new ArrayList<>();
    private final Set<String> visitadas = new LinkedHashSet<>();
    private String status = "0", parte = "", esperaVar = "", esperaTipo = "", terminador = "", pergunta = "", esconde = "", padrao = "";
    private String mostrado = "", finalAgora = "";

    private final StringBuilder saida = new StringBuilder();
    private String avisados = "";

    /** @param arquivos os arquivos ao lado do roteiro, por nome, já em texto */
    public Roteiro(String id, String titulo, String nomeArquivo, String texto, Map<String, String> arquivos) {
        this.id = id;
        this.titulo = titulo;
        originais = new HashMap<>();
        for (Map.Entry<String, String> e : arquivos.entrySet()) originais.put(chaveArquivo(e.getKey()), e.getValue().replace("\r", ""));
        correcoes = Correcoes.de(nomeArquivo);
        List<String> l = new ArrayList<>();
        for (String x : texto.replace("\r", "").split("\n")) l.add(x.trim());
        linhas = correcoes.aplica(nomeArquivo, l);
        estrutura();
        int numeros = 0;
        for (String r : rotulos.keySet()) if (r.matches("\\d+")) numeros++;
        aventura = numeros >= 10;
        if (aventura) achaFinais();
        boolean b = false;
        for (String x : linhas) b |= x.matches("(?i)se .*\"#0#72\"\\s+desvia\\s+@norte");
        bussola = b;
    }

    // ---------------------------------------------------------------- leitura da estrutura

    private static String mai(String s) {
        return s.toUpperCase(Locale.ROOT);
    }

    private static boolean comentario(String l) {
        return l.isEmpty() || l.startsWith("*") || l.startsWith("//") || l.startsWith("@");
    }

    /** O "se" e o "enquanto" com o seu fim, os rótulos e as funções. */
    private void estrutura() {
        Deque<int[]> pilha = new ArrayDeque<>();
        Funcao f = null;
        for (int i = 0; i < linhas.size(); i++) {
            String l = linhas.get(i), m = mai(l).replaceAll("\\s+", " ");
            if (l.startsWith("@")) {
                rotulos.putIfAbsent(mai(l.substring(1).trim()), i);
                continue;
            }
            if (comentario(l)) continue;
            if (m.startsWith("FUNÇÃO ") || m.startsWith("FUNCAO ")) {
                Matcher c = CHAMA.matcher(l.substring(7).trim());
                f = new Funcao();
                f.comeco = i;
                f.fim = linhas.size();
                String nome = c.matches() ? c.group(1) : l.substring(7).trim();
                if (c.matches()) for (String p : c.group(2).split(",")) if (!p.trim().isEmpty()) f.parametros.add(chave(p.trim()));
                funcoes.put(mai(nome), f);
            } else if (m.equals("FIM FUNÇÃO") || m.equals("FIM FUNCAO")) {
                if (f != null) f.fim = i;
                f = null;
            } else if (m.startsWith("SE ") && seDeBloco(l.substring(3))) {
                pilha.push(new int[]{i, 0});
            } else if (m.equals("SENAO") || m.equals("SENÃO")) {
                if (!pilha.isEmpty() && pilha.peek()[1] == 0) senao.put(pilha.peek()[0], i);
                if (!pilha.isEmpty() && pilha.peek()[1] == 0) pilha.push(new int[]{i, 0, 1});
            } else if (m.equals("FIM SE")) {
                while (!pilha.isEmpty() && pilha.peek()[1] == 0) {
                    int[] p = pilha.pop();
                    fim.put(p[0], i);
                    if (p.length == 2) break;
                }
            } else if (m.startsWith("ENQUANTO ")) {
                pilha.push(new int[]{i, 1});
            } else if (m.startsWith("REPETE ")) {
                pilha.push(new int[]{i, 2});
            } else if (m.equals("FIM ENQUANTO") || m.equals("FIM REPETE")) {
                int tipo = m.endsWith("ENQUANTO") ? 1 : 2;
                Deque<int[]> guarda = new ArrayDeque<>();
                while (!pilha.isEmpty() && pilha.peek()[1] != tipo) guarda.push(pilha.pop());
                if (!pilha.isEmpty()) fim.put(pilha.pop()[0], i);
                else while (!guarda.isEmpty()) pilha.push(guarda.pop());
            }
        }
    }

    private boolean seDeBloco(String resto) {
        try {
            Leitor l = new Leitor(resto, true);
            condicao(l);
            return l.acabou();
        } catch (Erro e) {
            return false;
        }
    }

    private void achaFinais() {
        List<String> partes = new ArrayList<>();
        for (String r : rotulos.keySet()) if (r.matches("\\d+")) partes.add(r);
        partes.sort((a, b) -> Integer.parseInt(a) - Integer.parseInt(b));
        for (String p : partes) {
            boolean ganhou = false;
            for (int i = rotulos.get(p) + 1; i < linhas.size(); i++) {
                String m = mai(linhas.get(i));
                if (m.matches("(@\\d+|L[EÊ] |DESVIA |FUN).*")) break;
                if (m.contains("PARABÉNS")) ganhou = true;
                if (m.startsWith("TERMINA") || m.startsWith("FINALIZA")) {
                    finais.put(p, ganhou);
                    break;
                }
            }
        }
    }

    /** Desvios e chamadas para rótulos que não existem, para os testes e para o aviso ao abrir. */
    public List<String> desviosPerdidos() {
        List<String> r = new ArrayList<>();
        Pattern p = Pattern.compile("(?i)\\b(desvia|chama)\\s+@(\\S+)");
        for (int i = 0; i < linhas.size(); i++) {
            if (comentario(linhas.get(i))) continue;
            Matcher m = p.matcher(linhas.get(i));
            while (m.find()) if (!rotulos.containsKey(mai(m.group(2)))) r.add("linha " + (i + 1) + ", @" + m.group(2));
        }
        return r;
    }

    // ---------------------------------------------------------------- expressões

    private final class Leitor {
        final String s;
        final boolean seco;
        int p;

        Leitor(String s, boolean seco) {
            this.s = s;
            this.seco = seco;
            pula();
        }

        void pula() {
            while (p < s.length() && s.charAt(p) <= ' ') p++;
        }

        boolean acabou() {
            pula();
            return p >= s.length();
        }

        char ve() {
            pula();
            return p < s.length() ? s.charAt(p) : 0;
        }

        boolean come(String t) {
            pula();
            if (!s.regionMatches(true, p, t, 0, t.length())) return false;
            char u = t.charAt(t.length() - 1);
            int q = p + t.length();
            if (Character.isLetter(u) && q < s.length() && (Character.isLetterOrDigit(s.charAt(q)) || s.charAt(q) == '_')) return false;
            p = q;
            pula();
            return true;
        }

        void exige(String t) {
            if (!come(t)) throw new Erro("faltou " + t);
        }

        String resto() {
            pula();
            String r = s.substring(p);
            p = s.length();
            return r;
        }

        boolean comecaValor() {
            char c = ve();
            return c == '"' || c == '$' || c == '|' || c == '(' || c == '-' || c == '_' || Character.isLetterOrDigit(c);
        }

        String nome() {
            pula();
            int i = p;
            if (p < s.length() && s.charAt(p) == '$') p++;
            while (p < s.length() && (Character.isLetterOrDigit(s.charAt(p)) || s.charAt(p) == '_')) p++;
            if (p == i || p == i + 1 && s.charAt(i) == '$') throw new Erro("faltou o nome da variável");
            if (Character.isDigit(s.charAt(i))) throw new Erro("nome de variável começa com número");
            String n = s.substring(i, p);
            pula();
            return chave(n);
        }

        /** Nome, ou nome e posição: {chave, índice}; índice vazio é a variável e "+" é o fim da lista. */
        String[] variavel() {
            String n = nome();
            if (ve() != '[') return new String[]{n, ""};
            p++;
            if (ve() == ']') {
                p++;
                pula();
                return new String[]{n, "+"};
            }
            String v = valor();
            exige("]");
            return new String[]{n, v};
        }

        String aspas() {
            StringBuilder r = new StringBuilder();
            p++;
            while (p < s.length()) {
                char c = s.charAt(p++);
                if (c == '"') {
                    if (p < s.length() && s.charAt(p) == '"') p++;
                    else {
                        pula();
                        return r.toString();
                    }
                }
                r.append(c);
            }
            return r.toString(); // aspas que não fecharam: vale até o fim da linha
        }

        /** Texto, variável ou conta. */
        String valor() {
            char c = ve();
            if (c == '"') return aspas();
            if (Character.isLetter(c) || c == '$' || c == '_') {
                int i = p;
                String v = le(variavel(), seco);
                if (inteiro(v) == null) return v;
                p = i;
            }
            return Integer.toString(soma());
        }

        private int soma() {
            int a = produto();
            while (ve() == '+' || ve() == '-') {
                char o = s.charAt(p++);
                int b = produto();
                a = o == '+' ? a + b : a - b;
            }
            return a;
        }

        private int produto() {
            int a = fator();
            while (ve() == '*' && !s.startsWith("*=", p) || ve() == '/' || ve() == '%') {
                char o = s.charAt(p++);
                int b = fator();
                if (o != '*' && b == 0) {
                    if (seco) return 0;
                    throw new Erro("divisão por zero");
                }
                a = o == '*' ? a * b : o == '/' ? a / b : a % b;
            }
            return a;
        }

        private int fator() {
            char c = ve();
            if (c == '-') {
                p++;
                return -fator();
            }
            if (c == '(') {
                p++;
                int v = soma();
                exige(")");
                return v;
            }
            if (c == '|') {
                p++;
                String n = nome();
                exige("|");
                List<String> l = listas.get(n);
                return l == null ? -1 : l.size();
            }
            if (Character.isDigit(c)) {
                int v = 0;
                while (p < s.length() && Character.isDigit(s.charAt(p))) v = v * 10 + s.charAt(p++) - '0';
                return v;
            }
            if (Character.isLetter(c) || c == '$' || c == '_') {
                String v = le(variavel(), seco);
                Integer n = inteiro(v);
                if (n != null) return n;
                if (seco) return 0;
                throw new Erro("\"" + v + "\" não é número");
            }
            throw new Erro(c == 0 ? "faltou um valor" : "não entendi \"" + s.substring(p) + "\"");
        }

        int numero() {
            String v = valor();
            Integer n = inteiro(v);
            if (n != null) return n;
            if (seco) return 0;
            throw new Erro("\"" + v + "\" não é número");
        }
    }

    /** Variável de uma letra e variável longa ($nome) não se misturam. */
    private static String chave(String n) {
        String m = mai(n);
        if (!m.startsWith("$") && m.length() > 1) m = "$" + m;
        return m;
    }

    private static Integer inteiro(String v) {
        try {
            return v.isEmpty() || v.startsWith("+") ? null : Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String le(String[] v, boolean seco) {
        if (v[1].isEmpty()) return vars.getOrDefault(v[0], "");
        List<String> l = listas.get(v[0]);
        Integer i = inteiro(v[1]);
        if (l != null && i != null && i >= 0 && i < l.size()) return l.get(i);
        if (seco) return "";
        throw new Erro("posição inválida na lista: " + v[1]);
    }

    private void poe(String[] v, String valor) {
        if (v[1].isEmpty()) {
            vars.put(v[0], valor);
            return;
        }
        List<String> l = lista(v[0]);
        if (v[1].equals("+")) {
            l.add(valor);
            return;
        }
        Integer i = inteiro(v[1]);
        if (i == null || i < 0 || i >= l.size()) throw new Erro("posição inválida na lista: " + v[1]);
        l.set(i, valor);
    }

    private List<String> lista(String n) {
        List<String> l = listas.get(n);
        if (l == null) throw new Erro("a lista não existe");
        return l;
    }

    private static String compensa(String v) {
        String m = mai(v);
        return m.matches("\\d*") ? "000000000000000000000".substring(Math.min(21, m.length())) + m : m;
    }

    /** Testes ligados por "ou" e "e", da esquerda para a direita. */
    private boolean condicao(Leitor l) {
        boolean r = teste(l);
        while (true) {
            int i = l.p;
            boolean ou = l.come("ou");
            if (!ou && !l.come("e")) return r;
            try {
                boolean b = teste(l);
                r = ou ? r || b : r && b;
            } catch (Erro e) {
                l.p = i;
                return r;
            }
        }
    }

    private boolean teste(Leitor l) {
        boolean nega = l.come("não") || l.come("nao");
        String a = l.valor(), o = null;
        l.pula();
        for (String x : new String[]{"*=*", ">=", "<=", "==", "<>", "=*", "*=", "=", "<", ">"}) {
            if (l.s.startsWith(x, l.p)) {
                o = x;
                break;
            }
        }
        if (o == null) throw new Erro("faltou a comparação");
        l.p += o.length();
        String b = l.valor();
        int c = compensa(a).compareTo(compensa(b));
        boolean r;
        switch (o) {
            case "=": r = c == 0; break;
            case "<": r = c < 0; break;
            case ">": r = c > 0; break;
            case "<=": r = c <= 0; break;
            case ">=": r = c >= 0; break;
            case "<>": r = c != 0; break;
            case "==": r = a.equals(b); break;
            case "*=*": r = !b.isEmpty() && a.contains(b); break;
            case "=*": r = !b.isEmpty() && a.startsWith(b); break;
            default: r = !b.isEmpty() && a.endsWith(b);
        }
        return r != nega;
    }

    // ---------------------------------------------------------------- execução

    private void corre() {
        int passos = 0;
        try {
            while (jogando && esperaTipo.isEmpty()) {
                if (atual >= linhas.size()) {
                    termina();
                    break;
                }
                if (++passos > LIMITE_PASSOS) throw new Erro("o roteiro ficou dando voltas sem perguntar nada");
                linha(linhas.get(atual));
                if (esperaTipo.isEmpty()) atual++;
            }
        } catch (Erro e) {
            String l = atual < linhas.size() ? linhas.get(atual) : "";
            saida.append("\nO roteiro parou na linha ").append(atual + 1).append(": ").append(e.getMessage()).append(".\n").append(l);
            termina();
        }
        String t = saida.toString().replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").replaceAll("^\\n+", "");
        saida.setLength(0);
        // depois da ajuda ou de "opção inválida" a pergunta é a mesma: os nomes das teclas continuam valendo
        if (atual != leitura || t.toLowerCase(Locale.ROOT).contains("tecle ")) mostrado = t;
        leitura = atual;
        diz(t.isEmpty() ? "O jogo espera a sua resposta." : t);
    }

    private void termina() {
        jogando = false;
        esperaTipo = "";
        som("fim");
        marcaFinal();
    }

    private void marcaFinal() {
        Boolean ganhou = finais.get(parte);
        if (ganhou == null || finalAgora.equals(parte)) return;
        finalAgora = parte;
        som(ganhou ? "vitoria" : "morte");
    }

    private void linha(String l) {
        if (l.startsWith("@")) passa(mai(l.substring(1).trim()));
        if (comentario(l)) return;
        comando1(l);
    }

    /** Passou por um rótulo: anota a parte e vê se o app já sabe a resposta da pergunta que vem. */
    private void passa(String r) {
        if (r.equals("NOVATENTATIVA")) {
            visitadas.clear();
            parte = "";
            finalAgora = "";
        }
        if (aventura && r.matches("\\d+")) {
            mudou |= !r.equals(parte);
            esconde = "";
            pergunta = "";
            parte = r;
            visitadas.add(r);
        }
        Correcoes.Lembranca x = lembra(correcoes.esconde.get(r));
        if (x != null) esconde = x.tecla;
        x = lembra(correcoes.responde.get(r));
        if (x != null) {
            pergunta = x.tecla;
            saida.append('\n').append(x.frase).append('\n');
        }
    }

    private Correcoes.Lembranca lembra(List<Correcoes.Lembranca> l) {
        if (l != null) for (Correcoes.Lembranca x : l) if (x.visitada.isEmpty() || visitadas.contains(x.visitada)) return x;
        return null;
    }

    private void comando1(String l) {
        Matcher c = CHAMA.matcher(l);
        if (c.matches() && funcoes.containsKey(mai(c.group(1)))) {
            chamaFuncao(mai(c.group(1)), c.group(2));
            return;
        }
        int i = 0;
        while (i < l.length() && l.charAt(i) > ' ' && l.charAt(i) != '=' && l.charAt(i) != '"') i++;
        String cmd = mai(l.substring(0, i));
        String resto = l.substring(i).trim();
        if (!cmd.equals("SE") && ATRIBUI.matcher(l).matches() && !cmd.equals("SEJA")) {
            seja(l);
            return;
        }
        boolean ampersand = resto.endsWith("&");
        String sem = ampersand ? resto.substring(0, resto.length() - 1).trim() : resto;
        Leitor r = new Leitor(sem, false);
        switch (cmd) {
            case "SEJA": seja(resto); return;
            case "ESCREVE": escreve(r, !ampersand); return;
            case "FALA": if (!sem.isEmpty()) saida.append(junta(r)).append('\n'); return;
            case "LÊ": case "LE": le(r, ampersand); return;
            case "SE": se(resto); return;
            case "SENÃO": case "SENAO": vaiFim(); return;
            case "FIM": fimDe(mai(resto).replaceAll("\\s+", " ")); return;
            case "ENQUANTO": enquanto(resto); return;
            case "REPETE": repete(resto, false); return;
            case "DESVIA": desvia(resto); return;
            case "CHAMA":
                if (voltas.size() > 5000) throw new Erro("chamadas demais sem retorno");
                voltas.push(new String[]{Integer.toString(atual), "-1", "0"});
                vai(destino(resto));
                return;
            case "RETORNA":
                if (voltas.isEmpty()) throw new Erro("retorno sem chamada");
                volta();
                return;
            case "FUNÇÃO": case "FUNCAO": {
                Matcher f = CHAMA.matcher(resto);
                Funcao x = funcoes.get(mai(f.matches() ? f.group(1) : resto));
                atual = x == null ? linhas.size() : x.fim;
                return;
            }
            case "TERMINA":
                if (!resto.isEmpty() && !mai(resto).equals("MUDO")) saida.append(junta(r)).append('\n');
                termina();
                return;
            case "ACIONA":
                // fechar a própria janela é o jeito antigo de terminar
                if (mai(resto).contains("ALT+F4")) termina();
                else falta(cmd);
                return;
            case "SOMA": {
                String[] v = r.variavel();
                String antes = le(v, false);
                int n = r.numero();
                Matcher m = Pattern.compile("^(.*?)(-?\\d*)$", Pattern.DOTALL).matcher(antes);
                m.matches();
                Integer o = inteiro(m.group(2));
                poe(v, m.group(1) + ((o == null ? 0 : o) + n));
                return;
            }
            case "SUBTRAI": case "MULTIPLICA": case "DIVIDE": conta(cmd, r); return;
            case "CONCATENA": {
                String[] v = r.variavel();
                String t = le(v, false);
                if (r.come("lista")) {
                    List<String> x = lista(r.nome());
                    String s = r.acabou() ? "" : r.valor();
                    for (String y : x) t += s + y;
                } else {
                    t += r.valor();
                    if (!r.acabou()) r.valor();
                }
                sobra(r);
                poe(v, t);
                return;
            }
            case "COPIA": {
                String[] d = r.variavel();
                String o = le(r.variavel(), false);
                int a = Math.max(1, r.numero()), b = Math.min(o.length(), r.numero());
                poe(d, a > b ? "" : o.substring(a - 1, b));
                return;
            }
            case "SUBSTITUI": {
                String[] v = r.variavel();
                String a = r.valor(), b = r.valor();
                poe(v, a.isEmpty() ? le(v, false) : le(v, false).replace(a, b));
                return;
            }
            case "TROCA": {
                String[] v = r.variavel();
                String t = le(v, false), novo = r.valor();
                int a = Math.max(1, r.numero()), b = r.numero();
                a = Math.min(a, t.length() + 1);
                b = Math.max(a - 1, Math.min(b, t.length()));
                poe(v, t.substring(0, a - 1) + novo + t.substring(b));
                return;
            }
            case "SEPARA": {
                String v = r.valor(), n = r.nome(), s = r.valor();
                List<String> x = new ArrayList<>();
                while (!v.isEmpty()) {
                    int p = s.isEmpty() ? -1 : v.indexOf(s);
                    String e = p < 0 ? v : v.substring(0, p);
                    x.add(ampersand ? e : e.trim());
                    v = p < 0 ? "" : v.substring(p + s.length());
                }
                listas.put(n, x);
                return;
            }
            case "ANEXA": {
                List<String> a = lista(r.nome());
                a.addAll(new ArrayList<>(lista(r.nome())));
                return;
            }
            case "INSERE": case "RETIRA": {
                List<String> x = lista(r.nome());
                r.come("[");
                int n = r.numero();
                r.come("]");
                if (n < 0 || n >= x.size()) throw new Erro("posição inválida na lista: " + n);
                if (cmd.equals("INSERE")) x.add(n, r.valor());
                else x.remove(n);
                return;
            }
            case "PROCURA": procura(r); return;
            case "ORDENA": {
                List<String> x = lista(r.nome());
                String m = mai(r.resto());
                java.util.Comparator<String> k = m.contains("NUM") ? (a, b) -> Integer.compare(n0(a), n0(b)) : java.text.Collator.getInstance(Locale.forLanguageTag("pt-BR"))::compare;
                x.sort(m.contains("DECRESCENTE") ? k.reversed() : k);
                return;
            }
            case "DESTROI": listas.remove(r.nome()); return;
            case "ABRE": abre(r, ampersand); return;
            case "FECHA": abertos.remove(numeroArquivo(r)); return;
            case "CHECA": poe(r.variavel(), status); return;
            case "REMOVE": {
                String n = chaveArquivo(r.valor());
                boolean tem = conteudo(n) != null;
                if (!tem && !ampersand && !n.endsWith(".tab")) saida.append("Não havia o arquivo ").append(n).append(" para apagar.\n");
                escritos.put(n, "\0");
                return;
            }
            case "MENU": menu(r); return;
            case "BIPA": som("bipe"); return;
            case "TOCA": {
                String n = chaveArquivo(r.valor());
                if (originais.containsKey(n)) som("arquivo:" + n);
                return;
            }
            case "ESPERA": status = "0"; return;
            case "RANDOMIZA": case "TELA": case "COR": case "FUNDO": case "CURSOR": case "DEBUG": return;
            default: falta(cmd);
        }
    }

    private static int n0(String v) {
        Integer n = inteiro(v);
        return n == null ? 0 : n;
    }

    private void falta(String cmd) {
        if (!cmd.matches("(EXECUTA|CMD|INTERNET|CONECTA|SERVE|ACEITA|OBSERVA|DIGITA|CLICA|CAPTURA|TRANSFERE|JANELA|IP|MSAA|IMAGEM|SERIAL|RATO|MOUSE|BAIXA|CONVERTE|SPRITE"
                + "|SQL|MCI|BUSCA|DIR|RENOMEIA|REPLICA|ACIONA|AJUDA|HELP)")) throw new Erro("não conheço o comando " + cmd.toLowerCase(Locale.ROOT));
        status = "1";
        if (avisados.contains(" " + cmd + " ")) return;
        avisados += " " + cmd + " ";
        saida.append("O comando ").append(cmd.toLowerCase(Locale.ROOT)).append(" só existe no Windows. O roteiro segue sem ele.\n");
    }

    private static void sobra(Leitor r) {
        if (!r.acabou()) throw new Erro("sobrou \"" + r.resto() + "\"");
    }

    private void seja(String l) {
        Leitor r = new Leitor(l, false);
        String[] v = r.variavel();
        if (r.ve() == ':') r.p++;
        if (r.ve() == '=') r.p++;
        if (r.ve() == '[') {
            r.p++;
            List<String> x = new ArrayList<>();
            while (!r.acabou() && r.ve() != ']') {
                x.add(r.valor());
                if (r.ve() == ',') r.p++;
                else break;
            }
            r.exige("]");
            listas.put(v[0], x);
            return;
        }
        String m = mai(r.s.substring(Math.min(r.p, r.s.length())).trim());
        Calendar c = Calendar.getInstance();
        String x;
        if (m.equals("DATA")) x = String.format(Locale.ROOT, "%1$td/%1$tm/%1$tY", c);
        else if (m.equals("HORA")) x = String.format(Locale.ROOT, "%1$tH:%1$tM:%1$tS", c);
        else if (m.equals("DIA")) x = new String[]{"Domingo", "Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado"}[c.get(Calendar.DAY_OF_WEEK) - 1];
        else if (m.equals("TEMPO")) x = Integer.toString((int) (System.currentTimeMillis() / 10 % 8640000));
        else if (m.startsWith("TAMANHO ") && r.come("tamanho")) x = Integer.toString(r.valor().length());
        else if (m.startsWith("MAIUSC ") && r.come("maiusc")) x = mai(r.valor());
        else if (m.startsWith("TRIM ") && r.come("trim")) x = r.valor().trim();
        else if (m.startsWith("RAND ") && r.come("rand")) {
            int n = r.numero();
            x = Integer.toString(n < 1 ? 0 : sorte.ate(n));
        } else if (m.startsWith("POS ") && r.come("pos")) {
            String busca = r.valor(), onde = r.valor();
            x = Integer.toString(busca.isEmpty() ? 0 : onde.indexOf(busca) + 1);
        } else if (m.startsWith("PALAVRA ") && r.come("palavra")) {
            int n = r.numero();
            String[] p = r.valor().trim().split("\\s+");
            x = n >= 1 && n <= p.length ? p[n - 1] : "";
        } else x = r.valor();
        sobra(r);
        poe(v, x);
    }

    private void conta(String cmd, Leitor r) {
        String[] v = r.variavel();
        Integer a = inteiro(le(v, false));
        if (a == null) throw new Erro("a variável não tem um número");
        int b = r.numero();
        if (cmd.equals("SUBTRAI")) poe(v, Integer.toString(a - b));
        else if (cmd.equals("MULTIPLICA")) poe(v, Integer.toString(a * b));
        else {
            if (b == 0) throw new Erro("divisão por zero");
            if (!r.acabou()) poe(r.variavel(), Integer.toString(a % b));
            poe(v, Integer.toString(a / b));
        }
        sobra(r);
    }

    private void procura(Leitor r) {
        String[] d = r.variavel();
        List<String> x = lista(r.nome());
        r.come("[");
        int i = Math.max(0, r.numero());
        r.come("]");
        String b = r.valor(), m = mai(r.resto());
        boolean parcial = m.contains("PARCIAL"), igual = m.contains("MAIUSC");
        int achou = -1;
        for (; i < x.size() && achou < 0; i++) {
            String s = igual ? mai(x.get(i)) : x.get(i), k = igual ? mai(b) : b;
            if (parcial ? s.contains(k) : s.equals(k)) achou = i;
        }
        poe(d, Integer.toString(achou));
    }

    private String junta(Leitor r) {
        StringBuilder t = new StringBuilder();
        while (r.comecaValor()) {
            t.append(r.valor());
            if (r.ve() == ',') {
                t.append(' ');
                r.p++;
            }
        }
        sobra(r);
        return t.toString();
    }

    private void escreve(Leitor r, boolean pula) {
        status = "0";
        if (r.ve() == '#') {
            String[] a = abertos.get(numeroArquivo(r));
            if (a == null) throw new Erro("o arquivo não está aberto");
            String c = conteudo(a[0]);
            escritos.put(a[0], (c == null ? "" : c) + junta(r) + (pula ? "\n" : ""));
            return;
        }
        // "mudo" só aparece na tela do DOSVOX, sem voz: aqui o texto é um só, então fica de fora
        boolean mudo = r.come("mudo");
        String t;
        if (r.come("lista")) {
            t = String.join(pula ? "\n" : "", listas.getOrDefault(r.nome(), new ArrayList<>()));
            sobra(r);
        } else {
            t = junta(r);
        }
        if (mudo || !pergunta.isEmpty()) return;
        if (!esconde.isEmpty()) {
            Matcher m = Pattern.compile("(?i)\\btecle (\\S)").matcher(t);
            if (m.find() && esconde.contains(m.group(1))) return;
        }
        saida.append(t).append(pula ? "\n" : "");
    }

    // ---------------------------------------------------------------- desvios e blocos

    private void se(String resto) {
        Leitor l = new Leitor(resto, false);
        boolean v = condicao(l);
        String c = l.resto();
        if (!c.isEmpty()) {
            if (v) comando1(c);
            return;
        }
        if (v) return;
        Integer d = senao.containsKey(atual) ? senao.get(atual) : fim.get(atual);
        if (d == null) throw new Erro("faltou o fim se");
        atual = d;
    }

    private void vaiFim() {
        Integer d = fim.get(atual);
        if (d == null) throw new Erro("faltou o fim se");
        atual = d;
    }

    private void enquanto(String resto) {
        Leitor l = new Leitor(resto, false);
        boolean v = condicao(l);
        sobra(l);
        if (v) {
            empilha();
            return;
        }
        if (fim.get(atual) == null) throw new Erro("faltou o fim enquanto");
        atual = fim.get(atual);
    }

    private void repete(String resto, boolean continua) {
        Leitor l = new Leitor(resto, false);
        String[] v = l.variavel();
        int n = continua ? n0(le(v, false)) : 0;
        int max = l.numero();
        poe(v, Integer.toString(n + 1));
        if (n + 1 <= max) {
            empilha();
            return;
        }
        if (fim.get(atual) == null) throw new Erro("faltou o fim repete");
        atual = fim.get(atual);
    }

    private void empilha() {
        // quem sai de um laço com desvio deixa a volta para trás, como no original
        if (lacos.size() > 500) lacos.removeLast();
        lacos.push(Integer.toString(atual));
    }

    private void fimDe(String oque) {
        switch (oque) {
            case "SE":
                return;
            case "ENQUANTO": case "REPETE": {
                Integer alvo = null;
                while (!lacos.isEmpty()) {
                    int x = Integer.parseInt(lacos.pop());
                    if (fim.getOrDefault(x, -1) == atual) {
                        alvo = x;
                        break;
                    }
                }
                if (alvo == null) throw new Erro("fim de repetição sem começo");
                if (oque.equals("ENQUANTO")) atual = alvo - 1;
                else {
                    atual = alvo;
                    repete(linhas.get(alvo).substring(6).trim(), true);
                }
                return;
            }
            case "FUNÇÃO": case "FUNCAO":
                if (voltas.isEmpty()) throw new Erro("fim de função sem chamada");
                volta();
                return;
            default:
                throw new Erro("não entendi fim " + oque.toLowerCase(Locale.ROOT));
        }
    }

    private int destino(String resto) {
        String r = resto.startsWith("@") ? resto.substring(1).trim() : null;
        if (r == null) {
            Leitor l = new Leitor(resto, false);
            r = l.valor();
            sobra(l);
            if (r.startsWith("@")) r = r.substring(1);
        }
        Integer i = rotulos.get(mai(r));
        if (i == null) throw new Erro("não existe o rótulo @" + r);
        return i;
    }

    private void desvia(String resto) {
        int d = destino(resto);
        // sair de uma função com desvio desfaz a chamada
        while (!voltas.isEmpty()) {
            int fimF = Integer.parseInt(voltas.peek()[1]);
            if (fimF < 0) break;
            boolean dentro = false;
            for (Funcao f : funcoes.values()) dentro |= f.fim == fimF && d >= f.comeco && d <= f.fim;
            if (dentro) break;
            volta();
        }
        vai(d);
    }

    /** Fica no rótulo; a execução passa por ele (e o anota) antes da linha seguinte. */
    private void vai(int d) {
        atual = d - 1;
    }

    private void chamaFuncao(String nome, String argumentos) {
        Funcao f = funcoes.get(nome);
        if (voltas.size() > 5000) throw new Erro("chamadas demais sem retorno");
        if (nome.startsWith("FINALIZA")) marcaFinal();
        List<String> v = new ArrayList<>();
        Leitor l = new Leitor(argumentos, false);
        while (!l.acabou()) {
            v.add(l.valor());
            if (l.ve() == ',') l.p++;
            else break;
        }
        sobra(l);
        List<String> g = new ArrayList<>();
        g.add(Integer.toString(atual));
        g.add(Integer.toString(f.fim));
        g.add("0");
        for (int i = 0; i < f.parametros.size(); i++) {
            String p = f.parametros.get(i);
            g.add(p);
            g.add(vars.getOrDefault(p, ""));
        }
        for (int i = 0; i < f.parametros.size(); i++) vars.put(f.parametros.get(i), i < v.size() ? v.get(i) : "");
        voltas.push(g.toArray(new String[0]));
        atual = f.comeco;
    }

    private void volta() {
        String[] g = voltas.pop();
        for (int i = 3; i + 1 < g.length; i += 2) vars.put(g[i], g[i + 1]);
        atual = Integer.parseInt(g[0]);
    }

    // ---------------------------------------------------------------- arquivos

    /** Caminho do Windows vira o nome do arquivo, sem maiúsculas: ele fica ao lado do roteiro. */
    static String chaveArquivo(String n) {
        String s = n.replace('/', '\\');
        return s.substring(s.lastIndexOf('\\') + 1).trim().toLowerCase(Locale.ROOT);
    }

    private String conteudo(String n) {
        String e = escritos.get(n);
        if (e != null) return e.equals("\0") ? null : e;
        String o = originais.get(n);
        // nome com espaço no roteiro e com traço no arquivo, ou o contrário
        if (o == null) for (Map.Entry<String, String> x : originais.entrySet()) if (simples(x.getKey()).equals(simples(n))) return x.getValue();
        return o;
    }

    private String numeroArquivo(Leitor r) {
        r.exige("#");
        String n = r.ve() >= '0' && r.ve() <= '9' ? String.valueOf(r.s.charAt(r.p++)) : r.valor();
        r.pula();
        if (!n.matches("\\d")) throw new Erro("número de arquivo inválido");
        return n;
    }

    private void abre(Leitor r, boolean aumenta) {
        String n = numeroArquivo(r), a = chaveArquivo(r.valor());
        if (a.isEmpty()) throw new Erro("faltou o nome do arquivo");
        String c = conteudo(a);
        if (c == null && !aumenta) {
            status = "1";
            throw new Erro("falta o arquivo " + a + " ao lado do roteiro. Abra a pasta inteira ou um zip com ele");
        }
        if (c == null) escritos.put(a, "");
        status = "0";
        abertos.put(n, new String[]{a, "0"});
    }

    /** Uma linha do arquivo, ou nulo no fim. */
    private String leArquivo(String num) {
        String[] a = abertos.get(num);
        if (a == null) throw new Erro("o arquivo não está aberto");
        String c = conteudo(a[0]);
        int p = Integer.parseInt(a[1]);
        if (c == null || p >= c.length()) return null;
        int f = c.indexOf('\n', p);
        if (f < 0) f = c.length();
        a[1] = Integer.toString(f + 1);
        return c.substring(p, f);
    }

    // ---------------------------------------------------------------- leitura do teclado

    private void le(Leitor r, boolean tecla) {
        status = "0";
        if (r.acabou()) {
            pede("CONTINUA", "");
            return;
        }
        if (r.ve() == '#') {
            String n = numeroArquivo(r);
            if (r.come("lista")) {
                String v = r.nome(), fimL = r.acabou() ? "" : r.valor(), l;
                List<String> x = new ArrayList<>();
                while ((l = leArquivo(n)) != null && !(l.equals(fimL) && !fimL.isEmpty())) x.add(l);
                listas.put(v, x);
                return;
            }
            String[] v = r.variavel();
            String l = leArquivo(n);
            if (l == null) status = "1";
            poe(v, l == null ? "" : l);
            return;
        }
        boolean edita = r.come("edita");
        if (!edita && !r.come("mudo")) r.come("senha");
        if (r.come("lista")) {
            String v = r.nome();
            listas.put(v, new ArrayList<>());
            terminador = r.acabou() ? "" : r.valor();
            pede("LISTA", v);
            return;
        }
        String[] v = r.variavel();
        sobra(r);
        padrao = edita ? le(v, false) : "";
        if (tecla && !pergunta.isEmpty()) {
            poe(v, pergunta);
            pergunta = "";
            return;
        }
        pede(tecla ? "TECLA" : "LINHA", v[1].isEmpty() ? v[0] : v[0] + "\n" + v[1]);
    }

    private void menu(Leitor r) {
        if (r.come("cria")) {
            menu.clear();
        } else if (r.come("adiciona")) {
            menu.add(r.valor());
        } else if (r.come("termina")) {
            menu.clear();
        } else if (r.come("executa")) {
            String a = r.nome(), b = r.nome(), c = r.nome();
            pede("MENU", a + "\n" + b + "\n" + c);
        } else throw new Erro("não entendi o menu");
    }

    private void pede(String tipo, String var) {
        esperaTipo = tipo;
        esperaVar = var;
        espera = tipo.equals("LINHA") || tipo.equals("LISTA") ? Espera.TEXTO : Espera.TECLA;
    }

    @Override protected void comeca() {
        vars.put("$VERSAO", "5.7");
        corre();
    }

    @Override protected void executa(String texto) {
        String[] v = esperaVar.split("\n");
        switch (esperaTipo) {
            case "TECLA": {
                String t = tecla(texto);
                if (t == null) {
                    diz("Não entendi. " + resumoOpcoes());
                    return;
                }
                poe(new String[]{v[0], v.length > 1 ? v[1] : ""}, t);
                break;
            }
            case "MENU": {
                String t = simples(texto);
                int achou = -1;
                Integer n = inteiro(texto.trim());
                if (n != null && n >= 1 && n <= menu.size()) achou = n - 1;
                for (int i = 0; i < menu.size() && achou < 0; i++) if (simples(menu.get(i)).equals(t)) achou = i;
                boolean esc = t.equals("esc") || t.equals("sair") || texto.trim().equals("#27");
                if (achou < 0 && !esc) {
                    diz("Não entendi. " + resumoOpcoes());
                    return;
                }
                vars.put(v[0], Integer.toString(achou + 1));
                vars.put(v[1], esc ? "#27" : "#13");
                vars.put(v[2], achou < 0 ? "" : menu.get(achou));
                break;
            }
            case "LISTA":
                if (!texto.equals(terminador)) {
                    listas.get(v[0]).add(texto);
                    diz("Anotado. Mande " + (terminador.isEmpty() ? "vazio" : terminador) + " para acabar.");
                    return;
                }
                break;
            case "LINHA":
                poe(new String[]{v[0], v.length > 1 ? v[1] : ""}, texto);
                break;
            default:
        }
        esperaTipo = "";
        atual++;
        corre();
    }

    private String resumoOpcoes() {
        StringBuilder s = new StringBuilder("Opções: ");
        List<Acao> l = acoes();
        for (int i = 0; i < l.size(); i++) s.append(i == 0 ? "" : "; ").append(l.get(i).rotulo);
        return s.append('.').toString();
    }

    // ---------------------------------------------------------------- teclas com nome

    private static final String[][] ESPECIAIS = {
            {"#0#72", "Seta para cima", "cima", "norte"}, {"#0#80", "Seta para baixo", "baixo", "sul"},
            {"#0#75", "Seta para a esquerda", "esquerda", "oeste"}, {"#0#77", "Seta para a direita", "direita", "leste"},
            {"#13", "Enter", "enter", "entrar"}, {"#0#60", "Ouvir a situação de novo", "f2", "olhar"},
            {"#0#61", "Ouvir as opções de novo", "f3", "opcoes"}, {"#0#59", "Ajuda do roteiro", "f1", "ajuda"}, {"#27", "Terminar", "esc", "sair"}};
    private static final String[] NUMEROS = {"zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove"};

    /** As teclas que o roteiro compara depois desta leitura: tecla e rótulo para onde leva. */
    private Map<String, String> teclas() {
        Map<String, String> r = new LinkedHashMap<>();
        if (!esperaTipo.equals("TECLA")) return r;
        String v = esperaVar.split("\n")[0];
        Pattern p = Pattern.compile((v.startsWith("$") ? "\\$?" + Pattern.quote(v.substring(1)) : "(?<![\\p{L}\\d_$])" + Pattern.quote(v))
                + "\\s*==?\\s*\"([^\"]+)\"(?:\\s+(?:desvia|chama)\\s+@(\\S+))?", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        for (int i = atual + 1; i < linhas.size(); i++) {
            String l = linhas.get(i), m = mai(l);
            if (m.matches("(L[EÊ]|FUNÇÃO|FUNCAO|CHAMA|RETORNA)(\\s.*)?")) break;
            if (!m.startsWith("SE ")) continue;
            Matcher x = p.matcher(l);
            while (x.find()) {
                String t = x.group(1).startsWith("#") ? x.group(1) : x.group(1).toLowerCase(Locale.ROOT);
                if (esconde.contains(t)) continue;
                if (t.length() == 1 || t.startsWith("#")) r.putIfAbsent(t, x.group(2) == null ? "" : mai(x.group(2)));
            }
        }
        if (r.containsKey("s") && !r.containsKey("n")) r.put("n", "");
        if (r.containsKey("n") && !r.containsKey("s")) r.put("s", "");
        return r;
    }

    private String nomeDaTecla(String t, String alvo) {
        String n = correcoes.nomes.get(alvo);
        if (n == null) n = correcoes.nomes.get(t);
        if (n != null) return n;
        if (bussola && t.startsWith("#0#") && alvo.matches("NORTE|SUL|LESTE|OESTE")) return maiuscula(alvo.toLowerCase(Locale.ROOT));
        for (String[] e : ESPECIAIS) {
            if (!e[0].equals(t)) continue;
            if (t.equals("#13") && alvo.equals("NOVATENTATIVA")) return "Jogar de novo";
            return e[1];
        }
        if (t.equals("s")) return "Sim";
        if (t.equals("n")) return "Não";
        n = doTexto(t);
        if (n != null) return t.toUpperCase(Locale.ROOT) + ", " + n;
        String c = t.toUpperCase(Locale.ROOT);
        return alvo.length() < 3 || alvo.matches("\\d+") ? "Tecla " + c : c + ", " + alvo.toLowerCase(Locale.ROOT);
    }

    /** A frase do próprio roteiro que explica a tecla: "se quiser entrar, tecle 1" ou "tecle A, para ouvir". */
    private String doTexto(String t) {
        String s = mostrado.replaceAll("[ \\t]+", " ");
        Matcher m = Pattern.compile("(?i)\\btecle\\s+(\\S)(?![\\p{L}\\d])").matcher(s);
        List<int[]> marcas = new ArrayList<>();
        while (m.find()) marcas.add(new int[]{m.start(), m.end()});
        for (int k = 0; k < marcas.size(); k++) {
            int[] a = marcas.get(k);
            String tecla = s.substring(a[1] - 1, a[1]);
            if (tecla.equalsIgnoreCase(t)) {
                int de = k > 0 ? marcas.get(k - 1)[1] : 0;
                Matcher f0 = Pattern.compile("(\\n|[.!?:]) ?\\n").matcher(s.substring(0, a[0]));
                while (k == 0 && f0.find()) de = f0.end();
                String f = limpa(s.substring(de, a[0]));
                if (f.length() < 6) {
                    int ate = k + 1 < marcas.size() ? marcas.get(k + 1)[0] : s.length();
                    f = limpa(s.substring(a[1], ate).replaceAll("(?i)\\s+ou\\s*$", ""));
                }
                if (f.length() >= 3 && f.length() <= 300) return f;
            }
        }
        return null;
    }

    private static String limpa(String f) {
        return f.replaceAll("\\s+", " ").replaceAll("^[\\s,.;:!-]+", "").replaceAll("[\\s,;:.]+$", "").trim();
    }

    /** Do que a pessoa escreveu, falou ou tocou para o código que o roteiro compara; nulo se não deu. */
    private String tecla(String texto) {
        String b = texto.trim();
        if (b.matches("#(0#)?\\d+")) return b;
        if (b.isEmpty()) return "#13";
        String s = simples(b);
        Map<String, String> t = teclas();
        if (b.length() == 1) {
            String c = b.toLowerCase(Locale.ROOT);
            if (bussola && !t.containsKey(c)) {
                int i = "nslo".indexOf(c);
                if (i >= 0) return new String[]{"#0#72", "#0#80", "#0#77", "#0#75"}[i];
            }
            return c;
        }
        if (s.equals("sim") || s.equals("nao")) return s.substring(0, 1);
        if (s.equals("repetir") && t.containsKey("r")) return "r";
        s = s.replaceFirst("^(tecla|opcao|numero|ir para o|ir para) ", "");
        for (int i = 0; i < 10; i++) if (s.equals(NUMEROS[i]) || s.equals(String.valueOf(i))) return String.valueOf(i);
        for (Map.Entry<String, String> e : t.entrySet()) if (simples(nomeDaTecla(e.getKey(), e.getValue())).equals(s)) return e.getKey();
        for (String[] e : ESPECIAIS) if (e[2].equals(s) || e[3].equals(s) || simples(e[1]).equals(s)) return e[0];
        String achou = null;
        if (s.length() >= 3) {
            for (Map.Entry<String, String> e : t.entrySet()) {
                if (!simples(nomeDaTecla(e.getKey(), e.getValue())).contains(s)) continue;
                if (achou != null) return null;
                achou = e.getKey();
            }
        }
        return achou;
    }

    // ---------------------------------------------------------------- o que a tela mostra

    @Override public List<Acao> acoes() {
        List<Acao> r = new ArrayList<>(), depois = new ArrayList<>();
        if (acabou()) return r;
        if (esperaTipo.equals("CONTINUA")) r.add(new Acao("Continuar", "#13"));
        if (esperaTipo.equals("MENU")) {
            for (int i = 0; i < menu.size(); i++) r.add(new Acao(menu.get(i), Integer.toString(i + 1)));
            r.add(new Acao("Terminar", "#27"));
        }
        for (Map.Entry<String, String> e : teclas().entrySet()) {
            Acao a = new Acao(nomeDaTecla(e.getKey(), e.getValue()), e.getKey());
            (e.getKey().matches("#0#(59|60|61)|#27") ? depois : r).add(a);
        }
        depois.sort((a, b) -> ordem(a.comando) - ordem(b.comando));
        r.addAll(depois);
        if (r.isEmpty() && esperaTipo.equals("TECLA")) r.add(new Acao("Enter", "#13"));
        return r;
    }

    private static int ordem(String t) {
        for (int i = 0; i < ESPECIAIS.length; i++) if (ESPECIAIS[i][0].equals(t)) return i;
        return -1;
    }

    /** O que já vem escrito no campo, no "lê edita". */
    public String padrao() {
        return esperaTipo.equals("LINHA") ? padrao : "";
    }

    /** Livro-jogo com partes numeradas: tem mapa de finais e "voltar uma escolha". */
    public boolean aventura() {
        return aventura;
    }

    /** Parte onde há final: verdadeiro se é vitória. */
    public Map<String, Boolean> finais() {
        return finais;
    }

    /** Parte do final alcançado nesta partida, ou vazio. */
    public String finalAgora() {
        return finalAgora;
    }

    public String parte() {
        return parte;
    }

    @Override public boolean temBussola() {
        return bussola;
    }

    @Override public boolean temCimaBaixo() {
        return false;
    }

    @Override public String id() {
        return id;
    }

    @Override public String titulo() {
        return titulo;
    }

    @Override public String lugar() {
        return acabou() ? "Fim da partida" : !aventura ? titulo : parte.isEmpty() ? "Começo" : "Parte " + parte;
    }

    @Override public int pontos() {
        return 0;
    }

    /** Zero: este jogo não conta pontos do jeito dos outros dois. */
    @Override public int maximo() {
        return 0;
    }

    @Override public String ambiente() {
        return bussola ? "caverna" : "silencio";
    }

    @Override public boolean temDiagonais() {
        return false;
    }

    @Override public int salaIgual() {
        return 0;
    }

    @Override protected void troca(Cofre c) {
        int marca = c.i("roteiro", linhas.hashCode());
        if (marca != linhas.hashCode()) throw new IllegalArgumentException("O roteiro mudou depois que este ponto foi salvo.");
        atual = c.i("atual", atual);
        leitura = c.i("leitura", leitura);
        status = c.s("status", status);
        parte = c.s("parte", parte);
        esperaVar = c.s("esperaVar", esperaVar);
        esperaTipo = c.s("esperaTipo", esperaTipo);
        terminador = c.s("terminador", terminador);
        pergunta = c.s("pergunta", pergunta);
        esconde = c.s("esconde", esconde);
        padrao = c.s("padrao", padrao);
        mostrado = c.s("mostrado", mostrado);
        finalAgora = c.s("final", finalAgora);
        mapa(c, "vars", vars);
        mapa(c, "escritos", escritos);
        c.lista("menu", menu);
        colecao(c, "visitadas", visitadas);
        colecao(c, "lacos", lacos);
        List<String> l = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : listas.entrySet()) {
            l.add(e.getKey());
            l.add(Integer.toString(e.getValue().size()));
            l.addAll(e.getValue());
        }
        c.lista("listas", l);
        listas.clear();
        for (int i = 0; i + 1 < l.size(); ) {
            int n = Integer.parseInt(l.get(i + 1));
            listas.put(l.get(i), new ArrayList<>(l.subList(i + 2, i + 2 + n)));
            i += 2 + n;
        }
        l.clear();
        for (Map.Entry<String, String[]> e : abertos.entrySet()) {
            l.add(e.getKey());
            l.add(e.getValue()[0]);
            l.add(e.getValue()[1]);
        }
        c.lista("abertos", l);
        abertos.clear();
        for (int i = 0; i + 2 < l.size(); i += 3) abertos.put(l.get(i), new String[]{l.get(i + 1), l.get(i + 2)});
        l.clear();
        for (String[] v : voltas) {
            l.add(Integer.toString(v.length));
            l.addAll(java.util.Arrays.asList(v));
        }
        c.lista("voltas", l);
        voltas.clear();
        for (int i = 0; i < l.size(); ) {
            int n = Integer.parseInt(l.get(i));
            voltas.addLast(l.subList(i + 1, i + 1 + n).toArray(new String[0]));
            i += 1 + n;
        }
    }

    private static void mapa(Cofre c, String nome, Map<String, String> m) {
        List<String> l = new ArrayList<>();
        for (Map.Entry<String, String> e : m.entrySet()) {
            l.add(e.getKey());
            l.add(e.getValue());
        }
        c.lista(nome, l);
        m.clear();
        for (int i = 0; i + 1 < l.size(); i += 2) m.put(l.get(i), l.get(i + 1));
    }

    private static void colecao(Cofre c, String nome, java.util.Collection<String> x) {
        List<String> l = new ArrayList<>(x);
        c.lista(nome, l);
        x.clear();
        x.addAll(l);
    }
}

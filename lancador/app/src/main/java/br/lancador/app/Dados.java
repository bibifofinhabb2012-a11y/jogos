package br.lancador.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * O que fica guardado: as telas, em ordem; em cada tela, os itens (app ou pasta); em cada pasta, os apps.
 * Um app é guardado pelo componente ("pacote/atividade"). Tudo num arquivo JSON (files/telas.json).
 * Cada mudança guarda antes uma cópia para "Desfazer" (até 30).
 */
class Dados {
    static class Item {
        String tipo;          // "app" ou "pasta"
        String comp;          // app: pacote/atividade
        String nome;          // pasta: nome
        final List<Item> apps = new ArrayList<>(); // pasta: os apps
        int fixo = -1;        // 2.29: item de tela fixo numa casa (posição na lista, a partir de 0); -1 = solto

        static Item app(String comp) { Item i = new Item(); i.tipo = "app"; i.comp = comp; return i; }
        static Item pasta(String nome) { Item i = new Item(); i.tipo = "pasta"; i.nome = nome; return i; }
        boolean ePasta() { return "pasta".equals(tipo); }
    }

    static class Tela {
        String nome = "";
        final List<Item> itens = new ArrayList<>();
    }

    final List<Tela> telas = new ArrayList<>();
    /** Apps que já foram vistos: um app que não está aqui é novo (instalado agora). */
    final Set<String> conhecidos = new HashSet<>();
    int colunas = 4;
    int tamanho = 1;            // 0 pequeno, 1 normal, 2 grande
    boolean novosNaTela = false; // apps instalados vão para a última tela (desde a 1.1, só se a pessoa ligar)
    /** Doca: lugares fixos embaixo, iguais em todas as telas. "" = lugar vazio. 2.4: de 4 a 11 lugares (tamDoca). */
    static final int LUGARES_DOCA = 11;
    /** 2.6: várias docas; "doca" é sempre a doca em uso (docas.get(docaAtual)). O tamanho vale para todas. */
    String[] doca = novaDoca();
    final List<String[]> docas = new ArrayList<>();
    final List<String> nomesDocas = new ArrayList<>();
    int docaAtual = 0;
    { docas.add(doca); nomesDocas.add(""); }
    int tamDoca = 5;

    static String[] novaDoca() { String[] a = new String[LUGARES_DOCA]; java.util.Arrays.fill(a, ""); return a; }

    /** "Doca 2" ou "Doca 2, Trabalho". */
    String nomeDaDoca(int k) {
        String n = k < nomesDocas.size() ? nomesDocas.get(k) : "";
        return "Doca " + (k + 1) + (n == null || n.isEmpty() ? "" : ", " + n);
    }

    void trocarDoca(int k) {
        if (docas.isEmpty()) return;
        docaAtual = ((k % docas.size()) + docas.size()) % docas.size();
        doca = docas.get(docaAtual);
    }

    /** Põe uma doca vazia depois da última e passa para ela. Devolve o número dela (a partir de 0). */
    int adicionarDoca(String nome) {
        docas.add(novaDoca());
        nomesDocas.add(nome == null ? "" : nome.trim());
        trocarDoca(docas.size() - 1);
        return docaAtual;
    }

    boolean apagarDoca(int k) {
        if (docas.size() <= 1 || k < 0 || k >= docas.size()) return false;
        docas.remove(k);
        nomesDocas.remove(k);
        trocarDoca(Math.min(docaAtual > k ? docaAtual - 1 : docaAtual, docas.size() - 1));
        return true;
    }
    boolean mostrarNomes = true;
    int formaIcone = 2;         // 0 como o app desenhou, 1 redondo, 2 quadrado arredondado (1.2)

    private final File arquivo;
    private final Deque<String> desfazer = new ArrayDeque<>();

    private Dados(File arquivo) { this.arquivo = arquivo; }

    static Dados ler(Context c) {
        Dados d = new Dados(new File(c.getFilesDir(), "telas.json"));
        try {
            if (d.arquivo.exists()) d.deJson(new String(Files.readAllBytes(d.arquivo.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) { d.telas.clear(); }
        return d;
    }

    boolean vazio() { return telas.isEmpty(); }

    // ---------------------------------------------------------------- JSON

    String json() {
        try {
            JSONObject o = new JSONObject();
            o.put("versao", 1);
            o.put("colunas", colunas).put("tamanho", tamanho).put("novosNaTela", novosNaTela).put("mostrarNomes", mostrarNomes).put("formaIcone", formaIcone).put("tamDoca", tamDoca);
            JSONArray ts = new JSONArray();
            for (Tela t : telas) {
                JSONObject jt = new JSONObject().put("nome", t.nome);
                JSONArray its = new JSONArray();
                for (Item i : t.itens) its.put(itemJson(i));
                jt.put("itens", its);
                ts.put(jt);
            }
            o.put("telas", ts);
            JSONArray cs = new JSONArray();
            for (String s : conhecidos) cs.put(s);
            o.put("conhecidos", cs);
            JSONArray dc = new JSONArray();
            for (String c : doca) dc.put(c);
            o.put("doca", dc);
            JSONArray ds = new JSONArray(), ns = new JSONArray();
            for (int k = 0; k < docas.size(); k++) {
                JSONArray x = new JSONArray();
                for (String c : docas.get(k)) x.put(c);
                ds.put(x);
                ns.put(nomesDocas.get(k));
            }
            o.put("docas", ds).put("nomesDocas", ns).put("docaAtual", docaAtual);
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    private static JSONObject itemJson(Item i) throws Exception {
        JSONObject o = new JSONObject().put("tipo", i.tipo);
        if (i.ePasta()) {
            o.put("nome", i.nome);
            JSONArray a = new JSONArray();
            for (Item x : i.apps) a.put(itemJson(x));
            o.put("apps", a);
        } else o.put("comp", i.comp);
        if (i.fixo >= 0) o.put("fixo", i.fixo);
        return o;
    }

    private static Item itemDe(JSONObject o) {
        if ("pasta".equals(o.optString("tipo"))) {
            Item p = Item.pasta(o.optString("nome", "Pasta"));
            JSONArray a = o.optJSONArray("apps");
            if (a != null) for (int k = 0; k < a.length(); k++) {
                JSONObject x = a.optJSONObject(k);
                if (x != null && !x.optString("comp").isEmpty()) p.apps.add(Item.app(x.optString("comp")));
            }
            p.fixo = o.optInt("fixo", -1);
            return p;
        }
        String c = o.optString("comp");
        if (c.isEmpty()) return null;
        Item a = Item.app(c);
        a.fixo = o.optInt("fixo", -1);
        return a;
    }

    void deJson(String s) throws Exception {
        JSONObject o = new JSONObject(s);
        telas.clear();
        conhecidos.clear();
        colunas = Math.max(2, Math.min(7, o.optInt("colunas", 4)));
        tamDoca = Math.max(4, Math.min(LUGARES_DOCA, o.optInt("tamDoca", 5)));
        tamanho = Math.max(0, Math.min(2, o.optInt("tamanho", 1)));
        novosNaTela = o.optBoolean("novosNaTela", false);
        mostrarNomes = o.optBoolean("mostrarNomes", true);
        formaIcone = Math.max(0, Math.min(2, o.optInt("formaIcone", 2)));
        JSONArray ts = o.optJSONArray("telas");
        if (ts != null) for (int k = 0; k < ts.length(); k++) {
            JSONObject jt = ts.optJSONObject(k);
            if (jt == null) continue;
            Tela t = new Tela();
            t.nome = jt.optString("nome", "");
            JSONArray its = jt.optJSONArray("itens");
            if (its != null) for (int m = 0; m < its.length(); m++) {
                JSONObject ji = its.optJSONObject(m);
                Item i = ji == null ? null : itemDe(ji);
                if (i != null) t.itens.add(i);
            }
            telas.add(t);
        }
        JSONArray cs = o.optJSONArray("conhecidos");
        if (cs != null) for (int k = 0; k < cs.length(); k++) conhecidos.add(cs.optString(k));
        docas.clear();
        nomesDocas.clear();
        JSONArray ds = o.optJSONArray("docas"), ns = o.optJSONArray("nomesDocas");
        if (ds != null && ds.length() > 0) {
            for (int j = 0; j < ds.length(); j++) {
                JSONArray x = ds.optJSONArray(j);
                String[] a = novaDoca();
                for (int k = 0; k < LUGARES_DOCA; k++) a[k] = x != null ? x.optString(k, "") : "";
                docas.add(a);
                nomesDocas.add(ns != null ? ns.optString(j, "") : "");
            }
        } else {
            // antes da 2.6: uma doca só
            JSONArray dc = o.optJSONArray("doca");
            String[] a = novaDoca();
            for (int k = 0; k < LUGARES_DOCA; k++) a[k] = dc != null ? dc.optString(k, "") : "";
            docas.add(a);
            nomesDocas.add("");
        }
        trocarDoca(Math.max(0, Math.min(docas.size() - 1, o.optInt("docaAtual", 0))));
    }

    /** Lugar da doca com este app, ou -1. */
    int lugarNaDoca(String comp) {
        for (int k = 0; k < tamDoca; k++) if (doca[k].equals(comp)) return k;
        return -1;
    }

    /**
     * 2.29: itens fixos. Cada tela é uma lista sem buracos; um item fixo volta à sua casa (posição na lista)
     * e os outros entram em volta, na ordem de sempre. Se a tela tem menos itens que a casa, o fixo fica no fim
     * (e volta à casa quando houver itens). Devolve true se mudou alguma ordem.
     */
    boolean arrumarFixos() {
        boolean mudou = false;
        for (Tela t : telas) {
            List<Item> its = t.itens;
            int n = its.size();
            List<Item> fix = new ArrayList<>();
            for (Item i : its) if (i.fixo >= 0) fix.add(i);
            if (fix.isEmpty()) continue;
            fix.sort((a, b) -> b.fixo - a.fixo); // do maior para o menor: a ordem entre fixos se mantém
            Item[] r = new Item[n];
            for (Item f : fix) {
                int p = Math.min(f.fixo, n - 1);
                while (p >= 0 && r[p] != null) p--;
                if (p >= 0) r[p] = f;
            }
            int k = 0;
            for (Item i : its) {
                if (i.fixo >= 0) continue;
                while (r[k] != null) k++;
                r[k++] = i;
            }
            for (int m = 0; m < n; m++) if (its.get(m) != r[m]) { mudou = true; break; }
            if (mudou) { its.clear(); its.addAll(java.util.Arrays.asList(r)); }
        }
        return mudou;
    }

    void salvar() {
        arrumarFixos();
        try {
            File tmp = new File(arquivo.getPath() + ".tmp");
            try (FileOutputStream f = new FileOutputStream(tmp)) { f.write(json().getBytes(StandardCharsets.UTF_8)); f.getFD().sync(); }
            if (!tmp.renameTo(arquivo)) { arquivo.delete(); tmp.renameTo(arquivo); }
        } catch (Exception e) { /* tenta de novo na próxima mudança */ }
    }

    // ---------------------------------------------------------------- Desfazer

    /** Chamar antes de cada mudança feita pela pessoa. */
    void lembrar() {
        desfazer.push(json());
        while (desfazer.size() > 30) desfazer.removeLast();
    }
    /** 1.4: os dados mudaram fora (Configurações, Organizar): o novo herda o desfazer do velho, com o estado de antes. */
    void herdar(Dados velho) {
        desfazer.clear();
        desfazer.addAll(velho.desfazer);
        String antes = velho.json();
        if (!antes.equals(json())) { desfazer.push(antes); while (desfazer.size() > 30) desfazer.removeLast(); }
    }
    boolean podeDesfazer() { return !desfazer.isEmpty(); }
    boolean desfazer() {
        if (desfazer.isEmpty()) return false;
        try { deJson(desfazer.pop()); salvar(); return true; } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- Procurar

    /** A lista onde o item está (itens de uma tela ou apps de uma pasta), ou null. */
    List<Item> listaDe(Item alvo) {
        for (Tela t : telas) {
            if (t.itens.contains(alvo)) return t.itens;
            for (Item i : t.itens) if (i.ePasta() && i.apps.contains(alvo)) return i.apps;
        }
        return null;
    }

    /** A pasta que tem o item, ou null. */
    Item pastaDe(Item alvo) {
        for (Tela t : telas) for (Item i : t.itens) if (i.ePasta() && i.apps.contains(alvo)) return i;
        return null;
    }

    /** Índice da tela onde o item está (direto ou dentro de uma pasta), ou -1. */
    int telaDe(Item alvo) {
        for (int k = 0; k < telas.size(); k++) {
            Tela t = telas.get(k);
            if (t.itens.contains(alvo)) return k;
            for (Item i : t.itens) if (i.ePasta() && i.apps.contains(alvo)) return k;
        }
        return -1;
    }

    /** O item de app com este componente, em qualquer lugar, ou null. */
    Item achar(String comp) {
        for (Tela t : telas) for (Item i : t.itens) {
            if (!i.ePasta() && comp.equals(i.comp)) return i;
            if (i.ePasta()) for (Item x : i.apps) if (comp.equals(x.comp)) return x;
        }
        return null;
    }

    List<Item> pastas() {
        List<Item> r = new ArrayList<>();
        for (Tela t : telas) for (Item i : t.itens) if (i.ePasta()) r.add(i);
        return r;
    }

    String nomeDaTela(int k) {
        if (k < 0 || k >= telas.size()) return "";
        String n = telas.get(k).nome;
        return "Tela " + (k + 1) + (n == null || n.isEmpty() ? "" : ", " + n);
    }

    /** Tira apps que não existem mais; pastas vazias somem. Devolve true se mudou algo. */
    boolean limpar(Set<String> instalados) {
        boolean mudou = false;
        for (String[] dc : docas) for (int k = 0; k < LUGARES_DOCA; k++) if (!dc[k].isEmpty() && !instalados.contains(dc[k])) { dc[k] = ""; mudou = true; }
        for (Tela t : telas) {
            for (int k = t.itens.size() - 1; k >= 0; k--) {
                Item i = t.itens.get(k);
                if (i.ePasta()) {
                    for (int m = i.apps.size() - 1; m >= 0; m--) if (!instalados.contains(i.apps.get(m).comp)) { i.apps.remove(m); mudou = true; }
                    if (i.apps.isEmpty()) { t.itens.remove(k); mudou = true; }
                } else if (!instalados.contains(i.comp)) { t.itens.remove(k); mudou = true; }
            }
        }
        return mudou;
    }
}

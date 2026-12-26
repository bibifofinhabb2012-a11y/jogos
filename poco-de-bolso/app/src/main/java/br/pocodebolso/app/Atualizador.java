package br.pocodebolso.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Atualiza os apps do repositório. Lê tudo pelo commit da main: esse endereço nunca devolve versão velha guardada no meio do caminho. */
final class Atualizador {
    static final String REPO = "bibifofinhabb2012-a11y/jogos";
    final MainActivity t;
    List<Item> itens;
    String quando = "";
    Atualizador(MainActivity t) { this.t = t; }

    static final class Item {
        String nome, pacote, versao, sha, url, novidades = "", instalada;
        long codigo, codigoInstalado;
        boolean release;
        boolean instalado() { return instalada != null; }
        boolean nova() { return instalado() && (release ? Leitores.comparar(Leitores.numeros(instalada), Leitores.numeros(versao)) < 0 : codigoInstalado < codigo); }
        String estado() { return !instalado() ? "não instalado, há a " + versao : nova() ? "tem " + instalada + ", há a " + versao : "em dia, " + instalada; }
    }

    static void verInstalado(Context c, Item i) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(i.pacote, 0);
            i.instalada = String.valueOf(p.versionName);
            i.codigoInstalado = Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) { i.instalada = null; }
    }

    static List<Item> buscar(Context c, List<String> falhas) throws Exception {
        String api = "https://api.github.com/repos/" + REPO;
        String sha = new JSONObject(Rede.ler(api + "/commits/main")).getString("sha");
        String cru = "https://raw.githubusercontent.com/" + REPO + "/" + sha + "/";
        JSONArray l = new JSONArray(Rede.ler(api + "/contents/downloads?ref=" + sha));
        Set<String> nomes = new HashSet<>();
        for (int k = 0; k < l.length(); k++) nomes.add(l.getJSONObject(k).getString("name"));
        List<Item> r = new ArrayList<>();
        for (String n : nomes) {
            if (!n.endsWith(".json")) continue;
            String base = n.substring(0, n.length() - 5);
            try {
                if (!nomes.contains(base + ".apk")) continue; // programa de Windows
                JSONObject j = new JSONObject(Rede.ler(cru + "downloads/" + n));
                if (!j.has("versionCode")) continue;
                Item i = new Item();
                String gradle = Rede.ler(cru + base + "/app/build.gradle");
                i.pacote = Leitores.pacoteDoGradle(gradle);
                if (i.pacote == null) continue;
                i.codigo = j.getLong("versionCode"); i.versao = j.optString("versionName", "" + i.codigo); i.sha = j.optString("sha256", "");
                i.novidades = j.optString("novidades", "");
                if (i.novidades.isEmpty()) try { i.novidades = Rede.ler(cru + base + "/novidades.txt").trim(); } catch (Exception e) { /* o app não tem novidades */ }
                i.url = cru + "downloads/" + base + ".apk";
                verInstalado(c, i);
                i.nome = nomeBonito(c, base, i);
                r.add(i);
            } catch (Exception e) { falhas.add(base + ": " + Dados.motivo(e)); }
        }
        try { releases(c, api, r); } catch (Exception e) { falhas.add("versões publicadas como release: " + Dados.motivo(e)); }
        r.sort((a, b) -> { int x = Boolean.compare(b.nova(), a.nova()); if (x == 0) x = Boolean.compare(b.instalado(), a.instalado()); return x != 0 ? x : a.nome.compareToIgnoreCase(b.nome); });
        return r;
    }
    private static String nomeBonito(Context c, String base, Item i) {
        if (i.instalado()) try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(i.pacote, 0)).toString(); } catch (Exception e) { /* usa a pasta */ }
        String[][] n = {{"tarot-acessivel", "Ânima"}, {"cena-falada", "Linear Video"}, {"voz-dosvox", "Voz do DOSVOX"}, {"figurinhas", "Figurinhas Acessíveis"}, {"lancador", "Lançador Acessível"}, {"poco-de-bolso", "Poco de Bolso"}};
        for (String[] x : n) if (x[0].equals(base)) return x[1];
        String s = base.replace('-', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
    /** Apps publicados como release, como a Kendra: vale o APK de versão mais alta. */
    private static void releases(Context c, String api, List<Item> r) throws Exception {
        String[][] pacotes = {{"kendra-apk", "app.kendra.voz", "Kendra"}};
        JSONArray l = new JSONArray(Rede.ler(api + "/releases?per_page=30"));
        for (int k = 0; k < l.length(); k++) for (String[] p : pacotes) {
            JSONObject o = l.getJSONObject(k);
            if (!p[0].equals(o.optString("tag_name"))) continue;
            JSONArray as = o.getJSONArray("assets");
            Item m = null; int[] maior = null;
            for (int q = 0; q < as.length(); q++) {
                JSONObject a = as.getJSONObject(q);
                int[] ver = Leitores.versaoDoNome(a.getString("name"));
                if (ver == null || (maior != null && Leitores.comparar(ver, maior) <= 0)) continue;
                maior = ver; m = new Item();
                m.release = true; m.nome = p[2]; m.pacote = p[1]; m.url = a.getString("browser_download_url");
                String d = a.optString("digest", ""); m.sha = d.startsWith("sha256:") ? d.substring(7) : "";
                m.versao = a.getString("name").replaceAll("^.*-(\\d+(?:\\.\\d+)+)\\.apk$", "$1");
            }
            if (m != null) { verInstalado(c, m); r.add(m); }
        }
    }

    /** Vazio se deu certo. */
    static String atualizar(Context c, Item i, Rede.Progresso p) {
        File f = new File(Instalador.pasta(c), "novo.apk");
        try {
            String sha = Rede.baixar(i.url, f, p);
            if (!i.sha.isEmpty() && !i.sha.equalsIgnoreCase(sha)) return "o arquivo baixado não confere com o publicado. Tente de novo";
            PackageInfo x = c.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(), 0);
            if (x == null || !i.pacote.equals(x.packageName)) return "o APK baixado não é do app esperado";
            if (i.instalado()) Instalador.guardar(c, i.pacote);
            Dados.historico(c, i.nome + ": " + (i.instalado() ? i.instalada + " para " : "instalando a ") + i.versao);
            String r = Instalador.instalar(c, Collections.singletonList(f), null);
            if (!r.isEmpty()) Dados.historico(c, i.nome + ": não instalou a " + i.versao + ", " + r);
            verInstalado(c, i);
            return r;
        } catch (Exception e) { return Dados.motivo(e); } finally { f.delete(); }
    }

    // ---------------------------------------------------------------- telas

    void pagina() {
        t.abrir("Atualizar meus apps", () -> {
            if (itens == null) {
                t.botao("Procurar atualizações", true, this::procurar);
                t.texto("Vou consultar o GitHub.");
                return;
            }
            List<Item> novas = new ArrayList<>();
            for (Item i : itens) { verInstalado(t, i); if (i.nova()) novas.add(i); }
            t.texto((novas.isEmpty() ? "Tudo em dia." : novas.size() == 1 ? "1 atualização." : novas.size() + " atualizações.") + " Conferido em " + quando + ".");
            if (!novas.isEmpty()) t.botao("Atualizar tudo", true, () -> todas(novas));
            t.botao("Procurar de novo", this::procurar);
            t.botao("Histórico", () -> historico());
            t.secao("Apps");
            for (Item i : itens) t.entrada(i.nome, i.estado(), () -> um(i));
        });
        if (itens == null) procurar();
    }
    private void procurar() {
        t.fazer("Procurando no GitHub.", () -> { List<String> f = new ArrayList<>(); return new Object[]{buscar(t, f), f}; }, r -> {
            @SuppressWarnings("unchecked") List<Item> l = (List<Item>) r[0];
            @SuppressWarnings("unchecked") List<String> f = (List<String>) r[1];
            itens = l; quando = Dados.agora();
            t.redesenhar();
            int n = 0; for (Item i : l) if (i.nova()) n++;
            t.falar((n == 0 ? "Tudo em dia." : n == 1 ? "1 atualização." : n + " atualizações.") + (f.isEmpty() ? "" : " Não consegui ler: " + String.join("; ", f)));
        });
    }
    private void um(Item i) {
        t.abrir(i.nome, () -> {
            t.texto("Situação: " + i.estado() + ".");
            t.botao(!i.instalado() ? "Instalar a " + i.versao : i.nova() ? "Atualizar para a " + i.versao : "Instalar de novo a " + i.versao, true, () ->
                    t.fazer("Baixando " + i.nome + ".", () -> atualizar(t, i, p -> t.andamento(p + " por cento.")), r -> { t.redesenhar(); t.falar(r.isEmpty() ? i.nome + " " + i.versao + " instalado." : "Não deu: " + r); }));
            if (i.instalado()) {
                t.botao("Abrir o app", () -> t.apps.abrirApp(i.pacote));
                t.botao("Mais ações deste app", () -> t.apps.umPacote(i.pacote));
            }
            t.secao("Novidades da " + i.versao);
            t.textoLongo(i.novidades.isEmpty() ? "Este app não publica novidades." : i.novidades, 60);
        });
    }
    private void todas(List<Item> l) {
        // o próprio app por último: ao se atualizar, ele fecha
        l.sort((a, b) -> Boolean.compare(a.pacote.equals(t.getPackageName()), b.pacote.equals(t.getPackageName())));
        t.fazer("Atualizando " + l.size() + ".", () -> todosAgora(t, l, t::andamento), r -> { t.redesenhar(); t.resultado("Atualizações", r); t.falar("Terminei as atualizações."); });
    }
    static String todosAgora(Context c, List<Item> l, Tela.Aceita<String> fala) {
        StringBuilder b = new StringBuilder();
        for (Item i : l) {
            String antes = i.instalada;
            if (fala != null) fala.aceitar(i.nome + ".");
            String r = atualizar(c, i, null);
            b.append(i.nome).append(": ").append(r.isEmpty() ? antes + " para " + i.versao + "." : "não deu, " + r + ".").append('\n');
            if (r.isEmpty() && !i.novidades.isEmpty()) b.append("Novidades: ").append(i.novidades).append('\n');
            b.append('\n');
        }
        return b.toString().trim();
    }
    void historico() {
        t.abrir("Histórico", () -> {
            List<JSONObject> l = Dados.objetos(t, "historico");
            if (l.isEmpty()) t.texto("Nada ainda.");
            for (JSONObject o : l) t.texto(o.optString("quando") + ": " + o.optString("texto"));
        });
    }
}

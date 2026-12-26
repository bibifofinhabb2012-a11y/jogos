package br.pocodebolso.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * Conector do Claude (servidor em conector/). Nada sai sem a pessoa ver a prévia e tocar em Mandar.
 * O Claude pode deixar comandos sugeridos: eles aparecem aqui e só rodam com o toque em Executar.
 */
final class Claude {
    static final String SERVIDOR = "https://poco-de-bolso-conector.vozinteira-5b829372.workers.dev";
    static final int MAXIMO = 700_000;
    final MainActivity t;
    Claude(MainActivity t) { this.t = t; }

    private String chave() {
        String k = Dados.prefs(t).getString("chave", "");
        if (!k.matches("[0-9a-f]{64}")) { byte[] b = new byte[32]; new SecureRandom().nextBytes(b); k = Rede.hex(b); Dados.prefs(t).edit().putString("chave", k).apply(); }
        return k;
    }
    private JSONObject chamar(String metodo, String caminho, JSONObject corpo) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVIDOR + caminho).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(false);
        c.setRequestMethod(metodo); c.setRequestProperty("Authorization", "Bearer " + chave());
        if (corpo != null) { c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json; charset=utf-8"); try (OutputStream o = c.getOutputStream()) { o.write(corpo.toString().getBytes(StandardCharsets.UTF_8)); } }
        int r = c.getResponseCode();
        try (InputStream in = r < 400 ? c.getInputStream() : c.getErrorStream()) {
            String s = in == null ? "" : new String(Dados.tudo(in, 4_000_000), StandardCharsets.UTF_8);
            JSONObject j; try { j = new JSONObject(s); } catch (Exception e) { j = new JSONObject(); }
            if (r >= 400) throw new Exception(j.optString("erro", "o servidor respondeu " + r));
            return j;
        } finally { c.disconnect(); }
    }

    void pagina() {
        t.abrir("Claude", () -> {
            t.botao("Ver o que o Claude sugeriu", true, this::buscar);
            t.botao("Mandar um relatório", () -> t.erros.relatorios());
            t.botao("Mandar a situação do celular", () -> t.fazer("Montando.", () -> Dados.gravar(t, "Situação do celular", situacao()), this::previa));
            t.entrada("O que está no servidor", "" + Dados.lista(t, "enviados").length(), this::enviados);
            t.botao("Palavras que eu sempre escondo", this::palavras);
            t.secao("Ligar ao Claude");
            t.texto("Copie o endereço e cole em claude.ai, nos conectores, como conector personalizado. O endereço é secreto: quem tiver lê os relatórios que você mandar e pode sugerir comandos.");
            t.botao("Copiar o endereço do conector", () -> { t.copiar(SERVIDOR + "/mcp/" + chave()); t.falar("Endereço copiado. É secreto: cole só nos conectores do claude.ai."); });
            t.botao("Testar o servidor", () -> t.fazer("Testando.", () -> chamar("GET", "/api/sugestoes", null), j -> t.falar("O servidor respondeu. Está tudo certo.")));
            t.botao("Trocar o endereço", () -> t.confirmar("Trocar? Tudo que está no servidor é apagado e você terá de colar o endereço novo no claude.ai.", "Trocar", () -> t.fazer("Trocando.", () -> chamar("DELETE", "/api/tudo", null), j -> {
                Dados.prefs(t).edit().remove("chave").apply(); Dados.guardar(t, "enviados", new JSONArray()); chave(); t.redesenhar(); t.falar("Trocado. Copie o endereço novo."); })));
        });
    }

    private String situacao() throws Exception {
        StringBuilder b = new StringBuilder(Erros.diagnostico(t)).append("\n\nMeus apps do repositório:\n");
        if (t.atualizador.itens == null) { try { t.atualizador.itens = Atualizador.buscar(t, new java.util.ArrayList<>()); t.atualizador.quando = Dados.agora(); } catch (Exception e) { b.append("não consegui ler o GitHub: ").append(Dados.motivo(e)).append("\n"); } }
        if (t.atualizador.itens != null) for (Atualizador.Item i : t.atualizador.itens) b.append(i.nome).append(" (").append(i.pacote).append("): ").append(i.estado()).append("\n");
        b.append("\nÚltimas atualizações e instalações:\n");
        int n = 0; for (JSONObject o : Dados.objetos(t, "historico")) { if (n++ >= 20) break; b.append(o.optString("quando")).append(": ").append(o.optString("texto")).append("\n"); }
        return b.toString();
    }

    // ---------------------------------------------------------------- mandar

    private String esconder(String s) {
        s = Mascara.limpar(s); int n = Mascara.trocas;
        JSONArray l = Dados.lista(t, "palavras");
        for (int i = 0; i < l.length(); i++) if (l.optString(i).length() > 1) s = s.replaceAll("(?iu)" + java.util.regex.Pattern.quote(l.optString(i)), "[escondido]");
        Dados.prefs(t).edit().putInt("ultimas_trocas", n).apply();
        return s;
    }
    void previa(Dados.Relatorio r) { previa(r, null); }
    private void previa(Dados.Relatorio r, String sugestao) {
        t.fazer("Preparando a prévia.", () -> { String s = r.texto(); if (s.length() > MAXIMO) s = s.substring(0, MAXIMO) + "\n(cortado: o relatório era maior que isso)"; return esconder(s); }, s -> t.abrir("Prévia para o Claude", () -> {
            int n = Dados.prefs(t).getInt("ultimas_trocas", 0);
            t.texto("Vai exatamente o texto abaixo, com " + Leitores.tamanho(s.getBytes(StandardCharsets.UTF_8).length) + ". Escondi " + n + " dados que pareciam pessoais. O filtro pode deixar passar algum: confira. O servidor apaga sozinho em 7 dias.");
            t.botao("Mandar", true, () -> t.fazer("Mandando.", () -> {
                String id = r.id.replaceAll("[^A-Za-z0-9_-]", "");
                chamar("PUT", "/api/relatorio/" + id, Dados.obj("titulo", esconder(r.titulo), "texto", s));
                if (sugestao != null) chamar("PUT", "/api/sugestao/" + sugestao, Dados.obj("estado", "executada", "relatorio", id));
                JSONArray l = Dados.lista(t, "enviados"), m = new JSONArray(); m.put(Dados.obj("id", id, "titulo", r.titulo, "quando", Dados.agora()));
                for (int i = 0; i < l.length(); i++) if (!id.equals(l.optJSONObject(i).optString("id"))) m.put(l.opt(i));
                Dados.guardar(t, "enviados", m);
                return "";
            }, x -> { t.voltarPagina(); t.falar("Mandado. Peça ao Claude para ler o relatório " + r.titulo + "."); }));
            t.botao("Esconder mais uma palavra", () -> t.perguntar("Palavra para esconder", "", false, p -> { JSONArray l = Dados.lista(t, "palavras"); l.put(p); Dados.guardar(t, "palavras", l); t.voltarPagina(); previa(r, sugestao); }));
            t.secao("O que vai");
            t.textoLongo(s, 400);
        }));
    }
    private void palavras() {
        t.abrir("Palavras que eu sempre escondo", () -> {
            t.texto("Nomes, endereços ou o que você não quer que saia em relatório nenhum.");
            t.botao("Acrescentar", true, () -> t.perguntar("Palavra", "", false, p -> { JSONArray l = Dados.lista(t, "palavras"); l.put(p); Dados.guardar(t, "palavras", l); t.redesenhar(); t.falar("Posta."); }));
            JSONArray l = Dados.lista(t, "palavras");
            for (int i = 0; i < l.length(); i++) { final int k = i; t.botao(l.optString(i), () -> t.confirmar("Parar de esconder " + l.optString(k) + "?", "Parar", () -> { Dados.tirar(t, "palavras", k); t.redesenhar(); t.falar("Tirada."); })); }
        });
    }
    private void enviados() {
        t.abrir("O que está no servidor", () -> {
            JSONArray l = Dados.lista(t, "enviados");
            t.texto(l.length() == 0 ? "Nada mandado por este celular." : "Cada um some sozinho em 7 dias.");
            for (int i = 0; i < l.length(); i++) { final int k = i; JSONObject o = l.optJSONObject(i); t.entrada(o.optString("titulo"), o.optString("quando"), () -> t.confirmar("Apagar do servidor? No celular o relatório continua.", "Apagar", () -> t.fazer(null, () -> chamar("DELETE", "/api/relatorio/" + o.optString("id"), null), x -> { Dados.tirar(t, "enviados", k); t.redesenhar(); t.falar("Apagado do servidor."); }))); }
        });
    }

    // ---------------------------------------------------------------- sugestões

    void buscar() {
        t.fazer("Buscando.", () -> chamar("GET", "/api/sugestoes", null).optJSONArray("sugestoes"), l -> t.abrir("Sugestões do Claude", () -> {
            if (l == null || l.length() == 0) { t.texto("Nenhuma sugestão esperando."); return; }
            t.texto("Nada roda sozinho. Leia o comando antes de executar.");
            for (int i = 0; i < l.length(); i++) { JSONObject o = l.optJSONObject(i); t.botao(o.optString("titulo"), () -> sugestao(o)); }
        }));
    }
    private void sugestao(JSONObject o) {
        String cmd = o.optString("comando"), id = o.optString("id"), perigo = Leitores.perigo(cmd);
        t.abrir(o.optString("titulo"), () -> {
            t.secao("O que o Claude escreveu");
            t.texto(o.optString("motivo"));
            t.secao("Comando inteiro");
            t.textoLongo(cmd, 100);
            t.texto(perigo.isEmpty() ? "Pela minha conferência, parece só ler dados." : "Atenção: este comando " + perigo + ".");
            if (!Shell.pronto()) t.texto("Para executar, ligue o Shizuku.");
            else t.botao("Executar", true, () -> {
                Runnable r = () -> t.fazer("Executando.", () -> { Shell.Saida s = Shell.rodar(cmd, 120, 700_000); return Dados.gravar(t, "Resposta: " + o.optString("titulo"), "Comando: " + cmd + "\nCódigo de saída: " + s.cod + "\n\n" + s.texto); }, rel -> { t.voltarPagina(); respondido(rel, id); });
                if (perigo.isEmpty()) r.run(); else t.confirmar("Este comando " + perigo + ". Executar mesmo assim?", "Executar", r);
            });
            t.botao("Copiar o comando", () -> t.copiar(cmd));
            t.botao("Recusar", () -> t.fazer(null, () -> chamar("PUT", "/api/sugestao/" + id, Dados.obj("estado", "recusada")), x -> { t.pilha.pop(); t.voltarPagina(); t.falar("Recusada. O Claude vai ver que você não quis."); }));
        });
    }
    private void respondido(Dados.Relatorio r, String id) {
        String s = r.texto();
        t.abrir("Resposta do comando", () -> {
            t.botao("Mandar a resposta pro Claude", true, () -> previa(r, id));
            t.botao("Só avisar que executei", () -> t.fazer(null, () -> chamar("PUT", "/api/sugestao/" + id, Dados.obj("estado", "executada")), x -> t.falar("Avisado.")));
            t.botao("Copiar", () -> t.copiar(s));
            t.secao("Resposta");
            t.textoLongo(s, 300);
        });
        t.falar("Executado. A resposta ainda não foi mandada.");
    }
}

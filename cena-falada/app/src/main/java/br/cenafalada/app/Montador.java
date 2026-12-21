package br.cenafalada.app;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Montagem rápida com IA: mostra ao Gemini as fotos e alguns quadros de cada vídeo e pede, em JSON,
 * a ordem, o melhor trecho de cada vídeo, se alguém fala, uma descrição curta, legendas, título e frase final.
 * pedido: {itens:[{n, tipo: foto|video, uri, ini, fim, nome, desc}], estilo, ocasiao, titulo, momentos, duracaoAlvo, trecho (ms por item)}
 * Resposta: window.montagemPlano(id, json, erro); andamento em window.montagemProgresso(id, texto).
 */
final class Montador {
    private Montador() {}

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static final int MAX_IMAGENS = 48;

    static final String INSTRUCOES = "Você é editor de vídeos curtos para redes sociais e ajuda uma pessoa cega a montar um vídeo com fotos, vídeos e música, "
            + "no estilo dos aplicativos de edição rápida. Escreva em português do Brasil. Não suponha o gênero de ninguém: prefira frases sem marca de gênero. "
            + "Seja fiel ao que aparece nas imagens: não invente nomes, lugares ou acontecimentos que não dá para ver ou que não foram contados. "
            + "Responda só com o JSON pedido, sem texto fora dele.";

    static void planejar(MainActivity tela, String id, String pedido, String chave, String modelo) {
        fila.execute(() -> {
            try {
                JSONObject p = new JSONObject(pedido);
                JSONArray itens = p.getJSONArray("itens");
                if (itens.length() == 0) throw new Exception("Escolha fotos ou vídeos primeiro.");
                int videos = 0;
                for (int i = 0; i < itens.length(); i++) if ("video".equals(itens.getJSONObject(i).optString("tipo"))) videos++;
                int fotos = itens.length() - videos;
                // quadros por vídeo, dentro do limite de imagens
                int porVideo = videos == 0 ? 0 : Math.max(2, Math.min(5, (MAX_IMAGENS - Math.min(fotos, MAX_IMAGENS / 2)) / videos));
                int lado = itens.length() > 20 ? 384 : 512;
                long trecho = Math.max(1000, p.optLong("trecho", 3000));

                List<Object> partes = new ArrayList<>();
                partes.add(pedidoTexto(p, trecho));
                int imagens = 0;
                for (int i = 0; i < itens.length(); i++) {
                    JSONObject it = itens.getJSONObject(i);
                    int n = it.optInt("n", i + 1);
                    progresso(tela, id, "Olhando o item " + (i + 1) + " de " + itens.length() + ".");
                    if ("foto".equals(it.optString("tipo"))) {
                        partes.add("Item " + n + ": foto" + (it.optString("desc").isEmpty() ? "" : " (descrição já feita: " + it.optString("desc") + ")") + ".");
                        if (imagens < MAX_IMAGENS) {
                            try { partes.add(Foto.abrir(tela, it.getString("uri"), lado)); imagens++; }
                            catch (Exception e) { partes.add("(não consegui abrir esta foto)"); }
                        }
                        continue;
                    }
                    long ini = it.optLong("ini"), fim = it.optLong("fim"), dur = Math.max(1, fim - ini);
                    partes.add("Item " + n + ": vídeo de " + Analise.tempo(dur) + (it.optBoolean("temAudio", true) ? ", com som" : ", sem som")
                            + (it.optString("desc").isEmpty() ? "" : " (descrição já feita: " + it.optString("desc").replace('\n', ' ') + ")") + ". Quadros:");
                    MediaMetadataRetriever r = null;
                    try {
                        r = Midia.abrir(tela, Midia.uri(it.getString("uri")));
                        int k = Math.max(1, Math.min(porVideo, (int) (dur / 800)));
                        for (int q = 0; q < k && imagens < MAX_IMAGENS; q++) {
                            long t = ini + (dur * (2L * q + 1)) / (2L * k);
                            Bitmap b = Midia.quadro(r, t, lado);
                            if (b == null) continue;
                            partes.add("em " + Analise.tempo(t - ini) + ":");
                            partes.add(b);
                            imagens++;
                        }
                    } catch (Exception e) {
                        partes.add("(não consegui abrir este vídeo)");
                    } finally {
                        if (r != null) try { r.release(); } catch (Exception ignorado) { /* nada */ }
                    }
                }
                progresso(tela, id, "Mandando para a IA. Ela vai escolher a ordem, os trechos e as frases…");
                JSONObject config = new JSONObject().put("responseMimeType", "application/json").put("temperature", 0.7);
                String resp = Descritor.gemini(chave, modelo, partes, INSTRUCOES, config);
                JSONObject plano = new JSONObject(limpar(resp));
                tela.js("window.montagemPlano && window.montagemPlano(" + JSONObject.quote(id) + "," + JSONObject.quote(plano.toString()) + ",'')");
            } catch (Throwable e) {
                tela.js("window.montagemPlano && window.montagemPlano(" + JSONObject.quote(id) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    private static String pedidoTexto(JSONObject p, long trecho) {
        String estilo = p.optString("estiloNome", p.optString("estilo"));
        String ocasiao = p.optString("ocasiao").trim(), titulo = p.optString("titulo").trim();
        boolean frases = p.optBoolean("frases", true);
        return "Vou montar um vídeo no estilo " + estilo + (p.optString("estiloDica").isEmpty() ? "" : " (" + p.optString("estiloDica") + ")") + ". "
                + (ocasiao.isEmpty() ? "A pessoa não contou o assunto. " : "Assunto contado pela pessoa: " + ocasiao + ". ")
                + (titulo.isEmpty() ? "" : "Título escolhido pela pessoa: " + titulo + " (use este). ")
                + (p.optString("musica").isEmpty() ? "Sem música. " : "Música de fundo: " + p.optString("musica") + ". ")
                + "Cada item vai aparecer por uns " + Analise.tempo(trecho) + ", trocando na batida da música. "
                + "Seguem os itens, cada um com o número dele; dos vídeos mando alguns quadros com o tempo de cada um.\n\n"
                + "Devolva este JSON:\n"
                + "{\"titulo\": \"título curto para o começo do vídeo, até 5 palavras" + (frases ? "" : ", ou vazio") + "\",\n"
                + " \"itens\": [{\"n\": número do item, \"desc\": \"o que aparece, em até 12 palavras\", "
                + "\"inicio_s\": para vídeo, o segundo (contado do começo dele) onde começa o melhor trecho, o mais bonito ou com mais ação, evitando tremido, escuro ou câmera no chão; para foto, 0, "
                + "\"fala\": true se no vídeo alguém fala para a câmera ou há uma fala importante (aí a música abaixa), senão false, "
                + "\"legenda\": " + (frases ? "\"frase curta (até 6 palavras) para escrever na tela neste item, ou vazio; coloque legenda em uns 30 a 50 por cento dos itens, não em todos\"" : "\"\"")
                + ", \"descartar\": true só se o item estiver muito ruim (tela preta, tudo borrado, sem nada visível)}],\n"
                + " \"frase_final\": \"" + (frases ? "frase curta para o fim do vídeo, até 6 palavras, ou vazio" : "") + "\",\n"
                + " \"resumo\": \"duas frases contando para a pessoa cega como o vídeo ficou: o começo, o meio e o fim\"}\n"
                + "Coloque os itens na ordem que conta melhor a história (abra com um item forte e feche com um que dê sensação de fim). "
                + "Use todos os itens, cada um uma vez, a não ser os descartados.";
    }

    /** Tira cercas de código, se a IA puser. */
    private static String limpar(String s) {
        String t = s.trim();
        if (t.startsWith("```")) {
            int a = t.indexOf('\n'), b = t.lastIndexOf("```");
            if (a > 0 && b > a) t = t.substring(a + 1, b).trim();
        }
        int i = t.indexOf('{'), j = t.lastIndexOf('}');
        return i >= 0 && j > i ? t.substring(i, j + 1) : t;
    }

    private static void progresso(MainActivity tela, String id, String texto) {
        tela.js("window.montagemProgresso && window.montagemProgresso(" + JSONObject.quote(id) + "," + JSONObject.quote(texto) + ")");
    }
}

package br.cenafalada.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException;
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException;
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException;
import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.DateWrapper;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Busca não oficial no YouTube (4.0), pelo NewPipe Extractor: sem a API do Google, sem chave e sem login.
 * Tudo roda numa fila em segundo plano e responde à página por window.youtubeResultados / window.youtubeDetalhes.
 *
 * Testado fora do celular (JVM, 19/12/2026, v0.27.1): busca e detalhes funcionam; o filtro "music_songs" volta vazio
 * sem erro, então "Músicas" usa "music_videos" e, se vier vazio, a busca geral. Os endereços de áudio e vídeo são
 * presos ao endereço de internet de quem pediu; na sessão de desenvolvimento cada conexão sai por um endereço
 * diferente e o download dá 403. No celular pedido e download saem do mesmo lugar (como no NewPipe), não testado.
 */
final class BuscaYoutube {
    private BuscaYoutube() {}

    static final String AGENTE = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";
    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    private static boolean iniciado = false;
    /** Próxima página da última busca: só uma busca vale por vez (a de agora). */
    private static Page proxima = null;
    private static SearchQueryHandler ultimoPedido = null;

    /** Faz os pedidos do extrator. HttpURLConnection, para não trazer outra biblioteca. */
    private static final class Baixador extends Downloader {
        @Override public Response execute(Request r) throws IOException, ReCaptchaException {
            HttpURLConnection c = (HttpURLConnection) new URL(r.url()).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestMethod(r.httpMethod());
            c.setRequestProperty("User-Agent", AGENTE);
            for (Map.Entry<String, List<String>> e : r.headers().entrySet())
                for (String v : e.getValue()) c.addRequestProperty(e.getKey(), v);
            byte[] dados = r.dataToSend();
            if (dados != null) {
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write(dados); }
            }
            int codigo = c.getResponseCode();
            if (codigo == 429) throw new ReCaptchaException("o YouTube pediu para esperar", r.url());
            InputStream in = codigo >= 400 ? c.getErrorStream() : c.getInputStream();
            String corpo = "";
            if (in != null) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                in.close();
                corpo = b.toString("UTF-8");
            }
            return new Response(codigo, c.getResponseMessage(), c.getHeaderFields(), corpo, c.getURL().toString());
        }
    }

    private static synchronized void iniciar() {
        if (iniciado) return;
        NewPipe.init(new Baixador(), new Localization("pt", "BR"), new ContentCountry("BR"));
        iniciado = true;
    }

    private static StreamingService yt() { return ServiceList.YouTube; }

    /** filtro: "tudo", "musicas" ou "videos". Resposta: window.youtubeResultados(id, json, erro). */
    static void buscar(MainActivity tela, String id, String texto, String filtro) {
        fila.execute(() -> {
            try {
                iniciar();
                List<String> f = Collections.singletonList("musicas".equals(filtro) ? "music_videos" : "videos".equals(filtro) ? "videos" : "all");
                SearchQueryHandler pedido = yt().getSearchQHFactory().fromQuery(texto, f, "");
                SearchInfo s = SearchInfo.getInfo(yt(), pedido);
                List<InfoItem> itens = s.getRelatedItems();
                Page pg = s.getNextPage();
                // "music_videos" às vezes também volta vazio: tenta a busca geral antes de dizer que não achou
                if (itens.isEmpty() && "musicas".equals(filtro)) {
                    pedido = yt().getSearchQHFactory().fromQuery(texto, Collections.singletonList("all"), "");
                    s = SearchInfo.getInfo(yt(), pedido);
                    itens = s.getRelatedItems();
                    pg = s.getNextPage();
                }
                synchronized (BuscaYoutube.class) { proxima = pg; ultimoPedido = pedido; }
                responder(tela, "youtubeResultados", id, lista(itens, Page.isValid(pg)), "");
            } catch (Throwable e) { responder(tela, "youtubeResultados", id, "", motivo(e)); }
        });
    }

    /** Mais resultados da última busca. */
    static void mais(MainActivity tela, String id) {
        fila.execute(() -> {
            try {
                iniciar();
                Page pg; SearchQueryHandler pedido;
                synchronized (BuscaYoutube.class) { pg = proxima; pedido = ultimoPedido; }
                if (!Page.isValid(pg) || pedido == null) { responder(tela, "youtubeResultados", id, lista(Collections.emptyList(), false), ""); return; }
                ListExtractor.InfoItemsPage<InfoItem> p = SearchInfo.getMoreItems(yt(), pedido, pg);
                synchronized (BuscaYoutube.class) { proxima = p.getNextPage(); }
                responder(tela, "youtubeResultados", id, lista(p.getItems(), Page.isValid(p.getNextPage())), "");
            } catch (Throwable e) { responder(tela, "youtubeResultados", id, "", motivo(e)); }
        });
    }

    /** Título, canal e os endereços de áudio e vídeo de um link (também de Shorts e youtu.be). */
    static void detalhes(MainActivity tela, String id, String url) {
        fila.execute(() -> {
            try {
                iniciar();
                responder(tela, "youtubeDetalhes", id, detalhesAgora(url).toString(), "");
            } catch (Throwable e) { responder(tela, "youtubeDetalhes", id, "", motivo(e)); }
        });
    }

    /** O mesmo, sem fila: o download (fase 3) pede de novo na hora, porque os endereços vencem em algumas horas. */
    static JSONObject detalhesAgora(String url) throws Exception {
        iniciar();
        StreamInfo info = StreamInfo.getInfo(yt(), url);
        JSONObject o = new JSONObject()
                .put("url", info.getUrl()).put("titulo", info.getName()).put("canal", info.getUploaderName())
                .put("duracao", info.getDuration() * 1000).put("views", info.getViewCount())
                .put("quando", quando(info.getUploadDate())).put("ao_vivo", info.getStreamType().name().contains("LIVE"));
        JSONArray au = new JSONArray();
        for (AudioStream a : info.getAudioStreams()) {
            if (a.getContent() == null || !a.getContent().startsWith("http")) continue;
            au.put(new JSONObject().put("url", a.getContent()).put("formato", a.getFormat() == null ? "" : a.getFormat().getName())
                    .put("mime", a.getFormat() == null ? "" : a.getFormat().getMimeType()).put("ext", a.getFormat() == null ? "" : a.getFormat().getSuffix())
                    .put("kbps", a.getAverageBitrate()).put("idioma", a.getAudioLocale() == null ? "" : a.getAudioLocale().getDisplayLanguage()));
        }
        JSONArray vi = new JSONArray();
        for (VideoStream v : info.getVideoStreams()) addVideo(vi, v, false);
        for (VideoStream v : info.getVideoOnlyStreams()) addVideo(vi, v, true);
        return o.put("audios", au).put("videos", vi);
    }

    private static void addVideo(JSONArray vi, VideoStream v, boolean soImagem) throws Exception {
        if (v.getContent() == null || !v.getContent().startsWith("http")) return;
        vi.put(new JSONObject().put("url", v.getContent()).put("resolucao", v.getResolution()).put("altura", v.getHeight())
                .put("formato", v.getFormat() == null ? "" : v.getFormat().getName())
                .put("mime", v.getFormat() == null ? "" : v.getFormat().getMimeType()).put("soImagem", soImagem)
                .put("codec", v.getCodec() == null ? "" : v.getCodec()));
    }

    private static String lista(List<InfoItem> itens, boolean temMais) throws Exception {
        JSONArray r = new JSONArray();
        for (InfoItem it : itens) {
            if (!(it instanceof StreamInfoItem)) continue; // canais e listas ficam de fora
            StreamInfoItem s = (StreamInfoItem) it;
            r.put(new JSONObject().put("url", s.getUrl()).put("titulo", s.getName()).put("canal", s.getUploaderName())
                    .put("duracao", s.getDuration() * 1000).put("views", s.getViewCount())
                    .put("quando", quando(s.getUploadDate())).put("curto", s.isShortFormContent())
                    .put("ao_vivo", s.getStreamType().name().contains("LIVE")));
        }
        return new JSONObject().put("itens", r).put("temMais", temMais).toString();
    }

    /** Data em milissegundos (0 se não souber): a página fala "há 3 anos" em português. */
    private static long quando(DateWrapper d) {
        try { return d == null ? 0 : d.offsetDateTime().toInstant().toEpochMilli(); } catch (Throwable e) { return 0; }
    }

    /** O motivo do erro em português, para quem testa sem abrir log. */
    static String motivo(Throwable e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof ReCaptchaException) return "O YouTube pediu para confirmar que não é robô. Espere alguns minutos e tente de novo.";
        if (e instanceof AgeRestrictedContentException) return "Esse vídeo é só para maiores de idade e precisa de login, que o app não usa.";
        if (e instanceof GeographicRestrictionException) return "Esse vídeo não está disponível no Brasil.";
        if (e instanceof ContentNotAvailableException) return "Esse vídeo não está disponível: " + m;
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException) return "Sem internet, ou o YouTube não respondeu.";
        if (e instanceof IOException) return "Falha de internet: " + m;
        if (e instanceof ParsingException) return "O YouTube mudou e a busca quebrou. Precisa de uma versão nova do app. Detalhe: " + m;
        return "Não deu certo: " + m;
    }

    private static void responder(MainActivity tela, String funcao, String id, String json, String erro) {
        tela.js("window." + funcao + " && window." + funcao + "(" + JSONObject.quote(id) + "," + JSONObject.quote(json) + "," + JSONObject.quote(erro) + ")");
    }
}

package br.cenafalada.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLSocketFactory;

/**
 * Lê os comentários da live, só leitura:
 * Twitch pelo chat IRC (conexão anônima, sem conta), YouTube pela API de dados com a chave de quem usa.
 * Facebook não tem jeito sem o app passar pela revisão da Meta.
 * Avisos: window.comentario(json {rede, autor, texto}), window.comentariosEstado(rede, texto), window.aoVivoPublico(rede, n).
 */
final class Comentarios {
    private final MainActivity tela;
    private volatile boolean ligado;
    private volatile Socket twitch;
    private Thread tTwitch, tYoutube;

    Comentarios(MainActivity tela) { this.tela = tela; }

    void comecar(String canalTwitch, String youtube, String chaveYoutube) {
        parar();
        ligado = true;
        if (canalTwitch != null && !canalTwitch.trim().isEmpty()) {
            String canal = canalTwitch.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("^.*twitch\\.tv/", "").replaceAll("[^a-z0-9_]", "");
            tTwitch = new Thread(() -> twitch(canal), "chat-twitch");
            tTwitch.start();
        }
        if (youtube != null && !youtube.trim().isEmpty()) {
            tYoutube = new Thread(() -> youtube(youtube.trim(), chaveYoutube == null ? "" : chaveYoutube.trim()), "chat-youtube");
            tYoutube.start();
        }
    }

    void parar() {
        ligado = false;
        Socket s = twitch;
        if (s != null) try { s.close(); } catch (Exception e) { /* nada */ }
        if (tTwitch != null) tTwitch.interrupt();
        if (tYoutube != null) tYoutube.interrupt();
        tTwitch = tYoutube = null;
    }

    // ---------- Twitch ----------

    private static final Pattern NOME = Pattern.compile("(?:^|;)display-name=([^;]*)");

    private void twitch(String canal) {
        int tentativas = 0;
        while (ligado) {
            try (Socket s = SSLSocketFactory.getDefault().createSocket("irc.chat.twitch.tv", 6697)) {
                twitch = s;
                s.setSoTimeout(6 * 60 * 1000);
                OutputStream out = s.getOutputStream();
                enviar(out, "CAP REQ :twitch.tv/tags twitch.tv/commands");
                enviar(out, "PASS SCHMOOPIIE");
                enviar(out, "NICK justinfan" + (10000 + (int) (Math.random() * 80000)));
                enviar(out, "JOIN #" + canal);
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                String linha;
                boolean avisou = false;
                while (ligado && (linha = in.readLine()) != null) {
                    if (linha.startsWith("PING")) { enviar(out, "PONG" + linha.substring(4)); continue; }
                    if (!avisou && linha.contains(" ROOMSTATE ")) { estado("Twitch", "Lendo o chat da Twitch, canal " + canal + "."); avisou = true; tentativas = 0; }
                    int i = linha.indexOf(" PRIVMSG #");
                    if (i < 0) continue;
                    int dp = linha.indexOf(" :", i);
                    if (dp < 0) continue;
                    String texto = linha.substring(dp + 2);
                    String autor = "";
                    if (linha.startsWith("@")) {
                        Matcher m = NOME.matcher(linha.substring(1, linha.indexOf(' ')));
                        if (m.find()) autor = m.group(1).replace("\\s", " ");
                    }
                    if (autor.isEmpty()) {
                        int ex = linha.indexOf('!');
                        int dois = linha.indexOf(':');
                        if (ex > 0 && dois >= 0 && dois < ex) autor = linha.substring(dois + 1, ex);
                    }
                    if (texto.startsWith("\u0001ACTION ")) texto = texto.substring(8).replace("\u0001", "");
                    comentario("Twitch", autor, texto);
                }
            } catch (Exception e) {
                if (!ligado) return;
                tentativas++;
                if (tentativas == 1 || tentativas % 5 == 0) estado("Twitch", "O chat da Twitch caiu; tentando de novo.");
            }
            dormir(Math.min(30000, 3000L * tentativas));
        }
    }

    private static void enviar(OutputStream out, String linha) throws Exception {
        out.write((linha + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    // ---------- YouTube ----------

    private static final String API = "https://www.googleapis.com/youtube/v3/";

    private void youtube(String alvo, String chave) {
        if (chave.isEmpty()) { estado("YouTube", "Para ler o chat do YouTube falta a chave da API do YouTube, em Configurações."); return; }
        try {
            String video = videoDoLink(alvo);
            String chat = null;
            // canal: espera a live aparecer (o YouTube leva um tempo depois que o vídeo começa a chegar)
            for (int t = 0; ligado && chat == null && t < 12; t++) {
                if (t > 0) dormir(30000);
                if (video == null) video = liveDoCanal(alvo, chave);
                if (video != null) chat = chatDoVideo(video, chave);
                if (chat == null && t == 0) estado("YouTube", "Ainda não achei a live no YouTube; tento de novo a cada 30 segundos.");
            }
            if (chat == null) { if (ligado) estado("YouTube", "Não achei a live no YouTube. Confira o canal em Configurações, ou cole o link da live."); return; }
            estado("YouTube", "Lendo o chat do YouTube.");
            String pagina = null;
            boolean primeira = true;
            long ultimoPublico = 0;
            while (ligado) {
                String url = API + "liveChat/messages?part=snippet,authorDetails&maxResults=200&liveChatId=" + enc(chat) + "&key=" + enc(chave)
                        + (pagina != null ? "&pageToken=" + enc(pagina) : "");
                JSONObject r = get(url);
                JSONArray itens = r.optJSONArray("items");
                if (itens != null && !primeira) for (int i = 0; i < itens.length(); i++) {
                    JSONObject it = itens.getJSONObject(i);
                    JSONObject sn = it.optJSONObject("snippet"), au = it.optJSONObject("authorDetails");
                    String texto = sn == null ? "" : sn.optString("displayMessage");
                    if (texto.isEmpty()) continue;
                    comentario("YouTube", au == null ? "" : au.optString("displayName"), texto);
                }
                primeira = false;
                pagina = r.optString("nextPageToken", pagina);
                long espera = Math.max(6000, r.optLong("pollingIntervalMillis", 6000));
                if (System.currentTimeMillis() - ultimoPublico > 60000) {
                    ultimoPublico = System.currentTimeMillis();
                    try {
                        JSONObject v = get(API + "videos?part=liveStreamingDetails&id=" + enc(video) + "&key=" + enc(chave));
                        JSONArray vs = v.optJSONArray("items");
                        if (vs != null && vs.length() > 0) {
                            JSONObject d = vs.getJSONObject(0).optJSONObject("liveStreamingDetails");
                            if (d != null && d.has("concurrentViewers"))
                                tela.js("window.aoVivoPublico && window.aoVivoPublico('YouTube'," + d.optLong("concurrentViewers") + ")");
                        }
                    } catch (Exception e) { /* sem contagem */ }
                }
                dormir(espera);
            }
        } catch (Exception e) {
            if (ligado) estado("YouTube", "Parei de ler o chat do YouTube: " + e.getMessage());
        }
    }

    /** Aceita link (youtube.com/watch?v=, youtu.be/, /live/) e devolve o id do vídeo, ou null se for canal. */
    static String videoDoLink(String s) {
        Matcher m = Pattern.compile("(?:v=|youtu\\.be/|/live/|/shorts/)([A-Za-z0-9_-]{11})").matcher(s);
        return m.find() ? m.group(1) : null;
    }

    private String liveDoCanal(String canal, String chave) throws Exception {
        String id;
        Matcher m = Pattern.compile("(UC[A-Za-z0-9_-]{22})").matcher(canal);
        if (m.find()) id = m.group(1);
        else {
            String handle = canal.replaceAll("^.*youtube\\.com/", "").replaceAll("[/?].*$", "");
            if (!handle.startsWith("@")) handle = "@" + handle;
            JSONObject r = get(API + "channels?part=id&forHandle=" + enc(handle) + "&key=" + enc(chave));
            JSONArray it = r.optJSONArray("items");
            if (it == null || it.length() == 0) throw new Exception("não achei o canal " + handle + " no YouTube");
            id = it.getJSONObject(0).getString("id");
        }
        JSONObject r = get(API + "search?part=id&type=video&eventType=live&channelId=" + enc(id) + "&key=" + enc(chave));
        JSONArray it = r.optJSONArray("items");
        if (it == null || it.length() == 0) return null;
        JSONObject vid = it.getJSONObject(0).optJSONObject("id");
        return vid == null ? null : vid.optString("videoId", null);
    }

    private String chatDoVideo(String video, String chave) throws Exception {
        JSONObject r = get(API + "videos?part=liveStreamingDetails&id=" + enc(video) + "&key=" + enc(chave));
        JSONArray it = r.optJSONArray("items");
        if (it == null || it.length() == 0) return null;
        JSONObject d = it.getJSONObject(0).optJSONObject("liveStreamingDetails");
        if (d == null) return null;
        String c = d.optString("activeLiveChatId", "");
        return c.isEmpty() ? null : c;
    }

    private static JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        int cod = c.getResponseCode();
        String r = Descritor.ler(cod >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (cod == 403 && r.contains("liveChatEnded")) throw new Exception("o chat da live terminou");
        if (cod == 403 && r.contains("quotaExceeded")) throw new Exception("acabou a cota do dia da chave do YouTube");
        if (cod == 400 || cod == 403) throw new Exception("o YouTube recusou a chave (" + Descritor.mensagem(r) + ")");
        if (cod >= 400) throw new Exception("erro " + cod + " do YouTube");
        return new JSONObject(r);
    }

    // ---------- comum ----------

    private void comentario(String rede, String autor, String texto) {
        try {
            JSONObject o = new JSONObject().put("rede", rede).put("autor", autor).put("texto", texto);
            tela.js("window.comentario && window.comentario(" + o + ")");
        } catch (Exception e) { /* nada */ }
    }

    private void estado(String rede, String texto) {
        tela.js("window.comentariosEstado && window.comentariosEstado(" + JSONObject.quote(rede) + "," + JSONObject.quote(texto) + ")");
    }

    private static String enc(String s) throws Exception { return URLEncoder.encode(s, "UTF-8"); }

    private void dormir(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { /* parar */ } }
}

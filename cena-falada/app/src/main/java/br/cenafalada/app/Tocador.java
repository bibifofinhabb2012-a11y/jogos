package br.cenafalada.app;

import android.os.Handler;
import android.os.Looper;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.VideoSize;
import androidx.media3.transformer.CompositionPlayer;

import java.util.ArrayList;
import java.util.List;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import org.json.JSONObject;

/**
 * Toca um clipe (só o trecho entre início e fim) para editar ouvindo.
 * Os tempos são contados do começo do clipe. A posição fica guardada a cada 100 ms,
 * para a página perguntar a qualquer hora sem esperar.
 */
final class Tocador {
    private final MainActivity tela;
    private final Handler h = new Handler(Looper.getMainLooper());
    private ExoPlayer p;
    volatile long posicao, duracao;
    volatile boolean tocando;
    private long pararEm = -1;
    /** efeitos de imagem do clipe aberto, aplicados na tela (null: imagem crua) */
    private List<Effect> efeitos;
    private String uriAberta;
    private long iniAberto, fimAberto;
    private float volumeAberto = 1f;
    private CompositionPlayer projeto;

    private final Runnable relogio = new Runnable() {
        @Override public void run() {
            if (p == null) return;
            posicao = Math.max(0, p.getCurrentPosition());
            long d = p.getDuration();
            if (d > 0) duracao = d;
            if (pararEm >= 0 && posicao >= pararEm) {
                pararEm = -1;
                p.pause();
                tela.js("window.trechoAcabou && window.trechoAcabou()");
            }
            h.postDelayed(this, 100);
        }
    };

    Tocador(MainActivity tela) { this.tela = tela; }

    void abrir(String uri, long ini, long fim, float volume) {
        h.post(() -> { cenaAberta = ""; soltarSons(); abrirJa(uri, ini, fim, volume); });
    }

    private void abrirJa(String uri, long ini, long fim, float volume) {
        uriAberta = uri; iniAberto = ini; fimAberto = fim; volumeAberto = volume;
        if (p == null) {
            p = new ExoPlayer.Builder(tela).build();
            p.setVideoTextureView(tela.palco.video);
            p.addListener(new Player.Listener() {
                @Override public void onVideoSizeChanged(VideoSize v) {
                    if (v.width > 0 && v.height > 0) tela.palco.tamanhoVideo(Math.round(v.width * v.pixelWidthHeightRatio), v.height);
                }
                @Override public void onIsPlayingChanged(boolean t) { tocando = t; }
                @Override public void onPlaybackStateChanged(int estado) {
                    contarPedacinho();
                    if (estado == Player.STATE_ENDED) tela.js("window.clipeAcabou && window.clipeAcabou()");
                }
                @Override public void onPlayerError(PlaybackException e) {
                    if (efeitos != null && !efeitos.isEmpty()) {
                        // o aparelho não aguentou os efeitos na tela: mostra a imagem crua e segue tocando
                        efeitos = null;
                        long agora = posicao;
                        cenaAberta = "";
                        h.post(() -> reabrirEm(agora));
                        tela.js("window.previaFalhou && window.previaFalhou(" + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
                        return;
                    }
                    tela.js("window.tocadorErro && window.tocadorErro(" + JSONObject.quote(e.getMessage() == null ? "erro" : e.getMessage()) + ")");
                }
            });
        }
        MediaItem.ClippingConfiguration corte = new MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(Math.max(0, ini))
                .setEndPositionMs(fim > ini ? fim : Long.MIN_VALUE)
                .build();
        try { p.setVideoEffects(efeitos == null ? new ArrayList<>() : efeitos); } catch (Exception e) { /* sem efeitos na tela */ }
        p.setMediaItem(new MediaItem.Builder().setUri(Midia.uri(uri)).setClippingConfiguration(corte).build());
        p.setVolume(volume);
        p.prepare();
        posicao = 0; duracao = Math.max(0, fim - ini); pararEm = -1;
        h.removeCallbacks(relogio);
        h.post(relogio);
    }

    /** Reabre na hora, sem fila: assim não passa na frente de outra cena que a página mandou abrir logo em seguida. */
    private void reabrirEm(long ms) {
        if (uriAberta == null) return;
        abrirJa(uriAberta, iniAberto, fimAberto, volumeAberto);
        p.seekTo(Math.max(0, ms)); posicao = Math.max(0, ms);
    }

    /**
     * Efeitos do clipe na imagem da tela. pedido: {clipe, fundo, formato, altura, clipes:[primeiro]} igual ao da exportação,
     * ou vazio para tirar. Reabre o clipe no mesmo ponto.
     */
    void efeitos(String pedido) {
        h.post(() -> {
            cenaAberta = "";
            efeitos = calcularEfeitos(pedido);
            if (p == null || uriAberta == null) return;
            long agora = posicao;
            boolean tocava = tocando;
            reabrirEm(agora);
            if (tocava) p.play();
        });
    }

    private List<Effect> calcularEfeitos(String pedido) {
        List<Effect> novos = null;
        try {
            if (pedido != null && !pedido.isEmpty()) {
                JSONObject o = new JSONObject(pedido);
                JSONObject c = o.getJSONObject("clipe");
                int[] tam = Exportador.tamanho(o, c);
                float f = 720f / Math.max(tam[0], tam[1]);
                int w = Math.round(tam[0] * Math.min(1f, f)) & ~1, hh = Math.round(tam[1] * Math.min(1f, f)) & ~1;
                JSONObject fundo = o.optJSONObject("fundo");
                String tipo = fundo == null ? "nenhum" : fundo.optString("tipo", "nenhum");
                novos = Exportador.efeitosDeImagem(tela, c, null, w, hh, tipo, Exportador.imagemDoFundo(tela, fundo), () -> posicao);
            }
        } catch (Exception e) {
            tela.js("window.previaFalhou && window.previaFalhou(" + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            novos = null;
        }
        return novos;
    }

    // ---------- a cena parada no ponto da agulha (prévia fixa da tela do projeto) ----------

    /** Quanto toca do pedacinho; igual ao cursor do projeto. */
    private static final long PEDACINHO_MS = 450;
    private String cenaAberta = "";
    /** Música, narração e faixas do pedacinho: um tocador por arquivo, guardado para o próximo passo. */
    private final java.util.LinkedHashMap<String, ExoPlayer> sons = new java.util.LinkedHashMap<>();
    private final List<ExoPlayer> tocandoAgora = new ArrayList<>();
    private boolean pedacinhoEsperando;
    private final Runnable pararPedacinho = this::pararPedacinhoJa;

    private void pararPedacinhoJa() {
        pedacinhoEsperando = false;
        h.removeCallbacks(this.pararPedacinho);
        for (ExoPlayer x : tocandoAgora) x.pause();
        tocandoAgora.clear();
    }

    private void soltarSons() {
        pararPedacinhoJa();
        for (ExoPlayer x : sons.values()) x.release();
        sons.clear();
    }

    /** O tempo do pedacinho só conta depois que todos os sons carregaram. */
    private void contarPedacinho() {
        if (!pedacinhoEsperando) return;
        for (ExoPlayer x : tocandoAgora) if (x.getPlaybackState() == Player.STATE_BUFFERING) return;
        pedacinhoEsperando = false;
        h.removeCallbacks(pararPedacinho);
        h.postDelayed(pararPedacinho, PEDACINHO_MS);
    }

    private ExoPlayer som(String uri) {
        ExoPlayer x = sons.remove(uri);
        if (x == null) {
            if (sons.size() >= 4) { String velho = sons.keySet().iterator().next(); sons.remove(velho).release(); }
            x = new ExoPlayer.Builder(tela).build();
            x.setTrackSelectionParameters(x.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, true).build());
            x.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int estado) { contarPedacinho(); }
                @Override public void onPlayerError(PlaybackException e) {
                    tela.js("window.previaSomFalhou && window.previaSomFalhou(" + JSONObject.quote(Diagnostico.erro(e)) + ")");
                }
            });
            x.setMediaItem(MediaItem.fromUri(Midia.uri(uri)));
            x.prepare();
        } else if (x.getPlaybackState() == Player.STATE_IDLE) x.prepare(); // depois de um erro, só volta assim
        sons.put(uri, x); // no fim: o mais usado fica
        return x;
    }

    /**
     * {foto, uri, ini, fim, vel, volume, q (ms do clipe), tocar, sons: [{uri, ms, volume}], efeitos (o mesmo pedido de efeitos)}.
     * Mostra o quadro parado; com "tocar", toca 450 ms da cena junto com tudo que soa naquele ponto.
     */
    void cenaPrevia(String json) {
        h.post(() -> {
            try {
                if (projeto != null) return; // o projeto está tocando na tela
                JSONObject o = new JSONObject(json);
                pararPedacinhoJa();
                boolean foto = o.optBoolean("foto"), toca = o.optBoolean("tocar");
                if (foto) { if (p != null) p.pause(); }
                else {
                    String uri = o.getString("uri"), ef = o.optString("efeitos");
                    long ini = o.optLong("ini"), fim = o.optLong("fim"), q = Math.max(0, Math.min(o.optLong("q"), Math.max(0, fim - ini - 1)));
                    float vol = (float) Math.max(0, Math.min(1, o.optDouble("volume", 1)));
                    String chave = uri + '|' + ini + '|' + fim + '|' + ef;
                    if (p == null || uriAberta == null || !chave.equals(cenaAberta)) {
                        efeitos = calcularEfeitos(ef);
                        abrirJa(uri, ini, fim, vol);
                        cenaAberta = chave;
                    } else if (p.getPlaybackState() == Player.STATE_IDLE) p.prepare();
                    p.pause();
                    p.setVolume(vol);
                    p.setPlaybackParameters(new androidx.media3.common.PlaybackParameters((float) Math.max(0.25, Math.min(4, o.optDouble("vel", 1)))));
                    p.seekTo(q); posicao = q; pararEm = -1;
                    if (toca) tocandoAgora.add(p);
                }
                if (!toca) return;
                org.json.JSONArray l = o.optJSONArray("sons");
                for (int i = 0; l != null && i < l.length() && i < 4; i++) {
                    JSONObject s = l.getJSONObject(i);
                    ExoPlayer x = som(s.getString("uri"));
                    if (tocandoAgora.contains(x)) continue; // o mesmo arquivo em duas faixas: toca uma vez
                    x.setVolume((float) Math.max(0, Math.min(1, s.optDouble("volume", 1))));
                    x.seekTo(Math.max(0, s.optLong("ms")));
                    tocandoAgora.add(x);
                }
                pedacinhoEsperando = true;
                for (ExoPlayer x : tocandoAgora) x.play();
                h.postDelayed(pararPedacinho, 2000); // reserva, se algum som não carregar
                contarPedacinho();
            } catch (Exception e) {
                tela.js("window.tocadorErro && window.tocadorErro(" + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    void projetoIrPara(long ms) { h.post(() -> { if (projeto != null) projeto.seekTo(Math.max(0, ms)); }); }

    // ---------- o projeto inteiro, com todos os efeitos, música e fundo ----------

    /** Posição do projeto para o mini tocador da página (3.6), de meio em meio segundo enquanto toca. */
    private final Runnable relogioProjeto = new Runnable() {
        @Override public void run() {
            if (projeto == null) return;
            try { tela.js("window.projetoPosicao && window.projetoPosicao(" + projeto.getCurrentPosition() + ")"); } catch (Exception e) { /* parou no meio */ }
            h.postDelayed(this, 500);
        }
    };

    /** Toca o projeto do começo, na tela. Resposta: window.projetoTocando(true|false) e window.projetoErro(motivo). */
    void tocarProjeto(String pedido) {
        h.post(() -> {
            pararProjeto();
            soltarSons();
            if (p != null) p.pause();
            try {
                JSONObject o = new JSONObject(pedido);
                int[] tam = Exportador.tamanho(o, o.getJSONArray("clipes").getJSONObject(0));
                tela.palco.tamanhoProjeto(tam[0], tam[1]);
                projeto = new CompositionPlayer.Builder(tela).build();
                projeto.addListener(new Player.Listener() {
                    @Override public void onIsPlayingChanged(boolean t) { tela.js("window.projetoTocando && window.projetoTocando(" + t + ")"); }
                    @Override public void onPlaybackStateChanged(int estado) {
                        if (estado == Player.STATE_ENDED) tela.js("window.projetoAcabou && window.projetoAcabou()");
                    }
                    @Override public void onPlayerError(PlaybackException e) {
                        tela.js("window.projetoErro && window.projetoErro(" + JSONObject.quote(Diagnostico.erro(e)) + ")");
                        h.post(Tocador.this::pararProjeto);
                    }
                });
                projeto.setVideoSurfaceView(tela.palco.projeto);
                projeto.setComposition(Exportador.montar(tela, o, 720));
                if (o.optLong("inicio") > 0) projeto.seekTo(o.optLong("inicio")); // tocar a partir da agulha
                projeto.prepare();
                projeto.play();
                h.removeCallbacks(relogioProjeto);
                h.postDelayed(relogioProjeto, 500);
            } catch (Throwable e) {
                pararProjeto();
                tela.js("window.projetoErro && window.projetoErro(" + JSONObject.quote(Diagnostico.erro(e)) + ")");
            }
        });
    }

    void pausarProjeto(boolean pausa) { h.post(() -> { if (projeto != null) { if (pausa) projeto.pause(); else projeto.play(); } }); }


    void pararProjeto() {
        h.removeCallbacks(relogioProjeto);
        if (projeto != null) { try { projeto.release(); } catch (Exception e) { /* nada */ } projeto = null; }
    }

    void tocar() { h.post(() -> { if (p != null) { if (p.getPlaybackState() == Player.STATE_ENDED) p.seekTo(0); pararEm = -1; p.play(); } }); }

    void pausar() { h.post(() -> { pararPedacinhoJa(); if (p != null) p.pause(); }); }

    void irPara(long ms) { h.post(() -> { if (p != null) { p.seekTo(Math.max(0, ms)); posicao = Math.max(0, ms); } }); }

    void velocidade(float v) { h.post(() -> { if (p != null) p.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(Math.max(0.25f, Math.min(4f, v)))); }); }

    void volume(float v) { h.post(() -> { if (p != null) p.setVolume(v); }); }

    /** Toca de a até b (ms do clipe) e para. */
    void trecho(long a, long b) { h.post(() -> { if (p != null) { p.seekTo(Math.max(0, a)); pararEm = b; p.play(); } }); }

    void fechar() {
        h.post(() -> {
            h.removeCallbacks(relogio);
            pararProjeto();
            if (p != null) { p.release(); p = null; }
            soltarSons();
            cenaAberta = "";
            uriAberta = null;
            tocando = false;
        });
    }
}

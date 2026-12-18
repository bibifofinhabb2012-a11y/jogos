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
        h.post(() -> {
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
                        if (estado == Player.STATE_ENDED) tela.js("window.clipeAcabou && window.clipeAcabou()");
                    }
                    @Override public void onPlayerError(PlaybackException e) {
                        if (efeitos != null && !efeitos.isEmpty()) {
                            // o aparelho não aguentou os efeitos na tela: mostra a imagem crua e segue tocando
                            efeitos = null;
                            long agora = posicao;
                            reabrir();
                            irPara(agora);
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
        });
    }

    private void reabrir() { if (uriAberta != null) abrir(uriAberta, iniAberto, fimAberto, volumeAberto); }

    /**
     * Efeitos do clipe na imagem da tela. pedido: {clipe, fundo, formato, altura, clipes:[primeiro]} igual ao da exportação,
     * ou vazio para tirar. Reabre o clipe no mesmo ponto.
     */
    void efeitos(String pedido) {
        h.post(() -> {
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
            efeitos = novos;
            if (p == null || uriAberta == null) return;
            long agora = posicao;
            boolean tocava = tocando;
            reabrir();
            irPara(agora);
            if (tocava) tocar();
        });
    }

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
                        tela.js("window.projetoErro && window.projetoErro(" + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
                        h.post(Tocador.this::pararProjeto);
                    }
                });
                projeto.setVideoSurfaceView(tela.palco.projeto);
                projeto.setComposition(Exportador.montar(tela, o, 720));
                projeto.prepare();
                projeto.play();
                h.removeCallbacks(relogioProjeto);
                h.postDelayed(relogioProjeto, 500);
            } catch (Throwable e) {
                pararProjeto();
                tela.js("window.projetoErro && window.projetoErro(" + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    void pausarProjeto(boolean pausa) { h.post(() -> { if (projeto != null) { if (pausa) projeto.pause(); else projeto.play(); } }); }


    void pararProjeto() {
        h.removeCallbacks(relogioProjeto);
        if (projeto != null) { try { projeto.release(); } catch (Exception e) { /* nada */ } projeto = null; }
    }

    void tocar() { h.post(() -> { if (p != null) { if (p.getPlaybackState() == Player.STATE_ENDED) p.seekTo(0); pararEm = -1; p.play(); } }); }

    void pausar() { h.post(() -> { if (p != null) p.pause(); }); }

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
            uriAberta = null;
            tocando = false;
        });
    }
}

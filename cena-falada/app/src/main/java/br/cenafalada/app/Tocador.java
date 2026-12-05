package br.cenafalada.app;

import android.os.Handler;
import android.os.Looper;

import androidx.media3.common.MediaItem;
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
            if (p == null) {
                p = new ExoPlayer.Builder(tela).build();
                p.addListener(new Player.Listener() {
                    @Override public void onIsPlayingChanged(boolean t) { tocando = t; }
                    @Override public void onPlaybackStateChanged(int estado) {
                        if (estado == Player.STATE_ENDED) tela.js("window.clipeAcabou && window.clipeAcabou()");
                    }
                    @Override public void onPlayerError(PlaybackException e) {
                        tela.js("window.tocadorErro && window.tocadorErro(" + JSONObject.quote(e.getMessage() == null ? "erro" : e.getMessage()) + ")");
                    }
                });
            }
            MediaItem.ClippingConfiguration corte = new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(Math.max(0, ini))
                    .setEndPositionMs(fim > ini ? fim : Long.MIN_VALUE)
                    .build();
            p.setMediaItem(new MediaItem.Builder().setUri(Midia.uri(uri)).setClippingConfiguration(corte).build());
            p.setVolume(volume);
            p.prepare();
            posicao = 0; duracao = Math.max(0, fim - ini); pararEm = -1;
            h.removeCallbacks(relogio);
            h.post(relogio);
        });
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
            if (p != null) { p.release(); p = null; }
            tocando = false;
        });
    }
}

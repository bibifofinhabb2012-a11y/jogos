package br.brinca.app;

import android.content.Context;
import android.view.SurfaceView;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * O player de verdade: toca o endereço de mídia direto (arquivo ou HLS) ou um arquivo baixado, sem passar pela página do site.
 * Só áudio desliga a faixa de vídeo (nada é decodificado). Pausa sozinho quando o fone sai e mantém a rede acordada com a tela apagada.
 * Use sempre na linha principal.
 */
class Tocador {
    interface Ouvinte {
        void pronto(double duracao);
        void acabou();
        void erro(String motivo);
    }

    private final ExoPlayer p;
    private final Ouvinte ouvinte;
    private final DefaultHttpDataSource.Factory http;
    private boolean avisouPronto;

    Tocador(Context c, Ouvinte o) {
        ouvinte = o;
        http = new DefaultHttpDataSource.Factory()
                .setUserAgent(Hls.UA).setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000).setReadTimeoutMs(30000);
        p = new ExoPlayer.Builder(c)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(c, http)))
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build();
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        p.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int estado) {
                if (estado == Player.STATE_READY && !avisouPronto) { avisouPronto = true; ouvinte.pronto(duracao()); }
                else if (estado == Player.STATE_ENDED) ouvinte.acabou();
            }
            @Override public void onPlayerError(PlaybackException e) {
                Throwable causa = e.getCause();
                ouvinte.erro(e.getErrorCodeName() + (causa != null ? ": " + causa.getMessage() : ""));
            }
        });
    }

    /** referer: alguns servidores de mídia só entregam se a página de origem vier junto (null para arquivo local). */
    void abrir(String url, String referer, boolean soAudio) {
        avisouPronto = false;
        Map<String, String> h = new HashMap<>();
        if (referer != null) h.put("Referer", referer);
        http.setDefaultRequestProperties(h);
        soAudio(soAudio);
        p.setMediaItem(MediaItem.fromUri(url));
        p.setPlayWhenReady(true);
        p.prepare();
    }

    void soAudio(boolean so) {
        p.setTrackSelectionParameters(p.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, so).build());
    }
    void tela(SurfaceView sv) { if (sv == null) p.clearVideoSurface(); else p.setVideoSurfaceView(sv); }

    void tocar() { p.setPlayWhenReady(true); if (p.getPlaybackState() == Player.STATE_ENDED) p.seekTo(0); }
    void pausar() { p.setPlayWhenReady(false); }
    void pular(double seg) {
        long d = p.getDuration();
        long alvo = p.getCurrentPosition() + (long) (seg * 1000);
        p.seekTo(Math.max(0, d == C.TIME_UNSET ? alvo : Math.min(d, alvo)));
    }
    void irPara(double seg) { p.seekTo((long) (seg * 1000)); }
    void taxa(float t) { p.setPlaybackParameters(new PlaybackParameters(t)); }
    void mudo(boolean m) { p.setVolume(m ? 0f : 1f); }

    boolean tocando() { return p.getPlayWhenReady() && p.getPlaybackState() == Player.STATE_READY; }
    boolean querTocar() { return p.getPlayWhenReady(); }
    boolean carregando() { return p.getPlaybackState() == Player.STATE_BUFFERING || p.getPlaybackState() == Player.STATE_IDLE; }
    double posicao() { return p.getCurrentPosition() / 1000.0; }
    double duracao() { long d = p.getDuration(); return d == C.TIME_UNSET ? 0 : d / 1000.0; }

    void liberar() { try { p.release(); } catch (Exception e) { /* nada */ } }
}

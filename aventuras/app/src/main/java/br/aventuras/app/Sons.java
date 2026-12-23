package br.aventuras.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.HandlerThread;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.aventuras.app.motor.Sintetizador;

/** Toca os sons do sintetizador. Tudo roda numa linha própria, para nunca segurar a tela. */
final class Sons {
    private final Context contexto;
    private final HandlerThread linha = new HandlerThread("sons");
    private final Handler h;
    private final Map<String, short[]> prontos = new HashMap<>();
    private AudioTrack fundo;
    private String fundoAtual = "";
    private float volumeFundo;

    Sons(Context c) {
        contexto = c.getApplicationContext();
        linha.start();
        h = new Handler(linha.getLooper());
    }

    /**
     * Toca os efeitos em fila.
     *
     * @param lado de -1 (esquerda) a 1 (direita)
     * @param sala número da sala para o som do modo fácil, ou 0
     */
    void efeitos(List<String> nomes, float lado, int sala) {
        if (!Ajustes.liga(contexto, Ajustes.EFEITOS)) return;
        float volume = Ajustes.numero(contexto, "volumeEfeitos") / 10f;
        if (volume <= 0) return;
        h.post(() -> {
            long espera = 0;
            for (String n : nomes) espera += Math.min(700, toca(efeito(n), volume, lado, espera) * 3 / 4);
            if (sala > 0) toca(prontos.computeIfAbsent("sala " + sala, k -> Sintetizador.sala(sala)), volume, 0, espera);
        });
    }

    private short[] efeito(String n) {
        return prontos.computeIfAbsent(n, Sintetizador::efeito);
    }

    /** Devolve a duração em milissegundos. */
    private long toca(short[] mono, float volume, float lado, long espera) {
        long dura = mono.length * 1000L / Sintetizador.TAXA;
        float e = Math.min(1, 1 - lado), d = Math.min(1, 1 + lado);
        h.postDelayed(() -> {
            short[] s = new short[mono.length * 2];
            for (int i = 0; i < mono.length; i++) {
                s[2 * i] = (short) (mono[i] * e);
                s[2 * i + 1] = (short) (mono[i] * d);
            }
            AudioTrack t = faixa(s, AudioFormat.CHANNEL_OUT_STEREO);
            if (t == null) return;
            t.setVolume(volume);
            t.play();
            h.postDelayed(t::release, dura + 400);
        }, espera);
        return dura;
    }

    private static AudioTrack faixa(short[] s, int canais) {
        try {
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(Sintetizador.TAXA)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(canais).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(s.length * 2)
                    .build();
            if (t.write(s, 0, s.length) == s.length) return t;
            t.release();
        } catch (RuntimeException e) {
            // sem saída de som livre agora: o jogo segue só com texto
        }
        return null;
    }

    void ambiente(String nome) {
        boolean liga = Ajustes.liga(contexto, Ajustes.AMBIENTE);
        float volume = Ajustes.numero(contexto, "volumeAmbiente") / 10f;
        String quer = liga && volume > 0 ? nome : "silencio";
        h.post(() -> {
            if (quer.equals(fundoAtual) && volume == volumeFundo) return;
            paraFundo();
            fundoAtual = quer;
            volumeFundo = volume;
            if (quer.equals("silencio")) return;
            short[] s = prontos.computeIfAbsent("fundo " + quer, k -> Sintetizador.ambiente(quer));
            fundo = faixa(s, AudioFormat.CHANNEL_OUT_MONO);
            if (fundo == null) return;
            fundo.setLoopPoints(0, s.length, -1);
            fundo.setVolume(volume);
            fundo.play();
        });
    }

    void pausa() {
        h.post(() -> {
            paraFundo();
            fundoAtual = "";
        });
    }

    private void paraFundo() {
        if (fundo != null) fundo.release();
        fundo = null;
    }

    void fecha() {
        h.post(this::paraFundo);
        linha.quitSafely();
    }
}

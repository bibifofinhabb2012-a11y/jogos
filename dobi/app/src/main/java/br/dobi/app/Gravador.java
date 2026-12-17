package br.dobi.app;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Grava o microfone (16 kHz, mono, 16 bits) e entrega um WAV. A ponte do WhatsApp converte para nota de voz. */
final class Gravador {
    static final int TAXA = 16000;
    static final int MAX_SEGUNDOS = 300;

    interface Fim { void pronto(byte[] wav, int segundos, String erro); }

    private volatile boolean gravando;
    private Thread fio;
    private long inicio;

    boolean ativo() { return gravando; }
    int segundos() { return gravando ? (int) ((System.currentTimeMillis() - inicio) / 1000) : 0; }

    /** Começa a gravar (precisa da permissão do microfone). Ao parar, chama `fim` (em outra thread). */
    void iniciar(Fim fim) {
        if (gravando) return;
        gravando = true;
        inicio = System.currentTimeMillis();
        fio = new Thread(() -> {
            AudioRecord ar = null;
            ByteArrayOutputStream pcm = new ByteArrayOutputStream();
            try {
                int minimo = AudioRecord.getMinBufferSize(TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int tam = Math.max(minimo, TAXA / 2);
                ar = new AudioRecord(MediaRecorder.AudioSource.MIC, TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, tam);
                if (ar.getState() != AudioRecord.STATE_INITIALIZED) { fim.pronto(null, 0, "Não consegui usar o microfone."); gravando = false; return; }
                ar.startRecording();
                byte[] b = new byte[4096];
                long limite = System.currentTimeMillis() + MAX_SEGUNDOS * 1000L;
                while (gravando && System.currentTimeMillis() < limite) {
                    int n = ar.read(b, 0, b.length);
                    if (n > 0) pcm.write(b, 0, n);
                    else if (n < 0) break;
                }
            } catch (Throwable e) {
                gravando = false;
                fim.pronto(null, 0, "Erro ao gravar: " + e.getMessage());
                return;
            } finally {
                gravando = false;
                if (ar != null) { try { ar.stop(); } catch (Throwable ignorado) { } ar.release(); }
            }
            byte[] dados = pcm.toByteArray();
            int seg = Math.max(1, dados.length / (TAXA * 2));
            if (dados.length < TAXA / 2) { fim.pronto(null, 0, "A gravação ficou curta demais."); return; }
            fim.pronto(embrulhar(dados), seg, null);
        }, "dobi-gravador");
        fio.start();
    }

    void parar() { gravando = false; }

    /** PCM cru -> WAV com cabeçalho. */
    static byte[] embrulhar(byte[] pcm) {
        ByteBuffer b = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVE".getBytes());
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(TAXA).putInt(TAXA * 2).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes()).putInt(pcm.length).put(pcm);
        return b.array();
    }
}

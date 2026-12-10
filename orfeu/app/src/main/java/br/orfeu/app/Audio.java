package br.orfeu.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaRecorder;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

/** WAV, gravar do microfone e abrir qualquer áudio (WhatsApp, MP3, M4A) para virar amostra. */
final class Audio {
    private Audio() {}

    static final class Som {
        final float[] amostras; final int taxa;
        Som(float[] a, int t) { amostras = a; taxa = t; }
        float segundos() { return amostras.length / (float) taxa; }
    }

    // ------------------------------------------------------------------ WAV

    static Som lerWav(File f) throws Exception {
        byte[] b = Files.readAllBytes(f.toPath());
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 12, fmt = 1, canais = 1, taxa = 24000, bits = 16, ini = -1, tam = 0;
        while (pos + 8 <= b.length) {
            int id = bb.getInt(pos), len = bb.getInt(pos + 4);
            if (id == 0x20746d66) { fmt = bb.getShort(pos + 8); canais = bb.getShort(pos + 10); taxa = bb.getInt(pos + 12); bits = bb.getShort(pos + 22); }
            if (id == 0x61746164) { ini = pos + 8; tam = Math.min(len, b.length - ini); break; }
            pos += 8 + len + (len & 1);
        }
        if (ini < 0) throw new Exception("não é um WAV");
        int bpa = bits / 8, n = tam / (bpa * canais);
        float[] x = new float[n];
        for (int i = 0; i < n; i++) {
            float s = 0;
            for (int ch = 0; ch < canais; ch++) {
                int o = ini + (i * canais + ch) * bpa;
                s += fmt == 3 ? bb.getFloat(o) : bits == 16 ? bb.getShort(o) / 32768f : bits == 8 ? ((b[o] & 255) - 128) / 128f : (bb.getInt(o) >> 8) / 8388608f;
            }
            x[i] = s / canais;
        }
        return new Som(x, taxa);
    }

    static void gravarWav(File f, float[] x, int taxa) throws Exception {
        f.getParentFile().mkdirs();
        ByteBuffer bb = ByteBuffer.allocate(44 + x.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(0x46464952).putInt(36 + x.length * 2).putInt(0x45564157).putInt(0x20746d66).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(taxa).putInt(taxa * 2).putShort((short) 2).putShort((short) 16)
                .putInt(0x61746164).putInt(x.length * 2);
        for (float v : x) bb.putShort((short) Math.max(-32768, Math.min(32767, Math.round(v * 32767))));
        try (OutputStream o = new FileOutputStream(f)) { o.write(bb.array()); }
    }

    static byte[] pcm16(float[] x) {
        byte[] b = new byte[x.length * 2];
        for (int i = 0; i < x.length; i++) {
            int v = Math.max(-32768, Math.min(32767, Math.round(x[i] * 32767)));
            b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }

    // ------------------------------------------------------------------ limpar a amostra

    static float[] reamostrar(float[] x, int de, int para) {
        if (de == para) return x;
        int n = (int) ((long) x.length * para / de);
        float[] y = new float[n];
        double r = (double) de / para;
        for (int i = 0; i < n; i++) {
            double p = i * r; int i0 = (int) p; double f = p - i0;
            y[i] = i0 + 1 < x.length ? (float) (x[i0] * (1 - f) + x[i0 + 1] * f) : x[Math.min(i0, x.length - 1)];
        }
        return y;
    }

    /** Tira o silêncio do começo e do fim, o desvio do zero, deixa no volume certo e corta em "max" segundos. */
    static float[] preparar(float[] x, int taxa, float max) {
        double media = 0;
        for (float v : x) media += v;
        media /= Math.max(1, x.length);
        float pico = 0;
        for (float v : x) pico = Math.max(pico, Math.abs(v - (float) media));
        if (pico < 1e-4) return new float[0];
        float lim = pico * 0.06f;
        int a = 0, b = x.length - 1;
        while (a < b && Math.abs(x[a] - media) < lim) a++;
        while (b > a && Math.abs(x[b] - media) < lim) b--;
        a = Math.max(0, a - taxa / 10);
        b = Math.min(x.length - 1, b + taxa / 5);
        int n = Math.min(b - a + 1, (int) (max * taxa));
        float[] y = new float[Math.max(0, n)];
        float g = 0.9f / pico;
        for (int i = 0; i < y.length; i++) y[i] = (float) ((x[a + i] - media) * g);
        return y;
    }

    // ------------------------------------------------------------------ abrir qualquer áudio

    /** Decodifica um áudio (Opus do WhatsApp, MP3, M4A, WAV) para mono na taxa pedida. */
    static Som abrir(Context c, Uri u, int taxaSaida) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(c, u, null);
        int faixa = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) { faixa = i; fmt = f; break; }
        }
        if (faixa < 0) throw new Exception("o arquivo não tem áudio");
        ex.selectTrack(faixa);
        MediaCodec dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
        dec.configure(fmt, null, null, 0);
        dec.start();
        int taxa = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE), canais = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean fimEntrada = false, fim = false;
        long limite = 120L * taxa * canais * 2; // até 2 minutos
        while (!fim) {
            if (!fimEntrada) {
                int i = dec.dequeueInputBuffer(10000);
                if (i >= 0) {
                    int n = ex.readSampleData(dec.getInputBuffer(i), 0);
                    if (n < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fimEntrada = true; }
                    else { dec.queueInputBuffer(i, 0, n, ex.getSampleTime(), 0); ex.advance(); }
                }
            }
            int o = dec.dequeueOutputBuffer(info, 10000);
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat nf = dec.getOutputFormat();
                taxa = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                canais = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            } else if (o >= 0) {
                ByteBuffer b = dec.getOutputBuffer(o);
                byte[] tmp = new byte[info.size];
                b.position(info.offset);
                b.get(tmp);
                pcm.write(tmp, 0, tmp.length);
                dec.releaseOutputBuffer(o, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || pcm.size() > limite) fim = true;
            }
        }
        dec.stop(); dec.release(); ex.release();
        byte[] b = pcm.toByteArray();
        int n = b.length / (2 * canais);
        float[] x = new float[n];
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < n; i++) {
            float s = 0;
            for (int ch = 0; ch < canais; ch++) s += bb.getShort((i * canais + ch) * 2) / 32768f;
            x[i] = s / canais;
        }
        return new Som(reamostrar(x, taxa, taxaSaida), taxaSaida);
    }

    // ------------------------------------------------------------------ gravar

    static final class Gravador {
        private AudioRecord ar;
        private Thread t;
        private volatile boolean gravando;
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
        volatile float nivel = 0;
        final int taxa = 24000;

        @SuppressLint("MissingPermission")
        void comecar() throws Exception {
            int min = AudioRecord.getMinBufferSize(taxa, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            ar = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, taxa, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, taxa));
            if (ar.getState() != AudioRecord.STATE_INITIALIZED) throw new Exception("o microfone não abriu");
            buf.reset();
            gravando = true;
            ar.startRecording();
            t = new Thread(() -> {
                byte[] b = new byte[taxa / 10 * 2];
                while (gravando) {
                    int n = ar.read(b, 0, b.length);
                    if (n <= 0) continue;
                    buf.write(b, 0, n);
                    long s = 0;
                    for (int i = 0; i + 1 < n; i += 2) { int v = (short) ((b[i] & 255) | (b[i + 1] << 8)); s += (long) v * v; }
                    nivel = (float) Math.sqrt(s / Math.max(1.0, n / 2.0)) / 32768f;
                }
            });
            t.start();
        }

        float[] parar() {
            gravando = false;
            try { if (t != null) t.join(1000); } catch (InterruptedException e) { /* nada */ }
            try { ar.stop(); } catch (Exception e) { /* nada */ }
            ar.release();
            byte[] b = buf.toByteArray();
            float[] x = new float[b.length / 2];
            for (int i = 0; i < x.length; i++) x[i] = ((short) ((b[2 * i] & 255) | (b[2 * i + 1] << 8))) / 32768f;
            return x;
        }

        float segundos() { return buf.size() / 2f / taxa; }
    }
}

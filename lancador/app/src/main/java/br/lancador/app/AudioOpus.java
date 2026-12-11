package br.lancador.app;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Transforma a voz da Ágata (o mesmo áudio que ela fala) num arquivo OGG/Opus, que é o formato que o WhatsApp usa
 * para mensagem de voz (o "áudio" com a bolinha). O Atendente manda esse arquivo como mensagem de voz pelo Baileys.
 *
 * Por que aqui e não no Atendente: o Atendente roda Node embutido, sem ffmpeg; já o Android tem o codificador de
 * Opus (c2.android.opus.encoder) e o empacotador OGG (MediaMuxer) prontos desde o Android 10 (API 29). Assim a voz
 * sai na qualidade e na voz escolhidas na Ágata, sem biblioteca nova e sem passar por conversão de ninguém.
 *
 * gerarOgg escolhe a voz igual ao Respostas.salvarAudio: Gemini ou ElevenLabs viram PCM direto; as outras (voz do
 * Android, Groq, gerada) passam pelo mecanismo do Android gravando um WAV, que a gente relê. Depois o PCM é
 * codificado em Opus e empacotado em OGG. Mono, para ficar leve e igual a uma mensagem de voz de verdade.
 */
final class AudioOpus {
    private AudioOpus() {}

    /** true se o aparelho tem como fazer o OGG/Opus (Android 10+ com o codificador). */
    static boolean disponivel() {
        return android.os.Build.VERSION.SDK_INT >= 29;
    }

    /**
     * Gera o áudio da fala da Ágata em OGG/Opus no arquivo saida. Bloqueia (chame fora da linha principal).
     * Devolve true se deu certo e o arquivo tem conteúdo.
     */
    static boolean gerarOgg(Context c, String texto, File saida) throws Exception {
        if (!disponivel()) throw new Exception("Preciso do Android 10 ou mais novo para mandar áudio.");
        int[] taxa = new int[1];
        byte[] pcm = vozParaPcm(c, texto, taxa);
        if (pcm == null || pcm.length < 200) throw new Exception("Não consegui gerar a voz.");
        pcmParaOgg(pcm, taxa[0], saida);
        return saida.exists() && saida.length() > 100;
    }

    /** Produz o PCM 16 bits mono da voz escolhida; taxa[0] recebe a taxa de amostragem. */
    private static byte[] vozParaPcm(Context c, String texto, int[] taxa) throws Exception {
        String v = Persona.voz(c);
        if (v.equals("gemini") || v.equals("eleven")) {
            byte[] pcm = Voz.limparFim(Voz.sintetizar(c, texto));
            taxa[0] = 24000;
            return pcm;
        }
        // voz do Android (ou Groq/gerada que caem nela): grava um WAV e relê
        File wav = File.createTempFile("agata", ".wav", c.getCacheDir());
        try {
            if (!falarParaWav(c, texto, wav)) throw new Exception("A voz do Android não gravou.");
            return lerWav(wav, taxa);
        } finally {
            wav.delete();
        }
    }

    /** Usa o mecanismo de voz do Android para gravar o texto num WAV. Espera terminar. */
    private static boolean falarParaWav(Context c, String texto, File wav) throws Exception {
        final java.util.concurrent.CountDownLatch pronto = new java.util.concurrent.CountDownLatch(1);
        final boolean[] ok = {false};
        final android.speech.tts.TextToSpeech[] t = new android.speech.tts.TextToSpeech[1];
        t[0] = new android.speech.tts.TextToSpeech(c.getApplicationContext(), st -> {
            if (st != android.speech.tts.TextToSpeech.SUCCESS) { pronto.countDown(); return; }
            t[0].setLanguage(new java.util.Locale("pt", "BR"));
            t[0].setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { ok[0] = true; pronto.countDown(); }
                @Override public void onError(String id) { pronto.countDown(); }
            });
            String limitado = texto.length() > 3900 ? texto.substring(0, 3900) : texto;
            if (t[0].synthesizeToFile(limitado, null, wav, "agata") != android.speech.tts.TextToSpeech.SUCCESS) pronto.countDown();
        });
        try { pronto.await(30, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* segue */ }
        try { t[0].shutdown(); } catch (Exception e) { /* já era */ }
        return ok[0] && wav.exists() && wav.length() > 100;
    }

    /** Lê um WAV PCM 16 bits; taxa[0] recebe a taxa. Mistura para mono se vier estéreo. */
    private static byte[] lerWav(File wav, int[] taxa) throws Exception {
        byte[] todo;
        try (FileInputStream in = new FileInputStream(wav)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            todo = bo.toByteArray();
        }
        if (todo.length < 44) throw new Exception("WAV curto demais.");
        ByteBuffer bb = ByteBuffer.wrap(todo).order(ByteOrder.LITTLE_ENDIAN);
        int canais = bb.getShort(22) & 0xffff;
        taxa[0] = bb.getInt(24);
        // acha o pedaço "data"
        int pos = 12;
        int ini = 44, tam = todo.length - 44;
        while (pos + 8 <= todo.length) {
            int id = bb.getInt(pos);
            int t = bb.getInt(pos + 4);
            if (id == 0x61746164) { ini = pos + 8; tam = Math.min(t, todo.length - ini); break; } // "data"
            pos += 8 + t + (t & 1);
        }
        if (canais <= 1) {
            byte[] mono = new byte[tam];
            System.arraycopy(todo, ini, mono, 0, tam);
            return mono;
        }
        // estéreo -> mono (média dos canais)
        int amostras = tam / (2 * canais);
        byte[] mono = new byte[amostras * 2];
        ByteBuffer src = ByteBuffer.wrap(todo, ini, tam).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer dst = ByteBuffer.wrap(mono).order(ByteOrder.LITTLE_ENDIAN);
        for (int k = 0; k < amostras; k++) {
            int soma = 0;
            for (int ch = 0; ch < canais; ch++) soma += src.getShort();
            dst.putShort((short) (soma / canais));
        }
        return mono;
    }

    /** Codifica o PCM (16 bits, mono) em Opus e empacota em OGG no arquivo saida. */
    static void pcmParaOgg(byte[] pcm, int taxa, File saida) throws Exception {
        if (saida.exists()) saida.delete();
        // o codificador de Opus aceita 8000, 12000, 16000, 24000 e 48000; se vier outra, cai para 24000
        int tx = (taxa == 8000 || taxa == 12000 || taxa == 16000 || taxa == 24000 || taxa == 48000) ? taxa : 24000;
        if (tx != taxa) pcm = reamostrar(pcm, taxa, tx);

        MediaFormat fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, tx, 1);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 24000);
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768);

        MediaCodec enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
        MediaMuxer mux = null;
        int trilha = -1;
        boolean iniciado = false;
        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();
            mux = new MediaMuxer(saida.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int lido = 0;
            boolean fimEntrada = false, fimSaida = false;
            long usPorAmostra = 1_000_000L;
            while (!fimSaida) {
                if (!fimEntrada) {
                    int ib = enc.dequeueInputBuffer(10000);
                    if (ib >= 0) {
                        ByteBuffer entrada = enc.getInputBuffer(ib);
                        entrada.clear();
                        int cabe = entrada.capacity();
                        int resta = pcm.length - lido;
                        int tamanho = Math.min(cabe, resta);
                        if (tamanho > 0) entrada.put(pcm, lido, tamanho);
                        long us = (lido / 2L) * usPorAmostra / tx;
                        if (tamanho >= resta) {
                            enc.queueInputBuffer(ib, 0, tamanho, us, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            fimEntrada = true;
                        } else {
                            enc.queueInputBuffer(ib, 0, tamanho, us, 0);
                            lido += tamanho;
                        }
                    }
                }
                int ob = enc.dequeueOutputBuffer(info, 10000);
                if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trilha = mux.addTrack(enc.getOutputFormat());
                    mux.start();
                    iniciado = true;
                } else if (ob >= 0) {
                    ByteBuffer saidaBuf = enc.getOutputBuffer(ob);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size > 0 && iniciado) {
                        saidaBuf.position(info.offset);
                        saidaBuf.limit(info.offset + info.size);
                        mux.writeSampleData(trilha, saidaBuf, info);
                    }
                    enc.releaseOutputBuffer(ob, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) fimSaida = true;
                }
            }
        } finally {
            try { enc.stop(); } catch (Exception e) { /* ignora */ }
            try { enc.release(); } catch (Exception e) { /* ignora */ }
            if (mux != null) {
                try { if (iniciado) mux.stop(); } catch (Exception e) { /* ignora */ }
                try { mux.release(); } catch (Exception e) { /* ignora */ }
            }
        }
    }

    /** Reamostragem simples (linear) para uma taxa que o Opus aceita. */
    private static byte[] reamostrar(byte[] pcm, int de, int para) {
        int n = pcm.length / 2;
        ByteBuffer src = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
        short[] a = new short[n];
        for (int k = 0; k < n; k++) a[k] = src.getShort();
        int m = (int) ((long) n * para / de);
        byte[] saida = new byte[m * 2];
        ByteBuffer dst = ByteBuffer.wrap(saida).order(ByteOrder.LITTLE_ENDIAN);
        for (int k = 0; k < m; k++) {
            double pos = (double) k * de / para;
            int i = (int) pos;
            double f = pos - i;
            int s0 = a[Math.min(i, n - 1)];
            int s1 = a[Math.min(i + 1, n - 1)];
            dst.putShort((short) (s0 + (s1 - s0) * f));
        }
        return saida;
    }
}

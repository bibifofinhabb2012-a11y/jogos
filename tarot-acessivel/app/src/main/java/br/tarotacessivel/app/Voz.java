package br.tarotacessivel.app;

import android.content.ClipData;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaPlayer;
import android.net.Uri;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Experimento: áudio da leitura com uma voz do Kendra (motor de fala instalado no celular). */
class Voz {
    static final String MOTOR = "app.kendra.voz";

    private final MainActivity tela;
    private TextToSpeech tts;
    private boolean pronto;
    private MediaPlayer toca;
    private File audio;
    private volatile int pedido;
    private volatile CountDownLatch espera;
    private volatile boolean deuErro;

    Voz(MainActivity tela) { this.tela = tela; }

    /** Abre o Kendra e responde com window.vozLista(nomes, erro). */
    void preparar() {
        if (pronto) { listar(); return; }
        try {
            tela.getPackageManager().getPackageInfo(MOTOR, 0);
        } catch (Exception e) {
            // sem isso o Android usaria outro motor sem avisar
            lista(new JSONArray(), "O Kendra não está instalado neste celular.");
            return;
        }
        if (tts != null) tts.shutdown();
        tts = new TextToSpeech(tela, estado -> tela.runOnUiThread(() -> {
            pronto = estado == TextToSpeech.SUCCESS;
            if (pronto) listar(); else lista(new JSONArray(), "Não consegui abrir o Kendra.");
        }), MOTOR);
    }

    private void listar() {
        ArrayList<String> nomes = new ArrayList<>();
        try {
            for (Voice v : tts.getVoices()) if ("pt".equals(v.getLocale().getLanguage()) || "por".equals(v.getLocale().getLanguage())) nomes.add(v.getName());
        } catch (Exception e) { /* motor sem lista */ }
        Collections.sort(nomes);
        lista(new JSONArray(nomes), nomes.isEmpty() ? "O Kendra não mostrou nenhuma voz em português." : "");
    }

    private void lista(JSONArray nomes, String erro) {
        tela.js("window.vozLista && window.vozLista(" + nomes + "," + JSONObject.quote(erro) + ")");
    }

    /** pedacos: textos curtos em JSON. Responde window.vozAndamento(feitos, total) e window.vozPronta(erro). */
    void gerar(String pedacos, String voz, String nome) {
        final int meu = ++pedido;
        parar();
        if (!pronto) { fim("Abra o Kendra primeiro."); return; }
        new Thread(() -> {
            File pasta = new File(tela.getCacheDir(), "audio");
            try {
                JSONArray textos = new JSONArray(pedacos);
                pasta.mkdirs();
                File[] velhos = pasta.listFiles();
                if (velhos != null) for (File v : velhos) v.delete();
                audio = null;
                for (Voice v : tts.getVoices()) if (v.getName().equals(voz)) { tts.setVoice(v); break; }
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { solta(); }
                    @Override public void onError(String id) { deuErro = true; solta(); }
                    @Override public void onStop(String id, boolean interrompido) { solta(); }
                    private void solta() { CountDownLatch l = espera; if (l != null) l.countDown(); }
                });
                File saida = new File(pasta, nome.replaceAll("[\\\\/:*?\"<>|]+", " ").trim() + ".m4a");
                try (Aac aac = new Aac(saida)) {
                    for (int i = 0; i < textos.length(); i++) {
                        if (meu != pedido) return;
                        File wav = new File(pasta, "trecho.wav");
                        deuErro = false;
                        espera = new CountDownLatch(1);
                        if (tts.synthesizeToFile(textos.getString(i), null, wav, "leitura" + i) != TextToSpeech.SUCCESS) throw new Exception("o Kendra recusou o texto");
                        if (!espera.await(10, TimeUnit.MINUTES)) throw new Exception("o Kendra demorou demais");
                        if (meu != pedido) return;
                        if (deuErro) throw new Exception("o Kendra não conseguiu falar um trecho");
                        aac.juntar(wav);
                        wav.delete();
                        tela.js("window.vozAndamento && window.vozAndamento(" + (i + 1) + "," + textos.length() + ")");
                    }
                    aac.terminar();
                }
                audio = saida;
                fim("");
            } catch (Exception e) {
                if (meu == pedido) fim(String.valueOf(e.getMessage()));
            }
        }).start();
    }

    private void fim(String erro) {
        tela.js("window.vozPronta && window.vozPronta(" + JSONObject.quote(erro) + ")");
    }

    void cancelar() {
        pedido++;
        if (tts != null) tts.stop();
        CountDownLatch l = espera;
        if (l != null) l.countDown();
        parar();
    }

    void ouvir() {
        parar();
        if (audio == null) return;
        try {
            toca = new MediaPlayer();
            toca.setDataSource(audio.getPath());
            toca.setOnCompletionListener(p -> parar());
            toca.prepare();
            toca.start();
        } catch (Exception e) { parar(); tela.js("window.aviso && window.aviso('Não consegui tocar o áudio.')"); }
    }

    void parar() {
        if (toca != null) { try { toca.release(); } catch (Exception e) { /* nada */ } toca = null; }
    }

    /** Manda o áudio; com pdf, vão os dois na mesma partilha. */
    void mandar(File pdf) {
        if (audio == null) return;
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            if (pdf != null) uris.add(FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, pdf));
            uris.add(FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, audio));
            Intent i;
            if (uris.size() > 1) {
                i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            } else {
                i = new Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, uris.get(0));
            }
            ClipData dados = ClipData.newRawUri("leitura", uris.get(0));
            for (int k = 1; k < uris.size(); k++) dados.addItem(new ClipData.Item(uris.get(k)));
            i.setClipData(dados);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            tela.runOnUiThread(() -> {
                try { tela.startActivity(Intent.createChooser(i, "Mandar a leitura")); }
                catch (Exception e) { tela.js("window.aviso && window.aviso('Não achei app para mandar o áudio.')"); }
            });
        } catch (Exception e) {
            tela.js("window.aviso && window.aviso(" + JSONObject.quote("Não consegui preparar o áudio: " + e.getMessage()) + ")");
        }
    }

    void fechar() {
        cancelar();
        if (tts != null) tts.shutdown();
        tts = null;
        pronto = false;
    }

    /** Junta vários WAV (16 bits, mesma taxa) num .m4a. */
    private static class Aac implements AutoCloseable {
        private final File saida;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        private MediaCodec codec;
        private MediaMuxer mux;
        private int trilha = -1, taxa, canais;
        private long quadros;

        Aac(File saida) { this.saida = saida; }

        void juntar(File wav) throws Exception {
            try (DataInputStream in = new DataInputStream(new FileInputStream(wav))) {
                byte[] c = new byte[8];
                in.readFully(new byte[12]); // RIFF, tamanho, WAVE
                int hz = 0, n = 0;
                while (true) {
                    in.readFully(c);
                    String id = new String(c, 0, 4, "US-ASCII");
                    int tam = ByteBuffer.wrap(c, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
                    if (id.equals("data")) break;
                    byte[] corpo = new byte[tam + (tam & 1)];
                    in.readFully(corpo);
                    if (id.equals("fmt ")) {
                        ByteBuffer f = ByteBuffer.wrap(corpo).order(ByteOrder.LITTLE_ENDIAN);
                        n = f.getShort(2);
                        hz = f.getInt(4);
                    }
                }
                if (hz == 0) throw new Exception("o áudio do Kendra veio num formato desconhecido");
                if (codec == null) abrir(hz, n);
                byte[] buf = new byte[4096];
                int k;
                while ((k = in.read(buf)) > 0) entrar(buf, k, false);
            }
        }

        private void abrir(int hz, int n) throws Exception {
            taxa = hz;
            canais = n;
            MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, hz, n);
            f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 64000);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            mux = new MediaMuxer(saida.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        }

        private void entrar(byte[] pcm, int tam, boolean ultimo) throws Exception {
            int feito = 0;
            do {
                int i = codec.dequeueInputBuffer(10000);
                if (i < 0) { sair(false); continue; }
                ByteBuffer b = codec.getInputBuffer(i);
                int k = Math.min(b.capacity(), tam - feito);
                if (k > 0) b.put(pcm, feito, k);
                long us = quadros * 1000000L / taxa;
                codec.queueInputBuffer(i, 0, k, us, ultimo ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                quadros += k / (2 * canais);
                feito += k;
                sair(false);
                if (ultimo) break;
            } while (feito < tam);
        }

        private void sair(boolean ateOFim) throws Exception {
            while (true) {
                int i = codec.dequeueOutputBuffer(info, ateOFim ? 10000 : 0);
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trilha = mux.addTrack(codec.getOutputFormat());
                    mux.start();
                } else if (i >= 0) {
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) mux.writeSampleData(trilha, codec.getOutputBuffer(i), info);
                    codec.releaseOutputBuffer(i, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
                } else if (!ateOFim) {
                    return;
                }
            }
        }

        void terminar() throws Exception {
            if (codec == null) throw new Exception("não havia texto para falar");
            entrar(new byte[0], 0, true);
            sair(true);
            mux.stop();
        }

        @Override public void close() {
            try { if (codec != null) codec.release(); } catch (Exception e) { /* nada */ }
            try { if (mux != null) mux.release(); } catch (Exception e) { /* nada */ }
        }
    }
}

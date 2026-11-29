package br.estudiosubliminal.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Recebe da página o áudio pronto em blocos (PCM 16 bits, intercalado) e grava em M4A (AAC)
 * ou WAV. No fim, copia para Música/Subliminais, onde qualquer reprodutor encontra.
 */
public class Exportador {
    private static final String PASTA = "Subliminais";
    private final MainActivity tela;

    private String formato;
    private String nome;
    private int taxa, canais;
    private File temp;

    // WAV
    private FileOutputStream saidaWav;
    private long bytesWav;

    // M4A
    private MediaCodec codec;
    private MediaMuxer muxer;
    private int faixa = -1;
    private boolean muxerIniciado;
    private long quadros;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

    private Uri ultimoUri;
    private String ultimoTipo;

    Exportador(MainActivity tela) { this.tela = tela; }

    synchronized String comecar(String nome, String formato, int taxa, int canais) {
        cancelar();
        this.nome = limparNome(nome);
        this.formato = "wav".equals(formato) ? "wav" : "m4a";
        this.taxa = taxa;
        this.canais = canais;
        try {
            temp = new File(tela.getCacheDir(), "exportando." + this.formato);
            if (temp.exists()) //noinspection ResultOfMethodCallIgnored
                temp.delete();
            if (this.formato.equals("wav")) {
                saidaWav = new FileOutputStream(temp);
                saidaWav.write(new byte[44]);
                bytesWav = 0;
            } else {
                MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, taxa, canais);
                f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                f.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
                f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536);
                codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
                codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                codec.start();
                muxer = new MediaMuxer(temp.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                faixa = -1;
                muxerIniciado = false;
                quadros = 0;
            }
            tela.exportando = true;
            return "";
        } catch (Exception e) {
            cancelar();
            return "Não consegui começar a gravação: " + e.getMessage();
        }
    }

    synchronized String bloco(String b64) {
        try {
            byte[] pcm = Base64.decode(b64, Base64.DEFAULT);
            if ("wav".equals(formato)) {
                saidaWav.write(pcm);
                bytesWav += pcm.length;
            } else {
                alimentar(pcm, false);
            }
            return "";
        } catch (Exception e) {
            cancelar();
            return "Falha ao gravar o áudio: " + e.getMessage();
        }
    }

    private void alimentar(byte[] pcm, boolean fim) {
        int pos = 0;
        int bytesPorQuadro = 2 * canais;
        while (pos < pcm.length || fim) {
            int i = codec.dequeueInputBuffer(10000);
            if (i >= 0) {
                ByteBuffer buf = codec.getInputBuffer(i);
                buf.clear();
                int n = Math.min(buf.remaining(), pcm.length - pos);
                n -= n % bytesPorQuadro;
                long tempo = quadros * 1000000L / taxa;
                if (n <= 0 && fim) {
                    codec.queueInputBuffer(i, 0, 0, tempo, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    escoar(true);
                    return;
                }
                buf.put(pcm, pos, n);
                codec.queueInputBuffer(i, 0, n, tempo, 0);
                pos += n;
                quadros += n / bytesPorQuadro;
            }
            escoar(false);
        }
    }

    private void escoar(boolean ateOFim) {
        while (true) {
            int o = codec.dequeueOutputBuffer(info, ateOFim ? 10000 : 0);
            if (o == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!ateOFim) return;
                continue;
            }
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                faixa = muxer.addTrack(codec.getOutputFormat());
                muxer.start();
                muxerIniciado = true;
                continue;
            }
            if (o < 0) continue;
            ByteBuffer saida = codec.getOutputBuffer(o);
            if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
            if (info.size > 0 && muxerIniciado && saida != null) {
                saida.position(info.offset);
                saida.limit(info.offset + info.size);
                muxer.writeSampleData(faixa, saida, info);
            }
            codec.releaseOutputBuffer(o, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
        }
    }

    /** Fecha o arquivo e copia para Música/Subliminais. Devolve JSON {ok, nome, pasta} ou {ok:false, erro}. */
    synchronized String terminar() {
        JSONObject r = new JSONObject();
        try {
            if ("wav".equals(formato)) {
                saidaWav.close();
                saidaWav = null;
                escreverCabecalhoWav(temp, bytesWav, taxa, canais);
            } else {
                alimentar(new byte[0], true);
                codec.stop();
                codec.release();
                codec = null;
                if (muxerIniciado) muxer.stop();
                muxer.release();
                muxer = null;
            }
            String arquivo = nome + "." + formato;
            String tipo = "wav".equals(formato) ? "audio/wav" : "audio/mp4";
            Uri uri = publicar(temp, arquivo, tipo);
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            ultimoUri = uri;
            ultimoTipo = tipo;
            r.put("ok", true);
            r.put("nome", arquivo);
            r.put("pasta", "Música, pasta " + PASTA);
        } catch (Exception e) {
            cancelar();
            try { r.put("ok", false); r.put("erro", String.valueOf(e.getMessage())); } catch (Exception ignorado) { }
        } finally {
            tela.exportando = false;
        }
        return r.toString();
    }

    synchronized void cancelar() {
        try { if (saidaWav != null) saidaWav.close(); } catch (Exception e) { /* nada */ }
        saidaWav = null;
        try { if (codec != null) { codec.stop(); codec.release(); } } catch (Exception e) { /* nada */ }
        codec = null;
        try { if (muxer != null) { if (muxerIniciado) muxer.stop(); muxer.release(); } } catch (Exception e) { /* nada */ }
        muxer = null;
        muxerIniciado = false;
        if (temp != null && temp.exists()) //noinspection ResultOfMethodCallIgnored
            temp.delete();
        tela.exportando = false;
    }

    private static void escreverCabecalhoWav(File f, long dados, int taxa, int canais) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) {
            ByteBuffer h = ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            h.put("RIFF".getBytes("US-ASCII")).putInt((int) (36 + dados)).put("WAVE".getBytes("US-ASCII"));
            h.put("fmt ".getBytes("US-ASCII")).putInt(16).putShort((short) 1).putShort((short) canais)
                    .putInt(taxa).putInt(taxa * canais * 2).putShort((short) (canais * 2)).putShort((short) 16);
            h.put("data".getBytes("US-ASCII")).putInt((int) dados);
            raf.seek(0);
            raf.write(h.array());
        }
    }

    private Uri publicar(File origem, String arquivo, String tipo) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = tela.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, arquivo);
            v.put(MediaStore.Audio.Media.MIME_TYPE, tipo);
            v.put(MediaStore.Audio.Media.TITLE, arquivo.substring(0, arquivo.lastIndexOf('.')));
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/" + PASTA);
            v.put(MediaStore.Audio.Media.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
            if (uri == null) throw new Exception("o Android não deixou criar o arquivo na pasta Música");
            try (InputStream in = new FileInputStream(origem); OutputStream out = cr.openOutputStream(uri)) {
                copiar(in, out);
            }
            v.clear();
            v.put(MediaStore.Audio.Media.IS_PENDING, 0);
            cr.update(uri, v, null, null);
            return uri;
        }
        @SuppressWarnings("deprecation")
        File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), PASTA);
        //noinspection ResultOfMethodCallIgnored
        pasta.mkdirs();
        File destino = new File(pasta, arquivo);
        try (InputStream in = new FileInputStream(origem); OutputStream out = new FileOutputStream(destino)) {
            copiar(in, out);
        }
        final Uri[] achado = {null};
        CountDownLatch espera = new CountDownLatch(1);
        MediaScannerConnection.scanFile(tela, new String[]{destino.getAbsolutePath()}, new String[]{tipo},
                (caminho, uri) -> { achado[0] = uri; espera.countDown(); });
        espera.await(10, TimeUnit.SECONDS);
        return achado[0];
    }

    private static void copiar(InputStream in, OutputStream out) throws Exception {
        byte[] b = new byte[1 << 16];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }

    private static String limparNome(String n) {
        String s = n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", " ").trim();
        if (s.isEmpty()) s = "Subliminal";
        if (s.length() > 80) s = s.substring(0, 80).trim();
        return s;
    }

    /** Abre o último áudio salvo no reprodutor do aparelho. */
    boolean abrir() {
        if (ultimoUri == null) return false;
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ultimoUri, ultimoTipo);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try { tela.startActivity(i); return true; } catch (Exception e) { return false; }
    }

    boolean compartilhar() {
        if (ultimoUri == null) return false;
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(ultimoTipo);
        i.putExtra(Intent.EXTRA_STREAM, ultimoUri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            Intent c = Intent.createChooser(i, "Compartilhar o subliminal");
            c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            tela.startActivity(c);
            return true;
        } catch (Exception e) { return false; }
    }
}

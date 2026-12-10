package br.orfeu.app;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Figurinha com som (0.6). Monta uma imagem quadrada (foto escolhida ou cartão colorido, com o texto escrito)
 * e um som (a voz do Orfeu falando, ou um áudio escolhido), e gera:
 *   - um vídeo MP4 512x512 com o som, para o WhatsApp virar figurinha (Criar figurinha, escolher o vídeo);
 *   - o som sozinho em M4A, para o "adicionar som" do editor de figurinhas do WhatsApp.
 * Só usa o codificador do próprio Android (MediaCodec e MediaMuxer): nenhuma biblioteca a mais.
 */
final class Figurinha {
    private Figurinha() {}

    static final int LADO = 512, QPS = 10;
    static final float MAX_SEGUNDOS = 10f;

    static final String[][] CORES = {
            {"roxo", "#5B2A86"}, {"azul", "#1F4E99"}, {"verde", "#1E7A46"}, {"vermelho", "#B3261E"},
            {"laranja", "#D9631E"}, {"rosa", "#C2185B"}, {"preto", "#111111"}, {"branco", "#F5F5F5"}};

    static int cor(String nome) {
        for (String[] c : CORES) if (c[0].equals(nome)) return Color.parseColor(c[1]);
        return Color.parseColor(CORES[0][1]);
    }

    // ---------------------------------------------------------------- imagem

    static Bitmap desenhar(File imagem, String escrito, String corNome) {
        Bitmap b = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int fundo = cor(corNome);
        cv.drawColor(fundo);
        if (imagem != null && imagem.exists()) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(imagem.getAbsolutePath(), o);
            int amostra = 1;
            while (o.outWidth / (amostra * 2) >= LADO && o.outHeight / (amostra * 2) >= LADO) amostra *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = amostra;
            Bitmap f = BitmapFactory.decodeFile(imagem.getAbsolutePath(), o);
            if (f != null) {
                // cobre o quadrado inteiro, cortando o que sobra no meio
                float esc = Math.max(LADO / (float) f.getWidth(), LADO / (float) f.getHeight());
                int w = Math.round(LADO / esc), hh = Math.round(LADO / esc);
                int x = Math.max(0, (f.getWidth() - w) / 2), y = Math.max(0, (f.getHeight() - hh) / 2);
                cv.drawBitmap(f, new Rect(x, y, Math.min(f.getWidth(), x + w), Math.min(f.getHeight(), y + hh)), new Rect(0, 0, LADO, LADO), new Paint(Paint.FILTER_BITMAP_FLAG));
                f.recycle();
            }
        }
        escrito = escrito == null ? "" : escrito.trim();
        if (!escrito.isEmpty()) {
            boolean claro = Color.luminance(fundo) > 0.6f && (imagem == null || !imagem.exists());
            TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            float tam = 96;
            StaticLayout l;
            int largura = LADO - 48;
            do {
                p.setTextSize(tam);
                l = StaticLayout.Builder.obtain(escrito, 0, escrito.length(), p, largura).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
                tam -= 6;
            } while (l.getHeight() > LADO - 48 && tam > 20);
            boolean comFoto = imagem != null && imagem.exists();
            float topo = comFoto ? LADO - 24 - l.getHeight() : (LADO - l.getHeight()) / 2f;
            cv.save();
            cv.translate(24, topo);
            // contorno para ler bem em cima da foto
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(4, p.getTextSize() / 8));
            p.setColor(claro ? Color.WHITE : Color.BLACK);
            l.draw(cv);
            p.setStyle(Paint.Style.FILL);
            p.setColor(claro ? Color.BLACK : Color.WHITE);
            l.draw(cv);
            cv.restore();
        }
        return b;
    }

    // ---------------------------------------------------------------- som

    private static final int[] TAXAS_AAC = {8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000};

    /** Deixa o som numa taxa que o AAC aceita, corta no máximo e põe um fim suave. */
    static float[] prepararSom(float[] pcm, int taxa, int[] taxaSaida) {
        int alvo = 44100;
        for (int t : TAXAS_AAC) if (t == taxa) alvo = taxa;
        if (alvo != taxa) {
            int n = (int) ((long) pcm.length * alvo / taxa);
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                double pos = (double) i * taxa / alvo;
                int a = (int) pos;
                double f = pos - a;
                float va = pcm[Math.min(a, pcm.length - 1)], vb = pcm[Math.min(a + 1, pcm.length - 1)];
                r[i] = (float) (va + (vb - va) * f);
            }
            pcm = r;
        }
        int max = (int) (MAX_SEGUNDOS * alvo);
        if (pcm.length > max) { float[] c = new float[max]; System.arraycopy(pcm, 0, c, 0, max); pcm = c; }
        int fim = Math.min(pcm.length, alvo / 50);
        for (int i = 0; i < fim; i++) pcm[pcm.length - 1 - i] *= i / (float) fim;
        taxaSaida[0] = alvo;
        return pcm;
    }

    private static final class Amostra {
        final byte[] dados; final long pts; final int flags;
        Amostra(ByteBuffer b, MediaCodec.BufferInfo i) {
            dados = new byte[i.size];
            b.position(i.offset);
            b.get(dados, 0, i.size);
            pts = i.presentationTimeUs; flags = i.flags;
        }
    }

    private static final class Faixa { MediaFormat formato; final List<Amostra> amostras = new ArrayList<>(); }

    private static Faixa codificarSom(float[] pcm, int taxa) throws Exception {
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, taxa, 1);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 96000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        c.start();
        Faixa faixa = new Faixa();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int pos = 0;
        boolean fimEntrada = false, fimSaida = false;
        try {
            while (!fimSaida) {
                if (!fimEntrada) {
                    int ie = c.dequeueInputBuffer(10000);
                    if (ie >= 0) {
                        ByteBuffer in = c.getInputBuffer(ie);
                        in.clear();
                        int cabe = Math.min(in.remaining() / 2, Math.min(4096, pcm.length - pos));
                        long pts = pos * 1000000L / taxa;
                        for (int i = 0; i < cabe; i++) {
                            float v = Math.max(-1f, Math.min(1f, pcm[pos + i]));
                            short s = (short) (v * 32767);
                            in.put((byte) (s & 0xff));
                            in.put((byte) ((s >> 8) & 0xff));
                        }
                        pos += cabe;
                        if (pos >= pcm.length) { c.queueInputBuffer(ie, 0, cabe * 2, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fimEntrada = true; }
                        else c.queueInputBuffer(ie, 0, cabe * 2, pts, 0);
                    }
                }
                int is = c.dequeueOutputBuffer(info, 10000);
                if (is == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) faixa.formato = c.getOutputFormat();
                else if (is >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) faixa.amostras.add(new Amostra(c.getOutputBuffer(is), info));
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) fimSaida = true;
                    c.releaseOutputBuffer(is, false);
                }
            }
        } finally { c.stop(); c.release(); }
        if (faixa.formato == null) throw new Exception("o codificador de som não respondeu");
        return faixa;
    }

    // ---------------------------------------------------------------- vídeo

    private static Faixa codificarImagem(Bitmap b, float segundos) throws Exception {
        MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, LADO, LADO);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 800000);
        f.setInteger(MediaFormat.KEY_FRAME_RATE, QPS);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        MediaCodec c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        c.start();
        // a imagem em YUV 4:2:0 uma vez só; todos os quadros são iguais
        int[] px = new int[LADO * LADO];
        b.getPixels(px, 0, LADO, 0, 0, LADO, LADO);
        byte[] y = new byte[LADO * LADO], u = new byte[LADO * LADO / 4], v = new byte[LADO * LADO / 4];
        for (int j = 0; j < LADO; j++) for (int i = 0; i < LADO; i++) {
            int p = px[j * LADO + i], r = (p >> 16) & 0xff, g = (p >> 8) & 0xff, bl = p & 0xff;
            y[j * LADO + i] = (byte) Math.max(0, Math.min(255, ((66 * r + 129 * g + 25 * bl + 128) >> 8) + 16));
            if ((j & 1) == 0 && (i & 1) == 0) {
                int k = (j / 2) * (LADO / 2) + i / 2;
                u[k] = (byte) Math.max(0, Math.min(255, ((-38 * r - 74 * g + 112 * bl + 128) >> 8) + 128));
                v[k] = (byte) Math.max(0, Math.min(255, ((112 * r - 94 * g - 18 * bl + 128) >> 8) + 128));
            }
        }
        int quadros = Math.max(2, (int) Math.ceil(segundos * QPS) + 1);
        Faixa faixa = new Faixa();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int feitos = 0;
        boolean fimSaida = false;
        try {
            while (!fimSaida) {
                if (feitos < quadros) {
                    int ie = c.dequeueInputBuffer(10000);
                    if (ie >= 0) {
                        Image im = c.getInputImage(ie);
                        if (im == null) throw new Exception("o codificador de vídeo não aceitou a imagem");
                        plano(im.getPlanes()[0], y, LADO, LADO);
                        plano(im.getPlanes()[1], u, LADO / 2, LADO / 2);
                        plano(im.getPlanes()[2], v, LADO / 2, LADO / 2);
                        long pts = feitos * 1000000L / QPS;
                        feitos++;
                        c.queueInputBuffer(ie, 0, LADO * LADO * 3 / 2, pts, feitos == quadros ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    }
                }
                int is = c.dequeueOutputBuffer(info, 10000);
                if (is == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) faixa.formato = c.getOutputFormat();
                else if (is >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) faixa.amostras.add(new Amostra(c.getOutputBuffer(is), info));
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) fimSaida = true;
                    c.releaseOutputBuffer(is, false);
                }
            }
        } finally { c.stop(); c.release(); }
        if (faixa.formato == null) throw new Exception("o codificador de vídeo não respondeu");
        return faixa;
    }

    private static void plano(Image.Plane pl, byte[] src, int w, int hh) {
        ByteBuffer d = pl.getBuffer();
        int ps = pl.getPixelStride(), rs = pl.getRowStride();
        for (int j = 0; j < hh; j++) {
            int base = j * rs;
            if (ps == 1) { d.position(base); d.put(src, j * w, Math.min(w, d.limit() - base)); }
            else for (int i = 0; i < w; i++) { int at = base + i * ps; if (at < d.limit()) d.put(at, src[j * w + i]); }
        }
    }

    private static void juntar(File saida, Faixa... faixas) throws Exception {
        if (saida.exists()) saida.delete();
        MediaMuxer m = new MediaMuxer(saida.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] ids = new int[faixas.length];
        for (int k = 0; k < faixas.length; k++) ids[k] = m.addTrack(faixas[k].formato);
        m.start();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int[] pos = new int[faixas.length];
        // intercala pelo tempo
        while (true) {
            int melhor = -1;
            long menor = Long.MAX_VALUE;
            for (int k = 0; k < faixas.length; k++)
                if (pos[k] < faixas[k].amostras.size() && faixas[k].amostras.get(pos[k]).pts < menor) { menor = faixas[k].amostras.get(pos[k]).pts; melhor = k; }
            if (melhor < 0) break;
            Amostra a = faixas[melhor].amostras.get(pos[melhor]++);
            info.set(0, a.dados.length, a.pts, a.flags & ~MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            m.writeSampleData(ids[melhor], ByteBuffer.wrap(a.dados), info);
        }
        m.stop();
        m.release();
    }

    /** Gera o vídeo e o som. Devolve {vídeo, som}. */
    static File[] criar(File pasta, String nome, Bitmap imagem, float[] pcm, int taxa) throws Exception {
        int[] t = new int[1];
        float[] som = prepararSom(pcm, taxa, t);
        float seg = som.length / (float) t[0];
        Faixa a = codificarSom(som, t[0]);
        Faixa v = codificarImagem(imagem, seg);
        pasta.mkdirs();
        File video = new File(pasta, nome + ".mp4"), audio = new File(pasta, nome + ".m4a");
        juntar(video, v, a);
        juntar(audio, a);
        return new File[]{video, audio};
    }

    /** Copia para a galeria (Filmes/Orfeu) ou para as músicas (Música/Orfeu), onde o WhatsApp acha. */
    static void paraGaleria(Context c, File f, boolean video) throws Exception {
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, f.getName());
        cv.put(MediaStore.MediaColumns.MIME_TYPE, video ? "video/mp4" : "audio/mp4");
        Uri onde;
        if (Build.VERSION.SDK_INT >= 29) {
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_MUSIC) + "/Orfeu");
            onde = video ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) : MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else onde = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        Uri u = c.getContentResolver().insert(onde, cv);
        if (u == null) throw new Exception("a galeria não aceitou");
        try (InputStream in = new FileInputStream(f); OutputStream o = c.getContentResolver().openOutputStream(u)) {
            byte[] b = new byte[1 << 16]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        }
    }
}

package br.cenafalada.app;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * Estúdio de áudio: pega um áudio (o som tirado de um vídeo, ou um áudio da galeria) e trata.
 * Operações, nesta ordem: cortar por tempo → reduzir ruído → tirar silêncios → efeitos (Dsp: estalos, voz clara,
 * equalizador, efeito, limitador suave) → normalizar → volume → aparecer/sumir.
 * Decodifica para PCM 16 bits (MediaExtractor + MediaCodec), faz as contas em float e codifica de novo em AAC (.m4a).
 * Guarda em audios/ (pasta do app) e em Música/Linear Video.
 *
 * Só usa android.media (sem bibliotecas externas), para dar para conferir a compilação aqui.
 * ATENÇÃO: em aparelho (3.4) só rodou o caminho do corte por tempo — decodificar, cortar, recodificar em AAC
 * e guardar, com dois áudios curtos, sem erro. Reduzir ruído, tirar silêncios, os efeitos do Dsp, normalizar,
 * volume e fades continuam sem teste em aparelho, assim como áudios longos e formatos fora de m4a/aac (ver ANOTACOES.md).
 */
final class EstudioAudio {
    interface Retorno {
        void progresso(int pct);
        void pronto(String json, String erro);
    }

    private static final int MAX_SEGUNDOS = 30 * 60;   // teto de 30 min, para não estourar a memória
    private final Context ctx;
    private volatile boolean ocupado;

    EstudioAudio(Context c) { this.ctx = c; }

    void processar(String uri, String nome, String opcoesJson, Retorno cb) {
        if (ocupado) { cb.pronto(null, "Já estou tratando outro áudio."); return; }
        ocupado = true;
        new Thread(() -> {
            try {
                rodar(uri, nome, opcoesJson, cb);
            } catch (OutOfMemoryError e) {
                cb.pronto(null, "Faltou memória para esse áudio. Corte um trecho menor ou tire o eco e a catedral.");
            } catch (Throwable e) {
                String m = e.getMessage();
                cb.pronto(null, m == null || m.isEmpty() || "null".equals(m) ? "erro inesperado (" + e.getClass().getSimpleName() + ")" : m);
            } finally {
                ocupado = false;
            }
        }, "estudio-audio").start();
    }

    // ---------------------------------------------------------------- pipeline

    private void rodar(String uri, String nome, String opcoesJson, Retorno cb) throws Exception {
        JSONObject op = new JSONObject(opcoesJson == null || opcoesJson.isEmpty() ? "{}" : opcoesJson);
        cb.progresso(2);

        Decodificado d = decodificar(uri);
        int sr = d.sampleRate, ch = Math.max(1, d.canais);
        float[] x = d.amostras;        // intercalado: [c0,c1,c0,c1,...]
        boolean cortado30 = d.cortado;
        cb.progresso(30);

        // 1) cortar por tempo (ini/fim em ms)
        long iniMs = op.optLong("ini", 0), fimMs = op.optLong("fim", 0);
        if (fimMs > 0 && fimMs > iniMs) {
            int ai = Math.max(0, (int) (iniMs * sr / 1000) * ch);
            int af = Math.min(x.length, (int) (fimMs * sr / 1000) * ch);
            if (ai >= x.length) throw new Exception("O começo está depois do fim do áudio.");
            if (af > ai) {
                float[] y = new float[af - ai];
                System.arraycopy(x, ai, y, 0, y.length);
                x = y;
            }
        }
        cb.progresso(38);

        // 2) reduzir ruído (expansor suave abaixo do piso estimado)
        if (op.optBoolean("ruido", false)) x = reduzirRuido(x, ch, sr, op.optString("ruidoNivel", "medio"));
        cb.progresso(52);

        // 3) tirar silêncios
        if (op.optBoolean("silencio", false)) {
            x = tirarSilencios(x, ch, sr, op.optString("silencioNivel", "medio"));
            if (x.length == 0) throw new Exception("Não sobrou som depois de tirar os silêncios. Use a sensibilidade leve ou desligue essa opção.");
        }
        cb.progresso(64);

        // 3b) efeitos de som (Dsp): estalos, voz clara, equalizador e o efeito escolhido (eco e catedral alongam o áudio com a cauda)
        if (op.optBoolean("cliques", false)) Dsp.tirarCliques(x, ch);
        if (op.optBoolean("vozClara", false)) Dsp.vozClara(x, ch, sr);
        Dsp.equalizar(x, ch, sr, op.optDouble("eqGraves", 0), op.optDouble("eqMedios", 0), op.optDouble("eqAgudos", 0));
        x = Dsp.efeito(op.optString("efeito", "nenhum"), x, ch, sr);
        // os efeitos deixam o som passar de 1 sem corte seco; aqui os picos são domados de leve (só se algum efeito rodou)
        if (op.optBoolean("cliques", false) || op.optBoolean("vozClara", false) || op.optDouble("eqGraves", 0) != 0
                || op.optDouble("eqMedios", 0) != 0 || op.optDouble("eqAgudos", 0) != 0
                || !"nenhum".equals(op.optString("efeito", "nenhum"))) Dsp.limitarSuave(x);

        // 4) normalizar: pelo pico (0,97) ou pelo volume médio (melhor para voz baixa)
        if (op.optBoolean("normalizar", false)) {
            if ("media".equals(op.optString("normalizarModo", "pico"))) Dsp.normalizarPelaMedia(x); else normalizar(x, 0.97f);
        }
        cb.progresso(70);

        // 5) volume
        int vol = op.optInt("volume", 100);
        if (vol != 100) { float g = vol / 100f; for (int i = 0; i < x.length; i++) x[i] *= g; if (vol > 100) Dsp.limitarSuave(x); }

        // 6) aparecer / sumir
        int apMs = op.optInt("aparecer", 0), suMs = op.optInt("sumir", 0);
        if (apMs > 0) rampa(x, ch, sr, apMs, true);
        if (suMs > 0) rampa(x, ch, sr, suMs, false);
        cb.progresso(74);

        // saída
        String base = (nome == null || nome.isEmpty() ? "audio" : nome.replaceAll("\\.[^.]+$", ""))
                .replaceAll("[\\\\/:*?\"<>|]", "-").trim();
        if (base.isEmpty()) base = "audio";
        File pasta = new File(ctx.getExternalFilesDir(null), "audios");
        pasta.mkdirs();
        File saida = new File(pasta, base + " (estúdio) " + (System.currentTimeMillis() % 100000) + ".m4a");

        codificar(x, sr, ch, saida, cb);
        cb.progresso(96);

        JSONObject o = new JSONObject()
                .put("cortado30", cortado30)
                .put("caminho", saida.getAbsolutePath())
                .put("nome", saida.getName())
                .put("duracao", (long) (x.length / (float) ch / sr * 1000));
        try { o.put("galeria", naPastaMusica(saida).toString()); }
        catch (Exception e) { o.put("avisoGaleria", String.valueOf(e.getMessage())); }
        cb.progresso(100);
        cb.pronto(o.toString(), "");
    }

    // ---------------------------------------------------------------- DSP

    private static float limitar(float v) { return v > 1f ? 1f : (v < -1f ? -1f : v); }

    private void normalizar(float[] x, float alvo) {
        float pico = 0;
        for (float v : x) { float a = Math.abs(v); if (a > pico) pico = a; }
        if (pico < 1e-4f) return;
        float g = alvo / pico;
        for (int i = 0; i < x.length; i++) x[i] = limitar(x[i] * g);
    }

    private void rampa(float[] x, int ch, int sr, int ms, boolean entrada) {
        int n = Math.min(x.length / ch, (int) ((long) ms * sr / 1000));
        for (int q = 0; q < n; q++) {
            float f = (float) q / n;                 // 0 → 1
            float g = f;                             // entrada: 0 no primeiro quadro; saída: q=0 é o último quadro, também 0
            int base = entrada ? q * ch : (x.length - (q + 1) * ch);
            for (int c = 0; c < ch; c++) x[base + c] *= g;
        }
    }

    /** Potência em janelas de ~20 ms, uma por quadro (todos os canais somados). */
    private float[] energia(float[] x, int ch, int sr, int janela) {
        int quadros = x.length / ch;
        int nJ = (quadros + janela - 1) / janela;
        float[] e = new float[nJ];
        for (int j = 0; j < nJ; j++) {
            double soma = 0; int cont = 0;
            for (int q = j * janela; q < Math.min(quadros, (j + 1) * janela); q++) {
                for (int c = 0; c < ch; c++) { float v = x[q * ch + c]; soma += v * v; cont++; }
            }
            e[j] = cont == 0 ? 0 : (float) Math.sqrt(soma / cont);
        }
        return e;
    }

    /** Estima o piso de ruído pelo percentil baixo das energias das janelas. */
    private float pisoRuido(float[] e) {
        float[] c = e.clone();
        java.util.Arrays.sort(c);
        int i = Math.max(0, Math.min(c.length - 1, (int) (c.length * 0.1f)));
        return c[i];
    }

    /** Expansor suave: janelas perto do piso de ruído são atenuadas; a fala passa inteira. */
    private float[] reduzirRuido(float[] x, int ch, int sr, String nivel) {
        int janela = Math.max(1, sr / 50);           // ~20 ms
        float[] e = energia(x, ch, sr, janela);
        float piso = pisoRuido(e);
        float fator = "forte".equals(nivel) ? 3.5f : "leve".equals(nivel) ? 1.8f : 2.6f;
        float limiar = piso * fator + 1e-5f;
        float[] ganho = new float[e.length];
        for (int j = 0; j < e.length; j++) {
            if (e[j] >= limiar) ganho[j] = 1f;
            else {
                float r = e[j] / limiar;             // 0 → 1
                ganho[j] = Math.max(0.12f, r * r);   // atenua o fundo sem cortar seco
            }
        }
        suavizar(ganho);                              // evita "pump"
        float[] y = x.clone();
        for (int q = 0; q < x.length / ch; q++) {
            float g = ganho[Math.min(ganho.length - 1, q / janela)];
            for (int c = 0; c < ch; c++) y[q * ch + c] *= g;
        }
        return y;
    }

    private void suavizar(float[] g) {
        for (int i = 1; i < g.length; i++) g[i] = g[i] * 0.4f + g[i - 1] * 0.6f;
        for (int i = g.length - 2; i >= 0; i--) g[i] = g[i] * 0.4f + g[i + 1] * 0.6f;
    }

    /** Tira trechos silenciosos longos, deixando uma folga curta (respiro). */
    private float[] tirarSilencios(float[] x, int ch, int sr, String nivel) {
        int janela = Math.max(1, sr / 50);
        float[] e = energia(x, ch, sr, janela);
        float piso = pisoRuido(e);
        float fator = "forte".equals(nivel) ? 1.6f : "leve".equals(nivel) ? 3.5f : 2.4f;
        float limiar = piso * fator + 1e-5f;
        int folgaJ = Math.max(1, (sr / janela) / 6);     // ~160 ms de folga
        int minJ = Math.max(2, (sr / janela) / 3);       // só corta silêncios acima de ~330 ms

        boolean[] manter = new boolean[e.length];
        for (int j = 0; j < e.length; j++) manter[j] = e[j] >= limiar;
        // alonga as regiões com som pela folga, dos dois lados
        boolean[] final_ = manter.clone();
        for (int j = 0; j < e.length; j++) if (manter[j])
            for (int k = -folgaJ; k <= folgaJ; k++) { int p = j + k; if (p >= 0 && p < e.length) final_[p] = true; }
        // silêncios curtos ficam (naturalidade)
        int j = 0;
        while (j < final_.length) {
            if (!final_[j]) {
                int ini = j; while (j < final_.length && !final_[j]) j++;
                if (j - ini < minJ) for (int k = ini; k < j; k++) final_[k] = true;
            } else j++;
        }
        // monta a saída
        int quadros = x.length / ch, mantidos = 0;
        for (int q = 0; q < quadros; q++) if (final_[Math.min(final_.length - 1, q / janela)]) mantidos++;
        float[] y = new float[mantidos * ch];
        int w = 0;
        for (int q = 0; q < quadros; q++) {
            if (final_[Math.min(final_.length - 1, q / janela)]) {
                for (int c = 0; c < ch; c++) y[w++] = x[q * ch + c];
            }
        }
        return y;
    }

    // ---------------------------------------------------------------- decodificar

    private static final class Decodificado { float[] amostras; int sampleRate; int canais; boolean cortado; }

    private Decodificado decodificar(String uri) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(ctx, paraUri(uri), null);
            int faixa = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String m = f.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("audio/")) { faixa = i; fmt = f; break; }
            }
            if (faixa < 0) throw new Exception("Esse arquivo não tem som.");
            ex.selectTrack(faixa);

            int sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int ch = fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            String mime = fmt.getString(MediaFormat.KEY_MIME);

            MediaCodec dec = MediaCodec.createDecoderByType(mime);
            dec.configure(fmt, null, null, 0);
            dec.start();

            java.io.ByteArrayOutputStream pcm = new java.io.ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean entradaFim = false, saidaFim = false, cortado = false;
            long maxBytes = (long) MAX_SEGUNDOS * sr * Math.max(1, ch) * 2L;
            while (!saidaFim) {
                if (!entradaFim) {
                    int ie = dec.dequeueInputBuffer(10000);
                    if (ie >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(ie);
                        int sz = ib == null ? -1 : ex.readSampleData(ib, 0);
                        if (sz < 0) { dec.queueInputBuffer(ie, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); entradaFim = true; }
                        else { dec.queueInputBuffer(ie, 0, sz, ex.getSampleTime(), 0); ex.advance(); }
                    }
                }
                int oe = dec.dequeueOutputBuffer(info, 10000);
                if (oe >= 0) {
                    if (info.size > 0) {
                        ByteBuffer ob = dec.getOutputBuffer(oe);
                        if (ob != null) {
                            byte[] pedaco = new byte[info.size];
                            ob.position(info.offset);
                            ob.get(pedaco);
                            pcm.write(pedaco);
                        }
                    }
                    dec.releaseOutputBuffer(oe, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) saidaFim = true;
                    if (pcm.size() > maxBytes) { saidaFim = true; cortado = true; }
                } else if (oe == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
            dec.stop();
            dec.release();

            byte[] bytes = pcm.toByteArray();
            ShortBuffer sb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            float[] f = new float[sb.remaining()];
            for (int i = 0; i < f.length; i++) f[i] = sb.get(i) / 32768f;

            Decodificado d = new Decodificado();
            d.amostras = f; d.sampleRate = sr; d.canais = Math.max(1, ch); d.cortado = cortado;
            return d;
        } finally {
            ex.release();
        }
    }

    // ---------------------------------------------------------------- codificar (AAC em .m4a)

    private void codificar(float[] x, int sr, int ch, File saida, Retorno cb) throws Exception {
        MediaFormat out = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, ch);
        out.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        out.setInteger(MediaFormat.KEY_BIT_RATE, 160000);
        out.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024);

        MediaCodec enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        enc.configure(out, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        enc.start();

        MediaMuxer mux = new MediaMuxer(saida.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int faixa = -1;
        boolean mux0 = false;

        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int total = x.length, lido = 0, ultimoPct = -1;
        boolean entradaFim = false, saidaFim = false;
        int porQuadro = ch * 1024;                       // alimenta ~1024 quadros por vez

        while (!saidaFim) {
            if (!entradaFim) {
                int ie = enc.dequeueInputBuffer(10000);
                if (ie >= 0) {
                    ByteBuffer ib = enc.getInputBuffer(ie);
                    ib.clear();
                    int n = Math.min(porQuadro, total - lido);
                    ByteBuffer curto = ib.order(ByteOrder.LITTLE_ENDIAN);
                    for (int i = 0; i < n; i++) {
                        int s = Math.round(limitar(x[lido + i]) * 32767f);
                        curto.putShort((short) s);
                    }
                    long pts = (long) ((lido / (double) ch) / sr * 1_000_000L);
                    if (n <= 0) { enc.queueInputBuffer(ie, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); entradaFim = true; }
                    else { enc.queueInputBuffer(ie, 0, n * 2, pts, 0); lido += n; if (lido >= total) { /* próximo laço manda o EOS */ } }
                }
            }
            int oe = enc.dequeueOutputBuffer(info, 10000);
            if (oe >= 0) {
                ByteBuffer ob = enc.getOutputBuffer(oe);
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                if (info.size > 0 && mux0) {
                    ob.position(info.offset);
                    ob.limit(info.offset + info.size);
                    mux.writeSampleData(faixa, ob, info);
                }
                enc.releaseOutputBuffer(oe, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) saidaFim = true;
            } else if (oe == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                faixa = mux.addTrack(enc.getOutputFormat());
                mux.start();
                mux0 = true;
            }
            if (total > 0) { int pct = 74 + Math.min(20, (int) (lido / (double) total * 20)); if (pct != ultimoPct) { ultimoPct = pct; cb.progresso(pct); } }
        }
        enc.stop();
        enc.release();
        boolean fechou = true;
        try { mux.stop(); } catch (Exception e) { fechou = false; }
        mux.release();
        if (!fechou || !mux0) { saida.delete(); throw new Exception("Não consegui gravar o arquivo de áudio."); }
    }

    // ---------------------------------------------------------------- util

    private Uri paraUri(String s) {
        if (s.startsWith("content://") || s.startsWith("file://")) return Uri.parse(s);
        return Uri.fromFile(new File(s));
    }

    /** Cópia em Música/Linear Video, para achar em outros apps. */
    private Uri naPastaMusica(File f) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Audio.Media.DISPLAY_NAME, f.getName());
        v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4");
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Linear Video");
            v.put(MediaStore.Audio.Media.IS_PENDING, 1);
            colecao = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File p = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Linear Video");
            p.mkdirs();
            v.put(MediaStore.Audio.Media.DATA, new File(p, f.getName()).getAbsolutePath());
            colecao = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        }
        Uri destino = ctx.getContentResolver().insert(colecao, v);
        if (destino == null) throw new Exception("não consegui criar em Música");
        try (OutputStream os = ctx.getContentResolver().openOutputStream(destino);
             FileInputStream is = new FileInputStream(f)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues fim = new ContentValues();
            fim.put(MediaStore.Audio.Media.IS_PENDING, 0);
            ctx.getContentResolver().update(destino, fim, null, null);
        }
        return destino;
    }

    long duracao(String caminho) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(ctx, paraUri(caminho));
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? 0 : Long.parseLong(d);
        } catch (Exception e) { return 0; }
        finally { try { r.release(); } catch (Exception e) { /* nada */ } }
    }
}

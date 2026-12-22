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

        // 1) cortar por tempo (ini/fim em ms): a decodificação já pula para o começo e para no fim, sem ler o resto
        long iniMs = Math.max(0, op.optLong("ini", 0)), fimMs = op.optLong("fim", 0);
        if (fimMs <= iniMs) fimMs = 0;                       // fim em zero (ou antes do começo) = até o final
        final boolean previa = op.optBoolean("previa", false);   // 5.0: só 8 s a partir do começo, sem guardar na Música
        if (previa && (fimMs == 0 || fimMs > iniMs + 8000)) fimMs = iniMs + 8000;
        // 5.0: perfil de ruído (um pedaço só de ruído do mesmo arquivo), decodificado à parte
        float[] perfilRuido = null;
        long pIni = Math.max(0, op.optLong("ruidoPerfilIni", 0)), pFim = op.optLong("ruidoPerfilFim", 0);
        if (pFim > pIni) {
            Decodificado r = decodificar(uri, pIni * 1000L, pFim * 1000L);
            perfilRuido = Dsp.perfilDeRuido(r.amostras, Math.max(1, r.canais));
            if (perfilRuido == null) throw new Exception("O pedaço de ruído é curto demais para servir de exemplo. Marque pelo menos meio segundo em que só se ouve o ruído.");
        }
        Decodificado d = decodificar(uri, iniMs * 1000L, fimMs * 1000L);
        int sr = d.sampleRate, ch = Math.max(1, d.canais);
        float[] x = d.amostras;        // intercalado: [c0,c1,c0,c1,...]
        int canaisOriginais = ch;
        if (ch > 2) { x = Dsp.paraEstereo(x, ch); ch = 2; Dsp.limitarSuave(x); }   // o AAC do celular recusa 5.1 e afins
        cb.progresso(38);

        // 2a) 5.0: ruído pelo perfil copiado do pedaço só de ruído (subtração espectral)
        if (perfilRuido != null) Dsp.reduzirRuidoPerfil(x, ch, sr, perfilRuido, "forte".equals(op.optString("ruidoNivel", "medio")) ? 2.4 : "leve".equals(op.optString("ruidoNivel", "medio")) ? 1.0 : 1.6);
        // 2) reduzir ruído (expansor suave abaixo do piso estimado)
        if (op.optBoolean("ruido", false)) Dsp.reduzirRuido(x, ch, sr, op.optString("ruidoNivel", "medio"));
        cb.progresso(52);

        // 3) tirar silêncios
        if (op.optBoolean("silencio", false)) {
            x = Dsp.tirarSilencios(x, ch, sr, op.optString("silencioNivel", "medio"));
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
        File pasta = previa ? new File(ctx.getCacheDir(), "previas") : new File(ctx.getExternalFilesDir(null), "audios");
        pasta.mkdirs();
        File saida = previa ? new File(pasta, "previa-" + (System.currentTimeMillis() % 100000) + ".m4a")
                : new File(pasta, base + " (estúdio) " + (System.currentTimeMillis() % 100000) + ".m4a");

        codificar(x, sr, ch, saida, cb);
        cb.progresso(96);

        JSONObject o = new JSONObject()
                .put("cortadoMin", d.limiteMin)
                .put("canaisOriginais", canaisOriginais)
                .put("caminho", saida.getAbsolutePath())
                .put("nome", saida.getName())
                .put("duracao", (long) (x.length / (float) ch / sr * 1000));
        if (previa) o.put("previa", true);
        else try { o.put("galeria", naPastaMusica(saida).toString()); }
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

    // ---------------------------------------------------------------- decodificar

    private static final class Decodificado { float[] amostras; int sampleRate; int canais; int limiteMin; }

    /**
     * Decodifica só o trecho pedido (iniUs..fimUs; fimUs 0 = até o final): pula direto para perto do começo e para
     * logo depois do fim. Escreve direto num vetor float (uma cópia só). O teto de tempo vem da memória do aparelho
     * (cerca de 1/16 da pilha em amostras, para sobrar espaço aos efeitos); passou disso, para ali e avisa (limiteMin > 0).
     */
    private Decodificado decodificar(String uri, long iniUs, long fimUs) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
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
            long durUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
            if (iniUs > 0) ex.seekTo(iniUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

            // teto de amostras pela memória e tamanho inicial pelo trecho pedido
            long maxAmostras = Math.max(1L << 20, Runtime.getRuntime().maxMemory() / 16);
            long fimReal = fimUs > 0 ? (durUs > 0 ? Math.min(fimUs, durUs) : fimUs) : durUs;
            long spanUs = fimReal - Math.max(0, iniUs);
            long inicial = spanUs > 0 ? (long) (spanUs / 1e6 * sr * Math.max(1, ch) * 1.05) + 8192 : (1L << 20);
            float[] buf = new float[(int) Math.min(inicial, maxAmostras)];
            int usados = 0;
            boolean cortado = false;

            dec = MediaCodec.createDecoderByType(mime);
            dec.configure(fmt, null, null, 0);
            dec.start();

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean entradaFim = false, saidaFim = false;
            long primeiroPts = -1;
            while (!saidaFim) {
                if (!entradaFim) {
                    int ie = dec.dequeueInputBuffer(10000);
                    if (ie >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(ie);
                        int sz = ib == null ? -1 : ex.readSampleData(ib, 0);
                        long t = sz < 0 ? 0 : ex.getSampleTime();
                        if (sz < 0 || (fimUs > 0 && t > fimUs + 200000L)) { dec.queueInputBuffer(ie, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); entradaFim = true; }
                        else { dec.queueInputBuffer(ie, 0, sz, t, 0); ex.advance(); }
                    }
                }
                int oe = dec.dequeueOutputBuffer(info, 10000);
                if (oe >= 0) {
                    if (info.size > 0) {
                        ByteBuffer ob = dec.getOutputBuffer(oe);
                        if (ob != null) {
                            if (primeiroPts < 0) primeiroPts = info.presentationTimeUs;
                            ob.position(info.offset);
                            ob.limit(info.offset + info.size);
                            ShortBuffer sb = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                            int n = sb.remaining();
                            if ((long) usados + n > maxAmostras) { n = (int) Math.max(0, maxAmostras - usados); cortado = true; saidaFim = true; }
                            if (usados + n > buf.length) buf = java.util.Arrays.copyOf(buf, (int) Math.min(maxAmostras, Math.max((long) usados + n, buf.length * 3L / 2)));
                            for (int k = 0; k < n; k++) buf[usados++] = sb.get() / 32768f;
                        }
                    }
                    dec.releaseOutputBuffer(oe, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) saidaFim = true;
                    if (fimUs > 0 && info.presentationTimeUs > fimUs + 100000L) saidaFim = true;
                } else if (oe == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
            ch = Math.max(1, ch);

            // aparar com precisão: o seek cai antes do pedido e o fim passou um pouco
            int quadros = usados / ch;
            long ini = 0, fim = quadros;
            if (primeiroPts >= 0) {
                if (iniUs > 0) ini = Math.max(0, Math.min(quadros, (iniUs - primeiroPts) * sr / 1000000L));
                if (fimUs > 0) fim = Math.max(ini, Math.min(quadros, (fimUs - primeiroPts) * sr / 1000000L));
            }
            if (iniUs > 0 && ini >= quadros) throw new Exception("O começo está depois do fim do áudio.");
            float[] f = (ini == 0 && fim == quadros && buf.length == usados) ? buf
                    : java.util.Arrays.copyOfRange(buf, (int) ini * ch, (int) fim * ch);

            Decodificado d = new Decodificado();
            d.amostras = f; d.sampleRate = sr; d.canais = ch;
            d.limiteMin = cortado ? (int) (maxAmostras / ch / sr / 60) : 0;
            return d;
        } finally {
            if (dec != null) { try { dec.stop(); } catch (Exception e) { /* nada */ } try { dec.release(); } catch (Exception e) { /* nada */ } }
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
        if (!fechou || !mux0) { saida.delete(); throw new Exception("Não consegui gravar o arquivo de áudio. O celular pode estar sem espaço ou não aceitar este formato: libere espaço, ou corte um trecho menor, e tente de novo."); }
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

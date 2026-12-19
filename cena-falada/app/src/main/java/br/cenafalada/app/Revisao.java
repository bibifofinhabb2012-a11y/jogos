package br.cenafalada.app;

import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Revisão do vídeo pronto, sem internet e sem IA: procura o que quem não vê não percebe sozinho.
 * Imagem: quadros escuros demais (tela preta) olhando um quadro por segundo.
 * Som: trechos mudos, trechos com o som estourado (cortado no máximo) e volume geral baixo.
 * Resposta: window.revisao(id, json, erro), json = {duracao, semSom, escuroTodo, picoDb, mediaDb,
 * achados:[{tipo: "preto"|"mudo"|"estourado", de, ate}]} (tempos em ms). O texto falado é montado pela página.
 */
final class Revisao {
    private Revisao() {}

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    /** Olha no máximo os primeiros 15 minutos do som. */
    private static final long LIMITE_US = 15L * 60 * 1000 * 1000;
    static final int BALDE_MS = 100;
    static final int LUZ_PRETA = 14;
    static final float RMS_MUDO = 0.001f;      // cerca de -60 dB
    static final float PICO_ESTOURO = 0.985f;

    static void revisar(MainActivity tela, String id, String uri) {
        fila.execute(() -> {
            try {
                JSONObject r = analisar(tela, uri, t -> tela.js("window.revisaoProgresso && window.revisaoProgresso(" + JSONObject.quote(id) + "," + JSONObject.quote(t) + ")"));
                tela.js("window.revisao && window.revisao(" + JSONObject.quote(id) + "," + JSONObject.quote(r.toString()) + ",'')");
            } catch (Throwable e) {
                tela.js("window.revisao && window.revisao(" + JSONObject.quote(id) + ",''," + JSONObject.quote("Não consegui revisar o vídeo: " + e.getMessage()) + ")");
            }
        });
    }

    static JSONObject analisar(android.content.Context ctx, String uri, Batidas.Aviso aviso) throws Exception {
        return analisar(ctx, uri, aviso, true, true, 0);
    }

    /**
     * imagem/som: o que olhar (o cursor do projeto pede o som primeiro, que é rápido, e a imagem depois).
     * pausasMinMs > 0 também acha "pausa": trechos bem mais baixos que a média da voz (12% dela, uns -18 dB),
     * de pelo menos pausasMinMs. Serve para fala, onde o silêncio de verdade (-60 dB) quase nunca acontece.
     */
    static JSONObject analisar(android.content.Context ctx, String uri, Batidas.Aviso aviso, boolean imagem, boolean som, long pausasMinMs) throws Exception {
        JSONArray achados = new JSONArray();
        long duracaoMs = 0;
        boolean escuroTodo = false;

        // ---- imagem ----
        MediaMetadataRetriever mr = new MediaMetadataRetriever();
        try {
            mr.setDataSource(ctx, Midia.uri(uri));
            String d = mr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            duracaoMs = d == null ? 0 : Long.parseLong(d);
            boolean temVideo = "yes".equals(mr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
            if (imagem && temVideo && duracaoMs > 0) {
                if (aviso != null) aviso.dizer("Olhando a imagem.");
                long passo = Math.max(1000, duracaoMs / 240);
                int n = (int) (duracaoMs / passo) + 1;
                boolean[] escuro = new boolean[n];
                int lidos = 0, escuros = 0;
                for (int k = 0; k < n; k++) {
                    long t = Math.min(duracaoMs - 1, k * passo);
                    Bitmap b = Build.VERSION.SDK_INT >= 27
                            ? mr.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 48, 48)
                            : mr.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (b == null) continue;
                    lidos++;
                    if (Analise.luz(b) < LUZ_PRETA) { escuro[k] = true; escuros++; }
                    b.recycle();
                }
                if (lidos > 0 && escuros >= lidos * 0.95) escuroTodo = true;
                else for (long[] tr : trechos(escuro, passo, 1500)) achados.put(new JSONObject().put("tipo", "preto").put("de", tr[0]).put("ate", Math.min(duracaoMs, tr[1])));
            }
        } finally {
            try { mr.release(); } catch (Exception e) { /* nada */ }
        }

        // ---- som ----
        if (!som) return new JSONObject().put("duracao", duracaoMs).put("escuroTodo", escuroTodo).put("achados", achados);
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(ctx, Midia.uri(uri), null);
        int faixa = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) { faixa = i; fmt = f; break; }
        }
        JSONObject r = new JSONObject();
        if (faixa < 0) {
            ex.release();
            r.put("duracao", duracaoMs).put("semSom", true).put("escuroTodo", escuroTodo).put("achados", achados);
            return r;
        }
        if (aviso != null) aviso.dizer("Ouvindo o som.");
        ex.selectTrack(faixa);
        long duracaoUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : duracaoMs * 1000;
        MediaCodec dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
        dec.configure(fmt, null, null, 0);
        dec.start();
        int taxa = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int canais = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int baldes = (int) Math.min(LIMITE_US / 1000 / BALDE_MS, Math.max(10, duracaoUs / 1000 / BALDE_MS + 20));
        float[] pico = new float[baldes], soma = new float[baldes];
        int[] cont = new int[baldes], estouros = new int[baldes];
        long quadrosTotal = 0;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean fimEntrada = false, fimSaida = false, emFloat = false;
        long ultimoAviso = 0;
        try {
            while (!fimSaida) {
                if (!fimEntrada) {
                    int ie = dec.dequeueInputBuffer(10000);
                    if (ie >= 0) {
                        ByteBuffer b = dec.getInputBuffer(ie);
                        int n = b == null ? -1 : ex.readSampleData(b, 0);
                        if (n < 0 || ex.getSampleTime() > LIMITE_US) {
                            dec.queueInputBuffer(ie, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            fimEntrada = true;
                        } else {
                            dec.queueInputBuffer(ie, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int is = dec.dequeueOutputBuffer(info, 10000);
                if (is == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat nf = dec.getOutputFormat();
                    taxa = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    canais = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    emFloat = nf.containsKey(MediaFormat.KEY_PCM_ENCODING) && nf.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT;
                } else if (is >= 0) {
                    ByteBuffer out = dec.getOutputBuffer(is);
                    if (out != null && info.size > 0) {
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        java.nio.ShortBuffer sb = emFloat ? null : out.order(ByteOrder.nativeOrder()).asShortBuffer();
                        java.nio.FloatBuffer fb = emFloat ? out.order(ByteOrder.nativeOrder()).asFloatBuffer() : null;
                        int quadros = (emFloat ? fb.remaining() : sb.remaining()) / Math.max(1, canais);
                        for (int q = 0; q < quadros; q++) {
                            int balde = (int) Math.min(baldes - 1, (quadrosTotal + q) * 1000L / taxa / BALDE_MS);
                            float m = 0, forte = 0;
                            for (int k = 0; k < canais; k++) {
                                float s = emFloat ? fb.get(q * canais + k) : sb.get(q * canais + k) / 32768f;
                                m += s;
                                forte = Math.max(forte, Math.abs(s));
                            }
                            m /= canais;
                            soma[balde] += m * m;
                            cont[balde]++;
                            if (forte > pico[balde]) pico[balde] = forte;
                            if (forte >= PICO_ESTOURO) estouros[balde]++;
                        }
                        quadrosTotal += quadros;
                    }
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) fimSaida = true;
                    if (aviso != null && System.currentTimeMillis() - ultimoAviso > 2500 && duracaoUs > 0) {
                        ultimoAviso = System.currentTimeMillis();
                        int pct = (int) Math.min(99, 100 * info.presentationTimeUs / Math.min(duracaoUs, LIMITE_US));
                        aviso.dizer("Ouvindo o som: " + pct + " por cento.");
                    }
                    dec.releaseOutputBuffer(is, false);
                }
            }
        } finally {
            try { dec.stop(); } catch (Exception e) { /* nada */ }
            dec.release();
            ex.release();
        }
        int usados = 0;
        for (int b = 0; b < baldes; b++) if (cont[b] > 0) usados = b + 1;
        if (usados == 0) throw new Exception("o som veio vazio");
        boolean[] mudo = new boolean[usados], estourado = new boolean[usados];
        float picoGeral = 0;
        double somaVoz = 0; long contVoz = 0;
        int baldesMudos = 0;
        for (int b = 0; b < usados; b++) {
            float rms = cont[b] == 0 ? 0 : (float) Math.sqrt(soma[b] / cont[b]);
            mudo[b] = rms < RMS_MUDO;
            if (mudo[b]) baldesMudos++; else { somaVoz += soma[b]; contVoz += cont[b]; }
            estourado[b] = estouros[b] >= 3;
            picoGeral = Math.max(picoGeral, pico[b]);
        }
        boolean mudoTodo = baldesMudos >= usados * 0.97;
        if (!mudoTodo) for (long[] tr : trechos(mudo, BALDE_MS, 3000)) achados.put(new JSONObject().put("tipo", "mudo").put("de", tr[0]).put("ate", tr[1]));
        if (pausasMinMs > 0) {
            double st = 0; long ct = 0;
            for (int b = 0; b < usados; b++) { st += soma[b]; ct += cont[b]; }
            float media = ct == 0 ? 0 : (float) Math.sqrt(st / ct);
            float lim = Math.max(RMS_MUDO, media * 0.12f);
            boolean[] calado = new boolean[usados];
            for (int b = 0; b < usados; b++) calado[b] = cont[b] == 0 || Math.sqrt(soma[b] / cont[b]) < lim;
            for (long[] tr : trechos(calado, BALDE_MS, pausasMinMs)) achados.put(new JSONObject().put("tipo", "pausa").put("de", tr[0]).put("ate", tr[1]));
        }
        int baldesEstourados = 0;
        for (boolean e : estourado) if (e) baldesEstourados++;
        if (baldesEstourados >= 3) for (long[] tr : trechos(estourado, BALDE_MS, 200)) achados.put(new JSONObject().put("tipo", "estourado").put("de", tr[0]).put("ate", tr[1]));
        double mediaDb = contVoz == 0 ? -120 : 20 * Math.log10(Math.max(1e-6, Math.sqrt(somaVoz / contVoz)));
        double picoDb = 20 * Math.log10(Math.max(1e-6, picoGeral));
        if (duracaoMs <= 0) duracaoMs = Math.round(usados * (double) BALDE_MS);
        r.put("duracao", duracaoMs).put("semSom", false).put("mudoTodo", mudoTodo).put("escuroTodo", escuroTodo)
                .put("picoDb", Math.round(picoDb * 10) / 10.0).put("mediaDb", Math.round(mediaDb * 10) / 10.0).put("achados", achados);
        return r;
    }

    /**
     * Trechos seguidos marcados com pelo menos minMs de duração. Cada posição vale passoMs.
     * Devolve {começo, fim} em ms. Lacunas de uma só posição dentro de um trecho não o partem.
     */
    static List<long[]> trechos(boolean[] marca, long passoMs, long minMs) {
        List<long[]> r = new ArrayList<>();
        int ini = -1, vazias = 0, ultimo = -1;
        for (int k = 0; k <= marca.length; k++) {
            boolean m = k < marca.length && marca[k];
            if (m) {
                if (ini < 0) ini = k;
                ultimo = k;
                vazias = 0;
            } else if (ini >= 0) {
                vazias++;
                if (vazias > 1 || k == marca.length) {
                    long de = ini * passoMs, ate = (ultimo + 1) * passoMs;
                    if (ate - de >= minMs) r.add(new long[]{de, ate});
                    ini = -1; vazias = 0;
                }
            }
        }
        return r;
    }
}

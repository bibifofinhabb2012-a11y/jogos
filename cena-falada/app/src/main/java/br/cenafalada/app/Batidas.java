package br.cenafalada.app;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Acha as batidas de uma música, sem internet: decodifica o som, mede a força de cada pedacinho de ~23 ms,
 * marca onde a força sobe de repente (ataques), descobre o andamento pela repetição desses ataques
 * e encaixa uma grade de batidas no lugar onde elas mais coincidem com os ataques.
 * Resposta: window.batidas(id, json, erro), json = {bpm, batidas:[ms], duracao, animado (ms do trecho mais forte), forca:[0..1 a cada segundo]}.
 */
final class Batidas {
    private Batidas() {}

    private static final ExecutorService fila = Executors.newSingleThreadExecutor();
    /** Analisa no máximo os primeiros 8 minutos. */
    private static final long LIMITE_US = 8L * 60 * 1000 * 1000;

    static void analisar(MainActivity tela, String id, String uri) {
        fila.execute(() -> {
            try {
                JSONObject r = analisar(tela, uri, t -> tela.js("window.batidasProgresso && window.batidasProgresso(" + JSONObject.quote(id) + "," + JSONObject.quote(t) + ")"));
                tela.js("window.batidas && window.batidas(" + JSONObject.quote(id) + "," + JSONObject.quote(r.toString()) + ",'')");
            } catch (Throwable e) {
                tela.js("window.batidas && window.batidas(" + JSONObject.quote(id) + ",''," + JSONObject.quote("Não consegui ouvir as batidas da música: " + e.getMessage()) + ")");
            }
        });
    }

    interface Aviso { void dizer(String t); }

    static JSONObject analisar(android.content.Context ctx, String uri, Aviso aviso) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(ctx, Midia.uri(uri), null);
        int faixa = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) { faixa = i; fmt = f; break; }
        }
        if (faixa < 0) { ex.release(); throw new Exception("o arquivo não tem som"); }
        ex.selectTrack(faixa);
        long duracaoUs = fmt.containsKey(MediaFormat.KEY_DURATION) ? fmt.getLong(MediaFormat.KEY_DURATION) : 0;
        MediaCodec dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
        dec.configure(fmt, null, null, 0);
        dec.start();

        int taxa = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int canais = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        // força em janelas de 1024 amostras com passo de 512 (por canal, misturado em mono)
        final int janela = 1024, passo = 512;
        float[] mono = new float[janela];
        int cheio = 0;
        float[] forca = new float[1 << 14];
        int nForca = 0;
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
                            float s = 0;
                            for (int k = 0; k < canais; k++) s += emFloat ? fb.get(q * canais + k) : sb.get(q * canais + k) / 32768f;
                            mono[cheio++] = s / canais;
                            if (cheio == janela) {
                                float e = 0;
                                for (float v : mono) e += v * v;
                                if (nForca == forca.length) forca = java.util.Arrays.copyOf(forca, forca.length * 2);
                                forca[nForca++] = (float) Math.sqrt(e / janela);
                                System.arraycopy(mono, passo, mono, 0, janela - passo);
                                cheio = janela - passo;
                            }
                        }
                    }
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) fimSaida = true;
                    if (aviso != null && System.currentTimeMillis() - ultimoAviso > 2500 && duracaoUs > 0) {
                        ultimoAviso = System.currentTimeMillis();
                        int pct = (int) Math.min(99, 100 * info.presentationTimeUs / Math.min(duracaoUs, LIMITE_US));
                        aviso.dizer("Ouvindo a música: " + pct + " por cento.");
                    }
                    dec.releaseOutputBuffer(is, false);
                }
            }
        } finally {
            try { dec.stop(); } catch (Exception e) { /* nada */ }
            dec.release();
            ex.release();
        }
        if (nForca < 40) throw new Exception("a música é curta demais");
        double quadroMs = 1000.0 * passo / taxa;
        long durMs = duracaoUs > 0 ? duracaoUs / 1000 : Math.round(nForca * quadroMs);

        // ataques: subida da força em escala logarítmica, menos a média local (tira o volume geral da conta)
        float[] ataque = new float[nForca];
        for (int i = 1; i < nForca; i++) {
            double d = Math.log1p(100 * forca[i]) - Math.log1p(100 * forca[i - 1]);
            ataque[i] = (float) Math.max(0, d);
        }
        float[] liso = new float[nForca];
        int meia = (int) Math.round(150 / quadroMs);
        double soma = 0;
        for (int i = 0; i < nForca; i++) {
            soma += ataque[i];
            if (i - 2 * meia - 1 >= 0) soma -= ataque[i - 2 * meia - 1];
            int c = i - meia;
            if (c >= 0) liso[c] = (float) Math.max(0, ataque[c] - soma / (2 * meia + 1));
        }

        // andamento: autocorrelação dos ataques entre 70 e 180 batidas por minuto, preferindo perto de 115
        int minLag = (int) Math.floor(60000 / 180.0 / quadroMs), maxLag = (int) Math.ceil(60000 / 70.0 / quadroMs);
        double melhor = -1; int lag = (int) Math.round(500 / quadroMs);
        for (int L = minLag; L <= maxLag; L++) {
            double ac = 0;
            for (int i = L; i < nForca; i++) ac += liso[i] * liso[i - L];
            double bpm = 60000 / (L * quadroMs);
            double peso = Math.exp(-0.5 * Math.pow(Math.log(bpm / 115) / Math.log(2) / 0.9, 2));
            if (ac * peso > melhor) { melhor = ac * peso; lag = L; }
        }
        // andamento lento com a metade quase tão forte: a música é o dobro (bumbo forte e fraco alternados), se não passar de 165
        {
            int h = Math.round(lag / 2f);
            double bpmAgora = 60000 / (lag * quadroMs), bpmDobro = 60000 / (h * quadroMs);
            if (h - 1 >= minLag && bpmAgora < 95 && bpmDobro <= 165) {
                int melhorH = h; double acH = auto(liso, h);
                for (int d = -1; d <= 1; d += 2) if (auto(liso, h + d) > acH) { acH = auto(liso, h + d); melhorH = h + d; }
                if (acH >= 0.5 * auto(liso, lag)) lag = melhorH;
            }
        }
        // refina o período com interpolação entre os vizinhos
        double periodo = lag;
        {
            double a = auto(liso, lag - 1), b = auto(liso, lag), c = auto(liso, lag + 1);
            double den = a - 2 * b + c;
            if (den < 0) periodo = lag + 0.5 * (a - c) / den;
        }
        double periodoMs = periodo * quadroMs;

        // fase: onde a grade de batidas soma mais ataque
        int melhorFase = 0; double somaFase = -1;
        for (int f = 0; f < lag; f++) {
            double s = 0;
            for (double t = f; t < nForca; t += periodo) s += liso[(int) t];
            if (s > somaFase) { somaFase = s; melhorFase = f; }
        }
        // cada batida pode escorregar um pouco até o ataque mais forte por perto (músicas que mudam de ritmo)
        JSONArray batidas = new JSONArray();
        int folga = Math.max(1, (int) Math.round(periodo * 0.12));
        double t = melhorFase;
        while (t < nForca) {
            int c = (int) Math.round(t), alvo = c;
            float m = -1;
            for (int k = Math.max(0, c - folga); k <= Math.min(nForca - 1, c + folga); k++) if (liso[k] > m) { m = liso[k]; alvo = k; }
            batidas.put(Math.round(alvo * quadroMs));
            t = alvo + periodo;
        }

        // força a cada segundo (0 a 1) e o trecho de 20 s mais forte
        int porSeg = (int) Math.max(1, Math.round(1000 / quadroMs));
        int nSeg = (nForca + porSeg - 1) / porSeg;
        float[] seg = new float[nSeg];
        float maxSeg = 1e-6f;
        for (int s = 0; s < nSeg; s++) {
            float acc = 0; int n = 0;
            for (int i = s * porSeg; i < Math.min(nForca, (s + 1) * porSeg); i++) { acc += forca[i]; n++; }
            seg[s] = n > 0 ? acc / n : 0;
            maxSeg = Math.max(maxSeg, seg[s]);
        }
        JSONArray forcaSeg = new JSONArray();
        for (float v : seg) forcaSeg.put(Math.round(100 * v / maxSeg) / 100.0);
        int melhorIni = 0; double melhorSoma = -1;
        int jan = Math.min(20, nSeg);
        for (int s = 0; s + jan <= nSeg; s++) {
            double acc = 0;
            for (int k = s; k < s + jan; k++) acc += seg[k];
            if (acc > melhorSoma * 1.02) { melhorSoma = acc; melhorIni = s; }
        }
        // o trecho mais forte começa numa batida
        long animado = melhorIni * 1000L;
        for (int i = 0; i < batidas.length(); i++) if (batidas.getLong(i) >= animado) { animado = batidas.getLong(i); break; }

        return new JSONObject()
                .put("bpm", Math.round(600000 / periodoMs) / 10.0)
                .put("periodo", Math.round(periodoMs))
                .put("batidas", batidas)
                .put("duracao", durMs)
                .put("animado", animado)
                .put("forca", forcaSeg);
    }

    private static double auto(float[] x, int L) {
        if (L <= 0) return 0;
        double ac = 0;
        for (int i = L; i < x.length; i++) ac += x[i] * x[i - L];
        return ac;
    }
}

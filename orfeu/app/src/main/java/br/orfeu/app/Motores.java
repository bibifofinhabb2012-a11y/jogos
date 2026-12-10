package br.orfeu.app;

import android.content.Context;

import com.github.csukuangfj.piper.phonemize.PiperPhonemizeKt;
import com.github.csukuangfj.piper.phonemize.PiperPhonemizeResult;
import com.k2fsa.sherpa.onnx.GenerationConfig;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsZipVoiceModelConfig;

import org.json.JSONObject;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import kotlin.jvm.functions.Function1;

/**
 * Gera a fala: carrega o motor da voz (um por vez, fica na memória), fala o texto em pedaços
 * (uma frase por vez, para começar a tocar logo) e aplica os ajustes da voz em cada pedaço.
 */
final class Motores {
    private Motores() {}

    /** Recebe cada pedaço pronto (amostras entre -1 e 1). Devolve false para parar. */
    interface Pedaco { boolean chegou(float[] pcm, int taxa); }

    private static String carregado = "";
    private static OfflineTts sherpa;
    private static Phonon phonon;
    private static boolean fonemasProntos = false;
    static volatile boolean parar = false;

    /** Taxa de amostragem da voz (sem gerar nada). */
    static synchronized int taxa(Context c, JSONObject voz) throws Exception {
        Catalogo.Modelo m = modeloDa(c, voz);
        carregar(c, m);
        return phonon != null ? Phonon.TAXA : sherpa.sampleRate();
    }

    private static Catalogo.Modelo modeloDa(Context c, JSONObject voz) throws Exception {
        if (voz == null) throw new Exception("nenhuma voz escolhida");
        Catalogo.Modelo m = Catalogo.achar(voz.optString("modelo"));
        if (m == null) throw new Exception("motor desconhecido");
        if (!Modelos.baixado(c, m)) throw new Exception("o motor " + m.nome + " ainda não foi baixado");
        return m;
    }

    static synchronized void soltar() {
        if (sherpa != null) { try { sherpa.release(); } catch (Throwable e) { /* nada */ } sherpa = null; }
        if (phonon != null) { try { phonon.close(); } catch (Throwable e) { /* nada */ } phonon = null; }
        carregado = "";
    }

    private static void carregar(Context c, Catalogo.Modelo m) throws Exception {
        if (m.id.equals(carregado) && (sherpa != null || phonon != null)) return;
        soltar();
        String d = Modelos.pasta(c, m).getAbsolutePath();
        int fios = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        if (m.motor.equals("phonon")) {
            // vozes clonadas valem para todo Phonon: copia para voices/ do modelo
            File vz = new File(d, "voices");
            vz.mkdirs();
            File[] l = Modelos.vozesPhonon(c).listFiles();
            if (l != null) for (File f : l) {
                File alvo = new File(vz, f.getName());
                if (!alvo.exists() || alvo.length() != f.length()) java.nio.file.Files.copy(f.toPath(), alvo.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            phonon = new Phonon(d, m.lingua.startsWith("pt") ? "pt" : "en", fios);
            carregado = m.id;
            return;
        }
        if (m.fonemas && !fonemasProntos) {
            PiperPhonemizeKt.piperPhonemizeInitialize(c);
            fonemasProntos = true;
        }
        OfflineTtsModelConfig mc = new OfflineTtsModelConfig();
        mc.setNumThreads(fios);
        mc.setProvider("cpu");
        switch (m.motor) {
            case "supertonic": {
                OfflineTtsSupertonicModelConfig s = new OfflineTtsSupertonicModelConfig();
                s.setDurationPredictor(d + "/duration_predictor.int8.onnx");
                s.setTextEncoder(d + "/text_encoder.int8.onnx");
                s.setVectorEstimator(d + "/vector_estimator.int8.onnx");
                s.setVocoder(d + "/vocoder.int8.onnx");
                s.setTtsJson(d + "/tts.json");
                s.setUnicodeIndexer(d + "/unicode_indexer.bin");
                s.setVoiceStyle(d + "/voice.bin");
                mc.setSupertonic(s);
                break;
            }
            case "vits": {
                OfflineTtsVitsModelConfig v = new OfflineTtsVitsModelConfig();
                String nome = m.pasta.substring("vits-piper-".length());
                v.setModel(d + "/" + nome + ".onnx");
                v.setTokens(d + "/tokens.txt");
                mc.setVits(v);
                break;
            }
            case "kokoro": {
                OfflineTtsKokoroModelConfig k = new OfflineTtsKokoroModelConfig();
                k.setModel(d + "/model.int8.onnx");
                k.setVoices(d + "/voices.bin");
                k.setTokens(d + "/tokens.txt");
                k.setLang("pt-br");
                mc.setKokoro(k);
                break;
            }
            case "pocket": {
                OfflineTtsPocketModelConfig p = new OfflineTtsPocketModelConfig();
                p.setLmFlow(d + "/lm_flow.int8.onnx");
                p.setLmMain(d + "/lm_main.int8.onnx");
                p.setEncoder(d + "/encoder.onnx");
                p.setDecoder(d + "/decoder.int8.onnx");
                p.setTextConditioner(d + "/text_conditioner.onnx");
                p.setVocabJson(d + "/vocab.json");
                p.setTokenScoresJson(d + "/token_scores.json");
                mc.setPocket(p);
                break;
            }
            case "zipvoice": {
                OfflineTtsZipVoiceModelConfig z = new OfflineTtsZipVoiceModelConfig();
                z.setTokens(d + "/tokens.txt");
                z.setEncoder(d + "/encoder.int8.onnx");
                z.setDecoder(d + "/decoder.int8.onnx");
                z.setVocoder(d + "/vocos_24khz.onnx");
                mc.setZipvoice(z);
                break;
            }
            default: throw new Exception("motor sem suporte: " + m.motor);
        }
        OfflineTtsConfig cfg = new OfflineTtsConfig();
        cfg.setModel(mc);
        cfg.setMaxNumSentences(1);
        sherpa = new OfflineTts(null, cfg);
        carregado = m.id;
    }

    /** Lê o arquivo de amostra (WAV mono float ou 16 bits) para clonar. */
    private static final Map<String, float[]> amostras = new HashMap<>();
    private static final Map<String, Integer> taxasAmostra = new HashMap<>();
    private static float[] amostra(String caminho) throws Exception {
        if (!amostras.containsKey(caminho)) {
            Audio.Som s = Audio.lerWav(new File(caminho));
            amostras.clear(); taxasAmostra.clear();
            amostras.put(caminho, s.amostras);
            taxasAmostra.put(caminho, s.taxa);
        }
        return amostras.get(caminho);
    }

    private static int[][] fonemas(String texto, String lingua) {
        PiperPhonemizeResult r = PiperPhonemizeKt.piperPhonemizeText(texto, lingua);
        if (r == null) return new int[0][];
        try {
            int n = r.getNumSentences();
            int[][] out = new int[n][];
            for (int i = 0; i < n; i++) out[i] = r.getPhonemes(i);
            return out;
        } finally { r.close(); }
    }

    private static String[] comoLetras(int[] cps) {
        String[] s = new String[cps.length];
        for (int i = 0; i < cps.length; i++) s[i] = new String(Character.toChars(cps[i]));
        return s;
    }

    /**
     * Fala o texto com a voz. taxaAndroid e tomAndroid vêm do pedido (100 = normal): somam aos ajustes da voz.
     * Devolve a taxa de amostragem.
     */
    static synchronized int falar(Context c, JSONObject voz, String texto, int taxaAndroid, int tomAndroid, Pedaco saida) throws Exception {
        parar = false;
        Catalogo.Modelo m = modeloDa(c, voz);
        carregar(c, m);
        texto = Dicionario.aplicar(c, texto);
        if (texto.trim().isEmpty()) return phonon != null ? Phonon.TAXA : sherpa.sampleRate();
        final Efeitos.Ajustes aj = Vozes.ajustes(voz);
        if (taxaAndroid > 0 && taxaAndroid != 100) aj.velocidade *= taxaAndroid / 100f;
        if (tomAndroid > 0 && tomAndroid != 100) aj.tom += (float) (12 * Math.log(tomAndroid / 100.0) / Math.log(2));
        aj.velocidade = Math.max(0.3f, Math.min(6f, aj.velocidade));

        if (phonon != null) {
            String nomeVoz = voz.optString("falante", "default");
            try { phonon.voz(nomeVoz); } catch (Exception e) { /* fica a padrão */ }
            final int taxa = Phonon.TAXA;
            final float[][] junto = {new float[0]};
            // o Phonon entrega quadros pequenos; junta 0,25 s (ou 1 s, com ajustes) antes de tocar
            phonon.falar(texto, pcm -> {
                if (parar) return false;
                float[] a = junto[0], b = new float[a.length + pcm.length];
                System.arraycopy(a, 0, b, 0, a.length);
                System.arraycopy(pcm, 0, b, a.length, pcm.length);
                junto[0] = b;
                if (b.length >= (aj.neutro() ? taxa / 4 : taxa)) { junto[0] = new float[0]; return saida.chegou(Efeitos.aplicar(b, taxa, aj), taxa); }
                return true;
            });
            if (junto[0].length > 0 && !parar) saida.chegou(Efeitos.aplicar(junto[0], taxa, aj), taxa);
            return taxa;
        }

        final int taxa = sherpa.sampleRate();
        GenerationConfig g = new GenerationConfig();
        g.setSid(Integer.parseInt(voz.optString("falante", "0").replaceAll("[^0-9]", "0")));
        // a velocidade nativa do motor soa melhor que a do PSOLA; o resto dos ajustes vai depois
        float velMotor = aj.velocidade;
        aj.velocidade = 1f;
        g.setSpeed(velMotor);
        g.setSilenceScale(0.2f * aj.pausas / 100f);
        Map<String, String> extra = new HashMap<>();
        if (m.motor.equals("supertonic")) extra.put("lang", "pt");
        g.setExtra(extra);
        String amostra = voz.optString("amostra", "");
        if (m.clona) {
            if (amostra.isEmpty()) throw new Exception("esta voz precisa de uma amostra para clonar");
            float[] ref = amostra(amostra);
            g.setReferenceAudio(ref);
            g.setReferenceSampleRate(taxasAmostra.get(amostra));
            if (m.motor.equals("zipvoice")) {
                String refTexto = voz.optString("textoAmostra", "");
                if (refTexto.isEmpty()) throw new Exception("o ZipVoice precisa do texto do que foi falado na amostra");
                g.setReferenceText(refTexto);
                int[][] a = fonemas(refTexto, "en-us"), b = fonemas(texto, "pt-br");
                String[][] toks = new String[1 + b.length][];
                toks[0] = comoLetras(a.length > 0 ? a[0] : new int[0]);
                for (int i = 0; i < b.length; i++) toks[i + 1] = comoLetras(b[i]);
                g.setTokens(toks);
                g.setNumSteps(4);
                texto = "";
            }
        } else if (m.fonemas) {
            g.setPhonemeCodepoints(fonemas(texto, "pt-br"));
            texto = "";
        }
        Function1<float[], Integer> cb = pcm -> {
            if (parar) return 0;
            float[] y = Efeitos.aplicar(pcm, taxa, aj);
            return saida.chegou(y, taxa) ? 1 : 0;
        };
        sherpa.generateWithConfigAndCallback(texto, g, cb);
        return taxa;
    }
}

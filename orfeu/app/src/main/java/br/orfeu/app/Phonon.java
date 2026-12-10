package br.orfeu.app;

import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Phonon (Gradium, github.com/gradium-ai/xn-ptts, MIT ou Apache 2.0): a libptts_ffi.so chamada pelo JNA.
 * Feito a partir do PhononTTS.kt deles, em Java. A biblioteca é compilada no fluxo do GitHub.
 */
final class Phonon implements AutoCloseable {
    static final int TAXA = 24000;

    interface Quadro { boolean chegou(float[] pcm); }

    @Structure.FieldOrder({"frames", "samples", "ttfaMs", "totalMs"})
    public static class Resultado extends Structure {
        public int frames;
        public long samples;
        public double ttfaMs, totalMs;
    }

    /** ptts.h. Um bool do C volta como um byte. */
    public interface Lib extends Library {
        Pointer ptts_new(String dir, int unit, String lang);
        byte ptts_speak(Pointer h, String text, FrameFn cb, Pointer user, Resultado out);
        Pointer ptts_voices(Pointer h);
        byte ptts_set_voice(Pointer h, String name);
        byte ptts_set_language(Pointer h, String lang);
        byte ptts_set_temperature(Pointer h, float t);
        void ptts_set_seed(Pointer h, long seed);
        String ptts_last_error(Pointer h);
        void ptts_free(Pointer h);

        interface FrameFn extends Callback { boolean invoke(Pointer pcm, long n, Pointer user); }
    }

    private static Lib lib;
    private static String erroAoCarregar = null;

    static synchronized Lib lib() throws Exception {
        if (lib == null && erroAoCarregar == null) {
            try { lib = Native.load("ptts_ffi", Lib.class); }
            catch (Throwable e) { erroAoCarregar = "o Phonon não veio nesta versão do app (" + e.getMessage() + ")"; }
        }
        if (lib == null) throw new Exception(erroAoCarregar);
        return lib;
    }

    static boolean disponivel() { try { lib(); return true; } catch (Exception e) { return false; } }

    private Pointer h;
    private Quadro atual = p -> true;
    private Throwable erroDoQuadro;
    // campo (não variável local): o código nativo segura o callback
    private final Lib.FrameFn aoQuadro = (pcm, n, user) -> {
        try { return atual.chegou(pcm.getFloatArray(0, (int) n)); }
        catch (Throwable t) { erroDoQuadro = t; return false; }
    };

    Phonon(String pasta, String lingua, int fios) throws Exception {
        try { android.system.Os.setenv("RAYON_NUM_THREADS", String.valueOf(fios), false); } catch (Exception e) { /* nada */ }
        h = lib().ptts_new(pasta, 0, lingua);
        if (h == null) throw new Exception("Phonon: " + lib().ptts_last_error(null));
    }

    List<String> vozes() throws Exception {
        List<String> r = new ArrayList<>();
        Pointer b = lib().ptts_voices(aberto());
        long off = 0;
        while (true) {
            String s = b.getString(off, "UTF-8");
            if (s.isEmpty()) return r;
            r.add(s);
            off += s.getBytes(StandardCharsets.UTF_8).length + 1;
        }
    }

    void voz(String nome) throws Exception { ok(lib().ptts_set_voice(aberto(), nome)); }

    void falar(String texto, Quadro q) throws Exception {
        atual = q;
        erroDoQuadro = null;
        Resultado r = new Resultado();
        byte ok = lib().ptts_speak(aberto(), texto, aoQuadro, null, r);
        if (erroDoQuadro != null) { Throwable t = erroDoQuadro; erroDoQuadro = null; throw new Exception(t); }
        ok(ok);
    }

    private Pointer aberto() throws Exception { if (h == null) throw new Exception("Phonon fechado"); return h; }
    private void ok(byte b) throws Exception { if (b == 0) throw new Exception("Phonon: " + lib().ptts_last_error(h)); }

    @Override public void close() {
        if (h != null) { try { lib().ptts_free(h); } catch (Exception e) { /* nada */ } }
        h = null;
    }
}

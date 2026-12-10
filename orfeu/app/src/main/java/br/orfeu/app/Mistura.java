package br.orfeu.app;

import android.content.Context;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

/**
 * Desenhar uma voz sem clonar ninguém: mistura o "jeito" de duas ou mais vozes prontas
 * (Supertonic ou Kokoro) numa voz nova, gravada no fim do arquivo de vozes do motor.
 * As vozes que já existem continuam com o mesmo número.
 */
final class Mistura {
    private Mistura() {}

    /** Devolve o número (sid) da voz nova. pesos[i] para o falante sids[i]. */
    static int misturar(Context c, Catalogo.Modelo m, int[] sids, float[] pesos) throws Exception {
        if (!Modelos.baixado(c, m)) throw new Exception("baixe o motor antes");
        float soma = 0;
        for (float p : pesos) soma += p;
        if (soma <= 0) throw new Exception("escolha quanto de cada voz");
        Motores.soltar();
        File d = Modelos.pasta(c, m);
        if (m.motor.equals("kokoro")) return kokoro(c, new File(d, "voices.bin"), sids, pesos, soma);
        if (m.motor.equals("supertonic")) return supertonic(new File(d, "voice.bin"), sids, pesos, soma);
        throw new Exception("só dá para misturar vozes do Supertonic e do Kokoro");
    }

    /**
     * O Kokoro confere o número de vozes do arquivo (se mudar, o motor fecha o app): por isso a mistura
     * ocupa o lugar de uma das vozes chinesas (45 a 53), que não falam português. Até 9 misturas.
     */
    private static int kokoro(Context c, File f, int[] sids, float[] pesos, float soma) throws Exception {
        int tam = 510 * 256;
        long n = f.length() / 4 / tam;
        java.util.Set<Integer> usados = new java.util.HashSet<>();
        for (org.json.JSONObject v : Vozes.comoLista(c))
            if ("kokoro".equals(v.optString("modelo"))) try { usados.add(Integer.parseInt(v.optString("falante"))); } catch (Exception e) { /* nada */ }
        int vaga = -1;
        for (int s = 45; s <= 53 && s < n; s++) if (!usados.contains(s)) { vaga = s; break; }
        if (vaga < 0) throw new Exception("já há 9 misturas do Kokoro; apague uma para fazer outra");
        float[] nova = new float[tam];
        try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
            byte[] b = new byte[tam * 4];
            for (int k = 0; k < sids.length; k++) {
                if (sids[k] < 0 || sids[k] >= n) throw new Exception("voz inexistente");
                r.seek((long) sids[k] * tam * 4);
                r.readFully(b);
                ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
                for (int i = 0; i < tam; i++) nova[i] += bb.getFloat(i * 4) * pesos[k] / soma;
            }
            ByteBuffer o = ByteBuffer.allocate(tam * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (float v : nova) o.putFloat(v);
            r.seek((long) vaga * tam * 4);
            r.write(o.array());
        }
        return vaga;
    }

    // ------------------------------------------------------------------ levar uma mistura num pacote de vozes

    /** O "jeito" da voz sid, para ir num pacote: [tipo(1=kokoro,2=supertonic)][n floats...]. */
    static byte[] extrair(Context c, Catalogo.Modelo m, int sid) throws Exception {
        if (!Modelos.baixado(c, m)) throw new Exception("o motor da mistura não está baixado");
        File d = Modelos.pasta(c, m);
        if (m.motor.equals("kokoro")) {
            int tam = 510 * 256;
            byte[] b = new byte[tam * 4];
            try (RandomAccessFile r = new RandomAccessFile(new File(d, "voices.bin"), "r")) { r.seek((long) sid * tam * 4); r.readFully(b); }
            return juntar(1, b);
        }
        byte[] b = Files.readAllBytes(new File(d, "voice.bin").toPath());
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        long[] h = new long[6];
        for (int i = 0; i < 6; i++) h[i] = bb.getLong(i * 8);
        int n = (int) h[0], a = (int) (h[1] * h[2]), dd = (int) (h[4] * h[5]);
        if (sid < 0 || sid >= n) throw new Exception("voz inexistente");
        ByteBuffer o = ByteBuffer.allocate((a + dd) * 4).order(ByteOrder.LITTLE_ENDIAN);
        o.put(b, 48 + sid * a * 4, a * 4);
        o.put(b, 48 + n * a * 4 + sid * dd * 4, dd * 4);
        return juntar(2, o.array());
    }

    private static byte[] juntar(int tipo, byte[] dados) {
        byte[] r = new byte[dados.length + 1];
        r[0] = (byte) tipo;
        System.arraycopy(dados, 0, r, 1, dados.length);
        return r;
    }

    /** Põe no motor uma mistura que veio num pacote. Devolve o número (sid) da voz. */
    static int inserir(Context c, Catalogo.Modelo m, byte[] blob) throws Exception {
        if (!Modelos.baixado(c, m)) throw new Exception("baixe o " + m.nome + " antes");
        Motores.soltar();
        File d = Modelos.pasta(c, m);
        byte[] dados = java.util.Arrays.copyOfRange(blob, 1, blob.length);
        ByteBuffer v = ByteBuffer.wrap(dados).order(ByteOrder.LITTLE_ENDIAN);
        float[] x = new float[dados.length / 4];
        for (int i = 0; i < x.length; i++) x[i] = v.getFloat(i * 4);
        if (m.motor.equals("kokoro") && blob[0] == 1) {
            if (x.length != 510 * 256) throw new Exception("a mistura veio estragada");
            // a mistura como única voz, peso 1: o kokoro() acha a vaga e grava
            File f = new File(d, "voices.bin");
            int vaga = vagaKokoro(c, f);
            ByteBuffer o = ByteBuffer.allocate(dados.length).order(ByteOrder.LITTLE_ENDIAN);
            for (float y : x) o.putFloat(y);
            try (RandomAccessFile r = new RandomAccessFile(f, "rw")) { r.seek((long) vaga * 510 * 256 * 4); r.write(o.array()); }
            return vaga;
        }
        if (m.motor.equals("supertonic") && blob[0] == 2) {
            File f = new File(d, "voice.bin");
            byte[] b = Files.readAllBytes(f.toPath());
            ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
            long[] h = new long[6];
            for (int i = 0; i < 6; i++) h[i] = bb.getLong(i * 8);
            int n = (int) h[0], a = (int) (h[1] * h[2]), dd = (int) (h[4] * h[5]);
            if (x.length != a + dd) throw new Exception("a mistura veio de outra versão do Supertonic");
            ByteBuffer o = ByteBuffer.allocate(b.length + (a + dd) * 4).order(ByteOrder.LITTLE_ENDIAN);
            o.putLong(n + 1).putLong(h[1]).putLong(h[2]).putLong(n + 1).putLong(h[4]).putLong(h[5]);
            o.put(b, 48, n * a * 4);
            for (int i = 0; i < a; i++) o.putFloat(x[i]);
            o.put(b, 48 + n * a * 4, n * dd * 4);
            for (int i = 0; i < dd; i++) o.putFloat(x[a + i]);
            File tmp = new File(f.getPath() + ".novo");
            Files.write(tmp.toPath(), o.array());
            if (!tmp.renameTo(f)) throw new Exception("não consegui gravar a mistura");
            return n;
        }
        throw new Exception("esta mistura é de outro motor");
    }

    private static int vagaKokoro(Context c, File f) throws Exception {
        long n = f.length() / 4 / (510 * 256);
        java.util.Set<Integer> usados = new java.util.HashSet<>();
        for (org.json.JSONObject v : Vozes.comoLista(c))
            if ("kokoro".equals(v.optString("modelo"))) try { usados.add(Integer.parseInt(v.optString("falante"))); } catch (Exception e) { /* nada */ }
        for (int s = 45; s <= 53 && s < n; s++) if (!usados.contains(s)) return s;
        throw new Exception("já há 9 misturas do Kokoro; apague uma para trazer outra");
    }

    private static int supertonic(File f, int[] sids, float[] pesos, float soma) throws Exception {
        byte[] b = Files.readAllBytes(f.toPath());
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        long[] h = new long[6];
        for (int i = 0; i < 6; i++) h[i] = bb.getLong(i * 8);
        int n = (int) h[0], a = (int) (h[1] * h[2]), d = (int) (h[4] * h[5]);
        int iniTtl = 48, iniDp = 48 + n * a * 4;
        float[] ttl = new float[a], dp = new float[d];
        for (int k = 0; k < sids.length; k++) {
            int s = sids[k];
            if (s < 0 || s >= n) throw new Exception("voz inexistente");
            float w = pesos[k] / soma;
            for (int i = 0; i < a; i++) ttl[i] += bb.getFloat(iniTtl + (s * a + i) * 4) * w;
            for (int i = 0; i < d; i++) dp[i] += bb.getFloat(iniDp + (s * d + i) * 4) * w;
        }
        ByteBuffer o = ByteBuffer.allocate(b.length + (a + d) * 4).order(ByteOrder.LITTLE_ENDIAN);
        o.putLong(n + 1).putLong(h[1]).putLong(h[2]).putLong(n + 1).putLong(h[4]).putLong(h[5]);
        o.put(b, iniTtl, n * a * 4);
        for (float v : ttl) o.putFloat(v);
        o.put(b, iniDp, n * d * 4);
        for (float v : dp) o.putFloat(v);
        File tmp = new File(f.getPath() + ".novo");
        Files.write(tmp.toPath(), o.array());
        if (!tmp.renameTo(f)) throw new Exception("não consegui gravar a mistura");
        return n;
    }
}

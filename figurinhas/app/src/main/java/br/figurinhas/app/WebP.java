package br.figurinhas.app;

import android.graphics.Bitmap;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * WebP das figurinhas, como o WhatsApp pede: 512x512, parada até 100 KB, animada até 500 KB e no máximo 10 s,
 * cada quadro com pelo menos 8 ms. O Android só grava WebP parado; o animado é montado aqui: cada quadro é
 * gravado como WebP parado e os pedaços de imagem dele entram num contêiner animado (VP8X + ANIM + ANMF).
 */
final class WebP {
    private WebP() {}

    static final int LADO = 512, MAX_PARADA = 100 * 1024, MAX_ANIMADA = 500 * 1024, MAX_MS = 10000;

    @SuppressWarnings("deprecation")
    static byte[] comprimir(Bitmap b, int q) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        Bitmap.CompressFormat f = Build.VERSION.SDK_INT >= 30 ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
        b.compress(f, q, o);
        return o.toByteArray();
    }

    /** Figurinha parada: a melhor qualidade que cabe em 100 KB. */
    static byte[] parada(Bitmap b) throws Exception {
        for (int q = 92; q >= 20; q -= 8) {
            byte[] r = comprimir(b, q);
            if (r.length <= MAX_PARADA) return r;
        }
        throw new Exception("a figurinha ficou grande demais mesmo com a qualidade mais baixa");
    }

    /** Ícone da bandeja do pacote: PNG 96x96 até 50 KB. */
    static byte[] bandeja(Bitmap b) {
        Bitmap p = Bitmap.createScaledBitmap(b, 96, 96, true);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        p.compress(Bitmap.CompressFormat.PNG, 100, o);
        if (o.size() > 50 * 1024) { o.reset(); comprimirPng8(p, o); }
        return o.toByteArray();
    }
    private static void comprimirPng8(Bitmap p, ByteArrayOutputStream o) {
        Bitmap q = p.copy(Bitmap.Config.RGB_565, false);
        q.compress(Bitmap.CompressFormat.PNG, 100, o);
    }

    // ---------------------------------------------------------------- animada

    /** Figurinha animada. quadros: 512x512; ms: duração de cada um. Ajusta qualidade e quadros até caber. */
    static byte[] animada(List<Bitmap> quadros, List<Integer> ms) throws Exception {
        if (quadros.isEmpty()) throw new Exception("sem quadros");
        List<Bitmap> qs = new ArrayList<>(quadros);
        List<Integer> ds = new ArrayList<>(ms);
        // no máximo 10 s
        int total = 0, k = 0;
        for (; k < ds.size(); k++) { if (total + ds.get(k) > MAX_MS) break; total += Math.max(8, ds.get(k)); }
        while (qs.size() > Math.max(1, k)) { qs.remove(qs.size() - 1); ds.remove(ds.size() - 1); }
        for (int tentativa = 0; tentativa < 12; tentativa++) {
            for (int q = 75; q >= 25; q -= 10) {
                byte[] r = montar(qs, ds, q);
                if (r.length <= MAX_ANIMADA) return r;
            }
            if (qs.size() <= 2) break;
            // ainda grande: tira um quadro sim, outro não (o tempo do tirado vai para o que fica)
            List<Bitmap> nq = new ArrayList<>();
            List<Integer> nd = new ArrayList<>();
            for (int i = 0; i < qs.size(); i += 2) {
                nq.add(qs.get(i));
                nd.add(ds.get(i) + (i + 1 < ds.size() ? ds.get(i + 1) : 0));
            }
            qs = nq; ds = nd;
        }
        throw new Exception("a animação não coube em 500 KB; escolha um trecho mais curto");
    }

    private static byte[] montar(List<Bitmap> quadros, List<Integer> ms, int q) throws Exception {
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        boolean alfa = false;
        List<byte[]> dados = new ArrayList<>();
        for (Bitmap b : quadros) {
            byte[] w = comprimir(b, q);
            byte[] img = pedacosDeImagem(w);
            if (contem(img, "ALPH") || contem(img, "VP8L")) alfa = true;
            dados.add(img);
        }
        // VP8X: animação (+ transparência)
        ByteArrayOutputStream vp8x = new ByteArrayOutputStream();
        vp8x.write((alfa ? 0x10 : 0) | 0x02);
        vp8x.write(0); vp8x.write(0); vp8x.write(0);
        le24(vp8x, LADO - 1); le24(vp8x, LADO - 1);
        pedaco(corpo, "VP8X", vp8x.toByteArray());
        // ANIM: fundo transparente, repete sempre
        ByteArrayOutputStream anim = new ByteArrayOutputStream();
        anim.write(new byte[]{0, 0, 0, 0});
        anim.write(0); anim.write(0);
        pedaco(corpo, "ANIM", anim.toByteArray());
        for (int i = 0; i < dados.size(); i++) {
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            le24(f, 0); le24(f, 0);
            le24(f, LADO - 1); le24(f, LADO - 1);
            le24(f, Math.max(8, ms.get(i)));
            f.write(0x02); // sem misturar com o quadro de antes: cada quadro é a imagem inteira
            f.write(dados.get(i));
            pedaco(corpo, "ANMF", f.toByteArray());
        }
        ByteArrayOutputStream r = new ByteArrayOutputStream();
        r.write("RIFF".getBytes("US-ASCII"));
        le32(r, corpo.size() + 4);
        r.write("WEBP".getBytes("US-ASCII"));
        corpo.writeTo(r);
        return r.toByteArray();
    }

    /** Os pedaços de imagem (ALPH, VP8, VP8L) de um WebP parado, sem o cabeçalho RIFF e sem VP8X. */
    static byte[] pedacosDeImagem(byte[] w) throws Exception {
        if (w.length < 12 || !new String(w, 0, 4, "US-ASCII").equals("RIFF") || !new String(w, 8, 4, "US-ASCII").equals("WEBP"))
            throw new Exception("o Android não gravou um WebP");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int p = 12;
        while (p + 8 <= w.length) {
            String id = new String(w, p, 4, "US-ASCII");
            int tam = (w[p + 4] & 0xff) | (w[p + 5] & 0xff) << 8 | (w[p + 6] & 0xff) << 16 | (w[p + 7] & 0xff) << 24;
            int fim = p + 8 + tam + (tam & 1);
            if (id.equals("ALPH") || id.equals("VP8 ") || id.equals("VP8L")) o.write(w, p, Math.min(fim, w.length) - p);
            p = fim;
        }
        return o.toByteArray();
    }

    private static boolean contem(byte[] b, String id) {
        byte[] x = id.getBytes();
        outer:
        for (int i = 0; i + 4 <= b.length; i++) {
            for (int j = 0; j < 4; j++) if (b[i + j] != x[j]) continue outer;
            return true;
        }
        return false;
    }

    private static void pedaco(ByteArrayOutputStream o, String id, byte[] d) throws Exception {
        o.write(id.getBytes("US-ASCII"));
        le32(o, d.length);
        o.write(d);
        if ((d.length & 1) == 1) o.write(0);
    }
    private static void le24(ByteArrayOutputStream o, int v) { o.write(v & 0xff); o.write((v >> 8) & 0xff); o.write((v >> 16) & 0xff); }
    private static void le32(ByteArrayOutputStream o, int v) { le24(o, v); o.write((v >> 24) & 0xff); }

    // ---------------------------------------------------------------- ler

    /** Um WebP é animado? (VP8X com a marca de animação) */
    static boolean ehAnimado(byte[] w) {
        try {
            if (w.length < 21 || !new String(w, 0, 4, "US-ASCII").equals("RIFF") || !new String(w, 8, 4, "US-ASCII").equals("WEBP")) return false;
            return new String(w, 12, 4, "US-ASCII").equals("VP8X") && (w[20] & 0x02) != 0;
        } catch (Exception e) { return false; }
    }

    static boolean ehWebP(byte[] w) {
        try { return w.length >= 12 && new String(w, 0, 4, "US-ASCII").equals("RIFF") && new String(w, 8, 4, "US-ASCII").equals("WEBP"); }
        catch (Exception e) { return false; }
    }

    /** Largura e altura do canvas de um WebP animado (VP8X). */
    static int[] tamanhoAnimado(byte[] w) {
        int lw = 1 + ((w[24] & 0xff) | (w[25] & 0xff) << 8 | (w[26] & 0xff) << 16);
        int lh = 1 + ((w[27] & 0xff) | (w[28] & 0xff) << 8 | (w[29] & 0xff) << 16);
        return new int[]{lw, lh};
    }

    static byte[] ler(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) { return lerTudo(in, 50 * 1024 * 1024); }
    }

    static byte[] lerTudo(InputStream in, int max) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[1 << 16]; int n;
        while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new Exception("arquivo grande demais"); }
        return o.toByteArray();
    }
}

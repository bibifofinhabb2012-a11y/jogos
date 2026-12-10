package br.orfeu.app;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Trazer um "card" de voz do Phonon: o arquivo .safetensors que sai do Gradium Studio
 * ("Download for Phonon") e que o app Phonon do iPhone importa. Serve em todos os modelos do Phonon.
 */
final class VozPhonon {
    private VozPhonon() {}

    /** Confere se os bytes são um safetensors: 8 bytes com o tamanho do cabeçalho e um JSON. */
    static boolean parece(byte[] b) {
        if (b == null || b.length < 16) return false;
        long n = ByteBuffer.wrap(b, 0, 8).order(ByteOrder.LITTLE_ENDIAN).getLong();
        return n > 1 && n < 10_000_000 && 8 + n <= b.length && b[8] == '{';
    }

    static byte[] ler(InputStream in, int max) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[1 << 15];
        int n;
        while ((n = in.read(b)) > 0) {
            o.write(b, 0, n);
            if (o.size() > max) throw new Exception("o arquivo é grande demais para ser uma voz do Phonon");
        }
        return o.toByteArray();
    }

    /** O Phonon baixado que fala a língua; sem nenhum baixado, o português. */
    static String modeloPara(Context c) {
        for (String id : new String[]{"phonon40pt", "phonon40multi", "phonon31"}) {
            Catalogo.Modelo m = Catalogo.achar(id);
            if (m != null && Modelos.baixado(c, m)) return id;
        }
        return "phonon40pt";
    }

    /** Guarda a voz em phonon-vozes/ e cria a voz em Minhas vozes. nomeArquivo pode ser nulo. */
    static JSONObject importar(Context c, byte[] b, String nomeArquivo) throws Exception {
        if (!parece(b)) throw new Exception("este arquivo não é uma voz do Phonon (precisa terminar em .safetensors)");
        String base = nomeArquivo == null ? "" : nomeArquivo.replaceAll("(?i)\\.safetensors$", "").trim();
        if (base.isEmpty()) base = "Voz do Phonon";
        String arq = "c_" + base.replaceAll("[^A-Za-z0-9_-]", "_") + "_" + Long.toString(System.currentTimeMillis() % 1_000_000, 36);
        File f = new File(Modelos.vozesPhonon(c), arq + ".safetensors");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); }
        Motores.soltar(); // o Phonon recarrega com a voz nova
        JSONObject v = new JSONObject().put("id", Vozes.novoId()).put("nome", base).put("modelo", modeloPara(c))
                .put("falante", arq).put("ajustes", new JSONObject()).put("card", true);
        Vozes.por(c, v);
        return v;
    }
}

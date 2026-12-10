package br.orfeu.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Estúdio de gravação para a voz refinada: grava as frases guiadas, confere cada uma
 * (curta, estourada, barulho de fundo) e monta o pacote de treino (wavs/ + metadata.csv, formato
 * LJSpeech, o que o Piper usa) para treinar no computador ou numa placa de vídeo alugada.
 */
final class Treino {
    private Treino() {}

    static List<String> frases(Context c) {
        List<String> l = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("frases.txt"), StandardCharsets.UTF_8))) {
            String s;
            while ((s = r.readLine()) != null) { s = s.trim(); if (!s.isEmpty() && !s.startsWith("#")) l.add(s); }
        } catch (Exception e) { /* nada */ }
        try {
            JSONArray minhas = new JSONArray(c.getSharedPreferences("orfeu", 0).getString("frases_minhas", "[]"));
            for (int i = 0; i < minhas.length(); i++) l.add(minhas.optString(i));
        } catch (Exception e) { /* nada */ }
        return l;
    }

    static File pasta(Context c, String voz) { File f = new File(new File(c.getFilesDir(), "treino"), voz.replaceAll("[^A-Za-z0-9_-]", "_")); new File(f, "wavs").mkdirs(); return f; }
    static File wav(Context c, String voz, int i) { return new File(new File(pasta(c, voz), "wavs"), String.format(java.util.Locale.ROOT, "%04d.wav", i + 1)); }

    /** Confere uma gravação. Devolve "" se está boa, ou o problema. */
    static String conferir(float[] x, int taxa) {
        if (x.length < taxa) return "muito curta";
        int estouro = 0;
        for (float v : x) if (Math.abs(v) > 0.985f) estouro++;
        if (estouro > taxa / 200) return "som estourado: fale um pouco mais longe do microfone";
        // barulho de fundo: energia dos 10% de trechos mais quietos contra a dos 20% mais fortes
        int jan = taxa / 50, n = x.length / jan;
        if (n < 10) return "muito curta";
        float[] e = new float[n];
        for (int k = 0; k < n; k++) { double s = 0; for (int i = 0; i < jan; i++) { float v = x[k * jan + i]; s += v * v; } e[k] = (float) Math.sqrt(s / jan); }
        float[] o = e.clone();
        java.util.Arrays.sort(o);
        float quieto = o[n / 10], forte = o[n - 1 - n / 5];
        if (forte < 0.02f) return "volume muito baixo: fale mais perto";
        if (quieto > 0 && forte / quieto < 8) return "barulho de fundo alto: procure um lugar mais quieto";
        return "";
    }

    static JSONObject estado(Context c, String voz) throws Exception {
        List<String> f = frases(c);
        JSONArray l = new JSONArray();
        double seg = 0;
        int feitas = 0;
        for (int i = 0; i < f.size(); i++) {
            File w = wav(c, voz, i);
            boolean tem = w.exists();
            if (tem) { feitas++; seg += (w.length() - 44) / 2.0 / 24000; }
            l.put(new JSONObject().put("texto", f.get(i)).put("gravada", tem));
        }
        return new JSONObject().put("frases", l).put("feitas", feitas).put("minutos", Math.round(seg / 6) / 10.0);
    }

    /** Monta o pacote zip para compartilhar. */
    static File pacote(Context c, String voz) throws Exception {
        List<String> f = frases(c);
        File saida = new File(c.getCacheDir(), "orfeu-treino-" + voz.replaceAll("[^A-Za-z0-9_-]", "_") + ".zip");
        StringBuilder meta = new StringBuilder();
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(saida))) {
            byte[] b = new byte[1 << 16];
            for (int i = 0; i < f.size(); i++) {
                File w = wav(c, voz, i);
                if (!w.exists()) continue;
                String nome = w.getName().replace(".wav", "");
                meta.append(nome).append('|').append(f.get(i)).append('|').append(f.get(i)).append('\n');
                z.putNextEntry(new ZipEntry("wavs/" + w.getName()));
                try (FileInputStream in = new FileInputStream(w)) { int n; while ((n = in.read(b)) > 0) z.write(b, 0, n); }
                z.closeEntry();
            }
            z.putNextEntry(new ZipEntry("metadata.csv"));
            z.write(meta.toString().getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            z.putNextEntry(new ZipEntry("LEIA-ME.txt"));
            z.write(("Pacote de treino do Orfeu (formato LJSpeech: wavs/ e metadata.csv, 24 kHz mono).\n"
                    + "Treine a partir de uma voz Piper do Brasil (pt_BR faber medium) para precisar de menos gravação.\n\n").getBytes(StandardCharsets.UTF_8));
            try (java.io.InputStream g = c.getAssets().open("como-treinar.txt")) { int n; while ((n = g.read(b)) > 0) z.write(b, 0, n); } catch (Exception e) { /* nada */ }
            z.closeEntry();
        }
        return saida;
    }
}

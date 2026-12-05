package br.cenafalada.app;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Descrição sem internet de um quadro: quantos rostos e onde, se sorriem, texto escrito,
 * luz, cor que predomina e se a imagem está tremida. Pobre perto da IA, mas funciona sempre.
 */
final class Analise {
    private Analise() {}

    private static FaceDetector rostos;
    private static TextRecognizer leitor;

    private static synchronized FaceDetector rostos() {
        if (rostos == null) rostos = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.05f).build());
        return rostos;
    }

    private static synchronized TextRecognizer leitor() {
        if (leitor == null) leitor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        return leitor;
    }

    /** Brilho médio de 0 a 255. */
    static int luz(Bitmap b) {
        Bitmap p = Bitmap.createScaledBitmap(b, 24, 24, true);
        long soma = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int c = p.getPixel(x, y);
            soma += (299L * Color.red(c) + 587L * Color.green(c) + 114L * Color.blue(c)) / 1000;
        }
        return (int) (soma / 576);
    }

    /** Fatos de um quadro, em frases curtas. */
    static Fatos fatos(Bitmap b) {
        Fatos f = new Fatos();
        f.luz = luz(b);
        f.nitidez = nitidez(b);
        f.cor = corPredominante(b);
        try {
            InputImage img = InputImage.fromBitmap(b, 0);
            List<Face> fs = Tasks.await(rostos().process(img));
            for (Face r : fs) {
                Rect q = r.getBoundingBox();
                float cx = q.exactCenterX() / b.getWidth();
                String onde = cx < 0.36 ? "à esquerda" : cx > 0.64 ? "à direita" : "no centro";
                float tam = (float) q.width() / b.getWidth();
                String dist = tam > 0.45 ? "bem perto" : tam < 0.12 ? "longe" : "";
                Float s = r.getSmilingProbability();
                String sorri = s != null && s > 0.7 ? "sorrindo" : "";
                Float oe = r.getLeftEyeOpenProbability(), od = r.getRightEyeOpenProbability();
                String olhos = oe != null && od != null && oe < 0.2 && od < 0.2 ? "de olhos fechados" : "";
                StringBuilder t = new StringBuilder("rosto " + onde);
                for (String x : new String[]{dist, sorri, olhos}) if (!x.isEmpty()) t.append(", ").append(x);
                f.rostos.add(t.toString());
            }
        } catch (Exception e) { /* sem rostos */ }
        try {
            Text t = Tasks.await(leitor().process(InputImage.fromBitmap(b, 0)));
            String s = t.getText().replace('\n', ' ').trim();
            if (s.length() >= 3) f.texto = s.length() > 160 ? s.substring(0, 160) + "…" : s;
        } catch (Exception e) { /* sem texto */ }
        return f;
    }

    static final class Fatos {
        int luz, nitidez;
        String cor = "", texto = "";
        List<String> rostos = new ArrayList<>();

        String luzTexto() {
            return luz < 25 ? "tela preta ou quase" : luz < 60 ? "escuro" : luz > 225 ? "claro demais, quase branco" : luz > 190 ? "bem claro" : "";
        }

        String frase() {
            List<String> p = new ArrayList<>();
            if (rostos.isEmpty()) p.add("nenhum rosto");
            else if (rostos.size() == 1) p.add(rostos.get(0));
            else p.add(rostos.size() + " rostos (" + String.join("; ", rostos) + ")");
            if (!texto.isEmpty()) p.add("texto escrito: " + texto);
            String l = luzTexto();
            if (!l.isEmpty()) p.add(l);
            if (luz >= 25 && nitidez < 12) p.add("imagem tremida ou desfocada");
            if (luz >= 25 && !cor.isEmpty()) p.add("cor que predomina: " + cor);
            return String.join(". ", p) + ".";
        }

        /** Resumo para comparar quadros vizinhos e juntar trechos parecidos. */
        String chave() {
            return rostos.size() + "|" + (texto.isEmpty() ? "" : "t") + "|" + luzTexto() + "|" + (nitidez < 12 ? "trem" : "");
        }
    }

    /** Quanto a imagem tem de bordas (variação entre vizinhos); baixo = tremida ou desfocada. */
    static int nitidez(Bitmap b) {
        int n = 96;
        Bitmap p = Bitmap.createScaledBitmap(b, n, n, true);
        int[] px = new int[n * n];
        p.getPixels(px, 0, n, 0, 0, n, n);
        double soma = 0;
        for (int y = 1; y < n - 1; y++) for (int x = 1; x < n - 1; x++) {
            int c = cinza(px[y * n + x]);
            int lap = 4 * c - cinza(px[y * n + x - 1]) - cinza(px[y * n + x + 1]) - cinza(px[(y - 1) * n + x]) - cinza(px[(y + 1) * n + x]);
            soma += Math.abs(lap);
        }
        return (int) (soma / ((n - 2) * (n - 2)));
    }

    private static int cinza(int c) { return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000; }

    static String corPredominante(Bitmap b) {
        Bitmap p = Bitmap.createScaledBitmap(b, 16, 16, true);
        int[] cont = new int[9];
        String[] nomes = {"vermelho", "laranja", "amarelo", "verde", "azul-claro", "azul", "roxo", "rosa", "cinza ou sem cor"};
        float[] hsv = new float[3];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            Color.colorToHSV(p.getPixel(x, y), hsv);
            if (hsv[1] < 0.25 || hsv[2] < 0.2) { cont[8]++; continue; }
            float h = hsv[0];
            int i = h < 15 || h >= 345 ? 0 : h < 40 ? 1 : h < 70 ? 2 : h < 160 ? 3 : h < 200 ? 4 : h < 255 ? 5 : h < 290 ? 6 : 7;
            cont[i]++;
        }
        int melhor = 0;
        for (int i = 1; i < 9; i++) if (cont[i] > cont[melhor]) melhor = i;
        if (melhor == 8) return "";
        return cont[melhor] >= 40 ? nomes[melhor] : "";
    }

    static String tempo(long ms) {
        long s = Math.round(ms / 1000.0);
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }
}

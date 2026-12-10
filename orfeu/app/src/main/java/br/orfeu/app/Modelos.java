package br.orfeu.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;

/** Onde cada motor fica no celular. */
final class Modelos {
    private Modelos() {}

    static File raiz(Context c) { File f = new File(c.getFilesDir(), "modelos"); f.mkdirs(); return f; }
    static File pasta(Context c, Catalogo.Modelo m) { return new File(raiz(c), m.id); }
    static boolean baixado(Context c, Catalogo.Modelo m) { return m != null && new File(pasta(c, m), ".pronto").exists(); }

    // Orfeu completo: os motores vêm dentro do APK (assets/modelos/<id>/), listados em assets/modelos/indice.json
    private static JSONObject indice;
    static synchronized JSONObject indice(Context c) {
        if (indice != null) return indice;
        indice = new JSONObject();
        try (InputStream in = c.getAssets().open("modelos/indice.json")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            indice = new JSONObject(o.toString("UTF-8"));
        } catch (Exception e) { /* APK pequeno: nada dentro */ }
        return indice;
    }
    static boolean embutido(Context c, Catalogo.Modelo m) { return m != null && indice(c).has(m.id); }
    static JSONArray arquivosEmbutidos(Context c, Catalogo.Modelo m) { return indice(c).optJSONArray(m.id); }

    /** Vozes do Phonon clonadas ou baixadas da conta Gradium: valem para todo modelo Phonon. */
    static File vozesPhonon(Context c) { File f = new File(c.getFilesDir(), "phonon-vozes"); f.mkdirs(); return f; }

    static long tamanho(File f) {
        if (f.isFile()) return f.length();
        long t = 0;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) t += tamanho(x);
        return t;
    }

    static void apagar(File f) {
        File[] l = f.listFiles();
        if (l != null) for (File x : l) apagar(x);
        f.delete();
    }
}

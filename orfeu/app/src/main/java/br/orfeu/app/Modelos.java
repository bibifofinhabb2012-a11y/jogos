package br.orfeu.app;

import android.content.Context;

import java.io.File;

/** Onde cada motor fica no celular. */
final class Modelos {
    private Modelos() {}

    static File raiz(Context c) { File f = new File(c.getFilesDir(), "modelos"); f.mkdirs(); return f; }
    static File pasta(Context c, Catalogo.Modelo m) { return new File(raiz(c), m.id); }
    static boolean baixado(Context c, Catalogo.Modelo m) { return m != null && new File(pasta(c, m), ".pronto").exists(); }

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

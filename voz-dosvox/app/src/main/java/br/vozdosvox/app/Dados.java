package br.vozdosvox.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Arquivos de voz e ajustes. Ficam na área protegida do aparelho, que já pode ser lida antes de
 * desbloquear a tela. Os arquivos de voz não vão no APK: vêm do zip que a pessoa carrega.
 */
final class Dados {
    private static final List<String> NOMES = Arrays.asList("difones.dif", "difones.ind", "difones2.dif",
            "difones2.ind", "difones3.dif", "difones3.ind", "regras.rgr", "portug.exc");
    private static final String[] NECESSARIOS = {"difones2.dif", "difones2.ind", "regras.rgr", "portug.exc"};
    private static final int LIMITE = 8 * 1024 * 1024;

    private Dados() {
    }

    private static Context protegido(Context c) {
        return c.createDeviceProtectedStorageContext();
    }

    static SharedPreferences ajustes(Context c) {
        return protegido(c).getSharedPreferences("voz", Context.MODE_PRIVATE);
    }

    static File pasta(Context c) {
        return new File(protegido(c).getFilesDir(), "voz");
    }

    static File gravacoes(Context c) {
        return new File(protegido(c).getFilesDir(), "minha");
    }

    /** Avisa o mecanismo de voz de que algo mudou e ele deve recarregar. */
    static void mudou(Context c) {
        ajustes(c).edit().putLong("carregada", System.currentTimeMillis()).apply();
    }

    static Fala abrir(Context c) throws IOException {
        Fala f = new Fala(pasta(c));
        f.ajustar(ajustes(c).getInt("timbre", 100) / 100f,
                ajustes(c).getBoolean("minhaVoz", false) ? gravacoes(c) : null);
        return f;
    }

    static boolean tem(Context c) {
        for (String n : NECESSARIOS) if (!new File(pasta(c), n).isFile()) return false;
        return true;
    }

    private static void apagar(File d) {
        File[] f = d.listFiles();
        if (f != null) for (File x : f) x.delete();
        d.delete();
    }

    /** Se o APK veio com a voz dentro (assets/voz.zip) e ainda não há arquivos, instala. */
    static synchronized boolean garantir(Context c) {
        if (tem(c)) return true;
        try (InputStream e = c.getAssets().open("voz.zip")) {
            carregar(c, e);
        } catch (IOException semVozEmbutida) {
            return false;
        }
        return tem(c);
    }

    /** Lê o zip, confere que a voz funciona e só então troca pela que estava. */
    static synchronized void carregar(Context c, InputStream entrada) throws IOException {
        File nova = new File(protegido(c).getFilesDir(), "voz.nova");
        apagar(nova);
        if (!nova.mkdirs()) throw new IOException("não consegui criar a pasta");
        try (ZipInputStream zip = new ZipInputStream(entrada)) {
            byte[] b = new byte[16384];
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                String nome = e.getName();
                nome = nome.substring(Math.max(nome.lastIndexOf('/'), nome.lastIndexOf('\\')) + 1).toLowerCase(Locale.ROOT);
                if (e.isDirectory() || !NOMES.contains(nome)) continue; // só estes nomes: nada sai da pasta
                try (OutputStream s = new FileOutputStream(new File(nova, nome))) {
                    int total = 0;
                    for (int n = zip.read(b); n > 0; n = zip.read(b)) {
                        total += n;
                        if (total > LIMITE) throw new IOException("arquivo grande demais: " + nome);
                        s.write(b, 0, n);
                    }
                }
            }
        }
        for (String n : NECESSARIOS) {
            if (!new File(nova, n).isFile()) throw new IOException("falta o arquivo " + n + " no zip");
        }
        try {
            boolean[] saiu = {false};
            new Fala(nova).falar("teste", 3, false, 1f, 1f, som -> {
                saiu[0] |= som.length > 0;
                return true;
            });
            if (!saiu[0]) throw new IOException("os arquivos não produziram som");
        } catch (RuntimeException e) {
            throw new IOException("os arquivos não parecem ser do DOSVOX");
        }
        File antiga = pasta(c);
        apagar(antiga);
        if (!nova.renameTo(antiga)) throw new IOException("não consegui guardar os arquivos");
        ajustes(c).edit().putLong("carregada", System.currentTimeMillis()).apply();
    }
}

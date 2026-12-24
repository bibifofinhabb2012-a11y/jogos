package br.pokemonacessivel;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** Conta por que o app parou, inclusive quando a parte nativa derruba tudo. */
final class Relatorio {
    private static File erro(Context c) {
        return new File(c.getFilesDir(), "erro.txt");
    }

    static void etapa(Context c, String s) {
        c.getSharedPreferences("relatorio", 0).edit().putString("etapa", s).commit();
    }

    static void anotar(Context c, Throwable e) {
        try {
            Files.write(erro(c).toPath(), Log.getStackTraceString(e).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignorado) {
        }
    }

    /** null se não houve problema. */
    static String pegar(Context c) {
        StringBuilder s = new StringBuilder();
        try {
            if (erro(c).isFile()) s.append(new String(Files.readAllBytes(erro(c).toPath()), StandardCharsets.UTF_8));
        } catch (IOException ignorado) {
        }
        if (Build.VERSION.SDK_INT >= 30) {
            List<ApplicationExitInfo> l = c.getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(c.getPackageName(), 0, 5);
            for (ApplicationExitInfo i : l) {
                int r = i.getReason();
                if (r != ApplicationExitInfo.REASON_CRASH && r != ApplicationExitInfo.REASON_CRASH_NATIVE
                        && r != ApplicationExitInfo.REASON_ANR) continue;
                s.append("\nFechou: motivo ").append(r).append(", status ").append(i.getStatus())
                        .append(", ").append(i.getDescription());
                try (InputStream e = i.getTraceInputStream()) {
                    if (e != null) {
                        // o rastro nativo é binário: sobra só o texto legível
                        byte[] b = new byte[200_000];
                        int n = 0;
                        for (int k; n < b.length && (k = e.read(b, n, b.length - n)) > 0; ) n += k;
                        String t = new String(b, 0, n, StandardCharsets.ISO_8859_1)
                                .replaceAll("[^\\x20-\\x7e\\n]+", " ");
                        s.append('\n').append(t, 0, Math.min(t.length(), 3000));
                    }
                } catch (IOException ignorado) {
                }
                break;
            }
        }
        if (s.length() == 0) return null;
        return "Pokémon Acessível 0.5, etapa: "
                + c.getSharedPreferences("relatorio", 0).getString("etapa", "?") + "\n" + s;
    }
}

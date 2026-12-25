package br.argus.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Grava o relatório em Download/Argus e guarda qual foi o último. */
final class Pasta {
    static final String RELATORIO = "relatorio.txt";

    private Pasta() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("argus", Context.MODE_PRIVATE); }
    private static File parcial(Context c) { return new File(c.getFilesDir(), "parcial.txt"); }
    private static File ultimo(Context c) { return new File(c.getFilesDir(), "ultimo.txt"); }

    static String caminho(Context c, String pasta) {
        return Build.VERSION.SDK_INT >= 29 ? "/sdcard/Download/Argus/" + pasta : new File(antiga(c), pasta).getPath();
    }

    /** Antes do Android 10 não há Download sem permissão: fica na pasta do próprio Argus. */
    private static File antiga(Context c) { return new File(c.getExternalFilesDir(null), "Argus"); }

    static void gravar(Context c, String pasta, String nome, String tipo, byte[] dados) throws IOException {
        if (Build.VERSION.SDK_INT < 29) {
            File d = new File(antiga(c), pasta);
            d.mkdirs();
            try (OutputStream o = new FileOutputStream(new File(d, nome))) { o.write(dados); }
            return;
        }
        ContentResolver r = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, nome);
        v.put(MediaStore.MediaColumns.MIME_TYPE, tipo);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Argus/" + pasta);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (u == null) throw new IOException("o Android não deixou criar o arquivo em Download");
        try (OutputStream o = r.openOutputStream(u)) {
            if (o == null) throw new IOException("o Android não abriu o arquivo em Download");
            o.write(dados);
        } catch (IOException e) {
            r.delete(u, null, null);
            throw e;
        }
        v.clear();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        r.update(u, v, null, null);
        SharedPreferences p = prefs(c);
        p.edit().putString("aberto_uris", (p.getString("aberto_uris", "") + "\n" + u).trim()).commit();
    }

    /** Começo do teste: guarda o destino, para o relatório não se perder se o Argus for encerrado. */
    static void abrir(Context c, String pasta, String nome) {
        prefs(c).edit().putString("aberto_pasta", pasta).putString("aberto_nome", nome).remove("aberto_uris").commit();
    }

    static void rascunho(Context c, String texto) {
        try { Files.write(parcial(c).toPath(), texto.getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { /* o relatório final ainda será gravado */ }
    }

    static synchronized void fechar(Context c, String texto) throws IOException {
        SharedPreferences p = prefs(c);
        String pasta = p.getString("aberto_pasta", "");
        if (pasta.isEmpty()) return;
        byte[] b = texto.getBytes(StandardCharsets.UTF_8);
        gravar(c, pasta, RELATORIO, "text/plain", b);
        Files.write(ultimo(c).toPath(), b);
        p.edit().putString("pasta", pasta).putString("nome", p.getString("aberto_nome", "")).putString("uris", p.getString("aberto_uris", ""))
            .putLong("quando", System.currentTimeMillis())
            .remove("aberto_pasta").remove("aberto_nome").remove("aberto_uris").commit();
        parcial(c).delete();
    }

    /** Teste que ficou aberto porque o Argus foi encerrado ou desligado: vira relatório com o que já havia. */
    static synchronized boolean recuperar(Context c) {
        if (prefs(c).getString("aberto_pasta", "").isEmpty() || !parcial(c).exists()) return false;
        try {
            String t = new String(Files.readAllBytes(parcial(c).toPath()), StandardCharsets.UTF_8);
            fechar(c, t.replaceFirst("\n\nResumo\n", "\nAviso: o Argus foi desligado ou encerrado antes de terminar o teste.\n\nResumo\n"));
            return true;
        } catch (IOException e) { return false; }
    }

    static boolean temUltimo(Context c) { return !prefs(c).getString("pasta", "").isEmpty(); }

    static String textoDoUltimo(Context c) {
        try { return new String(Files.readAllBytes(ultimo(c).toPath()), StandardCharsets.UTF_8); }
        catch (IOException e) { return ""; }
    }

    static List<Uri> urisDoUltimo(Context c) {
        List<Uri> r = new ArrayList<>();
        for (String s : prefs(c).getString("uris", "").split("\n")) if (!s.isEmpty()) r.add(Uri.parse(s));
        return r;
    }

    static String resumoDoUltimo(Context c) {
        SharedPreferences p = prefs(c);
        String q = new java.text.SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Teste.BR).format(new Date(p.getLong("quando", 0)));
        return p.getString("nome", "") + ", " + q;
    }
}

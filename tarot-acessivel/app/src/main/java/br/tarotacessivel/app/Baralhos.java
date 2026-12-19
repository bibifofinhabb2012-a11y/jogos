package br.tarotacessivel.app;

import android.content.ContentValues;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Baralhos feitos no app: files/baralhos/ID/baralho.json (nome e cartas) e ID/CARTA.jpg (foto pronta),
 * ID/CARTA-orig.jpg (foto como veio, para girar e cortar de novo). Exporta e importa em .zip.
 */
class Baralhos {
    static final ExecutorService fila = Executors.newSingleThreadExecutor();
    /** Linhas para o computador (Remoto), fora da fila das fotos. */
    static final ExecutorService envio = Executors.newSingleThreadExecutor();
    private final MainActivity tela;
    final File raiz;

    Baralhos(MainActivity tela) {
        this.tela = tela;
        raiz = new File(tela.getFilesDir(), "baralhos");
        if (!raiz.exists()) raiz.mkdirs();
    }

    static boolean idValido(String id) { return id != null && id.matches("[a-z0-9-]{1,60}"); }

    File pasta(String id) {
        if (!idValido(id)) return null;
        return new File(raiz, id);
    }

    /** "ID/CARTA.jpg" → arquivo, sem deixar sair da pasta. */
    File arquivo(String caminho) {
        String[] p = caminho.split("/");
        if (p.length != 2 || !idValido(p[0]) || !p[1].matches("[a-z0-9-]{1,60}\\.jpg")) return null;
        return new File(new File(raiz, p[0]), p[1]);
    }

    /** Todos os baralhos, cada um com as fotos que existem: {id: {v, w, h}}. */
    String listar() {
        JSONArray lista = new JSONArray();
        File[] pastas = raiz.listFiles();
        if (pastas == null) return "[]";
        for (File d : pastas) {
            File j = new File(d, "baralho.json");
            if (!d.isDirectory() || !j.exists()) continue;
            try {
                JSONObject b = new JSONObject(ler(j));
                b.put("id", d.getName());
                JSONObject fotos = new JSONObject();
                File[] arqs = d.listFiles();
                if (arqs != null) for (File f : arqs) {
                    String n = f.getName();
                    if (!n.endsWith(".jpg") || n.endsWith("-orig.jpg")) continue;
                    BitmapFactory.Options op = new BitmapFactory.Options();
                    op.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(f.getAbsolutePath(), op);
                    fotos.put(n.substring(0, n.length() - 4), new JSONObject().put("v", f.lastModified()).put("w", op.outWidth).put("h", op.outHeight));
                }
                b.put("fotos", fotos);
                lista.put(b);
            } catch (Exception e) { /* baralho estragado: fica de fora */ }
        }
        return lista.toString();
    }

    boolean salvar(String id, String json) {
        File d = pasta(id);
        if (d == null) return false;
        try {
            if (!d.exists()) d.mkdirs();
            JSONObject b = new JSONObject(json);
            b.remove("fotos");
            File tmp = new File(d, "baralho.json.tmp");
            try (OutputStream out = new FileOutputStream(tmp)) { out.write(b.toString(1).getBytes(StandardCharsets.UTF_8)); }
            return tmp.renameTo(new File(d, "baralho.json"));
        } catch (Exception e) { return false; }
    }

    boolean apagar(String id) {
        File d = pasta(id);
        if (d == null || !d.exists()) return false;
        apagarTudo(d);
        marcarApagado(id);
        return true;
    }

    boolean apagarFoto(String id, String carta) {
        File d = pasta(id);
        if (d == null || !carta.matches("[a-z0-9-]{1,60}")) return false;
        new File(d, carta + "-orig.jpg").delete();
        marcarApagado(id + "/" + carta + "-orig.jpg");
        marcarApagado(id + "/" + carta + ".jpg");
        return new File(d, carta + ".jpg").delete();
    }

    // ---------- Apagados (versão 1.23): para o computador apagar também, na sincronia ----------

    private File arquivoApagados() { return new File(raiz, ".apagados.json"); }

    synchronized JSONObject apagados() {
        try { File f = arquivoApagados(); return f.exists() ? new JSONObject(ler(f)) : new JSONObject(); }
        catch (Exception e) { return new JSONObject(); }
    }

    synchronized void marcarApagado(String chave) {
        try { JSONObject a = apagados(); a.put(chave, System.currentTimeMillis()); gravarApagados(a.toString()); } catch (Exception e) { /* nada */ }
    }

    synchronized void gravarApagados(String json) {
        try {
            JSONObject a = new JSONObject(json);
            // depois de 90 dias o registro sai (o outro lado já soube)
            long velho = System.currentTimeMillis() - 90L * 86400000L;
            JSONObject fica = new JSONObject();
            java.util.Iterator<String> it = a.keys();
            while (it.hasNext()) { String k = it.next(); long t = a.optLong(k); if (t > velho) fica.put(k, t); }
            try (OutputStream out = new FileOutputStream(arquivoApagados())) { out.write(fica.toString().getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception e) { /* nada */ }
    }

    static void apagarTudo(File f) {
        File[] filhos = f.listFiles();
        if (filhos != null) for (File c : filhos) apagarTudo(c);
        f.delete();
    }

    static String ler(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) { return new String(ler(in), StandardCharsets.UTF_8); }
    }

    static byte[] ler(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }

    // ---------- Exportar e importar ----------

    /** modo: "mandar" (abre o compartilhar) ou "guardar" (pasta Download). Resposta: window.baralhoExportado(ok, mensagem). */
    void exportar(String id, String modo) {
        fila.execute(() -> {
            try {
                File d = pasta(id);
                if (d == null || !new File(d, "baralho.json").exists()) throw new Exception("baralho não encontrado");
                String nome = new JSONObject(ler(new File(d, "baralho.json"))).optString("nome", "baralho");
                String arq = "Baralho " + nome.replaceAll("[\\\\/:*?\"<>|]", "").trim() + ".zip";
                File pastaSaida = new File(tela.getCacheDir(), "compartilhar");
                if (!pastaSaida.exists()) pastaSaida.mkdirs();
                File zip = new File(pastaSaida, arq);
                try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
                    File[] arqs = d.listFiles();
                    if (arqs != null) for (File f : arqs) {
                        String n = f.getName();
                        if (n.endsWith("-orig.jpg") || n.endsWith(".tmp") || n.endsWith(".parcial")) continue;
                        z.putNextEntry(new ZipEntry(n));
                        try (InputStream in = new FileInputStream(f)) {
                            byte[] buf = new byte[1 << 16];
                            int k;
                            while ((k = in.read(buf)) > 0) z.write(buf, 0, k);
                        }
                        z.closeEntry();
                    }
                }
                if ("guardar".equals(modo)) {
                    guardarEmDownload(zip, arq);
                    tela.js("window.baralhoExportado && window.baralhoExportado(true," + JSONObject.quote("Guardei " + arq + " na pasta Download.") + ")");
                } else {
                    Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, zip);
                    Intent i = new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, u)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    i.setClipData(android.content.ClipData.newRawUri(arq, u));
                    tela.runOnUiThread(() -> {
                        try { tela.startActivity(Intent.createChooser(i, "Mandar o baralho")); } catch (Exception e) { /* nada */ }
                    });
                    tela.js("window.baralhoExportado && window.baralhoExportado(true,'')");
                }
            } catch (Exception e) {
                tela.js("window.baralhoExportado && window.baralhoExportado(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    void guardarEmDownload(File zip, String nome) throws Exception { guardarEmDownload(zip, nome, "application/zip"); }

    void guardarEmDownload(File zip, String nome, String mime) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, nome);
            v.put(MediaStore.Downloads.MIME_TYPE, mime);
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri u = tela.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new Exception("o Android não criou o arquivo");
            try (InputStream in = new FileInputStream(zip); OutputStream out = tela.getContentResolver().openOutputStream(u)) {
                if (out == null) throw new Exception("o Android não abriu o arquivo");
                byte[] buf = new byte[1 << 16];
                int k;
                while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
            }
        } else {
            File pasta = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!pasta.exists()) pasta.mkdirs();
            try (InputStream in = new FileInputStream(zip); OutputStream out = new FileOutputStream(new File(pasta, nome))) {
                byte[] buf = new byte[1 << 16];
                int k;
                while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
            }
        }
    }

    /** Resposta: window.baralhoImportado(id, erro). */
    void importar(Uri u) {
        fila.execute(() -> {
            File tmp = new File(raiz, "importando-" + System.currentTimeMillis());
            try {
                tmp.mkdirs();
                boolean copiaDeSeguranca = false;
                long total = 0;
                try (InputStream in = tela.getContentResolver().openInputStream(u); ZipInputStream z = new ZipInputStream(in)) {
                    ZipEntry e;
                    while ((e = z.getNextEntry()) != null) {
                        if ("copia-anima.json".equals(e.getName())) copiaDeSeguranca = true;
                        String n = new File(e.getName()).getName();
                        if (e.isDirectory() || !(n.equals("baralho.json") || n.equals("perfil.json") || n.matches("[a-z0-9-]{1,60}\\.jpg") || n.matches(Perfis.NOME_ARQ))) continue;
                        try (OutputStream out = new FileOutputStream(new File(tmp, n))) {
                            byte[] buf = new byte[1 << 16];
                            int k;
                            while ((k = z.read(buf)) > 0) {
                                total += k;
                                if (total > 300L * 1024 * 1024) throw new Exception("arquivo grande demais");
                                out.write(buf, 0, k);
                            }
                        }
                    }
                }
                // um perfil de oraculista (Perfis.exportar) também chega como .zip
                if (new File(tmp, "perfil.json").exists() && !new File(tmp, "baralho.json").exists()) {
                    tela.perfis.importarPasta(tmp);
                    tela.js("window.baralhoImportado && window.baralhoImportado('','perfil')");
                    return;
                }
                File j = new File(tmp, "baralho.json");
                if (!j.exists()) throw new Exception(copiaDeSeguranca ? "este arquivo é uma cópia de segurança. Para usar, vá em Ajustes, Restaurar uma cópia de segurança" : "este arquivo não é um baralho do app Ânima");
                JSONObject b = new JSONObject(ler(j));
                if (b.optJSONArray("cartas") == null) throw new Exception("o baralho veio sem a lista de cartas");
                String id = "b" + Long.toString(System.currentTimeMillis(), 36);
                File destino = new File(raiz, id);
                if (!tmp.renameTo(destino)) throw new Exception("não consegui guardar");
                tela.js("window.baralhoImportado && window.baralhoImportado(" + JSONObject.quote(id) + ",'')");
            } catch (Exception e) {
                apagarTudo(tmp);
                tela.js("window.baralhoImportado && window.baralhoImportado(''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }
}

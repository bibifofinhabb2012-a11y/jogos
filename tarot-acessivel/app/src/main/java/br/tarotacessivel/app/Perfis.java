package br.tarotacessivel.app;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Arquivos de cada perfil de oraculista: files/perfis/ID/ (artes escolhidas do celular e o som de abertura).
 * Servidos em https://tarot.local/perfil/ID/ARQUIVO. As escolhas (qual arte, qual som) ficam na página, no localStorage.
 */
class Perfis {
    static final String NOME_ARQ = "[a-z0-9-]{1,40}\\.(jpg|png|webp|gif|mp3|m4a|ogg|opus|wav|flac|aac|3gp|amr|webm)";
    private final MainActivity tela;
    final File raiz;

    // para onde vai a próxima escolha (imagem ou som)
    String escolhaPerfil = "", escolhaNome = "";

    private MediaRecorder gravador;
    private File gravando;
    private String gravandoPerfil = "", gravandoNome = "som";

    Perfis(MainActivity tela) {
        this.tela = tela;
        raiz = new File(tela.getFilesDir(), "perfis");
        if (!raiz.exists()) raiz.mkdirs();
    }

    static boolean idValido(String id) { return id != null && id.matches("[a-z0-9-]{1,40}"); }

    File pasta(String id) {
        if (!idValido(id)) return null;
        File d = new File(raiz, id);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** "ID/arquivo.ext" → arquivo, sem deixar sair da pasta. */
    File arquivo(String caminho) {
        String[] p = caminho.split("/");
        if (p.length != 2 || !idValido(p[0]) || !p[1].matches(NOME_ARQ)) return null;
        return new File(new File(raiz, p[0]), p[1]);
    }

    /** Apaga nome.* (todas as extensões) dentro do perfil. */
    void apagarArquivo(String perfil, String nome) {
        File d = pasta(perfil);
        if (d == null || !nome.matches("[a-z0-9-]{1,40}")) return;
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) if (f.getName().startsWith(nome + ".")) f.delete();
    }

    void apagarPerfil(String id) {
        if (!idValido(id)) return;
        Baralhos.apagarTudo(new File(raiz, id));
    }

    void copiarPerfil(String de, String para) {
        File a = pasta(de), b = pasta(para);
        if (a == null || b == null) return;
        File[] fs = a.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(new File(b, f.getName()))) { copiar(in, out, Long.MAX_VALUE); }
            catch (Exception e) { /* segue */ }
        }
    }

    static long copiar(InputStream in, OutputStream out, long max) throws Exception {
        byte[] buf = new byte[1 << 16];
        long total = 0;
        int k;
        while ((k = in.read(buf)) > 0) {
            total += k;
            if (total > max) throw new Exception("arquivo grande demais");
            out.write(buf, 0, k);
        }
        return total;
    }

    // ---------- Escolher imagem ou som do celular ----------

    void escolherImagem(String perfil, String nome) {
        tela.runOnUiThread(() -> {
            escolhaPerfil = perfil; escolhaNome = nome;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            try { tela.startActivityForResult(i, MainActivity.ESCOLHER_ARTE); }
            catch (Exception e) { tela.js("window.arteEscolhida && window.arteEscolhida('','',\"Não achei a galeria.\")"); }
        });
    }

    void escolherSom(String perfil) { escolherSomDe(perfil, "som"); }

    /** Como escolherSom, mas guarda com outro nome (som-<oráculo>): usado pelos sons de cada oráculo. */
    void escolherSomDe(String perfil, String nome) {
        final String arq = nome != null && nome.matches("som(-[a-z0-9-]{1,36})?") ? nome : "som";
        tela.runOnUiThread(() -> {
            escolhaPerfil = perfil; escolhaNome = arq;
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
            try { tela.startActivityForResult(i, MainActivity.ESCOLHER_SOM); }
            catch (Exception e) { tela.js("window.somEscolhido && window.somEscolhido('','',\"Não achei onde escolher o som.\",'')"); }
        });
    }

    private String nomeOriginal(Uri u) {
        try (Cursor c = tela.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception e) { /* nada */ }
        return "";
    }

    /** Resposta: window.arteEscolhida(nome, url, erro). GIF fica como veio (pode ser animado); o resto vira PNG (com transparência) ou JPG. */
    void imagemChegou(Uri u) {
        final String perfil = escolhaPerfil, nome = escolhaNome;
        Baralhos.fila.execute(() -> {
            try {
                File d = pasta(perfil);
                if (d == null || !nome.matches("[a-z0-9-]{1,40}")) throw new Exception("perfil inválido");
                String tipo = tela.getContentResolver().getType(u);
                apagarArquivo(perfil, nome);
                File saida;
                if ("image/gif".equals(tipo) || nomeOriginal(u).toLowerCase().endsWith(".gif")) {
                    saida = new File(d, nome + ".gif");
                    try (InputStream in = tela.getContentResolver().openInputStream(u); OutputStream out = new FileOutputStream(saida)) { copiar(in, out, 15L << 20); }
                } else {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    try (InputStream in = tela.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
                    int lado = Math.max(o.outWidth, o.outHeight), amostra = 1;
                    while (lado / (amostra * 2) >= 2048) amostra *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = amostra;
                    Bitmap b;
                    try (InputStream in = tela.getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o2); }
                    if (b == null) throw new Exception("não consegui abrir a imagem");
                    float s = 2048f / Math.max(b.getWidth(), b.getHeight());
                    if (s < 1) b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * s), Math.round(b.getHeight() * s), true);
                    boolean png = b.hasAlpha() || "image/png".equals(tipo) || "image/webp".equals(tipo);
                    saida = new File(d, nome + (png ? ".png" : ".jpg"));
                    try (OutputStream out = new FileOutputStream(saida)) { b.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 90, out); }
                }
                String url = "perfil/" + perfil + "/" + saida.getName() + "?v=" + System.currentTimeMillis();
                tela.js("window.arteEscolhida && window.arteEscolhida(" + JSONObject.quote(nome) + "," + JSONObject.quote(url) + ",'')");
            } catch (Exception e) {
                tela.js("window.arteEscolhida && window.arteEscolhida(" + JSONObject.quote(nome) + ",''," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Resposta: window.somEscolhido(url, nomeOriginal, erro). O arquivo fica como veio (MP3, M4A, OGG, Opus, WAV, FLAC...). */
    void somChegou(Uri u) {
        final String perfil = escolhaPerfil;
        final String arq = escolhaNome != null && escolhaNome.matches("som(-[a-z0-9-]{1,36})?") ? escolhaNome : "som";
        Baralhos.fila.execute(() -> {
            try {
                File d = pasta(perfil);
                if (d == null) throw new Exception("perfil inválido");
                String original = nomeOriginal(u);
                String ext = "";
                int ponto = original.lastIndexOf('.');
                if (ponto >= 0) ext = original.substring(ponto + 1).toLowerCase();
                if (!ext.matches("mp3|m4a|ogg|opus|wav|flac|aac|3gp|amr")) {
                    String tipo = tela.getContentResolver().getType(u);
                    String porTipo = tipo == null ? null : MimeTypeMap.getSingleton().getExtensionFromMimeType(tipo);
                    ext = porTipo != null && porTipo.matches("mp3|m4a|ogg|opus|wav|flac|aac|3gp|amr") ? porTipo : "mp3";
                }
                apagarArquivo(perfil, arq);
                File saida = new File(d, arq + "." + ext);
                try (InputStream in = tela.getContentResolver().openInputStream(u); OutputStream out = new FileOutputStream(saida)) { copiar(in, out, 20L << 20); }
                String url = "perfil/" + perfil + "/" + saida.getName() + "?v=" + System.currentTimeMillis();
                tela.js("window.somEscolhido && window.somEscolhido(" + JSONObject.quote(url) + "," + JSONObject.quote(original) + ",''," + JSONObject.quote(arq) + ")");
            } catch (Exception e) {
                apagarArquivo(perfil, arq);
                tela.js("window.somEscolhido && window.somEscolhido(''," + "''," + JSONObject.quote(String.valueOf(e.getMessage())) + "," + JSONObject.quote(arq) + ")");
            }
        });
    }

    // ---------- Gravar o som de abertura (até 10 segundos) ----------

    /** Resposta: window.gravacaoComecou(erro) e, ao parar (no botão ou nos 10 s), window.gravacaoParou(url, erro). */
    void gravarComecar(String perfil) { gravarComecarDe(perfil, "som"); }

    /** Como gravarComecar, mas guarda com outro nome (som-<oráculo>). */
    void gravarComecarDe(String perfil, String nome) {
        final String arq = nome != null && nome.matches("som(-[a-z0-9-]{1,36})?") ? nome : "som";
        tela.comPermissao(android.Manifest.permission.RECORD_AUDIO, () -> {
            try {
                gravarDescartar();
                File d = pasta(perfil);
                if (d == null) throw new Exception("perfil inválido");
                gravandoPerfil = perfil; gravandoNome = arq;
                gravando = new File(d, "gravando.m4a");
                MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(tela) : new MediaRecorder();
                r.setAudioSource(MediaRecorder.AudioSource.MIC);
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioEncodingBitRate(128000);
                r.setAudioSamplingRate(44100);
                r.setMaxDuration(arq.startsWith("som-leitura") ? 600000 : 10000);
                r.setOutputFile(gravando.getAbsolutePath());
                r.setOnInfoListener((mr, que, extra) -> { if (que == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) tela.runOnUiThread(this::gravarParar); });
                r.prepare();
                r.start();
                gravador = r;
                tela.js("window.gravacaoComecou && window.gravacaoComecou('')");
            } catch (Exception e) {
                gravarDescartar();
                tela.js("window.gravacaoComecou && window.gravacaoComecou(" + JSONObject.quote("Não consegui gravar: " + e.getMessage()) + ")");
            }
        }, () -> tela.js("window.gravacaoComecou && window.gravacaoComecou('Sem a permissão do microfone não dá para gravar. Dá para liberar nas configurações do Android, em Apps, Ânima, Permissões.')"));
    }

    void gravarParar() {
        if (gravador == null) return;
        MediaRecorder r = gravador;
        gravador = null;
        try {
            r.stop();
            r.release();
            File d = pasta(gravandoPerfil);
            apagarArquivo(gravandoPerfil, gravandoNome);
            File saida = new File(d, gravandoNome + ".m4a");
            if (!gravando.renameTo(saida)) throw new Exception("não consegui guardar");
            String url = "perfil/" + gravandoPerfil + "/" + gravandoNome + ".m4a?v=" + System.currentTimeMillis();
            tela.js("window.gravacaoParou && window.gravacaoParou(" + JSONObject.quote(url) + ",''," + JSONObject.quote(gravandoNome) + ")");
        } catch (Exception e) {
            try { r.release(); } catch (Exception e2) { /* nada */ }
            if (gravando != null) gravando.delete();
            tela.js("window.gravacaoParou && window.gravacaoParou('','Não ficou nada gravado. Tente de novo, falando ou tocando por pelo menos um segundo.'," + JSONObject.quote(gravandoNome) + ")");
        }
    }

    void gravarDescartar() {
        if (gravador != null) { try { gravador.stop(); } catch (Exception e) { /* nada */ } try { gravador.release(); } catch (Exception e) { /* nada */ } }
        gravador = null;
        if (gravando != null) gravando.delete();
    }

    // ---------- Levar o perfil para outro celular ----------

    /** Um .zip com perfil.json (as escolhas, vindas da página) e os arquivos do perfil. Resposta: window.perfilExportado(ok, mensagem). */
    void exportar(String id, String json, String nome, String modo) {
        Baralhos.fila.execute(() -> {
            try {
                File d = pasta(id);
                if (d == null) throw new Exception("perfil inválido");
                String arq = "Perfil " + (nome == null || nome.trim().isEmpty() ? "do Ânima" : nome.replaceAll("[\\\\/:*?\"<>|\\n\\r]", "").trim()) + ".zip";
                File pastaSaida = new File(tela.getCacheDir(), "compartilhar");
                if (!pastaSaida.exists()) pastaSaida.mkdirs();
                File zip = new File(pastaSaida, arq);
                try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
                    z.putNextEntry(new ZipEntry("perfil.json"));
                    z.write(json.getBytes(StandardCharsets.UTF_8));
                    z.closeEntry();
                    File[] fs = d.listFiles();
                    if (fs != null) for (File f : fs) {
                        if (!f.getName().matches(NOME_ARQ) || f.getName().startsWith("gravando")) continue;
                        z.putNextEntry(new ZipEntry(f.getName()));
                        try (InputStream in = new FileInputStream(f)) { copiar(in, z, Long.MAX_VALUE); }
                        z.closeEntry();
                    }
                }
                if ("guardar".equals(modo)) {
                    tela.baralhos.guardarEmDownload(zip, arq);
                    tela.js("window.perfilExportado && window.perfilExportado(true," + JSONObject.quote("Guardei " + arq + " na pasta Download.") + ")");
                } else {
                    Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, zip);
                    Intent i = new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, u)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    i.setClipData(android.content.ClipData.newRawUri(arq, u));
                    tela.runOnUiThread(() -> {
                        try { tela.startActivity(Intent.createChooser(i, "Mandar o perfil")); } catch (Exception e) { /* nada */ }
                    });
                    tela.js("window.perfilExportado && window.perfilExportado(true,'')");
                }
            } catch (Exception e) {
                tela.js("window.perfilExportado && window.perfilExportado(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Pasta desempacotada de um .zip com perfil.json: vira um perfil novo. Resposta: window.perfilImportado(id, json, erro). */
    void importarPasta(File tmp) throws Exception {
        String json = Baralhos.ler(new File(tmp, "perfil.json"));
        new JSONObject(json); // confere
        new File(tmp, "perfil.json").delete();
        File[] fs = tmp.listFiles();
        if (fs != null) for (File f : fs) if (!f.getName().matches(NOME_ARQ)) f.delete();
        String id = "p" + Long.toString(System.currentTimeMillis(), 36);
        if (!tmp.renameTo(new File(raiz, id))) throw new Exception("não consegui guardar o perfil");
        tela.js("window.perfilImportado && window.perfilImportado(" + JSONObject.quote(id) + "," + JSONObject.quote(json) + ",'')");
    }
}

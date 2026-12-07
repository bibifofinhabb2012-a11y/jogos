package br.tarotacessivel.app;

import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** window.Android na página. */
class Ponte {
    private final MainActivity tela;

    Ponte(MainActivity tela) { this.tela = tela; }

    @JavascriptInterface public String versao() {
        try { return tela.getPackageManager().getPackageInfo(tela.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    // ---------- Baralhos ----------

    @JavascriptInterface public String listarBaralhos() { return tela.baralhos.listar(); }
    @JavascriptInterface public boolean salvarBaralho(String id, String json) { return tela.baralhos.salvar(id, json); }
    @JavascriptInterface public boolean apagarBaralho(String id) { return tela.baralhos.apagar(id); }
    @JavascriptInterface public boolean apagarFoto(String id, String carta) { return tela.baralhos.apagarFoto(id, carta); }
    @JavascriptInterface public void fotografar(String id, String carta) { tela.fotografar(id, carta); }
    @JavascriptInterface public void escolherFotos(String id, String cartas) { tela.escolherFotos(id, cartas); }
    @JavascriptInterface public void ajustarFoto(String id, String carta, String ajuste) { Fotos.ajustar(tela, id, carta, ajuste); }
    @JavascriptInterface public void exportarBaralho(String id, String modo) { tela.baralhos.exportar(id, modo); }
    @JavascriptInterface public void importarBaralho() { tela.abrirBaralho(); }

    // ---------- Embaralhar ----------

    @JavascriptInterface public boolean temAcelerometro() { return tela.sacudir.existe(); }
    @JavascriptInterface public void sacudirLigar(int sensibilidade) { tela.runOnUiThread(() -> tela.sacudir.ligar(sensibilidade)); }
    @JavascriptInterface public void sacudirDesligar() { tela.runOnUiThread(() -> tela.sacudir.desligar()); }
    @JavascriptInterface public void vibrar(int ms) { tela.sacudir.vibrar(ms); }

    // ---------- Fotografar sem ajuda ----------

    @JavascriptInterface public void soloAbrir() { tela.comCamera(() -> tela.sozinha.abrir()); }
    @JavascriptInterface public void soloFechar() { tela.sozinha.fechar(); }
    @JavascriptInterface public void soloContinuar() { tela.sozinha.continuar(); }
    @JavascriptInterface public void soloTirar() { tela.sozinha.tirarAgora(); }
    @JavascriptInterface public boolean soloLanterna(boolean ligar) { return tela.sozinha.lanterna(ligar); }
    @JavascriptInterface public void lerCarta(String chave, String modelo, String nomes) { Gemini.lerCarta(tela, chave, modelo, nomes); }
    @JavascriptInterface public void guardarSolo(String baralho, String carta, int giro) { Fotos.guardarSolo(tela, baralho, carta, giro); }

    /** Texto copiado (para colar a chave do Gemini sem digitar). */
    @JavascriptInterface public String colar() {
        final String[] r = {""};
        final java.util.concurrent.CountDownLatch pronto = new java.util.concurrent.CountDownLatch(1);
        tela.runOnUiThread(() -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) tela.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(tela);
                    if (t != null) r[0] = t.toString();
                }
            } catch (Exception e) { /* nada */ }
            pronto.countDown();
        });
        try { pronto.await(2, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* nada */ }
        return r[0];
    }

    // ---------- Imagem da tiragem ----------

    private File gravarImagem(String base64, String nome) throws Exception {
        String dados = base64.contains(",") ? base64.substring(base64.indexOf(',') + 1) : base64;
        byte[] bytes = Base64.decode(dados, Base64.DEFAULT);
        File pasta = new File(tela.getCacheDir(), "compartilhar");
        if (!pasta.exists()) pasta.mkdirs();
        File[] velhos = pasta.listFiles();
        if (velhos != null) for (File v : velhos) if (v.getName().endsWith(".jpg")) v.delete();
        File f = new File(pasta, nome);
        try (OutputStream out = new FileOutputStream(f)) { out.write(bytes); }
        return f;
    }

    static String nomeDeArquivo(String nome) {
        String n = nome == null ? "" : nome.replaceAll("[\\\\/:*?\"<>|\\n\\r]", "").trim();
        if (n.isEmpty()) n = "Tiragem";
        if (n.length() > 80) n = n.substring(0, 80);
        return n + ".jpg";
    }

    /** Abre o "compartilhar" do Android com a imagem (e, se vier, o texto como legenda). */
    @JavascriptInterface public void mandarImagem(String base64, String texto, String nome) {
        try {
            File f = gravarImagem(base64, nomeDeArquivo(nome));
            Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (texto != null && !texto.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, texto);
            i.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
            tela.runOnUiThread(() -> {
                try { tela.startActivity(Intent.createChooser(i, "Mandar a tiragem")); }
                catch (Exception e) { tela.js("window.aviso && window.aviso('Não achei app para mandar a imagem.')"); }
            });
        } catch (Exception e) {
            tela.js("window.aviso && window.aviso(" + JSONObject.quote("Não consegui preparar a imagem: " + e.getMessage()) + ")");
        }
    }

    /** Guarda em Imagens/Tarot Acessível. Resposta: window.imagemGuardada(ok, mensagem). */
    @JavascriptInterface public void guardarImagem(String base64, String nome) {
        Baralhos.fila.execute(() -> {
            try {
                File f = gravarImagem(base64, nomeDeArquivo(nome));
                String arq = f.getName().replace(".jpg", "") + " " + System.currentTimeMillis() % 100000 + ".jpg";
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, arq);
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                Uri colecao;
                if (Build.VERSION.SDK_INT >= 29) {
                    v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Tarot Acessível");
                    colecao = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                } else {
                    File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Tarot Acessível");
                    if (!pasta.exists()) pasta.mkdirs();
                    v.put(MediaStore.Images.Media.DATA, new File(pasta, arq).getAbsolutePath());
                    colecao = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                }
                Uri u = tela.getContentResolver().insert(colecao, v);
                if (u == null) throw new Exception("o Android não criou o arquivo");
                try (java.io.InputStream in = new java.io.FileInputStream(f); OutputStream out = tela.getContentResolver().openOutputStream(u)) {
                    if (out == null) throw new Exception("o Android não abriu o arquivo");
                    byte[] buf = new byte[1 << 16];
                    int k;
                    while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
                }
                tela.js("window.imagemGuardada && window.imagemGuardada(true," + JSONObject.quote("Guardei na galeria, na pasta Tarot Acessível.") + ")");
            } catch (Exception e) {
                tela.js("window.imagemGuardada && window.imagemGuardada(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }
}

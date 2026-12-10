package br.figurinhas.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Figurinhas Acessíveis (nome provisório): a página de web/ num WebView. A página pede por Fig.pedir(id, ação, json)
 * e recebe a resposta em figVolta(id, ok, json); avisos chegam em figEvento(tipo, json). Igual ao Orfeu.
 */
public class MainActivity extends Activity {
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService fila = Executors.newSingleThreadExecutor();   // imagens e figurinhas, uma por vez
    private final ExecutorService rede = Executors.newCachedThreadPool();      // IA
    private String pedidoArquivo = null;
    private static final int ESCOLHER = 11, CAMERA = 12, PASTA = 13, WHATSAPP = 200;
    /** Imagens compartilhadas de uma vez: entram uma por uma. */
    private final List<Uri> filaCompartilhada = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Ponte(), "Fig");
        setContentView(web);
        if (Build.VERSION.SDK_INT >= 35) {
            web.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
        web.loadUrl("file:///android_asset/index.html");
        atualizador = new Atualizar(this);
        Atualizar.ouvinte = ouvinteAtualizacao;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 14);
        h.postDelayed(() -> receberCompartilhado(getIntent()), 600);
    }

    private Atualizar atualizador;
    private final Atualizar.Ouvinte ouvinteAtualizacao = new Atualizar.Ouvinte() {
        @Override public void verificada(JSONObject j, String erro) { evento("atualizacao", obj("tipo", "verificada", "j", j == null ? JSONObject.NULL : j, "erro", erro)); }
        @Override public void progresso(int pct) { evento("atualizacao", obj("tipo", "progresso", "pct", pct)); }
        @Override public void baixada(boolean ok, String erro) { evento("atualizacao", obj("tipo", "baixada", "ok", ok, "erro", erro)); }
        @Override public void resultado(String tipo, String erro) { evento("atualizacao", obj("tipo", "resultado", "resultado", tipo, "erro", erro)); }
    };

    @Override protected void onResume() { super.onResume(); Atualizar.telaAberta = this; Atualizar.ouvinte = ouvinteAtualizacao; }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); receberCompartilhado(i); }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.figVoltar ? figVoltar() : false", r -> { if (!"true".equals(r)) super.onBackPressed(); });
    }

    // ------------------------------------------------------------------ ponte

    static JSONObject obj(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1] == null ? JSONObject.NULL : kv[i + 1]); } catch (Exception e) { /* nada */ }
        return o;
    }

    private void volta(String id, boolean ok, Object dado) {
        String js = "figVolta(" + JSONObject.quote(id) + "," + ok + "," + (dado == null ? "null" : dado instanceof String ? JSONObject.quote((String) dado) : dado.toString()) + ")";
        h.post(() -> web.evaluateJavascript(js, null));
    }

    private void evento(String tipo, JSONObject dado) {
        String js = "window.figEvento && figEvento(" + JSONObject.quote(tipo) + "," + dado + ")";
        h.post(() -> { if (web != null) web.evaluateJavascript(js, null); });
    }

    interface Tarefa { Object fazer() throws Exception; }

    private void rodar(ExecutorService ex, String id, Tarefa t) {
        ex.execute(() -> {
            try { volta(id, true, t.fazer()); }
            catch (Throwable e) { volta(id, false, e.getMessage() == null ? e.toString() : e.getMessage()); }
        });
    }

    class Ponte {
        @JavascriptInterface
        public void pedir(String id, String acao, String args) {
            JSONObject x;
            try { x = new JSONObject(args == null || args.isEmpty() ? "{}" : args); } catch (Exception e) { x = new JSONObject(); }
            final JSONObject a = x;
            switch (acao) {
                case "estado": rodar(rede, id, MainActivity.this::estado); break;
                case "pacotes": rodar(fila, id, MainActivity.this::listaDePacotes); break;
                case "pacote": rodar(fila, id, () -> pacoteComImagens(a.getString("id"))); break;
                case "novoPacote": rodar(fila, id, () -> Pacotes.novo(MainActivity.this, a.optString("nome"), a.optString("autor"), a.optBoolean("animado"))); break;
                case "renomear": rodar(fila, id, () -> Pacotes.renomear(MainActivity.this, a.getString("id"), a.optString("nome"), a.optString("autor"))); break;
                case "apagarPacote": rodar(fila, id, () -> { Pacotes.apagarPacote(MainActivity.this, a.getString("id")); return null; }); break;
                case "apagarFigurinha": rodar(fila, id, () -> Pacotes.apagarFigurinha(MainActivity.this, a.getString("pacote"), a.getString("figurinha"))); break;
                case "mover": rodar(fila, id, () -> Pacotes.mover(MainActivity.this, a.getString("pacote"), a.getString("figurinha"), a.optInt("passo"))); break;
                case "escolher": escolher(id, a.optString("de", "galeria")); break;
                case "camera": camera(id); break;
                case "rascunho": rodar(fila, id, () -> rascunho(a)); break;
                case "previa": rodar(fila, id, () -> previa(a)); break;
                case "descrever": rodar(rede, id, () -> descrever(a)); break;
                case "encurtar": rodar(rede, id, () -> IA.encurtar(MainActivity.this, a.getString("texto"), a.optInt("limite", 125))); break;
                case "salvar": rodar(fila, id, () -> salvar(a)); break;
                case "editar": rodar(fila, id, () -> {
                    JSONObject f = Pacotes.editar(MainActivity.this, a.getString("pacote"), a.getString("figurinha"));
                    return f.put("previa", previaDe(f));
                }); break;
                case "quadros": rodar(fila, id, () -> Rascunho.quadrosDoVideo(MainActivity.this, a.optInt("quantos", 8))); break;
                case "descreverQuadro": rodar(rede, id, () -> IA.quadro(MainActivity.this, Rascunho.quadroGuardado(MainActivity.this, a.getLong("ms")))); break;
                case "usarQuadro": rodar(fila, id, () -> Rascunho.usarQuadro(MainActivity.this, a.getLong("ms"))); break;
                case "usarTrecho": rodar(fila, id, () -> Rascunho.usarTrecho(MainActivity.this, a.getLong("inicio"), a.getLong("duracao"))); break;
                case "adicionarWhatsapp": adicionarWhatsapp(id, a.optString("id")); break;
                case "chave": rodar(rede, id, () -> { IA.guardar(MainActivity.this, a.getString("chave")); return estado(); }); break;
                case "servico": rodar(rede, id, () -> { IA.prefs(MainActivity.this).edit().putString("provedor", a.getString("servico")).apply(); return estado(); }); break;
                case "apagarChave": rodar(rede, id, () -> { IA.prefs(MainActivity.this).edit().remove(IA.eGroq(MainActivity.this) ? "chave_groq" : "chave").apply(); return estado(); }); break;
                case "colar": volta(id, true, colar()); break;
                case "recebidasPasta": pastaRecebidas(id); break;
                case "recebidas": rodar(rede, id, MainActivity.this::recebidas); break;
                case "descreverRecebida": rodar(rede, id, () -> descreverRecebida(a.getString("doc"))); break;
                case "trazerRecebida": rodar(fila, id, () -> trazerRecebida(a.getString("doc"))); break;
                case "proximaDaFila": rodar(fila, id, MainActivity.this::proximaDaFila); break;
                case "abrirSite": try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(a.getString("url")))); volta(id, true, null); } catch (Exception e) { volta(id, false, "Não achei um navegador."); } break;
                case "atualizacaoVerificar": atualizador.verificar(); volta(id, true, null); break;
                case "atualizacaoBaixar": atualizador.baixar(); volta(id, true, null); break;
                case "atualizacaoInstalar": atualizador.instalar(); volta(id, true, null); break;
                case "atualizacaoAcabou": volta(id, true, atualizador.acabouDeAtualizar()); break;
                default: volta(id, false, "ação desconhecida: " + acao);
            }
        }
    }

    // ------------------------------------------------------------------ estado e pacotes

    private boolean instalado(String p) { try { getPackageManager().getPackageInfo(p, 0); return true; } catch (Exception e) { return false; } }

    private Object estado() throws Exception {
        String v = "";
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { /* nada */ }
        return obj("versao", v, "chave", !IA.chave(this).isEmpty(), "servico", IA.servico(this), "groq", IA.eGroq(this),
                "whatsapp", instalado("com.whatsapp") || instalado("com.whatsapp.w4b"),
                "pastaRecebidas", pastaGuardada() != null, "fila", filaCompartilhada.size());
    }

    private Object listaDePacotes() throws Exception {
        JSONArray l = new JSONArray();
        for (JSONObject p : Pacotes.todos(this)) {
            l.put(obj("id", p.getString("id"), "nome", p.optString("nome"), "autor", p.optString("autor"), "animado", p.optBoolean("animado"),
                    "quantas", p.getJSONArray("figurinhas").length(), "noWhatsapp", noWhatsapp(p.getString("id"))));
        }
        return l;
    }

    private Object pacoteComImagens(String id) throws Exception {
        JSONObject p = Pacotes.ler(this, id);
        JSONArray fs = p.getJSONArray("figurinhas");
        for (int i = 0; i < fs.length(); i++) {
            JSONObject f = fs.getJSONObject(i);
            File w = new File(Pacotes.pasta(this, id), f.getString("id") + ".webp");
            if (w.exists()) f.put("imagem", Rascunho.dataUrlWebp(WebP.ler(w)));
            f.put("acessivel", Pacotes.acessivel(f.optString("descricao"), f.optString("escrito")));
        }
        p.put("noWhatsapp", noWhatsapp(id));
        return p;
    }

    /** O WhatsApp já tem este pacote? (consulta oficial; null = não deu para saber) */
    private Object noWhatsapp(String id) {
        for (String pac : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            String aut = pac.equals("com.whatsapp") ? "com.whatsapp.provider.sticker_whitelist_check" : "com.whatsapp.w4b.provider.sticker_whitelist_check";
            Uri u = new Uri.Builder().scheme("content").authority(aut).appendPath("is_whitelisted")
                    .appendQueryParameter("authority", Provedor.AUTORIDADE).appendQueryParameter("identifier", id).build();
            try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
                if (c != null && c.moveToFirst()) { if (c.getInt(c.getColumnIndexOrThrow("result")) == 1) return true; }
            } catch (Exception e) { /* WhatsApp ausente ou antigo */ }
        }
        return false;
    }

    // ------------------------------------------------------------------ escolher imagens

    private void escolher(String id, String de) {
        pedidoArquivo = id;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
        if ("video".equals(de)) i.setType("video/*");
        else { i.setType("*/*"); i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"}); }
        try { startActivityForResult(i, ESCOLHER); } catch (Exception e) { pedidoArquivo = null; volta(id, false, "Não achei a galeria."); }
    }

    private File foto() { return new File(getCacheDir(), "foto.jpg"); }

    private void camera(String id) {
        pedidoArquivo = id;
        Uri u = FileProvider.getUriForFile(this, getPackageName() + ".arquivos", foto());
        foto().delete();
        Intent i = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, u)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(android.content.ClipData.newRawUri("foto", u));
        try { startActivityForResult(i, CAMERA); } catch (Exception e) { pedidoArquivo = null; volta(id, false, "Não achei o app da câmera."); }
    }

    private String nomeDo(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception e) { /* nada */ }
        String s = u.getLastPathSegment();
        return s == null ? "" : s.substring(s.lastIndexOf('/') + 1);
    }

    private void receberCompartilhado(Intent i) {
        if (i == null) return;
        List<Uri> l = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(i.getAction())) { Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM); if (u != null) l.add(u); }
        else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) { ArrayList<Uri> v = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (v != null) l.addAll(v); }
        if (l.isEmpty()) return;
        i.setAction(null); // não abre de novo ao girar a tela
        fila.execute(() -> {
            try {
                // as outras ficam guardadas: a permissão de ler vale só enquanto o app está aberto
                synchronized (filaCompartilhada) {
                    filaCompartilhada.clear();
                    for (int k = 1; k < l.size(); k++) {
                        File f = new File(getCacheDir(), "fila/" + k);
                        Rascunho.escrever(f, Rascunho.lerUri(this, l.get(k), 60 * 1024 * 1024));
                        filaCompartilhada.add(Uri.fromFile(f));
                    }
                }
                JSONObject r = Rascunho.abrir(this, l.get(0), nomeDo(l.get(0)));
                r.put("fila", filaCompartilhada.size());
                evento("chegou", r);
            } catch (Exception e) { evento("erro", obj("texto", "Não consegui abrir: " + e.getMessage())); }
        });
    }

    private Object proximaDaFila() throws Exception {
        Uri u;
        synchronized (filaCompartilhada) {
            if (filaCompartilhada.isEmpty()) return null;
            u = filaCompartilhada.remove(0);
        }
        File f = new File(u.getPath());
        JSONObject r = Rascunho.abrirBytes(this, WebP.ler(f), "imagem compartilhada");
        f.delete();
        return r.put("fila", filaCompartilhada.size());
    }

    // ------------------------------------------------------------------ rascunho

    private Object rascunho(JSONObject a) throws Exception {
        JSONObject r = Rascunho.ler(this);
        r.put("previa", previaDe(r.put("enquadrar", a.optString("enquadrar", "inteira"))));
        r.put("limite", Pacotes.limite(r.getString("tipo")));
        return r;
    }

    /** A prévia para quem enxerga: a importada animada como está; as outras, o primeiro quadro com o texto. */
    private String previaDe(JSONObject f) throws Exception {
        File p = Rascunho.pasta(this);
        String tipo = f.optString("tipo", Rascunho.ler(this).getString("tipo"));
        if ("importada".equals(tipo)) return Rascunho.dataUrlWebp(WebP.ler(new File(p, "pronta.webp")));
        Bitmap b = Rascunho.primeiro(p, tipo, f.optString("enquadrar", "inteira"), f.optString("escrito"), f.optString("posicao", "baixo"));
        return Rascunho.dataUrl(b, "png");
    }

    private Object previa(JSONObject a) throws Exception {
        a.put("tipo", Rascunho.ler(this).getString("tipo"));
        return previaDe(a);
    }

    private Object descrever(JSONObject a) throws Exception {
        String tipo = Rascunho.ler(this).getString("tipo");
        List<Bitmap> imgs = Rascunho.paraIA(Rascunho.pasta(this), tipo, a.optString("enquadrar", "inteira"));
        String escrito = a.optString("escrito");
        int limite = Pacotes.limite(tipo) - (escrito.isEmpty() ? 0 : escrito.length() + 11);
        JSONObject r = IA.descrever(this, imgs, Math.max(40, limite), escrito);
        return r;
    }

    private Object salvar(JSONObject a) throws Exception {
        JSONObject r = Rascunho.ler(this);
        String pacote = a.optString("pacote");
        if (pacote.isEmpty()) pacote = Pacotes.novo(this, a.optString("nomePacote"), "", Pacotes.animadoDe(r.getString("tipo"))).getString("id");
        a.put("tipo", r.getString("tipo"));
        JSONObject p = Pacotes.salvar(this, pacote, a.optString("figurinha"), a);
        return obj("pacote", p.getString("id"), "nome", p.optString("nome"), "quantas", p.getJSONArray("figurinhas").length(), "fila", filaCompartilhada.size());
    }

    // ------------------------------------------------------------------ WhatsApp

    private String pedidoWhatsapp = null;

    private void adicionarWhatsapp(String id, String pacote) {
        try {
            JSONObject p = Pacotes.ler(this, pacote);
            int n = p.getJSONArray("figurinhas").length();
            if (n < Pacotes.MIN) { volta(id, false, "O WhatsApp pede pelo menos 3 figurinhas no pacote. Este tem " + n + "."); return; }
            Intent i = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
                    .putExtra("sticker_pack_id", pacote).putExtra("sticker_pack_authority", Provedor.AUTORIDADE)
                    .putExtra("sticker_pack_name", p.optString("nome"));
            if (instalado("com.whatsapp") && !instalado("com.whatsapp.w4b")) i.setPackage("com.whatsapp");
            else if (!instalado("com.whatsapp") && instalado("com.whatsapp.w4b")) i.setPackage("com.whatsapp.w4b");
            pedidoWhatsapp = id;
            startActivityForResult(instalado("com.whatsapp") && instalado("com.whatsapp.w4b") ? Intent.createChooser(i, "Adicionar ao WhatsApp") : i, WHATSAPP);
        } catch (android.content.ActivityNotFoundException e) { pedidoWhatsapp = null; volta(id, false, "Não achei o WhatsApp neste celular."); }
        catch (Exception e) { pedidoWhatsapp = null; volta(id, false, e.getMessage()); }
    }

    // ------------------------------------------------------------------ figurinhas recebidas no WhatsApp

    private static final String PASTA_WA = "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers";

    private Uri pastaGuardada() {
        String s = getSharedPreferences("fig", 0).getString("pasta", "");
        if (s.isEmpty()) return null;
        Uri u = Uri.parse(s);
        for (android.content.UriPermission p : getContentResolver().getPersistedUriPermissions()) if (p.getUri().equals(u) && p.isReadPermission()) return u;
        return null;
    }

    private void pastaRecebidas(String id) {
        pedidoArquivo = id;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", PASTA_WA));
        try { startActivityForResult(i, PASTA); } catch (Exception e) { pedidoArquivo = null; volta(id, false, "Não consegui abrir a escolha de pasta."); }
    }

    private Object recebidas() throws Exception {
        Uri arvore = pastaGuardada();
        if (arvore == null) throw new Exception("Falta escolher a pasta das figurinhas do WhatsApp.");
        Uri filhos = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, DocumentsContract.getTreeDocumentId(arvore));
        List<Object[]> l = new ArrayList<>();
        try (Cursor c = getContentResolver().query(filhos, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String nome = c.getString(1);
                if (nome == null || !nome.toLowerCase(java.util.Locale.ROOT).endsWith(".webp")) continue;
                l.add(new Object[]{c.getString(0), c.getLong(2)});
            }
        }
        l.sort((x, y) -> Long.compare((Long) y[1], (Long) x[1]));
        android.content.SharedPreferences d = getSharedPreferences("recebidas", 0);
        JSONArray r = new JSONArray();
        for (int i = 0; i < Math.min(80, l.size()); i++) {
            String doc = (String) l.get(i)[0];
            r.put(obj("doc", doc, "data", l.get(i)[1], "descricao", d.getString(doc, "")));
        }
        return r;
    }

    private byte[] lerRecebida(String doc) throws Exception {
        Uri arvore = pastaGuardada();
        if (arvore == null) throw new Exception("Falta escolher a pasta das figurinhas do WhatsApp.");
        return Rascunho.lerUri(this, DocumentsContract.buildDocumentUriUsingTree(arvore, doc), 5 * 1024 * 1024);
    }

    private Object descreverRecebida(String doc) throws Exception {
        byte[] w = lerRecebida(doc);
        Bitmap b = Rascunho.decodificar(w);
        List<Bitmap> l = new ArrayList<>();
        l.add(b);
        JSONObject r = IA.descrever(this, l, 125, "");
        String t = Pacotes.acessivel(r.optString("descricao"), r.optString("texto_na_imagem"));
        if (WebP.ehAnimado(w)) t = t + " (animada)";
        getSharedPreferences("recebidas", 0).edit().putString(doc, t).apply();
        return t;
    }

    private Object trazerRecebida(String doc) throws Exception {
        return Rascunho.abrirBytes(this, lerRecebida(doc), "figurinha recebida");
    }

    // ------------------------------------------------------------------ chave

    private String colar() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        CharSequence t = cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).coerceToText(this) : null;
        return t == null ? "" : t.toString().trim();
    }

    // ------------------------------------------------------------------ respostas das outras telas

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == WHATSAPP) {
            String id = pedidoWhatsapp;
            pedidoWhatsapp = null;
            if (id == null) return;
            if (res == RESULT_OK) volta(id, true, "adicionado");
            else {
                String erro = data == null ? null : data.getStringExtra("validation_error");
                if (erro != null) volta(id, false, "O WhatsApp não aceitou o pacote: " + erro);
                else volta(id, true, "cancelado");
            }
            return;
        }
        String id = pedidoArquivo;
        pedidoArquivo = null;
        if (id == null) return;
        if (req == PASTA) {
            if (res != RESULT_OK || data == null || data.getData() == null) { volta(id, false, "nenhuma pasta escolhida"); return; }
            Uri u = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                getSharedPreferences("fig", 0).edit().putString("pasta", u.toString()).apply();
                volta(id, true, null);
            } catch (Exception e) { volta(id, false, "Não consegui guardar a pasta: " + e.getMessage()); }
            return;
        }
        if (req == CAMERA) {
            if (res != RESULT_OK || !foto().exists()) { volta(id, false, "nenhuma foto tirada"); return; }
            rodar(fila, id, () -> Rascunho.abrirBytes(this, WebP.ler(foto()), "foto da câmera"));
            return;
        }
        if (req == ESCOLHER) {
            if (res != RESULT_OK || data == null || data.getData() == null) { volta(id, false, "nada escolhido"); return; }
            Uri u = data.getData();
            rodar(fila, id, () -> Rascunho.abrir(this, u, nomeDo(u)));
        }
    }
}

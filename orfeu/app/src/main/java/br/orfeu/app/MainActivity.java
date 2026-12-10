package br.orfeu.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A tela do Orfeu: a página de web/ num WebView. A página pede coisas por Orfeu.pedir(id, ação, json)
 * e recebe a resposta em orfeuVolta(id, ok, json). O programa de Windows tem a mesma ponte.
 */
public class MainActivity extends Activity {
    private WebView web;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService fila = Executors.newSingleThreadExecutor();   // fala e motores, um por vez
    private final ExecutorService rede = Executors.newCachedThreadPool();      // internet, arquivos
    private Audio.Gravador gravador;
    private volatile AudioTrack tocando;
    private String pedidoArquivo = null;
    private static final int ABRIR_AUDIO = 11, MICROFONE = 12, ABRIR_VOZ = 14, SALVAR = 15, FIGURA = 16;
    private File paraSalvar = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Ponte(), "Orfeu");
        setContentView(web);
        if (Build.VERSION.SDK_INT >= 35) {
            web.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return ins;
            });
        }
        web.loadUrl("file:///android_asset/index.html");
        Baixar.ouvinte = (id, pct, estado) -> evento("baixar", obj("id", id, "pct", pct, "estado", estado));
        atualizador = new Atualizar(this);
        Atualizar.ouvinte = ouvinteAtualizacao;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 13);
        receberCompartilhado(getIntent());
        prepararEmbutidos();
    }

    // atualização automática: as respostas vão para a página, que decide (web/orfeu.js, atualização)
    private Atualizar atualizador;
    private final Atualizar.Ouvinte ouvinteAtualizacao = new Atualizar.Ouvinte() {
        @Override public void verificada(JSONObject j, String erro) { evento("atualizacao", obj("tipo", "verificada", "j", j == null ? JSONObject.NULL : j, "erro", erro)); }
        @Override public void progresso(int pct) { evento("atualizacao", obj("tipo", "progresso", "pct", pct)); }
        @Override public void baixada(boolean ok, String erro) { evento("atualizacao", obj("tipo", "baixada", "ok", ok, "erro", erro)); }
        @Override public void resultado(String tipo, String erro) { evento("atualizacao", obj("tipo", "resultado", "resultado", tipo, "erro", erro)); }
    };

    @Override
    protected void onResume() { super.onResume(); Atualizar.telaAberta = this; Atualizar.ouvinte = ouvinteAtualizacao; }

    /** Orfeu completo: na primeira vez, copia para o celular os motores que vêm dentro do app (uma vez por motor). */
    private void prepararEmbutidos() {
        android.content.SharedPreferences p = getSharedPreferences("orfeu", 0);
        java.util.Set<String> feitos = new java.util.HashSet<>(p.getStringSet("embutidos", new java.util.HashSet<>()));
        boolean mudou = false;
        for (Catalogo.Modelo m : Catalogo.TODOS) {
            if (!Modelos.embutido(this, m) || feitos.contains(m.id)) continue;
            feitos.add(m.id); mudou = true;
            if (!Modelos.baixado(this, m) && (!m.motor.equals("phonon") || Phonon.disponivel())) Baixar.pedir(this, m.id);
        }
        if (mudou) p.edit().putStringSet("embutidos", feitos).apply();
    }

    @Override
    protected void onNewIntent(Intent i) { super.onNewIntent(i); receberCompartilhado(i); }

    @Override
    protected void onDestroy() { Baixar.ouvinte = null; pararDeTocar(); super.onDestroy(); }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.orfeuVoltar ? orfeuVoltar() : false", r -> { if (!"true".equals(r)) super.onBackPressed(); });
    }

    // ------------------------------------------------------------------ ponte

    private static JSONObject obj(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i + 1 < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (Exception e) { /* nada */ }
        return o;
    }

    private void volta(String id, boolean ok, Object dado) {
        String js = "orfeuVolta(" + JSONObject.quote(id) + "," + ok + "," + (dado == null ? "null" : dado instanceof String ? JSONObject.quote((String) dado) : dado.toString()) + ")";
        h.post(() -> web.evaluateJavascript(js, null));
    }

    private void evento(String tipo, JSONObject dado) {
        String js = "window.orfeuEvento && orfeuEvento(" + JSONObject.quote(tipo) + "," + dado + ")";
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
        @JavascriptInterface public String plataforma() { return "android"; }

        @JavascriptInterface
        public void pedir(String id, String acao, String args) {
            JSONObject a;
            try { a = args == null || args.isEmpty() ? new JSONObject() : new JSONObject(args); } catch (Exception e) { a = new JSONObject(); }
            final JSONObject x = a;
            switch (acao) {
                case "estado": rodar(rede, id, MainActivity.this::estado); break;
                case "atualizacaoVerificar": atualizador.verificar(); volta(id, true, null); break;
                case "atualizacaoBaixar": atualizador.baixar(); volta(id, true, null); break;
                case "atualizacaoInstalar": atualizador.instalar(); volta(id, true, null); break;
                case "atualizacaoAcabou": volta(id, true, atualizador.acabouDeAtualizar()); break;
                case "catalogo": rodar(rede, id, MainActivity.this::catalogo); break;
                case "baixar": rodar(rede, id, () -> { Baixar.pedir(MainActivity.this, x.getString("id")); return null; }); break;
                case "apagarModelo": rodar(fila, id, () -> {
                    Catalogo.Modelo m = Catalogo.achar(x.getString("id"));
                    Motores.soltar();
                    Modelos.apagar(Modelos.pasta(MainActivity.this, m));
                    return null;
                }); break;
                case "vozes": rodar(rede, id, MainActivity.this::vozes); break;
                case "vozSalvar": rodar(rede, id, () -> {
                    JSONObject v = x.getJSONObject("voz");
                    if (v.optString("id").isEmpty()) v.put("id", Vozes.novoId());
                    Vozes.por(MainActivity.this, v);
                    return v;
                }); break;
                case "vozApagar": rodar(rede, id, () -> { Vozes.apagar(MainActivity.this, x.getString("id")); return null; }); break;
                case "vozPadrao": rodar(rede, id, () -> {
                    if (x.optBoolean("ingles")) getSharedPreferences("orfeu", 0).edit().putString("padrao_en", x.getString("id")).apply();
                    else Vozes.definirPadrao(MainActivity.this, x.getString("id"));
                    return null;
                }); break;
                case "ouvir": pararDeTocar(); rodar(fila, id, () -> { ouvir(x); return null; }); break;
                case "parar": Motores.parar = true; pararDeTocar(); volta(id, true, null); break;
                case "salvarAudio": rodar(fila, id, () -> salvarAudio(x)); break;
                // 0.6: figurinha com som
                case "figurinhaImagem": pedidoArquivo = id; startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), FIGURA); break;
                case "figurinhaSemImagem": new File(getCacheDir(), "figurinha-imagem").delete(); volta(id, true, null); break;
                case "figurinha": rodar(fila, id, () -> figurinha(x)); break;
                case "figurinhaCompartilhar": {
                    File f = new File(new File(getFilesDir(), "saida"), "figurinha" + ("som".equals(x.optString("qual")) ? ".m4a" : ".mp4"));
                    if (!f.exists()) { volta(id, false, "Crie a figurinha primeiro."); break; }
                    Uri fu = FileProvider.getUriForFile(MainActivity.this, "br.orfeu.app.arquivos", f);
                    Intent si = new Intent(Intent.ACTION_SEND).setType(f.getName().endsWith(".mp4") ? "video/mp4" : "audio/mp4").putExtra(Intent.EXTRA_STREAM, fu).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    if (x.optBoolean("whatsapp")) si.setPackage(getPackageManager().getLaunchIntentForPackage("com.whatsapp") != null ? "com.whatsapp" : "com.whatsapp.w4b");
                    try { startActivity(x.optBoolean("whatsapp") ? si : Intent.createChooser(si, "Compartilhar")); volta(id, true, null); }
                    catch (Exception e) { volta(id, false, "Não achei o WhatsApp."); }
                    break;
                }
                case "gravarComecar": gravarComecar(id); break;
                case "gravarNivel": volta(id, true, obj("nivel", gravador == null ? 0 : gravador.nivel, "segundos", gravador == null ? 0 : gravador.segundos())); break;
                case "gravarParar": rodar(rede, id, () -> gravarParar(x)); break;
                case "abrirAudio": pedidoArquivo = id; startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"}), ABRIR_AUDIO); break; // de um vídeo, só o som
                case "importarVoz": pedidoArquivo = id; startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), ABRIR_VOZ); break;
                case "vozCompartilhar": rodar(rede, id, () -> { compartilhar(Pacote.daVoz(MainActivity.this, x.getString("id")), "application/octet-stream"); return null; }); break;
                case "pacoteExportar": {
                    java.util.List<String> ids = new java.util.ArrayList<>();
                    JSONArray l = x.optJSONArray("ids");
                    if (l != null) for (int i = 0; i < l.length(); i++) ids.add(l.optString(i));
                    final boolean salvar = x.optBoolean("salvar");
                    rodar(rede, id, () -> {
                        File f = Pacote.montar(MainActivity.this, ids, x.optBoolean("completo"), x.optString("nome", "Vozes do Orfeu"));
                        if (!salvar) { compartilhar(f, "application/octet-stream"); return null; }
                        paraSalvar = f;
                        h.post(() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, f.getName()), SALVAR));
                        return null;
                    });
                    break;
                }
                case "pacoteTrazer": rodar(fila, id, () -> Pacote.trazer(MainActivity.this, x.getJSONArray("escolhidas"), x.optBoolean("dicionario"))); break;
                case "ouvirAmostra": pararDeTocar(); rodar(fila, id, () -> { Audio.Som s = Audio.lerWav(new File(x.getString("amostra"))); tocar(s.amostras, s.taxa); return null; }); break;
                case "clonar": rodar(fila, id, () -> clonar(x)); break;
                case "gradiumLista": rodar(rede, id, () -> Gradium.lista(MainActivity.this)); break;
                case "gradiumBaixar": rodar(rede, id, () -> gradiumBaixar(x)); break;
                case "misturar": rodar(fila, id, () -> misturar(x)); break;
                case "chaves": rodar(rede, id, () -> {
                    android.content.SharedPreferences.Editor e = getSharedPreferences("orfeu", 0).edit();
                    if (x.has("hf")) e.putString("hf_token", x.getString("hf").trim());
                    if (x.has("gradium")) e.putString("gradium", x.getString("gradium").trim());
                    e.apply();
                    return null;
                }); break;
                case "dicionario": rodar(rede, id, () -> Dicionario.lista(MainActivity.this)); break;
                case "dicionarioSalvar": rodar(rede, id, () -> { Dicionario.salvar(MainActivity.this, x.getJSONArray("lista")); return null; }); break;
                case "treinoEstado": rodar(rede, id, () -> Treino.estado(MainActivity.this, x.optString("voz", "minha-voz"))); break;
                case "treinoGravar": gravarComecar(id); break;
                case "treinoParar": rodar(rede, id, () -> treinoParar(x)); break;
                case "treinoOuvir": pararDeTocar(); rodar(fila, id, () -> {
                    File w = Treino.wav(MainActivity.this, x.optString("voz", "minha-voz"), x.getInt("i"));
                    Audio.Som s = Audio.lerWav(w); tocar(s.amostras, s.taxa); return null;
                }); break;
                case "treinoFraseNova": rodar(rede, id, () -> {
                    JSONArray l = new JSONArray(getSharedPreferences("orfeu", 0).getString("frases_minhas", "[]"));
                    l.put(x.getString("texto"));
                    getSharedPreferences("orfeu", 0).edit().putString("frases_minhas", l.toString()).apply();
                    return null;
                }); break;
                case "treinoExportar": rodar(rede, id, () -> { compartilhar(Treino.pacote(MainActivity.this, x.optString("voz", "minha-voz")), "application/zip"); return null; }); break;
                case "ajustesTts": h.post(MainActivity.this::abrirAjustesTts); volta(id, true, null); break;
                default: volta(id, false, "ação desconhecida: " + acao);
            }
        }
    }

    // ------------------------------------------------------------------ ações

    private Object estado() throws Exception {
        android.content.SharedPreferences p = getSharedPreferences("orfeu", 0);
        String motor = "";
        try {
            motor = Settings.Secure.getString(getContentResolver(), "tts_default_synth");
        } catch (Exception e) { /* nada */ }
        return obj("versao", getPackageManager().getPackageInfo(getPackageName(), 0).versionName,
                "phonon", Phonon.disponivel(), "padrao", Vozes.padrao(this), "padraoEn", p.getString("padrao_en", ""),
                "hf", !p.getString("hf_token", "").isEmpty(), "gradium", !p.getString("gradium", "").isEmpty(),
                "motorDoSistema", getPackageName().equals(motor));
    }

    private Object catalogo() throws Exception {
        JSONArray l = new JSONArray();
        for (Catalogo.Modelo m : Catalogo.TODOS) {
            File d = Modelos.pasta(this, m);
            boolean b = Modelos.baixado(this, m);
            l.put(obj("id", m.id, "nome", m.nome, "motor", m.motor, "descricao", m.descricao, "mb", m.mb,
                    "baixado", b, "naFila", Baixar.naFila(m.id), "pct", m.id.equals(Baixar.atual) ? Baixar.pctAtual : -1,
                    "ocupa", b ? Math.round(Modelos.tamanho(d) / 1048576.0) : 0, "clona", m.clona,
                    "embutido", Modelos.embutido(this, m), "precisaToken", m.precisaToken, "precisaTexto", m.precisaTextoDaAmostra, "lingua", m.lingua,
                    "mistura", m.motor.equals("kokoro") || m.motor.equals("supertonic"),
                    "disponivel", !m.motor.equals("phonon") || Phonon.disponivel(),
                    "vozes", new JSONArray(prontas(m))));
        }
        return l;
    }

    private static List<JSONObject> prontas(Catalogo.Modelo m) {
        List<JSONObject> r = new java.util.ArrayList<>();
        for (String[] v : m.vozes) r.add(obj("nome", v[0], "falante", v[1]));
        return r;
    }

    private Object vozes() throws Exception {
        JSONArray r = new JSONArray();
        String padrao = Vozes.padrao(this), en = getSharedPreferences("orfeu", 0).getString("padrao_en", "");
        for (JSONObject v : Vozes.comoLista(this)) {
            Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
            JSONObject c = new JSONObject(v.toString());
            c.put("motorNome", m == null ? "?" : m.nome);
            c.put("pronta", m != null && Modelos.baixado(this, m));
            c.put("padrao", v.optString("id").equals(padrao));
            c.put("padraoEn", v.optString("id").equals(en));
            c.put("lingua", m == null ? "" : m.lingua);
            r.put(c);
        }
        return r;
    }

    /** A voz pelo id, ou a voz que veio na página (com os ajustes ainda não salvos). */
    private JSONObject vozDo(JSONObject x) throws Exception {
        if (x.has("voz")) return x.getJSONObject("voz");
        JSONObject v = Vozes.achar(this, x.getString("id"));
        if (v == null) throw new Exception("voz não encontrada");
        return v;
    }

    private void ouvir(JSONObject x) throws Exception {
        JSONObject v = vozDo(x);
        final AudioTrack[] t = {null};
        try {
            Motores.falar(this, v, x.optString("texto", "Olá! Esta é a minha voz."), 100, 100, (pcm, taxa) -> {
                if (t[0] == null) {
                    t[0] = novaTrilha(taxa);
                    tocando = t[0];
                    t[0].play();
                }
                if (tocando != t[0]) return false;
                byte[] b = Audio.pcm16(pcm);
                t[0].write(b, 0, b.length);
                return true;
            });
        } finally {
            if (t[0] != null) {
                if (tocando == t[0]) { try { t[0].stop(); Thread.sleep(150); } catch (Exception e) { /* nada */ } }
                t[0].release();
                if (tocando == t[0]) tocando = null;
            }
        }
    }

    private AudioTrack novaTrilha(int taxa) {
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(taxa).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(Math.max(AudioTrack.getMinBufferSize(taxa, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4, taxa))
                .build();
    }

    private void tocar(float[] x, int taxa) throws Exception {
        AudioTrack t = novaTrilha(taxa);
        tocando = t;
        t.play();
        byte[] b = Audio.pcm16(x);
        for (int o = 0; o < b.length && tocando == t; o += 8192) t.write(b, o, Math.min(8192, b.length - o));
        if (tocando == t) { t.stop(); Thread.sleep(150); tocando = null; }
        t.release();
    }

    private void pararDeTocar() {
        AudioTrack t = tocando;
        tocando = null;
        if (t != null) try { t.pause(); t.flush(); } catch (Exception e) { /* nada */ }
    }

    /** 0.6: figurinha com som: a voz fala o texto (ou um áudio escolhido) em cima da imagem. */
    private Object figurinha(JSONObject x) throws Exception {
        Audio.Som som;
        String amostra = x.optString("amostra", "");
        if (!amostra.isEmpty()) som = Audio.lerWav(new File(amostra));
        else som = falarTudo(vozDo(x), x.getString("texto"));
        if (som.amostras.length == 0) throw new Exception("o som ficou vazio");
        File img = new File(getCacheDir(), "figurinha-imagem");
        android.graphics.Bitmap b = Figurinha.desenhar(img.exists() ? img : null, x.optString("escrito", ""), x.optString("cor", "roxo"));
        File[] r = Figurinha.criar(new File(getFilesDir(), "saida"), "figurinha", b, som.amostras, som.taxa);
        b.recycle();
        String galeria = "";
        try {
            String marca = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(new java.util.Date());
            File v2 = new File(r[0].getParentFile(), "Figurinha Orfeu " + marca + ".mp4"), a2 = new File(r[1].getParentFile(), "Figurinha Orfeu " + marca + ".m4a");
            java.nio.file.Files.copy(r[0].toPath(), v2.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); java.nio.file.Files.copy(r[1].toPath(), a2.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Figurinha.paraGaleria(this, v2, true);
            Figurinha.paraGaleria(this, a2, false);
            v2.delete(); a2.delete();
            galeria = "ok";
        } catch (Exception e) { galeria = e.getMessage() == null ? "erro" : e.getMessage(); }
        return obj("segundos", Math.min(Figurinha.MAX_SEGUNDOS, som.segundos()), "cortou", som.segundos() > Figurinha.MAX_SEGUNDOS, "galeria", galeria);
    }

    private Audio.Som falarTudo(JSONObject v, String texto) throws Exception {
        final int[] taxa = {24000};
        final List<float[]> pedacos = new java.util.ArrayList<>();
        Motores.falar(this, v, texto, 100, 100, (pcm, t) -> { taxa[0] = t; pedacos.add(pcm); return true; });
        int n = 0;
        for (float[] p : pedacos) n += p.length;
        float[] tudo = new float[n];
        int o = 0;
        for (float[] p : pedacos) { System.arraycopy(p, 0, tudo, o, p.length); o += p.length; }
        return new Audio.Som(tudo, taxa[0]);
    }

    private Object salvarAudio(JSONObject x) throws Exception {
        JSONObject v = vozDo(x);
        java.io.ByteArrayOutputStream junto = new java.io.ByteArrayOutputStream();
        final int[] taxa = {24000};
        final List<float[]> pedacos = new java.util.ArrayList<>();
        Motores.falar(this, v, x.getString("texto"), 100, 100, (pcm, t) -> { taxa[0] = t; pedacos.add(pcm); return true; });
        int n = 0;
        for (float[] p : pedacos) n += p.length;
        float[] tudo = new float[n];
        int o = 0;
        for (float[] p : pedacos) { System.arraycopy(p, 0, tudo, o, p.length); o += p.length; }
        String nome = x.optString("arquivo", "orfeu").replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        if (nome.isEmpty()) nome = "orfeu";
        File f = new File(new File(getFilesDir(), "saida"), nome + ".wav");
        Audio.gravarWav(f, tudo, taxa[0]);
        compartilhar(f, "audio/wav");
        return obj("arquivo", f.getName(), "segundos", tudo.length / (float) taxa[0]);
    }

    private void compartilhar(File f, String tipo) {
        Uri u = FileProvider.getUriForFile(this, "br.orfeu.app.arquivos", f);
        Intent i = new Intent(Intent.ACTION_SEND).setType(tipo).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        h.post(() -> startActivity(Intent.createChooser(i, "Compartilhar")));
    }

    private void gravarComecar(String id) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROFONE);
            volta(id, false, "Permita o microfone e toque de novo.");
            return;
        }
        rodar(rede, id, () -> {
            if (gravador != null) try { gravador.parar(); } catch (Exception e) { /* nada */ }
            gravador = new Audio.Gravador();
            gravador.comecar();
            return null;
        });
    }

    private File novaAmostra(float[] x, int taxa) throws Exception {
        float[] y = Audio.preparar(x, taxa, 30);
        if (y.length < taxa * 3) throw new Exception("a amostra ficou com menos de 3 segundos de fala");
        File f = new File(new File(getFilesDir(), "amostras"), "a" + System.currentTimeMillis() + ".wav");
        Audio.gravarWav(f, y, taxa);
        return f;
    }

    private Object gravarParar(JSONObject x) throws Exception {
        if (gravador == null) throw new Exception("não estava gravando");
        float[] y = gravador.parar();
        int taxa = gravador.taxa;
        gravador = null;
        File f = novaAmostra(y, taxa);
        return obj("amostra", f.getAbsolutePath(), "segundos", Audio.lerWav(f).segundos());
    }

    private Object treinoParar(JSONObject x) throws Exception {
        if (gravador == null) throw new Exception("não estava gravando");
        float[] y = gravador.parar();
        int taxa = gravador.taxa;
        gravador = null;
        float[] z = Audio.preparar(y, taxa, 40);
        String problema = Treino.conferir(y, taxa);
        if (z.length < taxa / 2) problema = "não ouvi nada";
        if (!x.optBoolean("guardarMesmoAssim") && !problema.isEmpty()) return obj("problema", problema);
        Audio.gravarWav(Treino.wav(this, x.optString("voz", "minha-voz"), x.getInt("i")), z, taxa);
        return obj("problema", problema, "segundos", z.length / (float) taxa);
    }

    private Object clonar(JSONObject x) throws Exception {
        String metodo = x.getString("metodo"), nome = x.optString("nome", "Minha voz");
        String amostra = x.getString("amostra");
        JSONObject v = new JSONObject().put("id", Vozes.novoId()).put("nome", nome).put("ajustes", new JSONObject());
        if (metodo.equals("gradium")) {
            String falante = Gradium.clonar(this, new File(amostra), nome, x.optString("lingua", "pt"));
            String modelo = x.optString("modelo", "phonon40pt");
            v.put("modelo", modelo).put("falante", falante);
        } else {
            // a amostra fica guardada com a voz; o motor clona na hora de falar, sem internet
            File guardada = new File(new File(getFilesDir(), "clones"), v.getString("id") + ".wav");
            guardada.getParentFile().mkdirs();
            java.nio.file.Files.copy(new File(amostra).toPath(), guardada.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            v.put("modelo", metodo).put("falante", "0").put("amostra", guardada.getAbsolutePath());
            if (metodo.equals("zipvoice")) v.put("textoAmostra", x.optString("textoAmostra", ""));
        }
        Vozes.por(this, v);
        return v;
    }

    private Object gradiumBaixar(JSONObject x) throws Exception {
        String falante = Gradium.baixar(this, x.getString("uid"));
        JSONObject v = new JSONObject().put("id", Vozes.novoId()).put("nome", x.optString("nome", "Voz da Gradium"))
                .put("modelo", x.optString("modelo", "phonon40pt")).put("falante", falante).put("ajustes", new JSONObject());
        Vozes.por(this, v);
        return v;
    }

    private Object misturar(JSONObject x) throws Exception {
        Catalogo.Modelo m = Catalogo.achar(x.getString("modelo"));
        JSONArray s = x.getJSONArray("falantes"), p = x.getJSONArray("pesos");
        int[] sids = new int[s.length()];
        float[] pesos = new float[s.length()];
        for (int i = 0; i < sids.length; i++) { sids[i] = Integer.parseInt(s.getString(i)); pesos[i] = (float) p.getDouble(i); }
        int nova = Mistura.misturar(this, m, sids, pesos);
        JSONObject v = new JSONObject().put("id", Vozes.novoId()).put("nome", x.optString("nome", "Voz misturada"))
                .put("modelo", m.id).put("falante", String.valueOf(nova)).put("ajustes", new JSONObject()).put("mistura", true);
        Vozes.por(this, v);
        return v;
    }

    private void abrirAjustesTts() {
        try { startActivity(new Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
    }

    // ------------------------------------------------------------------ arquivos que chegam

    private String nomeDo(Uri u) {
        try (android.database.Cursor c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception e) { /* nada */ }
        String s = u.getLastPathSegment();
        return s == null ? "" : s.substring(s.lastIndexOf('/') + 1);
    }

    /** Um card de voz do Phonon? (pelo nome ou pelos primeiros bytes) */
    private boolean ehVozPhonon(Uri u, String tipo) {
        if (nomeDo(u).toLowerCase(java.util.Locale.ROOT).endsWith(".safetensors")) return true;
        if (tipo != null && (tipo.startsWith("audio/") || tipo.startsWith("video/"))) return false;
        try (java.io.InputStream in = getContentResolver().openInputStream(u)) {
            byte[] b = new byte[16];
            int n = in.read(b);
            return n == 16 && b[8] == '{' && b[6] == 0 && b[7] == 0;
        } catch (Exception e) { return false; }
    }

    /** Um pacote de vozes do Orfeu (.orfeu, um zip)? */
    private boolean ehPacote(Uri u) {
        String n = nomeDo(u).toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".orfeu")) return true;
        try (java.io.InputStream in = getContentResolver().openInputStream(u)) {
            byte[] b = new byte[4];
            return in.read(b) == 4 && Pacote.parece(b);
        } catch (Exception e) { return false; }
    }

    /** Card do Phonon vira voz na hora; pacote de vozes devolve a lista para a pessoa escolher. */
    private JSONObject importarVoz(Uri u) throws Exception {
        if (ehPacote(u)) {
            try (java.io.InputStream in = getContentResolver().openInputStream(u)) { return new JSONObject().put("pacote", Pacote.abrir(this, in)); }
        }
        try (java.io.InputStream in = getContentResolver().openInputStream(u)) {
            return VozPhonon.importar(this, VozPhonon.ler(in, 50 << 20), nomeDo(u));
        }
    }

    private void receberCompartilhado(Intent i) {
        if (i == null) return;
        Uri u = null;
        if (Intent.ACTION_SEND.equals(i.getAction())) u = i.getParcelableExtra(Intent.EXTRA_STREAM);
        else if (Intent.ACTION_VIEW.equals(i.getAction())) u = i.getData();
        if (u == null) return;
        final Uri uri = u;
        final String tipo = i.getType();
        rede.execute(() -> {
            try {
                boolean somOuVideo = tipo != null && (tipo.startsWith("audio/") || tipo.startsWith("video/"));
                if (!somOuVideo && ehPacote(uri)) {
                    try (java.io.InputStream in = getContentResolver().openInputStream(uri)) { evento("pacote", Pacote.abrir(this, in)); }
                    return;
                }
                if (ehVozPhonon(uri, tipo)) {
                    JSONObject v = importarVoz(uri);
                    evento("voz", v);
                    return;
                }
                Audio.Som s = Audio.abrir(this, uri, 24000);
                File f = novaAmostra(s.amostras, s.taxa);
                evento("amostra", obj("amostra", f.getAbsolutePath(), "segundos", Audio.lerWav(f).segundos()));
            } catch (Exception e) { evento("erro", obj("texto", "Não consegui abrir o arquivo: " + e.getMessage())); }
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == SALVAR) {
            File f = paraSalvar;
            paraSalvar = null;
            if (res != RESULT_OK || data == null || data.getData() == null || f == null) { evento("aviso", obj("texto", "Não salvou.")); return; }
            Uri destino = data.getData();
            rede.execute(() -> {
                try (java.io.InputStream in = new java.io.FileInputStream(f); java.io.OutputStream o = getContentResolver().openOutputStream(destino)) {
                    byte[] b = new byte[1 << 16]; int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                    evento("aviso", obj("texto", "Pacote salvo: " + nomeDo(destino) + "."));
                } catch (Exception e) { evento("erro", obj("texto", "Não consegui salvar: " + e.getMessage())); }
            });
            return;
        }
        if (req == FIGURA && pedidoArquivo != null) {
            String fid = pedidoArquivo;
            pedidoArquivo = null;
            if (res != RESULT_OK || data == null || data.getData() == null) { volta(fid, false, "nenhuma imagem escolhida"); return; }
            Uri fu = data.getData();
            rodar(rede, fid, () -> {
                try (java.io.InputStream in = getContentResolver().openInputStream(fu); java.io.OutputStream o = new java.io.FileOutputStream(new File(getCacheDir(), "figurinha-imagem"))) {
                    byte[] b = new byte[1 << 16]; int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                }
                return obj("nome", nomeDo(fu));
            });
            return;
        }
        if ((req != ABRIR_AUDIO && req != ABRIR_VOZ) || pedidoArquivo == null) return;
        String id = pedidoArquivo;
        pedidoArquivo = null;
        if (res != RESULT_OK || data == null || data.getData() == null) { volta(id, false, "nenhum arquivo escolhido"); return; }
        Uri u = data.getData();
        if (req == ABRIR_VOZ) { rodar(rede, id, () -> importarVoz(u)); return; }
        rodar(rede, id, () -> {
            Audio.Som s = Audio.abrir(this, u, 24000);
            File f = novaAmostra(s.amostras, s.taxa);
            return obj("amostra", f.getAbsolutePath(), "segundos", Audio.lerWav(f).segundos());
        });
    }
}

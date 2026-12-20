package br.cenafalada.app;

import android.content.ContentValues;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Áudio sozinho: gravar a voz (narração), ouvir sabendo a posição exata (para marcar quando cada foto entra)
 * e tirar o som de um vídeo. Os arquivos ficam em audios/ (pasta do app) e uma cópia vai para Música/Linear Video.
 */
final class Audio {
    private final MainActivity tela;
    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaRecorder gravador;
    private File gravando;
    private long comecou, pausadoEm, tempoPausado;
    private int pico;
    private MediaPlayer tocador;
    private Transformer extrator;

    Audio(MainActivity tela) { this.tela = tela; }

    private File pasta() {
        File p = new File(tela.getExternalFilesDir(null), "audios");
        if (!p.exists() && !p.mkdirs()) p = tela.getFilesDir();
        return p;
    }

    // ---------- gravar ----------

    /** Começa a gravar a voz. Devolve "" ou o motivo do erro. */
    String gravar() {
        try {
            parar(false);
            gravando = new File(pasta(), "voz-" + System.currentTimeMillis() + ".m4a");
            MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(tela) : new MediaRecorder();
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setAudioSamplingRate(48000);
            r.setAudioEncodingBitRate(160_000);
            r.setAudioChannels(1);
            r.setOutputFile(gravando.getAbsolutePath());
            r.prepare();
            r.start();
            gravador = r;
            comecou = System.currentTimeMillis(); pausadoEm = 0; tempoPausado = 0; pico = 0;
            medir();
            return "";
        } catch (Exception e) {
            gravador = null;
            return "Não consegui gravar: " + e.getMessage();
        }
    }

    private void medir() {
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (gravador == null) return;
                try {
                    int a = gravador.getMaxAmplitude();
                    pico = Math.max(pico, a);
                    if (pausadoEm == 0) tela.js("window.nivelVoz && window.nivelVoz(" + Math.round(a / 327.67) + ")");
                } catch (Exception e) { /* parado */ }
                h.postDelayed(this, 250);
            }
        }, 250);
    }

    boolean gravandoVoz() { return gravador != null; }

    boolean pausar() {
        if (gravador == null || pausadoEm != 0) return false;
        try { gravador.pause(); pausadoEm = System.currentTimeMillis(); return true; } catch (Exception e) { return false; }
    }

    boolean continuar() {
        if (gravador == null || pausadoEm == 0) return false;
        try { gravador.resume(); tempoPausado += System.currentTimeMillis() - pausadoEm; pausadoEm = 0; return true; } catch (Exception e) { return false; }
    }

    long tempoGravado() {
        if (gravador == null) return 0;
        long agora = pausadoEm != 0 ? pausadoEm : System.currentTimeMillis();
        return agora - comecou - tempoPausado;
    }

    /** Termina. guardar: true responde window.vozGravada(json {caminho, nome, duracao, pico (0 a 100), galeria} ou {erro}). */
    void parar(boolean guardar) {
        MediaRecorder r = gravador;
        gravador = null;
        if (r == null) return;
        String erro = "";
        try { r.stop(); } catch (Exception e) { erro = "a gravação ficou curta demais ou falhou"; }
        r.release();
        if (!guardar) { if (gravando != null) gravando.delete(); return; }
        File f = gravando;
        final String erroFinal = erro;
        new Thread(() -> {
            JSONObject o = new JSONObject();
            try {
                if (!erroFinal.isEmpty() || f == null || !f.exists() || f.length() < 1000) throw new Exception(erroFinal.isEmpty() ? "a gravação ficou vazia" : erroFinal);
                o.put("caminho", f.getAbsolutePath()).put("nome", f.getName()).put("duracao", duracao(f.getAbsolutePath())).put("pico", Math.round(pico / 327.67));
                try { o.put("galeria", naPastaMusica(f, f.getName()).toString()); } catch (Exception e) { o.put("avisoGaleria", String.valueOf(e.getMessage())); }
            } catch (Exception e) {
                try { o = new JSONObject().put("erro", "Não consegui guardar a gravação: " + e.getMessage()); } catch (Exception ignorado) { /* nada */ }
            }
            tela.js("window.vozGravada && window.vozGravada(" + JSONObject.quote(o.toString()) + ")");
        }).start();
    }

    // ---------- ouvir ----------

    /** Toca de desdeMs em diante. Devolve "" ou o erro. Fim: window.audioAcabou(). */
    String tocar(String uri, long desdeMs, float volume) {
        try {
            pararDeTocar();
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(tela, Midia.uri(uri));
            m.prepare();
            m.setVolume(volume, volume);
            if (desdeMs > 0) m.seekTo((int) desdeMs);
            m.setOnCompletionListener(mp -> tela.js("window.audioAcabou && window.audioAcabou()"));
            m.start();
            tocador = m;
            return "";
        } catch (Exception e) {
            return "Não consegui tocar: " + e.getMessage();
        }
    }

    /** Posição de agora em ms (-1 se não está tocando nada). */
    long posicao() {
        try { return tocador == null ? -1 : tocador.getCurrentPosition(); } catch (Exception e) { return -1; }
    }

    boolean tocando() { try { return tocador != null && tocador.isPlaying(); } catch (Exception e) { return false; } }

    void pausarTocar() { try { if (tocador != null && tocador.isPlaying()) tocador.pause(); } catch (Exception e) { /* nada */ } }

    void continuarTocar() { try { if (tocador != null) tocador.start(); } catch (Exception e) { /* nada */ } }

    void pularPara(long ms) { try { if (tocador != null) tocador.seekTo((int) Math.max(0, ms)); } catch (Exception e) { /* nada */ } }

    void pararDeTocar() {
        MediaPlayer m = tocador;
        tocador = null;
        if (m != null) try { m.stop(); m.release(); } catch (Exception e) { m.release(); }
    }

    // ---------- tirar o som de um vídeo ----------

    /**
     * O som de um vídeo vira um arquivo de áudio (AAC em .m4a), em audios/ e em Música/Linear Video.
     * Resposta: window.audioExtraido(id, json {caminho, nome, duracao, galeria}, erro); andamento em window.extraindo(id, pct).
     */
    void extrair(String id, String uri, String nome) {
        h.post(() -> {
            if (extrator != null) { responder(id, null, "Já estou tirando o som de outro vídeo."); return; }
            try {
                String base = (nome == null || nome.isEmpty() ? "audio" : nome.replaceAll("\\.[^.]+$", "")).replaceAll("[\\\\/:*?\"<>|]", "-").trim();
                if (base.isEmpty()) base = "audio";
                File saida = new File(pasta(), base + " (som) " + System.currentTimeMillis() % 100000 + ".m4a");
                EditedMediaItem item = new EditedMediaItem.Builder(MediaItem.fromUri(Midia.uri(uri))).setRemoveVideo(true).build();
                extrator = new Transformer.Builder(tela)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(new Transformer.Listener() {
                            @Override public void onCompleted(Composition c, ExportResult r) {
                                extrator = null;
                                new Thread(() -> {
                                    try {
                                        JSONObject o = new JSONObject().put("caminho", saida.getAbsolutePath()).put("nome", saida.getName()).put("duracao", duracao(saida.getAbsolutePath()));
                                        try { o.put("galeria", naPastaMusica(saida, saida.getName()).toString()); } catch (Exception e) { o.put("avisoGaleria", String.valueOf(e.getMessage())); }
                                        responder(id, o, "");
                                    } catch (Exception e) { responder(id, null, String.valueOf(e.getMessage())); }
                                }).start();
                            }
                            @Override public void onError(Composition c, ExportResult r, ExportException e) {
                                extrator = null;
                                saida.delete();
                                String m = String.valueOf(e.getMessage());
                                responder(id, null, m.toLowerCase(java.util.Locale.ROOT).contains("audio") || m.toLowerCase(java.util.Locale.ROOT).contains("track") ? "esse vídeo parece não ter som (" + m + ")" : m);
                            }
                        })
                        .build();
                extrator.start(item, saida.getAbsolutePath());
                acompanhar(id);
            } catch (Exception e) {
                extrator = null;
                responder(id, null, String.valueOf(e.getMessage()));
            }
        });
    }

    private void acompanhar(String id) {
        ProgressHolder ph = new ProgressHolder();
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (extrator == null) return;
                if (extrator.getProgress(ph) == Transformer.PROGRESS_STATE_AVAILABLE)
                    tela.js("window.extraindo && window.extraindo(" + JSONObject.quote(id) + "," + ph.progress + ")");
                h.postDelayed(this, 1000);
            }
        }, 1000);
    }

    private void responder(String id, JSONObject o, String erro) {
        tela.js("window.audioExtraido && window.audioExtraido(" + JSONObject.quote(id) + "," + JSONObject.quote(o == null ? "" : o.toString()) + "," + JSONObject.quote(erro == null ? "" : erro) + ")");
    }

    // ---------- utilidades ----------

    long duracao(String caminho) {
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(tela, Midia.uri(caminho));
            String d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? 0 : Long.parseLong(d);
        } catch (Exception e) { return 0; }
        finally { try { r.release(); } catch (Exception e) { /* nada */ } }
    }

    /** Cópia em Música/Linear Video, para achar em outros apps. */
    private Uri naPastaMusica(File f, String nome) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Audio.Media.DISPLAY_NAME, nome);
        v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4");
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Linear Video");
            v.put(MediaStore.Audio.Media.IS_PENDING, 1);
            colecao = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File p = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Linear Video");
            if (!p.exists()) p.mkdirs();
            v.put(MediaStore.Audio.Media.DATA, new File(p, nome).getAbsolutePath());
            colecao = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        }
        Uri u = tela.getContentResolver().insert(colecao, v);
        if (u == null) throw new Exception("o Android não criou o arquivo");
        try (InputStream in = new FileInputStream(f); OutputStream out = tela.getContentResolver().openOutputStream(u)) {
            if (out == null) throw new Exception("o Android não abriu o arquivo");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues fim = new ContentValues();
            fim.put(MediaStore.Audio.Media.IS_PENDING, 0);
            tela.getContentResolver().update(u, fim, null, null);
        }
        return u;
    }

    void fechar() { parar(false); pararDeTocar(); }
}

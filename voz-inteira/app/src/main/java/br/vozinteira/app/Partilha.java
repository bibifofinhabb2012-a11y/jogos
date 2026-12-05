package br.vozinteira.app;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Base64;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebView;

/**
 * Compartilhar o som de outros apps (música, vídeo, áudio) na ligação, Android 10 ou mais novo.
 * O Android só deixa captar sons do tipo mídia, jogo ou desconhecido, de apps que permitem:
 * ligações, TalkBack, notificações e apps com proteção de cópia ficam de fora.
 * O som vai para a página em pedaços de 40 ms (PCM 16 bits, 48 kHz, estéreo, em base64),
 * por um canal de mensagens da WebView; a página mistura com o microfone.
 */
final class Partilha {
    private Partilha() {}

    static final int TAXA = 48000, QUADROS = 1920; // 40 ms
    static volatile boolean ativa;
    private static MediaProjection projecao;
    private static AudioRecord gravador;
    private static Thread linha;
    private static WebMessagePort porta;
    private static final Handler h = new Handler(Looper.getMainLooper());

    static boolean possivel() { return Build.VERSION.SDK_INT >= 29; }

    static Intent pedido(Context c) {
        MediaProjectionManager m = (MediaProjectionManager) c.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        // no Android 14 em diante, já pede a tela inteira (com um app só, o som dos outros não vem)
        if (Build.VERSION.SDK_INT >= 34) return m.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay());
        return m.createScreenCaptureIntent();
    }

    /** Chamado depois que a pessoa autorizou. Devolve vazio se começou, ou o motivo. */
    static String iniciar(MainActivity tela, int codigo, Intent dados) {
        if (!possivel()) return "Precisa de Android 10 ou mais novo.";
        if (Escuta.atual == null) return "O serviço do app não está rodando.";
        parar();
        try {
            // o Android exige o serviço em primeiro plano do tipo projeção antes de começar
            Escuta.compartilhando = true;
            Escuta.atual.primeiroPlano();
            MediaProjectionManager m = (MediaProjectionManager) tela.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projecao = m.getMediaProjection(codigo, dados);
            if (projecao == null) { parar(); return "O Android não liberou a captura."; }
            projecao.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() {
                    if (!ativa) return;
                    parar();
                    tela.js("window.partilhaAcabou && window.partilhaAcabou('o Android encerrou o compartilhamento')");
                }
            }, h);
            AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(projecao)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .excludeUid(Process.myUid()) // nunca o próprio app (a voz da outra pessoa voltaria para ela)
                    .build();
            AudioFormat f = new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(TAXA).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build();
            int min = AudioRecord.getMinBufferSize(TAXA, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            gravador = new AudioRecord.Builder().setAudioFormat(f)
                    .setBufferSizeInBytes(Math.max(min * 2, QUADROS * 4 * 4))
                    .setAudioPlaybackCaptureConfig(cfg).build();
            if (gravador.getState() != AudioRecord.STATE_INITIALIZED) { parar(); return "Não consegui abrir a captura de som."; }

            WebView web = tela.web;
            if (web == null) { parar(); return "A página não está aberta."; }
            WebMessagePort[] canal = web.createWebMessageChannel();
            porta = canal[0];
            web.postWebMessage(new WebMessage("partilha", new WebMessagePort[]{canal[1]}), Uri.parse("*"));

            gravador.startRecording();
            ativa = true;
            linha = new Thread(Partilha::gravar, "partilha");
            linha.setPriority(Thread.MAX_PRIORITY);
            linha.start();
            return "";
        } catch (SecurityException e) {
            parar();
            return "O Android não deu permissão: " + e.getMessage();
        } catch (Exception e) {
            parar();
            return "Não consegui começar: " + e.getMessage();
        }
    }

    private static void gravar() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
        short[] amostras = new short[QUADROS * 2];
        byte[] bytes = new byte[amostras.length * 2];
        while (ativa) {
            AudioRecord g = gravador;
            if (g == null) break;
            int n = 0;
            while (ativa && n < amostras.length) {
                int r = g.read(amostras, n, amostras.length - n);
                if (r <= 0) { n = -1; break; }
                n += r;
            }
            if (n <= 0) break;
            for (int i = 0; i < amostras.length; i++) {
                bytes[2 * i] = (byte) amostras[i];
                bytes[2 * i + 1] = (byte) (amostras[i] >> 8);
            }
            String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
            h.post(() -> { WebMessagePort p = porta; if (p != null && ativa) { try { p.postMessage(new WebMessage(b64)); } catch (Exception e) { /* página fechou */ } } });
        }
    }

    static synchronized void parar() {
        ativa = false;
        try { if (gravador != null) { gravador.stop(); gravador.release(); } } catch (Exception e) { /* nada */ }
        gravador = null;
        try { if (projecao != null) projecao.stop(); } catch (Exception e) { /* nada */ }
        projecao = null;
        WebMessagePort p = porta; porta = null;
        if (p != null) h.post(() -> { try { p.close(); } catch (Exception e) { /* nada */ } });
        if (Escuta.compartilhando) {
            Escuta.compartilhando = false;
            if (Escuta.atual != null) Escuta.atual.primeiroPlano();
        }
    }
}

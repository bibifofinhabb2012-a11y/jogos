package br.vozinteira.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

import org.json.JSONObject;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Métodos que a página chama pelo objeto window.Android. */
public class Ponte {
    private final MainActivity tela;

    Ponte(MainActivity tela) { this.tela = tela; }

    /** A página guarda aqui o meu canal e a lista de contatos (id -> nome), que o serviço usa com o app fechado. */
    @JavascriptInterface
    public void configurar(String meuId, String contatosJson) {
        Escuta.prefs(tela).edit().putString("meuId", meuId).putString("contatos", contatosJson).apply();
        Escuta.iniciar(tela);
    }

    @JavascriptInterface
    public String pendentes() { return Escuta.pegarFila(); }

    @JavascriptInterface
    public String acaoInicial() { return tela.pegarAcao(); }

    /** Manda um recado; a resposta chega por window.enviado(id, erro), erro vazio quando deu certo. */
    @JavascriptInterface
    public void enviar(String id, String topico, String texto) {
        new Thread(() -> {
            String erro = Escuta.enviar(topico, texto);
            tela.js("window.enviado && window.enviado(" + JSONObject.quote(id) + "," + JSONObject.quote(erro) + ")");
        }).start();
    }

    @JavascriptInterface
    public void tocar(boolean ligado) {
        if (ligado) Escuta.tocarToque(tela); else Escuta.pararToque();
        if (!ligado) Escuta.cancelarNotificacao(tela, Escuta.NOTIF_CHAMADA);
    }

    @JavascriptInterface
    public void emLigacao(boolean ligado, String nome) {
        Escuta.cidTocando = null;
        Escuta.mudarLigacao(tela, ligado, nome);
        if (!ligado) modoAudio("normal");
    }

    /**
     * "musica": modo normal do Android, som como mídia (fone ou alto-falante), sem caminho de voz.
     * "chamada": modo de comunicação, como uma ligação comum (auricular ou viva-voz).
     */
    @JavascriptInterface
    public void modoAudio(String modo) {
        tela.runOnUiThread(() -> {
            AudioManager am = tela.audio();
            if (am == null) return;
            if ("chamada".equals(modo)) am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            else { am.setMode(AudioManager.MODE_NORMAL); limparDispositivo(am); }
        });
    }

    @JavascriptInterface
    @SuppressWarnings("deprecation")
    public void altoFalante(boolean ligado) {
        tela.runOnUiThread(() -> {
            AudioManager am = tela.audio();
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= 31) {
                if (!ligado) { limparDispositivo(am); return; }
                for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                    if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { am.setCommunicationDevice(d); return; }
                }
            } else {
                am.setSpeakerphoneOn(ligado);
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void limparDispositivo(AudioManager am) {
        if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice(); else am.setSpeakerphoneOn(false);
    }

    @JavascriptInterface
    public boolean temMicrofone() { return tela.temMicrofone(); }

    /** Se o Android fechou a página alguma vez, diz quando e por quê (e limpa o registro). */
    @JavascriptInterface
    public String paginaMorreu() {
        android.content.SharedPreferences p = Escuta.prefs(tela);
        long t = p.getLong("paginaMorreu", 0);
        if (t == 0) return "";
        String por = p.getString("paginaMorreuPor", "");
        p.edit().remove("paginaMorreu").remove("paginaMorreuPor").apply();
        return t + "|" + por;
    }

    @JavascriptInterface
    public void pedirMicrofone() { tela.pedirMicrofone(); }

    // ---------- Bateria ----------

    @JavascriptInterface
    public boolean bateriaLivre() {
        if (Build.VERSION.SDK_INT < 23) return true;
        PowerManager pm = (PowerManager) tela.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(tela.getPackageName());
    }

    /** Pede ao Android para não pôr o app para dormir; sem isso, ligações podem não tocar com o celular parado. */
    @JavascriptInterface
    public void liberarBateria() {
        tela.runOnUiThread(() -> {
            try {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + tela.getPackageName()));
                tela.startActivity(i);
            } catch (Exception e) {
                try { tela.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception ignorado) { /* nada */ }
            }
        });
    }

    // ---------- Área de transferência e compartilhar ----------

    @JavascriptInterface
    public String colar() {
        FutureTask<String> ler = new FutureTask<>(() -> {
            ClipboardManager cm = (ClipboardManager) tela.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) return "";
            CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(tela);
            return t == null ? "" : t.toString();
        });
        tela.runOnUiThread(ler);
        try { return ler.get(3, TimeUnit.SECONDS); } catch (Exception e) { return ""; }
    }

    @JavascriptInterface
    public void copiar(String texto) {
        tela.runOnUiThread(() -> {
            ClipboardManager cm = (ClipboardManager) tela.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Código do Voz Inteira", texto));
        });
    }

    @JavascriptInterface
    public void compartilhar(String texto) {
        tela.runOnUiThread(() -> {
            Intent envio = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Meu código do Voz Inteira")
                    .putExtra(Intent.EXTRA_TEXT, texto);
            try { tela.startActivity(Intent.createChooser(envio, "Mandar meu código")); } catch (Exception e) { /* nada */ }
        });
    }

    @JavascriptInterface
    public void manterTela(boolean ligada) { tela.manterTela(ligada); }
}

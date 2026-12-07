package br.vozinteira.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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

    /** {bloqueados: [ids], estranhos: bool}: o serviço não toca para bloqueados nem, se desligado, para quem não é contato. */
    @JavascriptInterface
    public void regras(String json) { Escuta.prefs(tela).edit().putString("regras", json).apply(); }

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
     * "normal": fim da ligação, devolve o áudio do celular como estava.
     * O modo fica vigiado durante a ligação (ver Som).
     */
    @JavascriptInterface
    public void modoAudio(String modo) { Som.definir(tela, modo); }

    @JavascriptInterface
    public void altoFalante(boolean ligado) { Som.altoFalante(tela, ligado); }

    /** Troca o microfone; a resposta chega por window.microfoneTrocado(foneAtivo). */
    @JavascriptInterface
    public void microfone(String qual) {
        Som.microfoneDoFone(tela, "fone".equals(qual), () -> tela.js("window.microfoneTrocado && window.microfoneTrocado(" + Som.foneAtivo() + ")"));
    }

    // ---------- Compartilhar o som de outros apps ----------

    @JavascriptInterface
    public boolean partilhaPossivel() { return Partilha.possivel(); }

    @JavascriptInterface
    public void compartilharSom() { tela.pedirCaptura(); }

    @JavascriptInterface
    public void pararPartilha() { Partilha.parar(); }

    @JavascriptInterface
    public boolean temFoneBluetooth() { return Som.temFoneBluetooth(tela); }

    @JavascriptInterface
    public int correcoesDeAudio() { return Som.correcoes; }

    /** Porcentagem da bateria agora, ou -1. */
    @JavascriptInterface
    public int bateria() {
        try {
            android.os.BatteryManager b = (android.os.BatteryManager) tela.getSystemService(Context.BATTERY_SERVICE);
            return b.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        } catch (Exception e) { return -1; }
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

    /** Cópia de segurança: a pessoa escolhe onde guardar; resposta em window.arquivoGuardado(erro). */
    @JavascriptInterface
    public void guardarArquivo(String nome, String texto) { tela.guardarArquivo(nome, texto); }

    /** Abre um arquivo de cópia; resposta em window.arquivoAberto(texto, erro). */
    @JavascriptInterface
    public void abrirArquivo() { tela.abrirArquivo(); }

    /** Manda um texto por outro app (a si mesmo por e-mail ou mensagem, por exemplo). */
    @JavascriptInterface
    public void mandarTexto(String assunto, String texto) {
        tela.runOnUiThread(() -> {
            Intent envio = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, assunto).putExtra(Intent.EXTRA_TEXT, texto);
            try { tela.startActivity(Intent.createChooser(envio, assunto)); } catch (Exception e) { /* nada */ }
        });
    }

    /** Mensagem do chat que a página já abriu: avisa com o texto, se o app não estiver na frente. */
    @JavascriptInterface
    public void notificarMensagem(String contatoId, String nome, String texto) {
        if (MainActivity.visivel) return;
        Escuta.avisoDeMensagem(tela, contatoId, nome, texto);
    }

    @JavascriptInterface
    public void limparAvisoMensagem(String contatoId) { Escuta.cancelarNotificacao(tela, Escuta.notifMensagem(contatoId)); }

    @JavascriptInterface
    public String versao() {
        try { return tela.getPackageManager().getPackageInfo(tela.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }
}

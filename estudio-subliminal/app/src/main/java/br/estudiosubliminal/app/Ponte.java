package br.estudiosubliminal.app;

import android.content.ClipboardManager;
import android.content.Context;
import android.webkit.JavascriptInterface;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Métodos que a página chama pelo objeto window.Android. */
public class Ponte {
    private final MainActivity tela;

    Ponte(MainActivity tela) { this.tela = tela; }

    // Voz do aparelho

    @JavascriptInterface
    public boolean vozPronta() { return tela.fala.pronto(); }

    @JavascriptInterface
    public String vozes() { return tela.fala.vozes(); }

    @JavascriptInterface
    public boolean sintetizar(String id, String texto, String voz, float velocidade, float tom) {
        return tela.fala.sintetizar(id, texto, voz, velocidade, tom);
    }

    @JavascriptInterface
    public void falar(String texto, String voz, float velocidade, float tom) { tela.fala.falar(texto, voz, velocidade, tom); }

    @JavascriptInterface
    public void pararFala() { tela.fala.parar(); }

    /** Voz neural do Gemini; a resposta chega por vozPronta ou vozErro. */
    @JavascriptInterface
    public void gemini(String id, String chave, String modelo, String voz, String estilo, String texto) {
        Gemini.sintetizar(tela, id, chave, modelo, voz, estilo, texto);
    }

    /** Lê a área de transferência (para colar a chave do Gemini). */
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

    // Exportação

    @JavascriptInterface
    public boolean podeSalvar() { return tela.podeSalvar(); }

    @JavascriptInterface
    public void pedirArmazenamento() { tela.pedirArmazenamento(); }

    @JavascriptInterface
    public String exportarComecar(String nome, String formato, int taxa, int canais) {
        return tela.exportador.comecar(nome, formato, taxa, canais);
    }

    @JavascriptInterface
    public String exportarBloco(String b64) { return tela.exportador.bloco(b64); }

    @JavascriptInterface
    public String exportarTerminar() { return tela.exportador.terminar(); }

    @JavascriptInterface
    public void exportarCancelar() { tela.exportador.cancelar(); }

    @JavascriptInterface
    public boolean abrirExportado() { return tela.exportador.abrir(); }

    @JavascriptInterface
    public boolean compartilharExportado() { return tela.exportador.compartilhar(); }

    @JavascriptInterface
    public void manterTela(boolean ligada) { tela.manterTela(ligada); }
}

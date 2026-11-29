package br.estudiosubliminal.app;

import android.webkit.JavascriptInterface;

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

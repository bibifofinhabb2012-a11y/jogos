package br.aventuras.app.motor;

import java.util.List;

/** O que o jogo respondeu a um comando. */
public final class Resposta {
    public final String texto;
    public final List<String> sons;
    /** Verdadeiro se a pessoa saiu do lugar onde estava. */
    public final boolean mudouDeLugar;

    Resposta(String texto, List<String> sons, boolean mudouDeLugar) {
        this.texto = texto;
        this.sons = sons;
        this.mudouDeLugar = mudouDeLugar;
    }
}

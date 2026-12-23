package br.aventuras.app.motor;

/** Uma ação que faz sentido no lugar: o rótulo que a pessoa ouve e o comando que ela digitaria. */
public final class Acao {
    public final String rotulo;
    public final String comando;

    public Acao(String rotulo, String comando) {
        this.rotulo = rotulo;
        this.comando = comando;
    }
}

package br.aventuras.app;

import android.app.Application;

import br.aventuras.app.motor.Roteiro;

/** Liga o leitor de roteiros aos arquivos do app antes de qualquer tela. */
public class Aplicativo extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Roteiro.biblioteca = id -> Roteiros.abre(this, id);
    }
}

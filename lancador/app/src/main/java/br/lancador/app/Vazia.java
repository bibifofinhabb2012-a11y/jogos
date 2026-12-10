package br.lancador.app;

import android.app.Activity;
import android.os.Bundle;

/** 2.2: janela que fecha na hora. Serve só para o bloco dos ajustes rápidos recolher o painel e devolver a tela ao app de antes. */
public class Vazia extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); finish(); overridePendingTransition(0, 0); }
}

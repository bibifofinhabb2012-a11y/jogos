package br.recadofalado.app;

import android.app.Activity;
import android.os.Bundle;

public class MainActivity extends Activity {
    private Voz voz;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        voz = new Voz(this);
        Tela t = new Tela(this, "Os recados chegam do computador, pelo botão Recado falado do Poco Wifi.");
        t.botao("Testar a voz", () -> voz.falar("Este é um recado de teste."));
    }

    @Override
    protected void onDestroy() {
        voz.fechar();
        super.onDestroy();
    }
}

package br.recadofalado.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import java.nio.charset.StandardCharsets;

/** Recebe o recado do computador, mostra e fala. Fecha sozinha depois de um minuto. */
public class RecadoActivity extends Activity {
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private Voz voz;
    private Tela tela;
    private String recado = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        voz = new Voz(this);
        tela = new Tela(this, "");
        tela.botao("Ouvir de novo", () -> voz.falar(recado));
        tela.botao("Entendi", this::finish);
        mostrar(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        mostrar(i);
    }

    private void mostrar(Intent i) {
        try {
            recado = new String(Base64.decode(i.getStringExtra("b64"), Base64.DEFAULT), StandardCharsets.UTF_8).trim();
        } catch (RuntimeException e) {
            recado = "";
        }
        if (recado.isEmpty()) { finish(); return; }
        tela.texto.setText(recado);
        voz.falar(recado);
        relogio.removeCallbacksAndMessages(null);
        relogio.postDelayed(this::finish, 60_000);
    }

    @Override
    protected void onDestroy() {
        relogio.removeCallbacksAndMessages(null);
        voz.fechar();
        super.onDestroy();
    }
}

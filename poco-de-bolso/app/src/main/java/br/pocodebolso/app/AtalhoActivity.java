package br.pocodebolso.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

/** Atalho da tela inicial: roda a rotina e some. O resultado vai em aviso rápido, que o TalkBack lê. */
public class AtalhoActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final android.content.Context c = getApplicationContext();
        final JSONObject r = Rotinas.achar(c, getIntent().getStringExtra("id"));
        final Handler h = new Handler(Looper.getMainLooper());
        final Tela.Aceita<String> fala = s -> h.post(() -> Toast.makeText(c, s, Toast.LENGTH_LONG).show());
        if (r == null) { fala.aceitar("Essa rotina não existe mais."); finish(); return; }
        new Thread(() -> { for (int i = 0; i < 15 && !Shell.pronto() && Shell.instalado(c); i++) Shell.dormir(100); fala.aceitar(Rotinas.rodar(c, r, fala)); }).start();
        finish();
    }
}

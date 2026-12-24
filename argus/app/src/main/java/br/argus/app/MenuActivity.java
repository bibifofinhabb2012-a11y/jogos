package br.argus.app;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Aberta pelo botão de acessibilidade no meio do teste. A captura já foi feita antes de ela aparecer. */
public final class MenuActivity extends Activity {
    static volatile boolean aberto;
    private boolean resolvido;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        aberto = true;
        Visual vi = new Visual(this);
        LinearLayout c = vi.coluna();
        c.addView(vi.titulo("Teste de " + OlhoService.nomeEmTeste, 26));
        c.addView(vi.texto("A tela do app já foi capturada. A nota é opcional.", 17, vi.suave));
        EditText nota = vi.campo("O que aconteceu?");
        c.addView(nota);
        c.addView(vi.botao("Marcar problema", true, () -> resolver(true, nota.getText().toString(), false)));
        c.addView(vi.botao("Voltar sem marcar", false, () -> resolver(false, "", false)));
        c.addView(vi.botao("Terminar teste", false, () -> resolver(false, "", true)));
        ScrollView s = new ScrollView(this);
        s.addView(c);
        vi.mostrar(s);
    }

    private void resolver(boolean marca, String nota, boolean termina) {
        if (resolvido) return;
        resolvido = true;
        OlhoService s = OlhoService.eu;
        if (s != null) {
            s.doMenu(marca, nota);
            if (termina) s.pedir(s::terminar);
        }
        finish();
    }

    @Override protected void onStop() {
        super.onStop();
        if (isChangingConfigurations()) return;
        resolver(false, "", false); // saiu sem escolher
        aberto = false;
    }

    @Override protected void onDestroy() {
        if (!isChangingConfigurations()) aberto = false;
        super.onDestroy();
    }
}

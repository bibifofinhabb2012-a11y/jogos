package br.argus.app;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** Botões da notificação do teste. */
public final class AcaoReceiver extends BroadcastReceiver {
    static final String MARCAR = "marcar", NOTA = "nota", TERMINAR = "terminar", VOLTAR = "voltar";

    @Override public void onReceive(Context c, Intent i) {
        OlhoService s = OlhoService.eu;
        if (s == null || i.getAction() == null) return;
        switch (i.getAction()) {
            case MARCAR: s.pedir(() -> { s.marcar("", true); return null; }); break;
            case NOTA:
                Bundle b = RemoteInput.getResultsFromIntent(i);
                CharSequence nota = b == null ? "" : b.getCharSequence(NOTA, "");
                s.pedir(() -> { s.marcar(nota.toString(), true); return null; });
                break;
            case TERMINAR: s.pedir(s::terminar); break;
            case VOLTAR: s.renotificar(); break;
            default:
        }
    }
}

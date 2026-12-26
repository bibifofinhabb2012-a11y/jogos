package br.pocodebolso.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Celular ligou: a guarda do TalkBack volta, se estava ligada. */
public class LigouReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && Dados.prefs(c).getBoolean("guarda", false)) GuardaService.ligar(c, true);
    }
}

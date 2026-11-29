package br.vozinteira.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Liga a escuta de chamadas quando o celular reinicia ou o app é atualizado. */
public class Inicio extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) { Escuta.iniciar(c); }
}

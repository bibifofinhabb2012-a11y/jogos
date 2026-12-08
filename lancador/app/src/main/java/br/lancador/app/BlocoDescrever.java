package br.lancador.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/**
 * Bloco "Descrever a tela" nos ajustes rápidos (deslizar dois dedos de cima para baixo duas vezes, ou o painel do
 * HyperOS): de dentro de qualquer app, pede uma descrição da tela à IA. Para pôr o bloco: editar os ajustes rápidos.
 */
public class BlocoDescrever extends TileService {
    @Override
    public void onClick() {
        Intent i = new Intent(this, DescreverActivity.class).setAction(DescreverActivity.DESCREVER_TELA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}

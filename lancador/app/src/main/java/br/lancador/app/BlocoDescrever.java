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
        // 2.2: com a assistente ligada nos outros apps, descreve a figurinha em que o leitor parou ou a tela, sem pedir permissão
        Ajudante a = Ajudante.ativo;
        if (a != null) {
            Intent v = new Intent(this, Vazia.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 1, v, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
                else startActivityAndCollapse(v);
            } catch (Exception e) { /* nada */ }
            a.descreverFoco();
            return;
        }
        Intent i = new Intent(this, DescreverActivity.class).setAction(DescreverActivity.DESCREVER_TELA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}

package br.lancador.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** Bloco "Central de controle" nos ajustes rápidos (1.3): abre a Central de qualquer lugar, até com outro app na frente. */
public class BlocoCentral extends TileService {
    @Override
    public void onClick() {
        Intent i = new Intent(this, CentralActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}

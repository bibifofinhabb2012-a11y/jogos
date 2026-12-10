package br.lancador.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** 2.5: bloco "Nova nota em braille" nos ajustes rápidos: abre uma nota nova, já na escrita em braille. */
public class BlocoNota extends TileService {
    @Override
    public void onClick() {
        Intent i = new Intent(this, NotaActivity.class).putExtra("braille", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        else startActivityAndCollapse(i);
    }
}

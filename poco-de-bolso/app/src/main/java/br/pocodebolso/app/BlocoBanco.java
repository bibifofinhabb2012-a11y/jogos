package br.pocodebolso.app;

import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/** Bloco dos ajustes rápidos. */
public class BlocoBanco extends TileService {
    @Override public void onStartListening() { Tile t = getQsTile(); if (t != null) { t.setState(Tile.STATE_INACTIVE); t.updateTile(); } }
    @Override public void onClick() {
        new Thread(() -> {
            String r = Poder.banco(this);
            String m = r.isEmpty() ? "Modo banco ligado. Shizuku e depuração desligados." : r + ".";
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(getApplicationContext(), m, Toast.LENGTH_LONG).show());
        }).start();
    }
}

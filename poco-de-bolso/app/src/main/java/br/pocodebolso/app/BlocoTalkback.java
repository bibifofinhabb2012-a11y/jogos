package br.pocodebolso.app;

import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/** Bloco dos ajustes rápidos. */
public class BlocoTalkback extends TileService {
    @Override public void onStartListening() { Tile t = getQsTile(); if (t != null) { t.setState(Tile.STATE_INACTIVE); t.updateTile(); } }
    @Override public void onClick() {
        new Thread(() -> {
            String r = Poder.talkback(this, true);
            String m = r.isEmpty() ? "TalkBack ligado." : "Não consegui: " + r + ".";
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(getApplicationContext(), m, Toast.LENGTH_LONG).show());
        }).start();
    }
}

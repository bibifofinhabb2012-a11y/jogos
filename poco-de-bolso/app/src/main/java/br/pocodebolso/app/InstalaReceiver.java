package br.pocodebolso.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

import java.util.concurrent.CountDownLatch;

/** Resposta do instalador do Android. Quem espera está em Instalador.peloAndroid. */
public class InstalaReceiver extends BroadcastReceiver {
    static volatile CountDownLatch espera;
    static volatile String resposta;
    static volatile int sessao;

    @Override public void onReceive(Context c, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (i.getIntExtra("sessao", 0) != sessao) return;
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent t = i.getParcelableExtra(Intent.EXTRA_INTENT);
            try { c.startActivity(t.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception e) { resposta = "não consegui abrir a confirmação do Android"; }
        } else if (st == PackageInstaller.STATUS_SUCCESS) resposta = "";
        else if (st == PackageInstaller.STATUS_FAILURE_ABORTED) resposta = "você cancelou, ou o Android barrou";
        else resposta = Leitores.explicarInstalacao("" + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        CountDownLatch e = espera;
        if (e != null) e.countDown();
    }
}

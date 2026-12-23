package br.aventuras.app;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/** Lê o acelerômetro: sacudir e inclinar. */
final class Movimento implements SensorEventListener {
    interface Ouvinte {
        void sacudiu();

        /** Mudou a direção para onde o celular está inclinado; nulo é o meio. */
        void inclinou(Direcao d);
    }

    private static final double LIMIAR = 17;
    private final SensorManager sensores;
    private final Sensor acelerometro;
    private final Ouvinte ouvinte;
    private boolean inclinando, temBase, diagonais;
    private double baseFrente, baseLado;
    private Direcao atual;
    private int picos;
    private long primeiroPico, ultimoPico, ultimaSacudida;

    Movimento(Context c, Ouvinte o) {
        sensores = c.getSystemService(SensorManager.class);
        acelerometro = sensores == null ? null : sensores.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        ouvinte = o;
    }

    boolean existe() {
        return acelerometro != null;
    }

    void liga() {
        if (existe()) sensores.registerListener(this, acelerometro, SensorManager.SENSOR_DELAY_GAME);
    }

    void desliga() {
        if (existe()) sensores.unregisterListener(this);
        inclinando = false;
    }

    /** A posição de agora vira o meio. */
    void comecaInclinar(boolean comDiagonais) {
        inclinando = true;
        temBase = false;
        diagonais = comDiagonais;
        atual = null;
    }

    Direcao acabaInclinar() {
        inclinando = false;
        return atual;
    }

    @Override public void onSensorChanged(SensorEvent e) {
        double x = e.values[0], y = e.values[1], z = e.values[2];
        if (inclinando) inclina(x, y, z);
        else sacode(Math.sqrt(x * x + y * y + z * z));
    }

    private void sacode(double forca) {
        long agora = SystemClock.elapsedRealtime();
        if (forca < 23 || agora - ultimoPico < 80) return;
        ultimoPico = agora;
        if (agora - primeiroPico > 900) {
            primeiroPico = agora;
            picos = 0;
        }
        if (++picos >= 3 && agora - ultimaSacudida > 1500) {
            ultimaSacudida = agora;
            picos = 0;
            ouvinte.sacudiu();
        }
    }

    private void inclina(double x, double y, double z) {
        double frente = Math.toDegrees(Math.atan2(y, z)), lado = Math.toDegrees(Math.atan2(-x, Math.hypot(y, z)));
        if (!temBase) {
            temBase = true;
            baseFrente = frente;
            baseLado = lado;
        }
        double norte = baseFrente - frente, leste = lado - baseLado;
        if (norte > 180) norte -= 360;
        if (norte < -180) norte += 360;
        // para sair de uma direção já escolhida é preciso voltar mais: a mão tremendo não troca
        double limite = atual == null ? LIMIAR : LIMIAR * 0.65;
        Direcao d = null;
        if (Math.hypot(norte, leste) >= limite) {
            double an = Math.abs(norte), al = Math.abs(leste);
            boolean diagonal = diagonais && Math.min(an, al) > 0.5 * Math.max(an, al);
            if (diagonal) d = norte > 0 ? leste > 0 ? Direcao.NORDESTE : Direcao.NOROESTE : leste > 0 ? Direcao.SUDESTE : Direcao.SUDOESTE;
            else if (an > al) d = norte > 0 ? Direcao.NORTE : Direcao.SUL;
            else d = leste > 0 ? Direcao.LESTE : Direcao.OESTE;
        }
        if (d == atual) return;
        atual = d;
        ouvinte.inclinou(d);
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {
    }
}

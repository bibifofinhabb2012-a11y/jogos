package br.tarotacessivel.app;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * Acelerômetro: cada sacudida do celular vira window.sacudida(forca) na página, que embaralha o monte.
 * Só fica ligado enquanto a página pede (tela de embaralhar) e o app está na frente.
 */
class Sacudir implements SensorEventListener {
    private final MainActivity tela;
    private final SensorManager sm;
    private final Sensor sensor;
    private final boolean linear;
    private boolean ligado = false, registrado = false;
    private float limiar = 4.5f;
    private long ultimo = 0;
    private float gx = 0, gy = 0, gz = SensorManager.GRAVITY_EARTH;

    Sacudir(MainActivity tela) {
        this.tela = tela;
        sm = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
        Sensor lin = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
        linear = lin != null;
        sensor = lin != null ? lin : sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    }

    boolean existe() { return sensor != null; }

    /** sensibilidade: 1 (precisa sacudir forte) a 3 (qualquer balanço). */
    void ligar(int sensibilidade) {
        limiar = sensibilidade >= 3 ? 2.6f : sensibilidade <= 1 ? 7f : 4.5f;
        ligado = true;
        registrar();
    }

    void desligar() {
        ligado = false;
        if (registrado && sm != null) sm.unregisterListener(this);
        registrado = false;
    }

    void pausar() {
        if (registrado && sm != null) sm.unregisterListener(this);
        registrado = false;
    }

    void retomar() { if (ligado) registrar(); }

    private void registrar() {
        if (sensor == null || registrado) return;
        registrado = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        float x = e.values[0], y = e.values[1], z = e.values[2];
        if (!linear) {
            // tira a gravidade com um filtro lento
            final float a = 0.9f;
            gx = a * gx + (1 - a) * x; gy = a * gy + (1 - a) * y; gz = a * gz + (1 - a) * z;
            x -= gx; y -= gy; z -= gz;
        }
        float forca = (float) Math.sqrt(x * x + y * y + z * z);
        long agora = System.currentTimeMillis();
        if (forca >= limiar && agora - ultimo >= 140) {
            ultimo = agora;
            tela.js("window.sacudida && window.sacudida(" + Math.round(forca * 10) / 10f + ")");
        }
    }

    @Override
    public void onAccuracyChanged(Sensor s, int precisao) { }

    void vibrar(int ms) {
        Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(Math.max(5, ms), VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(Math.max(5, ms));
    }
}

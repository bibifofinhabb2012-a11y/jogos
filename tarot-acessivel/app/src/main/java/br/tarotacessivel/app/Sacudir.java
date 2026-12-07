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
 * Movimento do celular, só enquanto a página pede e o app está na frente.
 * Modo "embaralhar": enquanto o celular se mexe chama window.sacudida(forca) (no máximo a cada 140 ms);
 * meio segundo parado chama window.parouDeMexer(); girar o pulso para um lado e voltar (giroscópio) chama window.giroDoPulso().
 * Modo "mesa": um tranco só, com o celular parado antes e depois, chama window.puxao().
 */
class Sacudir implements SensorEventListener {
    private final MainActivity tela;
    private final SensorManager sm;
    private final Sensor sensor, giro;
    private final boolean linear;
    private boolean ligado = false, registrado = false;
    private String modo = "embaralhar";
    private float limiar = 4.5f;
    private long ultimo = 0;
    private float gx = 0, gy = 0, gz = SensorManager.GRAVITY_EARTH;

    // parado ou mexendo
    private boolean mexendo = false;
    private long ultimoMovimento = 0;

    // giro do pulso: ângulo acumulado em cada eixo; depois de ir longe, quanto já voltou
    private final float[] angulo = new float[3];
    private int eixoIda = -1;
    private float sinalIda = 0, volta = 0;
    private long tempoIda = 0, ultimoGiro = 0, ultimoGiroTempo = 0;

    // puxão
    private long calmoDesde = 0, puxaoPico = 0, ultimoPuxao = 0;
    private boolean puxaoCandidato = false;

    Sacudir(MainActivity tela) {
        this.tela = tela;
        sm = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
        Sensor lin = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
        linear = lin != null;
        sensor = lin != null ? lin : sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        giro = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    }

    boolean existe() { return sensor != null; }
    boolean existeGiro() { return giro != null; }

    /** sensibilidade: 1 (precisa sacudir forte) a 3 (qualquer balanço). modo: embaralhar ou mesa. */
    void ligar(int sensibilidade, String modo) {
        limiar = sensibilidade >= 3 ? 2.6f : sensibilidade <= 1 ? 7f : 4.5f;
        this.modo = "mesa".equals(modo) ? "mesa" : "embaralhar";
        mexendo = false; puxaoCandidato = false; eixoIda = -1;
        angulo[0] = angulo[1] = angulo[2] = 0;
        calmoDesde = System.currentTimeMillis();
        if (ligado) { pausar(); }
        ligado = true;
        registrar();
    }

    void desligar() {
        ligado = false;
        pausar();
    }

    void pausar() {
        if (registrado && sm != null) sm.unregisterListener(this);
        registrado = false;
    }

    void retomar() { if (ligado) registrar(); }

    private void registrar() {
        if (sensor == null || registrado) return;
        registrado = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
        if (giro != null && "embaralhar".equals(modo)) sm.registerListener(this, giro, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_GYROSCOPE) { girou(e); return; }
        float x = e.values[0], y = e.values[1], z = e.values[2];
        if (!linear) {
            // tira a gravidade com um filtro lento
            final float a = 0.9f;
            gx = a * gx + (1 - a) * x; gy = a * gy + (1 - a) * y; gz = a * gz + (1 - a) * z;
            x -= gx; y -= gy; z -= gz;
        }
        float forca = (float) Math.sqrt(x * x + y * y + z * z);
        long agora = System.currentTimeMillis();
        if ("mesa".equals(modo)) { mesa(forca, agora); return; }

        boolean girando = agora - ultimoGiroTempo < 700 || eixoIda >= 0;
        if (forca >= limiar * 0.6f) ultimoMovimento = agora;
        if (forca >= limiar && !girando && agora - ultimo >= 140) {
            ultimo = agora;
            mexendo = true;
            tela.js("window.sacudida && window.sacudida(" + Math.round(forca * 10) / 10f + ")");
        }
        if (mexendo && agora - ultimoMovimento > 500) {
            mexendo = false;
            tela.js("window.parouDeMexer && window.parouDeMexer()");
        }
    }

    /** Um tranco só: antes, o celular parado; depois do pico, nada forte por 450 ms. Dois picos seguidos é sacudir, não puxar. */
    private void mesa(float forca, long agora) {
        float forte = limiar * 1.3f, calmo = limiar * 0.5f;
        if (puxaoCandidato) {
            if (forca >= forte && agora - puxaoPico > 220) { puxaoCandidato = false; calmoDesde = agora + 400; return; }
            if (agora - puxaoPico >= 650) {
                puxaoCandidato = false;
                ultimoPuxao = agora;
                calmoDesde = agora;
                tela.js("window.puxao && window.puxao()");
            }
            return;
        }
        if (forca < calmo) { if (calmoDesde == 0) calmoDesde = agora; return; }
        boolean estavaCalmo = calmoDesde != 0 && agora - calmoDesde >= 250;
        if (forca >= forte && estavaCalmo && agora - ultimoPuxao > 1000) {
            puxaoCandidato = true;
            puxaoPico = agora;
        }
        if (forca >= calmo) calmoDesde = 0;
    }

    /** Girar o pulso como quem vira uma chave: uns 45 graus para um lado e de volta, em até 1,2 segundo. */
    private void girou(SensorEvent e) {
        long agora = System.currentTimeMillis();
        float dt = ultimoGiro == 0 ? 0.02f : Math.min(0.1f, (e.timestamp - ultimoGiro) / 1e9f);
        ultimoGiro = e.timestamp;
        if (eixoIda < 0) {
            for (int k = 0; k < 3; k++) {
                float w = e.values[k];
                angulo[k] += w * dt;
                // devagar demais é só o braço se acomodando: esquece aos poucos
                if (Math.abs(w) < 0.6f) angulo[k] *= 0.9f;
                if (Math.abs(angulo[k]) > 0.75f) {
                    eixoIda = k; sinalIda = Math.signum(angulo[k]); volta = 0; tempoIda = agora;
                    break;
                }
            }
            return;
        }
        volta += -sinalIda * e.values[eixoIda] * dt;
        if (volta > 0.5f) {
            eixoIda = -1; angulo[0] = angulo[1] = angulo[2] = 0;
            ultimoGiroTempo = agora;
            tela.js("window.giroDoPulso && window.giroDoPulso()");
        } else if (agora - tempoIda > 1200) {
            eixoIda = -1; angulo[0] = angulo[1] = angulo[2] = 0;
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

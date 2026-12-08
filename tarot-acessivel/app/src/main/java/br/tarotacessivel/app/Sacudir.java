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
 * Movimento do celular, só enquanto a página pede e o app está na frente. Três gestos que não se confundem:
 * - Embaralhar (modo "embaralhar"): balançar de um lado para o outro. Cada ida ou volta forte chama
 *   window.sacudida(forca, intervalo): quanto mais rápido e mais forte, maior a força e menor o intervalo.
 *   Meio segundo parado chama window.parouDeMexer().
 * - Cortar (modo "embaralhar"): duas batidinhas nas costas do celular, com ele parado antes. Chama window.batidinhas().
 *   Batida é um tranco curtíssimo na direção da tela (eixo Z); balançar é de lado (X e Y) e dura muito mais.
 * - Tirar a carta (modo "mesa"): virar o celular de tela para baixo e voltar. Chama window.virouParaBaixo()
 *   quando a tela fica para baixo e window.virouCarta() quando volta.
 */
class Sacudir implements SensorEventListener {
    private final MainActivity tela;
    private final SensorManager sm;
    private final Sensor linearSensor, bruto;
    private boolean ligado = false, registrado = false;
    private String modo = "embaralhar";
    private float limiar = 4.5f, limiarBatida = 3.2f;

    // gravidade (filtro lento do acelerômetro bruto) e o último valor bruto, para as batidas
    private float gx = 0, gy = 0, gz = SensorManager.GRAVITY_EARTH, ux, uy, uz;
    private boolean temUltimo = false;

    // balançar: sinal da última ida ou volta, pico, quando foi
    private int sinalAtual = 0;
    private float picoAtual = 0;
    private long ultimaBatidaLado = 0, ultimoEnvio = 0, ultimoMovimento = 0;
    private boolean mexendo = false;

    // batidinhas
    private long primeiraBatida = 0, ultimaBatidaZ = 0, calmoDesde = 0, ultimoCorte = 0;

    // virar
    private boolean deBrucos = false;
    private long brucosDesde = 0, cimaDesde = 0, ultimaVirada = 0;

    Sacudir(MainActivity tela) {
        this.tela = tela;
        sm = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
        linearSensor = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
        bruto = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    }

    boolean existe() { return bruto != null; }
    boolean existeGiro() { return false; }

    /** sensibilidade: 1 (precisa balançar forte) a 3 (qualquer balanço). modo: embaralhar ou mesa. */
    void ligar(int sensibilidade, String modo) {
        limiar = sensibilidade >= 3 ? 3f : sensibilidade <= 1 ? 7f : 4.8f;
        limiarBatida = sensibilidade >= 3 ? 2.2f : sensibilidade <= 1 ? 4.5f : 3.2f;
        this.modo = "mesa".equals(modo) ? "mesa" : "embaralhar";
        mexendo = false; sinalAtual = 0; picoAtual = 0; primeiraBatida = 0; deBrucos = false; brucosDesde = 0; cimaDesde = 0;
        calmoDesde = System.currentTimeMillis(); temUltimo = false;
        if (ligado) pausar();
        ligado = true;
        registrar();
    }

    void desligar() { ligado = false; pausar(); }

    void pausar() {
        if (registrado && sm != null) sm.unregisterListener(this);
        registrado = false;
    }

    void retomar() { if (ligado) registrar(); }

    private void registrar() {
        if (bruto == null || registrado) return;
        // o bruto, rápido, vê as batidas e a gravidade; o linear (sem gravidade), o balanço
        // 200 leituras por segundo bastam para as batidinhas; na mesa, virar é lento (≈16 por segundo).
        // Ler no máximo do sensor esquentava o celular.
        boolean mesa = "mesa".equals(modo);
        registrado = sm.registerListener(this, bruto, mesa ? SensorManager.SENSOR_DELAY_UI : 5000);
        if (linearSensor != null && !mesa) sm.registerListener(this, linearSensor, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        long agora = System.currentTimeMillis();
        float x = e.values[0], y = e.values[1], z = e.values[2];
        if (e.sensor.getType() == Sensor.TYPE_LINEAR_ACCELERATION) { balanco(x, y, agora); return; }

        // acelerômetro bruto
        final float a = 0.92f;
        gx = a * gx + (1 - a) * x; gy = a * gy + (1 - a) * y; gz = a * gz + (1 - a) * z;
        if ("mesa".equals(modo)) { virar(agora); return; }
        if (linearSensor == null) balanco(x - gx, y - gy, agora);
        batidas(x, y, z, agora);
        temUltimo = true; ux = x; uy = y; uz = z;
    }

    /** Ida e volta de lado: cada troca de sentido com força acima do limiar é uma batida do embaralhar. */
    private void balanco(float x, float y, long agora) {
        float lado = Math.abs(x) >= Math.abs(y) ? x : y;
        float f = Math.abs(lado);
        if (f >= limiar * 0.5f) ultimoMovimento = agora;
        if (f >= limiar) {
            int s = lado > 0 ? 1 : -1;
            if (s != sinalAtual) {
                // trocou de sentido: a ida anterior terminou
                long intervalo = ultimaBatidaLado == 0 ? 400 : agora - ultimaBatidaLado;
                if (sinalAtual != 0 && intervalo >= 70 && agora - ultimoEnvio >= 70) {
                    ultimoEnvio = agora;
                    mexendo = true;
                    float forca = Math.round(Math.max(picoAtual, f) * 10) / 10f;
                    tela.js("window.sacudida && window.sacudida(" + forca + "," + Math.min(1500, intervalo) + ")");
                }
                sinalAtual = s; picoAtual = f; ultimaBatidaLado = agora;
            } else if (f > picoAtual) picoAtual = f;
        }
        if (mexendo && agora - ultimoMovimento > 500) {
            mexendo = false; sinalAtual = 0; picoAtual = 0; ultimaBatidaLado = 0;
            tela.js("window.parouDeMexer && window.parouDeMexer()");
        }
    }

    /**
     * Batidinha nas costas: o Z muda de repente entre duas leituras seguidas, muito mais que X e Y,
     * com o celular quieto antes. Duas, entre 120 e 600 ms uma da outra, cortam o monte.
     */
    private void batidas(float x, float y, float z, long agora) {
        if (!temUltimo) return;
        float dz = Math.abs(z - uz), dxy = Math.max(Math.abs(x - ux), Math.abs(y - uy));
        boolean balancando = agora - ultimoMovimento < 400 || mexendo;
        if (dz < limiarBatida * 0.35f && dxy < limiarBatida * 0.35f) { if (calmoDesde == 0) calmoDesde = agora; }
        boolean batida = dz >= limiarBatida && dz > dxy * 1.6f;
        if (!batida) { if (dz >= limiarBatida * 0.35f || dxy >= limiarBatida * 0.35f) { if (agora - ultimaBatidaZ > 80) calmoDesde = 0; } return; }
        if (agora - ultimaBatidaZ < 90) return; // a mesma batida ainda tremendo
        ultimaBatidaZ = agora;
        if (balancando || agora - ultimoCorte < 1200) { primeiraBatida = 0; return; }
        if (primeiraBatida == 0 || agora - primeiraBatida > 600) {
            // a primeira só vale com o celular quieto antes
            boolean estavaCalmo = calmoDesde != 0 && agora - calmoDesde >= 300;
            primeiraBatida = estavaCalmo ? agora : 0;
            return;
        }
        if (agora - primeiraBatida >= 120) {
            primeiraBatida = 0; ultimoCorte = agora;
            tela.js("window.batidinhas && window.batidinhas()");
        }
    }

    /** Tela para baixo (a gravidade vira para o outro lado do Z) e de volta: virar a carta. */
    private void virar(long agora) {
        boolean baixo = gz < -6.5f, cima = gz > 3f;
        if (!deBrucos) {
            if (baixo) {
                if (brucosDesde == 0) brucosDesde = agora;
                if (agora - brucosDesde >= 180 && agora - ultimaVirada > 900) {
                    deBrucos = true; cimaDesde = 0;
                    tela.js("window.virouParaBaixo && window.virouParaBaixo()");
                }
            } else brucosDesde = 0;
            return;
        }
        if (cima) {
            if (cimaDesde == 0) cimaDesde = agora;
            if (agora - cimaDesde >= 150) {
                deBrucos = false; brucosDesde = 0; ultimaVirada = agora;
                tela.js("window.virouCarta && window.virouCarta()");
            }
        } else cimaDesde = 0;
    }

    @Override
    public void onAccuracyChanged(Sensor s, int precisao) { }

    void vibrar(int ms) {
        Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(Math.max(5, ms), VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(Math.max(5, ms));
    }

    /** Vibração em ritmo: pausa, toque, pausa, toque... (em milissegundos). */
    void vibrarRitmo(long[] tempos) {
        Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator() || tempos.length < 2) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(tempos, -1));
        else v.vibrate(tempos, -1);
    }
}

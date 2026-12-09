package br.tarotacessivel.app;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONObject;

/**
 * Movimento do celular, só enquanto a página pede e o app está na frente (versão 1.14: gestos à escolha).
 * A página manda a configuração (sacudirConfig) com o modo e, para cada ação, o gesto e a sensibilidade (5 a 100):
 *   modo "embaralhar": embaralhar (lado | qualquer | girar | nenhum) e cortar (batidas2 | batidas3 | girar | inclinar | nenhum)
 *   modo "mesa": tirar (virar | batidas2 | batidas3 | puxao | inclinar | girar | nenhum); desde a 1.25, balançar na
 *                mesa também manda window.sacudida (a página pergunta se recomeça a tiragem depois de 4 segundos);
 *                1.26: trocar (o mesmo cardápio, diferente do tirar) passa o gesto para o próximo baralho
 * Chamadas para a página:
 *   window.sacudida(forca, intervalo)  cada ida ou volta do gesto de embaralhar
 *   window.parouDeMexer()              meio segundo sem embaralhar
 *   window.batidinhas()                o gesto de cortar (qualquer que seja; o nome ficou da 1.11)
 *   window.virouParaBaixo()            no virar, quando a tela fica para baixo
 *   window.virouCarta()                o gesto de tirar a carta (qualquer que seja)
 *   window.trocouBaralho()             o gesto de trocar de baralho na mesa (1.26)
 */
class Sacudir implements SensorEventListener {
    private final MainActivity tela;
    private final SensorManager sm;
    private final Sensor linearSensor, bruto, giro;
    private boolean ligado = false, registrado = false;
    private String modo = "embaralhar";
    private String gEmbaralhar = "lado", gCortar = "batidas2", gTirar = "virar", gTrocar = "nenhum";
    private int sEmbaralhar = 50, sCortar = 50, sTirar = 50, sTrocar = 50;
    private int intensidade = 70;

    // gravidade (filtro lento do acelerômetro bruto) e o último valor bruto, para as batidas
    private float gx = 0, gy = 0, gz = SensorManager.GRAVITY_EARTH, ux, uy, uz;
    private boolean temUltimo = false;
    private float lx, ly, lz; // última aceleração linear

    // embaralhar: sinal da última ida ou volta, pico, quando foi
    private int sinalAtual = 0;
    private float picoAtual = 0;
    private long ultimaIda = 0, ultimoEnvio = 0, ultimoMovimento = 0;
    private boolean mexendo = false;

    // batidinhas
    private int batidasContadas = 0;
    private boolean giroVirou = false;
    private long primeiraBatida = 0, ultimaBatidaZ = 0, calmoDesde = 0, ultimoGesto = 0;

    // virar
    private boolean deBrucos = false;
    private long brucosDesde = 0, cimaDesde = 0;

    // girar o pulso (como chave) e inclinar: ângulo acumulado desde o repouso
    private float anguloGiro = 0;
    private long giroUltimo = 0, giroComecou = 0;
    private boolean giroFoi = false;
    private float pitchBase = Float.NaN;
    private long inclinouEm = 0;
    private boolean inclinado = false;

    // puxão
    private long calmoPuxao = 0;
    private float picoPuxao = 0;
    private long puxaoEm = 0;

    Sacudir(MainActivity tela) {
        this.tela = tela;
        sm = (SensorManager) tela.getSystemService(Context.SENSOR_SERVICE);
        linearSensor = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
        bruto = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        giro = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    }

    boolean existe() { return bruto != null; }
    boolean existeGiro() { return giro != null; }

    /** Até a 1.13: sensibilidade 1 a 3. */
    void ligar(int sensibilidade, String modo) {
        int s = sensibilidade >= 3 ? 80 : sensibilidade <= 1 ? 25 : 50;
        try {
            JSONObject j = new JSONObject();
            j.put("modo", modo);
            j.put("sEmbaralhar", s); j.put("sCortar", s); j.put("sTirar", s);
            configurar(j.toString());
        } catch (Exception e) { }
    }

    void configurar(String json) {
        try {
            JSONObject j = new JSONObject(json);
            modo = "mesa".equals(j.optString("modo")) ? "mesa" : "embaralhar";
            gEmbaralhar = j.optString("embaralhar", "lado");
            gCortar = j.optString("cortar", "batidas2");
            gTirar = j.optString("tirar", "virar");
            sEmbaralhar = limite(j.optInt("sEmbaralhar", 50));
            sCortar = limite(j.optInt("sCortar", 50));
            sTirar = limite(j.optInt("sTirar", 50));
            gTrocar = j.optString("trocar", "nenhum");
            if (gTrocar.equals(gTirar) || (gTrocar.startsWith("batidas") && gTirar.startsWith("batidas"))) gTrocar = "nenhum";
            sTrocar = limite(j.optInt("sTrocar", 50));
        } catch (Exception e) { return; }
        mexendo = false; sinalAtual = 0; picoAtual = 0; primeiraBatida = 0; batidasContadas = 0;
        deBrucos = false; brucosDesde = 0; cimaDesde = 0; anguloGiro = 0; giroFoi = false; pitchBase = Float.NaN; inclinado = false;
        calmoDesde = System.currentTimeMillis(); calmoPuxao = calmoDesde; temUltimo = false;
        if (ligado) pausar();
        ligado = true;
        registrar();
    }

    private static int limite(int s) { return Math.max(5, Math.min(100, s)); }
    /** 0 a 1. */
    private static float u(int s) { return s / 100f; }

    void desligar() { ligado = false; pausar(); }

    void pausar() {
        if (registrado && sm != null) sm.unregisterListener(this);
        registrado = false;
    }

    void retomar() { if (ligado) registrar(); }

    private boolean usa(String g) {
        if ("mesa".equals(modo)) return g.equals(gTirar) || g.equals(gTrocar);
        return g.equals(gEmbaralhar) || g.equals(gCortar);
    }

    private void registrar() {
        if (bruto == null || registrado) return;
        // 200 leituras por segundo para as batidinhas; o resto não precisa de tanto (ler no máximo do sensor esquentava o celular)
        boolean batidas = usa("batidas2") || usa("batidas3");
        registrado = sm.registerListener(this, bruto, batidas ? 5000 : SensorManager.SENSOR_DELAY_GAME);
        if (linearSensor != null && (usa("lado") || usa("qualquer") || usa("puxao") || "mesa".equals(modo))) sm.registerListener(this, linearSensor, SensorManager.SENSOR_DELAY_GAME);
        if (giro != null && usa("girar")) sm.registerListener(this, giro, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        long agora = System.currentTimeMillis();
        float x = e.values[0], y = e.values[1], z = e.values[2];
        int tipo = e.sensor.getType();
        boolean mesa = "mesa".equals(modo);
        if (tipo == Sensor.TYPE_LINEAR_ACCELERATION) { linear(x, y, z, agora, mesa); return; }
        if (tipo == Sensor.TYPE_GYROSCOPE) { girou(x, y, z, agora, mesa); return; }

        // acelerômetro bruto
        final float a = 0.92f;
        gx = a * gx + (1 - a) * x; gy = a * gy + (1 - a) * y; gz = a * gz + (1 - a) * z;
        if (linearSensor == null) linear(x - gx, y - gy, z - gz, agora, mesa);
        if (mesa) {
            for (int k = 0; k < 2; k++) {
                String g = k == 0 ? gTirar : gTrocar;
                int sens = k == 0 ? sTirar : sTrocar;
                if ("virar".equals(g)) virar(agora, sens);
                if ("inclinar".equals(g)) inclinar(agora, sens);
                if (g.startsWith("batidas")) batidas(x, y, z, agora, "batidas3".equals(g) ? 3 : 2, sens);
            }
        } else {
            if ("inclinar".equals(gCortar)) inclinar(agora, sCortar);
            if (gCortar.startsWith("batidas")) batidas(x, y, z, agora, "batidas3".equals(gCortar) ? 3 : 2, sCortar);
        }
        temUltimo = true; ux = x; uy = y; uz = z;
    }

    private void linear(float x, float y, float z, long agora, boolean mesa) {
        lx = x; ly = y; lz = z;
        if (mesa) {
            if ("puxao".equals(gTirar)) puxao(x, y, z, agora, sTirar);
            else if ("puxao".equals(gTrocar)) puxao(x, y, z, agora, sTrocar);
            // balançar na mesa (qualquer direção): a página conta o tempo e pergunta se recomeça a tiragem
            float m = x; if (Math.abs(y) > Math.abs(m)) m = y; if (Math.abs(z) > Math.abs(m)) m = z;
            idaEVolta(m, agora);
            return;
        }
        if ("lado".equals(gEmbaralhar)) idaEVolta(Math.abs(x) >= Math.abs(y) ? x : y, agora);
        else if ("qualquer".equals(gEmbaralhar)) {
            // qualquer direção: o eixo que mais mexeu agora
            float m = x; if (Math.abs(y) > Math.abs(m)) m = y; if (Math.abs(z) > Math.abs(m)) m = z;
            idaEVolta(m, agora);
        }
    }

    /** Limiar de força (m/s²) do embaralhar: 10 com sensibilidade 0, 5 com 50, 2,5 com 100. */
    private float limiarEmbaralhar() { return (float) (10 * Math.pow(0.25, u(sEmbaralhar))); }

    /** Cada troca de sentido forte é uma ida ou volta do embaralhar. */
    private void idaEVolta(float valor, long agora) {
        float limiar = limiarEmbaralhar();
        float f = Math.abs(valor);
        if (f >= limiar * 0.5f) ultimoMovimento = agora;
        if (f >= limiar) {
            int s = valor > 0 ? 1 : -1;
            if (s != sinalAtual) {
                long intervalo = ultimaIda == 0 ? 400 : agora - ultimaIda;
                if (sinalAtual != 0 && intervalo >= 70 && agora - ultimoEnvio >= 70) {
                    ultimoEnvio = agora;
                    mexendo = true;
                    // a força vai para a página na escala da 1.11 (normal = 5)
                    float forca = Math.round(Math.max(picoAtual, f) * 5f / limiar * 10) / 10f;
                    tela.js("window.sacudida && window.sacudida(" + forca + "," + Math.min(1500, intervalo) + ")");
                }
                sinalAtual = s; picoAtual = f; ultimaIda = agora;
            } else if (f > picoAtual) picoAtual = f;
        }
        verParou(agora);
    }

    private void verParou(long agora) {
        if (mexendo && agora - ultimoMovimento > 500) {
            mexendo = false; sinalAtual = 0; picoAtual = 0; ultimaIda = 0;
            tela.js("window.parouDeMexer && window.parouDeMexer()");
        }
    }

    /** g: o gesto reconhecido; na mesa, ele diz se é o de tirar ou o de trocar de baralho. */
    private void gesto(String g) {
        long agora = System.currentTimeMillis();
        // na mesa, um gesto de cada vez: virar o celular também gira o pulso, e os dois disparavam juntos
        // (trocava de baralho e já tirava uma carta)
        if ("mesa".equals(modo) && agora - ultimoGesto < 1500) return;
        ultimoGesto = agora;
        if ("mesa".equals(modo)) { batidasContadas = 0; giroFoi = false; anguloGiro = 0; puxaoEm = 0; inclinado = false; }
        if (!"mesa".equals(modo)) tela.js("window.batidinhas && window.batidinhas()");
        else if (g.equals(gTirar)) tela.js("window.virouCarta && window.virouCarta()");
        else if (g.equals(gTrocar)) tela.js("window.trocouBaralho && window.trocouBaralho()");
    }

    /**
     * Batidinhas nas costas: o Z muda de repente entre duas leituras seguidas, muito mais que X e Y,
     * com o celular quieto antes. n batidas, cada uma até 600 ms da anterior.
     */
    private void batidas(float x, float y, float z, long agora, int n, int sens) {
        if (!temUltimo) return;
        float limiar = (float) (6 * Math.pow(0.3, u(sens)));
        float dz = Math.abs(z - uz), dxy = Math.max(Math.abs(x - ux), Math.abs(y - uy));
        // Só um embaralhar de verdade (idas e voltas) anula as batidas. Até a 1.16, qualquer tranco acima da metade do
        // limiar do embaralhar contava, e a própria batida, com sensibilidade alta, virava "balançando".
        boolean balancando = mexendo;
        // "Quieto" não depende da sensibilidade (até a 1.16 dependia: com sensibilidade alta, o tremor da mão já
        // deixava de ser quieto, a primeira batida não valia e o corte ficava mais difícil em vez de mais fácil).
        float quieto = Math.max(limiar * 0.35f, 1.15f);
        if (dz < quieto && dxy < quieto) { if (calmoDesde == 0) calmoDesde = agora; }
        boolean batida = dz >= limiar && dz > dxy * 1.6f;
        if (!batida) { if (dz >= quieto || dxy >= quieto) { if (agora - ultimaBatidaZ > 80) calmoDesde = 0; } return; }
        if (agora - ultimaBatidaZ < 90) return; // a mesma batida ainda tremendo
        long antes = ultimaBatidaZ;
        ultimaBatidaZ = agora;
        if (balancando || agora - ultimoGesto < 1200) { batidasContadas = 0; return; }
        if (batidasContadas == 0 || agora - antes > 600) {
            // a primeira só vale com o celular quieto antes
            boolean estavaCalmo = calmoDesde != 0 && agora - calmoDesde >= 250;
            batidasContadas = estavaCalmo ? 1 : 0;
            primeiraBatida = agora;
            return;
        }
        if (agora - antes < 110) return;
        batidasContadas++;
        if (batidasContadas >= n) { batidasContadas = 0; gesto("batidas" + n); }
    }

    /** Tela para baixo (a gravidade vira para o outro lado do Z) e de volta. */
    private void virar(long agora, int sens) {
        float baixo = -(9f - 5f * u(sens)); // -6,5 com 50
        if (!deBrucos) {
            if (gz < baixo) {
                if (brucosDesde == 0) brucosDesde = agora;
                if (agora - brucosDesde >= 180 && agora - ultimoGesto > 900) {
                    deBrucos = true; cimaDesde = 0;
                    tela.js("window.virouParaBaixo && window.virouParaBaixo()");
                }
            } else brucosDesde = 0;
            return;
        }
        if (gz > 3f) {
            if (cimaDesde == 0) cimaDesde = agora;
            if (agora - cimaDesde >= 150) { deBrucos = false; brucosDesde = 0; gesto("virar"); }
        } else cimaDesde = 0;
    }

    /**
     * Inclinar: a ponta de cima do celular desce (ou sobe) uns 50 graus (25 com sensibilidade 100) e volta
     * em até 1,5 s. A posição de descanso é aprendida enquanto o celular está quieto.
     */
    private void inclinar(long agora, int sens) {
        float pitch = (float) Math.toDegrees(Math.atan2(gy, gz));
        float quieto = Math.abs(lx) + Math.abs(ly) + Math.abs(lz);
        if (!inclinado) {
            if (Float.isNaN(pitchBase)) pitchBase = pitch;
            float d = Math.abs(pitch - pitchBase);
            float precisa = 65f - 40f * u(sens);
            if (d >= precisa && agora - ultimoGesto > 1000) { inclinado = true; inclinouEm = agora; }
            else if (d < 12 && quieto < 1.5f) pitchBase = pitchBase * 0.95f + pitch * 0.05f;
            return;
        }
        if (Math.abs(pitch - pitchBase) < 15) { inclinado = false; if (agora - inclinouEm <= 1500) gesto("inclinar"); }
        else if (agora - inclinouEm > 2500) { inclinado = false; pitchBase = pitch; }
    }

    /**
     * Giroscópio. Embaralhar "girar": cada troca de sentido rápida do pulso é uma ida ou volta.
     * Cortar ou tirar "girar": girar o pulso como quem vira uma chave (uns 45 graus) e voltar, em até 1,2 s.
     */
    private void girou(float x, float y, float z, long agora, boolean mesa) {
        // o pulso gira em volta do comprimento do celular (Y); com ele deitado, também do Z
        float w = Math.abs(y) >= Math.abs(z) ? y : z;
        if (!mesa && "girar".equals(gEmbaralhar)) {
            float limiar = (float) (6 * Math.pow(0.3, u(sEmbaralhar)));
            // reaproveita a ida e volta, na escala do embaralhar
            idaEVolta(w * limiarEmbaralhar() / limiar, agora);
            return;
        }
        boolean quer = mesa ? "girar".equals(gTirar) || "girar".equals(gTrocar) : "girar".equals(gCortar);
        if (!quer) return;
        int sens = mesa ? ("girar".equals(gTirar) ? sTirar : sTrocar) : sCortar;
        float dt = giroUltimo == 0 ? 0 : Math.min(0.1f, (agora - giroUltimo) / 1000f);
        giroUltimo = agora;
        if (Math.abs(w) < 0.4f && !giroFoi) { anguloGiro = 0; return; }
        if (anguloGiro == 0) { giroComecou = agora; giroVirou = false; }
        // girar é uns 45 graus com a tela para cima; se a tela foi para baixo, é o gesto de virar
        if (gz < 2f || deBrucos || brucosDesde != 0) giroVirou = true;
        anguloGiro += (float) Math.toDegrees(w * dt);
        float precisa = 60f - 30f * u(sens);
        if (!giroFoi && Math.abs(anguloGiro) >= precisa) giroFoi = true;
        if (giroFoi && Math.abs(anguloGiro) < precisa * 0.35f) {
            giroFoi = false; anguloGiro = 0;
            if (agora - giroComecou <= 1200 && agora - ultimoGesto > 1000 && !giroVirou) gesto("girar");
        }
        if (agora - giroComecou > 2000) { giroFoi = false; anguloGiro = 0; }
    }

    /** Puxão: um tranco forte depois de 250 ms quieto, sem outro pico logo depois. */
    private void puxao(float x, float y, float z, long agora, int sens) {
        float m = (float) Math.sqrt(x * x + y * y + z * z);
        float limiar = (float) (13 * Math.pow(0.25, u(sens)));
        if (puxaoEm != 0) {
            if (agora - puxaoEm > 220 && agora - puxaoEm < 650 && m > picoPuxao * 0.8f) { puxaoEm = 0; calmoPuxao = 0; return; }
            if (agora - puxaoEm >= 650) { puxaoEm = 0; if (agora - ultimoGesto > 1000) gesto("puxao"); }
            return;
        }
        if (m < limiar * 0.3f) { if (calmoPuxao == 0) calmoPuxao = agora; return; }
        if (m >= limiar && calmoPuxao != 0 && agora - calmoPuxao >= 250) { puxaoEm = agora; picoPuxao = m; }
        else if (m >= limiar * 0.3f) calmoPuxao = 0;
    }

    @Override
    public void onAccuracyChanged(Sensor s, int precisao) { }

    /** 5 a 100: força da vibração. Sem controle de força no aparelho, encurta o toque. */
    void intensidade(int pct) { intensidade = limite(pct); }

    private int amplitude() { return Math.max(1, Math.min(255, Math.round(255 * intensidade / 100f))); }

    private boolean temAmplitude(Vibrator v) { return Build.VERSION.SDK_INT >= 26 && v.hasAmplitudeControl(); }

    void vibrar(int ms) {
        Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        if (temAmplitude(v)) { v.vibrate(VibrationEffect.createOneShot(Math.max(5, ms), amplitude())); return; }
        int curto = Math.max(5, Math.round(ms * (0.3f + 0.7f * intensidade / 100f)));
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(curto, VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(curto);
    }

    /** Vibração em ritmo: pausa, toque, pausa, toque... (em milissegundos). */
    void vibrarRitmo(long[] tempos) {
        Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator() || tempos.length < 2) return;
        if (temAmplitude(v)) {
            int[] amp = new int[tempos.length];
            for (int i = 0; i < amp.length; i++) amp[i] = i % 2 == 1 ? amplitude() : 0;
            v.vibrate(VibrationEffect.createWaveform(tempos, amp, -1));
            return;
        }
        long[] t = tempos.clone();
        for (int i = 1; i < t.length; i += 2) t[i] = Math.max(4, Math.round(t[i] * (0.3f + 0.7f * intensidade / 100f)));
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(t, -1));
        else v.vibrate(t, -1);
    }

    /**
     * Efeitos prontos do motor de vibração (Android 11 ou mais novo, quando o aparelho tem): toques curtos e secos,
     * que imitam melhor a carta e gastam menos que vibrações longas. Devolve false quando não dá, e a página usa o ritmo antigo.
     * nome: "tique" (n toques com espaco ms entre eles, para embaralhar), "corte", "carta", "travar", "virou".
     */
    boolean vibrarEfeito(String nome, int n, int espaco) {
        if (Build.VERSION.SDK_INT < 30) return false;
        Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return false;
        int tique = VibrationEffect.Composition.PRIMITIVE_TICK, clique = VibrationEffect.Composition.PRIMITIVE_CLICK;
        int baque = Build.VERSION.SDK_INT >= 31 ? VibrationEffect.Composition.PRIMITIVE_THUD : clique;
        if (!v.areAllPrimitivesSupported(tique, clique)) return false;
        if (baque != clique && !v.areAllPrimitivesSupported(baque)) baque = clique;
        float f = Math.max(0.05f, Math.min(1f, intensidade / 100f));
        VibrationEffect.Composition c = VibrationEffect.startComposition();
        switch (nome == null ? "" : nome) {
            case "tique":
                int vezes = Math.max(1, Math.min(8, n)), pausa = Math.max(10, Math.min(120, espaco));
                for (int i = 0; i < vezes; i++) c.addPrimitive(tique, f, i == 0 ? 0 : pausa);
                break;
            case "corte": c.addPrimitive(clique, f, 0); c.addPrimitive(clique, f, 110); break;
            case "carta": c.addPrimitive(clique, f, 0); break;
            case "travar": c.addPrimitive(baque, f, 0); break;
            case "virou": c.addPrimitive(tique, Math.max(0.05f, f * 0.6f), 0); break;
            default: return false;
        }
        try { v.vibrate(c.compose()); return true; } catch (Exception e) { return false; }
    }
}

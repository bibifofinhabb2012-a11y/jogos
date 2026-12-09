package br.lancador.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.WindowManager;

import org.json.JSONObject;

/**
 * Bússola que vibra (1.5). Com um lugar salvo: segure o celular deitado, à frente, e gire devagar; quando ele aponta
 * para o lugar, vibra; a cada poucos segundos fala "vire à direita" ou "em frente" e a distância. Sem lugar: fala
 * para onde o celular aponta (norte, sul...).
 */
public class BussolaActivity extends TelaBase implements SensorEventListener, LocationListener {
    private SensorManager sm;
    private Vibrator vib;
    private LocationManager lm;
    private JSONObject alvo;
    private Location aqui;
    private float azimute = 0;
    private long ultimaFala = 0, ultimaVibra = 0;
    private boolean falarSozinho = true;
    private android.widget.TextView estado;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String lugar = getIntent().getStringExtra("lugar");
        alvo = lugar == null || lugar.isEmpty() ? null : Lugares.achar(this, lugar);
        fixarTitulo(alvo == null ? "Bússola" : "Até " + alvo.optString("nome"));
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        botaoBarra("Dizer agora", () -> dizer(true));
        botaoBarra("Voltar", this::finish);
        if (lugar != null && !lugar.isEmpty() && alvo == null) texto("Não achei o lugar " + lugar + ". Salve em Lugares primeiro.");
        texto(alvo == null ? "Segure o celular deitado, com a parte de cima apontando para a frente. Ele fala para onde aponta."
                : "Segure o celular deitado, com a parte de cima apontando para a frente, e gire devagar. Quando apontar para "
                + alvo.optString("nome") + ", ele vibra. A distância é em linha reta, não pelo caminho das ruas.");
        estado = texto("");
        interruptor("Falar sozinho", "a cada poucos segundos", true, v -> falarSozinho = v);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sensor s = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (s != null) sm.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
        else falar("Este celular não tem bússola.");
        if (alvo != null) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
            } else ouvirGps();
        }
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) ouvirGps(); }

    private void ouvirGps() {
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 1, this, Looper.getMainLooper());
            Location l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (l != null) aqui = l;
        } catch (Exception e) { falar("O GPS não ligou."); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
        try { lm.removeUpdates(this); } catch (Exception e) { /* nada */ }
    }

    @Override public void onLocationChanged(Location l) { aqui = l; }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    private final float[] rot = new float[9], ori = new float[3];

    @Override
    public void onSensorChanged(SensorEvent e) {
        SensorManager.getRotationMatrixFromVector(rot, e.values);
        SensorManager.getOrientation(rot, ori);
        float az = (float) Math.toDegrees(ori[0]);
        if (aqui != null) {
            android.hardware.GeomagneticField g = new android.hardware.GeomagneticField((float) aqui.getLatitude(), (float) aqui.getLongitude(), (float) aqui.getAltitude(), System.currentTimeMillis());
            az += g.getDeclination();
        }
        azimute = (az + 360) % 360;
        long agora = System.currentTimeMillis();
        Float dif = diferenca();
        if (dif != null && Math.abs(dif) < 15 && agora - ultimaVibra > 700) {
            ultimaVibra = agora;
            try { vib.vibrate(VibrationEffect.createOneShot(Math.abs(dif) < 6 ? 120 : 50, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Exception x) { /* nada */ }
        }
        if (falarSozinho && agora - ultimaFala > (alvo == null ? 4000 : 6000)) dizer(false);
    }

    /** Quanto virar até o lugar (graus, negativo = esquerda); null sem GPS ou sem lugar. */
    private Float diferenca() {
        if (alvo == null || aqui == null) return null;
        Location l = new Location("alvo");
        l.setLatitude(alvo.optDouble("lat"));
        l.setLongitude(alvo.optDouble("lon"));
        float rumo = (aqui.bearingTo(l) + 360) % 360;
        float d = rumo - azimute;
        while (d > 180) d -= 360;
        while (d < -180) d += 360;
        return d;
    }

    private static final String[] PONTOS = {"Norte", "Nordeste", "Leste", "Sudeste", "Sul", "Sudoeste", "Oeste", "Noroeste"};

    private void dizer(boolean interromper) {
        ultimaFala = System.currentTimeMillis();
        String f;
        if (alvo == null) f = PONTOS[Math.round(azimute / 45f) % 8];
        else if (aqui == null) f = "Esperando o GPS.";
        else {
            Location l = new Location("alvo");
            l.setLatitude(alvo.optDouble("lat"));
            l.setLongitude(alvo.optDouble("lon"));
            float dist = aqui.distanceTo(l);
            Float d = diferenca();
            if (dist < 15) f = "Você chegou perto de " + alvo.optString("nome") + ".";
            else {
                int g = Math.round(Math.abs(d));
                String dir = g < 15 ? "Em frente" : g > 150 ? "Atrás de você" : (d > 0 ? "Vire à direita, " : "Vire à esquerda, ") + g + " graus";
                f = dir + ". " + Lugares.metros(dist) + ".";
            }
        }
        estado.setText(f);
        Fala.falar(this, f, interromper || alvo != null);
    }
}

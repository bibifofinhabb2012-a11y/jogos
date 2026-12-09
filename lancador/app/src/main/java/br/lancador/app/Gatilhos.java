package br.lancador.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.telephony.TelephonyManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Os gatilhos das rotinas (1.5). Ficam vivos no Ajudante (o serviço de acessibilidade, que o Android mantém ligado):
 * carregador, fone, Bluetooth, Wi-Fi, desbloqueio, bateria baixa e telefone tocando. A hora e os lugares usam o
 * despertador e o alerta de proximidade do Android, que funcionam mesmo com o Lançador fechado; a notificação vem do
 * Avisos. Também anuncia quem está ligando (Anuncios).
 */
final class Gatilhos {
    private Gatilhos() {}

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Map<Long, Long> ultimaVez = new HashMap<>();
    private static BroadcastReceiver receptor;
    private static AudioDeviceCallback fones;
    private static ConnectivityManager.NetworkCallback rede;
    private static String redeAtual = "";
    private static int bateriaAntes = -1;
    private static boolean primeiraVezFone = true;
    private static String estadoTelefone = TelephonyManager.EXTRA_STATE_IDLE;

    // ---------------------------------------------------------------- Ligar e desligar (no Ajudante)

    static void ligar(Context svc) {
        desligar(svc);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        f.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        receptor = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { try { recebeu(c, i); } catch (Throwable e) { /* nada */ } }
        };
        try {
            if (Build.VERSION.SDK_INT >= 33) svc.registerReceiver(receptor, f, Context.RECEIVER_EXPORTED);
            else svc.registerReceiver(receptor, f);
        } catch (Exception e) { receptor = null; }

        // fones: com fio, Bluetooth ou USB (o Android avisa todos os aparelhos de som que entram e saem)
        AudioManager am = (AudioManager) svc.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            primeiraVezFone = true;
            fones = new AudioDeviceCallback() {
                @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) {
                    if (primeiraVezFone) { primeiraVezFone = false; return; } // a primeira chamada lista os que já estavam
                    if (temFone(d)) acontecer(svc, "fone_conectar", null);
                }
                @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { if (temFone(d)) acontecer(svc, "fone_sair", null); }
            };
            try { am.registerAudioDeviceCallback(fones, H); } catch (Exception e) { fones = null; }
        }

        // Wi-Fi: o nome da rede precisa da localização (regra do Android)
        ConnectivityManager cm = (ConnectivityManager) svc.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            ConnectivityManager.NetworkCallback cb = Build.VERSION.SDK_INT >= 31
                    ? new ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
                        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) { wifiMudou(svc, nomeDaRede(svc, nc)); }
                        @Override public void onLost(Network n) { wifiSaiu(svc); }
                    }
                    : new ConnectivityManager.NetworkCallback() {
                        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) { wifiMudou(svc, nomeDaRede(svc, nc)); }
                        @Override public void onLost(Network n) { wifiSaiu(svc); }
                    };
            try {
                cm.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb);
                rede = cb;
            } catch (Exception e) { rede = null; }
        }
        reprogramar(svc);
    }

    static void desligar(Context svc) {
        if (receptor != null) try { svc.unregisterReceiver(receptor); } catch (Exception e) { /* nada */ }
        receptor = null;
        AudioManager am = (AudioManager) svc.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && fones != null) try { am.unregisterAudioDeviceCallback(fones); } catch (Exception e) { /* nada */ }
        fones = null;
        ConnectivityManager cm = (ConnectivityManager) svc.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null && rede != null) try { cm.unregisterNetworkCallback(rede); } catch (Exception e) { /* nada */ }
        rede = null;
    }

    private static boolean temFone(AudioDeviceInfo[] ds) {
        for (AudioDeviceInfo d : ds) {
            if (!d.isSink()) continue;
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_BLE_HEADSET:
                    return true;
            }
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private static String nomeDaRede(Context c, NetworkCapabilities nc) {
        String s = null;
        if (Build.VERSION.SDK_INT >= 29 && nc != null && nc.getTransportInfo() instanceof WifiInfo) s = ((WifiInfo) nc.getTransportInfo()).getSSID();
        if (s == null || s.contains("unknown")) {
            try { WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE); s = w.getConnectionInfo().getSSID(); } catch (Exception e) { /* nada */ }
        }
        if (s == null || s.contains("unknown")) return "";
        return s.replace("\"", "");
    }

    private static void wifiMudou(Context c, String nome) {
        if (nome == null) nome = "";
        if (nome.equals(redeAtual)) return;
        if (!redeAtual.isEmpty()) acontecer(c, "wifi_sair", redeAtual);
        redeAtual = nome;
        acontecer(c, "wifi_conectar", nome);
    }

    private static void wifiSaiu(Context c) {
        String era = redeAtual;
        redeAtual = "";
        acontecer(c, "wifi_sair", era);
    }

    private static void recebeu(Context c, Intent i) {
        String a = i.getAction();
        if (a == null) return;
        switch (a) {
            case Intent.ACTION_POWER_CONNECTED: acontecer(c, "carregador_conectar", null); break;
            case Intent.ACTION_POWER_DISCONNECTED: acontecer(c, "carregador_sair", null); break;
            case Intent.ACTION_USER_PRESENT: acontecer(c, "desbloquear", null); break;
            case Intent.ACTION_BATTERY_CHANGED: {
                int nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                boolean carregando = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                if (nivel < 0 || escala <= 0) break;
                int pct = nivel * 100 / escala;
                if (bateriaAntes >= 0 && !carregando && pct < bateriaAntes) {
                    for (JSONObject r : Rotinas.lista(c)) {
                        JSONObject g = r.optJSONObject("gatilho");
                        if (g == null || !r.optBoolean("ligada", true) || !"bateria_baixa".equals(g.optString("tipo"))) continue;
                        int lim = g.optInt("porcento", 20);
                        if (bateriaAntes > lim && pct <= lim) disparar(c, r);
                    }
                }
                bateriaAntes = pct;
                break;
            }
            case BluetoothDevice.ACTION_ACL_CONNECTED: case BluetoothDevice.ACTION_ACL_DISCONNECTED: {
                String nome = "";
                try {
                    BluetoothDevice d = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class)
                            : i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d != null && d.getName() != null) nome = d.getName();
                } catch (SecurityException e) { /* sem a permissão de Bluetooth: vale para qualquer aparelho */ }
                acontecer(c, a.equals(BluetoothDevice.ACTION_ACL_CONNECTED) ? "bluetooth_conectar" : "bluetooth_sair", nome);
                break;
            }
            case TelephonyManager.ACTION_PHONE_STATE_CHANGED: {
                String st = i.getStringExtra(TelephonyManager.EXTRA_STATE);
                @SuppressWarnings("deprecation") String num = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
                if (TelephonyManager.EXTRA_STATE_RINGING.equals(st)) {
                    // o Android manda duas vezes: sem o número e com o número (quem pode ler o registro de chamadas)
                    if (num == null) break;
                    if (TelephonyManager.EXTRA_STATE_RINGING.equals(estadoTelefone) && num.equals(ultimoNumero)) break;
                    ultimoNumero = num;
                    String quem = Acoes.nomeDoNumero(c, num);
                    Anuncios.chamada(c, quem.isEmpty() ? num : quem);
                    for (JSONObject r : Rotinas.lista(c)) {
                        JSONObject g = r.optJSONObject("gatilho");
                        if (g == null || !r.optBoolean("ligada", true) || !"chamada".equals(g.optString("tipo"))) continue;
                        String de = g.optString("de").trim();
                        if (de.isEmpty() || contem(quem, de) || num.replaceAll("\\D", "").endsWith(de.replaceAll("\\D", "")) && !de.replaceAll("\\D", "").isEmpty()) disparar(c, r);
                    }
                }
                if (st != null) estadoTelefone = st;
                if (TelephonyManager.EXTRA_STATE_IDLE.equals(st)) ultimoNumero = "";
                break;
            }
        }
    }
    private static String ultimoNumero = "";

    /** Um acontecimento simples: dispara as rotinas com esse gatilho (e, se tiver, com o nome certo). */
    private static void acontecer(Context c, String tipo, String nome) {
        for (JSONObject r : Rotinas.lista(c)) {
            JSONObject g = r.optJSONObject("gatilho");
            if (g == null || !r.optBoolean("ligada", true) || !tipo.equals(g.optString("tipo"))) continue;
            String quer = g.optString(tipo.startsWith("wifi") ? "rede" : "aparelho").trim();
            if (!quer.isEmpty() && (nome == null || !contem(nome, quer))) continue;
            disparar(c, r);
        }
    }

    private static boolean contem(String onde, String o) {
        String a = Acoes.simples(onde), b = Acoes.simples(o);
        return !b.isEmpty() && (a.contains(b) || b.contains(a) && !a.isEmpty());
    }

    // ---------------------------------------------------------------- Notificação (vem do Avisos)

    static void notificacao(Context c, StatusBarNotification s) {
        if (!Avisos.conta(s)) return;
        List<JSONObject> l = Rotinas.lista(c);
        if (l.isEmpty()) return;
        String app;
        PackageManager pm = c.getPackageManager();
        try { app = pm.getApplicationLabel(pm.getApplicationInfo(s.getPackageName(), 0)).toString(); } catch (Exception e) { app = s.getPackageName(); }
        String[] tt = ChegouActivity.textos(s);
        for (JSONObject r : l) {
            JSONObject g = r.optJSONObject("gatilho");
            if (g == null || !r.optBoolean("ligada", true) || !"notificacao".equals(g.optString("tipo"))) continue;
            String qApp = g.optString("app").trim(), qDe = g.optString("de").trim(), qTem = g.optString("contem").trim();
            if (!qApp.isEmpty() && !contem(app, qApp) && !contem(s.getPackageName(), qApp)) continue;
            if (!qDe.isEmpty() && !contem(tt[0], qDe)) continue;
            if (!qTem.isEmpty() && !Acoes.simples(tt[0] + " " + tt[2]).contains(Acoes.simples(qTem))) continue;
            disparar(c, r);
        }
    }

    // ---------------------------------------------------------------- Disparar

    /** Faz as ações da rotina, falando o que acontece. Não repete a mesma rotina em menos de um minuto. */
    static void disparar(Context c, JSONObject r) {
        long id = r.optLong("id");
        long agora = System.currentTimeMillis();
        synchronized (ultimaVez) {
            Long antes = ultimaVez.get(id);
            if (antes != null && agora - antes < 60000) return;
            ultimaVez.put(id, agora);
        }
        // abrir janelas de fora do Lançador só funciona pelo Ajudante (o Android libera o serviço de acessibilidade)
        Context ctx = Ajudante.ativo != null ? Ajudante.ativo : c.getApplicationContext();
        JSONArray a = r.optJSONArray("acoes");
        new Thread(() -> Acoes.fazerTodas(ctx, a, t -> Fala.falar(ctx, t))).start();
    }

    // ---------------------------------------------------------------- Hora e lugares

    private static PendingIntent intencao(Context c, Class<?> k, long id, boolean mutavel) {
        Intent i = new Intent(c, k).putExtra("id", id).setAction("rotina:" + id);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (mutavel && Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : PendingIntent.FLAG_IMMUTABLE);
        return PendingIntent.getBroadcast(c, (int) (id ^ (id >>> 32)), i, fl);
    }

    /** Programa de novo o despertador da próxima rotina de hora e os alertas dos lugares. */
    static void reprogramar(Context c) {
        c = c.getApplicationContext();
        android.content.SharedPreferences p = c.getSharedPreferences("gatilhos", Context.MODE_PRIVATE);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        // tira os antigos
        try {
            JSONArray velhos = new JSONArray(p.getString("programados", "[]"));
            for (int k = 0; k < velhos.length(); k++) {
                long id = velhos.getLong(k);
                if (am != null) am.cancel(intencao(c, Alarme.class, id, false));
                if (lm != null) try { lm.removeProximityAlert(intencao(c, Perto.class, id, true)); } catch (Exception e) { /* nada */ }
            }
        } catch (Exception e) { /* nada */ }
        JSONArray novos = new JSONArray();
        for (JSONObject r : Rotinas.lista(c)) {
            JSONObject g = r.optJSONObject("gatilho");
            if (g == null || !r.optBoolean("ligada", true)) continue;
            long id = r.optLong("id");
            String t = g.optString("tipo");
            if (t.equals("hora") && am != null) {
                long quando = proxima(g);
                if (quando <= 0) continue;
                PendingIntent pi = intencao(c, Alarme.class, id, false);
                try {
                    if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
                    else am.setWindow(AlarmManager.RTC_WAKEUP, quando, 60000, pi);
                    novos.put(id);
                } catch (Exception e) { /* nada */ }
            } else if ((t.equals("chegar_lugar") || t.equals("sair_lugar")) && lm != null) {
                double[] l = Lugares.coordenadas(c, g.optString("lugar"));
                if (l == null) continue;
                try { lm.addProximityAlert(l[0], l[1], 150f, -1, intencao(c, Perto.class, id, true)); novos.put(id); }
                catch (SecurityException e) { /* sem a localização */ }
            }
        }
        p.edit().putString("programados", novos.toString()).apply();
    }

    /** O próximo momento (em milissegundos) para uma rotina de hora; 0 se não tiver dia. */
    static long proxima(JSONObject g) {
        int h = g.optInt("hora", -1), m = g.optInt("minuto", 0);
        if (h < 0 || h > 23) return 0;
        JSONArray dias = g.optJSONArray("dias");
        boolean[] vale = new boolean[8];
        if (dias == null || dias.length() == 0) for (int k = 1; k <= 7; k++) vale[k] = true;
        else for (int k = 0; k < dias.length(); k++) { int d = dias.optInt(k); if (d >= 1 && d <= 7) vale[d] = true; }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.set(Calendar.HOUR_OF_DAY, h);
        cal.set(Calendar.MINUTE, m);
        for (int k = 0; k < 8; k++) {
            if (cal.getTimeInMillis() > System.currentTimeMillis() + 1000 && vale[cal.get(Calendar.DAY_OF_WEEK)]) return cal.getTimeInMillis();
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        return 0;
    }

    private static JSONObject rotina(Context c, long id) {
        for (JSONObject r : Rotinas.lista(c)) if (r.optLong("id") == id) return r;
        return null;
    }

    /** O despertador de uma rotina de hora. */
    public static class Alarme extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            JSONObject r = rotina(c, i.getLongExtra("id", -1));
            if (r != null && r.optBoolean("ligada", true)) disparar(c, r);
            reprogramar(c);
        }
    }

    /** O alerta de chegar ou sair de um lugar. */
    public static class Perto extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            JSONObject r = rotina(c, i.getLongExtra("id", -1));
            if (r == null || !r.optBoolean("ligada", true)) return;
            boolean entrando = i.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, true);
            String t = r.optJSONObject("gatilho") == null ? "" : r.optJSONObject("gatilho").optString("tipo");
            if (entrando == t.equals("chegar_lugar")) disparar(c, r);
        }
    }

    /** Depois de ligar o celular ou atualizar o Lançador, programa tudo de novo. */
    public static class Ligou extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { reprogramar(c); }
    }
}

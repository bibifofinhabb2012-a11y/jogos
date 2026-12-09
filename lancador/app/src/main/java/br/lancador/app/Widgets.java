package br.lancador.app;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.CalendarContract;
import android.text.format.DateUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Calendar;
import java.util.Locale;

/**
 * Widgets de texto da tela inicial (1.3), todos lidos pelo leitor de tela: bateria, tempo (Open-Meteo, sem chave,
 * pela localização ou por uma cidade digitada) e agenda (os próximos compromissos do calendário do celular).
 * Preferências "widgets": quais aparecem, cidade, e o último tempo baixado (vale 30 minutos).
 */
class Widgets {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("widgets", Context.MODE_PRIVATE); }
    static boolean ligado(Context c, String qual) { return prefs(c).getBoolean(qual, false); }

    // ---------------------------------------------------------------- Bateria

    static String bateria(Context c, boolean longo) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return "Bateria: sem informação";
        int nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = escala > 0 ? Math.round(nivel * 100f / escala) : nivel;
        int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        int tomada = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        StringBuilder s = new StringBuilder("Bateria, ").append(pct).append(" por cento");
        if (st == BatteryManager.BATTERY_STATUS_FULL) s.append(", cheia");
        else if (st == BatteryManager.BATTERY_STATUS_CHARGING) {
            s.append(", carregando").append(tomada == BatteryManager.BATTERY_PLUGGED_WIRELESS ? " sem fio" : "");
            if (Build.VERSION.SDK_INT >= 28) {
                BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
                long falta = bm == null ? -1 : bm.computeChargeTimeRemaining();
                if (falta > 0) s.append(", cheia em ").append(duracao(falta));
            }
        }
        if (longo) {
            int temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            if (temp > 0) s.append(", temperatura ").append(temp / 10).append(" graus");
            int saude = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0);
            if (saude == BatteryManager.BATTERY_HEALTH_OVERHEAT) s.append(", quente demais");
        }
        return s.toString();
    }

    private static String duracao(long ms) {
        long min = ms / 60000;
        if (min < 60) return min + (min == 1 ? " minuto" : " minutos");
        long h = min / 60, m = min % 60;
        return h + (h == 1 ? " hora" : " horas") + (m > 0 ? " e " + m + " minutos" : "");
    }

    // ---------------------------------------------------------------- Tempo (Open-Meteo)

    static String descricaoDoTempo(int cod) {
        if (cod == 0) return "céu limpo";
        if (cod == 1) return "quase limpo";
        if (cod == 2) return "parcialmente nublado";
        if (cod == 3) return "nublado";
        if (cod == 45 || cod == 48) return "neblina";
        if (cod >= 51 && cod <= 57) return "garoa";
        if (cod >= 61 && cod <= 67) return cod >= 65 ? "chuva forte" : "chuva";
        if (cod >= 71 && cod <= 77) return "neve";
        if (cod >= 80 && cod <= 82) return cod == 82 ? "pancadas fortes de chuva" : "pancadas de chuva";
        if (cod >= 95) return "trovoada";
        return "tempo variado";
    }

    static boolean temLocalizacao(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Texto curto guardado (ou "" se ainda não baixou). */
    static String tempoGuardado(Context c) { return prefs(c).getString("tempoTexto", ""); }
    static String previsaoGuardada(Context c) { return prefs(c).getString("tempoPrevisao", ""); }

    static boolean tempoVelho(Context c) { return System.currentTimeMillis() - prefs(c).getLong("tempoEm", 0) > 30 * 60 * 1000; }

    /** Baixa o tempo agora (fora da linha principal). Devolve o texto curto. */
    static String baixarTempo(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        double lat, lon;
        String lugar;
        String cidade = p.getString("cidade", "").trim();
        if (!cidade.isEmpty()) {
            JSONObject g = new JSONObject(pegar("https://geocoding-api.open-meteo.com/v1/search?count=1&language=pt&format=json&name=" + URLEncoder.encode(cidade, "UTF-8")));
            JSONArray rs = g.optJSONArray("results");
            if (rs == null || rs.length() == 0) throw new Exception("não achei a cidade " + cidade);
            JSONObject r = rs.getJSONObject(0);
            lat = r.getDouble("latitude");
            lon = r.getDouble("longitude");
            lugar = r.optString("name", cidade);
        } else {
            Location l = ultimaLocalizacao(c);
            if (l == null) throw new Exception("sem localização. Escolha uma cidade, ou ligue a localização.");
            lat = l.getLatitude();
            lon = l.getLongitude();
            lugar = "";
        }
        String url = String.format(Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=3", lat, lon);
        JSONObject j = new JSONObject(pegar(url));
        JSONObject a = j.getJSONObject("current");
        JSONObject d = j.getJSONObject("daily");
        int temp = (int) Math.round(a.getDouble("temperature_2m"));
        int sente = (int) Math.round(a.optDouble("apparent_temperature", temp));
        String curto = "Tempo" + (lugar.isEmpty() ? "" : " em " + lugar) + ", " + temp + " graus, " + descricaoDoTempo(a.optInt("weather_code"))
                + (Math.abs(sente - temp) >= 2 ? ", sensação de " + sente : "")
                + ". Máxima " + Math.round(d.getJSONArray("temperature_2m_max").getDouble(0)) + ", mínima " + Math.round(d.getJSONArray("temperature_2m_min").getDouble(0))
                + chuva(d, 0) + ".";
        StringBuilder prev = new StringBuilder(curto).append("\n\nUmidade ").append(a.optInt("relative_humidity_2m")).append(" por cento, vento ")
                .append(Math.round(a.optDouble("wind_speed_10m"))).append(" quilômetros por hora.");
        String[] dias = {"Hoje", "Amanhã", "Depois de amanhã"};
        for (int k = 1; k < 3 && k < d.getJSONArray("time").length(); k++) {
            prev.append("\n\n").append(dias[k]).append(": ").append(descricaoDoTempo(d.getJSONArray("weather_code").optInt(k)))
                    .append(", máxima ").append(Math.round(d.getJSONArray("temperature_2m_max").getDouble(k)))
                    .append(", mínima ").append(Math.round(d.getJSONArray("temperature_2m_min").getDouble(k))).append(chuva(d, k)).append(".");
        }
        prev.append("\n\nDados: Open-Meteo.com (CC BY 4.0).");
        p.edit().putString("tempoTexto", curto).putString("tempoPrevisao", prev.toString()).putLong("tempoEm", System.currentTimeMillis()).apply();
        return curto;
    }

    private static String chuva(JSONObject d, int k) {
        JSONArray a = d.optJSONArray("precipitation_probability_max");
        if (a == null || a.isNull(k)) return "";
        int v = a.optInt(k);
        return v >= 10 ? ", chance de chuva " + v + " por cento" : ", sem chuva";
    }

    @SuppressWarnings("MissingPermission")
    private static Location ultimaLocalizacao(Context c) {
        if (!temLocalizacao(c)) return null;
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        Location melhor = null;
        for (String pr : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(pr);
                if (l != null && (melhor == null || l.getTime() > melhor.getTime())) melhor = l;
            } catch (SecurityException e) { /* sem permissão */ }
        }
        return melhor;
    }

    private static String pegar(String u) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        int cod;
        try { cod = h.getResponseCode(); } catch (java.net.UnknownHostException e) { throw new Exception("sem internet"); }
        if (cod >= 400) throw new Exception("o serviço do tempo respondeu com erro " + cod);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        } finally { h.disconnect(); }
    }

    // ---------------------------------------------------------------- Agenda

    static boolean temAgenda(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** Os próximos compromissos (hoje e amanhã), no máximo 3. */
    static String agenda(Context c) {
        if (!temAgenda(c)) return "Agenda: toque para permitir ler o calendário";
        long agora = System.currentTimeMillis();
        Calendar fim = Calendar.getInstance();
        fim.add(Calendar.DAY_OF_YEAR, 2);
        fim.set(Calendar.HOUR_OF_DAY, 0);
        fim.set(Calendar.MINUTE, 0);
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, agora - 3600000L);
        ContentUris.appendId(b, fim.getTimeInMillis());
        StringBuilder s = new StringBuilder();
        int n = 0;
        try (Cursor cur = c.getContentResolver().query(b.build(),
                new String[]{CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY},
                null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (cur != null && cur.moveToNext() && n < 3) {
                long ini = cur.getLong(1), fi = cur.getLong(2);
                boolean dia = cur.getInt(3) == 1;
                if (fi < agora && !dia) continue;
                String t = cur.getString(0);
                s.append(n == 0 ? "" : "; ");
                if (dia) s.append(DateUtils.isToday(ini) ? "hoje" : "amanhã").append(", o dia todo");
                else s.append(DateUtils.isToday(ini) ? "hoje" : "amanhã").append(" às ").append(DateUtils.formatDateTime(c, ini, DateUtils.FORMAT_SHOW_TIME));
                s.append(", ").append(t == null || t.isEmpty() ? "sem título" : t);
                n++;
            }
        } catch (Exception e) { return "Agenda: não consegui ler o calendário"; }
        return n == 0 ? "Agenda: nada hoje nem amanhã" : "Agenda: " + s + ".";
    }
}

package br.lancador.app;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.CancellationSignal;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Localização (1.5): "onde estou?" (a rua e o número mais perto, pelo GPS), lugares salvos ("salve aqui como casa")
 * para as rotinas de chegar e sair, para a bússola e para traçar o caminho. Os lugares ficam só no celular.
 */
final class Lugares {
    private Lugares() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("lugares", Context.MODE_PRIVATE); }

    static boolean permitido(Context c) { return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    static synchronized List<JSONObject> lista(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(prefs(c).getString("lista", "[]")); for (int k = 0; k < a.length(); k++) l.add(a.getJSONObject(k)); } catch (Exception e) { /* nada */ }
        return l;
    }

    static synchronized void salvar(Context c, List<JSONObject> l) {
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        prefs(c).edit().putString("lista", a.toString()).apply();
        Gatilhos.reprogramar(c);
    }

    static String nomes(Context c) {
        StringBuilder s = new StringBuilder();
        for (JSONObject o : lista(c)) s.append(s.length() > 0 ? ", " : "").append(o.optString("nome"));
        return s.toString();
    }

    static JSONObject achar(Context c, String nome) {
        String a = Acoes.simples(nome);
        if (a.isEmpty()) return null;
        for (JSONObject o : lista(c)) if (Acoes.simples(o.optString("nome")).equals(a)) return o;
        for (JSONObject o : lista(c)) { String b = Acoes.simples(o.optString("nome")); if (b.contains(a) || a.contains(b)) return o; }
        return null;
    }

    static double[] coordenadas(Context c, String nome) {
        JSONObject o = achar(c, nome);
        return o == null ? null : new double[]{o.optDouble("lat"), o.optDouble("lon")};
    }

    /** Onde o celular está agora (espera o GPS até 20 segundos). Chamar fora da linha principal. */
    static Location agora(Context c) throws Exception {
        if (!permitido(c)) throw new Exception("Falta a permissão da localização. Abra Lugares, na tela da assistente, para permitir.");
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) throw new Exception("este celular não tem localização.");
        if (!lm.isLocationEnabled()) throw new Exception("a localização do celular está desligada. Peça: ligue a localização.");
        Location ultima = null;
        for (String p : lm.getProviders(true)) {
            try { Location l = lm.getLastKnownLocation(p); if (l != null && (ultima == null || l.getTime() > ultima.getTime())) ultima = l; } catch (SecurityException e) { /* nada */ }
        }
        if (ultima != null && System.currentTimeMillis() - ultima.getTime() < 20000 && ultima.getAccuracy() < 40) return ultima;
        if (Build.VERSION.SDK_INT >= 30) {
            final Location[] r = {null};
            final Object trava = new Object();
            final boolean[] veio = {false};
            String prov = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                    : Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER) ? LocationManager.FUSED_PROVIDER : LocationManager.NETWORK_PROVIDER;
            CancellationSignal cs = new CancellationSignal();
            lm.getCurrentLocation(prov, cs, c.getMainExecutor(), l -> { synchronized (trava) { r[0] = l; veio[0] = true; trava.notifyAll(); } });
            synchronized (trava) { long fim = System.currentTimeMillis() + 20000; while (!veio[0] && System.currentTimeMillis() < fim) trava.wait(500); }
            if (!veio[0]) cs.cancel();
            if (r[0] != null) return r[0];
        }
        if (ultima != null) return ultima;
        throw new Exception("o GPS não respondeu. Tente perto de uma janela ou ao ar livre.");
    }

    @SuppressWarnings("deprecation")
    static String endereco(Context c, double lat, double lon) {
        try {
            if (!Geocoder.isPresent()) return "";
            List<Address> as = new Geocoder(c, new Locale("pt", "BR")).getFromLocation(lat, lon, 1);
            if (as == null || as.isEmpty()) return "";
            Address a = as.get(0);
            StringBuilder s = new StringBuilder();
            if (a.getThoroughfare() != null) s.append(a.getThoroughfare());
            if (a.getSubThoroughfare() != null) s.append(", ").append(a.getSubThoroughfare());
            if (a.getSubLocality() != null) s.append(s.length() > 0 ? ", " : "").append(a.getSubLocality());
            if (a.getLocality() != null) s.append(s.length() > 0 ? ", " : "").append(a.getLocality());
            else if (a.getSubAdminArea() != null) s.append(s.length() > 0 ? ", " : "").append(a.getSubAdminArea());
            if (s.length() == 0 && a.getMaxAddressLineIndex() >= 0) s.append(a.getAddressLine(0));
            return s.toString();
        } catch (Exception e) { return ""; }
    }

    static String metros(float m) {
        if (m < 1000) return Math.round(m) + " metros";
        return String.format(new Locale("pt", "BR"), "%.1f quilômetros", m / 1000f);
    }

    /** "Você está na Rua X, 120, Centro. A 30 metros de Casa." */
    static String ondeEstou(Context c) throws Exception {
        Location l = agora(c);
        String e = endereco(c, l.getLatitude(), l.getLongitude());
        StringBuilder s = new StringBuilder(e.isEmpty() ? "Não achei o nome da rua (precisa de internet)." : "Você está perto de " + e + ".");
        JSONObject perto = null;
        float melhor = Float.MAX_VALUE;
        for (JSONObject o : lista(c)) {
            float[] d = new float[1];
            Location.distanceBetween(l.getLatitude(), l.getLongitude(), o.optDouble("lat"), o.optDouble("lon"), d);
            if (d[0] < melhor) { melhor = d[0]; perto = o; }
        }
        if (perto != null && melhor < 3000) s.append(" A ").append(metros(melhor)).append(" de ").append(perto.optString("nome")).append('.');
        if (l.getAccuracy() > 50) s.append(" O GPS está impreciso, uns ").append(Math.round(l.getAccuracy())).append(" metros.");
        return s.toString();
    }

    /** Salva onde o celular está agora com um nome. */
    static String salvarAqui(Context c, String nome) throws Exception {
        if (nome == null || nome.trim().isEmpty()) throw new Exception("Diga o nome do lugar.");
        Location l = agora(c);
        List<JSONObject> lista = lista(c);
        JSONObject velho = null;
        for (JSONObject o : lista) if (Acoes.simples(o.optString("nome")).equals(Acoes.simples(nome))) velho = o;
        if (velho != null) lista.remove(velho);
        lista.add(new JSONObject().put("nome", nome.trim()).put("lat", l.getLatitude()).put("lon", l.getLongitude())
                .put("endereco", endereco(c, l.getLatitude(), l.getLongitude())).put("quando", System.currentTimeMillis()));
        salvar(c, lista);
        return "Lugar " + nome.trim() + " salvo" + (velho != null ? " de novo, no lugar do antigo." : ".");
    }
}

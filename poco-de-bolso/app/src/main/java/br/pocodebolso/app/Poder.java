package br.pocodebolso.app;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Mudanças no celular. Com as permissões dadas uma vez pelo Shizuku (preparar), quase tudo aqui funciona depois com ele desligado.
 * Só leitura e escrita de configuração; nada de tela. Vazio = deu certo; senão, o motivo.
 */
final class Poder {
    private Poder() {}
    static final String TALKBACK = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService";

    static boolean seguro(Context c) { return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED; }
    static boolean sistema(Context c) { return Settings.System.canWrite(c); }
    static boolean silencio(Context c) { return ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).isNotificationPolicyAccessGranted(); }

    /** Dá a este app, de uma vez, o que ele usa. */
    static String preparar(Context c) {
        String p = c.getPackageName();
        List<String> cmds = new ArrayList<>();
        cmds.add("pm grant " + p + " android.permission.WRITE_SECURE_SETTINGS");
        cmds.add("cmd appops set " + p + " WRITE_SETTINGS allow");
        cmds.add("cmd appops set " + p + " REQUEST_INSTALL_PACKAGES allow");
        if (Build.VERSION.SDK_INT >= 30) cmds.add("cmd appops set --uid " + p + " MANAGE_EXTERNAL_STORAGE allow");
        if (Build.VERSION.SDK_INT >= 33) cmds.add("pm grant " + p + " android.permission.POST_NOTIFICATIONS");
        cmds.add("cmd notification allow_dnd " + p);
        List<String> e = new ArrayList<>();
        for (String s : cmds) { Shell.Saida r = Shell.rodar(s); if (!r.ok() || r.texto.contains("Exception")) e.add(r.bloqueada() ? Shell.BLOQUEIO : Tela.curto(r.texto.split("\n")[0])); }
        return e.isEmpty() ? "" : String.join(" ", new java.util.LinkedHashSet<>(e));
    }

    // ---------------------------------------------------------------- configurações

    static String ler(Context c, String espaco, String chave) {
        try {
            String v = espaco.equals("secure") ? Settings.Secure.getString(c.getContentResolver(), chave) : espaco.equals("global") ? Settings.Global.getString(c.getContentResolver(), chave) : Settings.System.getString(c.getContentResolver(), chave);
            return v;
        } catch (SecurityException e) { // o Android esconde algumas chaves dos apps comuns
            if (!Shell.pronto()) return null;
            String v = Shell.texto("settings get " + espaco + " " + chave);
            return v.equals("null") ? null : v;
        }
    }
    static String definir(Context c, String espaco, String chave, String valor, String descricao) {
        String antes = ler(c, espaco, chave);
        if (valor == null ? antes == null : valor.equals(antes)) return "";
        String e = por(c, espaco, chave, valor);
        if (e.isEmpty() && descricao != null) Dados.juntar(c, "desfazer", Dados.obj("quando", Dados.agora(), "descricao", descricao, "espaco", espaco, "chave", chave, "valor", antes == null ? JSONObject.NULL : antes), 100);
        return e;
    }
    private static String por(Context c, String espaco, String chave, String valor) {
        try {
            if (espaco.equals("secure") && seguro(c) && Settings.Secure.putString(c.getContentResolver(), chave, valor)) return "";
            if (espaco.equals("global") && seguro(c) && Settings.Global.putString(c.getContentResolver(), chave, valor)) return "";
            if (espaco.equals("system") && sistema(c) && Settings.System.putString(c.getContentResolver(), chave, valor)) return "";
        } catch (Exception e) { /* chave que o Android não deixa um app mudar: tenta pelo Shizuku */ }
        if (!Shell.pronto()) return "preciso do Shizuku ligado para mudar isso";
        return Shell.rodar(valor == null ? "settings delete " + espaco + " " + chave : "settings put " + espaco + " " + chave + " " + Leitores.aspas(valor)).erro();
    }

    /** Desfaz o item i da lista. */
    static String desfazer(Context c, int i) {
        JSONObject o = Dados.lista(c, "desfazer").optJSONObject(i);
        if (o == null) return "não achei essa mudança";
        String e;
        if (o.has("chave")) e = por(c, o.optString("espaco"), o.optString("chave"), o.isNull("valor") ? null : o.optString("valor"));
        else { Shell.Saida s = Shell.rodar(o.optString("comando")); e = s.erro(); if (e.isEmpty() && s.texto.contains("Exception")) e = s.texto; }
        if (e.isEmpty()) Dados.tirar(c, "desfazer", i);
        return e;
    }

    // ---------------------------------------------------------------- som, tela, não perturbe

    static int volume(Context c, int canal) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return Math.round(a.getStreamVolume(canal) * 100f / Math.max(1, a.getStreamMaxVolume(canal)));
    }
    static String volume(Context c, int canal, int porCento) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int alvo = Math.round(Math.max(0, Math.min(100, porCento)) * a.getStreamMaxVolume(canal) / 100f);
        if (Build.VERSION.SDK_INT >= 28) alvo = Math.max(alvo, a.getStreamMinVolume(canal));
        try { a.setStreamVolume(canal, alvo, 0); return ""; } catch (SecurityException e) { return "o Não perturbe não deixou mudar o volume"; }
    }
    static String toque(Context c, int modo) {
        try { ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).setRingerMode(modo); return ""; } catch (SecurityException e) { return "falta a permissão de Não perturbe. Use Dar as permissões de uma vez"; }
    }
    static boolean naoPerturbe(Context c) { return ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL; }
    static String naoPerturbe(Context c, boolean ligar) {
        if (silencio(c)) { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).setInterruptionFilter(ligar ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL); return ""; }
        return Shell.rodar("cmd notification set_dnd " + (ligar ? "priority" : "off")).erro();
    }
    static String brilho(Context c, int porCento) {
        String e = definir(c, "system", "screen_brightness_mode", "0", null);
        if (!e.isEmpty()) return e;
        float f = Math.max(1, Math.min(100, porCento)) / 100f;
        if (Shell.pronto() && Shell.rodar("cmd display set-brightness " + f).ok()) return "";
        return definir(c, "system", "screen_brightness", "" + Math.max(1, Math.round(f * 255)), null);
    }

    // ---------------------------------------------------------------- TalkBack

    static boolean talkback(Context c) { String s = ler(c, "secure", "enabled_accessibility_services"); return s != null && s.toLowerCase(java.util.Locale.ROOT).contains("talkback") && "1".equals(ler(c, "secure", "accessibility_enabled")); }
    /** Lembra qual TalkBack estava ligado, para religar o mesmo. */
    static void lembrarTalkback(Context c) {
        String x = Leitores.componenteTalkback(ler(c, "secure", "enabled_accessibility_services"));
        if (x != null) Dados.prefs(c).edit().putString("talkback", x).apply();
    }
    static String talkback(Context c, boolean ligar) {
        lembrarTalkback(c);
        String e = definir(c, "secure", "enabled_accessibility_services", Leitores.servicosCom(ler(c, "secure", "enabled_accessibility_services"), ligar, Dados.prefs(c).getString("talkback", TALKBACK)), null);
        if (e.isEmpty() && ligar) e = definir(c, "secure", "accessibility_enabled", "1", null);
        return e;
    }

    // ---------------------------------------------------------------- anúncios

    static boolean semAnuncios(Context c) { return "dns.adguard-dns.com".equals(ler(c, "global", "private_dns_specifier")) && "hostname".equals(ler(c, "global", "private_dns_mode")); }
    static String semAnuncios(Context c, boolean ligar) {
        if (semAnuncios(c) == ligar) return "";
        android.content.SharedPreferences p = Dados.prefs(c);
        if (ligar) {
            p.edit().putString("dns_modo", ler(c, "global", "private_dns_mode")).putString("dns_nome", ler(c, "global", "private_dns_specifier")).apply();
            String e = definir(c, "global", "private_dns_specifier", "dns.adguard-dns.com", null);
            return e.isEmpty() ? definir(c, "global", "private_dns_mode", "hostname", null) : e;
        }
        String e = definir(c, "global", "private_dns_mode", p.getString("dns_modo", null) == null ? "opportunistic" : p.getString("dns_modo", ""), null);
        return e.isEmpty() ? definir(c, "global", "private_dns_specifier", p.getString("dns_nome", null), null) : e;
    }

    // ---------------------------------------------------------------- modo banco

    /** Encerra o Shizuku e desliga a depuração. Devolve o relato do que conseguiu e do que ficou ligado. */
    static String banco(Context c) {
        android.content.SharedPreferences p = Dados.prefs(c);
        String adb = ler(c, "global", "adb_enabled"), wifi = ler(c, "global", "adb_wifi_enabled"), dev = ler(c, "global", "development_settings_enabled");
        if (!p.getBoolean("banco", false)) p.edit().putString("b_adb", adb).putString("b_wifi", wifi).putString("b_dev", dev).putBoolean("banco", true).apply();
        if (!seguro(c) && Shell.pronto()) Shell.rodar("pm grant " + c.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS");
        boolean parou = Shell.encerrar();
        if (seguro(c)) {
            por(c, "global", "adb_wifi_enabled", "0"); por(c, "global", "adb_enabled", "0"); por(c, "global", "development_settings_enabled", "0");
            Shell.dormir(600);
        }
        List<String> on = new ArrayList<>();
        if (!parou || Shell.rodando()) on.add("o Shizuku");
        if ("1".equals(ler(c, "global", "adb_enabled"))) on.add("a depuração USB");
        if ("1".equals(ler(c, "global", "adb_wifi_enabled"))) on.add("a depuração por Wi-Fi");
        if ("1".equals(ler(c, "global", "development_settings_enabled"))) on.add("as opções do desenvolvedor");
        return on.isEmpty() ? "" : "Ainda ficou ligado: " + String.join(", ", on);
    }
    static String sairDoBanco(Context c) {
        android.content.SharedPreferences p = Dados.prefs(c);
        if (!seguro(c)) { p.edit().remove("banco").apply(); return "Religue na mão as opções do desenvolvedor e depois o Shizuku"; }
        String e = "";
        for (String[] x : new String[][]{{"development_settings_enabled", "b_dev"}, {"adb_enabled", "b_adb"}, {"adb_wifi_enabled", "b_wifi"}}) if ("1".equals(p.getString(x[1], null)) && e.isEmpty()) e = por(c, "global", x[0], "1");
        if (e.isEmpty()) p.edit().remove("banco").apply();
        return e;
    }

    // ---------------------------------------------------------------- perfis

    static JSONArray perfis(Context c) {
        JSONArray l = Dados.lista(c, "perfis");
        if (l.length() == 0) {
            l.put(Dados.obj("nome", "Atendimento", "midia", 60, "toque", "vibrar", "dnd", "sim", "brilho", -1, "tela", 10, "esconder", new JSONArray()));
            l.put(Dados.obj("nome", "Noite", "midia", 25, "toque", "mudo", "dnd", "sim", "brilho", 5, "tela", 1, "esconder", new JSONArray()));
            Dados.guardar(c, "perfis", l);
        }
        return l;
    }
    static JSONObject deAgora(Context c, String nome) {
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        String b = ler(c, "system", "screen_brightness"), modo = ler(c, "system", "screen_brightness_mode"), t = ler(c, "system", "screen_off_timeout");
        int brilho = -1, tela = -1;
        try { if ("0".equals(modo)) brilho = Math.max(1, Math.min(100, Math.round(Integer.parseInt(b) * 100f / 255))); } catch (Exception e) { /* automático */ }
        try { long ms = Long.parseLong(t); tela = ms > 0 && ms < 86400000 ? (int) Math.max(1, ms / 60000) : -1; } catch (Exception e) { /* desconhecido */ }
        return Dados.obj("nome", nome, "midia", volume(c, AudioManager.STREAM_MUSIC), "toque", a.getRingerMode() == AudioManager.RINGER_MODE_NORMAL ? "normal" : a.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE ? "vibrar" : "mudo",
                "dnd", naoPerturbe(c) ? "sim" : "nao", "brilho", brilho, "tela", tela, "esconder", new JSONArray());
    }
    static String ativar(Context c, JSONObject p) {
        android.content.SharedPreferences q = Dados.prefs(c);
        if (q.getString("perfil_antes", null) == null) {
            JSONObject antes = deAgora(c, "antes");
            try { antes.put("brilho_modo", "" + ler(c, "system", "screen_brightness_mode")); antes.put("brilho_valor", "" + ler(c, "system", "screen_brightness")); antes.put("tela_ms", "" + ler(c, "system", "screen_off_timeout")); } catch (Exception e) { /* chaves fixas */ }
            q.edit().putString("perfil_antes", antes.toString()).apply();
        }
        List<String> e = aplicar(c, p);
        JSONArray l = p.optJSONArray("esconder");
        if (l != null && l.length() > 0) {
            if (!Shell.pronto()) e.add("para esconder apps, ligue o Shizuku");
            else { List<String> x = new ArrayList<>(); for (int i = 0; i < l.length(); i++) x.add(l.optString(i)); x = Apps.esconder(c, x); if (!x.isEmpty()) e.add("não consegui esconder " + String.join(", ", x)); }
        }
        q.edit().putString("perfil_nome", p.optString("nome")).apply();
        return String.join("; ", e);
    }
    private static List<String> aplicar(Context c, JSONObject p) {
        List<String> e = new ArrayList<>();
        String t = p.optString("toque"), d = p.optString("dnd");
        if (!t.isEmpty()) e.add(toque(c, t.equals("normal") ? AudioManager.RINGER_MODE_NORMAL : t.equals("vibrar") ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_SILENT));
        if (!d.isEmpty()) e.add(naoPerturbe(c, d.equals("sim")));
        if (p.optInt("midia", -1) >= 0) e.add(volume(c, AudioManager.STREAM_MUSIC, p.optInt("midia")));
        if (p.optInt("brilho", -1) > 0) e.add(brilho(c, p.optInt("brilho")));
        if (p.optInt("tela", -1) > 0) e.add(definir(c, "system", "screen_off_timeout", "" + p.optInt("tela") * 60000L, null));
        e.removeIf(String::isEmpty);
        return e;
    }
    /** Volta ao que era antes do perfil ou do empréstimo. */
    static String voltar(Context c) {
        android.content.SharedPreferences q = Dados.prefs(c);
        List<String> e = new ArrayList<>();
        try {
            JSONObject a = new JSONObject(q.getString("perfil_antes", "{}"));
            if (a.length() > 0) {
                a.put("brilho", -1); a.put("tela", -1);
                e = aplicar(c, a);
                if (a.optString("tela_ms").matches("\\d+")) e.add(definir(c, "system", "screen_off_timeout", a.optString("tela_ms"), null));
                if (a.optString("brilho_valor").matches("\\d+")) e.add(definir(c, "system", "screen_brightness", a.optString("brilho_valor"), null));
                if (a.optString("brilho_modo").matches("\\d")) e.add(definir(c, "system", "screen_brightness_mode", a.optString("brilho_modo"), null));
            }
        } catch (Exception x) { e.add(Dados.motivo(x)); }
        if (Dados.lista(c, "escondidos").length() > 0) {
            if (!Shell.pronto()) e.add("há apps escondidos, ligue o Shizuku e toque de novo");
            else { List<String> f = Apps.mostrarTodos(c); if (!f.isEmpty()) e.add("não consegui mostrar " + String.join(", ", f)); }
        }
        e.removeIf(String::isEmpty);
        if (e.isEmpty()) q.edit().remove("perfil_antes").remove("perfil_nome").apply();
        return String.join("; ", e);
    }
}

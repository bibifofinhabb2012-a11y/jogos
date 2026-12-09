package br.lancador.app;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Relatórios falados (1.5): bateria (e os apps mais usados hoje) e espaço (as pastas maiores). */
final class Relatorio {
    private Relatorio() {}

    static boolean temUso(Context c) {
        AppOpsManager ao = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        if (ao == null) return false;
        int m = ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName());
        return m == AppOpsManager.MODE_ALLOWED;
    }

    /** Libera o uso dos apps pelo Shizuku (sem a tela de Acesso ao uso). Fora da linha principal. */
    static boolean liberarUso(Context c) {
        if (!Privilegio.pronto()) return false;
        Privilegio.rodar("appops set " + c.getPackageName() + " GET_USAGE_STATS allow");
        return temUso(c);
    }

    static String bateria(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        StringBuilder s = new StringBuilder();
        if (i != null) {
            int nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), esc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int pct = esc > 0 ? nivel * 100 / esc : nivel;
            int plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            float temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            s.append("Bateria em ").append(pct).append(" por cento");
            s.append(plug != 0 ? ", carregando" : ", sem carregador").append('.');
            BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            if (plug != 0 && bm != null && android.os.Build.VERSION.SDK_INT >= 28) {
                long ms = bm.computeChargeTimeRemaining();
                if (ms > 0) s.append(" Fica cheia em ").append(tempo(ms)).append('.');
            }
            if (temp > 0) s.append(String.format(new Locale("pt", "BR"), " Temperatura: %.0f graus%s.", temp, temp >= 42 ? ", quente" : ""));
            int saude = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0);
            if (saude == BatteryManager.BATTERY_HEALTH_OVERHEAT) s.append(" Atenção: superaquecida.");
            else if (saude == BatteryManager.BATTERY_HEALTH_DEAD) s.append(" A bateria está gasta.");
        }
        if (temUso(c)) {
            List<String[]> l = maisUsados(c, 5);
            if (!l.isEmpty()) {
                s.append(" Apps mais usados hoje, com a tela ligada (os que mais gastam): ");
                for (int k = 0; k < l.size(); k++) s.append(k > 0 ? "; " : "").append(l.get(k)[0]).append(", ").append(l.get(k)[1]);
                s.append('.');
            }
        } else s.append(" Para saber quais apps mais gastam, libere o uso dos apps em Relatório.");
        return s.toString();
    }

    static List<String[]> maisUsados(Context c, int max) {
        List<String[]> r = new ArrayList<>();
        UsageStatsManager um = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        if (um == null) return r;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        Map<String, UsageStats> m = um.queryAndAggregateUsageStats(cal.getTimeInMillis(), System.currentTimeMillis());
        List<UsageStats> l = new ArrayList<>(m.values());
        Collections.sort(l, (a, b) -> Long.compare(b.getTotalTimeInForeground(), a.getTotalTimeInForeground()));
        PackageManager pm = c.getPackageManager();
        for (UsageStats u : l) {
            if (r.size() >= max) break;
            if (u.getTotalTimeInForeground() < 60000 || u.getPackageName().equals(c.getPackageName())) continue;
            String nome;
            try { nome = pm.getApplicationLabel(pm.getApplicationInfo(u.getPackageName(), 0)).toString(); } catch (Exception e) { continue; }
            r.add(new String[]{nome, tempo(u.getTotalTimeInForeground())});
        }
        return r;
    }

    static String tempo(long ms) {
        long min = ms / 60000;
        if (min < 60) return min + (min == 1 ? " minuto" : " minutos");
        long h = min / 60; min %= 60;
        return h + (h == 1 ? " hora" : " horas") + (min > 0 ? " e " + min + " minutos" : "");
    }

    static String tamanho(long b) {
        if (b < 1024L * 1024) return Math.max(1, b / 1024) + " KB";
        if (b < 1024L * 1024 * 1024) return Math.round(b / (1024.0 * 1024)) + " MB";
        return String.format(new Locale("pt", "BR"), "%.1f GB", b / (1024.0 * 1024 * 1024));
    }

    /** Espaço livre e as pastas maiores (com Acesso a todos os arquivos). Pode demorar: fora da linha principal. */
    static String espaco(Context c) {
        StatFs st = new StatFs(Environment.getDataDirectory().getPath());
        long total = st.getTotalBytes(), livre = st.getAvailableBytes();
        StringBuilder s = new StringBuilder("Livres ").append(tamanho(livre)).append(" de ").append(tamanho(total))
                .append(", ").append(total > 0 ? livre * 100 / total : 0).append(" por cento.");
        if (!ArquivosActivity.temAcessoTotal()) { s.append(" Para ver as pastas maiores, dê o acesso a todos os arquivos em Arquivos."); return s.toString(); }
        File raiz = Environment.getExternalStorageDirectory();
        String[] pastas = {"DCIM", "Pictures", "Movies", "Download", "Music", "Documents", "Android/media/com.whatsapp/WhatsApp/Media",
                "Android/media/com.whatsapp.w4b/WhatsApp Business/Media", "Android/media/org.telegram.messenger", "Telegram", "Recordings", "MIUI"};
        List<Object[]> l = new ArrayList<>();
        for (String p : pastas) {
            File f = new File(raiz, p);
            if (!f.isDirectory()) continue;
            long t = medir(f, 0, new long[]{0});
            if (t > 50L * 1024 * 1024) l.add(new Object[]{nomeDaPasta(p), t});
        }
        Collections.sort(l, (a, b) -> Long.compare((long) b[1], (long) a[1]));
        if (!l.isEmpty()) {
            s.append(" O que mais ocupa: ");
            for (int k = 0; k < Math.min(6, l.size()); k++) s.append(k > 0 ? "; " : "").append(l.get(k)[0]).append(", ").append(tamanho((long) l.get(k)[1]));
            s.append('.');
        }
        return s.toString();
    }

    private static String nomeDaPasta(String p) {
        if (p.contains("whatsapp.w4b")) return "WhatsApp Business";
        if (p.contains("whatsapp")) return "WhatsApp (fotos, vídeos e áudios)";
        if (p.equals("DCIM")) return "Câmera (DCIM)";
        if (p.equals("Pictures")) return "Imagens";
        if (p.equals("Movies")) return "Vídeos";
        if (p.equals("Music")) return "Músicas";
        if (p.equals("Documents")) return "Documentos";
        if (p.equals("Recordings")) return "Gravações";
        if (p.contains("telegram")) return "Telegram";
        return p;
    }

    private static long medir(File f, int nivel, long[] contador) {
        if (nivel > 12 || contador[0] > 200000) return 0;
        File[] fs = f.listFiles();
        if (fs == null) return 0;
        long t = 0;
        for (File x : fs) {
            contador[0]++;
            if (x.isDirectory()) t += medir(x, nivel + 1, contador);
            else t += x.length();
        }
        return t;
    }
}

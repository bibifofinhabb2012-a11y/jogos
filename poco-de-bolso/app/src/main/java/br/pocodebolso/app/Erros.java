package br.pocodebolso.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Travamentos, diário de um app, diagnóstico, raio X, o que mudou e a lista de relatórios. */
final class Erros {
    static final String LER_CRASH = "logcat -b crash -d -v threadtime -t 4000";
    final MainActivity t;
    Erros(MainActivity t) { this.t = t; }

    void pagina() {
        t.abrir("Erros e relatórios", () -> {
            t.botao("Um app travou agora", true, () -> ultimo(null));
            t.botao("Quem mais travou", this::quem);
            String d = Dados.prefs(t).getString("diario_app", "");
            if (!d.isEmpty()) t.botao("Terminar o diário de " + Apps.nome(t, d), true, this::terminarDiario);
            else t.botao("Gravar o diário de um app", () -> escolherApp("Diário de qual app?", this::diario));
            t.botao("App que não respondeu", () -> t.fazer("Lendo.", () -> Shell.rodar("dumpsys dropbox --print data_app_anr | tail -n 400", 60, 600_000).texto, s -> t.resultado("Apps que não responderam", s)));
            t.secao("Celular inteiro");
            t.botao("Diagnóstico", () -> t.fazer("Montando o diagnóstico.", () -> diagnostico(t), s -> t.resultado("Diagnóstico", s)));
            t.botao("O que mudou desde a última vez", () -> t.fazer("Comparando.", () -> mudou(t), s -> t.resultado("O que mudou", s)));
            t.botao("Raio X completo", this::raioX);
            t.secao("Guardados");
            t.entrada("Relatórios", "" + Dados.relatorios(t).size(), this::relatorios);
        });
    }
    private void escolherApp(String nome, Tela.Aceita<String> ao) {
        List<Apps.App> l = Apps.instalados(t, false);
        t.escolher(nome, Tela.nomes(l).toArray(new String[0]), k -> ao.aceitar(l.get(k).pacote));
    }

    // ---------------------------------------------------------------- travamentos

    static String relatorio(Context c, Leitores.Travamento x, int vezes) {
        String v = "desconhecida";
        try { v = c.getPackageManager().getPackageInfo(x.pacote, 0).versionName; } catch (Exception e) { /* desinstalado */ }
        return "App: " + Apps.nome(c, x.pacote) + "\nPacote: " + x.pacote + "\nVersão instalada agora: " + v + "\nQuando: " + (x.quando.isEmpty() ? "não informado" : x.quando)
                + "\nVezes no registro: " + vezes + "\nCelular: " + android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE
                + "\n\nO que aconteceu: " + Leitores.explicarErro(x.motivo) + "\nErro: " + (x.motivo.isEmpty() ? "não informado" : x.motivo) + "\n\nTexto técnico:\n" + x.bloco;
    }
    void doApp(String p) { ultimo(p); }
    private void ultimo(String pacote) {
        if (!Shell.pronto()) { t.falar("Para ler os erros dos outros apps, preciso do Shizuku ligado."); return; }
        t.fazer("Procurando o erro.", () -> {
            List<Leitores.Travamento> l = Leitores.travamentos(Shell.texto(LER_CRASH));
            if (pacote != null) l.removeIf(x -> !x.pacote.equals(pacote));
            return l;
        }, l -> {
            if (l.isEmpty()) { t.falar(pacote == null ? "O Android não registrou nenhum travamento desde que ligou." : "Nenhum travamento registrado deste app desde que o celular ligou."); return; }
            Leitores.Travamento x = l.get(l.size() - 1);
            t.resultado("Erro de " + Apps.nome(t, x.pacote), relatorio(t, x, Leitores.contar(l).get(x.pacote)));
            t.falar(Apps.nome(t, x.pacote) + " travou às " + x.quando + ". " + Leitores.explicarErro(x.motivo));
        });
    }
    private void quem() {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        t.fazer("Lendo.", () -> Leitores.contar(Leitores.travamentos(Shell.texto(LER_CRASH))), m -> t.abrir("Quem mais travou", () -> {
            if (m.isEmpty()) t.texto("Nenhum travamento desde que o celular ligou.");
            List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
            l.sort((a, b) -> b.getValue() - a.getValue());
            for (Map.Entry<String, Integer> e : l) t.entrada(Apps.nome(t, e.getKey()), e.getValue() == 1 ? "1 vez" : e.getValue() + " vezes", () -> ultimo(e.getKey()));
        }));
    }

    // ---------------------------------------------------------------- diário: marca a hora, a pessoa repete o problema, e colhe

    void diario(String pacote) {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        if (pacote.equals(t.getPackageName())) { t.falar("Para este app, use o autoteste."); return; }
        t.fazer(null, () -> Shell.texto("date '+%m-%d %H:%M:%S.000'"), s -> {
            if (!s.matches("\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.000")) { t.falar("Não consegui marcar a hora: " + Tela.curto(s)); return; }
            Dados.prefs(t).edit().putString("diario_app", pacote).putString("diario_hora", s).apply();
            t.confirmar("Diário começado. Abra " + Apps.nome(t, pacote) + ", repita o problema e volte aqui em Erros e relatórios, Terminar o diário.", "Abrir o app", () -> t.apps.abrirApp(pacote));
        });
    }
    private void terminarDiario() {
        String p = Dados.prefs(t).getString("diario_app", ""), hora = Dados.prefs(t).getString("diario_hora", "");
        t.fazer("Colhendo o diário.", () -> {
            int uid = t.getPackageManager().getApplicationInfo(p, 0).uid;
            Shell.Saida s = Shell.rodar("logcat -d -v threadtime --uid=" + uid + " -T " + Leitores.aspas(hora), 60, 1_500_000);
            if (s.cod == -1) throw new Exception(s.texto);
            String linhas = s.texto;
            int e = 0, w = 0;
            for (String l : linhas.split("\n")) { if (l.matches("^\\S+ \\S+\\s+\\d+\\s+\\d+ [EF] .*")) e++; if (l.matches("^\\S+ \\S+\\s+\\d+\\s+\\d+ W .*")) w++; }
            List<Leitores.Travamento> tr = Leitores.travamentos(linhas);
            return "Diário de " + Apps.nome(t, p) + ", desde " + hora + "\nErros: " + e + ". Alertas: " + w + ". Travamentos: " + tr.size() + "."
                    + (tr.isEmpty() ? "" : "\n" + Leitores.explicarErro(tr.get(tr.size() - 1).motivo) + "\nErro: " + tr.get(tr.size() - 1).motivo) + "\n\n" + linhas;
        }, s -> { Dados.prefs(t).edit().remove("diario_app").remove("diario_hora").apply(); t.redesenhar(); t.resultado("Diário de " + Apps.nome(t, p), s); });
    }

    // ---------------------------------------------------------------- diagnóstico

    static String diagnostico(Context c) {
        StringBuilder b = new StringBuilder("Diagnóstico de " + Dados.agora() + "\n\n");
        b.append("Modelo: ").append(android.os.Build.MODEL).append(". Android ").append(android.os.Build.VERSION.RELEASE).append(", API ").append(android.os.Build.VERSION.SDK_INT).append(".\n");
        android.app.ActivityManager.MemoryInfo m = new android.app.ActivityManager.MemoryInfo();
        ((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        b.append("Memória: ").append(Leitores.tamanho(m.availMem)).append(" livres de ").append(Leitores.tamanho(m.totalMem)).append(".\n");
        android.os.StatFs s = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
        b.append("Armazenamento: ").append(Leitores.tamanho(s.getAvailableBytes())).append(" livres de ").append(Leitores.tamanho(s.getTotalBytes())).append(".\n");
        b.append("Ligado há ").append(android.os.SystemClock.elapsedRealtime() / 3600000).append(" horas.\nShizuku: ").append(Shell.estado(c)).append(".\n");
        if (!Shell.pronto()) return b.append("\nCom o Shizuku ligado, o diagnóstico traz também bateria, maiores apps, permissões e travamentos.").toString();
        b.append(Leitores.bateria(Shell.texto("dumpsys battery"))).append("\n");
        String d = Shell.texto("dumpsys diskstats");
        b.append("\nDez maiores apps:\n");
        List<Map.Entry<String, Long>> l = new ArrayList<>(Leitores.tamanhos(d, "App Sizes", "App Data Sizes", "Cache Sizes").entrySet());
        l.sort((x, y) -> Long.compare(y.getValue(), x.getValue()));
        for (int i = 0; i < Math.min(10, l.size()); i++) b.append(Apps.nome(c, l.get(i).getKey())).append(": ").append(Leitores.tamanho(l.get(i).getValue())).append("\n");
        b.append("\nServiços de acessibilidade ligados, confira se conhece todos:\n");
        String ac = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_accessibility_services");
        b.append(ac == null || ac.isEmpty() ? "nenhum" : ac.replace(":", "\n")).append("\n\nTravamentos por app:\n");
        Map<String, Integer> tr = Leitores.contar(Leitores.travamentos(Shell.texto(LER_CRASH)));
        if (tr.isEmpty()) b.append("nenhum registrado\n");
        for (Map.Entry<String, Integer> e : tr.entrySet()) b.append(Apps.nome(c, e.getKey())).append(": ").append(e.getValue()).append("\n");
        return b.toString().trim();
    }

    // ---------------------------------------------------------------- o que mudou

    static JSONObject foto(Context c) {
        JSONObject apps = new JSONObject();
        for (android.content.pm.PackageInfo i : c.getPackageManager().getInstalledPackages(android.content.pm.PackageManager.GET_PERMISSIONS)) {
            if ((i.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            JSONArray p = new JSONArray();
            if (i.requestedPermissions != null) for (int k = 0; k < i.requestedPermissions.length; k++) {
                String n = i.requestedPermissions[k], bonito = Leitores.nomePermissao(n);
                if ((i.requestedPermissionsFlags[k] & android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0 && !bonito.equals(bonito.toUpperCase(Locale.ROOT))) p.put(bonito);
            }
            try { apps.put(i.packageName, Dados.obj("n", Apps.nome(c, i.packageName), "v", "" + i.versionName, "p", p)); } catch (Exception e) { /* pula */ }
        }
        long livre = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath()).getAvailableBytes();
        String ac = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_accessibility_services");
        return Dados.obj("quando", Dados.agora(), "livre", livre, "acess", ac == null ? "" : ac, "apps", apps);
    }
    static String mudou(Context c) {
        File f = new File(c.getFilesDir(), "foto.json");
        JSONObject agora = foto(c), antes = null;
        try { antes = new JSONObject(Dados.ler(f)); } catch (Exception e) { /* primeira vez */ }
        Dados.escrever(f, agora.toString());
        return antes == null ? "Primeira foto guardada. Na próxima vez, digo o que mudou desde agora." : comparar(antes, agora);
    }
    static String comparar(JSONObject a, JSONObject b) {
        List<String> r = new ArrayList<>();
        JSONObject x = a.optJSONObject("apps"), y = b.optJSONObject("apps");
        Map<String, JSONObject> novos = porNome(y), velhos = porNome(x);
        for (Map.Entry<String, JSONObject> e : novos.entrySet()) {
            JSONObject o = velhos.get(e.getKey()), n = e.getValue();
            if (o == null) { r.add("Instalado: " + n.optString("n") + ", " + n.optString("v")); continue; }
            if (!o.optString("v").equals(n.optString("v"))) r.add("Atualizado: " + n.optString("n") + ", " + o.optString("v") + " para " + n.optString("v"));
            List<String> p = itens(o.optJSONArray("p")), q = itens(n.optJSONArray("p")), g = new ArrayList<>(q), s = new ArrayList<>(p);
            g.removeAll(p); s.removeAll(q);
            if (!g.isEmpty()) r.add("Permissão nova em " + n.optString("n") + ": " + String.join(", ", g));
            if (!s.isEmpty()) r.add("Permissão tirada de " + n.optString("n") + ": " + String.join(", ", s));
        }
        for (Map.Entry<String, JSONObject> e : velhos.entrySet()) if (!novos.containsKey(e.getKey())) r.add("Removido: " + e.getValue().optString("n"));
        if (!a.optString("acess").equals(b.optString("acess"))) r.add("Mudaram os serviços de acessibilidade ligados. Agora: " + b.optString("acess").replace(":", ", "));
        long d = b.optLong("livre") - a.optLong("livre");
        if (Math.abs(d) > 100L << 20) r.add("Espaço livre " + (d < 0 ? "diminuiu " : "aumentou ") + Leitores.tamanho(Math.abs(d)) + ". Agora há " + Leitores.tamanho(b.optLong("livre")));
        return "Desde " + a.optString("quando") + ":\n\n" + (r.isEmpty() ? "Nada mudou." : String.join("\n", r));
    }
    private static Map<String, JSONObject> porNome(JSONObject o) {
        Map<String, JSONObject> m = new TreeMap<>();
        if (o != null) for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); m.put(k, o.optJSONObject(k)); }
        return m;
    }
    private static List<String> itens(JSONArray a) { List<String> l = new ArrayList<>(); if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optString(i)); return l; }

    // ---------------------------------------------------------------- raio X (as partes do Poco Wifi)

    static final String[][] PARTES = {
            {"Aparelho e versões", "getprop", "1500"}, {"Há quanto tempo ligado, memória e disco", "uptime; cat /proc/meminfo; df -h", "120"}, {"Bateria agora", "dumpsys battery", "80"},
            {"Gasto de bateria desde a carga", "dumpsys batterystats --charged", "6000"}, {"Internet por app", "dumpsys netstats detail --uid", "6000"}, {"Economia de energia", "dumpsys deviceidle", "300"},
            {"Quem segura o celular acordado", "dumpsys power", "400"}, {"Alarmes que acordam", "dumpsys alarm", "900"}, {"Tarefas agendadas", "dumpsys jobscheduler", "900"},
            {"Processador", "dumpsys cpuinfo; top -b -n 1 -m 30", "150"}, {"Temperatura", "dumpsys thermalservice", "150"}, {"Memória RAM", "dumpsys meminfo", "600"}, {"Processos", "ps -A -o PID,USER,RSS,TIME,NAME", "900"},
            {"Armazenamento", "dumpsys diskstats", "60"}, {"Apps instalados", "pm list packages -f -U -i", "900"}, {"Apps desligados", "pm list packages -d", "200"}, {"Uso dos apps", "dumpsys usagestats", "1500"},
            {"Rede", "dumpsys connectivity", "300"}, {"Wi-Fi", "dumpsys wifi", "250"}, {"Sinal do chip", "dumpsys telephony.registry", "150"}, {"Acessibilidade", "dumpsys accessibility", "250"},
            {"Ajustes globais", "settings list global", "500"}, {"Ajustes seguros", "settings list secure", "500"}, {"Ajustes do sistema", "settings list system", "500"},
            {"Travamentos", "logcat -b crash -d -t 600", "600"}, {"Erros recentes", "logcat -d -t 4000 '*:E'", "4000"}, {"Registro de falhas do Android", "dumpsys dropbox", "300"}};
    private void raioX() {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        List<String> n = new ArrayList<>(); boolean[] m = new boolean[PARTES.length];
        for (int i = 0; i < PARTES.length; i++) { n.add(PARTES[i][0]); m[i] = true; }
        t.marcarVarios("Raio X", "Escolha as partes. O relatório tem dados pessoais, como nomes de apps e redes Wi-Fi. Leva alguns minutos.", n, m, "Gerar", q -> t.fazer("Gerando o raio X.", () -> {
            StringBuilder b = new StringBuilder("Raio X de " + Dados.agora() + "\n");
            int feitas = 0, total = 0;
            for (boolean x : q) if (x) total++;
            for (int i = 0; i < q.length; i++) if (q[i]) {
                if (feitas++ % 5 == 0) t.andamento("Parte " + feitas + " de " + total + ", " + PARTES[i][0] + ".");
                b.append("\n===== ").append(PARTES[i][0]).append(" =====\n").append(Shell.rodar("{ " + PARTES[i][1] + "; } | head -n " + PARTES[i][2], 90, 600_000).texto).append("\n");
            }
            return Dados.gravar(t, "Raio X", b.toString());
        }, r -> { t.voltarPagina(); um(r); t.falar("Raio X pronto e guardado."); }));
    }

    // ---------------------------------------------------------------- relatórios guardados

    void relatorios() {
        t.abrir("Relatórios", () -> {
            List<Dados.Relatorio> l = Dados.relatorios(t);
            if (l.isEmpty()) { t.texto("Nenhum guardado."); return; }
            t.texto("Guardo os 60 mais novos.");
            for (Dados.Relatorio r : l) t.entrada(r.titulo, Dados.data(r.quando), () -> um(r));
            t.botao("Apagar todos", () -> t.confirmar("Apagar todos os relatórios do celular?", "Apagar", () -> { for (Dados.Relatorio r : Dados.relatorios(t)) r.f.delete(); t.redesenhar(); t.falar("Apagados."); }));
        });
    }
    void um(Dados.Relatorio r) {
        final String s = r.texto();
        t.abrir(r.titulo, () -> {
            t.botao("Mandar pro Claude", true, () -> t.claude.previa(r));
            t.botao("Copiar", () -> t.copiar(s));
            t.botao("Compartilhar", () -> t.compartilhar(s));
            t.botao("Salvar em Downloads", () -> t.fazer(null, () -> t.arquivos.salvarTexto(r.titulo, s), n -> t.falar("Salvo em Downloads, " + n + ".")));
            t.botao("Apagar", () -> { r.f.delete(); t.voltarPagina(); t.falar("Apagado."); });
            t.secao("Texto");
            t.textoLongo(s, 300);
        });
    }

    static String instante() { return new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()); }
}

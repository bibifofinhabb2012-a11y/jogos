package br.pocodebolso.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Apps do celular: ver, abrir, parar, permissões, segundo plano, desligar, desinstalar. */
final class Apps {
    final MainActivity t;
    Apps(MainActivity t) { this.t = t; }

    static final class App {
        String nome, pacote, uso = ""; long tamanho; boolean sistema, desligado;
    }
    static final String LER_PROTEGIDOS = "settings get secure enabled_accessibility_services; settings get secure tts_default_synth; settings get secure default_input_method; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME";
    static final LinkedHashMap<String, String[]> TIPOS = new LinkedHashMap<>();
    static {
        TIPOS.put("Câmera", new String[]{"CAMERA"});
        TIPOS.put("Microfone", new String[]{"RECORD_AUDIO"});
        TIPOS.put("Localização", new String[]{"ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION"});
        TIPOS.put("Contatos", new String[]{"READ_CONTACTS", "WRITE_CONTACTS"});
        TIPOS.put("SMS", new String[]{"READ_SMS", "SEND_SMS", "RECEIVE_SMS"});
        TIPOS.put("Ligações", new String[]{"CALL_PHONE", "READ_CALL_LOG", "WRITE_CALL_LOG"});
        TIPOS.put("Fotos, vídeos e áudios", new String[]{"READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"});
        TIPOS.put("Notificações", new String[]{"POST_NOTIFICATIONS"});
    }
    /** Só o que está aqui aparece para desligar: nada disto faz falta para o celular funcionar (lista do Poco Wifi). */
    static final LinkedHashMap<String, String> FABRICA = new LinkedHashMap<>();
    static {
        String[][] f = {{"com.miui.msa.global", "Anúncios da Xiaomi"}, {"com.miui.analytics", "Coleta de estatísticas da Xiaomi"}, {"com.miui.android.fashiongallery", "Carrossel de papel de parede com propaganda"},
                {"com.miui.fashiongallery", "Carrossel de papel de parede"}, {"com.facebook.appmanager", "Instalador escondido do Facebook"}, {"com.facebook.services", "Serviços escondidos do Facebook"},
                {"com.facebook.system", "Sistema do Facebook"}, {"com.amazon.appmanager", "Gerenciador de apps da Amazon"}, {"com.xiaomi.mipicks", "Loja GetApps da Xiaomi"}, {"com.xiaomi.glgm", "Central de jogos da Xiaomi"},
                {"com.mi.globalbrowser", "Navegador da Xiaomi"}, {"com.miui.videoplayer", "Player de vídeo da Xiaomi"}, {"com.miui.player", "Player de música da Xiaomi"}, {"com.miui.yellowpage", "Páginas amarelas da Xiaomi"},
                {"com.mi.global.shop", "Loja Xiaomi"}, {"com.mi.global.pocobbs", "Comunidade POCO"}};
        for (String[] x : f) FABRICA.put(x[0], x[1]);
    }

    private int ordem;
    private String busca = "";
    private List<App> lista;
    private Set<String> prot = new LinkedHashSet<>();

    static String nome(Context c, String pacote) {
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pacote, PackageManager.MATCH_DISABLED_COMPONENTS)).toString(); } catch (Exception e) { return pacote; }
    }
    static List<App> instalados(Context c, boolean comSistema) {
        List<App> r = new ArrayList<>();
        for (ApplicationInfo i : c.getPackageManager().getInstalledApplications(0)) {
            boolean s = (i.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (s && !comSistema) continue;
            App a = new App();
            a.pacote = i.packageName; a.nome = c.getPackageManager().getApplicationLabel(i).toString(); a.sistema = s; a.desligado = !i.enabled;
            r.add(a);
        }
        r.sort((x, y) -> x.nome.compareToIgnoreCase(y.nome));
        return r;
    }
    /** Em uso como leitor de tela, voz, teclado ou tela inicial, mais este app e o Shizuku. */
    static Set<String> protegidos(Context c) {
        Set<String> r = new LinkedHashSet<>();
        for (String k : new String[]{"enabled_accessibility_services", "tts_default_synth", "default_input_method"}) {
            String v = Settings.Secure.getString(c.getContentResolver(), k);
            if (v != null) r.addAll(Leitores.protegidos(v));
        }
        if (Shell.pronto()) r.addAll(Leitores.protegidos(Shell.texto(LER_PROTEGIDOS)));
        android.content.pm.ResolveInfo h = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        if (h != null) r.add(h.activityInfo.packageName);
        r.add(c.getPackageName()); r.add(Shell.SHIZUKU);
        r.add("com.google.android.marvin.talkback");
        return r;
    }
    static List<App> mexiveis(Context c) { Set<String> p = protegidos(c); List<App> l = instalados(c, false); l.removeIf(a -> p.contains(a.pacote)); return l; }

    // ---------------------------------------------------------------- menu

    void pagina() {
        t.abrir("Apps", () -> {
            t.botao("Meus apps, um por um", () -> lista(false));
            t.botao("Instalar APK", () -> t.instalador.pagina());
            t.botao("Permissões por tipo", this::porTipo);
            t.botao("Calar notificações", () -> permissao("Notificações", true));
            t.botao("Segurar em segundo plano", this::segundoPlano);
            t.botao("Apps parados há muito tempo", this::parados);
            t.botao("Apps de fábrica", this::fabrica);
            t.botao("Quem é o app aberto agora", () -> t.fazer(null, () -> Leitores.appAberto(Shell.texto("dumpsys activity activities")), p -> t.falar(p == null ? "Não consegui saber." : nome(t, p) + ", " + p)));
            t.botao("Todos, com os do sistema", () -> lista(true));
        });
    }

    private void lista(boolean sistema) {
        t.fazer("Lendo os apps.", () -> {
            List<App> l = instalados(t, sistema);
            if (Shell.pronto()) {
                Map<String, Long> m = Leitores.tamanhos(Shell.texto("dumpsys diskstats"), "App Sizes", "App Data Sizes", "Cache Sizes");
                Map<String, String> u = Leitores.usos(Shell.rodar("dumpsys usagestats | grep lastTimeUsed=", 60, 4_000_000).texto);
                for (App a : l) { a.tamanho = m.getOrDefault(a.pacote, 0L); a.uso = u.getOrDefault(a.pacote, ""); }
            }
            prot = protegidos(t);
            return l;
        }, l -> { lista = l; busca = ""; t.abrir(sistema ? "Todos os apps" : "Meus apps", this::desenharLista); });
    }
    private void desenharLista() {
        t.botao(busca.isEmpty() ? "Procurar" : "Procurar, agora " + busca, () -> t.perguntar("Nome do app", busca, false, s -> { busca = s; t.redesenhar(); }));
        if (!busca.isEmpty()) t.botao("Mostrar todos", () -> { busca = ""; t.redesenhar(); });
        String[] o = {"Nome", "Maiores primeiro", "Sem uso há mais tempo"};
        t.entrada("Ordem", o[ordem], () -> t.escolher("Ordem", o, k -> { ordem = k; t.redesenhar(); }));
        List<App> l = new ArrayList<>();
        for (App a : lista) if (busca.isEmpty() || (a.nome + " " + a.pacote).toLowerCase(Locale.ROOT).contains(busca.toLowerCase(Locale.ROOT))) l.add(a);
        if (ordem == 0) l.sort((x, y) -> x.nome.compareToIgnoreCase(y.nome));
        if (ordem == 1) l.sort((x, y) -> Long.compare(y.tamanho, x.tamanho));
        if (ordem == 2) l.sort((x, y) -> x.uso.compareTo(y.uso));
        t.secao(l.size() + (l.size() == 1 ? " app" : " apps"));
        for (App a : l) t.entrada(a.nome, (a.desligado ? "desligado, " : "") + (ordem == 2 ? (a.uso.isEmpty() ? "sem registro de uso" : "usado em " + dia(a.uso)) : a.tamanho > 0 ? Leitores.tamanho(a.tamanho) : ""), () -> um(a));
    }
    static String dia(String iso) { String[] p = iso.split("-"); return p.length == 3 ? p[2] + "/" + p[1] + "/" + p[0] : iso; }

    void umPacote(String p) {
        App a = new App(); a.pacote = p; a.nome = nome(t, p);
        try { a.desligado = !t.getPackageManager().getApplicationInfo(p, 0).enabled; } catch (Exception e) { t.falar("O app não está instalado."); return; }
        t.fazer(null, () -> protegidos(t), s -> { prot = s; um(a); });
    }
    boolean abrirApp(String p) {
        Intent i = t.getPackageManager().getLaunchIntentForPackage(p);
        if (i == null) { t.falar("Este app não tem tela para abrir."); return false; }
        t.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    private void um(App a) {
        t.abrir(a.nome, () -> {
            boolean pode = !prot.contains(a.pacote), sh = Shell.pronto();
            if (!pode) t.texto("Está em uso como leitor de tela, voz, teclado, tela inicial ou pelo próprio Poco de Bolso. Por segurança, não mexo nele.");
            t.botao("Abrir", () -> abrirApp(a.pacote));
            t.botao("Detalhes", () -> t.fazer("Lendo.", () -> detalhes(a), s -> t.resultado("Detalhes de " + a.nome, s)));
            t.botao("Ver os travamentos dele", () -> t.erros.doApp(a.pacote));
            t.botao("Gravar o diário dele", () -> t.erros.diario(a.pacote));
            t.botao("Guardar o APK desta versão", () -> t.fazer("Guardando.", () -> Instalador.guardar(t, a.pacote), e -> t.falar(e.isEmpty() ? "Guardado em Versões guardadas." : "Não deu: " + e)));
            t.botao("Tela do app nos ajustes do Android", () -> t.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pacote))));
            if (!sh) {
                if (pode && !a.sistema) t.botao("Desinstalar", () -> t.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pacote))));
                t.texto("Com o Shizuku ligado, aqui também aparecem parar, permissões, segundo plano, desligar e desinstalar mantendo os dados.");
                return;
            }
            t.botao("Permissões", () -> permissoes(a));
            if (!pode) return;
            t.botao("Forçar parada", () -> t.comando(null, "am force-stop " + a.pacote, a.nome + " foi parado.", null));
            t.botao("Segundo plano", () -> t.fazer(null, () -> Shell.texto("cmd appops get " + a.pacote + " RUN_ANY_IN_BACKGROUND").matches("(?s).*(ignore|deny).*"), preso ->
                    t.confirmar(a.nome + (preso ? " está barrado em segundo plano. Liberar?" : " pode rodar em segundo plano. Barrar? Ele pode deixar de avisar mensagens."), preso ? "Liberar" : "Barrar", () -> {
                        String m = preso ? "allow" : "ignore", volta = preso ? "ignore" : "allow";
                        t.comando(null, "cmd appops set " + a.pacote + " RUN_ANY_IN_BACKGROUND " + m, preso ? "Liberado." : "Barrado.", () -> Dados.anotarDesfazer(t, a.nome + ": segundo plano", "cmd appops set " + a.pacote + " RUN_ANY_IN_BACKGROUND " + volta));
                    })));
            t.botao(a.desligado ? "Religar o app" : "Desligar o app", () -> {
                if (a.desligado) { t.comando(null, "pm enable --user 0 " + a.pacote, a.nome + " religado.", () -> { a.desligado = false; t.redesenhar(); }); return; }
                t.confirmar("Desligar " + a.nome + "? Ele some do celular até você religar aqui. Os dados ficam.", "Desligar", () -> t.comando(null, "pm disable-user --user 0 " + a.pacote, a.nome + " desligado.", () -> {
                    a.desligado = true; Dados.anotarDesfazer(t, a.nome + " desligado", "pm enable --user 0 " + a.pacote); t.redesenhar(); }));
            });
            t.botao("Apagar os dados do app", () -> t.confirmar("Apagar TODOS os dados de " + a.nome + "? Contas, conversas e arquivos dentro dele se perdem, sem volta.", "Apagar", () -> t.comando("Apagando.", "pm clear --user 0 " + a.pacote, "Dados apagados.", null)));
            t.botao("Desinstalar mantendo os dados", () -> t.confirmar("Desinstalar " + a.nome + " e deixar os dados guardados? Eles voltam quando instalar de novo o mesmo app, da mesma origem.", "Desinstalar", () -> desinstalar(a, "-k ")));
            t.botao("Desinstalar", () -> t.confirmar("Desinstalar " + a.nome + "? Os dados dele são apagados.", "Desinstalar", () -> desinstalar(a, "")));
        });
    }
    private void desinstalar(App a, String k) {
        t.comando("Desinstalando.", "pm uninstall " + k + "--user 0 " + a.pacote, a.nome + " desinstalado.", () -> { if (lista != null) lista.remove(a); Dados.historico(t, a.nome + " desinstalado"); t.voltarPagina(); t.falar(a.nome + " desinstalado."); });
    }

    private String detalhes(App a) throws Exception {
        PackageInfo i = t.getPackageManager().getPackageInfo(a.pacote, PackageManager.GET_PERMISSIONS);
        StringBuilder b = new StringBuilder(a.nome + "\nPacote: " + a.pacote + "\nVersão: " + i.versionName + "\nInstalado em: " + Dados.data(i.firstInstallTime) + "\nAtualizado em: " + Dados.data(i.lastUpdateTime));
        try { String de = t.getPackageManager().getInstallerPackageName(a.pacote); b.append("\nInstalado por: ").append(de == null ? "arquivo ou adb" : nome(t, de)); } catch (Exception e) { /* não diz */ }
        b.append("\nFeito para o Android de API ").append(i.applicationInfo.targetSdkVersion);
        if (Shell.pronto()) {
            String d = Shell.texto("dumpsys diskstats");
            for (String[] x : new String[][]{{"App Sizes", "App"}, {"App Data Sizes", "Dados"}, {"Cache Sizes", "Cache"}}) b.append("\n").append(x[1]).append(": ").append(Leitores.tamanho(Leitores.tamanhos(d, x[0]).getOrDefault(a.pacote, 0L)));
        }
        List<String> dadas = new ArrayList<>();
        if (i.requestedPermissions != null) for (int k = 0; k < i.requestedPermissions.length; k++) {
            String n = Leitores.nomePermissao(i.requestedPermissions[k]);
            if ((i.requestedPermissionsFlags[k] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0 && !n.equals(n.toUpperCase(Locale.ROOT))) dadas.add(n);
        }
        return b.append("\nPermissões dadas: ").append(dadas.isEmpty() ? "nenhuma sensível" : String.join(", ", dadas)).append(".").toString();
    }

    // ---------------------------------------------------------------- permissões

    /** Vazio se deu certo. */
    static String mudar(Context c, String pacote, String permissao, boolean dar) {
        Shell.Saida s = Shell.rodar("pm " + (dar ? "grant" : "revoke") + " --user 0 " + pacote + " " + permissao);
        if (!s.ok() || s.texto.contains("Exception") || s.texto.contains("not allowed")) return s.bloqueada() ? Shell.BLOQUEIO : Tela.curto(s.texto.split("\n")[0]);
        Dados.anotarDesfazer(c, nome(c, pacote) + ": " + (dar ? "dei " : "tirei ") + Leitores.nomePermissao(permissao), "pm " + (dar ? "revoke" : "grant") + " --user 0 " + pacote + " " + permissao);
        return "";
    }
    private void permissoes(App a) {
        t.fazer("Lendo.", () -> Leitores.permissoes(Shell.texto("dumpsys package " + a.pacote)), m -> {
            if (m.isEmpty()) { t.falar("Não tem permissões que dê para dar ou tirar."); return; }
            List<String> k = new ArrayList<>(m.keySet()), n = new ArrayList<>();
            boolean[] tem = new boolean[k.size()];
            for (int i = 0; i < k.size(); i++) { n.add(Leitores.nomePermissao(k.get(i))); tem[i] = m.get(k.get(i)); }
            t.marcarVarios("Permissões de " + a.nome, "Marcada é permitida.", n, tem, "Aplicar", novo -> t.fazer("Aplicando.", () -> {
                int q = 0; List<String> e = new ArrayList<>();
                for (int i = 0; i < novo.length; i++) if (novo[i] != tem[i]) {
                    if (!novo[i] && prot.contains(a.pacote)) return "Não tiro permissão de um app que está em uso como leitor, voz, teclado ou tela inicial.";
                    String x = mudar(t, a.pacote, k.get(i), novo[i]); if (x.isEmpty()) q++; else e.add(n.get(i) + ": " + x);
                }
                return resumo(q, "permissão mudada", "permissões mudadas", e);
            }, s -> { t.voltarPagina(); t.falar(s); }));
        });
    }
    static String resumo(int n, String um, String varios, List<String> erros) {
        return (n == 0 ? "Nada mudou." : n + " " + (n == 1 ? um : varios) + ".") + (erros.isEmpty() ? "" : " O celular não deixou: " + Tela.curto(String.join("; ", erros)));
    }
    private void porTipo() {
        t.abrir("Permissões por tipo", () -> {
            if (t.precisaShizuku()) return;
            for (String k : TIPOS.keySet()) t.botao(k, () -> permissao(k, false));
        });
    }
    /** calar = marcado significa sem o acesso. */
    private void permissao(String tipo, boolean calar) {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        t.fazer("Lendo os apps, um momento.", () -> {
            Map<String, Map<String, Boolean>> m = Leitores.concessoes(Shell.rodar("for p in $(pm list packages -3 --user 0); do p=${p#package:}; echo @@$p; dumpsys package $p | grep granted=.*flags=; done", 180, 4_000_000).texto);
            return new Object[]{m, mexiveis(t)};
        }, r -> {
            @SuppressWarnings("unchecked") Map<String, Map<String, Boolean>> m = (Map<String, Map<String, Boolean>>) r[0];
            @SuppressWarnings("unchecked") List<App> todos = (List<App>) r[1];
            List<App> l = new ArrayList<>(); List<List<String>> ps = new ArrayList<>(); List<Boolean> temAlguma = new ArrayList<>();
            for (App a : todos) {
                Map<String, Boolean> g = m.get(a.pacote);
                if (g == null) continue;
                List<String> p = new ArrayList<>(); boolean tem = false;
                for (String x : TIPOS.get(tipo)) { String c = "android.permission." + x; if (g.containsKey(c)) { p.add(c); tem |= g.get(c); } }
                if (!p.isEmpty()) { l.add(a); ps.add(p); temAlguma.add(tem); }
            }
            if (l.isEmpty()) { t.falar("Nenhum app seu pede isso, ou não consegui ler a lista."); return; }
            boolean[] antes = new boolean[l.size()];
            for (int i = 0; i < antes.length; i++) antes[i] = temAlguma.get(i) != calar;
            t.marcarVarios(calar ? "Calar notificações" : tipo, calar ? "Marcado fica calado, sem notificar." : "Marcado pode usar.", Tela.nomes(l), antes, "Aplicar", novo -> t.fazer("Aplicando.", () -> {
                int q = 0; List<String> e = new ArrayList<>();
                for (int i = 0; i < novo.length; i++) if (novo[i] != antes[i]) {
                    boolean dar = novo[i] != calar; String erro = "";
                    for (String p : ps.get(i)) {
                        if (m.get(l.get(i).pacote).get(p) == dar || (dar && p.contains("BACKGROUND"))) continue; // segundo plano não volta sozinho
                        String x = mudar(t, l.get(i).pacote, p, dar); if (!x.isEmpty()) erro = x;
                    }
                    if (erro.isEmpty()) q++; else e.add(l.get(i).nome + ": " + erro);
                }
                return resumo(q, "app mudado", "apps mudados", e);
            }, s -> { t.voltarPagina(); t.falar(s); }));
        });
    }

    private void segundoPlano() {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        t.fazer("Lendo os apps.", () -> new Object[]{mexiveis(t), Shell.rodar("for p in $(pm list packages -3 --user 0); do p=${p#package:}; echo @@$p $(cmd appops get $p RUN_ANY_IN_BACKGROUND | tr '\\n' ' '); done", 120, 1_000_000).texto}, r -> {
            @SuppressWarnings("unchecked") List<App> l = (List<App>) r[0];
            Set<String> presos = new LinkedHashSet<>();
            for (String x : ((String) r[1]).split("\n")) if (x.startsWith("@@") && x.matches(".*RUN_ANY_IN_BACKGROUND: (ignore|deny).*")) presos.add(x.substring(2).split(" ")[0]);
            boolean[] antes = new boolean[l.size()];
            for (int i = 0; i < antes.length; i++) antes[i] = presos.contains(l.get(i).pacote);
            t.marcarVarios("Segurar em segundo plano", "Marcado não roda em segundo plano, e pode atrasar avisos.", Tela.nomes(l), antes, "Aplicar", novo -> t.fazer("Aplicando.", () -> {
                int q = 0; List<String> e = new ArrayList<>();
                for (int i = 0; i < novo.length; i++) if (novo[i] != antes[i]) {
                    String c = "cmd appops set " + l.get(i).pacote + " RUN_ANY_IN_BACKGROUND ", x = Shell.rodar(c + (novo[i] ? "ignore" : "allow")).erro();
                    if (x.isEmpty()) { q++; Dados.anotarDesfazer(t, l.get(i).nome + ": segundo plano", c + (novo[i] ? "allow" : "ignore")); } else e.add(l.get(i).nome + ": " + x);
                }
                return resumo(q, "app mudado", "apps mudados", e);
            }, s -> { t.voltarPagina(); t.falar(s); }));
        });
    }

    private void parados() {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        t.fazer("Lendo o uso.", () -> {
            Map<String, String> u = Leitores.usos(Shell.rodar("dumpsys usagestats | grep lastTimeUsed=", 60, 4_000_000).texto);
            Map<String, Long> m = Leitores.tamanhos(Shell.texto("dumpsys diskstats"), "App Sizes", "App Data Sizes", "Cache Sizes");
            String limite = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new java.util.Date(System.currentTimeMillis() - 60L * 86400000));
            prot = protegidos(t);
            List<App> r = new ArrayList<>();
            for (App a : mexiveis(t)) { a.uso = u.getOrDefault(a.pacote, ""); a.tamanho = m.getOrDefault(a.pacote, 0L); if (a.uso.compareTo(limite) < 0) r.add(a); }
            r.sort((x, y) -> Long.compare(y.tamanho, x.tamanho));
            return r;
        }, l -> t.abrir("Parados há 60 dias", () -> {
            long s = 0; for (App a : l) s += a.tamanho;
            t.texto(l.isEmpty() ? "Nenhum." : l.size() + " apps, " + Leitores.tamanho(s) + ". Apps que só trabalham por trás, como teclados e ajudantes, podem aparecer aqui sem estar parados.");
            for (App a : l) t.entrada(a.nome, Leitores.tamanho(a.tamanho) + ", " + (a.uso.isEmpty() ? "sem registro de uso" : "usado em " + dia(a.uso)), () -> um(a));
        }));
    }

    private void fabrica() {
        if (!Shell.pronto()) { t.falar("Precisa do Shizuku ligado."); return; }
        t.fazer("Lendo.", () -> {
            Set<String> tem = new LinkedHashSet<>(Leitores.pacotes(Shell.texto("pm list packages --user 0"))), off = new LinkedHashSet<>(Leitores.pacotes(Shell.texto("pm list packages -d --user 0")));
            tem.retainAll(FABRICA.keySet());
            return new Object[]{new ArrayList<>(tem), off};
        }, r -> {
            @SuppressWarnings("unchecked") List<String> l = (List<String>) r[0];
            @SuppressWarnings("unchecked") Set<String> off = (Set<String>) r[1];
            t.abrir("Apps de fábrica", () -> {
                t.texto("O seu Poco já recusou desligar alguns destes sem root. Se recusar de novo, segurar em segundo plano ainda ajuda.");
                if (l.isEmpty()) t.texto("Nenhum da lista está instalado.");
                for (String p : l) t.entrada(FABRICA.get(p), off.contains(p) ? "desligado" : "ligado", () -> {
                    boolean d = off.contains(p);
                    t.escolher(FABRICA.get(p), new String[]{d ? "Religar" : "Desligar", "Barrar em segundo plano"}, k -> {
                        if (k == 1) { t.comando(null, "cmd appops set " + p + " RUN_ANY_IN_BACKGROUND ignore", "Barrado.", () -> Dados.anotarDesfazer(t, FABRICA.get(p) + ": segundo plano", "cmd appops set " + p + " RUN_ANY_IN_BACKGROUND allow")); return; }
                        t.comando(null, (d ? "pm enable --user 0 " : "pm disable-user --user 0 ") + p, d ? "Religado." : "Desligado.", () -> { if (d) off.remove(p); else { off.add(p); Dados.anotarDesfazer(t, FABRICA.get(p) + " desligado", "pm enable --user 0 " + p); } t.redesenhar(); });
                    });
                });
            });
        });
    }

    // ---------------------------------------------------------------- esconder (perfis e emprestar)

    /** Desliga os apps e anota cada um antes, para nunca perder o caminho de volta. Devolve os que o celular recusou. */
    static List<String> esconder(Context c, Collection<String> pacotes) {
        List<String> r = new ArrayList<>(); Set<String> p = protegidos(c);
        for (String x : pacotes) {
            if (p.contains(x) || !Leitores.pacoteValido(x)) continue;
            try { if (!c.getPackageManager().getApplicationInfo(x, 0).enabled) continue; } catch (Exception e) { continue; } // já estava desligado: não é nosso
            JSONArray l = Dados.lista(c, "escondidos"); l.put(x); Dados.guardar(c, "escondidos", l);
            if (!Shell.texto("pm disable-user --user 0 " + x).contains("new state: disabled")) { r.add(nome(c, x)); mostrar1(c, x); }
        }
        return r;
    }
    private static boolean mostrar1(Context c, String x) {
        boolean ok = Shell.texto("pm enable --user 0 " + x).matches("(?s).*new state: (enabled|default).*");
        if (!ok) try { c.getPackageManager().getApplicationInfo(x, 0); } catch (Exception e) { ok = true; } // foi desinstalado
        if (ok) { JSONArray l = Dados.lista(c, "escondidos"), n = new JSONArray(); for (int i = 0; i < l.length(); i++) if (!x.equals(l.optString(i))) n.put(l.opt(i)); Dados.guardar(c, "escondidos", n); }
        return ok;
    }
    static List<String> mostrarTodos(Context c) {
        List<String> r = new ArrayList<>(); JSONArray l = Dados.lista(c, "escondidos");
        for (int i = 0; i < l.length(); i++) if (!mostrar1(c, l.optString(i))) r.add(nome(c, l.optString(i)));
        return r;
    }
    static Map<Integer, String> uids(Context c) {
        Map<Integer, String> m = new HashMap<>();
        for (ApplicationInfo i : c.getPackageManager().getInstalledApplications(0)) m.putIfAbsent(i.uid % 100000, i.packageName);
        return m;
    }
}

package br.pocodebolso.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lê o que os comandos do Android respondem. Não usa Android: roda no PC (testes/TestarLogica.java). Regras vindas do Poco Wifi. */
final class Leitores {
    private Leitores() {}

    static String aspas(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    static boolean pacoteValido(String p) { return p != null && p.matches("[A-Za-z]\\w*(\\.\\w+)+"); }

    static String tamanho(long b) {
        if (b >= 1L << 30) return String.format(Locale.forLanguageTag("pt-BR"), "%.1f GB", b / (double) (1L << 30));
        if (b >= 1L << 20) return Math.round(b / (double) (1L << 20)) + " MB";
        return (b + 1023) / 1024 + " KB";
    }

    private static String acha(String regex, String t) {
        Matcher m = Pattern.compile(regex, Pattern.MULTILINE).matcher(t);
        return m.find() ? m.group(1) : null;
    }

    // ---------------------------------------------------------------- travamentos

    static final class Travamento {
        String pacote = "", quando = "", motivo = "", bloco = "";
        boolean nativo;
    }

    /** Todos os travamentos de um "logcat -b crash -v threadtime", do mais velho ao mais novo. */
    static List<Travamento> travamentos(String log) {
        List<Travamento> r = new ArrayList<>();
        String[] linhas = log.split("\r?\n");
        Travamento atual = null;
        StringBuilder sb = new StringBuilder();
        String inicio = "", ultimaTag = "";
        for (String l : linhas) {
            boolean java = l.contains("FATAL EXCEPTION");
            boolean nativo = l.contains("*** *** ***");
            if (java || nativo) {
                if (atual != null) { atual.bloco = sb.toString().trim(); r.add(atual); }
                atual = new Travamento();
                atual.nativo = nativo;
                sb.setLength(0);
                Matcher h = Pattern.compile("^(\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d)").matcher(l);
                atual.quando = h.find() ? h.group(1) : "";
            }
            if (atual == null) continue;
            sb.append(l).append('\n');
            String p = acha(atual.nativo ? ">>> ([\\w.:]+) <<<" : "Process: ([\\w.]+)", l);
            if (p != null && atual.pacote.isEmpty()) atual.pacote = p.split(":")[0];
            if (atual.motivo.isEmpty()) {
                String m = atual.nativo ? acha("(signal \\d+ \\([A-Z]+\\).*)$", l) : acha("((?:[\\w$]+\\.)+[\\w$]*(?:Exception|Error|Throwable)\\b.*)$", l);
                if (m != null) atual.motivo = m.trim();
            }
            String c = acha("(Caused by: .*)$", l);
            if (c != null) atual.motivo = c.substring(11).trim(); // a causa de verdade é a última
        }
        if (atual != null) { atual.bloco = sb.toString().trim(); r.add(atual); }
        r.removeIf(t -> t.pacote.isEmpty());
        return r;
    }

    /** O erro em português, sem inventar: o que o Android disse e o que isso costuma querer dizer. */
    static String explicarErro(String m) {
        String[][] mapa = {
                {"NullPointerException", "O app tentou usar uma coisa que não existia naquela hora."},
                {"OutOfMemoryError", "Faltou memória para o app."},
                {"SecurityException", "O Android negou uma permissão que o app tentou usar."},
                {"ActivityNotFoundException", "O app tentou abrir uma tela ou outro app que não está no celular."},
                {"NetworkOnMainThreadException", "O app usou a internet na linha principal, o que o Android proíbe."},
                {"ForegroundService", "O app não seguiu a regra do Android para serviços em segundo plano."},
                {"ClassNotFoundException", "Falta uma parte do app no APK."},
                {"NoClassDefFoundError", "Falta uma parte do app no APK."},
                {"NoSuchMethodError", "O app chamou uma função que não existe nesta versão do Android ou da biblioteca."},
                {"UnsatisfiedLinkError", "Falta uma biblioteca nativa no APK, ou ela não serve para este processador."},
                {"Resources$NotFoundException", "Falta um texto, imagem ou tela dentro do app."},
                {"InflateException", "O app não conseguiu montar uma tela."},
                {"IndexOutOfBounds", "O app procurou um item que não existe numa lista."},
                {"NumberFormatException", "O app esperava um número e recebeu outro texto."},
                {"ClassCastException", "O app confundiu um tipo de dado com outro."},
                {"IllegalStateException", "O app fez uma coisa na hora errada."},
                {"IllegalArgumentException", "O app passou um valor que não serve."},
                {"SQLite", "O problema foi no banco de dados do app."},
                {"TransactionTooLarge", "O app mandou dados demais de uma vez para o Android."},
                {"DeadObjectException", "O outro lado da conversa, um app ou serviço, já tinha fechado."},
                {"SIGSEGV", "Erro no código nativo: o app mexeu numa memória que não era dele."},
                {"SIGABRT", "O código nativo do app se encerrou de propósito ao notar um erro."}};
        for (String[] x : mapa) if (m.contains(x[0])) return x[1];
        return "Não tenho uma explicação pronta para esse erro. O texto técnico está abaixo.";
    }

    static Map<String, Integer> contar(List<Travamento> l) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (Travamento t : l) m.merge(t.pacote, 1, Integer::sum);
        return m;
    }

    // ---------------------------------------------------------------- apps

    /** "package:x" por linha. */
    static List<String> pacotes(String t) {
        List<String> r = new ArrayList<>();
        Matcher m = Pattern.compile("(?m)^package:([\\w.]+)").matcher(t);
        while (m.find()) r.add(m.group(1));
        return r;
    }

    /** Leitor de tela, voz, teclado e tela inicial em uso: ninguém mexe neles. */
    static Set<String> protegidos(String t) {
        Set<String> r = new LinkedHashSet<>();
        Matcher m = Pattern.compile("(?m)(?:^|:)([A-Za-z]\\w*(?:\\.\\w+)+)(?=/|\\s*$)").matcher(t);
        while (m.find()) r.add(m.group(1));
        return r;
    }

    /** Permissões que dá para conceder ou tirar, de "dumpsys package x". A primeira lista é a do usuário principal. */
    static Map<String, Boolean> permissoes(String dump) {
        Map<String, Boolean> r = new LinkedHashMap<>();
        boolean dentro = false;
        for (String l : dump.split("\n")) {
            if (l.matches("\\s*runtime permissions:\\s*")) { dentro = true; continue; }
            if (!dentro) continue;
            Matcher m = Pattern.compile("^\\s+([\\w.]+): granted=(true|false)").matcher(l);
            if (m.find()) r.putIfAbsent(m.group(1), m.group(2).equals("true")); else dentro = false;
        }
        return r;
    }

    /** "@@pacote" seguido das linhas "permissão: granted=...". */
    static Map<String, Map<String, Boolean>> concessoes(String t) {
        Map<String, Map<String, Boolean>> r = new LinkedHashMap<>();
        Map<String, Boolean> atual = null;
        for (String l : t.split("\n")) {
            if (l.startsWith("@@")) { atual = new LinkedHashMap<>(); r.put(l.substring(2).trim(), atual); continue; }
            Matcher m = Pattern.compile("^\\s*([\\w.]+): granted=(true|false)").matcher(l);
            if (atual != null && m.find()) atual.putIfAbsent(m.group(1), m.group(2).equals("true"));
        }
        return r;
    }

    static String nomePermissao(String p) {
        String c = p.substring(p.lastIndexOf('.') + 1);
        String[][] n = {{"CAMERA", "Câmera"}, {"RECORD_AUDIO", "Microfone"}, {"ACCESS_FINE_LOCATION", "Localização exata"}, {"ACCESS_COARSE_LOCATION", "Localização aproximada"},
                {"ACCESS_BACKGROUND_LOCATION", "Localização em segundo plano"}, {"READ_CONTACTS", "Ler contatos"}, {"WRITE_CONTACTS", "Alterar contatos"}, {"GET_ACCOUNTS", "Ver contas"},
                {"READ_SMS", "Ler SMS"}, {"SEND_SMS", "Enviar SMS"}, {"RECEIVE_SMS", "Receber SMS"}, {"CALL_PHONE", "Fazer ligações"}, {"READ_PHONE_STATE", "Estado do telefone"},
                {"READ_CALL_LOG", "Ler histórico de ligações"}, {"WRITE_CALL_LOG", "Alterar histórico de ligações"}, {"READ_CALENDAR", "Ler agenda"}, {"WRITE_CALENDAR", "Alterar agenda"},
                {"POST_NOTIFICATIONS", "Notificações"}, {"READ_MEDIA_IMAGES", "Fotos"}, {"READ_MEDIA_VIDEO", "Vídeos"}, {"READ_MEDIA_AUDIO", "Músicas e áudios"},
                {"READ_EXTERNAL_STORAGE", "Ler arquivos"}, {"WRITE_EXTERNAL_STORAGE", "Gravar arquivos"}, {"BLUETOOTH_CONNECT", "Bluetooth"}, {"BLUETOOTH_SCAN", "Procurar Bluetooth"},
                {"NEARBY_WIFI_DEVICES", "Aparelhos próximos"}, {"ACTIVITY_RECOGNITION", "Atividade física"}, {"BODY_SENSORS", "Sensores do corpo"}};
        for (String[] x : n) if (x[0].equals(c)) return x[1];
        return c;
    }

    /** Tamanhos somados de cada pacote, de "dumpsys diskstats". */
    static Map<String, Long> tamanhos(String t, String... rotulos) {
        Map<String, Long> r = new LinkedHashMap<>();
        String nomes = acha("Package Names: \\[([^\\]]*)\\]", t);
        if (nomes == null) return r;
        String[] n = nomes.split(",");
        for (String rot : rotulos) {
            String v = acha("^\\s*" + Pattern.quote(rot) + ": \\[([^\\]]*)\\]", t);
            if (v == null) continue;
            String[] x = v.split(",");
            for (int i = 0; i < n.length && i < x.length; i++) {
                try { r.merge(n[i].trim().replace("\"", ""), Long.parseLong(x[i].trim()), Long::sum); } catch (NumberFormatException e) { /* pula */ }
            }
        }
        return r;
    }

    /** Dia do último uso de cada app ("2026-12-26"), de "dumpsys usagestats". */
    static Map<String, String> usos(String t) {
        Map<String, String> r = new LinkedHashMap<>();
        Matcher m = Pattern.compile("package=([\\w.]+) .*?lastTimeUsed=\"(\\d{4}-\\d\\d-\\d\\d)").matcher(t);
        while (m.find()) if (m.group(2).compareTo("2001") > 0) r.merge(m.group(1), m.group(2), (a, b) -> a.compareTo(b) > 0 ? a : b);
        return r;
    }

    static String appAberto(String t) { return acha("(?:topResumedActivity|mResumedActivity|ResumedActivity)[=:]\\s*ActivityRecord\\{\\S+ \\S+ ([\\w.]+)/", t); }

    /** Pacote do app num build.gradle. */
    static String pacoteDoGradle(String t) { return acha("applicationId\\s*=?\\s*['\"]([\\w.]+)['\"]", t); }

    /** Kendra-1.10.apk vira {1, 10}. */
    static int[] versaoDoNome(String n) {
        Matcher m = Pattern.compile("-(\\d+(?:\\.\\d+)+)\\.apk$").matcher(n);
        return m.find() ? numeros(m.group(1)) : null;
    }
    static int[] numeros(String v) {
        List<Integer> l = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+").matcher(v == null ? "" : v);
        while (m.find() && l.size() < 5) { try { l.add(Integer.parseInt(m.group())); } catch (NumberFormatException e) { l.add(0); } }
        int[] r = new int[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = l.get(i);
        return r;
    }
    static int comparar(int[] a, int[] b) {
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) return x < y ? -1 : 1;
        }
        return 0;
    }

    static boolean bancoOuLoja(String p) {
        return p.matches("(?i).*(itau|santander|com\\.nu\\.|bradesco|bancointer|\\.caixa|mercadopago|picpay|paypal|walletnfcrel|shopee|amazon\\.mshop|mercadolibre|luizalabs|ifood|ubercab|taxis99|c6bank|sicoob|sicredi|\\.bb\\.android|pagbank|pagseguro).*");
    }
    static boolean particular(String p) { return p.matches("(?i).*(galle|photos|whatsapp|telegram|messag|\\.mms|instagram|facebook|orca|gm$|mail|tinder|discord).*"); }

    static String explicarInstalacao(String s) {
        if (s.contains("INSTALL_FAILED_USER_RESTRICTED")) return "O HyperOS recusou. Nas opções do desenvolvedor, ligue Instalar via USB.";
        if (s.contains("UPDATE_INCOMPATIBLE") || s.contains("signatures do not match")) return "A assinatura é diferente da do app instalado. Só instala desinstalando o app antes, e isso apaga os dados dele.";
        if (s.contains("VERSION_DOWNGRADE")) return "O celular já tem uma versão mais nova. O Android só deixa voltar a versão em apps de teste.";
        if (s.contains("INSUFFICIENT_STORAGE") || s.contains("No space left")) return "Falta espaço no celular.";
        if (s.contains("DEPRECATED_SDK_VERSION")) return "O app foi feito para um Android antigo. Marque Aceitar app feito para Android antigo.";
        if (s.contains("TEST_ONLY")) return "É um app de teste. Marque Aceitar app de teste.";
        if (s.contains("MISSING_SPLIT")) return "Falta uma parte do app. Escolha todos os APKs juntos, ou o arquivo .apks inteiro.";
        if (s.contains("NO_MATCHING_ABIS")) return "Este APK não serve para o processador deste celular.";
        if (s.contains("INVALID_APK") || s.contains("PARSE")) return "O arquivo está estragado ou não é um APK.";
        if (s.contains("VERIFICATION_FAILURE")) return "O Play Protect ou o verificador do sistema barrou a instalação.";
        return s.trim().isEmpty() ? "O Android não disse o motivo." : s.trim();
    }

    // ---------------------------------------------------------------- celular

    /** {agora, máximo} do volume. */
    static int[] volume(String t) {
        Matcher m = Pattern.compile("volume is (\\d+) in range \\[(\\d+)\\.\\.(\\d+)\\]").matcher(t);
        return m.find() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(3))} : null;
    }

    static String bateria(String t) {
        String n = acha("^\\s*level: (\\d+)", t), g = acha("^\\s*temperature: (\\d+)", t), s = acha("^\\s*health: (\\d+)", t);
        if (n == null) return "Bateria desconhecida.";
        String saude = "2".equals(s) ? "boa" : "3".equals(s) ? "superaquecida" : "4".equals(s) ? "gasta" : "5".equals(s) ? "com tensão alta" : "7".equals(s) ? "fria" : "desconhecida";
        return "Bateria: " + n + " por cento, saúde " + saude + (g == null ? "." : ", " + String.format(Locale.forLanguageTag("pt-BR"), "%.1f", Integer.parseInt(g) / 10.0) + " graus.");
    }

    /** uid e mAh, do maior ao menor, de "dumpsys batterystats --charged". */
    static List<double[]> gasto(String t) {
        List<double[]> r = new ArrayList<>();
        int i = t.indexOf("Estimated power use");
        if (i < 0) return r;
        Matcher m = Pattern.compile("(?mi)^\\s*uid (u0a(\\d+)|\\d+):\\s*([\\d.]+)").matcher(t.substring(i));
        while (m.find()) {
            try { r.add(new double[]{m.group(2) != null ? 10000 + Integer.parseInt(m.group(2)) : Integer.parseInt(m.group(1)), Double.parseDouble(m.group(3))}); } catch (NumberFormatException e) { /* pula */ }
        }
        r.sort((a, b) -> Double.compare(b[1], a[1]));
        return r;
    }

    /** Memória por processo em KB, de "dumpsys meminfo" (parte "Total PSS by process" ou "Total RSS by process"). */
    static List<String[]> memoria(String t) {
        List<String[]> r = new ArrayList<>();
        int i = t.indexOf("Total PSS by process");
        if (i < 0) i = t.indexOf("Total RSS by process");
        if (i < 0) return r;
        for (String l : t.substring(i).split("\n")) {
            if (l.startsWith("Total") && !l.contains("by process")) break;
            Matcher m = Pattern.compile("^\\s*([\\d,]+)K: (\\S+) \\(pid").matcher(l);
            if (m.find()) r.add(new String[]{m.group(2), m.group(1).replace(",", "")});
            else if (!r.isEmpty() && l.trim().isEmpty()) break;
        }
        return r;
    }

    /** Lista de serviços de acessibilidade com o TalkBack posto ou tirado, sem mexer nos outros. */
    static String servicosCom(String atual, boolean ligar, String talkback) {
        List<String> l = new ArrayList<>();
        if (ligar) l.add(talkback);
        for (String s : (atual == null ? "" : atual).trim().split(":")) if (!s.isEmpty() && !s.equals("null") && !s.toLowerCase(Locale.ROOT).contains("talkback")) l.add(s);
        return String.join(":", l);
    }
    static String componenteTalkback(String atual) { return acha("(?:^|:)([^:]*[tT]alk[bB]ack[^:]*)", atual == null ? "" : atual.trim()); }

    // ---------------------------------------------------------------- comandos

    /** Por que um comando merece cuidado, ou "" se só lê ou muda pouco. Na dúvida, avisa. */
    static String perigo(String c) {
        String s = " " + c.replaceAll("\\s+", " ") + " ";
        String[][] p = {
                {"(?:^|[\\s;|&(`$/])rm\\s", "apaga arquivos"}, {"\\bpm (?:clear|uninstall)\\b|\\bpackage (?:clear|uninstall)\\b", "apaga um app ou os dados dele"},
                {"\\bpm (?:disable|disable-user|hide|suspend)\\b", "desliga um app"}, {"\\b(?:reboot|shutdown)\\b|\\bsvc power\\b", "reinicia ou desliga o celular"},
                {"\\b(?:dd|mkfs\\S*|wipe|format|sm|fastboot)\\s", "mexe direto no armazenamento"}, {"\\blocksettings\\b|\\blockscreen", "mexe no bloqueio da tela"},
                {"enabled_accessibility_services|accessibility_enabled|touch_exploration", "pode desligar o leitor de tela"}, {"\\bdpm\\b|\\bdevice_policy\\b", "mexe na administração do celular"},
                {"\\bpm (?:grant|revoke|install\\S*)\\b|\\bappops set\\b|\\bappops reset\\b", "muda permissões ou instala"}, {"\\b(?:curl|wget|nc|netcat|toybox nc)\\b", "usa a internet"},
                {"\\bcontent (?:insert|delete|update|call|query|read)\\b", "lê ou muda dados dos apps, como contatos e SMS"}, {"\\bcmd (?:testharness|overlay|role)\\b", "muda o sistema"},
                {"\\binput\\b|\\bmonkey\\b", "toca na tela no seu lugar"}, {"\\bam (?:start\\S*|broadcast|force-stop|kill\\S*|instrument)\\b", "abre ou fecha apps"},
                {"\\bscreencap\\b|\\bscreenrecord\\b", "captura a tela"}, {"\\bservice call\\b", "fala direto com um serviço do sistema"},
                {"\\bsettings (?:put|delete|reset)\\b|\\bsetprop\\b|\\bdevice_config\\b", "muda uma configuração"}, {"\\bsvc \\S+ (?:enable|disable)\\b|\\bcmd (?:wifi|connectivity|bluetooth_manager|notification|statusbar|uimode|media_session|display)\\b", "muda um ajuste do celular"},
                {"\\b(?:mv|cp|chmod|touch|mkdir|tee|truncate|kill|pkill|killall|ln)\\s", "muda arquivos ou encerra processos"}, {"\\b(?:eval|base64|source)\\b|\\bsh\\b|\\bsu\\b|\\bxargs\\b|\\bapp_process\\b", "roda outro comando escondido dentro dele"},
                {"(?:^|[^0-9&>])>{1,2}\\s*(?!/dev/null|&)", "grava num arquivo"}};
        List<String> r = new ArrayList<>();
        for (String[] x : p) if (Pattern.compile(x[0]).matcher(s).find()) r.add(x[1]);
        if (r.isEmpty() && !soLe(c)) r.add("pode mudar algo, não reconheci como comando que só lê");
        return String.join("; ", r);
    }

    /** Só o que está aqui conta como leitura. Qualquer outra coisa pede confirmação. */
    private static final Pattern LEITURA = Pattern.compile("(?:getprop|uptime|df|du|ps|free|uname|date|id|whoami|pidof|ls|cat|head|tail|wc|cut|tr|uniq|grep|egrep|fgrep|stat|md5sum|sha256sum|echo|printf|true"
            + "|logcat(?!.*\\s-(?:c|f|-clear|-file))|dumpsys(?!\\s+\\S+\\s+(?:-\\S+\\s+)*(?:set|unplug|reset|enable|disable|force\\S*|unforce|whitelist|tempwhitelist|except\\S*|step|start|stop|write|clear\\S*|--reset|--write))"
            + "|top\\s+-b|sort(?!.*\\s-o)|pm\\s+(?:list|path|dump)|cmd\\s+package\\s+(?:list|path|dump|resolve-activity)|settings\\s+(?:get|list)|cmd\\s+settings\\s+(?:get|list)|(?:cmd\\s+)?appops\\s+get|cmd\\s+uimode\\s+night)(?:\\s.*)?");
    static boolean soLe(String c) {
        if (c.contains("$") || c.contains("`") || c.contains("<(") || c.contains("(") || c.contains("{")) return false;
        String s = c.replaceAll("2>\\s*(?:/dev/null|&1)", " ");
        if (s.contains(">") || s.contains("<")) return false;
        for (String p : s.split("\\|\\||&&|[|;&\n]")) if (!p.trim().isEmpty() && !LEITURA.matcher(p.trim()).matches()) return false;
        return true;
    }
}

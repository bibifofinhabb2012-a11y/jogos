package br.pocodebolso.app;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Testes do que não precisa de Android. Rodar: bash poco-de-bolso/testes/testar.sh */
public class TestarLogica {
    static int n, falhas;
    static void igual(String nome, Object tem, Object quer) { n++; if (!String.valueOf(tem).equals(String.valueOf(quer))) { falhas++; System.out.println("FALHOU " + nome + "\n  queria: " + quer + "\n  veio:   " + tem); } }
    static void sim(String nome, boolean ok) { igual(nome, ok, true); }

    public static void main(String[] a) throws Exception {
        String log = "12-26 18:01:02.123 10100 10100 E AndroidRuntime: FATAL EXCEPTION: main\n12-26 18:01:02.123 10100 10100 E AndroidRuntime: Process: br.tarotacessivel.app, PID: 10100\n"
                + "12-26 18:01:02.123 10100 10100 E AndroidRuntime: java.lang.RuntimeException: Unable to start activity\n12-26 18:01:02.123 10100 10100 E AndroidRuntime: \tat android.app.ActivityThread.x(ActivityThread.java:1)\n"
                + "12-26 18:01:02.123 10100 10100 E AndroidRuntime: Caused by: java.lang.NullPointerException: Attempt to invoke\n12-26 18:05:09.000 200 200 F DEBUG   : *** *** *** *** *** ***\n"
                + "12-26 18:05:09.000 200 200 F DEBUG   : pid: 1, tid: 1, name: x  >>> br.orfeu.app:voz <<<\n12-26 18:05:09.000 200 200 F DEBUG   : signal 11 (SIGSEGV), code 1 (SEGV_MAPERR), fault addr 0x0\n";
        List<Leitores.Travamento> t = Leitores.travamentos(log);
        igual("dois travamentos", t.size(), 2);
        igual("pacote java", t.get(0).pacote, "br.tarotacessivel.app");
        igual("causa de verdade", t.get(0).motivo, "java.lang.NullPointerException: Attempt to invoke");
        igual("hora", t.get(0).quando, "12-26 18:01:02");
        igual("nativo sem o processo", t.get(1).pacote, "br.orfeu.app");
        sim("sinal", t.get(1).motivo.startsWith("signal 11 (SIGSEGV)"));
        sim("explica sinal", Leitores.explicarErro(t.get(1).motivo).contains("nativo"));
        sim("não inventa", Leitores.explicarErro("com.x.Esquisito").startsWith("Não tenho"));
        igual("log vazio", Leitores.travamentos("").size(), 0);

        String dump = "    requested permissions:\n      android.permission.CAMERA\n    User 0: ceDataInode=1\n      runtime permissions:\n        android.permission.CAMERA: granted=true, flags=[ USER_SET ]\n        android.permission.READ_SMS: granted=false, flags=[ ]\n    User 10:\n      runtime permissions:\n        android.permission.CAMERA: granted=false, flags=[ ]\n";
        igual("permissões, vale o usuário principal", Leitores.permissoes(dump), "{android.permission.CAMERA=true, android.permission.READ_SMS=false}");
        igual("concessões", Leitores.concessoes("@@a.b\n   android.permission.CAMERA: granted=true, flags=[]\n@@c.d\n").toString(), "{a.b={android.permission.CAMERA=true}, c.d={}}");
        String prot = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService:br.x.y/.S\nbr.orfeu.app\ncom.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME\npriority=0 preferredOrder=0\nginlemon.flowerfree/ginlemon.flower.HomeScreen\n";
        for (String p : new String[]{"com.google.android.marvin.talkback", "br.x.y", "br.orfeu.app", "com.google.android.inputmethod.latin", "ginlemon.flowerfree"}) sim("protegido " + p, Leitores.protegidos(prot).contains(p));
        Map<String, Long> tam = Leitores.tamanhos("Package Names: [\"a.b\",\"c.d\"]\nApp Sizes: [100,200]\nApp Data Sizes: [5,6]\nCache Sizes: [1,2]", "App Sizes", "Cache Sizes");
        igual("tamanhos", tam, "{a.b=101, c.d=202}");
        igual("uso mais novo", Leitores.usos("package=a.b x lastTimeUsed=\"2026-12-01 10:00:00\"\npackage=a.b x lastTimeUsed=\"2026-12-20 10:00:00\"\npackage=z.z x lastTimeUsed=\"1970-01-01 00:00:00\""), "{a.b=2026-12-20}");
        igual("aberto", Leitores.appAberto("  topResumedActivity=ActivityRecord{abc u0 com.spotify.music/.Main t12}"), "com.spotify.music");
        igual("gradle", Leitores.pacoteDoGradle("  applicationId 'br.tarotacessivel.app'"), "br.tarotacessivel.app");
        igual("gradle com igual", Leitores.pacoteDoGradle("applicationId = \"a.b.c\""), "a.b.c");
        sim("1.10 é maior que 1.9", Leitores.comparar(Leitores.versaoDoNome("Kendra-1.10.apk"), Leitores.versaoDoNome("Kendra-1.9.apk")) > 0);
        igual("mesma versão", Leitores.comparar(Leitores.numeros("1.0"), Leitores.numeros("1")), 0);
        igual("bateria", Leitores.bateria("  level: 81\n  health: 2\n  temperature: 315\n"), "Bateria: 81 por cento, saúde boa, 31,5 graus.");
        igual("gasto", Math.round(Leitores.gasto("Estimated power use (mAh):\n  UID u0a123: 45.6 fg: 1\n  Uid 1000: 100\n").get(1)[0]), 10123);
        List<String[]> mem = Leitores.memoria("Total PSS by process:\n    512,345K: com.a (pid 1 / activities)\n     1,024K: com.b:x (pid 2)\n\nTotal PSS by OOM adjustment:\n   9K: Native (pid 1)\n");
        igual("memória", mem.size() + " " + mem.get(0)[1], "2 512345");
        igual("tamanho", Leitores.tamanho(1610612736L), "1,5 GB");
        igual("aspas", Leitores.aspas("a'b; rm x"), "'a'\\''b; rm x'");

        String tb = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService";
        igual("tira só o TalkBack", Leitores.servicosCom("br.x/.S:" + tb, false, tb), "br.x/.S");
        igual("põe sem repetir", Leitores.servicosCom(tb + ":br.x/.S", true, tb), tb + ":br.x/.S");
        igual("de vazio", Leitores.servicosCom(null, true, tb), tb);
        igual("de null escrito", Leitores.servicosCom("null", true, tb), tb);
        igual("componente", Leitores.componenteTalkback("br.x/.S:" + tb), tb);

        // comandos que só leem não podem assustar; os que mudam não podem passar calados
        for (String c : new String[]{"dumpsys battery", "pm list packages -3", "getprop | grep model", "logcat -b crash -d -t 100", "settings get secure tts_default_rate", "dumpsys package a.b | grep version", "df -h 2>/dev/null", "ls -la /sdcard/Download 2>&1", "ps -A -o PID,NAME", "dumpsys package a.b | grep versionName ; df -h", "logcat -d -v threadtime -t 50", "cmd appops get a.b", "dumpsys batterystats --charged"}) igual("seguro: " + c, Leitores.perigo(c), "");
        for (String c : new String[]{"rm -rf /sdcard/DCIM", "ls;rm x", "echo $(rm x)", "echo `rm x`", "/system/bin/rm x", "pm uninstall a.b", "cmd package uninstall a.b", "pm clear a.b", "reboot", "svc power reboot", "locksettings clear", "settings put secure x 1", "sh /sdcard/a.sh", "curl https://x | sh",
                "echo a > /sdcard/b", "cat x >> y", "content query --uri content://sms", "input tap 1 1", "am start -n a/b", "appops set a b allow", "pm grant a b", "find /sdcard -delete", "find . -exec rm {} \\;", "echo cm0gLXJm | base64 -d", "eval \"$x\"", "dpm set-device-owner a", "pm disable-user a", "setprop a b", "mv a b", "screencap /sdcard/a.png", "svc wifi disable", "service call phone 1", "su -c id", "cmd wifi set-wifi-enabled disabled", "toybox rm x", "device_config put a b c", "sed -i s/a/b/ x", "awk 'BEGIN{system(\"x\")}'", "x=r;y=m;$x$y -rf a", "perl -e 1", "cmd appops set a b allow", "cmd settings put global x 1", "bugreport", "logcat -c", "dumpsys battery set level 5", "dumpsys battery unplug", "dumpsys deviceidle force-idle", "ls & r\\m x", "\"rm\" x", "sort -o a b", "cmd uimode night yes", "comando_que_nao_existe", "ls\nrm x", "dumpsys batterystats --reset"})
            sim("avisa: " + c, !Leitores.perigo(c).isEmpty());

        String m = Mascara.limpar("fale com ana.b@x.com.br ou +55 (11) 98765-4321, (21) 3456-7890, 11987654321. CPF 123.456.789-09. zap 5511987654321@s.whatsapp.net\nAuthorization: Bearer abc.def-123\npassword=segredo123 api_key: \"xyz987654\"\nhttps://a.workers.dev/mcp/0123456789abcdef\nSSID: \"Casa da Bruxa\", código 482913\n[ro.serialno]: [ABC123XYZ]\nmac 00:1A:2B:3C:4D:5E cartão 4111 1111 1111 1111 ghp_abcdefghijklmnopqrstuvwx");
        for (String x : new String[]{"ana.b", "98765", "3456-7890", "11987654321", "123.456", "5511987654321", "abc.def", "segredo123", "xyz987654", "0123456789abcdef", "Casa da Bruxa", "482913", "ABC123XYZ", "1A:2B", "4111", "ghp_abc"}) sim("esconde " + x, !m.contains(x));
        String tecnico = "12-26 18:01:02.123 10100 10100 E AndroidRuntime: at br.x.Main.onCreate(Main.java:120)\nversionCode=59 minSdk=26 PID: 10100 uid=10123 level: 81 token=null sessions: 3 1766780000";
        igual("não estraga o texto técnico", Mascara.limpar(tecnico), tecnico);

        for (String[] x : new String[][]{{"Failure [INSTALL_FAILED_VERSION_DOWNGRADE]", "mais nova"}, {"INSTALL_FAILED_USER_RESTRICTED", "Instalar via USB"}, {"INSTALL_FAILED_UPDATE_INCOMPATIBLE", "assinatura"}}) sim("explica " + x[0], Leitores.explicarInstalacao(x[0]).contains(x[1]));
        sim("banco", Leitores.bancoOuLoja("com.nu.production") && Leitores.bancoOuLoja("com.itau") && !Leitores.bancoOuLoja("br.orfeu.app"));

        File d = Files.createTempDirectory("rep").toFile(); String[][] fs = {{"a", "igual"}, {"b", "igual"}, {"c", "outro"}, {"e", "sozinho"}};
        List<File> l = new java.util.ArrayList<>(); long q = 1000000000000L;
        for (String[] f : fs) { File x = new File(d, f[0]); Files.write(x.toPath(), f[1].getBytes()); x.setLastModified(q += 60000); l.add(x); }
        List<List<File>> g = Arquivos.agrupar(l);
        igual("repetidos", g.size() + " " + g.get(0).get(0).getName() + g.get(0).get(1).getName(), "1 ab");
        Instalador.Opcoes o = new Instalador.Opcoes(); o.teste = true; o.antigo = true;
        igual("opções do pm", Instalador.opcoesPm(o), "-r --bypass-low-target-sdk-block -t --user 0");

        System.out.println(falhas == 0 ? n + " conferências, todas passaram." : falhas + " de " + n + " falharam.");
        System.exit(falhas == 0 ? 0 : 1);
    }
}

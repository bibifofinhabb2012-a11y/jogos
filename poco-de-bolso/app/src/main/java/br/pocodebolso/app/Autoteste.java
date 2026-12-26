package br.pocodebolso.app;

import android.content.pm.ShortcutManager;
import android.os.Build;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/** Confere, no aparelho, o que funciona. Não apaga, não instala e não desliga nada: o que só dá para provar mudando algo sai como "não testado". */
final class Autoteste {
    final MainActivity t;
    Autoteste(MainActivity t) { this.t = t; }

    private static String tem(boolean ok, String senao) { return ok ? "" : senao; }
    private static Callable<String> cmd(String c, String deveTer, String senao) {
        return () -> { Shell.Saida s = Shell.rodar(c, 60, 400_000); return s.bloqueada() ? Shell.BLOQUEIO : s.texto.contains(deveTer) ? "" : senao + ". Resposta: " + (s.texto.length() > 160 ? s.texto.substring(0, 160) : s.texto); };
    }

    private Map<String, Callable<String>> testes() {
        Map<String, Callable<String>> m = new LinkedHashMap<>();
        m.put("Internet e GitHub", () -> tem(Rede.ler("https://api.github.com/repos/" + Atualizador.REPO + "/commits/main").contains("\"sha\""), "o GitHub respondeu diferente"));
        m.put("Servidor do conector", () -> tem(Rede.ler(Claude.SERVIDOR + "/").contains("poco-de-bolso"), "respondeu diferente"));
        m.put("Permissão para instalar apps", () -> tem(t.getPackageManager().canRequestPackageInstalls(), "falta dar"));
        m.put("Acesso aos arquivos", () -> tem(t.arquivos.temAcesso(), "falta dar"));
        m.put("Listar os arquivos", () -> !t.arquivos.temAcesso() ? "depende do acesso aos arquivos" : tem(Arquivos.raiz().listFiles() != null, "o Android não mostrou nada"));
        m.put("Mudar brilho e tela sem o Shizuku", () -> tem(Poder.sistema(t), "falta dar"));
        m.put("Religar o TalkBack sem o Shizuku", () -> tem(Poder.seguro(t), "falta dar"));
        m.put("Não perturbe sem o Shizuku", () -> tem(Poder.silencio(t), "falta dar"));
        m.put("Ler os volumes", () -> tem(Poder.volume(t, android.media.AudioManager.STREAM_MUSIC) >= 0, "não leu"));
        m.put("Atalho de rotina na tela inicial", () -> { ShortcutManager s = t.getSystemService(ShortcutManager.class); return tem(s != null && s.isRequestPinShortcutSupported(), "a tela inicial que você usa não aceita"); });
        m.put("Lista de apps", () -> tem(Apps.instalados(t, false).size() > 1, "veio vazia"));
        m.put("Shizuku", () -> tem(Shell.pronto(), "está " + Shell.estado(t)));
        if (!Shell.pronto()) return m;
        m.put("Rodar comando", cmd("echo bolso", "bolso", "o comando não respondeu"));
        m.put("Poder do adb", cmd("id", "uid=2000", "o Shizuku não está rodando como adb"));
        m.put("O adb lê os arquivos deste app, para instalar", () -> {
            File f = new File(t.getExternalFilesDir(null), "teste.txt"); Dados.escrever(f, "leu"); String s = Shell.texto("cat " + Leitores.aspas(f.getPath())); f.delete(); return tem(s.equals("leu"), "não leu: " + Tela.curto(s)); });
        m.put("Começar uma instalação", () -> {
            Shell.Saida s = Shell.rodar("pm install-create -r"); java.util.regex.Matcher x = java.util.regex.Pattern.compile("\\[(\\d+)\\]").matcher(s.texto);
            if (!x.find()) return Leitores.explicarInstalacao(s.texto); Shell.rodar("pm install-abandon " + x.group(1)); return ""; });
        m.put("Gravar uma configuração", () -> { Shell.Saida s = Shell.rodar("settings put global pocodebolso_teste 1 && settings get global pocodebolso_teste; settings delete global pocodebolso_teste >/dev/null"); return s.bloqueada() ? Shell.BLOQUEIO : tem(s.texto.trim().equals("1"), "não gravou: " + Tela.curto(s.texto)); });
        m.put("Tamanho dos apps", () -> tem(!Leitores.tamanhos(Shell.texto("dumpsys diskstats"), "App Sizes").isEmpty(), "não entendi a resposta do Android"));
        m.put("Uso dos apps", () -> tem(!Leitores.usos(Shell.rodar("dumpsys usagestats | grep lastTimeUsed= | head -n 300", 60, 400_000).texto).isEmpty(), "não entendi a resposta do Android"));
        m.put("Permissões dos apps", () -> tem(!Leitores.permissoes(Shell.texto("dumpsys package " + t.getPackageName())).isEmpty() || Build.VERSION.SDK_INT < 33, "não entendi a resposta do Android"));
        m.put("Segundo plano dos apps", cmd("cmd appops get " + t.getPackageName() + " RUN_ANY_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND", "não entendi a resposta do Android"));
        m.put("Qual app está aberto", () -> tem(Leitores.appAberto(Shell.texto("dumpsys activity activities")) != null, "não entendi a resposta do Android"));
        m.put("Registro de travamentos", () -> { Shell.Saida s = Shell.rodar("logcat -b crash -d -t 5"); return tem(s.ok(), Tela.curto(s.texto)); });
        m.put("Diário de um app", () -> { Shell.Saida s = Shell.rodar("logcat -d -v threadtime --uid=" + android.os.Process.myUid() + " -t 5"); return tem(s.ok(), Tela.curto(s.texto)); });
        m.put("Bateria", () -> tem(Leitores.bateria(Shell.texto("dumpsys battery")).contains("por cento"), "não entendi a resposta do Android"));
        m.put("Gasto de bateria por app", () -> tem(!Leitores.gasto(Shell.rodar("dumpsys batterystats --charged", 90, 4_000_000).texto).isEmpty(), "não entendi, ou ainda não há medida desde a carga"));
        m.put("Memória por app", () -> tem(!Leitores.memoria(Shell.texto("dumpsys meminfo")).isEmpty(), "não entendi a resposta do Android"));
        m.put("Temperatura", cmd("dumpsys thermalservice", "hermal", "o aparelho não informa"));
        return m;
    }

    void pagina() {
        t.abrir("Autoteste", () -> {
            t.texto("Confere cada função neste celular e monta um relatório só. Não apaga nem muda nada seu.");
            t.botao("Começar", true, () -> t.fazer("Testando.", this::rodar, r -> { t.erros.um(r); t.falar(r.texto().split("\n")[1]); }));
        });
    }
    private Dados.Relatorio rodar() {
        List<String> sim = new ArrayList<>(), nao = new ArrayList<>(); int n = 0;
        Map<String, Callable<String>> m = testes();
        for (Map.Entry<String, Callable<String>> e : m.entrySet()) {
            if (++n % 8 == 0) t.andamento(n + " de " + m.size() + ".");
            String r; try { r = e.getValue().call(); } catch (Throwable x) { r = Dados.motivo(x); }
            if (r.isEmpty()) sim.add(e.getKey()); else nao.add(e.getKey() + ": " + r);
        }
        String v = "?"; try { v = t.getPackageManager().getPackageInfo(t.getPackageName(), 0).versionName; } catch (Exception e) { /* sempre existe */ }
        return Dados.gravar(t, "Autoteste", sim.size() + " funcionam, " + nao.size() + " com problema.\nPoco de Bolso " + v + ", " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ", " + Build.DISPLAY
                + "\n\nCom problema:\n" + (nao.isEmpty() ? "nenhum" : String.join("\n", nao)) + "\n\nFuncionam:\n" + String.join("\n", sim)
                + "\n\nNão testado, porque mudaria o celular: instalar, desinstalar, desligar app, limpar cache, modo banco, emprestar, guarda do TalkBack, perfis, blocos dos ajustes rápidos."
                + (Shell.pronto() ? "" : "\nCom o Shizuku ligado, o autoteste confere mais 15 funções."));
    }
}

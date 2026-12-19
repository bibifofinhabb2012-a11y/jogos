package br.lancador.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Permissões (1.8): tudo o que o Lançador pode pedir, numa tela só, com o que já está liberado e o que falta.
 * "Pedir tudo agora" pede as permissões comuns de uma vez (o Android mostra uma pergunta por grupo) e depois abre,
 * uma a uma, as telas dos acessos especiais que faltam: a cada volta para cá, segue para o próximo.
 * Com o Shizuku, "Liberar tudo com o Shizuku" dá quase tudo sem tela nenhuma.
 * Abre sozinha uma vez, na primeira vez que o Lançador abre numa versão nova com permissões faltando.
 */
public class PermissoesActivity extends TelaBase {
    static final int VERSAO = 1; // sobe quando entrar permissão nova, para perguntar de novo uma vez
    private static final int P_COMUNS = 1, P_FUNDO = 2;
    private boolean seguindo = false;
    private int proximo = 0;
    private boolean esperandoPergunta = false; // a pergunta do Android também passa pelo onResume
    private long ultimoSeguir = 0;

    /** Permissões comuns (uma pergunta do Android cada grupo): {permissão, para que serve}. */
    static List<String[]> comuns() {
        List<String[]> l = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) l.add(new String[]{Manifest.permission.POST_NOTIFICATIONS, "Notificações do Lançador (avisos, atendimento, quer responder)"});
        l.add(new String[]{Manifest.permission.RECORD_AUDIO, "Microfone (falar com o Lançador, conversa ao vivo)"});
        l.add(new String[]{Manifest.permission.CAMERA, "Câmera (câmera ao vivo, fotos para descrever)"});
        l.add(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, "Localização (onde estou, lugares, tempo, rotinas de lugar)"});
        l.add(new String[]{Manifest.permission.READ_CONTACTS, "Contatos (busca, ligar e mandar mensagem, atendimento)"});
        l.add(new String[]{Manifest.permission.READ_CALENDAR, "Agenda (widget, resumo do dia, horários do atendimento)"});
        l.add(new String[]{Manifest.permission.WRITE_CALENDAR, "Agenda, escrever (marcar as consultas do atendimento)"});
        l.add(new String[]{Manifest.permission.READ_PHONE_STATE, "Telefone (quem está ligando, rotinas de chamada)"});
        l.add(new String[]{Manifest.permission.READ_CALL_LOG, "Registro de chamadas (dizer o número de quem liga)"});
        if (Build.VERSION.SDK_INT >= 31) l.add(new String[]{Manifest.permission.BLUETOOTH_CONNECT, "Dispositivos por perto (fone Bluetooth nas rotinas)"});
        if (Build.VERSION.SDK_INT <= 32) l.add(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, "Arquivos e fotos"});
        return l;
    }

    /** Acessos especiais, cada um numa tela do Android: {chave, nome, para que serve}. */
    static final String[][] ESPECIAIS = {
            {"notificacoes", "Acesso às notificações", "O que chegou, números nos ícones, quer responder e atendimento"},
            {"ajudante", "Assistente nos outros apps (acessibilidade)", "descrever a tela e as figurinhas, botões sem nome, tarefas nos apps"},
            {"bateria", "Bateria sem restrições", "para o HyperOS não parar o Lançador com a tela desligada"},
            {"arquivos", "Acesso a todos os arquivos", "gerenciador de arquivos e conexão com o computador"},
            {"ajustes", "Mudar ajustes do sistema", "brilho e rotação pela Central de controle"},
            {"naoperturbe", "Acesso ao Não perturbe", "ligar e desligar o Não perturbe"},
            {"uso", "Acesso ao uso dos apps", "relatório de uso e o app da frente nas rotinas"},
            {"alarmes", "Alarmes e lembretes", "rotinas na hora certa"},
            {"instalar", "Instalar apps desconhecidos", "o Lançador se atualizar sozinho"},
            {"fundo", "Localização o tempo todo", "rotinas de chegar e sair de lugares com o Lançador fechado"},
    };

    static boolean temComum(Context c, String p) { return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    static boolean tem(Context c, String chave) {
        try {
            switch (chave) {
                case "notificacoes": return Avisos.permitido(c);
                case "ajudante": return Ajudante.ligado(c);
                case "bateria": { PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE); return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName()); }
                case "arquivos": return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
                case "ajustes": return Settings.System.canWrite(c);
                case "naoperturbe": { NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); return nm != null && nm.isNotificationPolicyAccessGranted(); }
                case "uso": {
                    AppOpsManager ao = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
                    return ao != null && ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
                }
                case "alarmes": { if (Build.VERSION.SDK_INT < 31) return true; AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); return am != null && am.canScheduleExactAlarms(); }
                case "instalar": return c.getPackageManager().canRequestPackageInstalls();
                case "fundo": return temComum(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION);
                default: return true;
            }
        } catch (Exception e) { return true; }
    }

    static int faltando(Context c) {
        int n = 0;
        for (String[] p : comuns()) if (!temComum(c, p[0])) n++;
        for (String[] e : ESPECIAIS) if (!tem(c, e[0])) n++;
        return n;
    }

    /** Chamado pelo MainActivity: abre esta tela uma vez por VERSAO, se faltar alguma coisa. */
    static void talvezAbrir(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
        if (p.getInt("permissoes_vistas", 0) >= VERSAO) return;
        p.edit().putInt("permissoes_vistas", VERSAO).apply();
        if (faltando(c) > 0) c.startActivity(new Intent(c, PermissoesActivity.class).putExtra("primeira", true));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Permissões");
        botaoBarra("Voltar", this::finish);
        if (getIntent().getBooleanExtra("primeira", false))
            falar("Para tudo funcionar, o Lançador precisa de algumas permissões. Toque em Pedir tudo agora, ou escolha uma por uma.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        desenhar();
        if (seguindo && !esperandoPergunta) getWindow().getDecorView().postDelayed(this::seguir, 600);
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void desenhar() {
        limpar();
        int falta = faltando(this);
        titulo.setContentDescription("Permissões, " + (falta == 0 ? "tudo liberado" : falta == 1 ? "falta 1" : "faltam " + falta));
        if (falta == 0) texto("Tudo liberado. O Lançador pode usar todas as funções.");
        else {
            texto("Cada permissão liga uma parte do Lançador. Nada é mandado para fora sem você pedir. "
                    + "Pedir tudo agora: o Android pergunta as comuns, uma de cada vez; depois eu abro, uma por uma, as telas dos acessos especiais. "
                    + "Em cada tela, ligue o Lançador e volte (gesto de voltar): eu sigo para a próxima.");
            linha("Pedir tudo agora", "Pedir tudo agora, " + (falta == 1 ? "falta 1" : "faltam " + falta), this::pedirTudo, null);
            if (Privilegio.pronto()) linha("Liberar tudo com o Shizuku", "Liberar tudo com o Shizuku, sem abrir telas", this::comShizuku, null);
            if (Privilegio.instalado(this)) interruptor("Conceder sozinho pelo Shizuku", "ao abrir o Lançador, libera as permissões que faltam sem abrir telas (precisa do Shizuku pronto)", autoLigado(this), v -> autoLigado(this, v));
            if (Privilegio.instalado(this)) interruptor("Ligar a assistente nos outros apps sozinha", "a cada abertura do Lançador, liga sozinha, pelo Shizuku (padrão: desligado; bancos como o Nubank podem ver esse serviço sempre ligado como suspeito; quando precisar dela, a própria tela pede para ligar)", Ajudante.autoLigar(this), v -> Ajudante.autoLigar(this, v));
            if (Build.VERSION.SDK_INT >= 33 && (!Avisos.permitido(this) || !Ajudante.ligado(this)))
                linha("Se aparecer Configuração restrita", "Se o Android disser Configuração restrita ao ligar as notificações ou a assistente nos outros apps: toque aqui, depois em Mais opções, no alto, e em Permitir configurações restritas. Depois volte e tente de novo.",
                        () -> abrirTela(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))), null);
        }
        cabecalho("Comuns");
        for (String[] p : comuns()) {
            boolean ok = temComum(this, p[0]);
            linha(p[1] + (ok ? ": liberada" : ": falta"), null, ok ? null : () -> requestPermissions(new String[]{p[0]}, P_COMUNS), null);
        }
        cabecalho("Acessos especiais");
        for (String[] e : ESPECIAIS) {
            boolean ok = tem(this, e[0]);
            linha(e[1] + (ok ? ": liberado" : ": falta") + "\n" + e[2], e[1] + (ok ? ", liberado. " : ", falta. ") + e[2], ok ? null : () -> { seguindo = false; abrirEspecial(e[0]); }, null);
        }
    }

    private void pedirTudo() {
        List<String> f = new ArrayList<>();
        for (String[] p : comuns()) if (!temComum(this, p[0])) f.add(p[0]);
        if (f.contains(Manifest.permission.ACCESS_FINE_LOCATION)) f.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        seguindo = true;
        proximo = 0;
        ultimoSeguir = 0;
        if (!f.isEmpty()) { esperandoPergunta = true; requestPermissions(f.toArray(new String[0]), P_COMUNS); }
        else seguir();
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] p, int[] r) {
        esperandoPergunta = false;
        desenhar();
        if (seguindo) { ultimoSeguir = 0; seguir(); }
        if (pedido == P_COMUNS) Gatilhos.reprogramar(this);
    }

    /** O próximo acesso especial que falta; no fim, avisa. */
    private void seguir() {
        if (!seguindo || esperandoPergunta || System.currentTimeMillis() - ultimoSeguir < 1500) return;
        ultimoSeguir = System.currentTimeMillis();
        while (proximo < ESPECIAIS.length && tem(this, ESPECIAIS[proximo][0])) proximo++;
        if (proximo >= ESPECIAIS.length) {
            seguindo = false;
            int falta = faltando(this);
            falar(falta == 0 ? "Pronto, tudo liberado." : "Terminei. " + (falta == 1 ? "Ficou faltando 1" : "Ficaram faltando " + falta) + ": estão na lista, com a palavra falta.");
            desenhar();
            focarTitulo();
            return;
        }
        String[] e = ESPECIAIS[proximo++];
        falar(e[1] + ". " + e[2] + ". Ligue o Lançador e volte.");
        String chave = e[0];
        getWindow().getDecorView().postDelayed(() -> abrirEspecial(chave), 2200);
    }

    private void abrirEspecial(String chave) {
        String pk = "package:" + getPackageName();
        switch (chave) {
            case "notificacoes":
                if (Build.VERSION.SDK_INT >= 30) {
                    Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(this, Avisos.class).flattenToString());
                    if (abrirTela(i)) return;
                }
                abrirTela(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                return;
            case "ajudante": Ajudante.ligar(this, null); return;
            case "bateria": abrirTela(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse(pk))); return;
            case "arquivos": if (!abrirTela(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse(pk)))) abrirTela(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); return;
            case "ajustes": abrirTela(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse(pk))); return;
            case "naoperturbe": abrirTela(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); return;
            case "uso": if (!abrirTela(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse(pk)))) abrirTela(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); return;
            case "alarmes": if (Build.VERSION.SDK_INT >= 31) abrirTela(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse(pk))); return;
            case "instalar": abrirTela(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse(pk))); return;
            case "fundo":
                if (!temComum(this, Manifest.permission.ACCESS_FINE_LOCATION)) { falar("Primeiro libere a localização, nas comuns."); if (seguindo) { ultimoSeguir = 0; seguir(); } return; }
                // no Android 11 ou mais novo, abre a tela da localização do app: escolha Permitir o tempo todo
                falar("Escolha Permitir o tempo todo.");
                esperandoPergunta = true;
                requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, P_FUNDO);
                return;
            default:
        }
    }

    private boolean abrirTela(Intent i) {
        try { startActivity(i); return true; } catch (Exception e) { return false; }
    }

    /** Pelo Shizuku: as comuns com pm grant e os acessos especiais com appops, cmd e settings. */
    private void comShizuku() {
        falar("Liberando.");
        seguindo = false;
        liberarComShizuku(this, true, () -> {
            desenhar();
            int falta = faltando(this);
            falar(falta == 0 ? "Pronto, tudo liberado." : (falta == 1 ? "Ficou faltando 1" : "Ficaram faltando " + falta) + ". Use Pedir tudo agora para o resto.");
        });
    }

    /**
     * 2.8: libera as permissões do próprio Lançador pelo Shizuku, sem abrir tela nenhuma. Reaproveitável: a tela de
     * Permissões usa com retorno falado, e o MainActivity usa sozinho ao abrir (ver autoLiberar). Só concede as
     * permissões DESTE app; não mexe em outros apps, não esconde nada e não burla verificação de ninguém.
     */
    static void liberarComShizuku(Context c, boolean comAjudante, Runnable depois) {
        final String pk = c.getPackageName();
        new Thread(() -> {
            for (String[] p : comuns()) Privilegio.rodar("pm grant " + pk + " " + p[0]);
            Privilegio.rodar("pm grant " + pk + " " + Manifest.permission.ACCESS_COARSE_LOCATION);
            Privilegio.rodar("pm grant " + pk + " " + Manifest.permission.ACCESS_BACKGROUND_LOCATION);
            Privilegio.rodar("appops set " + pk + " ACCESS_RESTRICTED_SETTINGS allow");
            Privilegio.rodar("cmd notification allow_listener " + pk + "/" + Avisos.class.getName());
            Privilegio.rodar("cmd notification allow_dnd " + pk);
            Privilegio.rodar("dumpsys deviceidle whitelist +" + pk);
            Privilegio.rodar("appops set " + pk + " RUN_ANY_IN_BACKGROUND allow");
            Privilegio.rodar("appops set " + pk + " MANAGE_EXTERNAL_STORAGE allow");
            Privilegio.rodar("appops set " + pk + " WRITE_SETTINGS allow");
            Privilegio.rodar("appops set " + pk + " GET_USAGE_STATS allow");
            Privilegio.rodar("appops set " + pk + " SCHEDULE_EXACT_ALARM allow");
            Privilegio.rodar("appops set " + pk + " REQUEST_INSTALL_PACKAGES allow");
            Handler m = new Handler(Looper.getMainLooper());
            if (comAjudante && !Ajudante.pausando) m.post(() -> Ajudante.ligar(c, () -> { if (depois != null) m.post(depois); }));
            else if (depois != null) m.post(depois);
        }).start();
    }

    /** Conceder sozinho pelo Shizuku está ligado (padrão: sim; só faz efeito com o Shizuku pronto). */
    static boolean autoLigado(Context c) { return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getBoolean("auto_permissoes", true); }
    static void autoLigado(Context c, boolean v) { c.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putBoolean("auto_permissoes", v).apply(); }

    private static boolean jaAutoLiberou = false;

    /**
     * 2.8: ao abrir o Lançador, se o Shizuku está pronto e falta permissão, libera tudo sozinho pelo Shizuku, uma vez
     * por abertura do app. Avisa a pessoa (nada é escondido). Sem Shizuku pronto, não faz nada.
     * 2.38: a assistente nos outros apps (Ajudante) NÃO entra mais nessa liberação automática por padrão — ela é um
     * serviço de acessibilidade, e ficar sempre ligada é o tipo de coisa que o antifraude de banco observa. Agora só
     * liga sozinha se a pessoa ligar "Ligar a assistente nos outros apps sozinha" (Ajudante.autoLigar); o resto das
     * permissões continua liberando normalmente. Quem usa agente, rotinas ou leitura de tela liga pela tela deles,
     * que já pede isso quando falta.
     */
    static void autoLiberar(Context c) {
        if (jaAutoLiberou || Ajudante.pausando || !autoLigado(c) || !Privilegio.pronto() || faltando(c) == 0) return;
        jaAutoLiberou = true;
        Fala.falar(c, "Shizuku pronto. Liberando sozinho as permissões do Lançador.");
        liberarComShizuku(c, Ajudante.autoLigar(c), null);
    }
}

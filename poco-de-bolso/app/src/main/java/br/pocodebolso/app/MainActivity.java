package br.pocodebolso.app;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import rikka.shizuku.Shizuku;

/** Tela inicial e o que é geral: Shizuku, permissões, modo banco, ajustes e ajuda. */
public class MainActivity extends Tela {
    Apps apps; Atualizador atualizador; Instalador instalador; Erros erros; Celular celular; Arquivos arquivos; Rotinas rotinas; Claude claude; Autoteste autoteste;
    private Aceita<List<Uri>> aoEscolher;
    private String estadoAntes = "";
    private final Runnable mudou = () -> { String e = Shell.estado(this); if (!e.equals(estadoAntes)) { estadoAntes = e; if (pilha.size() == 1 || (pilha.peek() != null && pilha.peek().titulo.startsWith("Shizuku"))) redesenhar(); } };
    private final Shizuku.OnBinderReceivedListener chegou = () -> h.post(mudou);
    private final Shizuku.OnBinderDeadListener morreu = () -> h.postDelayed(mudou, 300);
    private final Shizuku.OnRequestPermissionResultListener permissao = (cod, r) -> h.post(() -> { mudou.run(); falar(r == 0 ? "Permissão do Shizuku dada." : "O Shizuku não deu a permissão."); });

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        guardarQueda();
        apps = new Apps(this); atualizador = new Atualizador(this); instalador = new Instalador(this); erros = new Erros(this); celular = new Celular(this);
        arquivos = new Arquivos(this); rotinas = new Rotinas(this); claude = new Claude(this); autoteste = new Autoteste(this);
        Shizuku.addBinderReceivedListenerSticky(chegou); Shizuku.addBinderDeadListener(morreu); Shizuku.addRequestPermissionResultListener(permissao);
        estadoAntes = Shell.estado(this);
        if (Dados.prefs(this).getBoolean("guarda", false)) GuardaService.ligar(this, true);
        abrir("Poco de Bolso", this::home);
        recebido(getIntent());
    }
    @Override protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(chegou); Shizuku.removeBinderDeadListener(morreu); Shizuku.removeRequestPermissionResultListener(permissao);
        super.onDestroy();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); recebido(i); }
    private void recebido(Intent i) {
        if (i == null || !Intent.ACTION_VIEW.equals(i.getAction()) || i.getData() == null) return;
        Uri u = i.getData();
        i.setAction(null);
        if ("content".equals(u.getScheme())) instalador.preparado("Lendo o APK.", Collections.singletonList(u));
    }

    /** Se este app cair, o motivo fica nos relatórios. */
    private void guardarQueda() {
        final Thread.UncaughtExceptionHandler antes = Thread.getDefaultUncaughtExceptionHandler();
        final android.content.Context c = getApplicationContext();
        if (antes instanceof Queda) return;
        Thread.setDefaultUncaughtExceptionHandler(new Queda(c, antes));
    }
    private static final class Queda implements Thread.UncaughtExceptionHandler {
        final android.content.Context c; final Thread.UncaughtExceptionHandler antes;
        Queda(android.content.Context c, Thread.UncaughtExceptionHandler a) { this.c = c; antes = a; }
        @Override public void uncaughtException(Thread t, Throwable e) {
            try { java.io.StringWriter w = new java.io.StringWriter(); e.printStackTrace(new java.io.PrintWriter(w)); Dados.gravar(c, "O Poco de Bolso travou", Leitores.explicarErro(w.toString()) + "\n\n" + w); } catch (Throwable x) { /* nada mais a fazer */ }
            if (antes != null) antes.uncaughtException(t, e);
        }
    }

    private void home() {
        if (Dados.prefs(this).getBoolean("banco", false)) botao("Sair do modo banco", true, this::sairDoBanco);
        if (Dados.prefs(this).getBoolean("emprestado", false)) { texto("Celular emprestado."); entrada("Pegar de volta", "em Celular, Emprestar", () -> celular.pagina()); }
        botao("Atualizar meus apps", true, () -> atualizador.pagina());
        botao("Apps", () -> apps.pagina());
        botao("Erros e relatórios", () -> erros.pagina());
        botao("Claude", () -> claude.pagina());
        botao("Celular", () -> celular.pagina());
        botao("Arquivos", () -> arquivos.pagina());
        botao("Comandos e rotinas", () -> rotinas.pagina());
        botao("Modo banco", this::banco);
        entrada("Shizuku e permissões", Shell.estado(this), this::paginaShizuku);
        botao("Autoteste", () -> autoteste.pagina());
        botao("Ajustes e ajuda", this::ajustes);
    }

    // ---------------------------------------------------------------- Shizuku

    void paginaShizuku() {
        abrir("Shizuku e permissões", () -> {
            String e = Shell.estado(this);
            texto("Shizuku: " + e + ".");
            if (!Shell.instalado(this)) { texto("O Shizuku é um app gratuito que empresta aos outros o poder do adb, sem root e sem computador."); botao("Baixar o Shizuku", true, () -> Shell.abrir(this)); }
            else if (!Shell.rodando()) { texto("Abra o Shizuku e inicie pela depuração por Wi-Fi. É preciso repetir quando o celular reinicia."); botao("Abrir o Shizuku", true, () -> Shell.abrir(this)); }
            else if (!Shell.pronto()) botao("Permitir o Poco de Bolso no Shizuku", true, Shell::pedir);
            else {
                botao("Dar as permissões de uma vez", true, () -> fazer("Dando.", () -> Poder.preparar(this), r -> { redesenhar(); falar(r.isEmpty() ? "Todas dadas." : "Algumas não foram: " + r); }));
                texto("Faça isso uma vez. Depois, brilho, tela, Não perturbe, TalkBack e modo banco funcionam mesmo com o Shizuku desligado.");
            }
            secao("Permissões");
            linha("Instalar apps", getPackageManager().canRequestPackageInstalls(), Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
            entrada("Acesso aos arquivos", arquivos.temAcesso() ? "dada" : "falta", () -> arquivos.pedirAcesso());
            linha("Mudar ajustes do sistema", Poder.sistema(this), Settings.ACTION_MANAGE_WRITE_SETTINGS);
            entrada("Não perturbe", Poder.silencio(this) ? "dada" : "falta", () -> ir(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
            entrada("TalkBack e depuração", Poder.seguro(this) ? "dada" : "falta, só pelo Shizuku", () -> falar(Poder.seguro(this) ? "Já está dada." : "Ligue o Shizuku e toque em Dar as permissões de uma vez."));
            botao("Opções do desenvolvedor", () -> ir(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
        });
    }
    private void linha(String nome, boolean dada, String tela) { entrada(nome, dada ? "dada" : "falta", () -> ir(new Intent(tela, Uri.parse("package:" + getPackageName())))); }
    void ir(Intent i) { try { startActivity(i); } catch (Exception e) { falar("Este Android não tem essa tela."); } }
    @Override protected void onResume() { super.onResume(); if (pilha.peek() != null && (pilha.peek().titulo.startsWith("Shizuku") || pilha.peek().titulo.equals("Arquivos"))) redesenhar(); }

    // ---------------------------------------------------------------- modo banco

    private void banco() {
        abrir("Modo banco", () -> {
            texto("Encerra o Shizuku e desliga a depuração e as opções do desenvolvedor, coisas que alguns bancos estranham. Reduz o risco, mas não garante que o banco aceite. O Poco de Bolso não tem serviço de acessibilidade.");
            if (Dados.prefs(this).getBoolean("banco", false)) { botao("Sair do modo banco", true, this::sairDoBanco); return; }
            botao("Ligar o modo banco", true, () -> fazer("Desligando.", () -> Poder.banco(this), r -> {
                redesenhar();
                if (r.isEmpty()) { falar("Tudo desligado. Pode abrir o banco."); return; }
                confirmar(r + ". Abrir as opções do desenvolvedor para desligar na mão?", "Abrir", () -> ir(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
            }));
            botao("Ver o que está ligado agora", () -> fazer(null, () -> {
                String s = "Shizuku " + Shell.estado(this);
                for (String[] x : new String[][]{{"development_settings_enabled", "opções do desenvolvedor"}, {"adb_enabled", "depuração USB"}, {"adb_wifi_enabled", "depuração por Wi-Fi"}}) s += ". " + x[1] + ("1".equals(Poder.ler(this, "global", x[0])) ? " ligadas" : " desligadas");
                return s + ".";
            }, this::falar));
            texto("Há um bloco Modo banco para os ajustes rápidos.");
        });
    }
    private void sairDoBanco() {
        fazer("Religando.", () -> Poder.sairDoBanco(this), r -> { redesenhar(); if (r.isEmpty()) confirmar("A depuração voltou. Agora inicie o Shizuku.", "Abrir o Shizuku", () -> Shell.abrir(this)); else falar(r + "."); });
    }

    // ---------------------------------------------------------------- ajustes e ajuda

    private void ajustes() {
        abrir("Ajustes e ajuda", () -> {
            secao("Aparência");
            opcoes(new String[]{"Seguir o celular", "Tema claro", "Tema escuro"}, Dados.prefs(this).getInt("tema", 0), k -> { Dados.prefs(this).edit().putInt("tema", k).apply(); moldura(); redesenhar(); falar("Mudado."); });
            secao("Ajuda");
            String[][] a = {
                    {"Primeira vez", "Em Shizuku e permissões, inicie o Shizuku, permita o Poco de Bolso e toque em Dar as permissões de uma vez. Depois rode o Autoteste."},
                    {"O que funciona sem o Shizuku", "Atualizar e instalar apps, com confirmação do Android quando ele pede, arquivos, volumes, guardar APK, relatórios e o conector do Claude. Depois de dar as permissões uma vez, também brilho, tela, Não perturbe, TalkBack, perfis sem esconder apps e modo banco."},
                    {"Um app travou", "Abra Erros e relatórios, Um app travou agora. Se precisar de mais detalhe, grave o diário do app, repita o problema e volte."},
                    {"Mandar para o Claude", "Todo relatório tem Mandar pro Claude. Você vê o texto antes, já com dados pessoais escondidos, e ele some do servidor em 7 dias."},
                    {"Comandos que o Claude sugere", "Ficam em Claude, Ver o que o Claude sugeriu. Nada roda sozinho, e a resposta só vai se você mandar."},
                    {"Voltar atrás", "Celular, Desfazer mudanças, desfaz permissões, segundo plano, apps desligados e configurações. Desinstalar e apagar dados não têm volta."},
                    {"Blocos dos ajustes rápidos", "Edite os ajustes rápidos do Android e ponha Modo banco, Religar TalkBack e Rotina favorita."}};
            for (String[] x : a) botao(x[0], () -> abrir(x[0], () -> texto(x[1])));
            secao("Sobre");
            String v = ""; try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { /* sempre existe */ }
            texto("Poco de Bolso " + v + ". Usa a biblioteca do Shizuku, de RikkaApps, licença Apache 2.0.");
        });
    }

    // ---------------------------------------------------------------- escolher arquivos

    void escolherArquivos(Aceita<List<Uri>> ao) {
        aoEscolher = ao;
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 9); } catch (Exception e) { falar("Não consegui abrir o seletor de arquivos."); }
    }
    @Override protected void onActivityResult(int cod, int r, Intent d) {
        super.onActivityResult(cod, r, d);
        if (cod != 9 || r != RESULT_OK || d == null || aoEscolher == null) return;
        List<Uri> l = new ArrayList<>(); ClipData c = d.getClipData();
        if (c != null) for (int i = 0; i < c.getItemCount(); i++) l.add(c.getItemAt(i).getUri()); else if (d.getData() != null) l.add(d.getData());
        if (!l.isEmpty()) aoEscolher.aceitar(l);
    }
}

package br.lancador.app;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Casa única das ações que o Lançador faz pelo Shizuku, o poder do modo de depuração do Android (uid shell, 2000),
 * sem root. Cada método só funciona com o Shizuku pronto ({@link Privilegio#pronto()}) e precisa rodar FORA da
 * thread principal (o {@link Privilegio#rodar} trava enquanto o comando corre). Quem chama já cuida da thread.
 *
 * Nada aqui esconde, finge ou burla: são as mesmas coisas que o modo de depuração faz pelo computador. O que mexe
 * em OUTROS apps (desinstalar, desativar, forçar parada) é sempre com a pessoa mandando, nunca escondido. As
 * permissões que o próprio Lançador pede estão em {@link PermissoesActivity}; aqui ficam as do sistema e dos apps.
 *
 * Caminhos (2.8):
 *  1. Instalar/atualizar app sem o pedido do Android — {@link #instalar}.
 *  2. Desinstalar sem tela + desativar bloatware — {@link #desinstalar}, {@link #desativar}, {@link #reativar}.
 *  3. Fechar app travado — {@link #forcarParar}.
 *  4. Virar lançador padrão sem tela — {@link #lancadorPadrao}.
 *  5. Manter um app (ex.: o Atendente) vivo — {@link #manterVivo}.
 *  6. Pôr uma voz como voz do sistema e trocar o teclado — {@link #vozDoSistema}, {@link #teclado}.
 *  7. Abrir notificações/ajustes rápidos e teclas do sistema — {@link #abrirNotificacoes}, {@link #abrirAjustesRapidos}, {@link #tecla}.
 *  9. Relatório de erro para o desenvolvedor — {@link #log}.
 *  (b) Ler a tela e tocar sem serviço de acessibilidade — {@link #lerTela}, {@link #tocar}, {@link #tocarEmTexto}.
 */
final class Comandos {

    private Comandos() {}

    static boolean pronto() { return Privilegio.pronto(); }

    /** Roda um comando e devolve a saída; se o Shizuku não está pronto, devolve uma saída de erro clara. */
    static Privilegio.Saida rodar(String comando) {
        if (!Privilegio.pronto()) return new Privilegio.Saida(-1, "O Shizuku não está pronto.");
        return Privilegio.rodar(comando);
    }

    private static String pkg(Context c) { return c.getPackageName(); }

    // ---------------------------------------------------------------- 1. Instalar

    /**
     * Instala ou atualiza um APK sem o pedido do Android. O caminho precisa ser legível pelo shell (uid 2000):
     * a pasta de arquivos externa do app ({@code getExternalFilesDir}) serve, /data/local/tmp também.
     * O {@code -g} já concede as permissões de execução. Devolve a saída (ok() = instalou).
     */
    static Privilegio.Saida instalar(String caminhoApk) {
        return rodar("pm install -r -g " + aspas(caminhoApk));
    }

    // ---------------------------------------------------------------- 2. Desinstalar / desativar

    /** Desinstala um app sem a tela de confirmação. Sempre com a pessoa mandando. */
    static Privilegio.Saida desinstalar(String pacote) {
        return rodar("pm uninstall --user 0 " + pacote);
    }

    /** Desativa um app do sistema (bloatware) sem desinstalar: some e para de rodar; dá para reativar depois. */
    static Privilegio.Saida desativar(String pacote) {
        return rodar("pm disable-user --user 0 " + pacote);
    }

    /** Reativa um app que foi desativado. */
    static Privilegio.Saida reativar(String pacote) {
        return rodar("pm enable --user 0 " + pacote);
    }

    // ---------------------------------------------------------------- 3. Forçar parada

    /** Fecha de vez um app travado. */
    static Privilegio.Saida forcarParar(String pacote) {
        return rodar("am force-stop " + pacote);
    }

    // ---------------------------------------------------------------- 4. Lançador padrão

    /**
     * Põe o Lançador como tela inicial do celular sem abrir os ajustes. {@code comp} é o componente da MainActivity
     * (pacote/classe). Em alguns celulares o fabricante não deixa; aí a saída não vem ok e a pessoa escolhe na tela.
     */
    static Privilegio.Saida lancadorPadrao(Context c, String comp) {
        return rodar("cmd package set-home-activity " + comp);
    }

    // ---------------------------------------------------------------- 5. Manter vivo

    /**
     * Tira um app das restrições de bateria para ele não ser morto em segundo plano (ex.: o Atendente, que precisa
     * ficar ouvindo o WhatsApp). Põe na lista branca do deviceidle e libera o trabalho em segundo plano.
     */
    static Privilegio.Saida manterVivo(String pacote) {
        Privilegio.Saida a = rodar("dumpsys deviceidle whitelist +" + pacote);
        rodar("appops set " + pacote + " RUN_ANY_IN_BACKGROUND allow");
        rodar("cmd appops set " + pacote + " RUN_IN_BACKGROUND allow");
        return a;
    }

    /** Tira o app da lista de "manter vivo". */
    static Privilegio.Saida soltarVivo(String pacote) {
        return rodar("dumpsys deviceidle whitelist -" + pacote);
    }

    // ---------------------------------------------------------------- 6. Voz do sistema e teclado

    /** Põe um mecanismo de voz (ex.: {@code br.orfeu.app}) como a voz padrão do Android, que o TalkBack usa. */
    static Privilegio.Saida vozDoSistema(String pacote) {
        return rodar("settings put secure tts_default_synth " + pacote);
    }

    /** Liga e escolhe um teclado (IME), no formato pacote/.Servico. */
    static Privilegio.Saida teclado(String ime) {
        Privilegio.Saida a = rodar("ime enable " + ime);
        if (!a.ok()) return a;
        return rodar("ime set " + ime);
    }

    // ---------------------------------------------------------------- 7. Painéis e teclas

    /** Abre a central de notificações (puxa a barra de cima). */
    static Privilegio.Saida abrirNotificacoes() {
        return rodar("cmd statusbar expand-notifications");
    }

    /** Abre os ajustes rápidos (o painel de atalhos). */
    static Privilegio.Saida abrirAjustesRapidos() {
        return rodar("cmd statusbar expand-settings");
    }

    /** Fecha os painéis abertos. */
    static Privilegio.Saida fecharPaineis() {
        return rodar("cmd statusbar collapse");
    }

    /** Manda uma tecla do sistema. Ex.: {@code KEYCODE_BACK}, {@code KEYCODE_HOME}, {@code KEYCODE_APP_SWITCH}, 4 (voltar). */
    static Privilegio.Saida tecla(String keycode) {
        return rodar("input keyevent " + keycode);
    }

    // ---------------------------------------------------------------- 9. Relatório de erro

    /** As últimas linhas do log do sistema a partir de aviso, para a pessoa mandar ao desenvolvedor. */
    static String log() {
        Privilegio.Saida s = rodar("logcat -d -v time -t 600 *:W");
        return s.ok() ? s.texto : ("Não deu para ler o log: " + s.texto);
    }

    /** Só o log do próprio Lançador (pelo PID), mais enxuto. */
    static String logDoLancador(Context c) {
        Privilegio.Saida s = rodar("logcat -d -v time -t 2000 | grep -F " + aspas(pkg(c)));
        return s.ok() ? s.texto : ("Não deu para ler o log: " + s.texto);
    }

    // ---------------------------------------------------------------- (b) Ler a tela e tocar sem serviço

    /** Um item lido da tela pelo Shizuku: o texto e o retângulo onde fica. */
    static final class Item {
        final String texto; final boolean clicavel;
        final int cx, cy; // centro, para tocar
        Item(String texto, boolean clicavel, int cx, int cy) { this.texto = texto; this.clicavel = clicavel; this.cx = cx; this.cy = cy; }
    }

    private static final Pattern NO = Pattern.compile("<node[^>]*>");
    private static final Pattern TEXTO = Pattern.compile("text=\"([^\"]*)\"");
    private static final Pattern DESC = Pattern.compile("content-desc=\"([^\"]*)\"");
    private static final Pattern CLIC = Pattern.compile("clickable=\"true\"");
    private static final Pattern LIMITES = Pattern.compile("bounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"");

    /**
     * Lê o que está na tela agora, sem serviço de acessibilidade, pelo {@code uiautomator dump}. É uma foto do
     * momento (lenta, não é evento), serve para o modo só-Shizuku e para quando o Ajudante está pausado (ex.: num
     * banco). Devolve os itens com texto, na ordem da tela.
     */
    static List<Item> lerTela() {
        List<Item> itens = new ArrayList<>();
        Privilegio.Saida s = rodar(
                "uiautomator dump /data/local/tmp/lancador-tela.xml >/dev/null 2>&1; cat /data/local/tmp/lancador-tela.xml 2>/dev/null");
        if (!s.ok() || s.texto == null) return itens;
        Matcher m = NO.matcher(s.texto);
        while (m.find()) {
            String no = m.group();
            String t = achar(TEXTO, no);
            if (t == null || t.trim().isEmpty()) t = achar(DESC, no);
            if (t == null || t.trim().isEmpty()) continue;
            Matcher lb = LIMITES.matcher(no);
            int cx = -1, cy = -1;
            if (lb.find()) {
                int x1 = Integer.parseInt(lb.group(1)), y1 = Integer.parseInt(lb.group(2));
                int x2 = Integer.parseInt(lb.group(3)), y2 = Integer.parseInt(lb.group(4));
                cx = (x1 + x2) / 2; cy = (y1 + y2) / 2;
            }
            itens.add(new Item(descodar(t.trim()), CLIC.matcher(no).find(), cx, cy));
        }
        return itens;
    }

    /** O texto da tela, uma linha por item, para ler em voz alta ou mostrar. */
    static String textoDaTela() {
        List<Item> itens = lerTela();
        if (itens.isEmpty()) return "Não deu para ler a tela pelo Shizuku.";
        StringBuilder b = new StringBuilder();
        for (Item it : itens) { if (b.length() > 0) b.append('\n'); b.append(it.texto); }
        return b.toString();
    }

    /** Toca num ponto da tela. */
    static Privilegio.Saida tocar(int x, int y) {
        return rodar("input tap " + x + " " + y);
    }

    /** Desliza de um ponto a outro (ex.: rolar a tela). */
    static Privilegio.Saida deslizar(int x1, int y1, int x2, int y2, int ms) {
        return rodar("input swipe " + x1 + " " + y1 + " " + x2 + " " + y2 + " " + ms);
    }

    /** Acha o primeiro item da tela cujo texto contém o trecho e toca nele. Devolve false se não achou. */
    static boolean tocarEmTexto(String trecho) {
        String alvo = trecho == null ? "" : trecho.trim().toLowerCase();
        if (alvo.isEmpty()) return false;
        for (Item it : lerTela()) {
            if (it.cx >= 0 && it.texto.toLowerCase().contains(alvo)) { tocar(it.cx, it.cy); return true; }
        }
        return false;
    }

    // ---------------------------------------------------------------- utilidades

    private static String achar(Pattern p, String onde) {
        Matcher m = p.matcher(onde);
        return m.find() ? m.group(1) : null;
    }

    /** Desfaz as entidades XML do dump (&amp;, &lt;, &gt;, &quot;, &apos;). */
    private static String descodar(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'");
    }

    /** Põe aspas simples num caminho para o shell, escapando aspas simples de dentro. */
    private static String aspas(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }
}

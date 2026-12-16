package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lançador Acessível: telas com apps e pastas, todas organizáveis só com o TalkBack.
 * Cada item tem ações do TalkBack (deslizar para cima ou para baixo, ou o menu de ações): mover uma casa, uma linha,
 * para o começo ou o fim, para outra tela, para uma pasta; "Mover" pega o item, e aí qualquer outro item ganha
 * "Soltar antes deste", "Soltar depois deste" e "Juntar numa pasta". Tocar duas vezes e segurar abre o mesmo menu.
 * Para quem enxerga: segurar e arrastar (soltar no meio de um item junta numa pasta; nas bordas, antes ou depois;
 * parado sobre "Tela anterior" ou "Próxima tela", troca de tela). Deslizar para os lados troca de tela.
 */
public class MainActivity extends Activity {
    // ações do TalkBack (números próprios, fora dos do Android)
    private static final int A_MOVER = 0x7e000001, A_CASA_ANTES = 0x7e000002, A_CASA_DEPOIS = 0x7e000003,
            A_LINHA_CIMA = 0x7e000004, A_LINHA_BAIXO = 0x7e000005, A_COMECO = 0x7e000006, A_FIM = 0x7e000007,
            A_OUTRA_TELA = 0x7e000008, A_POR_PASTA = 0x7e000009, A_TIRAR_PASTA = 0x7e00000a, A_ABRIR_PASTA = 0x7e00000b,
            A_RENOMEAR = 0x7e00000c, A_DESFAZER_PASTA = 0x7e00000d, A_INFO = 0x7e00000e, A_DESINSTALAR = 0x7e00000f,
            A_TIRAR_TELA = 0x7e000010, A_SOLTAR_ANTES = 0x7e000011, A_SOLTAR_DEPOIS = 0x7e000012, A_JUNTAR = 0x7e000013,
            A_CANCELAR = 0x7e000014, A_POR_NESTA_TELA = 0x7e000015, A_IR_ATE = 0x7e000016, A_ABRIR = 0x7e000017,
            A_TELA_PROXIMA = 0x7e000018, A_TELA_ANTERIOR = 0x7e000019, A_SOLTAR_FIM = 0x7e00001a,
            A_DOCA = 0x7e00001b, A_DOCA_TROCAR = 0x7e00001c, A_DOCA_ESQ = 0x7e00001d, A_DOCA_DIR = 0x7e00001e, A_DOCA_TIRAR = 0x7e00001f,
            A_ATALHOS = 0x7e000020, A_NOTIFS = 0x7e000021, A_ATALHO = 0x7e000100, // A_ATALHO + k: atalho k do app (1.3)
            A_ICONE_IA = 0x7e000022, A_TROCAR = 0x7e000023, A_FIXAR = 0x7e000024, A_SOLTAR_FIXO = 0x7e000025, A_SOLTAR_AQUI = 0x7e000026,
            A_TITULO = 0x7e000200; // A_TITULO + k: ação k do título (1.4)

    /** 1.4: Configurações ou Organizar mudaram os dados ou a aparência; ao voltar, o Lançador relê. */
    static boolean recarregar = false;
    private boolean trabalhoVisto = true;
    /** 1.4: versão nova achada (para Configurações, Atualizações). */
    static String versaoNova = null;

    private Dados d;
    private Apps apps;
    private final Handler h = new Handler(Looper.getMainLooper());

    private int telaAtual = 0;
    private Dados.Item pastaAberta = null;
    private boolean gavetaAberta = false;
    private String filtro = "";

    /** Item pego para mover. Se veio de Todos os apps e ainda não está em nenhum lugar, novo = true. */
    private Dados.Item pegado = null;
    /** 2.29: modo Editar esta tela: a grade mostra linha e coluna e a casa vazia do fim, e tocar num item pega. */
    private boolean editando = false;
    private boolean pegadoNovo = false;
    private boolean arrastando = false;

    private Raiz raiz;
    private TextView titulo, aviso;
    private LinearLayout barraMover, conteudo, barraBaixo;
    private ScrollView rolagem;
    private EditText busca;
    private final Map<Dados.Item, View> vistas = new HashMap<>();
    private Dados.Item focarDepois = null;
    private String compFocarDepois = null;
    private TextView pontos;
    private LinearLayout cartao;
    // 1.3: relógio, widgets de texto, barra de atalhos (Procurar, Central, O que chegou, Arquivos), fundo escurecido
    private android.widget.TextClock hora, dataTopo;
    private LinearLayout coluna, caixaWidgets, barraAtalhos;
    private TextView wBateria, wTempo, wAgenda, wResumo;
    private LinearLayout linhaResumo;
    private static final int A_ATUALIZAR_RESUMO = 0x7f0b7001;
    // 2.6: várias docas
    private static final int A_DOCA_PROX = 0x7e0001a1, A_DOCA_ANT = 0x7e0001a2, A_DOCAS = 0x7e0001a3;
    // 2.8: ações de app pelo Shizuku
    private static final int A_FORCAR = 0x7e0001b1, A_DESATIVAR = 0x7e0001b2;
    private static final int A_COLOCAR = 0x7e0001c1, A_ONDE = 0x7e0001c2, A_MAIS = 0x7e0001c3;
    /** 2.2: confere o resumo do que chegou a cada minuto, com a tela inicial aberta (só atualiza se passou o intervalo escolhido). */
    private final Runnable tiqueResumo = new Runnable() { @Override public void run() { if (naFrente) { resumoSozinho(); h.postDelayed(this, 60000); } } };
    private Button botaoChegou;

    // Todos os apps (1.1): 0 normal; 1 marcar vários para inserir numa tela; 2 escolher o app de um lugar da doca
    private int modoGaveta = 0, lugarDoca = 0;
    private final java.util.LinkedHashSet<String> marcados = new java.util.LinkedHashSet<>();
    private Button botaoInserir;
    // doca: 5 apps fixos, iguais em todas as telas
    private LinearLayout doca;
    private android.widget.HorizontalScrollView docaRolagem; // 2.4: com mais de 6 lugares, a doca rola de lado
    private final View[] vistasDoca = new View[Dados.LUGARES_DOCA];
    private int focarDoca = -1;

    // atualização automática (1.1)
    private Atualizar atualizar;
    private android.content.SharedPreferences aj;
    private org.json.JSONObject nova = null;
    private boolean baixada = false, baixandoAt = false, tentouInstalar = false, falarAt = false;
    private Object ouvinteShizuku; // 2.15: avisa quando o Shizuku conecta, para reaplicar o papel de assistente

    // pedidos a outros apps (galeria, câmera, voz)
    private static final int P_FOTO_DESCREVER = 11, P_FOTO_LER = 12, P_CAMERA = 13, P_VOZ = 14, P_PAPEL = 15, P_AUDIO = 16, P_BACKUP_SALVAR = 17, P_BACKUP_ABRIR = 18, P_PAPEL_BLOQUEIO = 19, P_PERM_WIDGETS = 20;

    // ---------------------------------------------------------------- Início

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = Dados.ler(this);
        apps = new Apps(this);
        trabalhoVisto = Apps.mostrarTrabalho(this);
        apps.aoMudar(() -> { sincronizar(); limparIcones(); desenhar(); });
        if (b != null) telaAtual = b.getInt("tela", 0);
        aj = getSharedPreferences("ajustes", MODE_PRIVATE);
        atualizar = new Atualizar(this);
        Atualizar.ouvinte = ouvinteAt;
        montar();
        sincronizar();
        aquecerIcones();
        desenhar();
        String fim = atualizar.acabouDeAtualizar();
        if (!fim.isEmpty()) {
            try {
                org.json.JSONObject f = new org.json.JSONObject(fim);
                h.postDelayed(() -> falar("O Lançador foi atualizado para a versão " + f.optString("versao") + "." + (f.optString("novidades").isEmpty() ? "" : " Novidades: " + f.optString("novidades"))), 1500);
            } catch (Exception e) { /* nada */ }
        }
        if (!aj.getBoolean("perguntouEsvaziar", false)) h.postDelayed(this::perguntarEsvaziar, fim.isEmpty() ? 900 : 6000);
        if (aj.getBoolean("restaurou", false)) { aj.edit().remove("restaurou").apply(); h.postDelayed(() -> falar("Cópia restaurada: telas, doca e ajustes."), 900); }
        IntentFilter fd = new IntentFilter(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(ouvirDesbloqueio, fd, Context.RECEIVER_EXPORTED); else registerReceiver(ouvirDesbloqueio, fd);
        // 2.15: no boot, a tela inicial abre antes do Shizuku subir; quando ele conectar, reaplica o papel de assistente
        // se a pessoa o tinha escolhido (reboot/atualização do HyperOS costumam derrubá-lo).
        ouvinteShizuku = Privilegio.ouvir(() -> new Thread(() -> Assistente.manter(this)).start());
        if (getIntent() != null && getIntent().hasExtra("fazer")) { Intent i = getIntent(); h.postDelayed(() -> fazerPedido(i), 300); }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(ouvirDesbloqueio); } catch (Exception e) { /* nada */ }
        Privilegio.pararDeOuvir(ouvinteShizuku);
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tela", telaAtual);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Visual.aplicarBarras(this);
        Atualizar.ouvinte = ouvinteAt;
        // 1.3, bateria: só recarrega e redesenha tudo se algo mudou (app instalado ou removido, ou 6 horas passaram,
        // para o ponto de "novo" sumir). Instalar e remover já chegam pelo LauncherApps; aqui, só os números.
        long agora = System.currentTimeMillis();
        naFrente = true;
        // 1.8: uma vez por versão de permissões, a tela que pede tudo (depois da pergunta de esvaziar as telas)
        if (aj.getBoolean("perguntouEsvaziar", false)) h.postDelayed(() -> { if (naFrente) PermissoesActivity.talvezAbrir(this); }, 2500);
        // 2.8: com o Shizuku pronto, libera sozinho as permissões que faltam, sem abrir telas (uma vez por abertura)
        PermissoesActivity.autoLiberar(this);
        // 2.15: se o papel de assistente se perdeu (reboot/atualização) e a pessoa o tinha escolhido, reaplica pelo Shizuku
        if (Privilegio.pronto() && Assistente.quis(this) && !Assistente.escolhido(this)) new Thread(() -> Assistente.manter(this)).start();
        if (recarregar) {
            // Configurações ou Organizar mudaram algo: relê os dados (o desfazer continua valendo) e a aparência
            recarregar = false;
            if (Apps.mostrarTrabalho(this) != trabalhoVisto) { trabalhoVisto = Apps.mostrarTrabalho(this); apps.carregar(); } // 2.7
            Dados novo = Dados.ler(this);
            novo.herdar(d);
            d = novo;
            sincronizar();
            aplicarVisual(true);
        } else if (precisaRecarregar || agora - ultimaCarga > 6L * 3600 * 1000) {
            precisaRecarregar = false;
            ultimaCarga = agora;
            apps.carregar();
            limparIcones();
            sincronizar();
            desenhar();
        } else atualizarContagens();
        conferirPapel();
        procurarSeFaz();
        Avisos.aoMudar = this::atualizarContagens;
        atualizarWidgets();
        h.removeCallbacks(tiqueResumo);
        h.postDelayed(tiqueResumo, 60000);
        ligarSacudir();
        if (desbloqueou) { desbloqueou = false; resumoAoDesbloquear(); }
        h.postDelayed(descreverIconesSozinho, 4000);
        IntentFilter fb = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(ouvirBateria, fb, Context.RECEIVER_EXPORTED); else registerReceiver(ouvirBateria, fb);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(talvezInstalar);
        h.removeCallbacks(tiqueResumo);
        naFrente = false;
        desligarSacudir();
        h.removeCallbacks(descreverIconesSozinho);
        pararIcones = true;
        if (Avisos.aoMudar != null) Avisos.aoMudar = null;
        try { unregisterReceiver(ouvirBateria); } catch (Exception e) { /* nada */ }
    }

    private long ultimaCarga = System.currentTimeMillis();
    private boolean precisaRecarregar = false;

    private final android.content.BroadcastReceiver ouvirBateria = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (wBateria != null && wBateria.getVisibility() == View.VISIBLE) wBateria.setText(Widgets.bateria(c, false)); }
    };

    /** Apps removidos saem; apps novos entram na última tela só se a pessoa ligou isso. Na primeira vez, uma tela vazia. */
    private boolean sincronizar() {
        boolean mudou = false;
        if (d.vazio()) {
            // desde a 1.1 as telas começam vazias: a pessoa monta do seu jeito, por Todos os apps
            d.telas.add(new Dados.Tela());
            for (Apps.App a : apps.todos()) d.conhecidos.add(a.comp);
            aj.edit().putBoolean("perguntouEsvaziar", true).apply();
            mudou = true;
        } else {
            for (Apps.App a : apps.todos()) {
                if (d.conhecidos.contains(a.comp)) continue;
                d.conhecidos.add(a.comp);
                mudou = true;
                if (d.novosNaTela && d.achar(a.comp) == null) d.telas.get(d.telas.size() - 1).itens.add(Dados.Item.app(a.comp));
            }
            // só limpa depois de a lista de apps estar carregada (nunca apaga tudo por uma lista vazia)
            if (!apps.todos().isEmpty() && d.limpar(apps.comps())) mudou = true;
            if (!apps.todos().isEmpty() && d.conhecidos.retainAll(apps.comps())) mudou = true;
        }
        if (d.telas.isEmpty()) { d.telas.add(new Dados.Tela()); mudou = true; }
        if (telaAtual >= d.telas.size()) telaAtual = d.telas.size() - 1;
        if (pastaAberta != null && d.telaDe(pastaAberta) < 0) pastaAberta = null;
        if (pegado != null && !pegadoNovo && d.listaDe(pegado) == null) pegado = null;
        if (mudou) d.salvar();
        return mudou;
    }

    // ---------------------------------------------------------------- Montar a tela (feita em código)

    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }

    private void montar() {
        raiz = new Raiz(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        coluna = col;
        raiz.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.VERTICAL);
        topo.setBackground(degrade(0xCC0B0F1C, 0x000B0F1C, true));
        topo.setPadding(dp(20), dp(14), dp(20), dp(10));
        // relógio e data (o leitor de tela lê a hora e a data juntas)
        hora = new android.widget.TextClock(this);
        hora.setFormat24Hour("HH:mm");
        hora.setFormat12Hour("h:mm");
        hora.setTextColor(Color.WHITE);
        hora.setTextSize(TypedValue.COMPLEX_UNIT_SP, 54);
        hora.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        hora.setShadowLayer(12, 0, 3, 0xAA000000);
        hora.setLetterSpacing(-0.02f);
        hora.setIncludeFontPadding(false);
        android.widget.TextClock data = new android.widget.TextClock(this);
        dataTopo = data;
        data.setFormat24Hour("EEEE, d 'de' MMMM");
        data.setFormat12Hour("EEEE, d 'de' MMMM");
        data.setTextColor(0xFFE6E9F2);
        data.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        data.setLetterSpacing(0.03f);
        data.setShadowLayer(6, 0, 1, 0x99000000);
        topo.addView(hora);
        topo.addView(data);
        // widgets de texto (1.3): bateria, tempo, agenda; cada um é lido pelo leitor de tela
        caixaWidgets = new LinearLayout(this);
        caixaWidgets.setOrientation(LinearLayout.VERTICAL);
        wBateria = textoWidget(() -> startActivity(new Intent(this, CentralActivity.class)));
        wTempo = textoWidget(this::verTempo);
        wAgenda = textoWidget(this::abrirAgenda);
        montarWidgetResumo();
        grupo(caixaWidgets, "Widgets");
        topo.addView(caixaWidgets);
        // barra de atalhos (1.3): Procurar, Central de controle, O que chegou, Arquivos
        barraAtalhos = new LinearLayout(this);
        barraAtalhos.setOrientation(LinearLayout.HORIZONTAL);
        barraAtalhos.setPadding(0, dp(8), 0, 0);
        naBarra(barraAtalhos, botaoAtalho("⌕", "Procurar", "Procurar apps, contatos, arquivos e ajustes", () -> startActivity(new Intent(this, BuscaActivity.class))));
        naBarra(barraAtalhos, botaoAtalho("◎", "Central", "Central de controle: Wi-Fi, Bluetooth, lanterna, brilho, volume", () -> startActivity(new Intent(this, CentralActivity.class))));
        botaoChegou = botaoAtalho("✉", "Chegou", "O que chegou: notificações", () -> startActivity(new Intent(this, ChegouActivity.class)));
        naBarra(barraAtalhos, botaoChegou);
        naBarra(barraAtalhos, botaoAtalho("▤", "Arquivos", "Arquivos e conectar ao computador", () -> startActivity(new Intent(this, ArquivosActivity.class))));
        grupo(barraAtalhos, "Atalhos");
        topo.addView(barraAtalhos);
        LinearLayout linhaTitulo = new LinearLayout(this);
        linhaTitulo.setOrientation(LinearLayout.HORIZONTAL);
        linhaTitulo.setGravity(Gravity.CENTER_VERTICAL);
        linhaTitulo.setPadding(0, dp(10), 0, 0);
        titulo = new TextView(this);
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titulo.setShadowLayer(6, 0, 1, 0x99000000);
        titulo.setTypeface(titulo.getTypeface(), android.graphics.Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        titulo.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                // 2.4: ao voltar para o Lançador, o TalkBack começa pelo título da tela (Android 14+)
                if (Build.VERSION.SDK_INT >= 34) info.setRequestInitialAccessibilityFocus(true);
                if (pegado != null && !gavetaAberta) info.addAction(new AccessibilityAction(A_SOLTAR_FIM, pastaAberta != null ? "Soltar no fim desta pasta" : "Soltar no fim desta tela"));
                if (pegado != null && !gavetaAberta && Build.VERSION.SDK_INT >= 34) info.addAction(new AccessibilityAction(AccessibilityAction.ACTION_DRAG_DROP.getId(), "soltar no fim"));
                if (pegado != null) info.addAction(new AccessibilityAction(A_CANCELAR, "Cancelar o movimento"));
                List<Object[]> at = acoesDoTitulo();
                for (int k = 0; k < at.size(); k++) info.addAction(new AccessibilityAction(A_TITULO + k, (String) at.get(k)[0]));
            }
            @Override public boolean performAccessibilityAction(View v, int acao, Bundle a) {
                if (acao == A_SOLTAR_FIM || (Build.VERSION.SDK_INT >= 34 && acao == AccessibilityAction.ACTION_DRAG_DROP.getId())) { soltarNoFim(); return true; }
                int k = acao - A_TITULO;
                if (k >= 0 && k < 200) { List<Object[]> at = acoesDoTitulo(); if (k < at.size()) { ((Runnable) at.get(k)[1]).run(); return true; } }
                if (acao == A_CANCELAR) { cancelarMovimento(); return true; }
                return super.performAccessibilityAction(v, acao, a);
            }
        });
        // tocar no título mostra as mesmas ações numa lista (para quem não usa o menu de ações do TalkBack)
        titulo.setOnClickListener(v -> opcoesTela());
        linhaTitulo.addView(titulo, new LinearLayout.LayoutParams(0, -2, 1f));
        pontos = new TextView(this);
        pontos.setTextColor(0xFFFFC43D);
        pontos.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pontos.setLetterSpacing(0.25f);
        pontos.setPadding(dp(10), dp(3), dp(10), dp(3));
        pontos.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // o título já diz qual tela
        linhaTitulo.addView(pontos);
        topo.addView(linhaTitulo);
        aviso = new TextView(this);
        aviso.setTextColor(Color.WHITE);
        aviso.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        aviso.setPadding(dp(12), dp(8), dp(12), dp(8));
        aviso.setBackground(redondo(0xE01C2440, dp(14)));
        LinearLayout.LayoutParams lpAviso = new LinearLayout.LayoutParams(-1, -2);
        lpAviso.topMargin = dp(8);
        aviso.setLayoutParams(lpAviso);
        aviso.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // o leitor ouve pelo anúncio
        aviso.setVisibility(View.GONE);
        topo.addView(aviso);
        col.addView(topo, new LinearLayout.LayoutParams(-1, -2));

        barraMover = new LinearLayout(this);
        barraMover.setOrientation(LinearLayout.HORIZONTAL);
        barraMover.setBackground(redondo(0xF07A4A00, dp(18)));
        barraMover.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams lpMover = new LinearLayout.LayoutParams(-1, -2);
        lpMover.setMargins(dp(10), dp(4), dp(10), dp(4));
        col.addView(barraMover, lpMover);

        rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        // cartão de vidro com os ícones
        cartao = new LinearLayout(this);
        cartao.setOrientation(LinearLayout.VERTICAL);
        cartao.setPadding(dp(10), dp(6), dp(10), dp(6));
        conteudo = new LinearLayout(this);
        conteudo.setOrientation(LinearLayout.VERTICAL);
        conteudo.setPadding(dp(6), dp(10), dp(6), dp(10));
        conteudo.setBackground(Visual.vidro(Visual.fundoCartao(this), dp(26), dp(1)));
        cartao.addView(conteudo, new LinearLayout.LayoutParams(-1, -2));
        rolagem.addView(cartao, new FrameLayout.LayoutParams(-1, -2));
        col.addView(rolagem, new LinearLayout.LayoutParams(-1, 0, 1f));
        // soltar arrastando na área vazia: vai para o fim
        rolagem.setOnDragListener((v, e) -> {
            if (e.getAction() == DragEvent.ACTION_DROP && pegado != null) { soltarNoFim(); return true; }
            return e.getAction() == DragEvent.ACTION_DRAG_STARTED || e.getAction() == DragEvent.ACTION_DROP;
        });

        // doca: 5 apps fixos, os mesmos em todas as telas
        doca = new LinearLayout(this);
        doca.setOrientation(LinearLayout.HORIZONTAL);
        doca.setPadding(dp(4), dp(4), dp(4), dp(4));
        // 2.4: a doca é uma parte separada da tela; o TalkBack (Android 14+) fala "Doca" ao entrar nela, e cada app só o nome
        doca.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                if (Build.VERSION.SDK_INT >= 34) info.setContainerTitle(d.docas.size() > 1 ? d.nomeDaDoca(d.docaAtual) : "Doca");
            }
        });
        docaRolagem = new android.widget.HorizontalScrollView(this);
        docaRolagem.setHorizontalScrollBarEnabled(false);
        docaRolagem.setFillViewport(true);
        docaRolagem.setBackground(Visual.vidro(Visual.fundoDoca(this, 0xB0141A2C), dp(26), dp(1)));
        docaRolagem.addView(doca, new FrameLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams lpDoca = new LinearLayout.LayoutParams(-1, -2);
        lpDoca.setMargins(dp(10), dp(4), dp(10), 0);
        col.addView(docaRolagem, lpDoca);

        // barra de baixo: uma pílula de vidro
        barraBaixo = new LinearLayout(this);
        barraBaixo.setOrientation(LinearLayout.HORIZONTAL);
        barraBaixo.setBackground(Visual.vidro(Visual.fundoDoca(this, 0xD0141A2C), dp(28), dp(1)));
        barraBaixo.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lpBaixo = new LinearLayout.LayoutParams(-1, -2);
        lpBaixo.setMargins(dp(10), dp(4), dp(10), dp(10));
        col.addView(barraBaixo, lpBaixo);

        setContentView(raiz);
        aplicarVisual(false);
        Visual.aplicarBarras(this);
        // o app vai até as bordas; a área livre fica entre as barras do sistema (transparentes)
        if (Build.VERSION.SDK_INT >= 30) {
            raiz.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                // 2.9: o recorte de cima não empurra a tela toda para baixo da barra de status (isso deixava
                // uma tira de papel acima do degradê escuro do topo, e a borda do degradê virava uma "linha
                // preta" logo abaixo do relógio). Em vez disso o degradê sobe até a borda da tela, atrás da
                // barra de status, e só o texto do relógio desce pelo i.top — assim o escuro começa no topo
                // e desce suave, sem corte. (A barra de status transparente fica sobre o degradê, legível.)
                v.setPadding(i.left, 0, i.right, i.bottom);
                topo.setPadding(dp(20), dp(14) + i.top, dp(20), dp(10));
                return ins;
            });
        }
    }

    private Button botao(String texto, View.OnClickListener ao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{android.R.attr.state_pressed}, redondo(0x66FFFFFF, dp(20)));
        st.addState(new int[]{android.R.attr.state_focused}, contorno(0x33FFFFFF, Visual.corFoco(this), dp(20)));
        st.addState(new int[]{}, Visual.vidro(0x22FFFFFF, dp(20), dp(1)));
        b.setBackground(st);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(52));
        b.setMinimumHeight(dp(52));
        b.setPadding(dp(6), dp(4), dp(6), dp(4));
        b.setOnClickListener(ao);
        return b;
    }

    /** Botão da doca: desenho em cima, nome curto embaixo; o leitor de tela fala o nome completo. */
    private Button botaoDoca(String desenho, String curto, String completo, View.OnClickListener ao) {
        Button b = botao(desenho + "\n" + curto, ao);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setLineSpacing(0, 1.05f);
        b.setContentDescription(completo);
        return b;
    }

    private GradientDrawable redondo(int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(raio);
        return g;
    }
    private GradientDrawable contorno(int cor, int borda, int raio) {
        GradientDrawable g = redondo(cor, raio);
        g.setStroke(dp(2), borda);
        return g;
    }
    private GradientDrawable degrade(int de, int para, boolean vertical) {
        return new GradientDrawable(vertical ? GradientDrawable.Orientation.TOP_BOTTOM : GradientDrawable.Orientation.LEFT_RIGHT, new int[]{de, para});
    }

    private void naBarra(LinearLayout barra, Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        barra.addView(b, lp);
    }

    // ---------------------------------------------------------------- Desenhar

    private int tamIcone() { return dp(new int[]{40, 52, 64}[d.tamanho]); }
    private float tamLetra() { return new float[]{12f, 14f, 16f}[d.tamanho] * Visual.escalaLetra(this); }

    private void desenhar() {
        if (d.arrumarFixos()) d.salvar();
        vistas.clear();
        conteudo.removeAllViews();
        barraBaixo.removeAllViews();
        if (telaAtual >= d.telas.size()) telaAtual = Math.max(0, d.telas.size() - 1);

        if (gavetaAberta) desenharGaveta();
        else if (pastaAberta != null) desenharPasta();
        else desenharTela();
        // 2.4: a pasta aberta é um painel com nome: o TalkBack fala "Pasta Social" ao abrir
        if (Build.VERSION.SDK_INT >= 28) conteudo.setAccessibilityPaneTitle(pastaAberta != null && !gavetaAberta ? "Pasta " + pastaAberta.nome : null);
        desenharDoca();
        desenharBarraMover();
        barraBaixo.setVisibility(barraBaixo.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        focarPendente();
    }

    private void desenharTela() {
        Dados.Tela t = d.telas.get(telaAtual);
        titulo.setText(d.nomeDaTela(telaAtual));
        titulo.setContentDescription((editando ? "Editando. " : "") + d.nomeDaTela(telaAtual) + " de " + d.telas.size() + ", " + quantos(t.itens.size()));
        grade(t.itens, false);
        if (t.itens.isEmpty()) {
            conteudo.addView(textoVazio(pegado != null ? "Tela vazia. Use Soltar aqui, na barra de cima."
                    : "Tela vazia. Para montar: toque em Inserir apps nesta tela, marque os apps na lista e toque em Inserir os marcados."));
            if (pegado == null) {
                Button ins = botao("Inserir apps nesta tela", v -> abrirGaveta(1));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(dp(12), 0, dp(12), dp(12));
                conteudo.addView(ins, lp);
            }
        }
        // 1.4: sem botões fixos (o padrão), a barra de baixo some: gestos e as ações do título fazem tudo.
        // Quem enxerga e arrasta um ícone ainda ganha Anterior e Próxima, para trocar de tela arrastando.
        if (Visual.botoesFixos(this) || arrastando) {
            Button ant = botaoDoca("◀", "Anterior", telaAtual > 0 ? "Tela anterior" : "O que chegou", v -> deslizarPara(telaAtual - 1));
            Button prox = botaoDoca("▶", "Próxima", telaAtual < d.telas.size() - 1 ? "Próxima tela" : Persona.nome(this), v -> deslizarPara(telaAtual + 1));
            trocaAoArrastar(ant, -1);
            trocaAoArrastar(prox, +1);
            naBarra(barraBaixo, ant);
            if (!arrastando) {
                naBarra(barraBaixo, botaoDoca("▦", "Apps", "Todos os apps", v -> abrirGaveta(0)));
                naBarra(barraBaixo, botaoDoca("✦", Persona.nome(this), Persona.nome(this) + ": conversar, ver, ouvir e organizar", v -> abrirFuncoesIA()));
                naBarra(barraBaixo, botaoDoca("⚙", "Ajustes", "Configurações", v -> startActivity(new Intent(this, ConfigActivity.class))));
            }
            naBarra(barraBaixo, prox);
        }
        StringBuilder pt = new StringBuilder();
        for (int k = 0; k < d.telas.size() && d.telas.size() > 1; k++) pt.append(k == telaAtual ? "●" : "○");
        pontos.setText(pt.toString());
        pontos.setBackground(pt.length() > 0 ? redondo(0x55000000, dp(12)) : null);
        botaoDeAtualizar();
    }

    private void desenharPasta() {
        Dados.Item p = pastaAberta;
        int tl = d.telaDe(p);
        titulo.setText("Pasta " + p.nome);
        pontos.setText("");
        titulo.setContentDescription("Pasta " + p.nome + ", " + quantos(p.apps.size()) + ", na " + d.nomeDaTela(tl).toLowerCase(Locale.ROOT));
        grade(p.apps, true);
        if (p.apps.isEmpty()) conteudo.addView(textoVazio("Pasta vazia."));
        Button fechar = botao("Fechar a pasta", v -> fecharPasta());
        // arrastando para fora da pasta: parar sobre Fechar leva o item para a tela
        fechar.setOnDragListener((v, e) -> {
            if (e.getAction() == DragEvent.ACTION_DRAG_ENTERED) { h.postDelayed(fecharArrastando, 600); v.setAlpha(0.6f); }
            else if (e.getAction() == DragEvent.ACTION_DRAG_EXITED || e.getAction() == DragEvent.ACTION_DRAG_ENDED) { h.removeCallbacks(fecharArrastando); v.setAlpha(1f); }
            return true;
        });
        naBarra(barraBaixo, fechar);
        naBarra(barraBaixo, botao("Opções da pasta", v -> opcoesPasta()));
    }
    private final Runnable fecharArrastando = () -> { if (arrastando) fecharPasta(); };

    private void desenharGaveta() {
        titulo.setText("Todos os apps");
        pontos.setText("");
        List<Apps.App> lista = new ArrayList<>();
        String f = semAcento(filtro);
        for (Apps.App a : apps.todos()) if (f.isEmpty() || semAcento(a.nome).contains(f)) lista.add(a);
        titulo.setContentDescription(tituloDaGaveta() + ", " + lista.size() + " apps" + (f.isEmpty() ? "" : " com " + filtro));
        titulo.setText(tituloDaGaveta());
        if (busca == null) {
            busca = new EditText(this);
            busca.setHint("Procurar app");
            busca.setSingleLine(true);
            busca.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            busca.setTextColor(Color.WHITE);
            busca.setHintTextColor(0xFFC8CCD8);
            busca.setBackground(contorno(0x33FFFFFF, 0x55FFFFFF, dp(24)));
            busca.setPadding(dp(18), 0, dp(18), 0);
            busca.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            busca.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(Editable s) {
                    filtro = s.toString().trim();
                    h.removeCallbacks(refiltrar);
                    h.postDelayed(refiltrar, 250);
                }
            });
        }
        if (busca.getParent() != null) ((ViewGroup) busca.getParent()).removeView(busca);
        conteudo.addView(busca, new LinearLayout.LayoutParams(-1, dp(56)));
        for (Apps.App a : lista) conteudo.addView(linhaDaGaveta(a));
        if (lista.isEmpty()) conteudo.addView(textoVazio("Nenhum app com esse nome."));
        botaoInserir = null;
        if (modoGaveta == 1) {
            botaoInserir = botao("", v -> escolherOndeInserir());
            textoDoInserir();
            naBarra(barraBaixo, botaoInserir);
            naBarra(barraBaixo, botao("Cancelar", v -> { marcados.clear(); modoGaveta = 0; falar("Nada inserido."); desenhar(); focarTitulo(); }));
        } else if (modoGaveta == 2) {
            naBarra(barraBaixo, botao("Cancelar", v -> fecharGaveta()));
        } else {
            naBarra(barraBaixo, botao("Voltar às telas", v -> fecharGaveta()));
            naBarra(barraBaixo, botao("Marcar vários para inserir", v -> {
                modoGaveta = 1; marcados.clear(); desenhar();
                falar("Toque nos apps para marcar, na ordem em que quer que fiquem. Depois, Inserir os marcados, embaixo.");
            }));
        }
    }

    private String tituloDaGaveta() {
        if (modoGaveta == 1) return "Marque os apps para inserir";
        if (modoGaveta == 2) return "Escolha o app do lugar " + (lugarDoca + 1) + " da doca";
        return "Todos os apps";
    }

    private void textoDoInserir() {
        if (botaoInserir == null) return;
        int n = marcados.size();
        botaoInserir.setText(n == 0 ? "Inserir os marcados (nenhum)" : "Inserir " + (n == 1 ? "1 marcado" : n + " marcados"));
        botaoInserir.setEnabled(n > 0);
        botaoInserir.setAlpha(n > 0 ? 1f : 0.5f);
    }
    private final Runnable refiltrar = () -> {
        if (!gavetaAberta) return;
        // tira só as linhas (a busca fica com o foco e o teclado)
        while (conteudo.getChildCount() > 1) conteudo.removeViewAt(1);
        List<Apps.App> lista = new ArrayList<>();
        String f = semAcento(filtro);
        for (Apps.App a : apps.todos()) if (f.isEmpty() || semAcento(a.nome).contains(f)) lista.add(a);
        for (Apps.App a : lista) conteudo.addView(linhaDaGaveta(a));
        if (lista.isEmpty()) conteudo.addView(textoVazio("Nenhum app com esse nome."));
        titulo.setContentDescription(tituloDaGaveta() + ", " + lista.size() + " apps");
        if (!filtro.isEmpty()) falar(lista.size() == 1 ? "Um app: " + lista.get(0).nome : lista.size() + " apps");
    };

    private static String semAcento(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private String quantos(int n) { return n == 0 ? "vazia" : n == 1 ? "1 item" : n + " itens"; }

    private TextView textoVazio(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(4, 0, 1, Color.BLACK);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        v.setPadding(dp(12), dp(24), dp(12), dp(24));
        return v;
    }

    private void desenharBarraMover() {
        barraMover.removeAllViews();
        if (pegado == null && editando && !gavetaAberta && pastaAberta == null) {
            barraMover.setVisibility(View.VISIBLE);
            LinearLayout c2 = new LinearLayout(this);
            c2.setOrientation(LinearLayout.VERTICAL);
            TextView t2 = new TextView(this);
            t2.setText("Editando esta tela. Toque num item para pegar.");
            t2.setTextColor(Color.WHITE);
            t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            t2.setPadding(dp(6), dp(4), dp(6), dp(4));
            c2.addView(t2);
            LinearLayout b2 = new LinearLayout(this);
            naBarra(b2, botao("Pronto", v -> sairEdicao()));
            c2.addView(b2);
            barraMover.addView(c2, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        if (pegado == null) { barraMover.setVisibility(View.GONE); return; }
        barraMover.setVisibility(View.VISIBLE);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("Movendo " + nomeDe(pegado) + ". Escolha onde soltar.");
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setPadding(dp(6), dp(4), dp(6), dp(4));
        col.addView(t);
        LinearLayout bs = new LinearLayout(this);
        if (!gavetaAberta) naBarra(bs, botao(pastaAberta != null ? "Soltar aqui, no fim da pasta" : "Soltar aqui, no fim desta tela", v -> soltarNoFim()));
        naBarra(bs, botao("Cancelar", v -> cancelarMovimento()));
        col.addView(bs);
        barraMover.addView(col, new LinearLayout.LayoutParams(-1, -2));
    }

    // ---------------------------------------------------------------- Grade de itens

    private void grade(List<Dados.Item> lista, boolean naPasta) {
        int cols = d.colunas;
        LinearLayout linha = null;
        boolean casaVazia = !naPasta && casas();
        int total = lista.size() + (casaVazia ? 1 : 0);
        for (int k = 0; k < total; k++) {
            if (k % cols == 0) {
                linha = new LinearLayout(this);
                linha.setOrientation(LinearLayout.HORIZONTAL);
                conteudo.addView(linha, new LinearLayout.LayoutParams(-1, -2));
            }
            View v = k < lista.size() ? vistaDoItem(lista.get(k), lista, k, naPasta) : vistaVazia(lista, k);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(2), dp(4), dp(2), dp(4));
            linha.addView(v, lp);
        }
        // completa a última linha com espaços, para os itens não esticarem
        if (linha != null) for (int k = total % cols; k != 0 && k < cols; k++) linha.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    /** 2.29: as casas só aparecem enquanto se edita ou se move um item, na tela (não em pasta nem em Todos os apps). */
    private boolean casas() { return (pegado != null || editando) && !gavetaAberta && pastaAberta == null; }

    private String linhaColuna(int pos) { return "linha " + (pos / d.colunas + 1) + ", coluna " + (pos % d.colunas + 1); }

    /** A casa vazia do fim da tela, só na edição. Com um item pego, solta nela (no fim). */
    private View vistaVazia(List<Dados.Item> lista, int pos) {
        TextView v = new TextView(this);
        v.setGravity(Gravity.CENTER);
        v.setTextColor(Color.WHITE);
        v.setText("+");
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        v.setMinHeight(tamIcone() + dp(24));
        v.setFocusable(true);
        v.setClickable(true);
        v.setContentDescription("Casa vazia, " + linhaColuna(pos) + ", fim da tela");
        GradientDrawable fundo = new GradientDrawable();
        fundo.setCornerRadius(dp(14));
        fundo.setStroke(dp(2), 0xAAFFFFFF);
        v.setBackground(fundo);
        v.setOnClickListener(x -> { if (pegado != null) soltarNoFim(); else falar("Casa vazia, " + linhaColuna(pos) + ". Pegue um item para soltar aqui."); });
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                if (pegado != null) {
                    info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, "soltar aqui, no fim da tela"));
                    info.addAction(new AccessibilityAction(A_CANCELAR, "Cancelar o movimento"));
                }
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                if (acao == A_CANCELAR) { cancelarMovimento(); return true; }
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        return v;
    }

    private String nomeDe(Dados.Item i) { return i.ePasta() ? "pasta " + i.nome : apps.nome(i.comp); }

    private String descricao(Dados.Item it, List<Dados.Item> lista, int pos) {
        StringBuilder s = new StringBuilder();
        boolean naGrade = casas() && d.colunas > 0 && lista == d.telas.get(telaAtual).itens;
        if (naGrade) s.append("Linha ").append(pos / d.colunas + 1).append(", coluna ").append(pos % d.colunas + 1).append(": ");
        if (it == pegado) s.append("Movendo: ");
        if (it.ePasta()) {
            // 2.3: o padrão é só o nome da pasta ("Social, pasta"); quantos apps e os primeiros só se a pessoa escolher
            int fala = Visual.prefs(this).getInt("pastaFala", 0);
            s.append(it.nome).append(", pasta");
            if (fala >= 1) s.append(", ").append(it.apps.size() == 1 ? "1 app" : it.apps.size() + " apps");
            int n = fala >= 2 ? Math.min(3, it.apps.size()) : 0;
            if (n > 0) {
                s.append(": ");
                for (int k = 0; k < n; k++) s.append(k > 0 ? ", " : "").append(apps.nome(it.apps.get(k).comp));
                if (it.apps.size() > n) s.append(" e mais");
            }
            int nn = 0;
            for (Dados.Item x : it.apps) nn += notificacoes(x.comp);
            if (nn > 0) s.append(". ").append(textoNotificacoes(nn));
        } else {
            s.append(apps.nome(it.comp)).append(eNovo(it.comp) ? ", novo" : "");
            int nn = notificacoes(it.comp);
            if (nn > 0) s.append(", ").append(textoNotificacoes(nn));
            if (ModoIA.marcado(this, ModoIA.ICONES)) { String di = ModoIA.descricaoDoIcone(this, it.comp); if (!di.isEmpty()) s.append(". ").append(di); }
        }
        if (it.fixo >= 0) s.append(", fixo");
        // 2.4: a posição ("3 de 20") só se a pessoa ligar, ou enquanto move um item (aí ajuda a escolher onde soltar)
        if (naGrade) return s.toString(); // 2.29: na edição a posição já é linha e coluna, no começo
        if (pegado != null || Visual.prefs(this).getBoolean("posicaoFala", false)) s.append(". ").append(pos + 1).append(" de ").append(lista.size());
        // 2.4: linha e coluna na grade, se a pessoa ligar (ajuda a achar o app pelo lugar, tocando a tela)
        if (Visual.prefs(this).getBoolean("linhaColuna", false) && d.colunas > 0)
            s.append(", linha ").append(pos / d.colunas + 1).append(", coluna ").append(pos % d.colunas + 1);
        return s.toString();
    }

    private View vistaDoItem(Dados.Item it, List<Dados.Item> lista, int pos, boolean naPasta) {
        TextView v = new TextView(this);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(5, 0, 1, Color.BLACK);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, tamLetra());
        v.setMaxLines(2);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setPadding(dp(2), dp(8), dp(2), dp(8));
        v.setMinHeight(dp(48));
        if (d.mostrarNomes) v.setText(it.ePasta() ? it.nome : apps.nome(it.comp));
        Drawable ic = it.ePasta() ? iconeDaPasta(it) : apps.app(it.comp) != null ? iconeDe(apps.app(it.comp), tamIcone(), true) : null;
        if (ic != null) {
            ic.setBounds(0, 0, tamIcone(), tamIcone());
            v.setCompoundDrawables(null, ic, null, null);
            v.setCompoundDrawablePadding(dp(4));
        }
        v.setFocusable(true);
        v.setClickable(true);
        v.setContentDescription(descricao(it, lista, pos));
        GradientDrawable fundo = new GradientDrawable();
        fundo.setCornerRadius(dp(14));
        fundo.setColor(it == pegado ? 0x66FFC43D : Color.TRANSPARENT);
        if (it == pegado) fundo.setStroke(dp(2), 0xFFFFC43D);
        v.setBackground(fundo);
        v.setOnFocusChangeListener((x, f) -> { if (it != pegado) { fundo.setStroke(f ? dp(2) : 0, Visual.corFoco(this)); x.invalidate(); } });
        v.setOnClickListener(x -> tocou(it, lista, naPasta, x));
        v.setOnLongClickListener(x -> {
            if (leitorLigado()) { menuDoItem(it, lista, naPasta); return true; }
            if (it.fixo >= 0 && !naPasta) { falar(nomeDe(it) + " está fixo. Solte a fixação para mover."); return true; }
            comecarArraste(it, x);
            return true;
        });
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                int p = lista.indexOf(it);
                if (p >= 0) info.setContentDescription(descricao(it, lista, p));
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,
                        pegado != null && pegado != it ? (naPasta ? "escolher onde soltar" : "soltar aqui") : it == pegado ? "cancelar o movimento" : editando && !naPasta && it.fixo < 0 ? "pegar para mover" : it.ePasta() ? "abrir a pasta" : "abrir"));
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                for (Object[] a : acoes(it, lista, naPasta)) info.addAction(new AccessibilityAction((Integer) a[0], (String) a[1]));
                // 2.7: o arrastar e soltar do próprio Android 14 (o TalkBack mostra Arrastar e Soltar no menu de ações)
                if (Build.VERSION.SDK_INT >= 34) {
                    if (pegado == null) info.addAction(new AccessibilityAction(AccessibilityAction.ACTION_DRAG_START.getId(), "arrastar"));
                    else if (pegado == it) info.addAction(new AccessibilityAction(AccessibilityAction.ACTION_DRAG_CANCEL.getId(), "cancelar o arrasto"));
                    else info.addAction(new AccessibilityAction(AccessibilityAction.ACTION_DRAG_DROP.getId(),
                            it.ePasta() && !pegado.ePasta() ? "soltar dentro desta pasta" : "soltar antes deste"));
                }
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                if (Build.VERSION.SDK_INT >= 34) {
                    if (acao == AccessibilityAction.ACTION_DRAG_START.getId()) { if (pegado == null) { if (it.fixo >= 0 && !naPasta) falar(nomeDe(it) + " está fixo. Solte a fixação para mover."); else pegar(it, false); } return true; }
                    if (acao == AccessibilityAction.ACTION_DRAG_CANCEL.getId()) { cancelarMovimento(); return true; }
                    if (acao == AccessibilityAction.ACTION_DRAG_DROP.getId()) {
                        if (pegado == null || pegado == it) { cancelarMovimento(); return true; }
                        if (it.fixo >= 0 && !naPasta) { falar("Esta casa está fixa."); return true; }
                        if (it.ePasta() && !pegado.ePasta()) juntar(it, lista); else soltar(lista, lista.indexOf(it));
                        return true;
                    }
                }
                if (fazer(acao, it, lista, naPasta)) return true;
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        // arrastar (quem enxerga): soltar no meio junta, nas bordas fica antes ou depois
        v.setOnDragListener((x, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED: return true;
                case DragEvent.ACTION_DRAG_ENTERED: if (it != pegado) { fundo.setColor(0x55FFFFFF); x.invalidate(); } return true;
                case DragEvent.ACTION_DRAG_EXITED: case DragEvent.ACTION_DRAG_ENDED: fundo.setColor(it == pegado ? 0x66FFC43D : Color.TRANSPARENT); x.invalidate(); return true;
                case DragEvent.ACTION_DROP:
                    if (pegado == null || it == pegado) { cancelarMovimento(); return true; }
                    if (it.fixo >= 0 && !naPasta) { falar("Esta casa está fixa."); return true; }
                    float f = e.getX() / Math.max(1, x.getWidth());
                    if (f < 0.3f) soltar(lista, lista.indexOf(it));
                    else if (f > 0.7f) soltar(lista, lista.indexOf(it) + 1);
                    else juntar(it, lista); // dentro de uma pasta, juntar vira soltar depois
                    return true;
            }
            return true;
        });
        vistas.put(it, v);
        return v;
    }

    /** Ações do item, na ordem em que aparecem para o TalkBack e no menu. Cada uma: {id, texto}. */
    private List<Object[]> acoes(Dados.Item it, List<Dados.Item> lista, boolean naPasta) {
        List<Object[]> r = new ArrayList<>();
        int pos = lista.indexOf(it), n = lista.size(), cols = d.colunas;
        if (pegado != null && pegado != it) {
            if (it.fixo >= 0 && !naPasta) { r.add(new Object[]{A_CANCELAR, "Cancelar o movimento"}); return r; } // casa fixa
            if (!naPasta) r.add(new Object[]{A_SOLTAR_AQUI, "Soltar aqui, nesta casa"});
            if (!naPasta && podeTrocar(lista)) r.add(new Object[]{A_TROCAR, "Trocar de lugar com este"});
            r.add(new Object[]{A_SOLTAR_ANTES, "Soltar antes deste"});
            r.add(new Object[]{A_SOLTAR_DEPOIS, "Soltar depois deste"});
            if (it.ePasta()) r.add(new Object[]{A_JUNTAR, "Inserir dentro desta pasta"});
            else if (!naPasta) r.add(new Object[]{A_JUNTAR, pegado.ePasta() ? "Inserir este app dentro da pasta movida" : "Juntar com este numa pasta nova"});
            if (it.ePasta()) r.add(new Object[]{A_ABRIR_PASTA, "Abrir a pasta para escolher o lugar"});
            r.add(new Object[]{A_CANCELAR, "Cancelar o movimento"});
            return r;
        }
        if (it == pegado) { r.add(new Object[]{A_CANCELAR, "Cancelar o movimento"}); return r; }
        r.add(new Object[]{A_MOVER, "Mover: pegar e escolher onde soltar"});
        if (pos > 0) r.add(new Object[]{A_CASA_ANTES, "Mover uma casa para trás"});
        if (pos < n - 1) r.add(new Object[]{A_CASA_DEPOIS, "Mover uma casa para a frente"});
        if (pos - cols >= 0) r.add(new Object[]{A_LINHA_CIMA, "Mover uma linha para cima"});
        if (pos + cols < n) r.add(new Object[]{A_LINHA_BAIXO, "Mover uma linha para baixo"});
        if (pos > 0) r.add(new Object[]{A_COMECO, naPasta ? "Mover para o começo da pasta" : "Mover para o começo da tela"});
        if (pos < n - 1) r.add(new Object[]{A_FIM, naPasta ? "Mover para o fim da pasta" : "Mover para o fim da tela"});
        if (!naPasta) r.add(new Object[]{A_OUTRA_TELA, "Mover para outra tela"});
        if (!it.ePasta()) {
            // atalhos do app (1.3): os 4 primeiros direto como ações; todos em "Atalhos do app"
            List<android.content.pm.ShortcutInfo> at = apps.atalhos(it.comp);
            for (int k = 0; k < Math.min(4, at.size()); k++) r.add(new Object[]{A_ATALHO + k, "Atalho: " + Apps.nomeDoAtalho(at.get(k))});
            if (at.size() > 4) r.add(new Object[]{A_ATALHOS, "Todos os atalhos do app (" + at.size() + ")"});
            if (notificacoes(it.comp) > 0) r.add(new Object[]{A_NOTIFS, "Ver as notificações do app"});
        }
        if (it.ePasta()) {
            r.add(new Object[]{A_RENOMEAR, "Renomear a pasta"});
            r.add(new Object[]{A_DESFAZER_PASTA, "Desfazer a pasta"});
        } else {
            if (naPasta) r.add(new Object[]{A_TIRAR_PASTA, "Tirar da pasta"});
            r.add(new Object[]{A_POR_PASTA, naPasta ? "Mover para outra pasta" : "Inserir numa pasta"});
            if (d.lugarNaDoca(it.comp) < 0) r.add(new Object[]{A_DOCA, "Inserir na doca"});
            r.add(new Object[]{A_TIRAR_TELA, "Tirar da tela (continua em Todos os apps)"});
            r.add(new Object[]{A_ICONE_IA, ModoIA.descricaoDoIcone(this, it.comp).isEmpty() ? "Descrever o ícone com a IA" : "Ouvir a descrição do ícone"});
            r.add(new Object[]{A_INFO, "Informações do app"});
            if (Comandos.pronto()) {
                r.add(new Object[]{A_FORCAR, "Forçar parada (fechar de vez)"});
                r.add(new Object[]{A_DESATIVAR, "Desativar sem desinstalar"});
            }
            r.add(new Object[]{A_DESINSTALAR, "Desinstalar"});
        }
        // 2.29: fixar o item numa casa da tela; um item fixo não é movido por nada, até soltar a fixação
        if (!naPasta) {
            if (it.fixo >= 0) {
                r.removeIf(a -> eMovimento((Integer) a[0]));
                r.add(0, new Object[]{A_SOLTAR_FIXO, "Soltar a fixação (hoje fixo na " + linhaColuna(it.fixo) + ")"});
            } else r.add(Math.min(1, r.size()), new Object[]{A_FIXAR, "Fixar neste lugar (" + linhaColuna(pos) + ")"});
        }
        return r;
    }

    private static boolean eMovimento(int a) {
        return a == A_MOVER || a == A_CASA_ANTES || a == A_CASA_DEPOIS || a == A_LINHA_CIMA || a == A_LINHA_BAIXO
                || a == A_COMECO || a == A_FIM || a == A_OUTRA_TELA || a == A_POR_PASTA;
    }

    /** Trocar de lugar: só entre itens de telas (nunca de pasta), e o item pego não pode ser novo (vindo de Todos os apps). */
    private boolean podeTrocar(List<Dados.Item> destino) {
        if (pegado == null || pegadoNovo || pastaDaLista(destino) != null) return false;
        List<Dados.Item> origem = d.listaDe(pegado);
        return origem != null && pastaDaLista(origem) == null;
    }

    /** Toque (duplo toque no TalkBack): abre; segurando um item, pergunta onde soltar. */
    private void tocou(Dados.Item it, List<Dados.Item> lista, boolean naPasta, View v) {
        if (pegado != null) {
            if (it == pegado) { cancelarMovimento(); return; }
            if (!naPasta) {
                // 2.29: tocar numa casa solta o item pego ali; as outras opções ficam nas ações do item
                if (it.fixo >= 0) { falar("Esta casa está fixa: " + nomeDe(it) + ". Escolha outra."); return; }
                soltarNaCasa(it, lista);
                return;
            }
            menuDoItem(it, lista, naPasta);
            return;
        }
        if (editando && !naPasta) {
            if (it.fixo >= 0) menuDoItem(it, lista, naPasta); else pegar(it, false);
            return;
        }
        if (it.ePasta()) { abrirPasta(it); return; }
        Rect r = new Rect();
        v.getGlobalVisibleRect(r);
        if (!abrirApp(it.comp, r)) falar("Não consegui abrir " + apps.nome(it.comp) + ".");
    }

    private void menuDoItem(Dados.Item it, List<Dados.Item> lista, boolean naPasta) {
        List<Object[]> as = new ArrayList<>();
        if (pegado == null) as.add(new Object[]{A_ABRIR, it.ePasta() ? "Abrir a pasta" : "Abrir"});
        as.addAll(acoes(it, lista, naPasta));
        String[] nomes = new String[as.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = (String) as.get(k)[1];
        new AlertDialog.Builder(this)
                .setTitle(pegado != null && pegado != it ? "Soltar " + nomeDe(pegado) + " perto de " + nomeDe(it) : nomeDe(it))
                .setItems(nomes, (dlg, k) -> {
                    int id = (Integer) as.get(k)[0];
                    if (id == A_ABRIR) tocou(it, lista, naPasta, vistas.containsKey(it) ? vistas.get(it) : raiz);
                    else fazer(id, it, lista, naPasta);
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private boolean fazer(int acao, Dados.Item it, List<Dados.Item> lista, boolean naPasta) {
        int pos = lista.indexOf(it);
        if (it.fixo >= 0 && !naPasta && eMovimento(acao)) { falar(nomeDe(it) + " está fixo. Escolha Soltar a fixação para mover."); return true; }
        switch (acao) {
            case A_FIXAR: fixar(it, lista); return true;
            case A_SOLTAR_FIXO: soltarFixacao(it); return true;
            case A_TROCAR: trocar(it, lista); return true;
            case A_SOLTAR_AQUI: soltarNaCasa(it, lista); return true;
            case A_MOVER: pegar(it, false); return true;
            case A_CANCELAR: cancelarMovimento(); return true;
            case A_CASA_ANTES: mexer(it, lista, pos - 1); return true;
            case A_CASA_DEPOIS: mexer(it, lista, pos + 1); return true;
            case A_LINHA_CIMA: mexer(it, lista, pos - d.colunas); return true;
            case A_LINHA_BAIXO: mexer(it, lista, pos + d.colunas); return true;
            case A_COMECO: mexer(it, lista, 0); return true;
            case A_FIM: mexer(it, lista, lista.size() - 1); return true;
            case A_OUTRA_TELA: escolherTela(it); return true;
            case A_POR_PASTA: escolherPasta(it); return true;
            case A_TIRAR_PASTA: tirarDaPasta(it); return true;
            case A_ABRIR_PASTA: abrirPasta(it); return true;
            case A_RENOMEAR: renomearPasta(it); return true;
            case A_DESFAZER_PASTA: desfazerPasta(it); return true;
            case A_INFO: apps.informacoes(it.comp); return true;
            case A_ICONE_IA: descreverUmIcone(it.comp); return true;
            case A_DESINSTALAR: desinstalarApp(it.comp); return true;
            case A_FORCAR: forcarPararApp(it.comp); return true;
            case A_DESATIVAR: desativarApp(it.comp); return true;
            case A_TIRAR_TELA: tirarDaTela(it, lista); return true;
            case A_DOCA: inserirNaDoca(it.comp); focarDepois = it; desenhar(); return true;
            case A_SOLTAR_ANTES: soltar(lista, lista.indexOf(it)); return true;
            case A_SOLTAR_DEPOIS: soltar(lista, lista.indexOf(it) + 1); return true;
            case A_JUNTAR: juntar(it, lista); return true;
            case A_ATALHOS: menuAtalhos(it.comp); return true;
            case A_NOTIFS: startActivity(new Intent(this, ChegouActivity.class).putExtra("pacote", apps.app(it.comp) == null ? "" : apps.app(it.comp).cn.getPackageName())); return true;
        }
        if (acao >= A_ATALHO && acao < A_ATALHO + 4 && !it.ePasta()) {
            List<android.content.pm.ShortcutInfo> at = apps.atalhos(it.comp);
            int k = acao - A_ATALHO;
            if (k < at.size() && !apps.abrirAtalho(at.get(k))) falar("Não consegui abrir o atalho.");
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- Mudanças

    /** Muda de lugar dentro da mesma lista. */
    private void mexer(Dados.Item it, List<Dados.Item> lista, int novo) {
        int pos = lista.indexOf(it);
        novo = Math.max(0, Math.min(lista.size() - 1, novo));
        if (pos < 0 || novo == pos) return;
        d.lembrar();
        lista.remove(pos);
        lista.add(novo, it);
        d.salvar();
        vibrar();
        focarDepois = it;
        desenhar();
    }

    /** 2.29: o item pego fica na casa deste item (o que estava ali e os seguintes andam uma casa). */
    private void soltarNaCasa(Dados.Item alvo, List<Dados.Item> lista) {
        if (pegado == null || alvo.fixo >= 0) return;
        int idx = lista.indexOf(alvo);
        List<Dados.Item> origem = pegadoNovo ? null : d.listaDe(pegado);
        int antes = origem == lista ? lista.indexOf(pegado) : -1;
        soltar(lista, antes >= 0 && antes < idx ? idx + 1 : idx); // na mesma lista, para a frente, o item ocupa a casa do alvo
    }

    /** 2.29: o item pego e o alvo trocam de casa; ninguém mais se mexe. */
    private void trocar(Dados.Item alvo, List<Dados.Item> lista) {
        if (!podeTrocar(lista) || alvo.fixo >= 0 || alvo == pegado) return;
        Dados.Item it = pegado;
        List<Dados.Item> origem = d.listaDe(it);
        if (alvo.ePasta() && pastaDaLista(origem) != null) return;
        int a = origem.indexOf(it), b = lista.indexOf(alvo);
        d.lembrar();
        origem.set(a, alvo);
        lista.set(b, it);
        pegado = null;
        pegadoNovo = false;
        d.salvar();
        vibrar();
        int tb = d.telaDe(alvo);
        falar("Trocou. " + nomeDe(it) + " foi para a " + linhaColuna(lista.indexOf(it)) + ", " + d.nomeDaTela(d.telaDe(it)).toLowerCase(Locale.ROOT)
                + "; " + nomeDe(alvo) + " foi para a " + linhaColuna(origem.indexOf(alvo)) + (tb != d.telaDe(it) ? ", " + d.nomeDaTela(tb).toLowerCase(Locale.ROOT) : "") + ".");
        focarDepois = it;
        desenhar();
    }

    private void fixar(Dados.Item it, List<Dados.Item> lista) {
        int pos = lista.indexOf(it);
        if (pos < 0 || pastaDaLista(lista) != null) return;
        d.lembrar();
        it.fixo = pos;
        d.salvar();
        vibrar();
        falar("Fixou " + nomeDe(it) + " na " + linhaColuna(pos) + ". Os outros itens se ajeitam em volta.");
        focarDepois = it;
        desenhar();
    }

    private void soltarFixacao(Dados.Item it) {
        d.lembrar();
        it.fixo = -1;
        d.salvar();
        vibrar();
        falar(nomeDe(it) + " não está mais fixo.");
        focarDepois = it;
        desenhar();
    }

    private void entrarEdicao() {
        editando = true;
        falar("Editando esta tela. Cada item diz a linha e a coluna. Toque num item para pegar e toque na casa onde soltar. Pronto, nas ações do título, sai da edição.");
        desenhar();
    }

    private void sairEdicao() {
        editando = false;
        pegado = null;
        pegadoNovo = false;
        falar("Pronto. A tela voltou ao normal.");
        desenhar();
    }

    private void pegar(Dados.Item it, boolean novo) {
        pegado = it;
        pegadoNovo = novo;
        vibrar();
        falar("Pegou " + nomeDe(it) + ". Vá até um item e escolha Soltar antes ou depois, ou Juntar numa pasta. Pode trocar de tela e abrir pastas. Para soltar no fim, use a barra de cima.");
        focarDepois = gavetaAberta ? null : it;
        if (gavetaAberta) { gavetaAberta = false; esconderTeclado(); }
        desenhar();
    }

    private void cancelarMovimento() {
        if (pegado == null) return;
        Dados.Item era = pegado;
        pegado = null;
        falar("Movimento cancelado.");
        focarDepois = pegadoNovo ? null : era;
        pegadoNovo = false;
        desenhar();
    }

    /** Põe o item pego na lista, na posição (antes de tirar do lugar antigo). */
    private void soltar(List<Dados.Item> destino, int pos) {
        if (pegado == null) return;
        Dados.Item it = pegado;
        if (it.ePasta() && pastaDaLista(destino) != null) { falar("Uma pasta não pode ficar dentro de outra. Para juntar, solte a pasta em cima de um app."); return; }
        d.lembrar();
        List<Dados.Item> origem = pegadoNovo ? null : d.listaDe(it);
        if (origem != null) {
            int antes = origem.indexOf(it);
            origem.remove(it);
            if (origem == destino && antes < pos) pos--;
            apagarPastaSeVazia(origem);
        }
        pos = Math.max(0, Math.min(destino.size(), pos));
        destino.add(pos, it);
        pegado = null;
        pegadoNovo = false;
        it.fixo = -1;
        d.salvar();
        vibrar();
        pos = Math.max(0, destino.indexOf(it)); // com itens fixos, a ordem final pode diferir
        Dados.Item pasta = pastaDaLista(destino);
        falar("Soltou " + nomeDe(it) + (pasta != null ? " na pasta " + pasta.nome : " na " + d.nomeDaTela(d.telaDe(it)).toLowerCase(Locale.ROOT)) + ", " + (pasta == null ? linhaColuna(pos) : (pos + 1) + " de " + destino.size()) + ".");
        focarDepois = it;
        desenhar();
    }

    private void soltarNoFim() {
        if (pegado == null) return;
        if (pastaAberta != null) soltar(pastaAberta.apps, pastaAberta.apps.size());
        else soltar(d.telas.get(telaAtual).itens, d.telas.get(telaAtual).itens.size());
    }

    private Dados.Item pastaDaLista(List<Dados.Item> l) {
        for (Dados.Item p : d.pastas()) if (p.apps == l) return p;
        return null;
    }

    /** Uma pasta que ficou sem apps some. */
    private void apagarPastaSeVazia(List<Dados.Item> lista) {
        Dados.Item p = pastaDaLista(lista);
        if (p == null || !p.apps.isEmpty()) return;
        List<Dados.Item> onde = d.listaDe(p);
        if (onde != null) onde.remove(p);
        if (pastaAberta == p) pastaAberta = null;
    }

    /** Solta o item pego em cima de outro: dentro da pasta, ou os dois numa pasta nova. */
    private void juntar(Dados.Item alvo, List<Dados.Item> lista) {
        if (pegado == null || alvo == pegado) return;
        Dados.Item it = pegado;
        if (alvo.ePasta()) {
            if (it.ePasta()) {
                // pasta em cima de pasta: os apps da pasta movida passam para a outra
                d.lembrar();
                List<Dados.Item> origem = d.listaDe(it);
                if (origem != null) origem.remove(it);
                alvo.apps.addAll(it.apps);
                pegado = null; pegadoNovo = false;
                d.salvar(); vibrar();
                falar("Os apps da pasta " + it.nome + " foram para a pasta " + alvo.nome + ".");
                focarDepois = alvo; desenhar();
                return;
            }
            soltar(alvo.apps, alvo.apps.size());
            return;
        }
        if (pastaDaLista(lista) != null) { soltar(lista, lista.indexOf(alvo) + 1); return; }
        d.lembrar();
        List<Dados.Item> origem = pegadoNovo ? null : d.listaDe(it);
        if (it.ePasta()) {
            // pasta movida em cima de um app: o app entra na pasta, e a pasta fica no lugar do app
            if (origem != null) origem.remove(it);
            int pos = lista.indexOf(alvo);
            lista.set(pos, it);
            it.apps.add(alvo);
            pegado = null; pegadoNovo = false;
            d.salvar(); vibrar();
            falar(apps.nome(alvo.comp) + " entrou na pasta " + it.nome + ".");
            focarDepois = it; desenhar();
            return;
        }
        if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
        Dados.Item p = Dados.Item.pasta(nomeNovoDePasta());
        int pos = lista.indexOf(alvo);
        lista.set(pos, p);
        p.apps.add(alvo);
        p.apps.add(it);
        pegado = null; pegadoNovo = false;
        d.salvar(); vibrar();
        falar("Pasta nova com " + apps.nome(alvo.comp) + " e " + apps.nome(it.comp) + ". Para dar um nome, use a ação Renomear a pasta.");
        focarDepois = p;
        desenhar();
    }

    private String nomeNovoDePasta() {
        int n = 1;
        while (true) {
            String nome = "Pasta " + n;
            boolean existe = false;
            for (Dados.Item p : d.pastas()) if (nome.equals(p.nome)) existe = true;
            if (!existe) return nome;
            n++;
        }
    }

    private void escolherTela(Dados.Item it) {
        List<String> nomes = new ArrayList<>();
        for (int k = 0; k < d.telas.size(); k++) nomes.add(d.nomeDaTela(k) + (k == d.telaDe(it) ? " (está nela)" : ""));
        nomes.add("Uma tela nova, no fim");
        new AlertDialog.Builder(this).setTitle("Mover " + nomeDe(it) + " para")
                .setItems(nomes.toArray(new String[0]), (dlg, k) -> {
                    d.lembrar();
                    if (k == d.telas.size()) d.telas.add(new Dados.Tela());
                    List<Dados.Item> origem = d.listaDe(it);
                    if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                    d.telas.get(k).itens.add(it);
                    d.salvar(); vibrar();
                    falar(nomeDe(it) + " foi para o fim da " + d.nomeDaTela(k).toLowerCase(Locale.ROOT) + ".");
                    desenhar();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void escolherPasta(Dados.Item it) {
        List<Dados.Item> ps = new ArrayList<>();
        Dados.Item atual = d.pastaDe(it);
        for (Dados.Item p : d.pastas()) if (p != atual) ps.add(p);
        List<String> nomes = new ArrayList<>();
        for (Dados.Item p : ps) nomes.add(p.nome + ", na " + d.nomeDaTela(d.telaDe(p)).toLowerCase(Locale.ROOT));
        nomes.add("Uma pasta nova, nesta tela");
        new AlertDialog.Builder(this).setTitle("Inserir " + nomeDe(it) + " na pasta")
                .setItems(nomes.toArray(new String[0]), (dlg, k) -> {
                    if (k < ps.size()) {
                        d.lembrar();
                        List<Dados.Item> origem = gavetaAberta && d.listaDe(it) == null ? null : d.listaDe(it);
                        if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                        ps.get(k).apps.add(it);
                        d.salvar(); vibrar();
                        falar(nomeDe(it) + " foi para a pasta " + ps.get(k).nome + ".");
                        desenhar();
                    } else {
                        pedirTexto("Nome da pasta nova", nomeNovoDePasta(), nome -> {
                            d.lembrar();
                            List<Dados.Item> origem = d.listaDe(it);
                            int pos = origem == null ? -1 : origem.indexOf(it);
                            Dados.Item p = Dados.Item.pasta(nome);
                            List<Dados.Item> tela = d.telas.get(telaAtual).itens;
                            if (origem == tela && pos >= 0) tela.set(pos, p);
                            else {
                                if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                                tela.add(p);
                            }
                            p.apps.add(it);
                            d.salvar(); vibrar();
                            falar("Pasta " + nome + " criada com " + nomeDe(it) + ".");
                            focarDepois = p;
                            desenhar();
                        });
                    }
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void tirarDaPasta(Dados.Item it) {
        Dados.Item p = d.pastaDe(it);
        if (p == null) return;
        int tl = d.telaDe(p);
        d.lembrar();
        p.apps.remove(it);
        List<Dados.Item> tela = d.telas.get(tl).itens;
        tela.add(tela.indexOf(p) + 1, it);
        if (p.apps.isEmpty()) { tela.remove(p); if (pastaAberta == p) pastaAberta = null; }
        d.salvar(); vibrar();
        falar(apps.nome(it.comp) + " saiu da pasta e ficou logo depois dela, na " + d.nomeDaTela(tl).toLowerCase(Locale.ROOT) + ".");
        desenhar();
    }

    private void renomearPasta(Dados.Item p) {
        pedirTexto("Nome da pasta", p.nome, nome -> {
            d.lembrar();
            p.nome = nome;
            d.salvar();
            falar("A pasta agora se chama " + nome + ".");
            focarDepois = p;
            desenhar();
        });
    }

    private void desfazerPasta(Dados.Item p) {
        new AlertDialog.Builder(this).setTitle("Desfazer a pasta " + p.nome + "?")
                .setMessage("Os " + p.apps.size() + " apps dela ficam soltos na tela, no lugar da pasta.")
                .setPositiveButton("Desfazer a pasta", (dlg, k) -> {
                    d.lembrar();
                    List<Dados.Item> tela = d.listaDe(p);
                    if (tela == null) return;
                    int pos = tela.indexOf(p);
                    tela.remove(pos);
                    tela.addAll(pos, p.apps);
                    if (pastaAberta == p) pastaAberta = null;
                    d.salvar(); vibrar();
                    falar("Pasta desfeita. Os apps ficaram no lugar dela.");
                    desenhar();
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void tirarDaTela(Dados.Item it, List<Dados.Item> lista) {
        d.lembrar();
        lista.remove(it);
        apagarPastaSeVazia(lista);
        d.salvar(); vibrar();
        falar(apps.nome(it.comp) + " saiu da tela. Continua em Todos os apps.");
        desenhar();
    }

    // ---------------------------------------------------------------- Telas, pastas e gaveta

    private void irParaTela(int k) {
        if (k < 0 || k >= d.telas.size()) { falar(k < 0 ? "Esta é a primeira tela." : "Esta é a última tela."); return; }
        int lado = k > telaAtual ? 1 : -1;
        telaAtual = k;
        pastaAberta = null;
        desenhar();
        rolagem.scrollTo(0, 0);
        int tipoAn = Visual.animacao(this);
        if (!arrastando && animar() && tipoAn != 0) {
            float longe = tipoAn == 3 ? conteudo.getWidth() * 0.9f : tipoAn == 2 ? 0 : Math.max(dp(60), conteudo.getWidth() * 0.35f);
            conteudo.animate().cancel();
            conteudo.setAlpha(tipoAn == 3 ? 0.6f : 0.15f);
            conteudo.setTranslationX(lado * longe);
            // 1.7: anima numa camada de vídeo e só depois de medir a tela nova (antes, a medida e a animação brigavam)
            long dur = Math.round((tipoAn == 3 ? 300 : 220) * Visual.velocidade(this));
            conteudo.post(() -> conteudo.animate().alpha(1f).translationX(0).setDuration(dur).withLayer()
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start());
        }
        Dados.Tela t = d.telas.get(k);
        falar(d.nomeDaTela(k) + " de " + d.telas.size() + ", " + quantos(t.itens.size()) + (pegado != null ? ". Ainda movendo " + nomeDe(pegado) + "." : ""));
    }

    private void abrirPasta(Dados.Item p) {
        // de onde a pasta cresce: o centro do ícone dela, na posição do cartão
        View icone = vistas.get(p);
        float px = -1, py = -1;
        if (icone != null && icone.isAttachedToWindow()) {
            int[] a = new int[2], b = new int[2];
            icone.getLocationInWindow(a);
            conteudo.getLocationInWindow(b);
            px = a[0] - b[0] + icone.getWidth() / 2f;
            py = a[1] - b[1] + icone.getHeight() / 2f;
        }
        pastaAberta = p;
        int tl = d.telaDe(p);
        if (tl >= 0) telaAtual = tl;
        desenhar();
        rolagem.scrollTo(0, 0);
        if (animar() && !arrastando) {
            if (px >= 0) { conteudo.setPivotX(px); conteudo.setPivotY(Math.max(0, py)); }
            conteudo.setScaleX(0.4f); conteudo.setScaleY(0.4f); conteudo.setAlpha(0f);
            conteudo.post(() -> conteudo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240).withLayer()
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start());
        }
        // 2.4: o painel já fala "Pasta Social"; o foco vai direto para o primeiro app (o título continua acima, com as ações).
        // Movendo um item, ou com a pasta vazia, o foco fica no título, onde estão Soltar no fim e Cancelar.
        if (pegado == null && !p.apps.isEmpty() && Visual.prefs(this).getBoolean("pastaPrimeiro", true)) focarDepois = p.apps.get(0);
        else focarTitulo();
        if (focarDepois != null) focarPendente();
    }

    private void fecharPasta() {
        Dados.Item era = pastaAberta;
        pastaAberta = null;
        focarDepois = era;
        desenhar();
        if (animar() && !arrastando) {
            conteudo.setPivotX(conteudo.getWidth() / 2f); conteudo.setPivotY(conteudo.getHeight() / 2f);
            conteudo.setScaleX(1.06f); conteudo.setScaleY(1.06f); conteudo.setAlpha(0.3f);
            conteudo.post(() -> conteudo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200).withLayer().start());
        }
    }

    /** modo: 0 normal, 1 marcar vários para inserir na tela, 2 escolher o app de um lugar da doca (lugarDoca). */
    private void abrirGaveta(int modo) {
        modoGaveta = modo;
        marcados.clear();
        gavetaAberta = true;
        if (animar()) {
            h.post(() -> {
                conteudo.setTranslationY(dp(48)); conteudo.setAlpha(0f);
                conteudo.animate().translationY(0).alpha(1f).setDuration(240).withLayer()
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
            });
        }
        filtro = "";
        if (busca != null) busca.setText("");
        final long t0 = System.nanoTime();
        desenhar();
        // 2.31: mede o tempo de desenhar a lista (aparece em Configurações, Aparência)
        Visual.prefs(this).edit().putLong("gaveta_ms", (System.nanoTime() - t0) / 1000000L).putInt("gaveta_apps", apps.todos().size()).apply();
        rolagem.scrollTo(0, 0);
        focarTitulo();
    }

    private void fecharGaveta() {
        boolean daDoca = modoGaveta == 2;
        gavetaAberta = false;
        modoGaveta = 0;
        marcados.clear();
        esconderTeclado();
        if (daDoca) focarDoca = lugarDoca;
        desenhar();
        if (!daDoca) focarTitulo();
    }

    /** 2.31: onde o app está, em palavras. Só é montado quando a pessoa pede ("Onde está"). */
    private String lugarDe(Apps.App a) {
        Dados.Item onde = d.achar(a.comp);
        String lugar;
        if (onde == null) lugar = "não está em nenhuma tela";
        else {
            Dados.Item p = d.pastaDe(onde);
            lugar = (p != null ? "na pasta " + p.nome + ", " : "") + "na " + d.nomeDaTela(d.telaDe(onde)).toLowerCase(Locale.ROOT);
        }
        if (d.lugarNaDoca(a.comp) >= 0) lugar += ", e na doca";
        return a.nome + ": " + lugar + ".";
    }

    /** 2.31: linha mínima (só o nome; ícone só se a pessoa ligar em Aparência). Ações e lugar só quando o leitor pede. */
    private View linhaDaGaveta(Apps.App a) {
        TextView v = new TextView(this);
        v.setText(a.nome);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(4, 0, 1, Color.BLACK);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinHeight(dp(56));
        v.setPadding(dp(8), dp(6), dp(8), dp(6));
        if (Visual.gavetaIcones(this)) {
            Drawable ic = iconeDe(a, dp(40), true);
            if (ic != null) { ic.setBounds(0, 0, dp(40), dp(40)); v.setCompoundDrawables(ic, null, null, null); v.setCompoundDrawablePadding(dp(14)); }
        }
        Runnable marcar = () -> {
            boolean mk = marcados.contains(a.comp);
            v.setText((mk ? "✓ " : "") + a.nome);
            v.setBackground(mk ? contorno(0x40FFC43D, 0xFFFFC43D, dp(16)) : null);
            v.setContentDescription(a.nome + (eNovo(a.comp) ? ", novo" : "") + (mk ? ", marcado" : modoGaveta == 1 ? ", não marcado" : ""));
        };
        marcar.run();
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> {
            if (modoGaveta == 1) {
                if (!marcados.remove(a.comp)) marcados.add(a.comp);
                marcar.run();
                textoDoInserir();
                vibrar();
                int n = marcados.size();
                falar((marcados.contains(a.comp) ? "Marcado. " : "Desmarcado. ") + (n == 0 ? "Nenhum marcado." : n == 1 ? "1 marcado." : n + " marcados."));
                return;
            }
            if (modoGaveta == 2) { porNaDoca(a.comp, lugarDoca); return; }
            Rect r = new Rect(); x.getGlobalVisibleRect(r);
            if (!abrirApp(a.comp, r)) falar("Não consegui abrir " + a.nome + ".");
        });
        v.setOnLongClickListener(x -> { menuDoApp(a); return true; });
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,
                        modoGaveta == 1 ? (marcados.contains(a.comp) ? "desmarcar" : "marcar") : modoGaveta == 2 ? "inserir na doca" : "abrir"));
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                if (modoGaveta == 0) {
                    info.addAction(new AccessibilityAction(A_COLOCAR, "Colocar em…"));
                    info.addAction(new AccessibilityAction(A_ONDE, "Onde está"));
                    info.addAction(new AccessibilityAction(A_INFO, "Informações do app"));
                    info.addAction(new AccessibilityAction(A_MAIS, "Mais"));
                }
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                if (modoGaveta == 0 && (acao == A_COLOCAR || acao == A_ONDE || acao == A_INFO || acao == A_MAIS)) { fazerGaveta(a, acao); return true; }
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        v.setTag(a.comp);
        return v;
    }

    /** 2.31: as ações de um app da lista, agrupadas: Colocar em…, Onde está, Informações e Mais. */
    private void menuDoApp(Apps.App a) {
        if (modoGaveta != 0) return;
        final int[] ids = {A_COLOCAR, A_ONDE, A_INFO, A_MAIS};
        new AlertDialog.Builder(this).setTitle(a.nome)
                .setItems(new String[]{"Colocar em…", "Onde está", "Informações do app", "Mais"}, (dlg, k) -> fazerGaveta(a, ids[k]))
                .setNegativeButton("Fechar", null).show();
    }

    private void fazerGaveta(Apps.App a, int id) {
        Dados.Item onde = d.achar(a.comp);
        Dados.Item item = onde != null ? onde : Dados.Item.app(a.comp);
        switch (id) {
            case A_ONDE: falar(lugarDe(a)); break;
            case A_INFO: apps.informacoes(a.comp); break;
            case A_COLOCAR: {
                final String tela = d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT);
                final boolean naDoca = d.lugarNaDoca(a.comp) >= 0;
                List<String> nomes = new ArrayList<>();
                List<Integer> ids = new ArrayList<>();
                nomes.add(onde == null ? "Inserir no fim da " + tela : "Mover para o fim da " + tela); ids.add(A_POR_NESTA_TELA);
                nomes.add("Pegar e escolher o lugar nas telas"); ids.add(A_MOVER);
                nomes.add(onde == null ? "Inserir em outra tela" : "Mover para outra tela"); ids.add(A_OUTRA_TELA);
                nomes.add("Inserir numa pasta"); ids.add(A_POR_PASTA);
                if (!naDoca) { nomes.add("Inserir na doca"); ids.add(A_DOCA); }
                if (onde != null) { nomes.add("Ir até ele nas telas"); ids.add(A_IR_ATE); }
                new AlertDialog.Builder(this).setTitle("Colocar " + a.nome)
                        .setItems(nomes.toArray(new String[0]), (dlg, k) -> fazerGaveta(a, ids.get(k)))
                        .setNegativeButton("Fechar", null).show();
                break;
            }
            case A_MAIS: {
                List<String> nomes = new ArrayList<>();
                List<Integer> ids = new ArrayList<>();
                if (Comandos.pronto()) {
                    nomes.add("Forçar parada (fechar de vez)"); ids.add(A_FORCAR);
                    nomes.add("Desativar sem desinstalar"); ids.add(A_DESATIVAR);
                }
                nomes.add("Desinstalar"); ids.add(A_DESINSTALAR);
                new AlertDialog.Builder(this).setTitle(a.nome)
                        .setItems(nomes.toArray(new String[0]), (dlg, k) -> fazerGaveta(a, ids.get(k)))
                        .setNegativeButton("Fechar", null).show();
                break;
            }
            case A_POR_NESTA_TELA: {
                d.lembrar();
                List<Dados.Item> origem = d.listaDe(item);
                if (origem != null) { origem.remove(item); apagarPastaSeVazia(origem); }
                d.telas.get(telaAtual).itens.add(item);
                d.salvar(); vibrar();
                falar(a.nome + " foi para o fim da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + ".");
                compFocarDepois = a.comp; desenharGavetaDeNovo();
                break;
            }
            case A_MOVER: pegar(item, onde == null); break;
            case A_DOCA: inserirNaDoca(a.comp); compFocarDepois = a.comp; desenharGavetaDeNovo(); break;
            case A_OUTRA_TELA: escolherTela(item); break;
            case A_POR_PASTA: escolherPasta(item); break;
            case A_IR_ATE: {
                gavetaAberta = false; esconderTeclado();
                Dados.Item p = d.pastaDe(item);
                telaAtual = Math.max(0, d.telaDe(item));
                pastaAberta = p;
                focarDepois = item;
                desenhar();
                break;
            }
            case A_DESINSTALAR: desinstalarApp(a.comp); break;
            case A_FORCAR: forcarPararApp(a.comp); break;
            case A_DESATIVAR: desativarApp(a.comp); break;
        }
    }

    private void desenharGavetaDeNovo() {
        if (!gavetaAberta) { desenhar(); return; }
        refiltrar.run();
        focarPendente();
    }

    // ---------------------------------------------------------------- Inserir vários (Todos os apps, modo marcar)

    private void escolherOndeInserir() {
        if (marcados.isEmpty()) { falar("Marque pelo menos um app."); return; }
        List<String> nomes = new ArrayList<>();
        for (int k = 0; k < d.telas.size(); k++) nomes.add("No fim da " + d.nomeDaTela(k).toLowerCase(Locale.ROOT) + ", " + quantos(d.telas.get(k).itens.size()));
        nomes.add("Numa tela nova");
        nomes.add("Numa pasta nova, na " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT));
        int n = marcados.size();
        new AlertDialog.Builder(this).setTitle("Inserir " + (n == 1 ? "1 app" : n + " apps") + " onde?")
                .setItems(nomes.toArray(new String[0]), (x, k) -> {
                    if (k <= d.telas.size()) inserirMarcados(k, null);
                    else pedirTexto("Nome da pasta nova", nomeNovoDePasta(), nome -> inserirMarcados(telaAtual, nome));
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Insere os apps marcados, na ordem em que foram marcados, no fim da tela (ou numa pasta nova nela). Se já estavam em outro lugar, mudam de lugar. */
    private void inserirMarcados(int tela, String nomePasta) {
        d.lembrar();
        if (tela >= d.telas.size()) { tela = d.telas.size(); d.telas.add(new Dados.Tela()); }
        List<Dados.Item> destino = d.telas.get(tela).itens;
        Dados.Item pasta = null;
        if (nomePasta != null) { pasta = Dados.Item.pasta(nomePasta); destino.add(pasta); destino = pasta.apps; }
        int n = 0, mudaram = 0;
        for (String comp : marcados) {
            Dados.Item it = d.achar(comp);
            if (it != null) {
                List<Dados.Item> origem = d.listaDe(it);
                if (origem != null) { origem.remove(it); apagarPastaSeVazia(origem); }
                mudaram++;
            } else it = Dados.Item.app(comp);
            destino.add(it);
            n++;
        }
        marcados.clear();
        modoGaveta = 0;
        gavetaAberta = false;
        esconderTeclado();
        pastaAberta = null;
        telaAtual = d.telaDe(pasta != null ? pasta : destino.get(destino.size() - 1));
        if (telaAtual < 0) telaAtual = Math.min(tela, d.telas.size() - 1);
        d.salvar();
        vibrar();
        focarDepois = pasta != null ? pasta : destino.get(destino.size() - n);
        desenhar();
        falar((n == 1 ? "1 app inserido" : n + " apps inseridos") + (pasta != null ? " na pasta " + pasta.nome + "," : "") + " na " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + "."
                + (mudaram > 0 ? " " + (mudaram == 1 ? "1 deles saiu" : mudaram + " deles saíram") + " de onde estava antes." : ""));
    }

    private void perguntarEsvaziar() {
        if (aj.getBoolean("perguntouEsvaziar", false) || isFinishing()) return;
        aj.edit().putBoolean("perguntouEsvaziar", true).apply();
        boolean temItens = false;
        for (Dados.Tela t : d.telas) if (!t.itens.isEmpty()) temItens = true;
        if (!temItens) return;
        new AlertDialog.Builder(this).setTitle("Montar as telas do seu jeito?")
                .setMessage("Agora as telas começam vazias e você insere só os apps que quiser: em cada tela, Inserir apps nesta tela, marque os apps e toque em Inserir os marcados. "
                        + "Quer esvaziar as telas que a versão anterior preencheu? Os apps continuam em Todos os apps, e dá para voltar com Desfazer a última mudança, nas ações do título da tela.")
                .setPositiveButton("Esvaziar as telas", (x, k) -> esvaziarTelas())
                .setNegativeButton("Manter como está", null).show();
    }

    private void esvaziarTelas() {
        d.lembrar();
        d.telas.clear();
        d.telas.add(new Dados.Tela());
        d.novosNaTela = false;
        telaAtual = 0;
        pastaAberta = null;
        d.salvar();
        desenhar();
        falar("Telas vazias. Toque em Inserir apps nesta tela para montar a primeira.");
        focarTitulo();
    }

    // ---------------------------------------------------------------- Doca: 5 apps fixos

    private void desenharDoca() {
        doca.removeAllViews();
        boolean mostra = !gavetaAberta && pastaAberta == null;
        docaRolagem.setVisibility(mostra ? View.VISIBLE : View.GONE);
        if (!mostra) return;
        // até 6 lugares, a doca ocupa a largura; com mais, cada lugar tem a largura de um sexto e ela rola de lado
        int largura = getResources().getDisplayMetrics().widthPixels - dp(28);
        boolean rola = d.tamDoca > 6;
        for (int k = 0; k < d.tamDoca; k++) {
            final int lugar = k;
            String comp = d.doca[k];
            Apps.App a = comp.isEmpty() ? null : apps.app(comp);
            TextView v = new TextView(this);
            v.setGravity(Gravity.CENTER);
            v.setTextColor(Color.WHITE);
            v.setShadowLayer(4, 0, 1, Color.BLACK);
            v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            v.setMaxLines(1);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            v.setMinHeight(dp(60));
            v.setPadding(dp(2), dp(6), dp(2), dp(4));
            int t = Math.min(tamIcone(), dp(52));
            Drawable ic = a != null ? iconeDe(a, t, true) : null;
            if (ic != null) { ic.setBounds(0, 0, t, t); v.setCompoundDrawables(null, ic, null, null); v.setCompoundDrawablePadding(dp(2)); }
            if (a != null) { if (d.mostrarNomes) v.setText(a.nome); }
            else { v.setText("+"); v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26); v.setTextColor(0xB0FFFFFF); }
            android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
            st.addState(new int[]{android.R.attr.state_pressed}, redondo(0x55FFFFFF, dp(18)));
            st.addState(new int[]{android.R.attr.state_focused}, contorno(0x22FFFFFF, Visual.corFoco(this), dp(18)));
            st.addState(new int[]{}, a == null ? contorno(0x10FFFFFF, 0x40FFFFFF, dp(18)) : redondo(Color.TRANSPARENT, dp(18)));
            v.setBackground(st);
            v.setContentDescription(descDoca(k));
            v.setFocusable(true);
            v.setClickable(true);
            v.setOnClickListener(x -> {
                if (a == null) { escolherParaDoca(lugar); return; }
                Rect r = new Rect(); x.getGlobalVisibleRect(r);
                if (!abrirApp(a.comp, r)) falar("Não consegui abrir " + a.nome + ".");
            });
            v.setOnLongClickListener(x -> { menuDaDoca(lugar); return true; });
            v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(Button.class.getName());
                    info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, a == null ? "inserir um app" : "abrir"));
                    info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                    for (Object[] o : acoesDoca(lugar)) info.addAction(new AccessibilityAction((Integer) o[0], (String) o[1]));
                }
                @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                    for (Object[] o : acoesDoca(lugar)) if ((Integer) o[0] == acao) { fazerDoca(acao, lugar); return true; }
                    return super.performAccessibilityAction(host, acao, args);
                }
            });
            LinearLayout.LayoutParams lp = rola ? new LinearLayout.LayoutParams(largura / 6 - dp(4), -2) : new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            doca.addView(v, lp);
            vistasDoca[k] = v;
        }
        if (focarDoca >= 0) {
            final View alvo = vistasDoca[focarDoca];
            focarDoca = -1;
            h.postDelayed(() -> { alvo.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); pular(alvo); }, 150);
        }
    }

    private String descDoca(int k) {
        String comp = d.doca[k];
        Apps.App a = comp.isEmpty() ? null : apps.app(comp);
        boolean noNome = Visual.prefs(this).getBoolean("docaNoNome", Build.VERSION.SDK_INT < 34);
        String naDoca = d.docas.size() > 1 ? ", na doca " + (d.docaAtual + 1) : ", na doca";
        if (a == null) return "Lugar " + (k + 1) + " vazio" + (noNome ? naDoca : "");
        int nn = notificacoes(a.comp);
        // 2.4: só o nome (o TalkBack avisa "Doca" ao entrar nela); quem preferir, liga o aviso no nome em Configurações
        return a.nome + (eNovo(a.comp) ? ", novo" : "") + (nn > 0 ? ", " + textoNotificacoes(nn) : "") + (noNome ? naDoca + ", " + (k + 1) + " de " + d.tamDoca : "");
    }

    private List<Object[]> acoesDoca(int k) {
        List<Object[]> r = new ArrayList<>();
        boolean cheio = !d.doca[k].isEmpty();
        r.add(new Object[]{A_DOCA_TROCAR, cheio ? "Trocar o app deste lugar" : "Inserir um app neste lugar"});
        if (cheio && k > 0) r.add(new Object[]{A_DOCA_ESQ, "Mover para a esquerda"});
        if (cheio && k < d.tamDoca - 1) r.add(new Object[]{A_DOCA_DIR, "Mover para a direita"});
        if (cheio) {
            List<android.content.pm.ShortcutInfo> at = apps.atalhos(d.doca[k]);
            for (int m = 0; m < Math.min(4, at.size()); m++) r.add(new Object[]{A_ATALHO + m, "Atalho: " + Apps.nomeDoAtalho(at.get(m))});
            if (at.size() > 4) r.add(new Object[]{A_ATALHOS, "Todos os atalhos do app (" + at.size() + ")"});
            r.add(new Object[]{A_DOCA_TIRAR, "Tirar da doca"});
            r.add(new Object[]{A_INFO, "Informações do app"});
        }
        // 2.6: trocar de doca e as opções das docas (adicionar, renomear, apagar)
        if (d.docas.size() > 1) {
            r.add(new Object[]{A_DOCA_PROX, "Próxima doca: " + d.nomeDaDoca((d.docaAtual + 1) % d.docas.size())});
            r.add(new Object[]{A_DOCA_ANT, "Doca anterior: " + d.nomeDaDoca((d.docaAtual + d.docas.size() - 1) % d.docas.size())});
        }
        r.add(new Object[]{A_DOCAS, d.docas.size() > 1 ? "Docas: trocar, adicionar, renomear ou apagar" : "Adicionar outra doca"});
        return r;
    }

    /** 2.6: passa para outra doca; o foco fica no mesmo lugar, e a fala diz o nome e os apps dela. */
    private void irParaDoca(int n, int lugar) {
        d.trocarDoca(n);
        d.salvar();
        vibrar();
        focarDoca = Math.max(0, Math.min(d.tamDoca - 1, lugar));
        desenhar();
        StringBuilder s = new StringBuilder(d.nomeDaDoca(d.docaAtual)).append(" de ").append(d.docas.size()).append(": ");
        int n2 = 0;
        for (int k = 0; k < d.tamDoca; k++) if (!d.doca[k].isEmpty()) s.append(n2++ > 0 ? ", " : "").append(apps.nome(d.doca[k]));
        if (n2 == 0) s.append("vazia");
        falar(s.append(".").toString());
    }

    private void menuDocas(int lugar) {
        List<Object[]> op = new ArrayList<>();
        for (int k = 0; k < d.docas.size(); k++) {
            final int j = k;
            if (k != d.docaAtual) op.add(new Object[]{"Ir para a " + d.nomeDaDoca(k), (Runnable) () -> irParaDoca(j, lugar)});
        }
        op.add(new Object[]{"Adicionar outra doca", (Runnable) () -> pedirTexto("Nome da nova doca (pode deixar vazio)", "", t -> {
            d.lembrar(); d.adicionarDoca(t); d.salvar(); focarDoca = 0; desenhar();
            falar(d.nomeDaDoca(d.docaAtual) + " criada, vazia. Toque num lugar para inserir um app.");
        }, true)});
        op.add(new Object[]{"Renomear esta doca", (Runnable) () -> pedirTexto("Nome da " + d.nomeDaDoca(d.docaAtual), d.nomesDocas.get(d.docaAtual), t -> {
            d.nomesDocas.set(d.docaAtual, t.trim()); d.salvar(); desenhar(); falar("Agora é a " + d.nomeDaDoca(d.docaAtual) + ".");
        }, true)});
        if (d.docas.size() > 1) op.add(new Object[]{"Apagar esta doca", (Runnable) () -> new AlertDialog.Builder(this).setTitle("Apagar a " + d.nomeDaDoca(d.docaAtual) + "?")
                .setMessage("Os apps continuam no celular e nas telas; só esta doca some.")
                .setPositiveButton("Apagar", (x, w) -> { d.lembrar(); d.apagarDoca(d.docaAtual); d.salvar(); focarDoca = 0; desenhar(); falar("Doca apagada. Agora na " + d.nomeDaDoca(d.docaAtual) + "."); })
                .setNegativeButton("Cancelar", null).show()});
        String[] nomes = new String[op.size()];
        for (int m = 0; m < nomes.length; m++) nomes[m] = (String) op.get(m)[0];
        new AlertDialog.Builder(this).setTitle(d.docas.size() > 1 ? "Docas, agora na " + d.nomeDaDoca(d.docaAtual) : "Docas")
                .setItems(nomes, (x, m) -> ((Runnable) op.get(m)[1]).run()).setNegativeButton("Fechar", null).show();
    }

    private void menuDaDoca(int k) {
        List<Object[]> as = acoesDoca(k);
        String[] nomes = new String[as.size()];
        for (int m = 0; m < nomes.length; m++) nomes[m] = (String) as.get(m)[1];
        String c = d.doca[k];
        new AlertDialog.Builder(this).setTitle(c.isEmpty() ? "Lugar " + (k + 1) + " da doca" : apps.nome(c) + ", na doca")
                .setItems(nomes, (x, m) -> fazerDoca((Integer) as.get(m)[0], k))
                .setNegativeButton("Fechar", null).show();
    }

    private void fazerDoca(int acao, int k) {
        String c = d.doca[k];
        switch (acao) {
            case A_DOCA_TROCAR: escolherParaDoca(k); break;
            case A_DOCA_ESQ: case A_DOCA_DIR: {
                int j = k + (acao == A_DOCA_ESQ ? -1 : 1);
                d.lembrar();
                d.doca[k] = d.doca[j];
                d.doca[j] = c;
                d.salvar(); vibrar();
                focarDoca = j;
                desenhar();
                falar(apps.nome(c) + ", lugar " + (j + 1) + " da doca.");
                break;
            }
            case A_DOCA_TIRAR:
                d.lembrar();
                d.doca[k] = "";
                d.salvar(); vibrar();
                focarDoca = k;
                desenhar();
                falar(apps.nome(c) + " saiu da doca.");
                break;
            case A_INFO: apps.informacoes(c); break;
            case A_ATALHOS: menuAtalhos(c); break;
            case A_DOCA_PROX: irParaDoca(d.docaAtual + 1, k); break;
            case A_DOCA_ANT: irParaDoca(d.docaAtual - 1, k); break;
            case A_DOCAS: menuDocas(k); break;
            default:
                if (acao >= A_ATALHO && acao < A_ATALHO + 4) {
                    List<android.content.pm.ShortcutInfo> at = apps.atalhos(c);
                    int m = acao - A_ATALHO;
                    if (m < at.size() && !apps.abrirAtalho(at.get(m))) falar("Não consegui abrir o atalho.");
                }
        }
    }

    private void escolherParaDoca(int k) {
        lugarDoca = k;
        abrirGaveta(2);
    }

    /** Põe o app no lugar k da doca. Se ele já estava em outro lugar da doca, os dois trocam. */
    private void porNaDoca(String comp, int k) {
        d.lembrar();
        int j = d.lugarNaDoca(comp);
        if (j >= 0 && j != k) d.doca[j] = d.doca[k];
        d.doca[k] = comp;
        d.salvar();
        vibrar();
        if (gavetaAberta) { lugarDoca = k; modoGaveta = 2; fecharGaveta(); }
        else { focarDoca = k; desenhar(); }
        falar(apps.nome(comp) + " inserido no lugar " + (k + 1) + " da doca.");
    }

    /** Inserir na doca pelo menu de um app: no primeiro lugar vazio; com a doca cheia, pergunta qual trocar. */
    private void inserirNaDoca(String comp) {
        int j = d.lugarNaDoca(comp);
        if (j >= 0) { falar(apps.nome(comp) + " já está na doca, no lugar " + (j + 1) + "."); return; }
        for (int k = 0; k < d.tamDoca; k++) if (d.doca[k].isEmpty()) {
            d.lembrar();
            d.doca[k] = comp;
            d.salvar(); vibrar();
            falar(apps.nome(comp) + " inserido na doca, lugar " + (k + 1) + ".");
            return;
        }
        String[] nomes = new String[d.tamDoca];
        for (int k = 0; k < nomes.length; k++) nomes[k] = "Trocar " + apps.nome(d.doca[k]) + ", lugar " + (k + 1);
        new AlertDialog.Builder(this).setTitle("A doca está cheia. Trocar qual?")
                .setItems(nomes, (x, k) -> {
                    String era = d.doca[k];
                    d.lembrar();
                    d.doca[k] = comp;
                    d.salvar(); vibrar();
                    desenhar();
                    falar(apps.nome(comp) + " entrou no lugar de " + apps.nome(era) + ".");
                })
                .setNegativeButton("Cancelar", null).show();
    }

    // ---------------------------------------------------------------- IA




    private boolean precisaChave() {
        if (!IA.chave(this).isEmpty()) return false;
        new AlertDialog.Builder(this).setTitle("Falta a chave da IA")
                .setMessage("A IA usa um serviço com uma chave sua: o Groq (muito rápido, transcreve áudio) ou o Gemini, da Google. Os dois têm uso grátis. Toque em Escolher, depois em Obter a chave, crie a chave no site, copie e volte para colar.")
                .setPositiveButton("Escolher", (x, k) -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave"))).setNegativeButton("Cancelar", null).show();
        return true;
    }






    private void escolherImagem(int pedido) {
        if (pedido != P_PAPEL && precisaChave()) return;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(Intent.createChooser(i, "Escolha a imagem"), pedido); }
        catch (Exception e) { falar("Não achei a galeria."); }
    }






    private void ouvirPapel() {
        String desc = aj.getString("papelDesc", "");
        if (!desc.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Papel de parede").setMessage(desc).setPositiveButton("Fechar", null).show();
            return;
        }
        Bitmap b = papelAtual();
        if (b == null) {
            AlertDialog.Builder bd = new AlertDialog.Builder(this).setTitle("Papel de parede").setNegativeButton("Fechar", null);
            if (Build.VERSION.SDK_INT >= 30) {
                bd.setMessage("Para eu ver o papel de parede escolhido no Temas do HyperOS, ou em outro app, o Android pede a permissão Acesso a todos os arquivos. "
                        + "O Lançador só usa essa permissão para ver o papel de parede. Na tela que abrir, ative Lançador Acessível e volte. "
                        + "Outra forma, sem permissão: escolher o papel de parede por aqui, com uma foto da galeria.")
                        .setPositiveButton("Dar a permissão", (x, k) -> {
                            try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:" + getPackageName()))); }
                            catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Exception x2) { falar("Não achei essa permissão nos Ajustes."); } }
                        })
                        .setNeutralButton("Escolher uma foto", (x, k) -> escolherImagem(P_PAPEL));
            } else {
                bd.setMessage("O Android não deixou ver o papel de parede atual. Escolha o papel de parede por aqui, com uma foto da galeria, e eu guardo a descrição.")
                        .setPositiveButton("Escolher uma foto", (x, k) -> escolherImagem(P_PAPEL));
            }
            bd.show();
            return;
        }
        if (precisaChave()) return;
        falar("Descrevendo o papel de parede.");
        final Bitmap img = IA.reduzir(b, 1280);
        new Thread(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add(img);
                partes.add("Descreva este papel de parede.");
                String t = IA.perguntar(this, partes, IA.PAPEL);
                aj.edit().putString("papelDesc", t).apply();
                h.post(() -> new AlertDialog.Builder(this).setTitle("Seu papel de parede").setMessage(t).setPositiveButton("Fechar", null).show());
            } catch (Exception e) {
                h.post(() -> falar("A descrição falhou: " + e.getMessage()));
            }
        }).start();
    }

    /** A imagem do papel de parede da tela inicial, se o Android deixar ver (no 13 ou mais novo, só com Acesso a todos os arquivos). */
    private Bitmap papelAtual() {
        try {
            Drawable dr = android.app.WallpaperManager.getInstance(this).getDrawable();
            if (dr == null) return null;
            if (dr instanceof BitmapDrawable) return ((BitmapDrawable) dr).getBitmap();
            int w = Math.max(1, Math.min(1600, dr.getIntrinsicWidth())), hh = Math.max(1, Math.min(1600, dr.getIntrinsicHeight()));
            Bitmap b = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888);
            dr.setBounds(0, 0, w, hh);
            dr.draw(new Canvas(b));
            return b;
        } catch (Throwable e) { return null; }
    }

    private void menuPapel() {
        List<Object[]> op = new ArrayList<>();
        op.add(new Object[]{"Papéis de parede do HyperOS (app Temas), com os que você já usou", (Runnable) this::papeisDoHyperOS});
        op.add(new Object[]{"Uma foto da galeria, com descrição", (Runnable) () -> escolherImagem(P_PAPEL)});
        op.add(new Object[]{"Outros apps de papel de parede", (Runnable) () -> { esperarPapel(); abrirListaDePapeis(); }});
        op.add(new Object[]{"Ouvir a descrição do papel de parede", (Runnable) this::ouvirPapel});
        String[] nomes = new String[op.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = (String) op.get(k)[0];
        new AlertDialog.Builder(this).setTitle("Papel de parede").setItems(nomes, (x, k) -> ((Runnable) op.get(k)[1]).run())
                .setNegativeButton("Fechar", null).show();
    }

    /**
     * Abre a galeria de papéis de parede do próprio HyperOS (app Temas, com os papéis já usados e baixados).
     * Procura, nesta ordem: a tela de papel de parede do Temas, a do app de papéis da Xiaomi, o Temas aberto do começo,
     * e por fim a lista do Android com todos os apps de papel de parede.
     */
    private void papeisDoHyperOS() {
        android.content.pm.PackageManager pm = getPackageManager();
        Intent achou = null;
        try {
            List<android.content.pm.ResolveInfo> rs = pm.queryIntentActivities(new Intent(Intent.ACTION_SET_WALLPAPER), 0);
            for (String pref : new String[]{"com.android.thememanager", "com.miui.miwallpaper"})
                for (android.content.pm.ResolveInfo ri : rs) if (achou == null && pref.equals(ri.activityInfo.packageName))
                    achou = new Intent(Intent.ACTION_SET_WALLPAPER).setClassName(ri.activityInfo.packageName, ri.activityInfo.name);
        } catch (Exception e) { /* segue */ }
        if (achou == null) achou = pm.getLaunchIntentForPackage("com.android.thememanager");
        esperarPapel();
        if (achou != null) {
            falar("Abrindo os papéis de parede do HyperOS. Os que você já usou costumam ficar na sua conta do app Temas, em Meus papéis de parede. Depois de aplicar um, volte ao início.");
            final Intent ir = achou.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            h.postDelayed(() -> { try { startActivity(ir); } catch (Exception e) { abrirListaDePapeis(); } }, 900);
        } else {
            falar("Não achei o app Temas do HyperOS. Abrindo a lista de apps de papel de parede.");
            h.postDelayed(this::abrirListaDePapeis, 900);
        }
    }

    private void abrirListaDePapeis() {
        try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Papel de parede")); } catch (Exception e) { falar("Não achei onde trocar o papel de parede."); }
    }

    /** Guarda qual é o papel de parede agora; ao voltar, se mudou, a descrição antiga é esquecida e o Lançador avisa. */
    private void esperarPapel() {
        try { aj.edit().putInt("papelId", android.app.WallpaperManager.getInstance(this).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)).apply(); }
        catch (Exception e) { /* nada */ }
    }

    private void conferirPapel() {
        int agora;
        try { agora = android.app.WallpaperManager.getInstance(this).getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM); }
        catch (Exception e) { return; }
        int antes = aj.getInt("papelId", Integer.MIN_VALUE);
        if (antes == agora) return;
        aj.edit().putInt("papelId", agora).remove("papelDesc").apply();
        Visual.esquecerCorPapel(); // 2.2: o tom das cores segue o papel novo
        if (Visual.corDoPapel(this)) h.post(() -> aplicarVisual(false));
        if (antes == Integer.MIN_VALUE) return; // primeira vez: só guarda
        h.postDelayed(() -> falar("O papel de parede mudou." + (IA.chave(this).isEmpty() ? "" : " Para ouvir como ele é: na tela da assistente, Descrever o papel de parede.")), 700);
    }

    private void usarPapel(android.net.Uri u) {
        String[] onde = {"Só na tela inicial", "Na tela inicial e na tela de bloqueio"};
        new AlertDialog.Builder(this).setTitle("Inserir o papel de parede").setItems(onde, (x, k) -> {
            falar("Inserindo o papel de parede.");
            new Thread(() -> {
                String erro = null;
                Bitmap img = null;
                try {
                    android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
                    int flags = android.app.WallpaperManager.FLAG_SYSTEM | (k == 1 ? android.app.WallpaperManager.FLAG_LOCK : 0);
                    try (java.io.InputStream in = getContentResolver().openInputStream(u)) { wm.setStream(in, null, true, flags); }
                    try { aj.edit().putInt("papelId", wm.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)).apply(); } catch (Exception e) { /* nada */ }
                    img = IA.imagem(this, u, 1280);
                } catch (Exception e) { erro = e.getMessage(); }
                final String er = erro;
                final Bitmap im = img;
                h.post(() -> {
                    if (er != null) { falar("Não consegui inserir o papel de parede: " + er); return; }
                    aj.edit().remove("papelDesc").apply();
                    if (IA.chave(this).isEmpty()) { falar("Papel de parede trocado. Com a chave da IA, eu também descrevo."); return; }
                    descreverPapel(im);
                });
            }).start();
        }).setNegativeButton("Cancelar", null).show();
    }

    private void descreverPapel(Bitmap img) {
        falar("Papel de parede trocado. Descrevendo.");
        new Thread(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add(img);
                partes.add("Descreva este papel de parede.");
                String t = IA.perguntar(this, partes, IA.PAPEL);
                aj.edit().putString("papelDesc", t).apply();
                h.post(() -> new AlertDialog.Builder(this).setTitle("Seu papel de parede").setMessage(t).setPositiveButton("Fechar", null).show());
            } catch (Exception e) {
                h.post(() -> falar("O papel de parede foi trocado, mas a descrição falhou: " + e.getMessage()));
            }
        }).start();
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (resultado != RESULT_OK) return;
        if (pedido == P_VOZ) {
            java.util.ArrayList<String> r = dados == null ? null : dados.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (r == null || r.isEmpty()) { falar("Não entendi. Tente de novo."); return; }
            String q = r.get(0);
            Respostas.perguntar(this, "Resposta: " + q, null, IA.PERGUNTAR, q, null);
            return;
        }
        android.net.Uri u = pedido == P_CAMERA ? Arquivos.uriDaFoto() : dados == null ? null : dados.getData();
        if (u == null) return;
        if (pedido == P_PAPEL) { usarPapel(u); return; }
        if (pedido == P_PAPEL_BLOQUEIO) { Visual.papelDeBloqueio(this, u); return; }
        if (pedido == P_BACKUP_SALVAR) { Copia.salvar(this, u, d.json()); return; }
        if (pedido == P_BACKUP_ABRIR) { Copia.abrir(this, u); return; }
        new Thread(() -> {
            try {
                Bitmap img = IA.imagem(this, u, 1600);
                h.post(() -> {
                    if (pedido == P_FOTO_LER) Respostas.perguntar(this, "Texto da foto", img, IA.LER_TEXTO, "Transcreva o texto desta imagem.", null);
                    else Respostas.perguntar(this, "Descrição da foto", img, IA.DESCREVER, "Descreva esta imagem.", null);
                });
            } catch (Exception e) { h.post(() -> falar("Não consegui abrir a imagem: " + e.getMessage())); }
        }).start();
    }

    // ---------------------------------------------------------------- Atualização automática

    private String modoAt() { return aj.getString("atualizar", "sozinho"); }

    private final Atualizar.Ouvinte ouvinteAt = new Atualizar.Ouvinte() {
        @Override public void verificada(org.json.JSONObject j, String erro) {
            boolean falando = falarAt;
            falarAt = false;
            if (j == null) { instalarSeHouver = false; if (falando) falar("Não consegui procurar a atualização: " + erro); return; }
            aj.edit().putLong("vista", System.currentTimeMillis()).apply();
            if (j.optInt("versionCode") > j.optInt("instalada")) {
                nova = j;
                versaoNova = j.optString("versionName");
                baixada = j.optBoolean("baixada");
                String nov = j.optString("novidades").isEmpty() ? "" : " Novidades: " + j.optString("novidades");
                if (falando && instalarSeHouver) {
                    instalarSeHouver = false;
                    falar("Há a versão " + j.optString("versionName") + "." + nov);
                    atualizarAgora();
                } else if (falando) {
                    falar("Há uma versão nova: " + j.optString("versionName") + "." + nov + " Para instalar: Configurações, Atualizações.");
                } else if ("sozinho".equals(modoAt())) {
                    if (baixada) agendarInstalar();
                    else if (j.optBoolean("redeLivre")) { baixandoAt = true; atualizar.baixar(); }
                    else if (aj.getInt("avisouSemWifi", 0) != j.optInt("versionCode")) {
                        aj.edit().putInt("avisouSemWifi", j.optInt("versionCode")).apply();
                        falar("Há uma versão nova do Lançador, a " + j.optString("versionName") + ". Eu baixo quando estiver no Wi-Fi, ou toque em Atualizar, no começo da tela.");
                    }
                } else falar("Há uma versão nova do Lançador, a " + j.optString("versionName") + ". Para atualizar, toque em Atualizar, no começo da tela.");
            } else {
                nova = null; baixada = false; versaoNova = null; instalarSeHouver = false;
                if (falando) falar("O Lançador já está na versão mais nova.");
            }
            if (!gavetaAberta && pastaAberta == null) desenhar();
        }
        @Override public void progresso(int pct) { if (falarAt && pct > 0 && pct < 100 && pct % 30 < 10) falar("Baixando, " + pct + " por cento."); }
        @Override public void baixada(boolean ok, String erro) {
            baixandoAt = false;
            if (ok) {
                baixada = true;
                if (falarAt || !"sozinho".equals(modoAt()) || tentouInstalar) { falarAt = false; instalarAt(true); }
                else agendarInstalar();
            } else if (falarAt || !"sozinho".equals(modoAt())) { falarAt = false; falar("Não consegui baixar a atualização: " + erro); }
            if (!gavetaAberta && pastaAberta == null) desenhar();
        }
        @Override public void resultado(String tipo, String erro) {
            if ("perguntar".equals(tipo)) return;
            tentouInstalar = true;
            if ("permissao".equals(tipo)) falar("Falta permitir que o Lançador instale atualizações. Abri o ajuste: ative Permitir desta fonte, volte e toque em Atualizar.");
            else if ("cancelada".equals(tipo)) falar("Atualização cancelada. Quando quiser, toque em Atualizar, no começo da tela.");
            else falar("Não consegui instalar a atualização" + (erro.isEmpty() ? "." : ": " + erro));
            if (!gavetaAberta && pastaAberta == null) desenhar();
        }
    };

    /** Procura uma vez a cada 20 horas, ao voltar para o lançador. */
    private void procurarSeFaz() {
        if ("nao".equals(modoAt())) return;
        if (System.currentTimeMillis() - aj.getLong("vista", 0) > 20 * 3600e3) h.postDelayed(() -> atualizar.verificar(), 5000);
        else if (nova != null && baixada) agendarInstalar();
    }

    /** Sozinho: instala quando o lançador está parado na tela (nada pego, nenhuma pasta, lista ou janela aberta). */
    private void agendarInstalar() { h.removeCallbacks(talvezInstalar); h.postDelayed(talvezInstalar, 15000); }
    private final Runnable talvezInstalar = () -> {
        if (nova == null || !baixada || tentouInstalar || !"sozinho".equals(modoAt())) return;
        if (!atualizar.podeInstalar()) { desenhar(); return; }
        if (pegado != null || gavetaAberta || pastaAberta != null || !hasWindowFocus()) { agendarInstalar(); return; }
        instalarAt(false);
    };

    private void instalarAt(boolean porToque) {
        if (nova == null) return;
        if (!atualizar.podeInstalar()) {
            atualizar.pedirPermissao();
            falar("Antes, o Android precisa deixar o Lançador instalar atualizações. Abri o ajuste: ative Permitir desta fonte, volte e toque em Atualizar.");
            return;
        }
        tentouInstalar = true;
        falar("Atualizando o Lançador para a versão " + nova.optString("versionName") + ". Ele fecha e abre sozinho." + (atualizar.semPerguntar() ? "" : " O Android vai perguntar: toque em Atualizar."));
        h.postDelayed(() -> atualizar.instalar(), porToque ? 2500 : 5000);
    }

    /** No começo da tela, quando a atualização precisa de um toque. */
    private void botaoDeAtualizar() {
        if (nova == null) return;
        boolean precisaToque = !"sozinho".equals(modoAt()) || !atualizar.podeInstalar() || (!baixada && !nova.optBoolean("redeLivre")) || tentouInstalar;
        if (!precisaToque || baixandoAt) return;
        Button b = botao("⬇  Atualizar o Lançador para a versão " + nova.optString("versionName"), v -> atualizarAgora());
        b.setBackground(contorno(0x55FFC43D, 0xFFFFC43D, dp(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(4), 0, dp(4), dp(8));
        conteudo.addView(b, 0, lp);
    }

    private boolean instalarSeHouver = false;

    private void atualizarAgora() {
        if (nova == null) return;
        tentouInstalar = false;
        falarAt = true;
        if (baixada) instalarAt(true);
        else { falar("Baixando a versão " + nova.optString("versionName") + ". Eu aviso quando estiver pronta."); baixandoAt = true; atualizar.baixar(); }
    }


    // ---------------------------------------------------------------- Opções

    /**
     * 1.4: tudo o que antes ficava em botões e em Opções vira ação do título (deslizar para cima ou para baixo sobre ele,
     * ou o menu de ações do TalkBack). Tocar no título mostra a mesma lista.
     */
    private List<Object[]> acoesDoTitulo() {
        List<Object[]> op = new ArrayList<>();
        if (gavetaAberta) {
            op.add(new Object[]{"Voltar às telas", (Runnable) this::fecharGaveta});
            return op;
        }
        if (pastaAberta != null) {
            Dados.Item p = pastaAberta;
            op.add(new Object[]{"Fechar a pasta", (Runnable) this::fecharPasta});
            op.add(new Object[]{"Renomear a pasta", (Runnable) () -> renomearPasta(p)});
            op.add(new Object[]{"Ordenar a pasta pelo nome", (Runnable) () -> ordenar(p.apps)});
            op.add(new Object[]{"Ouvir tudo o que tem na pasta", (Runnable) this::lerTela});
            op.add(new Object[]{"Desfazer a pasta", (Runnable) () -> desfazerPasta(p)});
            return op;
        }
        if (editando) op.add(new Object[]{"Pronto, sair da edição desta tela", (Runnable) this::sairEdicao});
        else op.add(new Object[]{"Editar esta tela: ver linha e coluna e mexer nos itens", (Runnable) this::entrarEdicao});
        // 1.9.1: nas pontas, Próxima e Anterior repetiam "a tela da assistente" e "O que chegou", que já estão logo abaixo
        if (telaAtual < d.telas.size() - 1) op.add(new Object[]{"Próxima tela", (Runnable) () -> deslizarPara(telaAtual + 1)});
        if (telaAtual > 0) op.add(new Object[]{"Tela anterior", (Runnable) () -> deslizarPara(telaAtual - 1)});
        op.add(new Object[]{"Todos os apps", (Runnable) () -> abrirGaveta(0)});
        // 2.8: uma porta só da assistente no título (o painel, mais abaixo). O "Falar com" rápido fica no gesto,
        // no botão de ligar e no bloco dos ajustes rápidos, que é a função dele, e dentro do próprio painel.
        int n = Avisos.total();
        if (d.docas.size() > 1) op.add(new Object[]{"Trocar de doca, agora na " + d.nomeDaDoca(d.docaAtual), (Runnable) () -> menuDocas(0)});
        op.add(new Object[]{"Resumo do que chegou", (Runnable) () -> Resumo.mostrar(this, () -> atualizarWidgets())});
        op.add(new Object[]{"O que chegou" + (n > 0 ? ", " + textoNotificacoes(n) : ""), (Runnable) this::abrirChegou});
        op.add(new Object[]{"Agora: hora, tempo, agenda e resumo", (Runnable) () -> startActivity(new Intent(this, AgoraActivity.class))});
        // 2.12: a tela da assistente é alcançada pelo gesto (deslizar depois da última tela); não repetimos aqui.
        op.add(new Object[]{"Central de controle", (Runnable) this::abrirCentral});
        op.add(new Object[]{"Procurar", (Runnable) () -> startActivity(new Intent(this, BuscaActivity.class))});
        op.add(new Object[]{"Arquivos", (Runnable) () -> startActivity(new Intent(this, ArquivosActivity.class))});
        op.add(new Object[]{"Notas em braille", (Runnable) () -> startActivity(new Intent(this, NotasActivity.class))});
        op.add(new Object[]{"Configurações", (Runnable) () -> startActivity(new Intent(this, ConfigActivity.class))});
        if (d.podeDesfazer()) op.add(new Object[]{"Desfazer a última mudança", (Runnable) () -> {
            if (d.desfazer()) { sincronizar(); falar("Desfeito."); desenhar(); } }});
        if (d.telas.size() > 1) op.add(new Object[]{"Ir para outra tela", (Runnable) this::escolherIrParaTela});
        op.add(new Object[]{"Inserir apps nesta tela", (Runnable) () -> abrirGaveta(1)});
        op.add(new Object[]{"Nova tela depois desta", (Runnable) () -> {
            d.lembrar(); d.telas.add(telaAtual + 1, new Dados.Tela()); d.salvar(); irParaTela(telaAtual + 1); }});
        op.add(new Object[]{"Dar nome a esta tela", (Runnable) () -> pedirTexto("Nome da " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT) + " (pode ficar vazio)", d.telas.get(telaAtual).nome, nome -> {
            d.lembrar(); d.telas.get(telaAtual).nome = nome; d.salvar(); desenhar(); falar("Agora é " + d.nomeDaTela(telaAtual) + "."); }, true)});
        if (telaAtual > 0) op.add(new Object[]{"Mudar esta tela uma para a esquerda", (Runnable) () -> trocarTela(-1)});
        if (telaAtual < d.telas.size() - 1) op.add(new Object[]{"Mudar esta tela uma para a direita", (Runnable) () -> trocarTela(1)});
        op.add(new Object[]{"Ordenar esta tela pelo nome", (Runnable) () -> ordenar(d.telas.get(telaAtual).itens)});
        op.add(new Object[]{"Ouvir tudo o que tem nesta tela", (Runnable) this::lerTela});
        if (d.telas.size() > 1) op.add(new Object[]{"Apagar esta tela (os itens vão para a do lado)", (Runnable) this::apagarTela});
        if (nova != null) op.add(new Object[]{(baixada ? "Instalar a versão " : "Baixar e instalar a versão ") + nova.optString("versionName"), (Runnable) this::atualizarAgora});
        return op;
    }

    /** As ações do título numa lista (tocar no título). */
    private void opcoesTela() {
        List<Object[]> op = acoesDoTitulo();
        String[] nomes = new String[op.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = (String) op.get(k)[0];
        new AlertDialog.Builder(this).setTitle(gavetaAberta ? "Todos os apps" : pastaAberta != null ? "Pasta " + pastaAberta.nome : d.nomeDaTela(telaAtual))
                .setItems(nomes, (x, k) -> ((Runnable) op.get(k)[1]).run())
                .setNegativeButton("Fechar", null).show();
    }

    // ---------------------------------------------------------------- 1.4: páginas dos lados, pedidos de outras janelas

    /** Troca de tela; antes da primeira abre O que chegou, depois da última, a tela da assistente. */
    private void deslizarPara(int k) {
        if (k < 0) abrirChegou();
        else if (k >= d.telas.size()) abrirFuncoesIA();
        else irParaTela(k);
    }

    private void abrirChegou() {
        startActivity(new Intent(this, ChegouActivity.class));
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    private void abrirFuncoesIA() {
        startActivity(new Intent(this, FuncoesIAActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    /**
     * 2.3: deslizar para baixo uma vez abre uma coisa e duas vezes seguidas (em até 1 segundo) abre a outra:
     * Central de controle e tela Agora, na ordem escolhida em Configurações, Gestos e botões.
     */
    private final Runnable baixoUmaVez = () -> { if (Visual.prefs(this).getInt("gestoBaixo", 0) == 0) abrirCentral(); else abrirAgora(); };
    private long ultimoBaixo = 0;
    private void paraBaixo() {
        long agora = android.os.SystemClock.uptimeMillis();
        if (agora - ultimoBaixo < 1000) {
            h.removeCallbacks(baixoUmaVez);
            ultimoBaixo = 0;
            if (Visual.prefs(this).getInt("gestoBaixo", 0) == 0) abrirAgora(); else abrirCentral();
            return;
        }
        ultimoBaixo = agora;
        h.postDelayed(baixoUmaVez, 650);
    }

    private void abrirAgora() {
        startActivity(new Intent(this, AgoraActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void abrirCentral() {
        startActivity(new Intent(this, CentralActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    /** Pedidos de Configurações, IA e assistente e Falar com a assistente (extra "fazer"). */
    private void fazerPedido(Intent i) {
        String f = i.getStringExtra("fazer");
        i.removeExtra("fazer");
        if (f == null) return;
        if (gavetaAberta && !"gaveta".equals(f)) { gavetaAberta = false; esconderTeclado(); }
        switch (f) {
            case "tela": pastaAberta = null; irParaTela(Math.max(0, Math.min(d.telas.size() - 1, i.getIntExtra("n", 0)))); break;
            case "porNaTela": {
                String comp = i.getStringExtra("comp");
                int n = i.getIntExtra("n", 0);
                if (comp == null) break;
                d.lembrar();
                while (n >= d.telas.size()) d.telas.add(new Dados.Tela());
                Dados.Item ja = d.achar(comp);
                if (ja != null) { List<Dados.Item> l = d.listaDe(ja); if (l != null) l.remove(ja); }
                d.telas.get(Math.max(0, n)).itens.add(Dados.Item.app(comp));
                d.salvar();
                pastaAberta = null;
                irParaTela(Math.max(0, n));
                falar(apps.nome(comp) + " está no fim da " + d.nomeDaTela(Math.max(0, n)).toLowerCase(Locale.ROOT) + ".");
                break;
            }
            case "gaveta": abrirGaveta(0); break;
            case "papel": menuPapel(); break;
            case "ouvirPapel": ouvirPapel(); break;
            case "procurarAt": falarAt = true; falar("Procurando."); atualizar.verificar(); break;
            case "atualizarPedido": falarAt = true; instalarSeHouver = true; atualizar.verificar(); break; // 1.8: pedido falado ("atualize o Lançador")
            // 2.9: numa MainActivity recém-aberta (vindo de Configurações), "nova" ainda é null e atualizarAgora saía
            // sem fazer nada — a pessoa precisava voltar e tocar de novo. Se não há "nova" em mãos, reverifica e instala.
            case "atualizarAgora":
                if (nova != null) atualizarAgora();
                else { falarAt = true; instalarSeHouver = true; falar("Procurando a atualização."); atualizar.verificar(); }
                break;
            case "descreverIcones": descreverTodosOsIcones(); break;
        }
    }

    // ---------------------------------------------------------------- 1.4: Modo IA no Lançador

    /** Descreve um ícone (ação do item) e fala. */
    private void descreverUmIcone(String comp) {
        String ja = ModoIA.descricaoDoIcone(this, comp);
        if (!ja.isEmpty()) { falar(ja); return; }
        if (precisaChave()) return;
        Apps.App a = apps.app(comp);
        if (a == null || a.icone() == null) { falar("Não achei o ícone."); return; }
        falar("Olhando o ícone…");
        new Thread(() -> {
            try { String t = ModoIA.descreverIcone(this, comp, a.nome, a.icone()); h.post(() -> falar(t)); }
            catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); }
        }).start();
    }

    private volatile boolean pararIcones = false;
    private Thread threadIcones;

    /** Os apps das telas e da doca primeiro; depois os outros. */
    private List<Apps.App> iconesQueFaltam() {
        List<Apps.App> l = new ArrayList<>();
        java.util.LinkedHashSet<String> ordem = new java.util.LinkedHashSet<>();
        for (int k = 0; k < d.tamDoca; k++) if (!d.doca[k].isEmpty()) ordem.add(d.doca[k]);
        for (Dados.Tela t : d.telas) for (Dados.Item it : t.itens) { if (it.ePasta()) for (Dados.Item x : it.apps) ordem.add(x.comp); else ordem.add(it.comp); }
        for (Apps.App a : apps.todos()) ordem.add(a.comp);
        for (String c : ordem) { Apps.App a = apps.app(c); if (a != null && ModoIA.descricaoDoIcone(this, c).isEmpty()) l.add(a); }
        return l;
    }

    private void rodarIcones(List<Apps.App> falta, int max, boolean contar) {
        if (threadIcones != null && threadIcones.isAlive()) { if (contar) falar("Já estou descrevendo os ícones."); return; }
        pararIcones = false;
        threadIcones = new Thread(() -> {
            int feitos = 0, total = Math.min(max, falta.size());
            for (Apps.App a : falta) {
                if (pararIcones || feitos >= max) break;
                try {
                    if (a.icone() == null) continue;
                    ModoIA.descreverIcone(this, a.comp, a.nome, a.icone());
                    feitos++;
                    int f = feitos;
                    if (contar && (f % 5 == 0 || f == total)) h.post(() -> falar("Ícones descritos: " + f + " de " + total + "."));
                    Thread.sleep(2500); // devagar, para caber no limite grátis do serviço
                } catch (InterruptedException e) { break; }
                catch (Exception e) {
                    String m = e.getMessage();
                    if (contar) h.post(() -> falar("Parei de descrever os ícones: " + m));
                    break;
                }
            }
        });
        threadIcones.start();
    }

    /** Sozinho (Modo IA ligado): no Wi-Fi, até 20 ícones cada vez que o Lançador volta para a frente. */
    private final Runnable descreverIconesSozinho = () -> {
        if (!MainActivity.this.naFrente || !ModoIA.ligado(MainActivity.this, ModoIA.ICONES) || !ModoIA.redeLivre(MainActivity.this)) return;
        List<Apps.App> falta = iconesQueFaltam();
        if (!falta.isEmpty()) rodarIcones(falta, 20, false);
    };

    /** Pedido em a tela da assistente: todos os que faltam, contando em voz alta; liga a leitura das descrições. */
    private void descreverTodosOsIcones() {
        if (precisaChave()) return;
        ModoIA.marcar(this, ModoIA.ICONES, true);
        List<Apps.App> falta = iconesQueFaltam();
        if (falta.isEmpty()) { falar("Todos os ícones já têm descrição. Ela é lida junto com o nome."); return; }
        falar("Descrevendo " + falta.size() + " ícones, devagar. Pode usar o celular; eu aviso de 5 em 5. As descrições são lidas junto com o nome.");
        rodarIcones(falta, 1000, true);
    }

    // sacudir para falar
    private android.hardware.SensorManager sensores;
    private long ultimaSacudida = 0, primeiraSacudida = 0;
    private final android.hardware.SensorEventListener ouvinteSacudir = new android.hardware.SensorEventListener() {
        @Override public void onSensorChanged(android.hardware.SensorEvent e) {
            float x = e.values[0], y = e.values[1], z = e.values[2];
            double g = Math.sqrt(x * x + y * y + z * z) / android.hardware.SensorManager.GRAVITY_EARTH;
            if (g < 2.6) return;
            long agora = System.currentTimeMillis();
            if (agora - ultimaSacudida < 2500) return;
            if (primeiraSacudida == 0 || agora - primeiraSacudida > 700) { primeiraSacudida = agora; return; }
            primeiraSacudida = 0;
            ultimaSacudida = agora;
            raiz.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            startActivity(new Intent(MainActivity.this, ComandoActivity.class));
        }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) {}
    };

    private void ligarSacudir() {
        desligarSacudir();
        if (!ModoIA.ligado(this, ModoIA.SACUDIR)) return;
        sensores = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        android.hardware.Sensor a = sensores == null ? null : sensores.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
        if (a != null) sensores.registerListener(ouvinteSacudir, a, android.hardware.SensorManager.SENSOR_DELAY_UI);
    }

    private void desligarSacudir() { if (sensores != null) try { sensores.unregisterListener(ouvinteSacudir); } catch (Exception e) { /* nada */ } }

    // resumo ao desbloquear
    private boolean naFrente = false, desbloqueou = false;
    private final android.content.BroadcastReceiver ouvirDesbloqueio = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (naFrente) resumoAoDesbloquear(); else desbloqueou = true;
        }
    };

    private void resumoAoDesbloquear() {
        if (!ModoIA.ligado(this, ModoIA.DESBLOQUEAR) || Perguntador.pausado(this)) return;
        long agora = System.currentTimeMillis();
        if (agora - aj.getLong("resumoEm", 0) < 3L * 3600 * 1000) return;
        aj.edit().putLong("resumoEm", agora).apply();
        new Thread(() -> {
            try { String t = ModoIA.resumoDoDia(this); h.postDelayed(() -> falar(t), 1200); }
            catch (Exception e) { aj.edit().putLong("resumoEm", 0).apply(); }
        }).start();
    }

    private void opcoesPasta() {
        Dados.Item p = pastaAberta;
        if (p == null) return;
        String[] nomes = {"Renomear a pasta", "Ordenar a pasta pelo nome", "Ouvir tudo o que tem na pasta", "Desfazer a pasta", "Fechar a pasta"};
        new AlertDialog.Builder(this).setTitle("Pasta " + p.nome).setItems(nomes, (x, k) -> {
            if (k == 0) renomearPasta(p);
            else if (k == 1) ordenar(p.apps);
            else if (k == 2) lerTela();
            else if (k == 3) desfazerPasta(p);
            else fecharPasta();
        }).setNegativeButton("Fechar", null).show();
    }


    private void escolherIrParaTela() {
        String[] nomes = new String[d.telas.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = d.nomeDaTela(k) + ", " + quantos(d.telas.get(k).itens.size());
        new AlertDialog.Builder(this).setTitle("Ir para").setItems(nomes, (x, k) -> irParaTela(k)).setNegativeButton("Cancelar", null).show();
    }

    private void trocarTela(int lado) {
        int k = telaAtual + lado;
        if (k < 0 || k >= d.telas.size()) return;
        d.lembrar();
        Dados.Tela t = d.telas.remove(telaAtual);
        d.telas.add(k, t);
        telaAtual = k;
        d.salvar();
        desenhar();
        falar("Agora esta é a " + d.nomeDaTela(k).toLowerCase(Locale.ROOT) + ".");
    }

    /** 1.4: sem pergunta; volta com Desfazer a última mudança, nas ações do título. */
    private void apagarTela() {
        Dados.Tela t = d.telas.get(telaAtual);
        int destino = telaAtual > 0 ? telaAtual - 1 : 1;
        d.lembrar();
        d.telas.get(destino).itens.addAll(t.itens);
        d.telas.remove(t);
        telaAtual = Math.max(0, Math.min(destino, d.telas.size() - 1));
        d.salvar();
        desenhar();
        falar("Tela apagada" + (t.itens.isEmpty() ? "" : "; os itens foram para a " + d.nomeDaTela(telaAtual).toLowerCase(Locale.ROOT)) + ". Para voltar: Desfazer a última mudança, nas ações do título.");
    }

    private void ordenar(List<Dados.Item> lista) {
        d.lembrar();
        Collator c = Collator.getInstance(new Locale("pt", "BR"));
        c.setStrength(Collator.PRIMARY);
        lista.sort((a, b) -> c.compare(a.ePasta() ? a.nome : apps.nome(a.comp), b.ePasta() ? b.nome : apps.nome(b.comp)));
        d.salvar();
        desenhar();
        falar("Em ordem pelo nome.");
    }

    private void lerTela() {
        List<Dados.Item> l = pastaAberta != null ? pastaAberta.apps : d.telas.get(telaAtual).itens;
        if (l.isEmpty()) { falar("Vazia."); return; }
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < l.size(); k++) s.append(k > 0 ? "; " : "").append(nomeDe(l.get(k)));
        new AlertDialog.Builder(this).setTitle(pastaAberta != null ? "Pasta " + pastaAberta.nome : d.nomeDaTela(telaAtual)).setMessage(s.toString() + ".")
                .setPositiveButton("Fechar", null).show();
    }



    // ---------------------------------------------------------------- Arrastar (quem enxerga)

    private void comecarArraste(Dados.Item it, View v) {
        pegado = it;
        pegadoNovo = false;
        arrastando = true;
        vibrar();
        v.startDragAndDrop(ClipData.newPlainText("item", nomeDe(it)), new View.DragShadowBuilder(v), it, View.DRAG_FLAG_OPAQUE);
        desenharBarraMover();
        raiz.setOnDragListener((x, e) -> {
            if (e.getAction() == DragEvent.ACTION_DROP) return false; // solto fora de um item: nada muda
            if (e.getAction() == DragEvent.ACTION_DRAG_ENDED) {
                arrastando = false;
                h.removeCallbacks(fecharArrastando);
                // quem soltou num lugar válido já limpou o pegado; senão, cancela
                h.post(() -> { if (pegado != null) { pegado = null; pegadoNovo = false; desenhar(); } });
            }
            return true;
        });
    }

    /** Parar arrastando sobre Tela anterior / Próxima tela troca de tela. */
    private void trocaAoArrastar(View b, int lado) {
        Runnable troca = () -> { if (arrastando) irParaTela(telaAtual + lado); };
        b.setOnDragListener((v, e) -> {
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED: return true;
                case DragEvent.ACTION_DRAG_ENTERED: h.postDelayed(troca, 650); v.setAlpha(0.6f); return true;
                case DragEvent.ACTION_DRAG_EXITED: case DragEvent.ACTION_DRAG_ENDED: case DragEvent.ACTION_DROP:
                    h.removeCallbacks(troca); v.setAlpha(1f); return true;
            }
            return true;
        });
    }

    // ---------------------------------------------------------------- Ajudantes

    /** Animações só se estiverem ligadas no Android (em Acessibilidade, Remover animações desliga todas). */
    private boolean animar() { return android.animation.ValueAnimator.areAnimatorsEnabled(); }

    /** O item que acabou de mudar de lugar (ou a pasta fechada) dá um pulinho. */
    private void pular(View v) {
        if (!animar() || v == null) return;
        int tipo = Visual.animacao(this);
        long dur = Math.round(320 * Visual.velocidade(this));
        if (tipo == 0) return;
        if (tipo == 2) { v.setAlpha(0.2f); v.animate().alpha(1f).setDuration(dur).start(); return; }
        v.setScaleX(1.18f); v.setScaleY(1.18f);
        v.animate().scaleX(1f).scaleY(1f).setDuration(dur).setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start();
    }

    private boolean abrirApp(String comp, Rect r) {
        boolean ok = apps.abrir(comp, r);
        if (ok && eNovo(comp)) {
            java.util.Set<String> ab = new java.util.HashSet<>(aj.getStringSet("abertos", new java.util.HashSet<>()));
            ab.add(comp);
            aj.edit().putStringSet("abertos", ab).apply();
            cacheIcones.clear();
        }
        return ok;
    }

    /** App instalado nos últimos 3 dias e ainda não aberto: ganha um ponto amarelo e "novo" no leitor de tela. */
    private boolean eNovo(String comp) {
        Apps.App a = apps.app(comp);
        if (a == null) return false;
        long t = a.instaladoEm(this);
        if (t <= 0 || System.currentTimeMillis() - t > 3L * 24 * 3600 * 1000) return false;
        // apps que já estavam no celular quando esta versão chegou não contam como novos
        long desde = aj.getLong("desde", 0);
        if (desde == 0) { desde = System.currentTimeMillis(); aj.edit().putLong("desde", desde).apply(); }
        if (t < desde) return false;
        return !aj.getStringSet("abertos", java.util.Collections.emptySet()).contains(comp);
    }

    private final Map<String, Drawable> cacheIcones = new HashMap<>();
    /** 1.7: o desenho do ícone sem bolinhas, feito uma vez (de preferência fora da tela, em aquecerIcones). */
    private final Map<String, Bitmap> cacheBase = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile int geracaoIcones = 0;

    private void limparIcones() { cacheIcones.clear(); cacheBase.clear(); geracaoIcones++; aquecerIcones(); }

    /**
     * 1.7: prepara, numa linha de fundo, o desenho de todos os ícones das telas, pastas e doca.
     * Assim trocar de tela só monta as vistas, sem desenhar ícone nenhum na hora (era o engasgo).
     */
    private void aquecerIcones() {
        if (apps == null || d == null) return;
        final int g = geracaoIcones, t = tamIcone(), forma = d.formaIcone;
        final String pacote = Visual.pacoteEscolhido(this);
        final int modo = Visual.iconeModo(this), cor = Visual.iconeCor(this);
        final int m = Math.round(t * (forma == 1 ? 0.17f : 0.1f)), q = (t - 3 * m) / 2;
        final List<Apps.App> lista = new ArrayList<>();
        final List<Apps.App> mini = new ArrayList<>();
        java.util.LinkedHashSet<String> vistos = new java.util.LinkedHashSet<>();
        // a tela atual primeiro, depois as vizinhas, depois o resto
        List<Dados.Tela> ordem = new ArrayList<>();
        if (telaAtual < d.telas.size()) ordem.add(d.telas.get(telaAtual));
        for (int k = 1; k < d.telas.size(); k++) {
            if (telaAtual + k < d.telas.size()) ordem.add(d.telas.get(telaAtual + k));
            if (telaAtual - k >= 0) ordem.add(d.telas.get(telaAtual - k));
        }
        for (String c : java.util.Arrays.copyOf(d.doca, d.tamDoca)) if (!c.isEmpty() && vistos.add(c)) { Apps.App a = apps.app(c); if (a != null) lista.add(a); }
        for (Dados.Tela tl : ordem) for (Dados.Item it : tl.itens) {
            if (it.ePasta()) {
                for (int k = 0; k < it.apps.size(); k++) {
                    Apps.App a = apps.app(it.apps.get(k).comp);
                    if (a == null) continue;
                    if (k < 4) mini.add(a);
                    if (vistos.add(it.apps.get(k).comp)) lista.add(a);
                }
            } else if (vistos.add(it.comp)) { Apps.App a = apps.app(it.comp); if (a != null) lista.add(a); }
        }
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            for (Apps.App a : mini) { if (g != geracaoIcones) return; base(a, q, forma, pacote, modo, cor); }
            for (Apps.App a : lista) { if (g != geracaoIcones) return; base(a, t, forma, pacote, modo, cor); a.instaladoEm(this); }
        }, "aquecer-icones").start();
    }

    /** O desenho do app no formato escolhido, sem bolinhas. Pode rodar fora da linha principal. */
    private Bitmap base(Apps.App a, int t, int forma, String pacote, int modo, int cor) {
        String chave = a.comp + "|" + forma + "|" + t + "|" + pacote + "|" + modo + "|" + cor;
        Bitmap b = cacheBase.get(chave);
        if (b != null) return b;
        Drawable ic = pacote.isEmpty() ? null : Visual.iconeDoPacote(this, a.cn);
        boolean doPacote = ic != null;
        if (ic == null) ic = a.icone();
        if (ic == null) return null;
        Drawable copia;
        try { copia = ic.getConstantState() != null ? ic.getConstantState().newDrawable(getResources()).mutate() : ic; }
        catch (Exception e) { return null; }
        b = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        if (forma == 0 || doPacote) {
            // ícone de pacote já vem com o formato do pacote
            copia.setBounds(0, 0, t, t);
            copia.draw(c);
        } else {
            android.graphics.Path f = new android.graphics.Path();
            if (forma == 1) f.addCircle(t / 2f, t / 2f, t / 2f, android.graphics.Path.Direction.CW);
            else f.addRoundRect(new RectF(0, 0, t, t), t * 0.3f, t * 0.3f, android.graphics.Path.Direction.CW);
            c.save();
            c.clipPath(f);
            if (copia instanceof android.graphics.drawable.AdaptiveIconDrawable) {
                android.graphics.drawable.AdaptiveIconDrawable ad = (android.graphics.drawable.AdaptiveIconDrawable) copia;
                // as camadas têm 108 de lado e só os 72 do meio aparecem: sobra 1/4 do visível de cada lado
                int extra = Math.round(t * 0.25f);
                Drawable fundo = ad.getBackground(), frente = ad.getForeground();
                if (fundo != null) { fundo.setBounds(-extra, -extra, t + extra, t + extra); fundo.draw(c); } else c.drawColor(Color.WHITE);
                if (frente != null) { frente.setBounds(-extra, -extra, t + extra, t + extra); frente.draw(c); }
            } else {
                c.drawColor(0xFFF3F5FA);
                int m = Math.round(t * 0.17f);
                copia.setBounds(m, m, t - m, t - m);
                copia.draw(c);
            }
            c.restore();
        }
        if (modo != 0) { // 2.11: estilo dos ícones (claro/escuro/tingido/transparência), como no iPhone
            Bitmap est = Visual.iconeEstilo(this, ic, b, t, forma, modo, cor);
            if (est != null) b = est;
        }
        if (cacheBase.size() > 800) cacheBase.clear();
        cacheBase.put(chave, b);
        return b;
    }

    /**
     * Ícone do app no formato escolhido (Opções, Formato dos ícones), já no tamanho t.
     * Ícone adaptável (Android 8 ou mais novo): o fundo e o desenho do próprio app, recortados no formato.
     * Ícone antigo: o desenho do app sobre um fundo claro, no mesmo formato. Com ponto, marca os apps novos.
     */
    private Drawable iconeDe(Apps.App a, int t, boolean ponto) {
        boolean novo = ponto && eNovo(a.comp);
        int nn = ponto && Visual.contador(this) ? notificacoes(a.comp) : 0;
        String pacote = Visual.pacoteEscolhido(this);
        int modo = Visual.iconeModo(this), cor = Visual.iconeCor(this);
        String chave = a.comp + "|" + d.formaIcone + "|" + t + "|" + novo + "|" + nn + "|" + pacote + "|" + modo + "|" + cor;
        Drawable pronto = cacheIcones.get(chave);
        if (pronto != null) return pronto;
        Bitmap bb = base(a, t, d.formaIcone, pacote, modo, cor);
        if (bb == null) return null;
        if (!novo && nn == 0) {
            pronto = new BitmapDrawable(getResources(), bb);
            cacheIcones.put(chave, pronto);
            return pronto;
        }
        Bitmap b = bb.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(b);
        if (novo) {
            float raio = Math.max(dp(4), t * 0.12f), cx = t - raio - 1, cy = raio + 1;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF0B0F1C);
            c.drawCircle(cx, cy, raio + Math.max(1.5f, t * 0.025f), p);
            p.setColor(0xFFFFC43D);
            c.drawCircle(cx, cy, raio, p);
        }
        if (nn > 0) {
            // contador de notificações (1.3): bolinha vermelha com o número, no canto de cima
            String num = nn > 99 ? "99+" : String.valueOf(nn);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextSize(Math.max(dp(9), t * 0.26f));
            p.setFakeBoldText(true);
            float raio = Math.max(p.getTextSize() * 0.75f, t * 0.17f);
            float larg = Math.max(raio * 2, p.measureText(num) + raio);
            RectF r = new RectF(t - larg - 1, 1, t - 1, raio * 2 + 1);
            p.setColor(0xFF0B0F1C);
            c.drawRoundRect(new RectF(r.left - 2, r.top - 1, r.right + 1, r.bottom + 2), raio + 2, raio + 2, p);
            p.setColor(0xFFE5303E);
            c.drawRoundRect(r, raio, raio, p);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(num, r.centerX(), r.centerY() - (p.descent() + p.ascent()) / 2, p);
        }
        pronto = new BitmapDrawable(getResources(), b);
        if (cacheIcones.size() > 600) cacheIcones.clear(); // números de notificação geram desenhos novos; não deixa crescer sem fim
        cacheIcones.put(chave, pronto);
        return pronto;
    }

    private Drawable iconeDaPasta(Dados.Item p) {
        int t = tamIcone();
        StringBuilder ch = new StringBuilder("pasta|").append(d.formaIcone).append('|').append(t).append('|').append(Visual.pacoteEscolhido(this)).append('|').append(Visual.iconeModo(this)).append('|').append(Visual.iconeCor(this));
        for (int k = 0; k < Math.min(4, p.apps.size()); k++) ch.append('|').append(p.apps.get(k).comp);
        String chave = ch.toString();
        Drawable feito = cacheIcones.get(chave);
        if (feito != null) return feito;
        Bitmap b = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint fundo = new Paint(Paint.ANTI_ALIAS_FLAG);
        fundo.setColor(0x99E8ECF8);
        float rp = d.formaIcone == 1 ? t / 2f : t * 0.28f;
        c.drawRoundRect(new RectF(0, 0, t, t), rp, rp, fundo);
        Paint borda = new Paint(Paint.ANTI_ALIAS_FLAG);
        borda.setStyle(Paint.Style.STROKE);
        borda.setStrokeWidth(Math.max(1f, t * 0.03f));
        borda.setColor(0xCCFFFFFF);
        c.drawRoundRect(new RectF(1, 1, t - 1, t - 1), rp, rp, borda);
        // redondo: os 4 ícones mais para dentro, para caberem no círculo
        int m = Math.round(t * (d.formaIcone == 1 ? 0.17f : 0.1f)), q = (t - 3 * m) / 2;
        for (int k = 0; k < Math.min(4, p.apps.size()); k++) {
            Apps.App a = apps.app(p.apps.get(k).comp);
            Drawable dd = a == null ? null : iconeDe(a, q, false);
            if (dd == null) continue;
            int x = m + (k % 2) * (q + m), y = m + (k / 2) * (q + m);
            dd.setBounds(x, y, x + q, y + q);
            dd.draw(c);
        }
        Drawable pd = new BitmapDrawable(getResources(), b);
        cacheIcones.put(chave, pd);
        return pd;
    }

    // ---------------------------------------------------------------- Notificações nos ícones (1.3)

    private int notificacoes(String comp) {
        Apps.App a = apps.app(comp);
        return a == null ? 0 : Avisos.quantas(a.cn.getPackageName());
    }

    private String textoNotificacoes(int n) { return n == 1 ? "1 notificação nova" : n + " notificações novas"; }

    /** As notificações mudaram: troca só os números e o que o leitor fala, sem redesenhar (o foco fica onde está). */
    private void atualizarContagens() {
        if (wResumo != null && linhaResumo.getVisibility() == View.VISIBLE) wResumo.setText(Resumo.textoWidget(this)); // 2.2: a linha curta acompanha as notificações
        for (Map.Entry<Dados.Item, View> e : vistas.entrySet()) {
            Dados.Item it = e.getKey();
            List<Dados.Item> l = pastaAberta != null && pastaAberta.apps.contains(it) ? pastaAberta.apps : d.listaDe(it);
            if (l == null || !(e.getValue() instanceof TextView)) continue;
            TextView v = (TextView) e.getValue();
            v.setContentDescription(descricao(it, l, l.indexOf(it)));
            Drawable ic = it.ePasta() ? iconeDaPasta(it) : apps.app(it.comp) != null ? iconeDe(apps.app(it.comp), tamIcone(), true) : null;
            if (ic != null) { ic.setBounds(0, 0, tamIcone(), tamIcone()); v.setCompoundDrawables(null, ic, null, null); }
        }
        for (int k = 0; k < d.tamDoca; k++) {
            View v = vistasDoca[k];
            if (!(v instanceof TextView) || v.getParent() == null) continue;
            v.setContentDescription(descDoca(k));
            Apps.App a = d.doca[k].isEmpty() ? null : apps.app(d.doca[k]);
            int t = Math.min(tamIcone(), dp(52));
            Drawable ic = a != null ? iconeDe(a, t, true) : null;
            if (ic != null) { ic.setBounds(0, 0, t, t); ((TextView) v).setCompoundDrawables(null, ic, null, null); }
        }
        textoChegou();
    }

    private void textoChegou() {
        if (botaoChegou == null) return;
        int n = Avisos.total();
        botaoChegou.setText("✉\n" + (n > 0 ? "Chegou " + (n > 99 ? "99+" : n) : "Chegou"));
        botaoChegou.setContentDescription("O que chegou" + (n > 0 ? ", " + textoNotificacoes(n) : Avisos.permitido(this) ? ", nada novo" : ""));
    }

    // ---------------------------------------------------------------- Atalhos dos apps (1.3)

    private void menuAtalhos(String comp) {
        List<android.content.pm.ShortcutInfo> at = apps.atalhos(comp);
        if (at.isEmpty()) {
            falar(apps.podeAtalhos() ? apps.nome(comp) + " não tem atalhos." : "Os atalhos só aparecem com o Lançador como tela inicial do celular.");
            return;
        }
        String[] nomes = new String[at.size()];
        for (int k = 0; k < nomes.length; k++) nomes[k] = Apps.nomeDoAtalho(at.get(k));
        new AlertDialog.Builder(this).setTitle("Atalhos de " + apps.nome(comp)).setItems(nomes, (x, k) -> {
            if (!apps.abrirAtalho(at.get(k))) falar("Não consegui abrir o atalho.");
        }).setNegativeButton("Fechar", null).show();
    }

    // ---------------------------------------------------------------- Barra de atalhos e widgets (1.3)

    private Button botaoAtalho(String desenho, String curto, String completo, Runnable ao) {
        Button b = botaoDoca(desenho, curto, completo, v -> ao.run());
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12 * Visual.escalaLetra(this));
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        return b;
    }

    private TextView textoWidget(Runnable ao) {
        TextView v = new TextView(this);
        v.setTextColor(0xFFE6E9F2);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14 * Visual.escalaLetra(this));
        v.setShadowLayer(6, 0, 1, 0x99000000);
        v.setPadding(0, dp(4), 0, dp(2));
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> ao.run());
        v.setVisibility(View.GONE);
        caixaWidgets.addView(v);
        return v;
    }

    /** Aplica a aparência escolhida (Opções, Aparência). Com tudo, também redesenha os itens. */
    private void aplicarVisual(boolean tudo) {
        int rel = Visual.relogio(this);
        hora.setVisibility(rel == 2 ? View.GONE : View.VISIBLE);
        hora.setTextSize(TypedValue.COMPLEX_UNIT_SP, rel == 1 ? 30 : 54);
        dataTopo.setVisibility(rel == 2 ? View.GONE : View.VISIBLE);
        coluna.setBackgroundColor(Visual.escurecer(this));
        conteudo.setBackground(Visual.vidro(Visual.fundoCartao(this), dp(26), dp(1)));
        docaRolagem.setBackground(Visual.vidro(Visual.fundoDoca(this, 0xB0141A2C), dp(26), dp(1)));
        barraBaixo.setBackground(Visual.vidro(Visual.fundoDoca(this, 0xD0141A2C), dp(28), dp(1)));
        barraAtalhos.setVisibility(Visual.botoesFixos(this) ? View.VISIBLE : View.GONE);
        titulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18 * Visual.escalaLetra(this));
        textoChegou();
        if (tudo) { limparIcones(); desenhar(); }
    }

    /** 2.2: widget do resumo do que chegou: só uma linha curta ("Ágata: 6 notificações, 2 importantes"); tocar abre a janela do resumo. */
    private void montarWidgetResumo() {
        linhaResumo = new LinearLayout(this);
        linhaResumo.setOrientation(LinearLayout.HORIZONTAL);
        linhaResumo.setGravity(Gravity.CENTER_VERTICAL);
        linhaResumo.setPadding(dp(12), dp(8), dp(6), dp(8));
        linhaResumo.setBackground(Visual.vidro(0x40101830, dp(18), dp(1)));
        wResumo = new TextView(this);
        wResumo.setTextColor(0xFFF2F4FA);
        wResumo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14 * Visual.escalaLetra(this));
        wResumo.setShadowLayer(6, 0, 1, 0x99000000);
        wResumo.setMaxLines(1);
        wResumo.setEllipsize(android.text.TextUtils.TruncateAt.END);
        wResumo.setFocusable(true);
        wResumo.setClickable(true);
        wResumo.setOnClickListener(x -> Resumo.mostrar(this, this::atualizarWidgets));
        // só a linha curta; tocar abre o resumo inteiro (com Atualizar)
        wResumo.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, "abrir o resumo"));
                info.addAction(new AccessibilityAction(A_ATUALIZAR_RESUMO, "Atualizar o resumo agora"));
            }
            @Override public boolean performAccessibilityAction(View v, int acao, Bundle a) {
                if (acao == A_ATUALIZAR_RESUMO) { pedirResumo(); return true; }
                return super.performAccessibilityAction(v, acao, a);
            }
        });
        // 2.2: sem botão ao lado (seria mais um item a cada passada); Atualizar fica na janela e na ação do TalkBack
        linhaResumo.addView(wResumo, new LinearLayout.LayoutParams(0, -2, 1));
        linhaResumo.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(2));
        caixaWidgets.addView(linhaResumo, lp);
    }

    private void pedirResumo() {
        falar(Persona.nome(this) + " está resumindo…");
        wResumo.setText(Resumo.textoWidget(this));
        Resumo.atualizar(this, (t, ok) -> { atualizarWidgets(); Resumo.mostrar(this, this::atualizarWidgets); });
        wResumo.setText(Resumo.textoWidget(this));
    }

    /** Sozinho, sem falar: só se o widget estiver ligado e o intervalo tiver passado. */
    private void resumoSozinho() {
        if (wResumo == null || !Widgets.ligado(this, "resumo") || !Resumo.velho(this) || Resumo.fazendo) return;
        if (!Avisos.permitido(this) || !IA.temTexto(this) || Avisos.lista().isEmpty()) return;
        Resumo.atualizar(this, (t, ok) -> { if (wResumo != null) wResumo.setText(Resumo.textoWidget(this)); });
        wResumo.setText(Resumo.textoWidget(this));
    }

    private void atualizarWidgets() {
        if (wBateria == null) return;
        boolean res = Widgets.ligado(this, "resumo");
        linhaResumo.setVisibility(res ? View.VISIBLE : View.GONE);
        if (res) { wResumo.setText(Resumo.textoWidget(this)); resumoSozinho(); }
        boolean b = false, t = false, a = false; // 2.3: bateria, tempo e agenda ficam só na tela Agora
        wBateria.setVisibility(b ? View.VISIBLE : View.GONE);
        wTempo.setVisibility(t ? View.VISIBLE : View.GONE);
        wAgenda.setVisibility(a ? View.VISIBLE : View.GONE);
        if (b) wBateria.setText(Widgets.bateria(this, false));
        if (a) new Thread(() -> { String s2 = Widgets.agenda(this); h.post(() -> wAgenda.setText(s2)); }).start();
        if (t) {
            String g = Widgets.tempoGuardado(this);
            wTempo.setText(g.isEmpty() ? "Tempo: buscando…" : g);
            if (Widgets.tempoVelho(this)) new Thread(() -> {
                String r;
                try { r = Widgets.baixarTempo(this); } catch (Exception e) { r = g.isEmpty() ? "Tempo: " + e.getMessage() : g; }
                String fr = r;
                h.post(() -> wTempo.setText(fr));
            }).start();
        }
    }

    private void verTempo() {
        String p = Widgets.previsaoGuardada(this);
        new AlertDialog.Builder(this).setTitle("Previsão do tempo").setMessage(p.isEmpty() ? "Ainda sem previsão. Toque em Atualizar." : p)
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Atualizar", (x, k) -> {
                    falar("Buscando o tempo…");
                    new Thread(() -> {
                        String r;
                        try { r = Widgets.baixarTempo(this); } catch (Exception e) { r = "Não consegui: " + e.getMessage(); }
                        String fr = r;
                        h.post(() -> { if (!fr.startsWith("Não")) wTempo.setText(fr); falar(fr); });
                    }).start();
                }).show();
    }

    private void abrirAgenda() {
        if (!Widgets.temAgenda(this)) { requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, P_PERM_WIDGETS); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW, android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())); }
        catch (Exception e) { falar("Não achei o app de agenda."); }
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] p, int[] r) {
        super.onRequestPermissionsResult(pedido, p, r);
        if (pedido == P_PERM_WIDGETS) atualizarWidgets();
    }






    // ---------------------------------------------------------------- Aparência (1.3)



    // ---------------------------------------------------------------- Cópia de segurança (1.3)


    private boolean leitorLigado() {
        // TalkBack, Jieshuo ou outro leitor que fala: segurar abre o menu de ações em vez de arrastar
        AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am == null || !am.isEnabled()) return false;
        if (am.isTouchExplorationEnabled()) return true;
        return !am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN).isEmpty();
    }

    private void falar(String t) {
        raiz.announceForAccessibility(t);
        aviso.setText(t);
        aviso.setVisibility(View.VISIBLE);
        h.removeCallbacks(esconderAviso);
        h.postDelayed(esconderAviso, Math.min(9000, 3000 + t.length() * 45));
    }
    private final Runnable esconderAviso = () -> aviso.setVisibility(View.GONE);

    private void vibrar() { raiz.performHapticFeedback(HapticFeedbackConstants.CONFIRM); }

    // ---------------------------------------------------------------- 2.8: ações de app pelo Shizuku

    /** Desinstala: com o Shizuku pronto, sem a tela do Android (confirma aqui); senão, pela tela de sempre. */
    private void desinstalarApp(String comp) {
        if (!Comandos.pronto()) { apps.desinstalar(comp); return; }
        Apps.App a = apps.app(comp);
        if (a == null) return;
        if (a.trabalho) { apps.informacoes(comp); return; }
        String pkg = a.cn.getPackageName(), nome = a.nome;
        new AlertDialog.Builder(this).setTitle("Desinstalar " + nome + "?")
                .setMessage("O app sai do celular. Dá para instalar de novo pela loja.")
                .setPositiveButton("Desinstalar", (d, k) -> new Thread(() -> {
                    Privilegio.Saida s = Comandos.desinstalar(pkg);
                    runOnUiThread(() -> { falar(s.ok() ? nome + " desinstalado." : "Não deu para desinstalar: " + s.texto); desenhar(); });
                }).start())
                .setNegativeButton("Cancelar", null).show();
    }

    /** Fecha de vez um app travado (am force-stop). */
    private void forcarPararApp(String comp) {
        Apps.App a = apps.app(comp);
        if (a == null) return;
        String pkg = a.cn.getPackageName(), nome = a.nome;
        new Thread(() -> {
            Privilegio.Saida s = Comandos.forcarParar(pkg);
            runOnUiThread(() -> falar(s.ok() ? nome + " foi fechado." : "Não deu para fechar: " + s.texto));
        }).start();
    }

    /** Desativa (sem desinstalar) um app, inclusive de sistema; confirma e oferece reativar. */
    private void desativarApp(String comp) {
        Apps.App a = apps.app(comp);
        if (a == null) return;
        String pkg = a.cn.getPackageName(), nome = a.nome;
        new AlertDialog.Builder(this).setTitle("Desativar " + nome + "?")
                .setMessage("O app some e para de rodar, mas continua no celular. Para voltar, use Reativar na busca do celular ou nos Ajustes do Android.")
                .setPositiveButton("Desativar", (d, k) -> new Thread(() -> {
                    Privilegio.Saida s = Comandos.desativar(pkg);
                    runOnUiThread(() -> { falar(s.ok() ? nome + " desativado." : "Não deu para desativar: " + s.texto); desenhar(); });
                }).start())
                .setNegativeButton("Cancelar", null).show();
    }

    private void focarPendente() {
        final Dados.Item alvo = focarDepois;
        final String comp = compFocarDepois;
        focarDepois = null;
        compFocarDepois = null;
        if (alvo == null && comp == null) return;
        h.postDelayed(() -> {
            View v = null;
            if (alvo != null) v = vistas.get(alvo);
            if (v == null && comp != null) for (int k = 0; k < conteudo.getChildCount(); k++) if (comp.equals(conteudo.getChildAt(k).getTag())) v = conteudo.getChildAt(k);
            if (v == null) return;
            final View alvoV = v;
            alvoV.requestRectangleOnScreen(new Rect(0, 0, alvoV.getWidth(), alvoV.getHeight()), false);
            alvoV.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            pular(alvoV);
        }, 120);
    }

    /** 2.4: grupo com nome: o TalkBack fala o nome (Atalhos, Widgets, Doca) uma vez, ao entrar nele (Android 14+). */
    private void grupo(View v, String nome) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View x, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(x, info);
                if (Build.VERSION.SDK_INT >= 34) info.setContainerTitle(nome);
            }
        });
    }

    private void focarTitulo() {
        h.postDelayed(() -> titulo.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null), 150);
    }

    private void esconderTeclado() {
        if (busca == null) return;
        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(busca.getWindowToken(), 0);
    }

    interface AoTexto { void ok(String t); }
    private void pedirTexto(String rotulo, String valor, AoTexto ao) { pedirTexto(rotulo, valor, ao, false); }
    private void pedirTexto(String rotulo, String valor, AoTexto ao, boolean podeVazio) {
        EditText e = new EditText(this);
        e.setText(valor == null ? "" : valor);
        e.setSelectAllOnFocus(true);
        e.setSingleLine(true);
        e.setContentDescription(rotulo);
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle(rotulo).setView(f)
                .setPositiveButton("Confirmar", (x, k) -> {
                    String t = e.getText().toString().trim();
                    if (t.isEmpty() && !podeVazio) { falar("O nome não pode ficar vazio."); return; }
                    ao.ok(t);
                })
                .setNegativeButton("Cancelar", null).create();
        dlg.setOnShowListener(x -> { e.requestFocus(); });
        dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
    }

    // ---------------------------------------------------------------- Teclas e voltar

    @Override
    public void onBackPressed() {
        if (pegado != null) { cancelarMovimento(); return; }
        if (editando && !gavetaAberta && pastaAberta == null) { sairEdicao(); return; }
        if (gavetaAberta) { fecharGaveta(); return; }
        if (pastaAberta != null) { fecharPasta(); return; }
        // na tela inicial, voltar não faz nada (é o lançador)
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) { onBackPressed(); return true; }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) return true;
        return super.dispatchKeyEvent(e);
    }

    /** Botão de início apertado com o lançador já aberto: fecha o que estiver aberto e volta à primeira tela. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.hasExtra("fazer")) { fazerPedido(i); return; }
        if (!Intent.ACTION_MAIN.equals(i.getAction())) return;
        boolean jaNaFrente = hasWindowFocus();
        if (pegado != null) { pegado = null; pegadoNovo = false; }
        if (gavetaAberta) { gavetaAberta = false; esconderTeclado(); }
        modoGaveta = 0;
        marcados.clear();
        pastaAberta = null;
        if (jaNaFrente) telaAtual = 0;
        desenhar();
        if (jaNaFrente) falar(d.nomeDaTela(0) + ".");
    }

    // ---------------------------------------------------------------- Deslizar para os lados troca de tela

    /**
     * Raiz que percebe o deslizar (um dedo; com o TalkBack, dois) sem atrapalhar o toque nos itens.
     * 1.4: para os lados troca de tela (antes da primeira, O que chegou; depois da última, a tela da assistente);
     * para baixo com a lista no alto, Central de controle; para cima com a lista no fim, Todos os apps.
     */
    private class Raiz extends FrameLayout {
        private float x0, y0;
        private long t0;
        private boolean decidido, meu;
        private int dirX, dirY;
        private final int toque = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();

        Raiz(Context c) { super(c); }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (gavetaAberta || pastaAberta != null || arrastando) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getX(); y0 = e.getY(); t0 = e.getEventTime(); decidido = false; meu = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (decidido) return meu;
                    float dx = e.getX() - x0, dy = e.getY() - y0;
                    if (Math.abs(dx) > toque * 2 || Math.abs(dy) > toque * 2) {
                        decidido = true;
                        if (Math.abs(dx) > Math.abs(dy) * 1.6f) { dirX = dx < 0 ? 1 : -1; dirY = 0; meu = true; }
                        else if (Math.abs(dy) > Math.abs(dx) * 1.6f) {
                            dirX = 0; dirY = dy < 0 ? -1 : 1;
                            // vertical só quando a lista já chegou na ponta: senão, é só rolar
                            meu = !rolagem.canScrollVertically(-dirY);
                        }
                    }
                    return meu;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && meu) {
                meu = false;
                float dist = dirX != 0 ? Math.abs(e.getX() - x0) : Math.abs(e.getY() - y0);
                if (dist < dp(60) || e.getEventTime() - t0 > 900) return true;
                if (dirX != 0) deslizarPara(telaAtual + dirX);
                else if (dirY > 0) paraBaixo();
                else abrirGaveta(0);
                return true;
            }
            return meu || super.onTouchEvent(e);
        }
    }
}

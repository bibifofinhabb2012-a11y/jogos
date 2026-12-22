package br.cenafalada.app;

import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;

/**
 * Protótipo nativo do cursor de áudio (decidir o jeito de editar arrastando). Tela própria, sem WebView.
 *
 * O que os testes no aparelho ensinaram (3.4):
 * - Arrastar o dedo na barra não funciona sob TalkBack: ele usa o toque pra explorar a tela, então o arrasto
 *   chega como um toque só. Os caminhos que funcionam são por ação (dedo pra cima/baixo, "ajustar o valor")
 *   e os botões de passo. Por isso toda mudança de posição passa por irPara().
 * - O MediaPlayer morria: cada ponto do arrasto mandava um seekTo, e essa enxurrada de pulos o deixava em
 *   estado de erro, mudo pro resto da sessão (nem Parar e Tocar de novo ressuscitava). Agora o tocador é o
 *   ExoPlayer, o mesmo do resto do app, que aguenta pulo em sequência e avisa quando dá erro.
 */
public class TelaCursorNativo extends ComponentActivity {
    private static final long PREVIEW_MS = 450; // pedacinho tocado ao mover com o áudio parado
    private static final int BASE_ACAO = 0x7f0a0100; // ids próprios das ações do cursor no menu do TalkBack

    private final Handler h = new Handler(Looper.getMainLooper());
    private ExoPlayer tocador;
    private Uri audioUri;
    private long duracaoMs = 0;
    private long passoMs = 1000; // 1 s por padrão; veja PASSOS
    private boolean tocando = false;
    private boolean ouvirAoMover = true;
    private boolean cortando = false;

    /** A página (MainActivity) manda as ações do clipe pra cá e recebe de volta o clipe como ficou. */
    static TelaCursorNativo atual;
    private boolean modoClipe = false, modoFonte = false, esperando = false;
    /** Modo fonte (4.0): um áudio inteiro do projeto, para marcar e copiar trechos. */
    private String fonteNome = "", trechoNome = "";
    private String clipeUri = "";
    private long clipeIni, clipeFim, marcaA = -1, marcaB = -1;
    private float clipeVolume = 1f, clipeVel = 1f;
    private int clipeNum, clipeTotal;
    private final Runnable respostaDemorou = () -> {
        esperando = false;
        dizer("O projeto não respondeu. Feche o cursor e abra de novo pela cena.", "O projeto não respondeu.");
    };
    private final Runnable pararPreview = () -> { if (!tocando && tocador != null) tocador.pause(); };

    private TextView situacao, posTexto;
    private Button btEscolher, btTocar, btPasso, btOuvir, btMostrarBotoes, btVoltar, btAvancar;
    /** Valor da barra falado em tempo ao focar (stateDescription). Se o TalkBack repetir a fala a cada passo, ponha false. */
    private static final boolean ESTADO_FALADO = true;
    private SeekBar barra;
    private LinearLayout linhaBotoes;

    private final Runnable pularDepois = () -> porSomNaPosicao(barra.getProgress(), true);

    private final ActivityResultLauncher<String[]> escolherAudio =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> { if (uri != null) usarAudio(uri); });

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        atual = this;
        String clipeJson = getIntent().getStringExtra("clipe");
        String fonteJson = getIntent().getStringExtra("fonte");
        modoFonte = clipeJson == null && fonteJson != null;
        if (modoFonte) clipeJson = fonteJson;
        modoClipe = clipeJson != null;

        int pad = dp(16);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(pad, pad, pad, pad);

        TextView titulo = new TextView(this);
        titulo.setText(modoFonte ? "Cursor do áudio" : modoClipe ? "Cursor da cena" : "Cursor nativo (protótipo)");
        titulo.setTextSize(22);
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        raiz.addView(titulo, linha());

        TextView ajuda = new TextView(this);
        ajuda.setText((modoFonte ? "Cursor do áudio inteiro, só com som. Ande com Voltar e Avançar, marque o começo e o fim do "
                + "trecho e ouça. Depois use Copiar o trecho e cole numa faixa do projeto, quantas vezes quiser: o áudio não é "
                + "carregado de novo. Aberto por um trecho, as marcas mudam o próprio trecho na hora. As ações ficam no botão "
                + "Ações no cursor, no toque longo na barra e no menu de ações do TalkBack."
                : modoClipe ? "Cursor de precisão da cena, só com som. Os botões Voltar e Avançar andam um passo "
                + "exato e, com a cena parada, tocam um pedacinho de onde o cursor parou. Para cortar, dividir, marcar "
                + "um trecho ou desfazer no ponto do cursor, use o botão Ações no cursor, o toque longo na barra, ou o "
                + "menu de ações do TalkBack em cima dela. O projeto é atualizado na hora, e esta tela fica aberta."
                : "Escolha um áudio. Os botões Voltar e Avançar ficam logo abaixo de Tocar e são o caminho "
                + "principal: cada toque anda um passo exato. O controle deslizante vem depois deles, pra quem "
                + "preferir o dedo pra cima e pra baixo. Com o áudio parado, cada passo toca um pedacinho de onde "
                + "o cursor parou. Para agir no ponto onde o cursor está, use o botão Ações no cursor, o toque "
                + "longo na barra, ou o menu de ações do TalkBack em cima dela. Se algo travar, o botão "
                + "Diagnóstico do tocador fala o que está acontecendo.") + " Com o foco na barra, os botões de volume do celular também andam um passo.");
        ajuda.setPadding(0, dp(4), 0, dp(12));
        raiz.addView(ajuda, linha());

        situacao = new TextView(this);
        situacao.setText("Nenhum áudio escolhido.");
        raiz.addView(situacao, linha());

        btEscolher = new Button(this);
        btEscolher.setText("Escolher um áudio");
        btEscolher.setOnClickListener(v -> escolherAudio.launch(new String[]{"audio/*"}));
        raiz.addView(btEscolher, linha());
        if (modoClipe) btEscolher.setVisibility(View.GONE);

        btTocar = new Button(this);
        btTocar.setText("Tocar");
        btTocar.setEnabled(false);
        btTocar.setOnClickListener(v -> alternarTocar());
        raiz.addView(btTocar, linha());

        // Dois botões inteiros, um embaixo do outro: antes eram meia largura dentro de uma linha, dividindo
        // um mesmo objeto de LayoutParams (inválido no Android) — colapsavam e nunca apareciam na tela.
        linhaBotoes = new LinearLayout(this);
        linhaBotoes.setOrientation(LinearLayout.VERTICAL);
        btVoltar = new Button(this);
        btAvancar = new Button(this);
        btVoltar.setOnClickListener(v -> irPara(barra.getProgress() - passoMs, true));
        btAvancar.setOnClickListener(v -> irPara(barra.getProgress() + passoMs, true));
        linhaBotoes.addView(btVoltar, linha());
        linhaBotoes.addView(btAvancar, linha());
        raiz.addView(linhaBotoes, linhaComMargem());

        barra = new SeekBar(this);
        barra.setEnabled(false);
        barra.setContentDescription("Cursor");
        barra.setOnLongClickListener(v -> { menuDeAcoes(); return true; }); // mesmo menu sem depender do gesto (padrão #5)
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progresso, boolean doUsuario) {
                atualizarPosTexto(progresso);
                // Sob TalkBack o onStopTrackingTouch pode nunca chegar, então o arrasto também precisa pular.
                // Só que espera 120 ms parar de mexer: um pulo por ponto do arrasto é o que matava o som antes.
                if (doUsuario) { h.removeCallbacks(pularDepois); h.postDelayed(pularDepois, 120); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { /* nada */ }
            @Override public void onStopTrackingTouch(SeekBar s) { porSomNaPosicao(s.getProgress(), true); }
        });
        // Assume as ações de ajuste do TalkBack (dedo pra cima/baixo e "ajustar o valor") pra mover um passo
        // fixo, mexer no áudio e falar só o valor novo, sem repetir "controle deslizante" a cada passo.
        barra.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            // As ações do ponto do cursor entram no menu de ações do TalkBack (gesto de cima-então-baixo),
            // sem inventar gesto novo. O toque longo abre a mesma lista, pra quem não usa esse menu (padrão #5).
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                // O valor do cursor em palavras ("2 minutos e 3 segundos"), em vez dos "por cento" da barra.
                if (ESTADO_FALADO && Build.VERSION.SDK_INT >= 30 && barra.isEnabled()) info.setStateDescription(falarTempo(barra.getProgress()));
                java.util.List<Object[]> as = acoes();
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACAO_PASSO_MAIS, "Aumentar o passo, agora " + nomePasso(passoMs)));
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACAO_PASSO_MENOS, "Diminuir o passo"));
                for (int k = 0; k < as.size(); k++)
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(BASE_ACAO + k, (String) as.get(k)[0]));
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                java.util.List<Object[]> as = acoes();
                int k = acao - BASE_ACAO;
                if (k >= 0 && k < as.size()) { ((Runnable) as.get(k)[1]).run(); return true; }
                if (acao == ACAO_PASSO_MAIS) { mudarPasso(1); return true; }
                if (acao == ACAO_PASSO_MENOS) { mudarPasso(-1); return true; }
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) { irPara(barra.getProgress() + passoMs, true); return true; }
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { irPara(barra.getProgress() - passoMs, true); return true; }
                // Alguns caminhos do TalkBack mandam a posição pronta em vez de "um passo pra lá".
                if (Build.VERSION.SDK_INT >= 24 && acao == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && args != null) {
                    irPara(Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, barra.getProgress())), true);
                    return true;
                }
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        LinearLayout.LayoutParams lpBarra = linha();
        lpBarra.topMargin = dp(8);
        raiz.addView(barra, lpBarra);

        posTexto = new TextView(this);
        posTexto.setText("0:00");
        posTexto.setGravity(Gravity.END);
        posTexto.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // só visual; quem enxerga vê, TalkBack não repete (padrão #2)
        raiz.addView(posTexto, linha());

        Button btAcoes = new Button(this);
        btAcoes.setText("Ações no cursor");
        btAcoes.setOnClickListener(v -> menuDeAcoes());
        raiz.addView(btAcoes, linhaComMargem());

        btPasso = new Button(this);
        btPasso.setOnClickListener(v -> alternarPasso());
        raiz.addView(btPasso, linhaComMargem());

        btOuvir = new Button(this);
        btOuvir.setOnClickListener(v -> {
            ouvirAoMover = !ouvirAoMover;
            atualizarRotulos();
            btOuvir.announceForAccessibility(ouvirAoMover ? "Toca um pedacinho a cada passo." : "Não toca nada ao mover.");
        });
        raiz.addView(btOuvir, linhaComMargem());

        btMostrarBotoes = new Button(this);
        btMostrarBotoes.setOnClickListener(v -> {
            linhaBotoes.setVisibility(linhaBotoes.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            atualizarRotulos();
        });
        raiz.addView(btMostrarBotoes, linhaComMargem());

        // Quem testa é cega e não abre logcat: quando travar, esse botão fala o que o tocador está fazendo.
        Button btDiag = new Button(this);
        btDiag.setText("Diagnóstico do tocador");
        btDiag.setOnClickListener(v -> {
            if (tocador == null) { dizer("Nenhum tocador aberto.", "Nenhum tocador aberto."); return; }
            String t = "Estado: " + nomeEstado(tocador.getPlaybackState())
                    + ". Tocando mesmo: " + (tocador.isPlaying() ? "sim" : "não")
                    + ". Mandei tocar: " + (tocador.getPlayWhenReady() ? "sim" : "não")
                    + ". Posição do tocador: " + falarTempo(tocador.getCurrentPosition())
                    + ". Cursor: " + falarTempo(barra.getProgress())
                    + ". Duração: " + falarTempo(duracaoMs) + ".";
            dizer(t, t);
        });
        raiz.addView(btDiag, linhaComMargem());

        Button btVoltarTela = new Button(this);
        btVoltarTela.setText("Voltar");
        btVoltarTela.setOnClickListener(v -> finish());
        raiz.addView(btVoltarTela, linhaComMargem());

        atualizarRotulos();

        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(raiz);
        setContentView(rolagem);
        if (modoClipe) abrirClipe(clipeJson);
    }

    // ---------- modo clipe: o projeto vive na página; aqui ficam só o cursor e o som ----------

    private void abrirClipe(String json) {
        try { aplicarEstado(new org.json.JSONObject(json), -1); }
        catch (Exception e) { dizer("Não consegui abrir a cena: " + e.getMessage(), "Não consegui abrir a cena: " + e.getMessage()); }
    }

    /** Coloca na tela o clipe que a página mandou. posNova negativo: usa o "pos" que veio no json. */
    private void aplicarEstado(org.json.JSONObject o, long posNova) throws Exception {
        String uri = o.getString("uri");
        long ini = o.getLong("ini"), fim = o.getLong("fim");
        boolean mudou = tocador == null || !uri.equals(clipeUri) || ini != clipeIni || fim != clipeFim;
        clipeUri = uri; clipeIni = ini; clipeFim = fim;
        clipeVolume = (float) Math.min(1.0, o.optDouble("volume", 100) / 100.0);
        clipeVel = (float) o.optDouble("vel", 1);
        clipeNum = o.optInt("clipe", 1);
        clipeTotal = o.optInt("total", 1);
        fonteNome = o.optString("nome", "");
        trechoNome = o.optString("trecho", "");
        marcaA = o.optLong("marcaA", -1);
        marcaB = o.optLong("marcaB", -1);
        duracaoMs = Math.max(1, fim - ini);
        if (mudou) {
            soltarTocador();
            audioUri = Midia.uri(uri);
            String erro = prepararTocador();
            if (!erro.isEmpty()) throw new Exception(erro);
        }
        long pos = Math.max(0, Math.min(duracaoMs, posNova >= 0 ? posNova : o.optLong("pos", 0)));
        barra.setMax((int) duracaoMs);
        barra.setProgress((int) pos);
        barra.setEnabled(true);
        btTocar.setEnabled(true);
        atualizarPosTexto(pos);
        pular(pos);
        situacao.setText(resumoClipe());
    }

    private String resumoClipe() {
        String s = modoFonte ? (fonteNome.isEmpty() ? "Áudio" : fonteNome) + ", " + falarTempo(duracaoMs) + "." + (trechoNome.isEmpty() ? "" : " Ajustando o " + trechoNome + ".")
                : "Cena " + clipeNum + " de " + clipeTotal + ", " + falarTempo(duracaoMs) + ".";
        if (marcaA >= 0) s += " Começo do trecho em " + falarTempo(marcaA) + ".";
        if (marcaB >= 0) s += " Fim do trecho em " + falarTempo(marcaB) + ".";
        return s;
    }

    /** A página respondeu a uma ação (ou mandou o clipe de novo): atualiza a tela e fala o que ela disse. */
    void receber(String json, String fala) {
        h.removeCallbacks(respostaDemorou);
        esperando = false;
        String falado = fala == null || fala.isEmpty() ? "Pronto." : fala;
        try {
            if (json != null && !json.isEmpty()) {
                org.json.JSONObject o = new org.json.JSONObject(json);
                if (o.optBoolean("fechar")) { dizer(falado, falado); h.postDelayed(this::finish, 1800); return; }
                aplicarEstado(o, o.optLong("pos", 0));
            }
        } catch (Exception e) { falado = "Não consegui atualizar a cena: " + e.getMessage() + ". " + falado; }
        dizer(falado, falado + " " + resumoClipe());
    }

    /** Manda a ação pra página, com o ponto do cursor, e espera ela devolver o clipe. */
    private void enviar(String acao) {
        MainActivity m = MainActivity.atual;
        if (m == null) { dizer("O app principal não está aberto. Feche esta tela e abra o cursor de novo pela cena.", "O app principal não está aberto."); return; }
        if (esperando) { dizer("Ainda aplicando a ação anterior.", "Ainda aplicando a ação anterior."); return; }
        esperando = true;
        h.removeCallbacks(pararPreview);
        if (tocador != null) tocador.pause();
        tocando = false;
        atualizarRotulos();
        h.postDelayed(respostaDemorou, 6000);
        m.js((modoFonte ? "window.cursorFonteAcao && window.cursorFonteAcao(" : "window.cursorAcao && window.cursorAcao(") + org.json.JSONObject.quote(acao) + "," + barra.getProgress() + ")");
    }

    private void ouvirDaqui() {
        if (tocador == null) return;
        h.removeCallbacks(pararPreview);
        pular(barra.getProgress());
        tocador.play();
        tocando = true;
        atualizarRotulos();
    }

    private void ouvirTrecho() {
        if (tocador == null) return;
        if (marcaA < 0 || marcaB < 0) { dizer("Marque o começo e o fim do trecho primeiro.", "Marque o começo e o fim do trecho primeiro."); return; }
        long a = Math.min(marcaA, marcaB), b = Math.max(marcaA, marcaB);
        h.removeCallbacks(pararPreview);
        tocando = false;
        pular(a);
        tocador.play();
        h.postDelayed(pararPreview, b - a);
    }

    /** Lista fixa (a mesma ordem sempre): o TalkBack guarda o número de cada ação, e uma lista que muda no meio trocaria uma ação por outra. */
    private java.util.List<Object[]> acoesClipe() {
        java.util.List<Object[]> as = new java.util.ArrayList<>();
        as.add(new Object[]{"Ouvir daqui", (Runnable) this::ouvirDaqui});
        as.add(new Object[]{"Começar a cena aqui (tira o que vem antes)", (Runnable) () -> enviar("comecar")});
        as.add(new Object[]{"Terminar a cena aqui (tira o que vem depois)", (Runnable) () -> enviar("terminar")});
        as.add(new Object[]{"Dividir em duas cenas aqui", (Runnable) () -> enviar("dividir")});
        as.add(new Object[]{"Marcar o começo de um trecho para tirar", (Runnable) () -> enviar("marcarA")});
        as.add(new Object[]{"Marcar o fim do trecho", (Runnable) () -> enviar("marcarB")});
        as.add(new Object[]{"Ouvir o trecho marcado", (Runnable) this::ouvirTrecho});
        as.add(new Object[]{"Tirar o trecho marcado", (Runnable) () -> enviar("tirarTrecho")});
        as.add(new Object[]{"Desfazer a última ação", (Runnable) () -> enviar("desfazer")});
        as.add(new Object[]{"Fechar o cursor e voltar à cena", (Runnable) this::finish});
        return as;
    }

    // ---------- áudio ----------

    private void usarAudio(Uri uri) {
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) { /* só desta vez */ }
        soltarTocador();
        audioUri = uri;
        duracaoMs = duracao(uri);
        String nome = Midia.nome(this, uri);
        String erro = prepararTocador();
        // Até a duração de verdade: antes ia a 1000 quando a duração vinha 0, e o cursor passava do fim do
        // áudio — tocar dali não dá som nenhum, e parecia que o tocador tinha travado.
        barra.setMax((int) Math.max(1, duracaoMs));
        barra.setProgress(0);
        barra.setEnabled(erro.isEmpty());
        btTocar.setEnabled(erro.isEmpty());
        atualizarPosTexto(0);
        if (erro.isEmpty()) dizer("Áudio escolhido: " + nome + ", " + falarTempo(duracaoMs) + ".", nome + ", " + falarTempo(duracaoMs) + ".");
        else dizer("Não consegui abrir esse áudio: " + erro, "Não consegui abrir esse áudio: " + erro);
    }

    /** Deixa o tocador pronto desde já: preparar a cada passo deixaria o cursor lento. "" ou o erro. */
    private String prepararTocador() {
        try {
            ExoPlayer novo = new ExoPlayer.Builder(this).build();
            // Pulo no ponto exato pedido, não no quadro-chave mais perto (que num MP3 pode estar segundos longe).
            novo.setSeekParameters(SeekParameters.EXACT);
            novo.addListener(new Player.Listener() {
                @Override public void onPlayerError(PlaybackException e) {
                    tocando = false;
                    atualizarRotulos();
                    dizer("Erro no áudio: " + e.getErrorCodeName() + ", " + e.getMessage(), "Erro no áudio: " + e.getErrorCodeName() + ".");
                }
                @Override public void onPlaybackStateChanged(int estado) {
                    // Falar o fim: calado, chegar ao fim do áudio é igualzinho a travar pra quem só ouve.
                    if (estado == Player.STATE_ENDED) {
                        tocando = false;
                        atualizarRotulos();
                        dizer("O áudio chegou ao fim.", "O áudio chegou ao fim.");
                    }
                }
            });
            if (modoClipe) {
                // Só o som, e só o trecho do clipe: a posição do tocador passa a ser contada do começo do clipe,
                // igual à da página, e o fim do clipe é o fim do áudio.
                novo.setMediaItem(new MediaItem.Builder().setUri(audioUri).setClippingConfiguration(
                        new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(clipeIni).setEndPositionMs(clipeFim).build()).build());
                novo.setTrackSelectionParameters(novo.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build());
                novo.setVolume(clipeVolume);
                if (Math.abs(clipeVel - 1f) > 0.01f) novo.setPlaybackParameters(new PlaybackParameters(clipeVel));
            } else novo.setMediaItem(MediaItem.fromUri(audioUri));
            novo.prepare();
            tocador = novo;
            return "";
        } catch (Exception e) {
            tocador = null;
            return String.valueOf(e.getMessage());
        }
    }

    private void alternarTocar() {
        if (tocador == null) return;
        h.removeCallbacks(pararPreview);
        if (tocando) { tocador.pause(); tocando = false; }
        else { pular(barra.getProgress()); tocador.play(); tocando = true; }
        atualizarRotulos();
    }

    /** Leva o cursor pra ms (de qualquer origem): move a barra, mexe no áudio e fala o tempo novo. */
    private void irPara(long ms, boolean falar) {
        long novo = Math.max(0, Math.min(barra.getMax(), ms));
        barra.setProgress((int) novo);
        porSomNaPosicao(novo, true);
        if (falar) barra.announceForAccessibility(falarTempo(novo) + (novo == 0 || novo == barra.getMax() ? ", limite" : ""));
    }

    /** Com o foco do TalkBack na barra, os botões de volume do celular andam um passo (para mais e para menos). */
    private boolean teclaDeVolume(int tecla) {
        return (tecla == KeyEvent.KEYCODE_VOLUME_UP || tecla == KeyEvent.KEYCODE_VOLUME_DOWN)
                && barra != null && barra.isEnabled() && (barra.isAccessibilityFocused() || barra.hasFocus());
    }

    @Override public boolean onKeyDown(int tecla, KeyEvent ev) {
        if (teclaDeVolume(tecla)) {
            irPara(barra.getProgress() + (tecla == KeyEvent.KEYCODE_VOLUME_UP ? passoMs : -passoMs), true);
            return true;
        }
        return super.onKeyDown(tecla, ev);
    }

    @Override public boolean onKeyUp(int tecla, KeyEvent ev) {
        return teclaDeVolume(tecla) || super.onKeyUp(tecla, ev);
    }

    /** Tocando, pula na hora; parado, toca um pedacinho pra dar pra ouvir onde o cursor parou. */
    private void porSomNaPosicao(long ms, boolean comPedacinho) {
        if (tocador == null) return;
        pular(ms);
        if (tocando || !comPedacinho || !ouvirAoMover) return;
        h.removeCallbacks(pararPreview);
        tocador.play();
        h.postDelayed(pararPreview, PREVIEW_MS);
    }

    private void pular(long ms) {
        if (tocador != null) tocador.seekTo(Math.max(0, ms));
    }

    private void soltarTocador() {
        h.removeCallbacks(pararPreview);
        ExoPlayer m = tocador;
        tocador = null;
        tocando = false;
        if (m != null) m.release();
    }

    // ---------- controles ----------

    /** Escada de passos do cursor: do ajuste fino depois de dividir (100 milésimos) até pular 1 minuto. */
    private static final long[] PASSOS = {100, 1000, 10000, 30000, 60000};
    private static final int ACAO_PASSO_MAIS = BASE_ACAO + 0x80, ACAO_PASSO_MENOS = BASE_ACAO + 0x81;

    private static String nomePasso(long ms) {
        if (ms < 1000) return ms + " milésimos";
        if (ms == 60000) return "1 minuto";
        long s = ms / 1000;
        return s + (s == 1 ? " segundo" : " segundos");
    }

    /** dir +1 aumenta, -1 diminui, 0 volta ao fim da escada (botão Passo: dá a volta). */
    private void mudarPasso(int dir) {
        int i = 0;
        for (int k = 0; k < PASSOS.length; k++) if (PASSOS[k] == passoMs) i = k;
        int n = dir == 0 ? (i + 1) % PASSOS.length : Math.max(0, Math.min(PASSOS.length - 1, i + dir));
        if (n == i) { barra.announceForAccessibility(dir > 0 ? "Já é o maior passo, " + nomePasso(passoMs) + "." : "Já é o menor passo, " + nomePasso(passoMs) + "."); return; }
        passoMs = PASSOS[n];
        atualizarRotulos();
        barra.announceForAccessibility("Passo de " + nomePasso(passoMs) + ".");
    }

    private void alternarPasso() { mudarPasso(0); }

    private void atualizarRotulos() {
        String s = nomePasso(passoMs);
        btVoltar.setText("Voltar " + s);
        btAvancar.setText("Avançar " + s);
        btPasso.setText("Passo: " + s + " (trocar)");
        btOuvir.setText(ouvirAoMover ? "Ouvir ao mover: sim" : "Ouvir ao mover: não");
        btMostrarBotoes.setText(linhaBotoes.getVisibility() == View.VISIBLE ? "Esconder botões de passo" : "Mostrar botões de passo");
        btTocar.setText(tocando ? "Parar" : "Tocar");
    }

    // ---------- ações no ponto do cursor ----------

    /** Lista {rótulo, Runnable}: alimenta o menu de ações do TalkBack e o diálogo do toque longo. */
    /** Lista fixa, como a do clipe. */
    private java.util.List<Object[]> acoesFonte() {
        java.util.List<Object[]> as = new java.util.ArrayList<>();
        as.add(new Object[]{"Ouvir daqui", (Runnable) this::ouvirDaqui});
        as.add(new Object[]{"Marcar o começo do trecho aqui", (Runnable) () -> enviar("marcarA")});
        as.add(new Object[]{"Marcar o fim do trecho aqui", (Runnable) () -> enviar("marcarB")});
        as.add(new Object[]{"Ouvir o trecho marcado", (Runnable) this::ouvirTrecho});
        as.add(new Object[]{"Copiar o trecho marcado, para colar numa faixa", (Runnable) () -> enviar("copiar")});
        as.add(new Object[]{"Desfazer a última ação", (Runnable) () -> enviar("desfazer")});
        as.add(new Object[]{"Fechar o cursor e voltar ao projeto", (Runnable) this::finish});
        return as;
    }

    private java.util.List<Object[]> acoes() {
        if (modoFonte) return acoesFonte();
        if (modoClipe) return acoesClipe();
        java.util.List<Object[]> as = new java.util.ArrayList<>();
        as.add(new Object[]{"Ouvir daqui", (Runnable) this::ouvirDaqui});
        as.add(new Object[]{"Cortar: guardar só até aqui", (Runnable) () -> cortar(0, barra.getProgress())});
        as.add(new Object[]{"Cortar: guardar só daqui pra frente", (Runnable) () -> cortar(barra.getProgress(), duracaoMs)});
        return as;
    }

    private void menuDeAcoes() {
        java.util.List<Object[]> as = acoes();
        String[] rotulos = new String[as.size()];
        for (int k = 0; k < as.size(); k++) rotulos[k] = (String) as.get(k)[0];
        new android.app.AlertDialog.Builder(this)
                .setTitle("Ações em " + falarTempo(barra.getProgress()))
                .setItems(rotulos, (d, k) -> ((Runnable) as.get(k)[1]).run())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Corta de ini a fim (ms) pelo EstudioAudio, que guarda em audios/ e em Música/Linear Video. */
    private void cortar(long ini, long fim) {
        if (audioUri == null) return;
        if (fim - ini < 500) { dizer("Trecho curto demais pra cortar: mova o cursor primeiro.", "Trecho curto demais pra cortar."); return; }
        if (cortando) { dizer("Já estou cortando outro trecho.", "Já estou cortando outro trecho."); return; }
        cortando = true;
        dizer("Cortando de " + falarTempo(ini) + " a " + falarTempo(fim) + ".", "Cortando...");
        String opcoes;
        try { opcoes = new org.json.JSONObject().put("ini", ini).put("fim", fim).toString(); }
        catch (Exception e) { cortando = false; dizer("Não consegui montar o corte: " + e.getMessage(), "Erro no corte."); return; }
        new EstudioAudio(this).processar(audioUri.toString(), Midia.nome(this, audioUri), opcoes, new EstudioAudio.Retorno() {
            @Override public void progresso(int pct) { /* corte é rápido; sem aviso a cada passo */ }
            @Override public void pronto(String json, String erro) {
                h.post(() -> {
                    cortando = false;
                    if (erro != null && !erro.isEmpty()) { dizer("Não consegui cortar: " + erro, "Não consegui cortar: " + erro); return; }
                    dizer("Pronto. O trecho cortado está em Música, pasta Linear Video.", "Trecho cortado, em Música/Linear Video.");
                });
            }
        });
    }

    private String nomeEstado(int e) {
        if (e == Player.STATE_IDLE) return "ocioso";
        if (e == Player.STATE_BUFFERING) return "carregando";
        if (e == Player.STATE_READY) return "pronto";
        if (e == Player.STATE_ENDED) return "chegou ao fim";
        return "desconhecido";
    }

    /** Escreve na tela e fala; erro nenhum fica só no log (quem testa é cega e não abre logcat). */
    private void dizer(String falado, String escrito) {
        situacao.setText(escrito);
        situacao.announceForAccessibility(falado);
    }

    private void atualizarPosTexto(long ms) {
        long s = ms / 1000;
        posTexto.setText((s / 60) + ":" + String.format(java.util.Locale.US, "%02d", s % 60));
    }

    /** "1 minuto e 5 segundos", pro TalkBack falar — não o "1:05" que só quem enxerga lê. */
    private String falarTempo(long ms) {
        double s = Math.max(0, ms) / 1000.0;
        if (s < 59.95) {
            String n = String.format(java.util.Locale.US, "%.1f", s).replace(".0", "").replace('.', ',');
            return n + (n.equals("1") || n.startsWith("0,") ? " segundo" : " segundos");
        }
        long m = (long) (s / 60), r = Math.round(s - m * 60);
        if (r == 60) { m++; r = 0; }
        String min = m + (m == 1 ? " minuto" : " minutos");
        return r == 0 ? min : min + " e " + r + (r == 1 ? " segundo" : " segundos");
    }

    private long duracao(Uri uri) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(this, uri);
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? 0 : Long.parseLong(d);
        } catch (Exception e) { return 0; }
        finally { try { r.release(); } catch (Exception e) { /* nada */ } }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout.LayoutParams linha() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams linhaComMargem() {
        LinearLayout.LayoutParams lp = linha();
        lp.topMargin = dp(8);
        return lp;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tocando && tocador != null) { tocador.pause(); tocando = false; atualizarRotulos(); }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        soltarTocador();
        h.removeCallbacksAndMessages(null);
        if (atual == this) atual = null;
        // A página volta pro botão que abriu o cursor, com o clipe como ficou.
        if (modoClipe) { MainActivity m = MainActivity.atual; if (m != null) m.js(modoFonte ? "window.cursorFonteFechou && window.cursorFonteFechou()" : "window.cursorFechou && window.cursorFechou()"); }
    }
}

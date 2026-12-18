package br.cenafalada.app;

import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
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
import androidx.media3.common.MediaItem;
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

    private final Handler h = new Handler(Looper.getMainLooper());
    private ExoPlayer tocador;
    private Uri audioUri;
    private long duracaoMs = 0;
    private long passoMs = 1000; // fino (1s) por padrão; alterna pra 5000 (grande)
    private boolean tocando = false;
    private boolean ouvirAoMover = true;
    private final Runnable pararPreview = () -> { if (!tocando && tocador != null) tocador.pause(); };

    private TextView situacao, posTexto;
    private Button btEscolher, btTocar, btPasso, btOuvir, btMostrarBotoes, btVoltar, btAvancar;
    private SeekBar barra;
    private LinearLayout linhaBotoes;

    private final ActivityResultLauncher<String[]> escolherAudio =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> { if (uri != null) usarAudio(uri); });

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);

        int pad = dp(16);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(pad, pad, pad, pad);

        TextView titulo = new TextView(this);
        titulo.setText("Cursor nativo (protótipo)");
        titulo.setTextSize(22);
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        raiz.addView(titulo, linha());

        TextView ajuda = new TextView(this);
        ajuda.setText("Escolha um áudio e mexa no cursor pelos botões Voltar e Avançar, ou achando o controle "
                + "deslizante e passando o dedo pra cima e pra baixo. Com o áudio parado, cada passo toca um "
                + "pedacinho de onde o cursor parou. Arrastar o dedo na barra não funciona com o TalkBack ligado.");
        ajuda.setPadding(0, dp(4), 0, dp(12));
        raiz.addView(ajuda, linha());

        situacao = new TextView(this);
        situacao.setText("Nenhum áudio escolhido.");
        raiz.addView(situacao, linha());

        btEscolher = new Button(this);
        btEscolher.setText("Escolher um áudio");
        btEscolher.setOnClickListener(v -> escolherAudio.launch(new String[]{"audio/*"}));
        raiz.addView(btEscolher, linha());

        btTocar = new Button(this);
        btTocar.setText("Tocar");
        btTocar.setEnabled(false);
        btTocar.setOnClickListener(v -> alternarTocar());
        raiz.addView(btTocar, linha());

        linhaBotoes = new LinearLayout(this);
        linhaBotoes.setOrientation(LinearLayout.HORIZONTAL);
        btVoltar = new Button(this);
        btAvancar = new Button(this);
        btVoltar.setEnabled(false);
        btAvancar.setEnabled(false);
        btVoltar.setOnClickListener(v -> irPara(barra.getProgress() - passoMs, true));
        btAvancar.setOnClickListener(v -> irPara(barra.getProgress() + passoMs, true));
        LinearLayout.LayoutParams metade = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        linhaBotoes.addView(btVoltar, metade);
        linhaBotoes.addView(btAvancar, metade);
        raiz.addView(linhaBotoes, linhaComMargem());

        barra = new SeekBar(this);
        barra.setEnabled(false);
        barra.setContentDescription("Cursor");
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            // Arrastando (quem enxerga) só anda o texto: pular a cada ponto do arrasto era o que matava o som.
            @Override public void onProgressChanged(SeekBar s, int progresso, boolean doUsuario) { atualizarPosTexto(progresso); }
            @Override public void onStartTrackingTouch(SeekBar s) { /* nada */ }
            @Override public void onStopTrackingTouch(SeekBar s) { porSomNaPosicao(s.getProgress(), true); }
        });
        // Assume as ações de ajuste do TalkBack (dedo pra cima/baixo e "ajustar o valor") pra mover um passo
        // fixo, mexer no áudio e falar só o valor novo, sem repetir "controle deslizante" a cada passo.
        barra.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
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

        Button btVoltarTela = new Button(this);
        btVoltarTela.setText("Voltar");
        btVoltarTela.setOnClickListener(v -> finish());
        raiz.addView(btVoltarTela, linhaComMargem());

        atualizarRotulos();

        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(raiz);
        setContentView(rolagem);
    }

    // ---------- áudio ----------

    private void usarAudio(Uri uri) {
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) { /* só desta vez */ }
        soltarTocador();
        audioUri = uri;
        duracaoMs = duracao(uri);
        String nome = Midia.nome(this, uri);
        String erro = prepararTocador();
        barra.setMax((int) Math.max(1000, duracaoMs));
        barra.setProgress(0);
        barra.setEnabled(erro.isEmpty());
        btTocar.setEnabled(erro.isEmpty());
        btVoltar.setEnabled(erro.isEmpty());
        btAvancar.setEnabled(erro.isEmpty());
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
                    if (estado == Player.STATE_ENDED) { tocando = false; atualizarRotulos(); }
                }
            });
            novo.setMediaItem(MediaItem.fromUri(audioUri));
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
        if (falar) barra.announceForAccessibility(falarTempo(novo));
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

    private void alternarPasso() {
        passoMs = passoMs == 1000 ? 5000 : 1000;
        atualizarRotulos();
        btPasso.announceForAccessibility("Passo de " + (passoMs == 1000 ? "1 segundo" : "5 segundos") + ".");
    }

    private void atualizarRotulos() {
        String s = passoMs == 1000 ? "1 segundo" : "5 segundos";
        btVoltar.setText("Voltar " + s);
        btAvancar.setText("Avançar " + s);
        btPasso.setText("Passo: " + s + " (trocar)");
        btOuvir.setText(ouvirAoMover ? "Ouvir ao mover: sim" : "Ouvir ao mover: não");
        btMostrarBotoes.setText(linhaBotoes.getVisibility() == View.VISIBLE ? "Esconder botões de passo" : "Mostrar botões de passo");
        btTocar.setText(tocando ? "Parar" : "Tocar");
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
        long s = Math.max(0, ms) / 1000;
        long m = s / 60, r = s % 60;
        String seg = r + (r == 1 ? " segundo" : " segundos");
        if (m == 0) return seg;
        String min = m + (m == 1 ? " minuto" : " minutos");
        return r == 0 ? min : min + " e " + seg;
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
    }
}

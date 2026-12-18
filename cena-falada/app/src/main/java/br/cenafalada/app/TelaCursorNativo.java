package br.cenafalada.app;

import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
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

/**
 * Protótipo nativo do cursor de áudio (decidir o jeito de editar arrastando): tela própria, sem WebView,
 * pra comparar com o teste em HTML (web/index.html, "Teste: cursor de áudio"). Gesto esperado do TalkBack
 * no controle deslizante: dedo pra cima ou pra baixo muda o valor um passo fixo (igual brilho/volume do
 * sistema), sem precisar acertar a posição exata na tela.
 */
public class TelaCursorNativo extends ComponentActivity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer tocador;
    private Uri audioUri;
    private long duracaoMs = 0;
    private long passoMs = 1000; // fino (1s) por padrão; alterna pra 5000 (grande)
    private boolean tocando = false;

    private TextView situacao, posTexto;
    private Button btEscolher, btTocar, btPasso, btMostrarBotoes, btVoltar, btAvancar;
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
        ajuda.setText("Protótipo sem WebView. Escolha um áudio, toque em Tocar e mexa no controle deslizante: "
                + "dedo pra cima ou pra baixo muda a posição um passo fixo. Compare com o teste em HTML.");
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

        barra = new SeekBar(this);
        barra.setEnabled(false);
        barra.setContentDescription("Cursor");
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progresso, boolean doUsuario) {
                if (tocador != null) try { tocador.seekTo(progresso); } catch (Exception e) { /* nada */ }
                atualizarPosTexto(progresso);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { /* nada */ }
            @Override public void onStopTrackingTouch(SeekBar s) { /* nada */ }
        });
        // Assume o gesto de ajuste (dedo pra cima/baixo) pra mover um passo fixo e falar só o valor novo,
        // em vez de deixar o TalkBack repetir "controle deslizante" a cada passo (3.4, pedido no teste HTML).
        barra.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || acao == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                    long novo = barra.getProgress() + (acao == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? passoMs : -passoMs);
                    novo = Math.max(0, Math.min(barra.getMax(), novo));
                    barra.setProgress((int) novo);
                    barra.announceForAccessibility(falarTempo(novo));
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
        btPasso.setText("Passo: 1 segundo");
        btPasso.setOnClickListener(v -> alternarPasso());
        raiz.addView(btPasso, linhaComMargem());

        btMostrarBotoes = new Button(this);
        btMostrarBotoes.setText("Esconder botões de passo");
        btMostrarBotoes.setOnClickListener(v -> {
            boolean mostrando = linhaBotoes.getVisibility() == View.VISIBLE;
            linhaBotoes.setVisibility(mostrando ? View.GONE : View.VISIBLE);
            btMostrarBotoes.setText(mostrando ? "Mostrar botões de passo" : "Esconder botões de passo");
        });
        raiz.addView(btMostrarBotoes, linhaComMargem());

        linhaBotoes = new LinearLayout(this);
        linhaBotoes.setOrientation(LinearLayout.HORIZONTAL);
        btVoltar = new Button(this);
        btAvancar = new Button(this);
        btVoltar.setOnClickListener(v -> mover(-passoMs));
        btAvancar.setOnClickListener(v -> mover(passoMs));
        LinearLayout.LayoutParams metade = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        linhaBotoes.addView(btVoltar, metade);
        linhaBotoes.addView(btAvancar, metade);
        LinearLayout.LayoutParams lpLinha = linha();
        lpLinha.topMargin = dp(4);
        raiz.addView(linhaBotoes, lpLinha);
        atualizarRotulosPasso();

        Button btVoltarTela = new Button(this);
        btVoltarTela.setText("Voltar");
        btVoltarTela.setOnClickListener(v -> finish());
        raiz.addView(btVoltarTela, linhaComMargem());

        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(raiz);
        setContentView(rolagem);
    }

    private void usarAudio(Uri uri) {
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception e) { /* só desta vez */ }
        pararTudo();
        audioUri = uri;
        duracaoMs = duracao(uri);
        String nome = Midia.nome(this, uri);
        situacao.setText(nome + ", " + falarTempo(duracaoMs) + ".");
        barra.setMax((int) Math.max(1000, duracaoMs));
        barra.setProgress(0);
        barra.setEnabled(true);
        btTocar.setEnabled(true);
        atualizarPosTexto(0);
        situacao.announceForAccessibility("Áudio escolhido: " + nome + ", " + falarTempo(duracaoMs) + ".");
    }

    private void alternarTocar() {
        if (audioUri == null) return;
        if (tocando) { pararTudo(); return; }
        try {
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(this, audioUri);
            m.prepare();
            m.seekTo(barra.getProgress());
            m.setOnCompletionListener(mp -> pararTudo());
            m.start();
            tocador = m;
            tocando = true;
            btTocar.setText("Parar");
        } catch (Exception e) {
            situacao.announceForAccessibility("Não consegui tocar: " + e.getMessage());
        }
    }

    private void pararTudo() {
        MediaPlayer m = tocador;
        tocador = null;
        if (m != null) try { m.stop(); m.release(); } catch (Exception e) { m.release(); }
        tocando = false;
        btTocar.setText("Tocar");
    }

    private void mover(long deltaMs) {
        long novo = Math.max(0, Math.min(barra.getMax(), barra.getProgress() + deltaMs));
        barra.setProgress((int) novo);
        barra.announceForAccessibility(falarTempo(novo));
    }

    private void alternarPasso() {
        passoMs = passoMs == 1000 ? 5000 : 1000;
        btPasso.setText("Passo: " + (passoMs == 1000 ? "1 segundo" : "5 segundos"));
        atualizarRotulosPasso();
    }

    private void atualizarRotulosPasso() {
        String s = passoMs == 1000 ? "1 segundo" : "5 segundos";
        btVoltar.setText("Voltar " + s);
        btAvancar.setText("Avançar " + s);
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
    protected void onDestroy() {
        super.onDestroy();
        pararTudo();
    }
}

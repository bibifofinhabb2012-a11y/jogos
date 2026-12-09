package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * IA por cima de qualquer app, sem fundo (só a caixa de diálogo):
 *  - Compartilhar uma imagem com "Descrever com o Lançador" (ACTION_SEND image/*): descreve.
 *  - Compartilhar um texto (ACTION_SEND text/plain): explica em palavras simples.
 *  - DESCREVER_TELA / LER_TELA (bloco "Descrever a tela" nos ajustes rápidos, atalho do ícone, botão IA):
 *    pede ao Android para capturar a tela uma vez (MediaProjection), tira uma foto do que está embaixo e manda
 *    à IA. É o "circular para pesquisar" possível para quem não enxerga: a tela inteira, descrita.
 */
public class DescreverActivity extends Activity {
    static final String DESCREVER_TELA = "br.lancador.app.DESCREVER_TELA", LER_TELA = "br.lancador.app.LER_TELA";
    /** 1.5: a foto e a árvore já vieram do Ajudante (sem pedir a captura). */
    static final String DESCREVER_TELA_PRONTA = "br.lancador.app.DESCREVER_TELA_PRONTA", LER_TELA_PRONTA = "br.lancador.app.LER_TELA_PRONTA";
    private static final int PEDIR_CAPTURA = 1;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean lerTexto;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return; // girou a tela: o diálogo já foi
        Intent i = getIntent();
        String acao = i.getAction();
        boolean audio = Intent.ACTION_SEND.equals(acao) && i.getType() != null && i.getType().startsWith("audio/");
        if (audio ? IA.chaveGroq(this).isEmpty() && IA.chaveGemini(this).isEmpty() : IA.chave(this).isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Falta a chave da IA")
                    .setMessage("Para a IA funcionar, abra o Lançador Acessível: Configurações, Funções de IA, Serviço e chave (Groq ou Gemini). Os dois têm uso grátis.")
                    .setPositiveButton("Fechar", null).setOnDismissListener(x -> finish()).show();
            return;
        }
        if (Intent.ACTION_SEND.equals(acao)) {
            String tipo = i.getType() == null ? "" : i.getType();
            if (audio) {
                Uri u = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class) : i.getParcelableExtra(Intent.EXTRA_STREAM);
                if (u == null) { finish(); return; }
                String mime = getContentResolver().getType(u);
                getWindow().getDecorView().postDelayed(() -> getWindow().getDecorView().announceForAccessibility("Transcrevendo o áudio…"), 300);
                new Thread(() -> {
                    try {
                        String t = IA.transcrever(this, u, mime != null ? mime : tipo);
                        h.post(() -> Respostas.mostrarTexto(this, "Transcrição do áudio", t, this::finish));
                    } catch (Exception e) {
                        h.post(() -> erro("Não consegui transcrever: " + e.getMessage()));
                    }
                }).start();
                return;
            }
            if (tipo.startsWith("image/")) {
                Uri u = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class) : i.getParcelableExtra(Intent.EXTRA_STREAM);
                if (u == null) { finish(); return; }
                new Thread(() -> {
                    try {
                        Bitmap img = IA.imagem(this, u, 1600);
                        h.post(() -> Respostas.perguntar(this, "Descrição da imagem", img, IA.DESCREVER, "Descreva esta imagem.", this::finish));
                    } catch (Exception e) {
                        h.post(() -> erro("Não consegui abrir a imagem: " + e.getMessage()));
                    }
                }).start();
                return;
            }
            String texto = i.getStringExtra(Intent.EXTRA_TEXT);
            if (texto == null || texto.trim().isEmpty()) { finish(); return; }
            Respostas.perguntar(this, "Sobre o texto", null, IA.PERGUNTAR,
                    "Explique este texto em palavras simples e diga o mais importante primeiro:\n\n" + texto, this::finish);
            return;
        }
        if (DESCREVER_TELA_PRONTA.equals(acao) || LER_TELA_PRONTA.equals(acao)) {
            boolean ler = LER_TELA_PRONTA.equals(acao);
            Bitmap img = Ajudante.TelaGuardada.foto == null ? null : IA.reduzir(Ajudante.TelaGuardada.foto, 1600);
            String arvore = Ajudante.TelaGuardada.arvore == null ? "" : Ajudante.TelaGuardada.arvore;
            Ajudante.TelaGuardada.foto = null;
            String pedido = ler ? "Leia todo o texto desta tela de celular, em ordem."
                    : "Esta é a tela do celular agora (ignore a barra de status). Diga primeiro em que app e em que parte do app a pessoa está, "
                    + "depois o que está na tela e o que dá para fazer, com o nome dos botões como o leitor de tela fala. "
                    + "Se houver botões sem nome, diga onde estão e o que parecem fazer.\n\nElementos que o leitor de tela vê:\n" + arvore;
            if (img == null && arvore.isEmpty()) { erro("Não consegui ler a tela."); return; }
            Respostas.perguntar(this, ler ? "Texto da tela" : "O que tem na tela", img, ler ? IA.LER_TEXTO : IA.DESCREVER, pedido, this::finish);
            return;
        }
        if ((DESCREVER_TELA.equals(acao) || LER_TELA.equals(acao)) && Ajudante.ativo != null && Build.VERSION.SDK_INT >= 30) {
            // com o Ajudante ligado, nada de "Iniciar agora": esta janela sai e ele tira a foto da tela de baixo
            boolean ler = LER_TELA.equals(acao);
            Ajudante a = Ajudante.ativo;
            finish();
            overridePendingTransition(0, 0);
            new Handler(Looper.getMainLooper()).postDelayed(() -> a.descreverTela(ler), 450);
            return;
        }
        if (DESCREVER_TELA.equals(acao) || LER_TELA.equals(acao)) {
            lerTexto = LER_TELA.equals(acao);
            MediaProjectionManager mp = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            Intent pedido = Build.VERSION.SDK_INT >= 34
                    ? mp.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) // tela inteira, sem escolher app
                    : mp.createScreenCaptureIntent();
            try { startActivityForResult(pedido, PEDIR_CAPTURA); }
            catch (Exception e) { erro("Este celular não deixou capturar a tela."); }
            return;
        }
        finish();
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != PEDIR_CAPTURA) return;
        if (resultado != RESULT_OK || dados == null) { finish(); return; }
        CapturaServico.aoCapturar = (img, erro) -> h.post(() -> {
            if (img == null) { erro(erro == null ? "Não consegui capturar a tela." : erro); return; }
            Respostas.perguntar(this, lerTexto ? "Texto da tela" : "Descrição da tela", img,
                    lerTexto ? IA.LER_TEXTO : IA.DESCREVER,
                    lerTexto ? "Leia todo o texto desta tela de celular." : "Esta é a tela do celular agora (ignore a barra de status no topo). Descreva o que está nela.",
                    this::finish);
        });
        Intent s = new Intent(this, CapturaServico.class).putExtra("resultado", resultado).putExtra("dados", dados);
        try { startForegroundService(s); }
        catch (Exception e) { erro("Não consegui começar a captura: " + e.getMessage()); }
    }

    private void erro(String m) {
        new AlertDialog.Builder(this).setTitle("Não deu certo").setMessage(m).setPositiveButton("Fechar", null)
                .setOnDismissListener(x -> finish()).show();
    }
}

package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Janela de resposta da IA: "Pensando…" enquanto a IA (Gemini ou Groq) responde, depois o texto (o leitor de tela lê, e dá para
 * passar linha por linha), com Copiar, Perguntar mais (sobre a mesma imagem, lembrando a conversa) e Fechar.
 * Serve para o lançador, para o "Descrever com o Lançador" (compartilhar) e para "Descrever a tela".
 */
class Respostas {
    interface AoFechar { void fechou(); }

    private static final Handler H = new Handler(Looper.getMainLooper());

    static void perguntar(Activity a, String titulo, Bitmap imagem, String instrucoes, String pedido, AoFechar aoFechar) {
        List<String> conversa = new ArrayList<>();
        conversa.add("Pedido: " + pedido);
        rodar(a, titulo, imagem, instrucoes, conversa, aoFechar);
    }

    /** Mostra um texto pronto (como a transcrição de um áudio); Perguntar mais conversa com a IA sobre ele. */
    static void mostrarTexto(Activity a, String titulo, String texto, AoFechar aoFechar) {
        List<String> conversa = new ArrayList<>();
        conversa.add(titulo + ": " + texto);
        mostrar(a, titulo, texto, null, IA.PERGUNTAR, conversa, aoFechar);
    }

    private static int dp(Context c, float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics())); }

    private static void rodar(Activity a, String titulo, Bitmap imagem, String instrucoes, List<String> conversa, AoFechar aoFechar) {
        ProgressBar roda = new ProgressBar(a);
        roda.setIndeterminate(true);
        roda.setContentDescription("Pensando");
        FrameLayout f = new FrameLayout(a);
        f.setPadding(dp(a, 24), dp(a, 16), dp(a, 24), dp(a, 16));
        f.addView(roda);
        AlertDialog espera = new AlertDialog.Builder(a).setTitle("Pensando…").setView(f).setCancelable(true).create();
        final boolean[] cancelado = {false};
        espera.setOnCancelListener(x -> { cancelado[0] = true; if (aoFechar != null) aoFechar.fechou(); });
        espera.show();
        a.getWindow().getDecorView().announceForAccessibility(imagem != null ? "Mandando a imagem para a IA. Pode levar alguns segundos." : "Perguntando à IA.");
        new Thread(() -> {
            String texto, erro = null;
            try {
                List<Object> partes = new ArrayList<>();
                if (imagem != null) partes.add(IA.reduzir(imagem, 1280));
                partes.add(String.join("\n\n", conversa));
                texto = IA.perguntar(a, partes, instrucoes);
            } catch (Exception e) { texto = null; erro = e.getMessage(); }
            final String t = texto, er = erro;
            H.post(() -> {
                if (a.isFinishing() || cancelado[0]) return;
                try { espera.dismiss(); } catch (Exception e) { /* já fechou */ }
                if (t == null) {
                    new AlertDialog.Builder(a).setTitle("Não deu certo").setMessage(er == null ? "Erro desconhecido." : er)
                            .setPositiveButton("Fechar", null)
                            .setOnDismissListener(x -> { if (aoFechar != null) aoFechar.fechou(); }).show();
                    return;
                }
                conversa.add("Resposta: " + t);
                mostrar(a, titulo, t, imagem, instrucoes, conversa, aoFechar);
            });
        }).start();
    }

    /**
     * 2.7: grava o texto em áudio na pasta Música, Lançador. Com a voz do Gemini ou do ElevenLabs escolhida para a assistente,
     * usa ela; senão, a voz do Android (o mecanismo de voz do celular, como o Orfeu). Pode enviar depois.
     */
    static void salvarAudio(Activity a, String texto, boolean enviar, View avisar) {
        avisar.announceForAccessibility("Gravando o áudio.");
        java.io.File pasta = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "Lançador");
        String nome = "Resposta " + new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss", java.util.Locale.ROOT).format(new java.util.Date()) + ".wav";
        java.io.File f = new java.io.File(pasta, nome);
        String v = Persona.voz(a);
        Runnable pronto = () -> H.post(() -> {
            if (!f.exists() || f.length() < 100) { avisar.announceForAccessibility("Não consegui gravar o áudio. Libere o acesso aos arquivos em Configurações, Permissões."); return; }
            avisar.announceForAccessibility("Áudio salvo em Música, Lançador.");
            if (enviar) {
                try {
                    android.net.Uri u = Compartilhar.uri(f);
                    a.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND).setType("audio/wav")
                            .putExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Enviar o áudio"));
                } catch (Exception e) { avisar.announceForAccessibility("Salvo, mas não deu para enviar: " + e.getMessage()); }
            }
        });
        new Thread(() -> {
            try {
                if (!pasta.isDirectory() && !pasta.mkdirs()) throw new Exception("sem pasta");
                if (v.equals("gemini") || v.equals("eleven")) {
                    byte[] pcm = Voz.limparFim(Voz.sintetizar(a, texto));
                    escreverWav(f, pcm, 24000);
                    pronto.run();
                    return;
                }
            } catch (Exception e) { /* tenta a voz do Android */ }
            final android.speech.tts.TextToSpeech[] t = new android.speech.tts.TextToSpeech[1];
            t[0] = new android.speech.tts.TextToSpeech(a.getApplicationContext(), st -> {
                if (st != android.speech.tts.TextToSpeech.SUCCESS) { pronto.run(); return; }
                t[0].setLanguage(new java.util.Locale("pt", "BR"));
                t[0].setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String id) {}
                    @Override public void onDone(String id) { pronto.run(); t[0].shutdown(); }
                    @Override public void onError(String id) { pronto.run(); t[0].shutdown(); }
                });
                String limitado = texto.length() > 3900 ? texto.substring(0, 3900) : texto;
                t[0].synthesizeToFile(limitado, null, f, "resposta");
            });
        }).start();
    }

    private static void escreverWav(java.io.File f, byte[] pcm, int taxa) throws Exception {
        try (java.io.DataOutputStream o = new java.io.DataOutputStream(new java.io.FileOutputStream(f))) {
            java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                    .putInt(taxa).putInt(taxa * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(pcm.length);
            o.write(b.array());
            o.write(pcm);
        }
    }

    private static void mostrar(Activity a, String titulo, String texto, Bitmap imagem, String instrucoes, List<String> conversa, AoFechar aoFechar) {
        TextView v = new TextView(a);
        v.setText(texto);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        v.setTextIsSelectable(true);
        v.setPadding(dp(a, 22), dp(a, 12), dp(a, 22), dp(a, 12));
        ScrollView s = new ScrollView(a);
        s.addView(v);
        final boolean[] seguindo = {false};
        AlertDialog d = new AlertDialog.Builder(a).setTitle(titulo).setView(s)
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Copiar ou salvar", null)
                .setNegativeButton("Perguntar mais", (x, k) -> {
                    seguindo[0] = true;
                    EditText e = new EditText(a);
                    e.setHint("Sua pergunta");
                    e.setContentDescription("Sua pergunta");
                    FrameLayout f = new FrameLayout(a);
                    f.setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0);
                    f.addView(e);
                    AlertDialog p = new AlertDialog.Builder(a).setTitle(imagem != null ? "Perguntar sobre a imagem" : "Perguntar mais").setView(f)
                            .setPositiveButton("Perguntar", (y, j) -> {
                                String q = e.getText().toString().trim();
                                if (q.isEmpty()) { if (aoFechar != null) aoFechar.fechou(); return; }
                                conversa.add("Nova pergunta: " + q);
                                rodar(a, titulo, imagem, instrucoes, conversa, aoFechar);
                            })
                            .setNegativeButton("Cancelar", (y, j) -> { if (aoFechar != null) aoFechar.fechou(); })
                            .create();
                    p.setOnShowListener(y -> e.requestFocus());
                    p.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
                    p.show();
                })
                .create();
        d.setOnDismissListener(x -> { if (!seguindo[0] && aoFechar != null) aoFechar.fechou(); });
        d.setOnShowListener(x -> {
            View copiar = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            // 2.7: Copiar ou Salvar em áudio (com a voz da assistente)
            copiar.setOnClickListener(y -> new AlertDialog.Builder(a).setTitle("Copiar ou salvar")
                    .setItems(new String[]{"Copiar o texto", "Salvar em áudio", "Salvar em áudio e enviar"}, (z, k) -> {
                        if (k == 0) {
                            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Resposta da IA", texto));
                            y.announceForAccessibility("Copiado.");
                        } else salvarAudio(a, texto, k == 2, y);
                    }).setNegativeButton("Fechar", null).show());
            // o leitor de tela começa pelo texto da resposta
            H.postDelayed(() -> v.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null), 300);
        });
        d.show();
    }
}

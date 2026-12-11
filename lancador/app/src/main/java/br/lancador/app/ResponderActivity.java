package br.lancador.app;

import android.content.Intent;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/**
 * Janela "Quer responder?" (1.6): a fala da assistente, as três respostas prontas, responder falando ou escrevendo,
 * ler a conversa, abrir no app ou deixar para depois. Toque ou voz: tudo com o TalkBack.
 */
public class ResponderActivity extends TelaBase {
    private static final int P_VOZ = 1;
    private String chave, fala;
    private ArrayList<String> respostas;
    private String ditado = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lerIntent(getIntent());
        fixarTitulo(Persona.nome(this));
        botaoBarra("Responder falando", this::ouvir);
        botaoBarra("Depois", this::finish);
        desenhar();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); lerIntent(i); ditado = ""; desenhar(); }

    private void lerIntent(Intent i) {
        chave = i.getStringExtra("chave");
        fala = i.getStringExtra("fala");
        respostas = i.getStringArrayListExtra("respostas");
        if (respostas == null) respostas = new ArrayList<>();
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private StatusBarNotification achar() {
        for (StatusBarNotification s : Avisos.lista()) if (s.getKey().equals(chave)) return s;
        return null;
    }

    private void desenhar() {
        limpar();
        boolean audio = Perguntador.podeAudio(this);
        android.widget.TextView t = cabecalho(fala == null ? "Mensagem nova" : fala);
        if (!ditado.isEmpty()) {
            cabecalho("Sua resposta");
            texto(ditado);
            linha("Mandar", "Mandar: " + ditado, () -> mandar(ditado), null);
            if (audio) linha("Mandar em áudio", "Mandar em áudio, na voz da " + Persona.nome(this) + ": " + ditado, () -> mandarAudio(ditado), null);
            linha("Melhorar com a IA", "Melhorar com a IA: corrige e deixa mais natural, sem mudar o sentido", this::melhorar, null);
            linha("Falar de novo", null, this::ouvir, null);
            linha("Mudar escrevendo", null, () -> pedirTexto("Sua resposta", ditado, this::mandar), null);
        } else {
            for (String r : respostas) {
                linha("Mandar: " + r, null, () -> mandar(r), null);
                if (audio) linha("Mandar em áudio: " + r, null, () -> mandarAudio(r), null);
            }
            linha("Responder falando", null, this::ouvir, null);
            linha("Escrever a resposta", null, () -> pedirTexto("Sua resposta", "", this::mandar), null);
        }
        StatusBarNotification s = achar();
        if (s != null) {
            String[] tt = ChegouActivity.textos(s);
            linha("Ler a conversa", null, () -> { cabecalho(tt[0]); focar(texto(tt[2].isEmpty() ? tt[1] : tt[2])); }, null);
            if (s.getNotification().contentIntent != null) linha("Abrir no app", null, () -> {
                try { s.getNotification().contentIntent.send(); } catch (Exception e) { falar("Não abriu."); }
                finish();
            }, null);
        }
        linha("Depois", null, this::finish, null);
        focar(t);
    }

    private void ouvir() {
        Voz.calar();
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Sua resposta");
        try { startActivityForResult(i, P_VOZ); } catch (Exception e) { pedirTexto("Sua resposta", "", this::mandar); }
    }

    @Override
    protected void onActivityResult(int p, int r, Intent d) {
        super.onActivityResult(p, r, d);
        if (p != P_VOZ || r != RESULT_OK || d == null) return;
        ArrayList<String> l = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (l == null || l.isEmpty()) return;
        ditado = l.get(0);
        // "responde que já estou chegando": tira o pedido e fica com a resposta
        ditado = ditado.replaceFirst("(?i)^(responde|responda|diz|diga|fala|fale|manda|mande)( pra ela| pra ele| pra eles)?( que| assim:?)?\\s+", "");
        if (!ditado.isEmpty()) ditado = Character.toUpperCase(ditado.charAt(0)) + ditado.substring(1);
        desenhar();
        falar("Vou mandar: " + ditado + ". Toque em Mandar.");
    }

    private void melhorar() {
        falar("Melhorando…");
        String original = ditado;
        StatusBarNotification s = achar();
        String conversa = s == null ? "" : ChegouActivity.textos(s)[2];
        rodarFora(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add("Conversa:\n" + conversa + "\n\nResposta ditada: " + original);
                String r = IA.perguntar(this, partes, "Corrija a resposta ditada (pontuação, palavras que o reconhecimento de voz errou) e deixe natural, "
                        + "no mesmo tom e sentido, em português do Brasil, como a própria pessoa escreveria. Responda só com a resposta, sem aspas.").trim();
                runOnUiThread(() -> { ditado = r; desenhar(); falar("Ficou: " + r); });
            } catch (Exception e) { runOnUiThread(() -> falar("Não deu: " + e.getMessage())); }
        });
    }

    private void mandar(String t) {
        if (Perguntador.mandar(this, chave, t)) {
            Fala.falar(this, "Mandei.", true);
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && chave != null) nm.cancel(chave.hashCode());
            finish();
        } else falar("Não consegui mandar: a mensagem já foi dispensada. Use Abrir no app.");
    }

    private void mandarAudio(String t) {
        Perguntador.mandarAudioDaChave(this, chave, t);
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && chave != null) nm.cancel(chave.hashCode());
        finish();
    }
}

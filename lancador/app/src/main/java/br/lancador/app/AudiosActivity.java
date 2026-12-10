package br.lancador.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.text.format.DateUtils;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Áudios transcritos (1.5): os do WhatsApp que o Lançador já transcreveu e os últimos que ainda não. */
public class AudiosActivity extends TelaBase {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Áudios transcritos");
        botaoBarra("Voltar", this::finish);
        botaoBarra("Ajustes", () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra("secao", "ia")));
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void desenhar() {
        limpar();
        if (!ModoIA.marcado(this, Transcricoes.LIGADO)) {
            texto("A transcrição sozinha está desligada. Ligue em Configurações, IA e assistente, O que faz sozinha, Transcrever áudios do WhatsApp.");
        }
        if (!ArquivosActivity.temAcessoTotal()) {
            texto("Para achar os áudios do WhatsApp, o Lançador precisa do Acesso a todos os arquivos.");
            linha("Dar o acesso", null, () -> startActivity(new android.content.Intent(this, ArquivosActivity.class)), null);
            return;
        }
        List<JSONObject> l = Transcricoes.lista(this);
        cabecalho("Transcritos");
        if (l.isEmpty()) texto("Nenhum ainda.");
        for (JSONObject o : l) {
            String quando = DateUtils.getRelativeTimeSpanString(o.optLong("quando"), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
            List<Object[]> as = new ArrayList<>();
            as.add(acao("Copiar o texto", () -> copiar(o.optString("texto"))));
            as.add(acao("Perguntar sobre o áudio", () -> Respostas.mostrarTexto(this, "Áudio", o.optString("texto"), null)));
            linha((o.optString("quem").isEmpty() ? "Áudio" : o.optString("quem")) + ", " + quando + ": " + o.optString("texto"), null,
                    () -> Respostas.mostrarTexto(this, "Áudio", o.optString("texto"), null), as);
        }
        cabecalho("Últimos áudios ainda sem texto");
        rodarFora(() -> {
            List<File> fs = Transcricoes.ultimosAudios(30);
            h.post(() -> {
                int n = 0;
                for (File f : fs) {
                    if (!Transcricoes.textoDe(this, f).isEmpty()) continue;
                    n++;
                    String quando = DateUtils.getRelativeTimeSpanString(f.lastModified(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
                    linha("Áudio de " + quando + ". Toque para transcrever", null, () -> {
                        falar("Transcrevendo…");
                        rodarFora(() -> {
                            try { Transcricoes.transcreverAgora(this, f, ""); h.post(() -> { falar("Pronto."); desenhar(); }); }
                            catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); }
                        });
                    }, null);
                }
                if (n == 0) texto("Nenhum.");
            });
        });
    }

    private void copiar(String t) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Áudio", t));
        falar("Copiado.");
    }
}

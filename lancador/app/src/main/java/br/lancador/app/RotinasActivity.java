package br.lancador.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Rotinas (1.5): "quando X, faça Y". A pessoa fala (ou escreve) a rotina, ouve o resumo e salva. Cada rotina pode ser
 * ligada, desligada, testada e apagada pelas ações do TalkBack.
 */
public class RotinasActivity extends TelaBase {
    private static final int P_VOZ = 1, P_PERM = 2;
    private JSONObject pendente;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Rotinas");
        botaoBarra("Nova falando", this::ouvir);
        botaoBarra("Nova escrevendo", () -> pedirTexto("Qual rotina? Por exemplo: quando eu chegar em casa, ligue o Wi-Fi e leia as mensagens", "", this::criar));
        botaoBarra("Voltar", this::finish);
        String p = getIntent().getStringExtra("pedido");
        if (p != null && !p.trim().isEmpty()) criar(p);
    }

    @Override protected void onResume() { super.onResume(); if (pendente == null) desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void ouvir() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Diga a rotina");
        try { startActivityForResult(i, P_VOZ); } catch (Exception e) { falar("Não achei o reconhecimento de voz. Use Nova escrevendo."); }
    }

    @Override
    protected void onActivityResult(int p, int r, Intent d) {
        super.onActivityResult(p, r, d);
        if (p != P_VOZ || r != RESULT_OK || d == null) return;
        ArrayList<String> l = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (l != null && !l.isEmpty()) criar(l.get(0));
    }

    private void criar(String pedido) {
        if (!IA.temTexto(this)) { falar("Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves."); return; }
        limpar();
        cabecalho("Montando a rotina");
        focar(texto(pedido));
        falar("Montando a rotina.");
        rodarFora(() -> {
            try {
                JSONObject o = Rotinas.criar(this, pedido);
                runOnUiThread(() -> mostrarPendente(o));
            } catch (Exception e) {
                runOnUiThread(() -> { desenhar(); falar("Não deu: " + e.getMessage()); });
            }
        });
    }

    private void mostrarPendente(JSONObject o) {
        pendente = o;
        limpar();
        cabecalho("Nova rotina: " + o.optString("nome"));
        android.widget.TextView t = texto(o.optString("resumo"));
        String aviso = avisoDoGatilho(o);
        if (!aviso.isEmpty()) texto(aviso);
        linha("Salvar", null, () -> {
            List<String> faltam = new ArrayList<>();
            for (String p : Rotinas.permissoes(o)) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) faltam.add(p);
            Rotinas.inserir(this, o);
            pendente = null;
            if (!faltam.isEmpty()) requestPermissions(faltam.toArray(new String[0]), P_PERM);
            desenhar();
            falar("Rotina salva." + (Ajudante.ligado(this) ? "" : " Ligue a assistente nos outros apps, em Configurações, IA e assistente, para ela funcionar com o Lançador fechado."));
        }, null);
        linha("Testar agora", null, () -> rodarFora(() -> Acoes.fazerTodas(this, o.optJSONArray("acoes"), x -> runOnUiThread(() -> falar(x)))), null);
        linha("Falar de outro jeito", null, () -> { pendente = null; ouvir(); }, null);
        linha("Cancelar", null, () -> { pendente = null; desenhar(); focarTitulo(); }, null);
        focar(t);
        falar(o.optString("resumo"));
    }

    private String avisoDoGatilho(JSONObject o) {
        JSONObject g = o.optJSONObject("gatilho");
        String t = g == null ? "" : g.optString("tipo");
        if (t.endsWith("_lugar") && Lugares.coordenadas(this, g.optString("lugar")) == null)
            return "Ainda não tem um lugar salvo com o nome " + g.optString("lugar") + ". Vá até lá e peça à assistente: salve este lugar como " + g.optString("lugar") + ".";
        if (t.endsWith("_lugar")) return "Para avisar com o Lançador fechado, deixe a localização em Permitir o tempo todo nas permissões do app.";
        if (t.equals("notificacao") && !Avisos.permitido(this)) return "Precisa do acesso às notificações (Configurações, Notificações).";
        if (t.equals("hora")) return "";
        if (!Ajudante.ligado(this)) return "Este gatilho funciona pela assistente nos outros apps. Ligue em Configurações, IA e assistente.";
        return "";
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { Gatilhos.reprogramar(this); }

    private void desenhar() {
        limpar();
        texto("Uma rotina faz coisas sozinha quando algo acontece: uma hora do dia, chegar ou sair de um lugar, conectar o fone, "
                + "o Wi-Fi ou o carregador, chegar uma mensagem de alguém, o telefone tocar. Exemplos: todo dia às 7 me diga o resumo do dia; "
                + "quando o fone conectar, ponha o volume em 60; quando chegar mensagem da Ana, leia em voz alta.");
        if (!Ajudante.ligado(this)) entrada("Ligar a assistente nos outros apps", "as rotinas precisam dele para funcionar com o Lançador fechado", () -> Ajudante.ligar(this, () -> runOnUiThread(this::desenhar)));
        List<JSONObject> l = Rotinas.lista(this);
        if (l.isEmpty()) { texto("Nenhuma rotina ainda."); return; }
        cabecalho("Suas rotinas");
        for (int k = 0; k < l.size(); k++) {
            int j = k;
            JSONObject r = l.get(k);
            boolean lig = r.optBoolean("ligada", true);
            List<Object[]> as = new ArrayList<>();
            as.add(acao(lig ? "Desligar" : "Ligar", () -> trocar(j)));
            as.add(acao("Testar agora", () -> rodarFora(() -> Acoes.fazerTodas(this, r.optJSONArray("acoes"), x -> runOnUiThread(() -> falar(x))))));
            as.add(acao("Ouvir o pedido original", () -> falar(r.optString("pedido"))));
            as.add(acao("Apagar", () -> confirmar("Apagar a rotina?", r.optString("nome"), "Apagar", () -> {
                List<JSONObject> n = Rotinas.lista(this); if (j < n.size()) n.remove(j); Rotinas.salvar(this, n); desenhar(); falar("Apagada.");
            })));
            String txt = r.optString("nome") + (lig ? "" : " (desligada)") + "\n" + r.optString("resumo");
            linha(txt, r.optString("nome") + ", " + (lig ? "ligada" : "desligada") + ". " + r.optString("resumo"), null, as);
        }
    }

    private void trocar(int j) {
        List<JSONObject> l = Rotinas.lista(this);
        if (j >= l.size()) return;
        JSONObject r = l.get(j);
        boolean lig = !r.optBoolean("ligada", true);
        try { r.put("ligada", lig); } catch (Exception e) { /* nada */ }
        Rotinas.salvar(this, l);
        desenhar();
        falar(lig ? "Ligada." : "Desligada.");
    }
}

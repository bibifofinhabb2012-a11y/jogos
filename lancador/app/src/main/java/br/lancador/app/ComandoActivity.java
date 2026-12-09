package br.lancador.app;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Falar com o Lançador (1.4): a pessoa fala (ou escreve) o que quer, a IA transforma em ações do próprio Lançador
 * (abrir app, mandar mensagem, ligar, Wi-Fi, Bluetooth, lanterna, brilho, volume, alarme, ir para uma tela, pôr app numa tela...)
 * e o Lançador faz. Perguntas comuns são respondidas na tela. Mensagens e ligações abrem prontas, e a pessoa confirma no app.
 */
public class ComandoActivity extends TelaBase {
    private static final int P_VOZ = 1, P_CONTATOS = 2;

    static final String INSTR = "Você é o comando de voz de um lançador de Android para uma pessoa cega, em português do Brasil. "
            + "Transforme o pedido em ações. Responda SÓ com um JSON: {\"fala\":\"frase curta dizendo o que vai fazer, ou a resposta se for uma pergunta\",\"acoes\":[...]}.\n"
            + Acoes.LISTA
            + "Várias ações podem vir em ordem. Se for só uma pergunta ou conversa, responda em \"fala\" e deixe \"acoes\" vazio; use a memória da pessoa quando ajudar. "
            + "Se faltar algo essencial (por exemplo, para quem mandar), pergunte em \"fala\" sem ações. Use o nome do app como aparece na lista. "
            + "Não suponha o gênero de quem fala.";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo(Persona.temNome(this) ? "Falar com " + Persona.nome(this) : "Falar com o Lançador");
        botaoBarra("Falar", this::ouvir);
        botaoBarra("Escrever", () -> pedirTexto("O que você quer?", "", this::executar));
        if (!IA.chaveGemini(this).isEmpty()) botaoBarra("Conversa ao vivo", () -> { startActivity(new Intent(this, ConversaActivity.class)); finish(); });
        botaoBarra("Fechar", this::finish);
        texto("Fale o que quer, por exemplo: abre o WhatsApp; manda mensagem para a Ana dizendo que chego às 8; liga o Bluetooth; "
                + "lanterna; volume em 60 por cento; alarme às 6 e meia; põe o Spotify na tela 2; como chego na padaria a pé. Perguntas também.");
        if (!IA.temTexto(this)) {
            texto("Falta a chave da IA. Toque em Configurações, Funções de IA, Serviço e chave.");
            linha("Abrir Serviço e chave da IA", null, () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave")), null);
            return;
        }
        String t = getIntent().getStringExtra("texto");
        if (t != null && !t.isEmpty()) executar(t);
        else if (b == null) h.postDelayed(this::ouvir, 400);
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dy != 0 || dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void ouvir() {
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "O que você quer?");
        try { startActivityForResult(i, P_VOZ); } catch (Exception e) { falar("Este celular não tem reconhecimento de voz. Use Escrever."); }
    }

    @Override
    protected void onActivityResult(int p, int r, Intent d) {
        super.onActivityResult(p, r, d);
        if (p != P_VOZ || r != RESULT_OK || d == null) return;
        ArrayList<String> l = d.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (l == null || l.isEmpty()) { falar("Não entendi. Toque em Falar."); return; }
        executar(l.get(0));
    }

    private void executar(String pedido) {
        limpar();
        cabecalho("Você disse");
        texto(pedido);
        falar("Pensando…");
        String apps = Acoes.listaDeApps(this);
        String memoria = Memoria.paraIA(this), lugares = Lugares.nomes(this);
        int telas = Dados.ler(this).telas.size();
        rodarFora(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add("Agora: " + android.text.format.DateFormat.format("EEEE, yyyy-MM-dd HH:mm", System.currentTimeMillis())
                        + ". O Lançador tem " + telas + (telas == 1 ? " tela" : " telas") + ". Shizuku " + (Privilegio.pronto() ? "ligado" : "desligado")
                        + ". Ajudante " + (Ajudante.ativo != null ? "ligado" : "desligado")
                        + ".\nApps instalados: " + apps
                        + (lugares.isEmpty() ? "" : "\nLugares salvos: " + lugares)
                        + (memoria.isEmpty() ? "" : "\nMemória da pessoa (o que ela pediu para guardar):\n" + memoria)
                        + "\n\nPedido: " + pedido);
                JSONObject o = ModoIA.json(IA.perguntar(this, partes, Persona.instrucao(this) + "\n\nAgora você recebe um pedido. " + INSTR));
                h.post(() -> fazer(o));
            } catch (Exception e) {
                h.post(() -> { cabecalho("Não deu"); focar(texto(e.getMessage() == null ? "Erro." : e.getMessage())); falar("Não deu: " + e.getMessage()); });
            }
        });
    }

    private void fazer(JSONObject o) {
        String fala = o.optString("fala");
        JSONArray a = o.optJSONArray("acoes");
        cabecalho(a == null || a.length() == 0 ? "Resposta" : "Fazendo");
        android.widget.TextView t = texto(fala.isEmpty() ? "Pronto." : fala);
        if (a == null || a.length() == 0) { focar(t); dizer(fala.isEmpty() ? "Pronto." : fala); return; }
        if (!fala.isEmpty()) dizer(fala);
        Acoes.Saida s = x -> h.post(() -> { if (isFinishing()) Fala.falar(this, x); else { focar(texto(x)); falar(x); } });
        // as ações rodam fora da linha principal (algumas perguntam à IA ou à internet)
        rodarFora(() -> {
            boolean saiu = false;
            StringBuilder problemas = new StringBuilder();
            for (int k = 0; k < a.length(); k++) {
                JSONObject x = a.optJSONObject(k);
                if (x == null) continue;
                try { saiu |= Acoes.fazer(this, x, s); } catch (Exception e) { problemas.append(e.getMessage()).append(' '); }
            }
            boolean fs = saiu;
            h.post(() -> {
                if (problemas.length() > 0) { cabecalho("Não deu certo"); focar(texto(problemas.toString().trim())); falar(problemas.toString().trim()); }
                else if (fs) h.postDelayed(this::finish, 1500);
            });
        });
    }

    /** A resposta da assistente: com a voz dela, se a pessoa escolheu uma; senão, pelo leitor de tela. */
    private void dizer(String t) { if (Persona.vozPropria(this)) Voz.dizer(this, t, true); else falar(t); }
}

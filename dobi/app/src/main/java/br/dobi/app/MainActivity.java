package br.dobi.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import android.app.Activity;

import java.util.ArrayList;
import java.util.List;

/**
 * Tela única do Dobi, em views nativas (as ações do TalkBack precisam delas).
 * Três momentos: conectar, lista de conversas e uma conversa.
 * Fala tudo pelo leitor de tela; o aviso vai por announceForAccessibility e por uma região viva.
 */
public final class MainActivity extends Activity implements Nucleo.Retorno {

    private Nucleo nucleo;
    private ScrollView raiz;
    private LinearLayout coluna;
    private TextView aviso;

    private List<Conversa> conversas = new ArrayList<>();
    private Conversa conversaAberta;

    private static final int DP = 1; // multiplicado por densidade em px()

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Visual.aplicarBarras(this);

        LinearLayout externo = new LinearLayout(this);
        externo.setOrientation(LinearLayout.VERTICAL);
        externo.setBackgroundColor(Visual.FUNDO);
        Visual.recuarBarras(externo);

        raiz = new ScrollView(this);
        raiz.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        coluna = new LinearLayout(this);
        coluna.setOrientation(LinearLayout.VERTICAL);
        coluna.setPadding(px(16), px(16), px(16), px(16));
        raiz.addView(coluna);

        aviso = new TextView(this);
        aviso.setTextColor(Visual.TEXTO_FRACO);
        aviso.setPadding(px(16), px(6), px(16), px(10));
        aviso.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        // região viva: o leitor fala quando o texto muda
        aviso.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        externo.addView(raiz);
        externo.addView(aviso);
        setContentView(externo);

        nucleo = Telegram.nucleo();
        nucleo.iniciar(this, this);
        telaConectar();
    }

    private void pedirAvisos() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    // ---------------------------------------------------------------- telas

    private void telaConectar() {
        conversaAberta = null;
        coluna.removeAllViews();
        cabecalho(Telegram.real() ? "Entrar no Telegram" : "Dobi — demonstração");

        if (!Telegram.real()) {
            texto("A conexão de verdade com o Telegram ainda está sendo feita. "
                    + "Por enquanto, isto é uma demonstração para você experimentar as telas com o leitor de tela. "
                    + "Use qualquer número e, no código, digite 12345.");
        } else {
            texto("Digite o seu número com o código do país, por exemplo +55 11 99999 9999.");
        }

        final EditText tel = campo("Número de telefone", InputType.TYPE_CLASS_PHONE);
        coluna.addView(tel);
        botao("Enviar código", () -> {
            String n = tel.getText().toString().trim();
            if (n.isEmpty()) { fala("Digite o número primeiro."); return; }
            nucleo.telefone(n);
        });
    }

    private void telaCodigo(boolean senha) {
        coluna.removeAllViews();
        cabecalho(senha ? "Senha da conta" : "Código de confirmação");
        texto(senha
                ? "A sua conta tem verificação em duas etapas. Digite a senha."
                : "Digite o código que chegou no Telegram ou por mensagem.");
        final EditText campo = campo(senha ? "Senha" : "Código",
                senha ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                        : InputType.TYPE_CLASS_NUMBER);
        coluna.addView(campo);
        botao(senha ? "Entrar" : "Confirmar", () -> {
            String v = campo.getText().toString().trim();
            if (v.isEmpty()) { fala("Digite primeiro."); return; }
            if (senha) nucleo.senha(v); else nucleo.codigo(v);
        });
        botao("Voltar", this::telaConectar);
    }

    private void telaConversas() {
        conversaAberta = null;
        coluna.removeAllViews();
        cabecalho("Conversas");
        if (conversas.isEmpty()) {
            texto("Nenhuma conversa ainda.");
        }
        for (final Conversa c : conversas) {
            Button item = new Button(this);
            item.setAllCaps(false);
            item.setText(c.nome + (c.naoLidas > 0 ? "  (" + c.naoLidas + ")" : ""));
            item.setContentDescription(c.paraLeitor() + ". Toque para abrir.");
            item.setTextColor(Visual.TEXTO);
            item.setBackground(fundoCartao());
            item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            item.setPadding(px(16), px(14), px(16), px(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = px(10);
            item.setLayoutParams(lp);
            item.setOnClickListener(v -> abrirConversa(c));
            coluna.addView(item);
        }
        botao("Atualizar", () -> nucleo.pedirConversas());
    }

    private void abrirConversa(Conversa c) {
        conversaAberta = c;
        c.naoLidas = 0;
        coluna.removeAllViews();
        cabecalho(c.nome);
        botao("Voltar para as conversas", this::telaConversas);
        texto("Carregando as mensagens…");
        nucleo.pedirMensagens(c.id);
    }

    private void mostrarMensagens(List<Mensagem> ms) {
        if (conversaAberta == null) return;
        coluna.removeAllViews();
        cabecalho(conversaAberta.nome);
        botao("Voltar para as conversas", this::telaConversas);

        for (Mensagem m : ms) {
            TextView t = new TextView(this);
            t.setText((m.minha ? "Você: " : (m.autor != null ? m.autor + ": " : "")) + m.texto
                    + "   " + m.hora() + (m.apagada ? "  (apagada, guardada)" : ""));
            t.setContentDescription(m.paraLeitor());
            t.setTextColor(Visual.TEXTO);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            t.setFocusable(true);
            t.setBackground(fundoCartao());
            t.setPadding(px(14), px(10), px(14), px(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = px(8);
            lp.gravity = m.minha ? Gravity.END : Gravity.START;
            t.setLayoutParams(lp);
            coluna.addView(t);
        }

        final EditText escrever = campo("Escrever uma mensagem", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        coluna.addView(escrever);
        final long id = conversaAberta.id;
        botao("Enviar", () -> {
            String txt = escrever.getText().toString().trim();
            if (txt.isEmpty()) { fala("Escreva algo primeiro."); return; }
            nucleo.enviarTexto(id, txt);
            escrever.setText("");
            fala("Enviada.");
        });
        botao("Gravar nota de voz", () ->
                fala("Gravar nota de voz entra na próxima etapa."));

        // rola para o fim (última mensagem)
        raiz.post(() -> raiz.fullScroll(View.FOCUS_DOWN));
    }

    // ---------------------------------------------------------------- Retorno do núcleo

    @Override public void estado(Nucleo.Estado e, String detalhe) {
        if (detalhe != null && !detalhe.isEmpty()) fala(detalhe);
        switch (e) {
            case ESPERA_TELEFONE: telaConectar(); break;
            case ESPERA_CODIGO: telaCodigo(false); break;
            case ESPERA_SENHA: telaCodigo(true); break;
            case PRONTO:
                pedirAvisos();
                ServicoConexao.ligar(this);
                nucleo.pedirConversas();
                telaConversas();
                break;
            case ERRO: fala("Deu um erro: " + detalhe); break;
            default: break;
        }
    }

    @Override public void conversas(List<Conversa> lista) {
        this.conversas = lista;
        if (conversaAberta == null && nucleo.estado() == Nucleo.Estado.PRONTO) telaConversas();
    }

    @Override public void mensagens(long conversaId, List<Mensagem> lista) {
        if (conversaAberta != null && conversaAberta.id == conversaId) mostrarMensagens(lista);
    }

    @Override public void mensagemNova(Conversa c, Mensagem m) {
        // avisa pela notificação (a Ágata lê) quando a conversa não está aberta na tela
        if (conversaAberta == null || conversaAberta.id != c.id) {
            Agata.avisarMensagem(this, c, m);
        }
    }

    // ---------------------------------------------------------------- peças da UI

    private void cabecalho(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Visual.TEXTO);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        t.setPadding(0, px(4), 0, px(12));
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        coluna.addView(t);
    }

    private void texto(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Visual.TEXTO_FRACO);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setPadding(0, 0, 0, px(12));
        coluna.addView(t);
    }

    private EditText campo(String rotulo, int tipo) {
        EditText e = new EditText(this);
        e.setHint(rotulo);
        e.setContentDescription(rotulo);
        e.setInputType(tipo);
        e.setTextColor(Visual.TEXTO);
        e.setHintTextColor(Visual.TEXTO_FRACO);
        e.setBackground(fundoCartao());
        e.setPadding(px(14), px(12), px(14), px(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(12);
        e.setLayoutParams(lp);
        return e;
    }

    private void botao(String rotulo, Runnable acao) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(rotulo);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Visual.DESTAQUE);
        g.setCornerRadius(px(14));
        b.setBackground(g);
        b.setPadding(px(16), px(14), px(16), px(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(10);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> acao.run());
        coluna.addView(b);
    }

    private GradientDrawable fundoCartao() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Visual.FUNDO_CARTAO);
        g.setCornerRadius(px(14));
        return g;
    }

    private void fala(String s) {
        aviso.setText(s);
        aviso.announceForAccessibility(s);
    }

    private int px(int dp) {
        return Math.round(dp * DP * getResources().getDisplayMetrics().density);
    }
}

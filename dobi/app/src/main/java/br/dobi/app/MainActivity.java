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
import android.media.MediaPlayer;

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

    // nota de voz
    private final Gravador gravador = new Gravador();
    private byte[] notaWav;
    private int notaSegundos;
    private MediaPlayer tocador;
    private final android.os.Handler relogio = new android.os.Handler(android.os.Looper.getMainLooper());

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

        telaEscolher();
    }

    /** Cria o núcleo conforme a escolha (rede + chave de demonstração) e começa a conectar. */
    private void iniciarNucleo() {
        Mensageiros.reiniciar();
        nucleo = Mensageiros.atual(this);
        nucleo.iniciar(this, this);
    }

    private String redeNome() { return Mensageiros.Rede.de(Config.rede(this)).nome; }
    private boolean ehWhatsapp() { return "whatsapp".equals(Config.rede(this)); }

    private void pedirAvisos() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        pedirBateria();
    }

    /** Pede, uma vez, para o Android não suspender o Dobi com a tela apagada (senão as mensagens atrasam). */
    private void pedirBateria() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isIgnoringBatteryOptimizations(getPackageName())) return;
            android.content.SharedPreferences sp = getSharedPreferences("dobi", MODE_PRIVATE);
            if (sp.getBoolean("bateriaPedida", false)) return;
            sp.edit().putBoolean("bateriaPedida", true).apply();
            fala("Vou abrir uma tela do Android. Permita o Dobi sem restrição de bateria, para as mensagens chegarem com a tela apagada.");
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable e) { /* sem a tela de bateria, segue */ }
    }

    // ---------------------------------------------------------------- telas

    /** Primeira tela: escolher o mensageiro e a chave de testar sem internet. */
    private void telaEscolher() {
        conversaAberta = null;
        coluna.removeAllViews();
        cabecalho("Dobi");
        texto("O seu mensageiro acessível. Escolha com qual conversar.");

        botao("Telegram", () -> { Config.rede(this, "telegram"); iniciarNucleo(); });
        botao("WhatsApp", () -> { Config.rede(this, "whatsapp"); iniciarNucleo(); });

        final boolean demo = Config.demo(this);
        botao((demo ? "Desligar" : "Ligar") + " testar sem internet (demonstração)", () -> {
            Config.demo(this, !demo);
            fala(!demo ? "Testar sem internet ligado. As telas funcionam sem conexão." : "Testar sem internet desligado.");
            telaEscolher();
        });
        texto(demo
                ? "Testar sem internet está LIGADO: você experimenta as telas sem conta nem conexão (no código digite 12345)."
                : "Testar sem internet está desligado.");

        botao("Pôr as chaves do Telegram (api_id e api_hash)", this::telaChaves);
    }

    /** Chaves do Telegram (my.telegram.org). Ficam só no aparelho. */
    private void telaChaves() {
        coluna.removeAllViews();
        cabecalho("Chaves do Telegram");
        texto("Crie em my.telegram.org (uma vez). Ficam guardadas só neste aparelho, nunca saem dele.");
        final EditText id = campo("api_id (só números)", InputType.TYPE_CLASS_NUMBER);
        id.setText(Config.apiId(this) == 0 ? "" : String.valueOf(Config.apiId(this)));
        coluna.addView(id);
        final EditText hash = campo("api_hash", InputType.TYPE_CLASS_TEXT);
        hash.setText(Config.apiHash(this));
        coluna.addView(hash);
        botao("Guardar", () -> {
            int i;
            try { i = Integer.parseInt(id.getText().toString().trim()); }
            catch (Exception e) { fala("O api_id é só números."); return; }
            String h = hash.getText().toString().trim();
            if (h.isEmpty()) { fala("Digite o api_hash."); return; }
            Config.chavesTelegram(this, i, h);
            fala("Chaves guardadas.");
            telaEscolher();
        });
        botao("Voltar", this::telaEscolher);
    }

    private void telaConectar() {
        conversaAberta = null;
        coluna.removeAllViews();
        boolean real = Mensageiros.real();
        cabecalho(real ? ("Entrar no " + redeNome()) : (redeNome() + " — demonstração"));

        if (ehWhatsapp() && !real) {
            texto("Isto é só uma demonstração do WhatsApp, sem conexão de verdade. Use qualquer número e, no código, digite 12345.");
        } else if (ehWhatsapp()) {
            texto("AVISO: o WhatsApp não oferece conexão oficial para conta pessoal. O Dobi entra como um aparelho conectado, "
                    + "por uma forma NÃO OFICIAL, que fere os termos do WhatsApp e pode fazer o seu número ser bloqueado. "
                    + "Se você assumiu esse risco, siga. Você vai precisar do WhatsApp oficial instalado neste aparelho.");
            texto("Digite o número do WhatsApp só com números, com o código do país e o DDD. Exemplo: 5511999999999.");
        } else if (!real) {
            texto("A conexão de verdade com o " + redeNome() + " ainda não está no app. "
                    + "Por enquanto, isto é uma demonstração para experimentar as telas com o leitor de tela. "
                    + "Use qualquer número e, no código, digite 12345.");
        } else {
            texto("Digite o seu número com o código do país, por exemplo +55 11 99999 9999.");
        }

        final EditText tel = campo("Número de telefone", InputType.TYPE_CLASS_PHONE);
        coluna.addView(tel);
        botao(ehWhatsapp() && real ? "Pedir o código de conexão" : "Enviar código", () -> {
            String n = tel.getText().toString().trim();
            if (n.isEmpty()) { fala("Digite o número primeiro."); return; }
            nucleo.telefone(n);
        });
        botao("Trocar de mensageiro", this::telaEscolher);
    }

    /** WhatsApp: mostra o código de 8 caracteres para digitar no WhatsApp oficial. */
    private void telaPareamento(String codigo) {
        coluna.removeAllViews();
        cabecalho("Código de conexão");
        String c = codigo == null ? "" : codigo.trim();
        String bonito = c.length() == 8 ? c.substring(0, 4) + "-" + c.substring(4) : c;
        StringBuilder falado = new StringBuilder();
        for (char ch : c.toCharArray()) falado.append(ch).append(", ");
        TextView t = new TextView(this);
        t.setText(bonito);
        t.setContentDescription("O código é: " + falado);
        t.setTextColor(Visual.TEXTO);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        t.setFocusable(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(10), px(20), px(10), px(20));
        coluna.addView(t);
        texto("Agora abra o WhatsApp oficial. Toque nos três pontinhos, Aparelhos conectados, Conectar um aparelho, "
                + "e escolha Conectar com número de telefone. Digite o código acima. Este aviso muda sozinho quando conectar.");
        botao("Pedir outro código", this::telaConectar);
        botao("Trocar de mensageiro", this::telaEscolher);
        t.post(() -> t.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED));
        t.requestFocus();
    }

    private void telaIniciando(String detalhe) {
        coluna.removeAllViews();
        cabecalho("Conectando");
        texto(detalhe == null || detalhe.isEmpty() ? "Iniciando. Aguarde." : detalhe);
        botao("Trocar de mensageiro", this::telaEscolher);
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
        botao("Gravar nota de voz", () -> {
            if (!nucleo.enviaAudio()) { fala("Enviar nota de voz ainda não funciona no Telegram. No WhatsApp, sim."); return; }
            comecarNota();
        });

        // rola para o fim (última mensagem)
        raiz.post(() -> raiz.fullScroll(View.FOCUS_DOWN));
    }

    // ---------------------------------------------------------------- nota de voz

    private void comecarNota() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fala("Preciso da permissão do microfone. Toque em permitir e depois em Gravar nota de voz de novo.");
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            return;
        }
        final long conversaId = conversaAberta == null ? 0 : conversaAberta.id;
        coluna.removeAllViews();
        cabecalho("Gravando");
        final TextView tempo = new TextView(this);
        tempo.setText("Gravando, 0 segundos");
        tempo.setTextColor(Visual.TEXTO);
        tempo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        tempo.setPadding(px(8), px(12), px(8), px(12));
        coluna.addView(tempo);
        botao("Parar de gravar", () -> gravador.parar());
        fala("Gravando. Toque em Parar de gravar quando terminar.");
        gravador.iniciar((wav, seg, erro) -> runOnUiThread(() -> {
            relogio.removeCallbacksAndMessages(null);
            if (erro != null) { fala(erro); if (conversaAberta != null) abrirConversa(conversaAberta); return; }
            notaWav = wav;
            notaSegundos = seg;
            telaRevisarNota(conversaId);
        }));
        // o tempo vai no texto da tela, sem falar a cada segundo (só a cada 10, para não atropelar o leitor)
        relogio.postDelayed(new Runnable() {
            @Override public void run() {
                if (!gravador.ativo()) return;
                int s = gravador.segundos();
                tempo.setText("Gravando, " + s + (s == 1 ? " segundo" : " segundos"));
                if (s > 0 && s % 10 == 0) fala(s + " segundos");
                relogio.postDelayed(this, 1000);
            }
        }, 1000);
    }

    private void telaRevisarNota(final long conversaId) {
        coluna.removeAllViews();
        cabecalho("Nota de voz gravada");
        texto("Duração: " + notaSegundos + (notaSegundos == 1 ? " segundo." : " segundos.") + " Ouça antes de enviar, se quiser.");
        botao("Ouvir", this::tocarNota);
        botao("Enviar nota de voz", () -> {
            pararTocador();
            nucleo.enviarAudio(conversaId, notaWav, notaSegundos);
            notaWav = null;
            fala("Enviando a nota de voz.");
            if (conversaAberta != null) abrirConversa(conversaAberta);
        });
        botao("Gravar de novo", () -> { pararTocador(); notaWav = null; comecarNota(); });
        botao("Descartar", () -> { pararTocador(); notaWav = null; fala("Descartada."); if (conversaAberta != null) abrirConversa(conversaAberta); });
    }

    private void tocarNota() {
        pararTocador();
        if (notaWav == null) return;
        try {
            java.io.File f = new java.io.File(getCacheDir(), "nota.wav");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(notaWav); }
            tocador = new MediaPlayer();
            tocador.setDataSource(f.getAbsolutePath());
            tocador.setOnCompletionListener(m -> fala("Fim do áudio."));
            tocador.prepare();
            tocador.start();
        } catch (Exception e) { fala("Não consegui tocar: " + e.getMessage()); }
    }

    private void pararTocador() {
        if (tocador != null) { try { tocador.release(); } catch (Throwable ignorado) { } tocador = null; }
    }

    @Override public void onRequestPermissionsResult(int codigo, String[] p, int[] r) {
        super.onRequestPermissionsResult(codigo, p, r);
        if (codigo == 2) fala(r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED
                ? "Microfone liberado. Toque em Gravar nota de voz." : "Sem o microfone não dá para gravar.");
    }

    @Override protected void onDestroy() {
        gravador.parar();
        pararTocador();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- Retorno do núcleo

    @Override public void estado(Nucleo.Estado e, String detalhe) {
        if (detalhe != null && !detalhe.isEmpty() && e != Nucleo.Estado.MOSTRA_CODIGO) fala(detalhe);
        switch (e) {
            case INICIANDO: telaIniciando(detalhe); break;
            case MOSTRA_CODIGO: telaPareamento(detalhe); break;
            case ESPERA_TELEFONE: telaConectar(); break;
            case ESPERA_CODIGO: telaCodigo(false); break;
            case ESPERA_SENHA: telaCodigo(true); break;
            case PRONTO:
                pedirAvisos();
                ServicoConexao.ligar(this);
                nucleo.pedirConversas();
                telaConversas();
                break;
            case ERRO: fala("Deu um erro: " + detalhe); telaEscolher(); break;
            case SEM_BIBLIOTECA: fala(detalhe); telaEscolher(); break;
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

    @Override public void aviso(String texto) { fala(texto); }

    @Override public void mensagemNova(Conversa c, Mensagem m) {
        if (conversaAberta != null && conversaAberta.id == c.id) nucleo.pedirMensagens(c.id);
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

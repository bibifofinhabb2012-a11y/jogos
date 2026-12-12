package br.lancador.app;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.5: uma nota do Bloco de notas braille. O texto fica num campo comum (serve qualquer teclado, até o braille do TalkBack);
 * "Escrever em braille" abre a área de seis dedos por cima da tela inteira. Os atalhos de texto valem para qualquer teclado,
 * e a Ágata corrige, melhora, resume, traduz ou continua o texto.
 */
public class NotaActivity extends TelaBase implements BrailleTeclas.Ouvinte {
    private String id;
    private EditText campo;
    private FrameLayout camada;
    private BrailleTeclas teclas;
    private TextView dica;
    private boolean numero, maiuscula, escrevendo, mudandoSozinho;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getStringExtra("id");
        if (b != null && b.getString("id") != null) id = b.getString("id");
        fixarTitulo(id == null ? "Nota nova" : "Nota");
        campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        campo.setSingleLine(false);
        campo.setMinLines(6);
        campo.setGravity(Gravity.TOP | Gravity.START);
        campo.setTextColor(Color.WHITE);
        campo.setHintTextColor(0xFFC8CCD8);
        campo.setHint("Texto da nota");
        campo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18 * Visual.escalaLetra(this));
        campo.setBackground(redondo(0x33FFFFFF, dp(16)));
        campo.setPadding(dp(14), dp(12), dp(14), dp(12));
        JSONObject n = Braille.nota(this, id);
        if (n != null) campo.setText(n.optString("texto"));
        if (b != null && b.getString("texto") != null) campo.setText(b.getString("texto"));
        campo.setSelection(campo.length());
        lista.addView(campo, new ViewGroup.LayoutParams(-1, -2));
        // atalhos de texto com qualquer teclado: ao digitar espaço, pontuação ou nova linha depois de uma abreviação
        campo.addTextChangedListener(new TextWatcher() {
            int ini, quantos;
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int antes, int depois) { ini = st; quantos = depois; }
            @Override public void afterTextChanged(Editable e) {
                if (mudandoSozinho || escrevendo || quantos != 1 || ini >= e.length()) return;
                char ch = e.charAt(ini);
                if (ch == ' ' || ch == '\n' || ",.;:!?".indexOf(ch) >= 0) {
                    mudandoSozinho = true;
                    int cresceu = Braille.expandir(NotaActivity.this, e, ini);
                    mudandoSozinho = false;
                    if (cresceu != 0) falar("Atalho trocado.");
                }
            }
        });
        linha("Escrever em braille, com seis dedos", null, this::comecarBraille, null);
        linha(Persona.nome(this) + ": corrigir, melhorar, resumir, traduzir", null, this::menuAgata, null);
        linha("Ouvir a nota", null, () -> falar(texto().isEmpty() ? "A nota está vazia." : texto()), null);
        linha("Inserir um emoji pelo nome", null, this::menuEmoji, null);
        linha("Enviar, copiar ou salvar como arquivo", null, this::menuEnviar, null);
        botaoBarra("Braille", this::comecarBraille);
        botaoBarra("Emoji", this::menuEmoji);
        botaoBarra(Persona.nome(this), this::menuAgata);
        botaoBarra("Voltar", this::finish);
        montarCamada();
        if (getIntent().getBooleanExtra("braille", false)) h.postDelayed(this::comecarBraille, 400);
        else focar(campo);
    }

    private String texto() { return campo.getText().toString(); }

    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); o.putString("id", id); o.putString("texto", texto()); }

    @Override
    protected void onPause() {
        super.onPause();
        id = Braille.guardar(this, id, texto());
        if (escrevendo) Braille.liberarToque(null, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (escrevendo) h.postDelayed(() -> Braille.liberarToque(teclas, true), 300);
    }

    @Override
    public void onBackPressed() {
        if (escrevendo) { pararBraille(); return; }
        super.onBackPressed();
    }

    // ---------------------------------------------------------------- A área de seis dedos

    private void montarCamada() {
        camada = new FrameLayout(this);
        camada.setVisibility(View.GONE);
        teclas = new BrailleTeclas(this, this);
        teclas.setContentDescription("Área de escrita em braille. Deslize dois dedos para baixo para sair.");
        camada.addView(teclas, new FrameLayout.LayoutParams(-1, -1));
        dica = new TextView(this);
        dica.setTextColor(0xFFE6E9F2);
        dica.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        dica.setPadding(dp(16), dp(10), dp(16), dp(10));
        dica.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        camada.addView(dica, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        addContentView(camada, new FrameLayout.LayoutParams(-1, -1));
        teclas.addOnLayoutChangeListener((v, l, t, r, bo, ol, ot, or, ob) -> { if (escrevendo) Braille.liberarToque(teclas, true); });
    }

    private boolean leitorLigado() {
        AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
    }

    private void comecarBraille() {
        if (leitorLigado() && (Ajudante.ativo == null || Build.VERSION.SDK_INT < 30)) {
            if (Build.VERSION.SDK_INT < 30) { falar("Escrever com seis dedos junto com o TalkBack precisa do Android 11 ou mais novo. Use o teclado braille do TalkBack no campo da nota."); return; }
            new AlertDialog.Builder(this).setTitle("Ligar " + Persona.nosOutrosApps(this) + "?")
                    .setMessage("Com o TalkBack ligado, o toque dos seis dedos só chega à nota se " + Persona.nosOutrosApps(this).toLowerCase(java.util.Locale.ROOT)
                            + " estiver ligada: é ela que pede ao Android para deixar o toque passar direto nesta área. "
                            + "Ou use o teclado braille do TalkBack no campo da nota: os atalhos e " + Persona.nome(this) + " funcionam do mesmo jeito.")
                    .setPositiveButton("Ligar", (x, k) -> Ajudante.ligar(this, null))
                    .setNegativeButton("Agora não", null).show();
            return;
        }
        escrevendo = true;
        numero = false; maiuscula = false;
        teclas.recarregar();
        ((View) rolagem.getParent()).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        camada.setVisibility(View.VISIBLE);
        if (Braille.deitar(this)) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        atualizarDica();
        h.postDelayed(() -> {
            boolean ok = Braille.liberarToque(teclas, true);
            String como = Braille.jeito(this) == 0 ? "Segure o celular deitado, com a tela para longe de você." : "Deixe o celular deitado na mesa, com a tela para cima.";
            teclas.announceForAccessibility("Escrita em braille. " + como + (leitorLigado() && !ok ? " Não consegui liberar o toque: o TalkBack pode atrapalhar." : "")
                    + " Dois dedos para baixo para sair.");
        }, 500);
    }

    private void pararBraille() {
        escrevendo = false;
        Braille.liberarToque(null, false);
        camada.setVisibility(View.GONE);
        teclas.calibrando = false;
        ((View) rolagem.getParent()).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        id = Braille.guardar(this, id, texto());
        falar("Saiu da escrita em braille. " + (texto().isEmpty() ? "A nota está vazia." : palavras() + "."));
        focar(campo);
    }

    private String palavras() {
        String t = texto().trim();
        int n = t.isEmpty() ? 0 : t.split("\\s+").length;
        return n == 1 ? "1 palavra" : n + " palavras";
    }

    private void atualizarDica() {
        String t = texto();
        String fim = t.length() > 80 ? "…" + t.substring(t.length() - 80) : t;
        dica.setText((teclas.calibrando ? "Calibrando: ponha os seis dedos na tela ao mesmo tempo.\n" : "")
                + (numero ? "[número] " : "") + (maiuscula ? "[maiúscula] " : "") + fim
                + "\nDireita: espaço · Esquerda: apagar · 2 dedos para baixo: sair · 2 dedos para cima: " + Persona.nome(this));
    }

    private void dizer(String s) { teclas.announceForAccessibility(s); }

    private void inserir(String s) {
        Editable e = campo.getText();
        int a = Math.max(0, Math.min(campo.getSelectionStart(), campo.getSelectionEnd())), z = Math.max(campo.getSelectionStart(), campo.getSelectionEnd());
        if (a < 0) a = e.length();
        if (z < a) z = a;
        e.replace(a, z, s);
        campo.setSelection(Math.min(e.length(), a + s.length()));
    }

    private int cursor() { int c = campo.getSelectionEnd(); return c < 0 ? campo.length() : c; }

    /** 2.26: inserir um emoji procurando pelo nome em português (ex.: coração, risada, joia). */
    private void menuEmoji() {
        pedirTexto("Qual emoji? (ex.: coração, risada, joia)", "", nome -> {
            java.util.List<String[]> achados = Emojis.buscar(nome);
            if (achados.isEmpty()) { falar("Não achei emoji para " + nome + "."); return; }
            if (achados.size() == 1) { inserir(achados.get(0)[0]); falar("Pus " + achados.get(0)[1] + "."); return; }
            String[] rotulos = new String[achados.size()];
            for (int i = 0; i < achados.size(); i++) rotulos[i] = achados.get(i)[1] + " " + achados.get(i)[0];
            new AlertDialog.Builder(this).setTitle("Emoji para " + nome)
                    .setItems(rotulos, (d, w) -> { inserir(achados.get(w)[0]); falar("Pus " + achados.get(w)[1] + "."); })
                    .setNegativeButton("Cancelar", null).show();
        });
    }

    @Override
    public void combinacao(int p) {
        if (p == Braille.MAIUSCULA) { maiuscula = true; Braille.somLetra(this); if (Braille.falarLetra(this)) dizer("maiúscula"); atualizarDica(); return; }
        if (p == Braille.NUMERO) { numero = true; Braille.somLetra(this); if (Braille.falarLetra(this)) dizer("número"); atualizarDica(); return; }
        char ch = Braille.traduzir(p, numero);
        if (ch == 0) {
            Braille.somErro(this);
            teclas.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT);
            dizer("Não é letra: " + Braille.nomeDosPontos(p));
            return;
        }
        if (numero && !Character.isDigit(ch) && ch != ',' && ch != '.') numero = false;
        if (maiuscula) { ch = Character.toUpperCase(ch); maiuscula = false; }
        mudandoSozinho = true;
        if (",.;:!?".indexOf(ch) >= 0 && !numero) Braille.expandir(this, campo.getText(), cursor());
        mudandoSozinho = false;
        inserir(String.valueOf(ch));
        Braille.somLetra(this);
        if (Braille.falarLetra(this)) dizer(Braille.falado(ch));
        atualizarDica();
    }

    @Override
    public void deslizou(int dedos, char lado) {
        if (dedos <= 1) {
            switch (lado) {
                case 'd': espaco(" "); return;
                case 'e': apagarLetra(); return;
                case 'c': dizer(palavraAtual().isEmpty() ? "Nada antes do cursor." : palavraAtual()); return;
                case 'b': dizer(texto().isEmpty() ? "A nota está vazia." : texto()); return;
            }
        } else if (dedos == 2) {
            switch (lado) {
                case 'd': espaco("\n"); return;
                case 'e': apagarPalavra(); return;
                case 'b': pararBraille(); return;
                case 'c': pararBraille(); h.postDelayed(this::menuAgata, 600); return;
            }
        } else {
            if (lado == 'b') { teclas.calibrando = true; atualizarDica(); dizer("Calibrar: ponha os seis dedos na tela ao mesmo tempo, onde fica confortável."); return; }
            if (lado == 'c') { dizer(texto().isEmpty() ? "Vazia." : palavras()); return; }
        }
        Braille.somErro(this);
    }

    @Override
    public void calibrou() {
        Braille.somLetra(this);
        dizer("Calibrado. Pode escrever.");
        atualizarDica();
    }

    private void espaco(String s) {
        numero = false;
        maiuscula = false;
        Editable e = campo.getText();
        String palavra = palavraAtual();
        mudandoSozinho = true;
        int cresceu = Braille.expandir(this, e, cursor());
        mudandoSozinho = false;
        if (cresceu != 0) campo.setSelection(Math.min(e.length(), cursor()));
        inserir(s);
        Braille.somEspaco(this);
        if (cresceu != 0) dizer("Atalho: " + palavraAntes());
        else if (Braille.falarPalavra(this) && !palavra.isEmpty()) dizer(palavra);
        else dizer(Braille.falado(s.charAt(0)));
        atualizarDica();
    }

    /** O que vem antes do cursor até o último espaço (a palavra que está sendo escrita). */
    private String palavraAtual() {
        String t = texto();
        int c = Math.min(cursor(), t.length()), i = c;
        while (i > 0 && !Character.isWhitespace(t.charAt(i - 1))) i--;
        return t.substring(i, c);
    }

    /** A frase do atalho que acabou de entrar (até a quebra anterior), para falar. */
    private String palavraAntes() {
        String t = texto();
        int c = Math.min(cursor(), t.length());
        int i = Math.max(0, c - 200);
        return t.substring(i, c).trim();
    }

    private void apagarLetra() {
        Editable e = campo.getText();
        int c = cursor();
        if (c <= 0) { Braille.somErro(this); dizer("Nada para apagar."); return; }
        char ch = e.charAt(c - 1);
        e.delete(c - 1, c);
        Braille.somApagar(this);
        dizer("Apagou " + Braille.falado(ch));
        atualizarDica();
    }

    private void apagarPalavra() {
        Editable e = campo.getText();
        int c = cursor(), i = c;
        while (i > 0 && Character.isWhitespace(e.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(e.charAt(i - 1))) i--;
        if (i == c) { Braille.somErro(this); dizer("Nada para apagar."); return; }
        String foi = e.subSequence(i, c).toString().trim();
        e.delete(i, c);
        Braille.somApagar(this);
        dizer("Apagou " + foi);
        atualizarDica();
    }

    // ---------------------------------------------------------------- Ágata

    private void menuAgata() {
        if (texto().trim().isEmpty()) { falar("Escreva alguma coisa primeiro."); return; }
        if (!IA.temTexto(this)) { falar("Precisa de uma chave de IA, em " + IA.CAMINHO_CHAVES + "."); return; }
        List<Object[]> op = new ArrayList<>();
        op.add(acao("Corrigir a escrita", () -> pedirIA("Corrija a ortografia, a acentuação e a pontuação deste texto em português do Brasil, sem mudar o sentido nem o jeito de falar. Devolva só o texto corrigido.")));
        op.add(acao("Deixar mais claro", () -> pedirIA("Reescreva este texto para ficar mais claro e bem escrito, no mesmo tom, em português do Brasil. Devolva só o texto.")));
        op.add(acao("Deixar mais formal", () -> pedirIA("Reescreva este texto num tom mais formal e educado, em português do Brasil. Devolva só o texto.")));
        op.add(acao("Resumir", () -> pedirIA("Resuma este texto em poucas frases, em português do Brasil. Devolva só o resumo.")));
        op.add(acao("Continuar escrevendo", () -> pedirIA("Continue este texto com mais uma ou duas frases no mesmo tom, em português do Brasil. Devolva o texto inteiro, já com a continuação.")));
        op.add(acao("Traduzir para o inglês", () -> pedirIA("Traduza este texto para o inglês. Devolva só a tradução.")));
        op.add(acao("Traduzir para o espanhol", () -> pedirIA("Traduza este texto para o espanhol. Devolva só a tradução.")));
        op.add(acao("Pedir outra coisa", () -> pedirTexto("O que " + Persona.nome(this) + " deve fazer com a nota?", "", t ->
                pedirIA(t + ". Responda em português do Brasil, salvo se o pedido for outro idioma. Devolva só o texto pedido."))));
        menu(Persona.nome(this), op);
    }

    private void pedirIA(String instrucao) {
        String t = texto();
        falar(Persona.nome(this) + " está trabalhando.");
        rodarFora(() -> {
            String r;
            try {
                List<Object> partes = new ArrayList<>();
                partes.add(instrucao + "\n\nTexto:\n" + t);
                r = IA.perguntar(this, partes, "Você ajuda uma pessoa cega a escrever notas. Não use markdown, asteriscos nem listas com símbolos.").trim();
            } catch (Exception e) { r = null; String m = e.getMessage(); h.post(() -> falar("Não deu: " + m)); return; }
            String fr = r;
            h.post(() -> mostrarResposta(fr));
        });
    }

    private void mostrarResposta(String r) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this).setTitle(Persona.nome(this) + " sugere").setMessage(r)
                .setPositiveButton("Trocar o texto", (x, k) -> { campo.setText(r); campo.setSelection(campo.length()); id = Braille.guardar(this, id, texto()); falar("Texto trocado."); })
                .setNeutralButton("Pôr no fim", (x, k) -> { campo.append("\n" + r); id = Braille.guardar(this, id, texto()); falar("Posto no fim."); })
                .setNegativeButton("Cancelar", null).show();
    }

    // ---------------------------------------------------------------- Enviar

    private void menuEnviar() {
        if (texto().trim().isEmpty()) { falar("A nota está vazia."); return; }
        List<Object[]> op = new ArrayList<>();
        op.add(acao("Enviar pelo WhatsApp", () -> enviar(texto(), "com.whatsapp")));
        op.add(acao("Enviar por outro app", () -> enviar(texto(), null)));
        op.add(acao("Copiar", () -> copiar(this, texto())));
        op.add(acao("Salvar como arquivo de texto", () -> falar(salvarArquivo(this, texto()))));
        menu("Enviar a nota", op);
    }

    private void enviar(String t, String pacote) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t);
        if (pacote != null) {
            try { startActivity(new Intent(i).setPackage(pacote)); return; } catch (Exception e) { /* sem WhatsApp: escolher */ }
        }
        startActivity(Intent.createChooser(i, "Enviar a nota"));
    }

    static void copiar(android.content.Context c, String t) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Nota", t));
        android.widget.Toast.makeText(c, "Copiado.", android.widget.Toast.LENGTH_SHORT).show();
    }

    /** Salva em Documentos, pasta Notas braille: dá para abrir no computador pela conexão dos Arquivos. */
    static String salvarArquivo(android.content.Context c, String t) {
        try {
            java.io.File pasta = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "Notas braille");
            if (!pasta.isDirectory() && !pasta.mkdirs()) throw new Exception("sem acesso aos arquivos");
            String nome = t.trim().split("\n")[0].replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
            if (nome.length() > 40) nome = nome.substring(0, 40).trim();
            if (nome.isEmpty()) nome = "nota";
            java.io.File f = new java.io.File(pasta, nome + ".txt");
            for (int k = 2; f.exists(); k++) f = new java.io.File(pasta, nome + " " + k + ".txt");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(t.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            return "Salvo em Documentos, Notas braille, " + f.getName() + ".";
        } catch (Exception e) {
            return "Não consegui salvar: " + e.getMessage() + ". Libere o acesso aos arquivos em Configurações, Permissões.";
        }
    }
}

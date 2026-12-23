package br.aventuras.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import br.aventuras.app.motor.Acao;
import br.aventuras.app.motor.Jogo;
import br.aventuras.app.motor.Partida;
import br.aventuras.app.motor.Resposta;
import br.aventuras.app.motor.Roteiro;

/** A tela do jogo: o texto do lugar e os vários jeitos de dar o comando. */
public class JogoActivity extends TelaBase implements Movimento.Ouvinte {
    private static final int OUVIR = 1;
    private static final int BASE_ACAO = 0x7E000000;

    private Partida partida;
    private String id;
    private TextView pontos, resposta;
    private EditText campo;
    private Button enviar;
    private Cena cena;
    private LinearLayout simNao, opcoes;
    private View novaPartida, voltar;
    /** Nomes das opções mostradas, para só refazer os botões quando mudarem. */
    private String opcoesNaTela = "";
    private Button inclinar;
    private Sons sons;
    private Movimento movimento;
    private MediaSession sessao;
    private TextToSpeech leitor;
    private boolean leitorPronto, segurando, alternado, naFrente;
    /** Ajustes que mudam o que a tela mostra; se mudarem, ela é refeita. */
    private String controles = "";

    @Override protected void onCreate(Bundle b) {
        id = getIntent().getStringExtra("jogo");
        try {
            partida = Guarda.abreAutomatico(this, id);
        } catch (IOException e) {
            super.onCreate(b);
            return;
        }
        sons = new Sons(this);
        movimento = new Movimento(this, this);
        super.onCreate(b);
        setTitle(partida.jogo.titulo());
        boolean nova = b == null && getIntent().getBooleanExtra("nova", false);
        h.postDelayed(() -> diz(partida.ultima()), 900);
        if (nova && id.equals("pirata")) sons.efeitos(Collections.singletonList("navio"), 0, 0);
    }

    // ---------------------------------------------------------------- tela

    private String controlesAgora() {
        StringBuilder s = new StringBuilder();
        for (String n : new String[]{Ajustes.VOZ, Ajustes.BOTAO_ACOES, Ajustes.BUSSOLA, Ajustes.INCLINAR, Ajustes.DESENHO}) {
            s.append(Ajustes.liga(this, n) ? '1' : '0');
        }
        return s.toString();
    }

    @Override protected void desenha() {
        controles = controlesAgora();
        if (partida == null) {
            titulo("Não consegui abrir a partida");
            texto("O arquivo da partida automática não abriu. Volte e comece outra, ou abra um ponto salvo.");
            return;
        }
        titulo("");
        pontos = texto("");
        pontos.setTextSize(Math.max(15, tema.letra - 4));
        cena = null;
        if (Ajustes.liga(this, Ajustes.DESENHO)) {
            cena = new Cena(this);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130));
            p.topMargin = dp(8);
            tela.addView(cena, p);
        }
        resposta = texto("");
        resposta.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
        resposta.setPadding(dp(14), dp(12), dp(14), dp(12));
        resposta.setBackground(caixa(tema.claro ? 0x55FFFFFF : 0x55000000, tema.borda, 1));
        resposta.setAccessibilityDelegate(acoesDoLugar);
        opcoes = new LinearLayout(this);
        opcoes.setOrientation(LinearLayout.VERTICAL);
        opcoesNaTela = "";
        poe(opcoes);
        campo = new EditText(this);
        campo.setTextSize(tema.letra);
        campo.setTextColor(tema.texto);
        campo.setHintTextColor(tema.texto & 0xB0FFFFFF);
        campo.setSingleLine(true);
        campo.setMinHeight(dp(56));
        campo.setPadding(dp(14), dp(8), dp(14), dp(8));
        campo.setBackground(caixa(tema.claro ? 0x88FFFFFF : 0x44000000, tema.borda, 2));
        campo.setOnEditorActionListener((v, a, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            envia();
            return true;
        });
        poe(campo);
        enviar = botaoSolto("Enviar", this::envia);
        if (Ajustes.liga(this, Ajustes.VOZ)) linha(enviar, botaoSolto("Falar o comando", this::ouve));
        else poe(enviar);
        simNao = linha(botaoSolto("Sim", () -> manda("sim")), botaoSolto("Não", () -> manda("não")));
        novaPartida = linha(botaoSolto("Jogar de novo", this::deNovo), botaoSolto("Pontos salvos", this::salvos));
        voltar = botao("Voltar uma escolha", this::voltaEscolha);
        Button repetir = botaoSolto("Repetir", this::repete);
        if (Ajustes.liga(this, Ajustes.BOTAO_ACOES)) linha(repetir, botaoSolto("Ações daqui", this::menuDeAcoes));
        else poe(repetir);
        boolean roteiro = partida.jogo instanceof Roteiro, direcoes = partida.jogo.temBussola();
        if (!roteiro) linha(botaoSolto("Olhar", () -> manda("olhar")), botaoSolto("Inventário", () -> manda("inventário")));
        if (direcoes && Ajustes.liga(this, Ajustes.BUSSOLA)) bussola();
        inclinar = null;
        if (direcoes && Ajustes.liga(this, Ajustes.INCLINAR) && movimento.existe()) botaoInclinar();
        secao("Partida");
        linha(botaoSolto("Salvar", this::salva), botaoSolto("Pontos salvos", this::salvos));
        Button diario = botaoSolto(ehAventura() ? "Diário e finais" : "Diário", () -> abre(DiarioActivity.class));
        if (roteiro) poe(diario);
        else linha(diario, botaoSolto("Pontuação", () -> manda("pontos")));
        linha(botaoSolto("Ajustes", () -> abre(AjustesActivity.class)), botaoSolto("Ajuda", () -> abre(AjudaActivity.class)));
        atualiza();
    }

    private void abre(Class<? extends Activity> c) {
        startActivity(new Intent(this, c).putExtra("jogo", id));
    }

    private void atualiza() {
        Jogo j = partida.jogo;
        titulo.setText(j.lugar());
        pontos.setText(j.maximo() == 0 ? j.titulo() : j.titulo() + ". " + j.pontos() + " de " + j.maximo() + " pontos.");
        pontos.setVisibility(j.lugar().equals(j.titulo()) ? View.GONE : View.VISIBLE);
        mostraOpcoes();
        voltar.setVisibility(ehAventura() && !Ajustes.classico(this) && partida.podeVoltar() ? View.VISIBLE : View.GONE);
        if (j instanceof Roteiro && !((Roteiro) j).padrao().isEmpty()) campo.setText(((Roteiro) j).padrao());
        resposta.setText(partida.ultima());
        if (cena != null) cena.mostra(j.ambiente());
        simNao.setVisibility(j.espera() == Jogo.Espera.SIM_NAO && !j.acabou() ? View.VISIBLE : View.GONE);
        novaPartida.setVisibility(j.acabou() ? View.VISIBLE : View.GONE);
        campo.setEnabled(!j.acabou());
        enviar.setEnabled(!j.acabou());
        boolean numero = j.espera() == Jogo.Espera.NUMERO;
        campo.setHint(j.acabou() ? "A partida acabou" : numero ? "Resposta, em graus" : j.espera() == Jogo.Espera.COMANDO ? "Comando" : j.espera() == Jogo.Espera.TECLA ? "Opção" : "Resposta");
        int tipo = numero ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_TEXT;
        if (campo.getInputType() != tipo) campo.setInputType(tipo);
        campo.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    }

    private boolean ehAventura() {
        return partida.jogo instanceof Roteiro && ((Roteiro) partida.jogo).aventura();
    }

    /** Nos roteiros que esperam uma tecla, cada tecla vira um botão com nome. */
    private void mostraOpcoes() {
        Jogo j = partida.jogo;
        List<Acao> l = j.espera() == Jogo.Espera.TECLA ? j.acoes() : new ArrayList<>();
        boolean bussola = j.temBussola() && Ajustes.liga(this, Ajustes.BUSSOLA);
        StringBuilder s = new StringBuilder();
        for (Acao a : l) s.append(a.comando).append(a.rotulo).append('\n');
        if (s.toString().equals(opcoesNaTela)) return;
        opcoesNaTela = s.toString();
        opcoes.removeAllViews();
        for (Acao a : l) {
            if (bussola && a.comando.matches("#0#(72|75|77|80)")) continue;
            Button b = botaoSolto(rotulo(a), () -> escolheOpcao(a.comando));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = dp(8);
            opcoes.addView(b, p);
        }
    }

    /** Se os botões mudaram, o que tinha o foco sumiu: o foco vai para o texto, que então é lido. */
    private void escolheOpcao(String comando) {
        String antes = opcoesNaTela;
        calado = true;
        String fala = manda(comando);
        calado = false;
        if (antes.equals(opcoesNaTela)) diz(fala);
        else mostraResposta(fala);
    }

    private void mostraResposta(String fala) {
        AccessibilityManager a = getSystemService(AccessibilityManager.class);
        if (a != null && a.isTouchExplorationEnabled()) focar(resposta);
        else diz(fala);
    }

    private void voltaEscolha() {
        Resposta r = partida.volta();
        String fala = "Voltou uma escolha.\n" + r.texto + guarda();
        atualiza();
        sons.efeitos(Collections.singletonList("passos_atras"), 0, 0);
        rolagem.post(() -> rolagem.smoothScrollTo(0, 0));
        mostraResposta(fala);
    }

    private void deNovo() {
        partida = Partida.nova(id, System.nanoTime());
        String fala = partida.ultima() + guarda();
        atualiza();
        sons.ambiente(partida.jogo.ambiente());
        rolagem.post(() -> rolagem.smoothScrollTo(0, 0));
        mostraResposta(fala);
    }

    private String guarda() {
        try {
            Guarda.automatico(this, partida);
            return "";
        } catch (IOException e) {
            return "\nAtenção: não consegui guardar a partida. " + e.getMessage();
        }
    }

    // ---------------------------------------------------------------- comandos

    private boolean calado;

    private void envia() {
        String t = campo.getText().toString().trim();
        campo.setText("");
        manda(t);
    }

    private String manda(String comando) {
        if (partida == null) return "";
        if (partida.jogo.acabou()) {
            diz("A partida acabou. Toque em Jogar de novo ou abra um ponto salvo.");
            return "";
        }
        Resposta r = partida.comando(comando);
        String aviso = guarda() + finalNovo();
        atualiza();
        Direcao d = Ajustes.liga(this, Ajustes.LADO) ? Direcao.doComando(comando) : null;
        boolean facil = Ajustes.liga(this, Ajustes.FACIL) && (r.mudouDeLugar || Jogo.simples(comando).startsWith("olhar"));
        sons.efeitos(semArquivos(r.sons), d == null ? 0 : d.lado, facil ? partida.jogo.salaIgual() : 0);
        sons.ambiente(partida.jogo.ambiente());
        rolagem.post(() -> rolagem.smoothScrollTo(0, 0));
        if (!calado) diz(r.texto + aviso);
        return r.texto + aviso;
    }

    private String finalNovo() {
        if (!ehAventura()) return "";
        Roteiro r = (Roteiro) partida.jogo;
        String f = r.finalAgora();
        if (f.isEmpty() || !Roteiros.anotaFinal(this, id, f)) return "";
        String s = "Final novo encontrado: " + Roteiros.finaisAchados(this, id).size() + " de " + r.finais().size() + ".";
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show();
        return "\n" + s;
    }

    /** Toca os sons que vieram ao lado do roteiro e devolve os do próprio app. */
    private List<String> semArquivos(List<String> nomes) {
        List<String> r = new ArrayList<>();
        for (String n : nomes) {
            if (!n.startsWith("arquivo:")) {
                r.add(n);
                continue;
            }
            java.io.File f = Roteiros.som(this, id, n.substring(8));
            if (f == null || !Ajustes.liga(this, Ajustes.EFEITOS)) continue;
            try {
                android.media.MediaPlayer m = new android.media.MediaPlayer();
                m.setOnCompletionListener(android.media.MediaPlayer::release);
                m.setDataSource(f.getPath());
                m.prepare();
                float v = Ajustes.numero(this, "volumeEfeitos") / 10f;
                m.setVolume(v, v);
                m.start();
            } catch (IOException | RuntimeException e) {
                // som em formato que o Android não toca: o texto continua
            }
        }
        return r;
    }

    private void repete() {
        if (partida != null) diz(partida.ultima());
    }

    /** Pelo leitor de tela, se houver; senão, pela voz do celular, se a pessoa quiser. */
    private void diz(String s) {
        AccessibilityManager a = getSystemService(AccessibilityManager.class);
        if (a != null && a.isTouchExplorationEnabled()) {
            falar(s);
        } else if (leitor != null && leitorPronto) {
            leitor.speak(s, TextToSpeech.QUEUE_FLUSH, null, "resposta");
        }
    }

    private void ouve() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            startActivityForResult(i, OUVIR);
        } catch (ActivityNotFoundException e) {
            diz("Este celular não tem reconhecimento de fala instalado.");
        }
    }

    @Override protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != OUVIR) return;
        ArrayList<String> l = dados == null ? null : dados.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        // espera a tela voltar, senão o leitor fala por cima da resposta
        h.postDelayed(() -> {
            if (resultado != RESULT_OK || l == null || l.isEmpty()) diz("Não ouvi nenhum comando.");
            else manda(l.get(0));
        }, 700);
    }

    private void menuDeAcoes() {
        List<Acao> l = partida.jogo.acoes();
        if (l.isEmpty()) {
            diz("Nada de especial para fazer aqui.");
            return;
        }
        String[] nomes = new String[l.size()];
        for (int i = 0; i < nomes.length; i++) nomes[i] = rotulo(l.get(i));
        dialogo().setTitle("Ações daqui").setItems(nomes, (d, i) -> h.postDelayed(() -> manda(l.get(i).comando), 400))
                .setNegativeButton("Fechar", null).show();
    }

    private static String rotulo(Acao a) {
        return a.rotulo.substring(0, 1).toUpperCase(Locale.ROOT) + a.rotulo.substring(1);
    }

    private final View.AccessibilityDelegate acoesDoLugar = new View.AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(v, info);
            if (partida == null || !Ajustes.liga(JogoActivity.this, Ajustes.ACOES)) return;
            List<Acao> l = partida.jogo.acoes();
            for (int i = 0; i < l.size(); i++) info.addAction(new AccessibilityAction(BASE_ACAO + i, l.get(i).rotulo));
        }

        @Override public boolean performAccessibilityAction(View v, int a, Bundle b) {
            int i = a - BASE_ACAO;
            if (i < 0 || i > 1000) return super.performAccessibilityAction(v, a, b);
            List<Acao> l = partida.jogo.acoes();
            if (i >= l.size()) return false;
            String c = l.get(i).comando;
            h.postDelayed(() -> manda(c), 300);
            return true;
        }
    };

    // ---------------------------------------------------------------- bússola e inclinar

    private void bussola() {
        secao("Bússola");
        boolean diagonais = partida.jogo.temDiagonais();
        fileira(diagonais ? Direcao.NOROESTE : null, Direcao.NORTE, diagonais ? Direcao.NORDESTE : null);
        fileira(Direcao.OESTE, null, Direcao.LESTE);
        fileira(diagonais ? Direcao.SUDOESTE : null, Direcao.SUL, diagonais ? Direcao.SUDESTE : null);
        if (partida.jogo.temCimaBaixo()) fileira(Direcao.CIMA, Direcao.BAIXO);
    }

    private void fileira(Direcao... ds) {
        View[] v = new View[ds.length];
        for (int i = 0; i < ds.length; i++) {
            if (ds[i] == null) {
                v[i] = new View(this);
                v[i].setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            } else {
                v[i] = botaoDirecao(ds[i]);
            }
        }
        linha(v);
    }

    private Button botaoDirecao(Direcao d) {
        Button b = new Button(this) {
            /** O leitor de tela pôs o foco aqui: a direção vibra antes de a pessoa decidir. */
            @Override public boolean performAccessibilityAction(int a, Bundle x) {
                boolean r = super.performAccessibilityAction(a, x);
                if (r && a == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) sente(d);
                return r;
            }
        };
        enfeita(b, d.nome);
        b.setTextSize(Math.min(20, tema.letra));
        b.setPadding(dp(2), dp(4), dp(2), dp(4));
        b.setMinHeight(dp(84));
        b.setOnClickListener(v -> {
            AccessibilityManager a = getSystemService(AccessibilityManager.class);
            if (a == null || !a.isTouchExplorationEnabled()) d.vibra(this);
            manda(d.comando());
        });
        return b;
    }

    private void sente(Direcao d) {
        d.vibra(this);
        if (Ajustes.liga(this, Ajustes.LADO)) sons.efeitos(Collections.singletonList("lanterna"), d.lado, 0);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void botaoInclinar() {
        secao("Inclinar");
        inclinar = botaoSolto("Segure e incline", this::alternaInclinar);
        inclinar.setMinHeight(dp(84));
        inclinar.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (alternado) return false; // o segundo toque do modo de dois toques é tratado como clique
                    segurando = true;
                    rolagem.requestDisallowInterceptTouchEvent(true);
                    v.setPressed(true);
                    comecaInclinar();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!segurando) return false;
                    segurando = false;
                    v.setPressed(false);
                    acabaInclinar(e.getEventTime() - e.getDownTime() < 350);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (!segurando) return false;
                    segurando = false;
                    v.setPressed(false);
                    movimento.acabaInclinar();
                    return true;
                default:
                    return segurando;
            }
        });
        poe(inclinar);
    }

    private void comecaInclinar() {
        movimento.comecaInclinar(partida.jogo.temDiagonais());
    }

    private void acabaInclinar(boolean toqueCurto) {
        Direcao d = movimento.acabaInclinar();
        if (d != null) manda(d.comando());
        else if (toqueCurto) alternaInclinar();
        else diz("No meio. Não andei.");
    }

    /** Sem segurar: um toque começa, outro anda. */
    private void alternaInclinar() {
        if (alternado) {
            alternado = false;
            inclinar.setText("Segure e incline");
            Direcao d = movimento.acabaInclinar();
            if (d != null) manda(d.comando());
            else diz("No meio. Não andei.");
            return;
        }
        alternado = true;
        inclinar.setText("Andar para onde inclinei");
        comecaInclinar();
        diz("Incline e toque de novo.");
    }

    @Override public void inclinou(Direcao d) {
        if (d == null) {
            diz("Meio");
            return;
        }
        sente(d);
        diz(d.nome);
    }

    @Override public void sacudiu() {
        if (Ajustes.liga(this, Ajustes.SACUDIR)) repete();
    }

    // ---------------------------------------------------------------- fone

    private void ligaFone() {
        if (sessao != null || !Ajustes.liga(this, Ajustes.FONE)) return;
        sessao = new MediaSession(this, "Aventuras");
        sessao.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() {
                repete();
            }

            @Override public void onPause() {
                repete();
            }

            @Override public void onSkipToNext() {
                ouve();
            }

            @Override public void onSkipToPrevious() {
                manda("olhar");
            }
        });
        sessao.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1)
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS).build());
        sessao.setActive(true);
    }

    private void desligaFone() {
        if (sessao == null) return;
        sessao.setActive(false);
        sessao.release();
        sessao = null;
    }

    @Override public boolean onKeyDown(int tecla, KeyEvent e) {
        if (partida != null && Ajustes.liga(this, Ajustes.FONE)) {
            switch (tecla) {
                case KeyEvent.KEYCODE_HEADSETHOOK: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
                    if (e.getRepeatCount() == 0) repete();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    if (e.getRepeatCount() == 0) ouve();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    if (e.getRepeatCount() == 0) manda("olhar");
                    return true;
                default:
            }
        }
        return super.onKeyDown(tecla, e);
    }

    // ---------------------------------------------------------------- salvar

    private void salva() {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint("Nome do ponto salvo");
        e.setText(partida.jogo.lugar());
        e.selectAll();
        dialogo().setTitle("Salvar este ponto").setView(e).setPositiveButton("Salvar", (d, w) -> {
            String nome = e.getText().toString().trim();
            String r;
            try {
                Guarda.salva(this, partida, nome.isEmpty() ? partida.jogo.lugar() : nome);
                r = "Ponto salvo.";
            } catch (IOException x) {
                r = "Não consegui salvar. " + x.getMessage();
            }
            String fala = r;
            h.postDelayed(() -> diz(fala), 500);
            android.widget.Toast.makeText(this, r, android.widget.Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Cancelar", null).show();
    }

    private void salvos() {
        abre(SalvosActivity.class);
    }

    // ---------------------------------------------------------------- vida da tela

    @Override protected void onResume() {
        super.onResume();
        naFrente = true;
        if (partida == null) return;
        if (!controlesAgora().equals(controles)) monta();
        sons.ambiente(partida.jogo.ambiente());
        if (Ajustes.liga(this, Ajustes.SACUDIR) || Ajustes.liga(this, Ajustes.INCLINAR)) movimento.liga();
        ligaFone();
        if (Ajustes.liga(this, Ajustes.LER) && leitor == null) {
            leitor = new TextToSpeech(this, s -> {
                leitorPronto = s == TextToSpeech.SUCCESS;
                if (leitorPronto && leitor != null) {
                    leitor.setLanguage(Locale.forLanguageTag("pt-BR"));
                    if (naFrente) diz(partida.ultima());
                }
            });
        }
    }

    @Override protected void onPause() {
        naFrente = false;
        if (partida != null) {
            sons.pausa();
            movimento.desliga();
            segurando = false;
            if (alternado) {
                alternado = false;
                inclinar.setText("Segure e incline");
            }
            desligaFone();
            if (leitor != null) {
                leitor.shutdown();
                leitor = null;
                leitorPronto = false;
            }
        }
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (sons != null) sons.fecha();
        super.onDestroy();
    }
}

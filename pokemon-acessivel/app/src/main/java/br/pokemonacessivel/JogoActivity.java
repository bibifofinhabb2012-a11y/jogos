package br.pokemonacessivel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.SoundPool;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.os.Build;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

public class JogoActivity extends Activity {
    // bits do mGBA
    static final int A = 1, B = 2, SELECT = 4, START = 8, DIREITA = 16, ESQUERDA = 32,
            CIMA = 64, BAIXO = 128, R = 256, L = 512;
    private static final int TOQUE = 10, FOLGA = 6; // quadros apertado e solto a cada toque do leitor de tela

    /** O que pode ser ligado a um botão do controle ou do teclado. */
    private static final String[][] CONTROLES = {
            {"Cima", "t64"}, {"Baixo", "t128"}, {"Esquerda", "t32"}, {"Direita", "t16"},
            {"A", "t1"}, {"B", "t2"}, {"L", "t512"}, {"R", "t256"}, {"Start", "t8"}, {"Select", "t4"},
            {"Item anterior", "cJ"}, {"Item atual", "cK"}, {"Próximo item", "cL"}, {"Caminho", "cP"},
            {"Ir até lá", "cir"}, {"Onde estou", "cM"}, {"Ler texto", "cT"}, {"Repetir a fala", "repetir"},
            {"Pausar", "pausar"}, {"Acelerar", "acelerar"}};

    private final ConcurrentLinkedQueue<Runnable> pedidos = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Integer> toques = new ConcurrentLinkedQueue<>();
    private volatile int segurando, rapidez = 1;
    private volatile boolean rodando, pausado;
    private Thread linha;
    private File base, rom, pontos;
    private View imagem;
    private Painel painel;
    private TextView ultima;
    private Bitmap quadro;
    private Ajustes aj;
    private Fala fala;
    private Sons sons;
    private TelaSonora sonora; // tela com voz própria, só com o TalkBack desligado
    private ModoVoz modoVoz;
    private volatile boolean emMenu; // menu do app aberto: o jogo espera
    private SoundPool efeitos;
    private Vibrator vibrador;
    private final Map<String, Integer> carregados = new HashMap<>();
    private final StringBuilder historico = new StringBuilder();
    private String ultimaFala = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(getIntent().getStringExtra("nome"));
        Relatorio.etapa(this, "abrindo " + getIntent().getStringExtra("rom"));
        base = new File(getFilesDir(), "p");
        rom = new File(base, "jogos/" + getIntent().getStringExtra("rom"));
        pontos = new File(getFilesDir(), "pontos/" + rom.getName());
        pontos.mkdirs();
        File antigo = new File(getFilesDir(), rom.getName() + ".ponto");
        if (antigo.isFile()) antigo.renameTo(new File(pontos, "Ponto da versão anterior"));
        boolean gba = rom.getName().endsWith(".gba");
        quadro = Bitmap.createBitmap(gba ? 240 : 160, gba ? 160 : 144, Bitmap.Config.ARGB_8888);
        aj = new Ajustes(this);
        vibrador = getSystemService(Vibrator.class);
        fala = new Fala(this, aj);
        sons = new Sons(this);
        efeitos = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build();
        carregarSons(new File(base, "lua/sounds"));
        if (aj.deitado) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        montar();
        getSystemService(AccessibilityManager.class).addTouchExplorationStateChangeListener(trocaDeLeitor);
        comando("batalha " + (aj.batalha ? "sim" : "nao"));
    }

    /** Ligar ou desligar o TalkBack com o jogo aberto troca a tela na hora. */
    private final AccessibilityManager.TouchExplorationStateChangeListener trocaDeLeitor = ligado -> {
        if ((sonora != null) != comVozPropria()) montar();
    };

    private void carregarSons(File d) {
        File[] f = d.listFiles();
        if (f == null) return;
        for (File x : f) {
            if (x.isDirectory()) carregarSons(x);
            else if (x.getName().endsWith(".wav")) carregados.put(x.getAbsolutePath(), efeitos.load(x.getAbsolutePath(), 1));
        }
    }

    // ---- tela

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        montar();
    }

    private void montar() {
        Visual.contraste = aj.contraste;
        int fundo = aj.contraste ? 0xff000000 : Visual.FUNDO;
        boolean deitado = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        imagem = new Imagem();
        imagem.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ultima = new TextView(this);
        ultima.setTextColor(Visual.AMARELO);
        ultima.setTextSize(aj.grandes ? 19 : 15);
        ultima.setMaxLines(3);
        ultima.setText(ultimaFala.isEmpty() ? "Carregando." : ultimaFala);
        ultima.setPadding(16, 8, 16, 8);
        if (comVozPropria()) {
            montarSonora();
            return;
        }
        if (sonora != null && Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            getWindow().getInsetsController().show(WindowInsets.Type.systemBars());
        }
        sonora = null;
        modoVoz = null;
        emMenu = false;

        LinearLayout visor = new LinearLayout(this);
        visor.setOrientation(LinearLayout.VERTICAL);
        LinearLayout lado = new LinearLayout(this); // o que se toca
        lado.setOrientation(LinearLayout.VERTICAL);
        if (deitado) visor.addView(imagem, new LinearLayout.LayoutParams(-1, 0, 1));
        else visor.addView(imagem, new LinearLayout.LayoutParams(-1, -2));
        visor.addView(ultima);
        if (aj.classico) {
            painel = null;
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            botoes(c);
            ScrollView s = new ScrollView(this);
            s.addView(c);
            lado.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            painel = new Painel(this);
            lado.addView(painel.vista, new LinearLayout.LayoutParams(-1, 0, 1));
            lado.addView(painel.barra(), new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout tela = new LinearLayout(this);
        tela.setBackgroundColor(fundo);
        tela.setOrientation(deitado ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (deitado) {
            tela.addView(visor, new LinearLayout.LayoutParams(0, -1, 3));
            tela.addView(lado, new LinearLayout.LayoutParams(0, -1, 2));
        } else {
            tela.addView(visor, new LinearLayout.LayoutParams(-1, -2));
            tela.addView(lado, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        Visual.margens(tela);
        setContentView(tela);
    }

    private boolean comVozPropria() {
        return aj.propria && !leitorLigado();
    }

    private void montarSonora() {
        painel = null;
        emMenu = false;
        segurando = 0;
        sonora = new TelaSonora(this, sons, new TelaSonora.Saida() {
            public void falar(String s) {
                ultimaFala = s;
                sonora.legenda(s);
                fala.dizer(s, true, true);
            }

            public void emMenu(boolean sim) {
                emMenu = sim;
                if (sim) segurando = 0;
            }

            public void voltarSemLista() {
                menu();
            }

            public void repetir() {
                JogoActivity.this.repetir();
            }

            public void maisOpcoes() {
                menu();
            }
        });
        sonora.imagem(quadro);
        sonora.joystick(aj.joystick);
        sonora.legenda(ultimaFala);
        modoVoz = new ModoVoz(this, sonora);
        sonora.jogo(modoVoz);
        imagem = sonora;
        Visual.margens(sonora);
        setContentView(sonora);
        telaCheia();
        sonora.legenda("Voz própria. Toque com três dedos para Mais opções.");
        fala.dizer("Voz própria. Toque com três dedos para Mais opções.", true, false);
    }

    /** Sem as barras do sistema, para os gestos não saírem do app. */
    private void telaCheia() {
        if (Build.VERSION.SDK_INT < 30) return;
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (sonora != null && sonora.emMenu()) sonora.voltar();
        else if (sonora != null) menu();
        else super.onBackPressed();
    }

    void segurar(int bit, boolean sim) {
        if (sim) segurando |= bit;
        else segurando &= ~bit;
    }

    /** Um aperto de botão, sempre de uma casa só. */
    void toque(int bit) {
        comando("parar");
        toques.add(bit);
    }

    /** A tela do jogo, ampliada em múltiplos inteiros para ficar nítida, como num emulador. */
    private final class Imagem extends View {
        private final Paint tinta = new Paint();
        private final Rect alvo = new Rect();

        Imagem() {
            super(JogoActivity.this);
            tinta.setFilterBitmap(false);
        }

        @Override
        protected void onMeasure(int l, int a) {
            int largura = MeasureSpec.getSize(l);
            if (MeasureSpec.getMode(a) == MeasureSpec.EXACTLY) {
                setMeasuredDimension(largura, MeasureSpec.getSize(a));
            } else {
                int vezes = Math.max(1, largura / quadro.getWidth());
                setMeasuredDimension(largura, vezes * quadro.getHeight());
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = quadro.getWidth(), h = quadro.getHeight();
            int vezes = Math.max(1, Math.min(getWidth() / w, getHeight() / h));
            int x = (getWidth() - w * vezes) / 2, y = (getHeight() - h * vezes) / 2;
            alvo.set(x, y, x + w * vezes, y + h * vezes);
            c.drawBitmap(quadro, null, alvo, tinta);
        }
    }

    private void botoes(LinearLayout tela) {
        linha(tela, tecla("L", L), tecla("Cima", CIMA), tecla("R", R));
        linha(tela, tecla("Esquerda", ESQUERDA), tecla("Baixo", BAIXO), tecla("Direita", DIREITA));
        linha(tela, tecla("Select", SELECT), tecla("Start", START), tecla("B", B), tecla("A", A));
        Button atual = leitor("Item atual", "K");
        acoes(atual, new String[]{"Ir até lá", "Caminho", "Renomear item", "Próximo filtro", "Filtro anterior"},
                new Runnable[]{() -> comando("ir"), () -> comando("P"), () -> renomear("K shift"),
                        () -> comando("L shift"), () -> comando("J shift")});
        linha(tela, leitor("Item anterior", "J"), atual, leitor("Próximo item", "L"));
        Button onde = leitor("Onde estou", "M");
        acoes(onde, new String[]{"Posição", "Renomear este mapa"},
                new Runnable[]{() -> comando("Y"), () -> renomear("M shift")});
        linha(tela, leitor("Caminho", "P"), leitor("Ir até lá", "ir"), onde);
        Button repetir = Visual.botao(this, "Repetir", Visual.VERDE);
        repetir.setOnClickListener(v -> falar(ultimaFala));
        acoesDoRepetir(repetir);
        Button mais = Visual.botao(this, "Mais opções", Visual.VERDE);
        mais.setOnClickListener(v -> menu());
        linha(tela, leitor("Ler texto", "T"), repetir, mais);
    }

    void acoesDoRepetir(View repetir) {
        acoes(repetir, new String[]{"Últimas falas", "Pausar ou continuar", "Acelerar"},
                new Runnable[]{this::falas, this::pausar, this::acelerar});
    }

    void linha(LinearLayout tela, Button... botoes) {
        LinearLayout l = new LinearLayout(this);
        for (Button b : botoes) {
            if (aj.grandes) b.setTextSize(19);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            int m = Visual.dp(this, 3);
            p.setMargins(m, m, m, m);
            l.addView(b, p);
        }
        tela.addView(l, new LinearLayout.LayoutParams(-1, Visual.dp(this, aj.grandes ? 70 : 56)));
    }

    /** Entradas no menu de ações do TalkBack. */
    static void acoes(View v, String[] nomes, Runnable[] fazer) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View h, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(h, info);
                for (int i = 0; i < nomes.length; i++) {
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x01000000 + i, nomes[i]));
                }
            }

            @Override
            public boolean performAccessibilityAction(View h, int acao, Bundle args) {
                int i = acao - 0x01000000;
                if (i >= 0 && i < fazer.length) {
                    fazer[i].run();
                    return true;
                }
                return super.performAccessibilityAction(h, acao, args);
            }
        });
    }

    /** Com o dedo, segura enquanto encostar; com o TalkBack, dois toques dão um aperto. */
    Button tecla(String nome, int bit) {
        Button b = Visual.botao(this, nome, bit == A || bit == B ? Visual.VERMELHO : Visual.AZUL);
        b.setOnClickListener(v -> apertar(bit));
        b.setOnTouchListener((v, e) -> {
            int acao = e.getActionMasked();
            if (acao == MotionEvent.ACTION_DOWN) {
                comando("parar");
                segurando |= bit;
                v.setPressed(true);
            } else if (acao == MotionEvent.ACTION_UP || acao == MotionEvent.ACTION_CANCEL) {
                segurando &= ~bit;
                v.setPressed(false);
            }
            return true;
        });
        return b;
    }

    /** Um toque: direção anda o número de casas escolhido; o resto é um aperto. */
    void apertar(int bit) {
        String dir = bit == CIMA ? "cima" : bit == BAIXO ? "baixo" : bit == ESQUERDA ? "esquerda"
                : bit == DIREITA ? "direita" : null;
        if (dir != null && aj.passos > 1) {
            comando("andar " + dir + " " + aj.passos);
        } else {
            comando("parar");
            toques.add(bit);
        }
    }

    private Button leitor(String nome, String teclas) {
        Button b = Visual.botao(this, nome, Visual.VERDE);
        b.setOnClickListener(v -> comando(teclas));
        return b;
    }

    void repetir() {
        if (usaVozDoApp()) fala.dizer(ultimaFala, true, true);
        else falar(ultimaFala);
    }

    boolean grandes() {
        return aj.grandes;
    }

    boolean gba() {
        return rom.getName().toLowerCase(Locale.ROOT).endsWith(".gba");
    }

    String jogo() {
        return rom.getName();
    }

    Ajustes ajustes() {
        return aj;
    }

    void comando(String teclas) {
        boolean calado = teclas.startsWith("batalha") || teclas.startsWith("destino ") || teclas.startsWith("nome ")
                || teclas.equals("parar") || teclas.equals("mapas") || teclas.equals("itens");
        if (usaVozDoApp() && !calado) fala.calar();
        pedidos.add(() -> Nucleo.comando(teclas));
    }

    // ---- menus

    void lista(String titulo, List<String> nomes, List<Runnable> fazer) {
        if (sonora != null) {
            sonora.abrir(new TelaSonora.Lista(titulo, nomes, fazer, 1));
            return;
        }
        new AlertDialog.Builder(this).setTitle(titulo)
                .setItems(nomes.toArray(new String[0]), (d, i) -> fazer.get(i).run())
                .setNegativeButton("Fechar", null).show();
    }

    private static void item(List<String> n, List<Runnable> f, String nome, Runnable r) {
        n.add(nome);
        f.add(r);
    }

    void menu() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, pausado ? "Continuar o jogo" : "Pausar o jogo", this::pausar);
        item(n, f, "Velocidade do jogo: " + rapidez + " vez" + (rapidez > 1 ? "es" : ""), this::acelerar);
        item(n, f, "Salvar um ponto", this::salvarPonto);
        item(n, f, "Voltar a um ponto", () -> escolherPonto(false));
        item(n, f, "Apagar um ponto", () -> escolherPonto(true));
        item(n, f, "Comandos do leitor", this::menuLeitor);
        item(n, f, "Botões Start, Select, L e R", this::menuBotoes);
        item(n, f, "Ajustes de jogo", this::menuJogo);
        item(n, f, "Base de dados do jogo, para ROM traduzida", this::menuBase);
        item(n, f, "Voz", this::menuVoz);
        item(n, f, "Aparência", this::menuAparencia);
        item(n, f, "Controle físico ou teclado", this::menuControle);
        item(n, f, "Últimas falas", this::falas);
        item(n, f, "Ajuda", this::ajuda);
        lista("Mais opções", n, f);
    }

    /** O Shift+0 do computador: diz ao leitor de qual jogo e de qual idioma são os dados desta ROM. */
    private void menuBase() {
        String[][] jogos = rom.getName().endsWith(".gba")
                ? new String[][]{{"firered", "Fire Red"}, {"leafgreen", "Leaf Green"}, {"emerald", "Esmeralda"}}
                : new String[][]{{"crystal", "Cristal"}, {"gold", "Ouro"}, {"silver", "Prata"},
                        {"red_blue", "Vermelho e Azul"}, {"yellow", "Amarelo"}};
        String[][] idiomas = {{"pt-br", "português"}, {"es", "espanhol"}, {"en", "inglês"}, {"fr", "francês"},
                {"it", "italiano"}, {"de", "alemão"}};
        String atual = aj.p.getString("base_" + rom.getName(), "");
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, "Automática, a recomendada" + (atual.isEmpty() ? ", em uso" : ""), () -> trocarBase(""));
        for (String[] j : jogos) {
            for (String[] i : idiomas) {
                if (!new File(base, "lua/game/" + j[0] + "/" + i[0] + "/memory.lua").isFile()) continue;
                String valor = j[0] + " " + i[0];
                item(n, f, j[1] + ", " + i[1] + (valor.equals(atual) ? ", em uso" : ""), () -> trocarBase(valor));
            }
        }
        lista("Base de dados", n, f);
    }

    private void trocarBase(String valor) {
        aj.p.edit().putString("base_" + rom.getName(), valor).apply();
        if (sonora != null) {
            lista("Base trocada. Vale quando o jogo abrir de novo.",
                    Arrays.asList("Fechar o jogo", "Depois"), Arrays.<Runnable>asList(this::finish, () -> { }));
            return;
        }
        new AlertDialog.Builder(this).setTitle("Base trocada")
                .setMessage("Vale quando o jogo abrir de novo.")
                .setPositiveButton("Fechar o jogo", (d, i) -> finish())
                .setNegativeButton("Depois", null).show();
    }

    private void menuBotoes() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, "Start", () -> apertar(START));
        item(n, f, "Select", () -> apertar(SELECT));
        item(n, f, "L", () -> apertar(L));
        item(n, f, "R", () -> apertar(R));
        lista("Botões do jogo", n, f);
    }

    private void menuLeitor() {
        String[][] c = {{"Ir até lá", "ir"}, {"Caminho", "P"}, {"Onde estou", "M"}, {"Ler texto", "T"},
                {"Posição", "Y"}, {"Item anterior", "J"}, {"Item atual", "K"}, {"Próximo item", "L"},
                {"Filtro anterior", "J shift"}, {"Próximo filtro", "L shift"}, {"Vida do inimigo", "H"},
                {"Minha vida", "H shift"}, {"Caminhos usando golpes de campo", "P shift"},
                {"Câmera para a esquerda", "D"}, {"Câmera para a direita", "G"}, {"Câmera para cima", "R"},
                {"Câmera para baixo", "V"}, {"Câmera volta ao personagem", "F"}, {"Caminho até a câmera", "F shift"}};
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        for (String[] x : c) item(n, f, x[0], () -> comando(x[1]));
        item(n, f, "Renomear o item atual", () -> renomear("K shift"));
        item(n, f, "Renomear este mapa", () -> renomear("M shift"));
        lista("Comandos do leitor", n, f);
    }

    private static String sim(boolean b) {
        return b ? "ligado" : "desligado";
    }

    private void menuJogo() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, aj.classico ? "Tela: controle clássico. Trocar para a tela por momentos"
                : "Tela: por momentos. Trocar para o controle clássico", () -> {
            aj.classico = !aj.classico;
            aj.guardar();
            montar();
        });
        item(n, f, "Casas por toque na direção: " + aj.passos, () -> {
            aj.passos = aj.passos == 1 ? 3 : aj.passos == 3 ? 5 : 1;
            aj.guardar();
            aviso("Cada toque anda " + aj.passos + ".");
        });
        item(n, f, "Falar a vida na batalha: " + sim(aj.batalha), () -> {
            aj.batalha = !aj.batalha;
            aj.guardar();
            comando("batalha " + (aj.batalha ? "sim" : "nao"));
            aviso("Vida na batalha: " + sim(aj.batalha) + ".");
        });
        item(n, f, "Vibrar em passos e paredes: " + sim(aj.vibrar), () -> {
            aj.vibrar = !aj.vibrar;
            aj.guardar();
            aviso("Vibração: " + sim(aj.vibrar) + ".");
        });
        item(n, f, "Modo com voz própria, com o TalkBack desligado: " + sim(aj.propria), () -> {
            aj.propria = !aj.propria;
            aj.guardar();
            if (aj.propria && leitorLigado()) {
                texto("Voz própria", "Ligado. Para usar, desligue o TalkBack com o atalho do Android: segure os dois "
                        + "botões de volume por 3 segundos. O atalho precisa ser ativado uma vez nos ajustes de "
                        + "acessibilidade.");
            } else {
                aviso("Voz própria: " + sim(aj.propria) + ".");
                montar();
            }
        });
        item(n, f, "Joystick na tela, no modo com voz própria: " + sim(aj.joystick), () -> {
            aj.joystick = !aj.joystick;
            aj.guardar();
            if (sonora != null) sonora.joystick(aj.joystick);
            aviso("Joystick: " + sim(aj.joystick) + ".");
        });
        item(n, f, "Som do jogo: " + sim(aj.comSom), () -> {
            aj.comSom = !aj.comSom;
            aj.guardar();
            aviso("Som do jogo: " + sim(aj.comSom) + ".");
        });
        lista("Ajustes de jogo", n, f);
    }

    private void menuVoz() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, aj.vozDoApp ? "Falando com a voz do app. Trocar para o TalkBack" : "Falando pelo TalkBack. Trocar para a voz do app", () -> {
            aj.vozDoApp = !aj.vozDoApp;
            aj.guardar();
            aviso(aj.vozDoApp ? "Voz do app." : "Voz do TalkBack.");
        });
        item(n, f, "Mecanismo da voz do app", () -> {
            List<String> mn = new ArrayList<>();
            List<Runnable> mf = new ArrayList<>();
            for (TextToSpeech.EngineInfo e : fala.motores()) {
                item(mn, mf, e.label, () -> {
                    aj.motorVoz = e.name;
                    aj.vozNome = null;
                    aj.guardar();
                    fala.abrir();
                    fala.dizer("Este é o mecanismo escolhido.", true, true);
                });
            }
            lista("Mecanismo", mn, mf);
        });
        item(n, f, "Escolher a voz do mecanismo", () -> {
            List<String> vn = new ArrayList<>();
            List<Runnable> vf = new ArrayList<>();
            item(vn, vf, "Voz padrão" + (aj.vozNome == null ? ", em uso" : ""), () -> trocarVoz(null));
            for (String v : fala.vozes()) item(vn, vf, v + (v.equals(aj.vozNome) ? ", em uso" : ""), () -> trocarVoz(v));
            lista("Voz", vn, vf);
        });
        item(n, f, "Voz do app mais rápida", () -> ajustarVoz(0.2f, 0));
        item(n, f, "Voz do app mais devagar", () -> ajustarVoz(-0.2f, 0));
        item(n, f, "Voz do app mais aguda", () -> ajustarVoz(0, 0.1f));
        item(n, f, "Voz do app mais grave", () -> ajustarVoz(0, -0.1f));
        lista("Voz", n, f);
    }

    private void trocarVoz(String nome) {
        aj.vozNome = nome;
        aj.guardar();
        if (sonora != null) sonora.manter(); // para experimentar uma voz atrás da outra
        fala.dizer("Esta é a voz escolhida.", true, true);
    }

    private void ajustarVoz(float rapida, float tom) {
        aj.velocidadeVoz = Math.max(0.6f, Math.min(4f, aj.velocidadeVoz + rapida));
        aj.tomVoz = Math.max(0.5f, Math.min(2f, aj.tomVoz + tom));
        aj.guardar();
        fala.aplicar();
        if (sonora != null) sonora.manter();
        aviso(rapida != 0 ? "Velocidade da voz: " + Math.round(aj.velocidadeVoz * 100) + " por cento."
                : "Tom da voz: " + Math.round(aj.tomVoz * 100) + " por cento.");
    }

    private void menuAparencia() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, "Botões grandes: " + sim(aj.grandes), () -> {
            aj.grandes = !aj.grandes;
            aj.guardar();
            montar();
        });
        item(n, f, "Alto contraste: " + sim(aj.contraste), () -> {
            aj.contraste = !aj.contraste;
            aj.guardar();
            montar();
        });
        item(n, f, "Tela deitada: " + sim(aj.deitado), () -> {
            aj.deitado = !aj.deitado;
            aj.guardar();
            setRequestedOrientation(aj.deitado ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        });
        lista("Aparência", n, f);
    }

    private String nomeDaTecla(String acao) {
        for (Map.Entry<String, ?> e : aj.p.getAll().entrySet()) {
            if (e.getKey().startsWith("tecla_") && acao.equals(e.getValue())) {
                return ", em " + KeyEvent.keyCodeToString(Integer.parseInt(e.getKey().substring(6)))
                        .replace("KEYCODE_", "").replace('_', ' ').toLowerCase(Locale.ROOT);
            }
        }
        return "";
    }

    private void menuControle() {
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        item(n, f, "Voltar ao mapeamento padrão", () -> {
            for (String k : aj.p.getAll().keySet()) if (k.startsWith("tecla_")) aj.p.edit().remove(k).apply();
            aviso("Mapeamento padrão.");
        });
        for (String[] c : CONTROLES) item(n, f, c[0] + nomeDaTecla(c[1]), () -> mapear(c[0], c[1]));
        lista("Escolha o que mudar", n, f);
    }

    private void mapear(String nome, String acao) {
        if (sonora != null) {
            aviso("Para mapear controle, ligue o TalkBack.");
            return;
        }
        AlertDialog d = new AlertDialog.Builder(this).setTitle(nome)
                .setMessage("Aperte agora o botão do controle ou a tecla.").setNegativeButton("Cancelar", null).create();
        d.setOnKeyListener((dl, codigo, e) -> {
            if (codigo == KeyEvent.KEYCODE_BACK || e.getAction() != KeyEvent.ACTION_DOWN) return false;
            for (Map.Entry<String, ?> x : aj.p.getAll().entrySet()) {
                if (x.getKey().startsWith("tecla_") && acao.equals(x.getValue())) aj.p.edit().remove(x.getKey()).apply();
            }
            aj.p.edit().putString("tecla_" + codigo, acao).apply();
            dl.dismiss();
            aviso(nome + " mapeado.");
            return true;
        });
        d.show();
    }

    private void falas() {
        texto("Últimas falas", historico.toString());
    }

    private void ajuda() {
        if (sonora != null) {
            texto("Ajuda", "Em qualquer tela: dois toques é A; toque com dois dedos é B ou voltar; dois dedos para "
                    + "cima é Start; segurar dois dedos repete a fala; tocar com três dedos abre Mais opções.\n"
                    + "No mapa: arraste e segure para andar; peteleco dá um passo ou só vira; um toque diz onde está.\n"
                    + "Dois dedos para baixo: lista de destinos, ou os itens do menu aberto.\n"
                    + "Dois dedos para os lados: destino anterior e próximo; na batalha, vida do inimigo e a sua.\n"
                    + "Dois toques com dois dedos: ir até o destino escolhido, ou parar.\n"
                    + "Segurar um dedo parado no mapa: explorar. Deslize para mover o cursor, dois toques diz o "
                    + "caminho até lá e toque com dois dedos volta.\n"
                    + "Em listas: arraste o dedo, toque direto ou deslize; dois toques escolhe; dois dedos para cima "
                    + "ou para baixo muda de página.");
            return;
        }
        texto("Ajuda", "TELA POR MOMENTOS. No mapa há uma lista de destinos: dois toques e o personagem anda até lá. "
                + "No menu de ações de cada destino: só ouvir o caminho, favoritar e renomear. Outro mapa leva a um "
                + "lugar já visitado. Aperte Parar para interromper.\n\n"
                + "A, B, Resumo, Repetir e Mais opções ficam sempre embaixo, no mesmo lugar.\n\n"
                + "Na batalha: Lutar, Mochila, Pokémon e Fugir escolhem sozinhos, com o menu da batalha aberto. Nos "
                + "jogos de Advance há também Golpe 1 a 4, depois de Lutar.\n\n"
                + "No Advance, use Abrir menu para a tela mudar para os botões de menu, e Fechar o menu para voltar.\n\n"
                + "No menu de ações de Repetir: últimas falas, pausar e acelerar.\n\n"
                + "TECLADO. Setas, Z e X para A e B, A e S para L e R, Enter para Start, apagar para Select, "
                + "J, K, L, P, M e T como no computador.");
    }

    private void texto(String titulo, String corpo) {
        if (sonora != null) { // um item por parágrafo ou fala
            List<String> n = new ArrayList<>();
            List<Runnable> f = new ArrayList<>();
            for (String l : corpo.split("\n+")) if (!l.trim().isEmpty()) item(n, f, l.trim(), () -> texto(titulo, corpo));
            lista(titulo, n, f);
            return;
        }
        new AlertDialog.Builder(this).setTitle(titulo).setMessage(corpo).setPositiveButton("Fechar", null).show();
    }

    void renomear(String teclas) {
        if (sonora != null) {
            aviso("Para digitar um nome, ligue o TalkBack.");
            return;
        }
        EditText campo = new EditText(this);
        campo.setHint("Nome novo");
        new AlertDialog.Builder(this).setTitle("Renomear").setView(campo)
                .setPositiveButton("Salvar", (d, w) -> {
                    comando("nome " + campo.getText().toString());
                    comando(teclas);
                }).setNegativeButton("Cancelar", null).show();
    }

    private void salvarPonto() {
        if (sonora != null) { // sem TalkBack não há como digitar o nome
            int n = 1;
            while (new File(pontos, "Ponto " + n).exists()) n++;
            estado(new File(pontos, "Ponto " + n), true);
            aviso("Ponto " + n + ".");
            return;
        }
        EditText campo = new EditText(this);
        campo.setText("Ponto " + (pontos.list().length + 1));
        campo.selectAll();
        new AlertDialog.Builder(this).setTitle("Nome do ponto").setView(campo)
                .setPositiveButton("Salvar", (d, w) -> {
                    String nome = campo.getText().toString().replace('/', ' ').trim();
                    if (nome.isEmpty()) nome = "Ponto";
                    estado(new File(pontos, nome), true);
                }).setNegativeButton("Cancelar", null).show();
    }

    private void escolherPonto(boolean apagar) {
        String[] nomes = pontos.list();
        if (nomes == null || nomes.length == 0) {
            aviso("Não há ponto salvo.");
            return;
        }
        Arrays.sort(nomes);
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        for (String x : nomes) {
            item(n, f, x, () -> {
                File a = new File(pontos, x);
                if (!apagar) estado(a, false);
                else aviso(a.delete() ? "Apagado: " + x + "." : "Não consegui apagar.");
            });
        }
        lista(apagar ? "Apagar qual?" : "Voltar para qual?", n, f);
    }

    private void estado(File f, boolean salvar) {
        pedidos.add(() -> {
            boolean ok = Nucleo.estado(f.getAbsolutePath(), salvar);
            runOnUiThread(() -> aviso(ok ? (salvar ? "Ponto salvo." : "Voltei ao ponto.")
                    : (salvar ? "Não consegui salvar." : "Não consegui voltar.")));
        });
    }

    private void pausar() {
        pausado = !pausado;
        aviso(pausado ? "Pausado." : "Continuando.");
    }

    private void acelerar() {
        rapidez = rapidez == 1 ? 2 : rapidez == 2 ? 4 : 1;
        aviso(rapidez == 1 ? "Velocidade normal." : "Velocidade " + rapidez + " vezes, sem som.");
    }

    // ---- teclado e controle físico

    private static String padrao(int codigo) {
        switch (codigo) {
            case KeyEvent.KEYCODE_DPAD_UP: return "t64";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "t128";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "t32";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "t16";
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_Z: return "t1";
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_X: return "t2";
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_A: return "t512";
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_S: return "t256";
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return "t8";
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_DEL: return "t4";
            case KeyEvent.KEYCODE_J: return "cJ";
            case KeyEvent.KEYCODE_K: return "cK";
            case KeyEvent.KEYCODE_L: return "cL";
            case KeyEvent.KEYCODE_P: return "cP";
            case KeyEvent.KEYCODE_M: return "cM";
            case KeyEvent.KEYCODE_T: return "cT";
            default: return null;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        String acao = aj.p.getString("tecla_" + e.getKeyCode(), null);
        if (acao == null) acao = padrao(e.getKeyCode());
        if (acao == null) return super.dispatchKeyEvent(e);
        boolean desceu = e.getAction() == KeyEvent.ACTION_DOWN, primeiro = desceu && e.getRepeatCount() == 0;
        if (acao.startsWith("t")) {
            int bit = Integer.parseInt(acao.substring(1));
            if (primeiro) comando("parar");
            if (desceu) segurando |= bit;
            else segurando &= ~bit;
        } else if (primeiro) {
            if (acao.equals("repetir")) falar(ultimaFala);
            else if (acao.equals("pausar")) pausar();
            else if (acao.equals("acelerar")) acelerar();
            else comando(e.isShiftPressed() ? acao.substring(1) + " shift" : acao.substring(1));
        }
        return true;
    }

    // ---- fala

    private boolean leitorLigado() {
        return getSystemService(AccessibilityManager.class).isTouchExplorationEnabled();
    }

    /** Sem o TalkBack, só a voz do app é ouvida. */
    private boolean usaVozDoApp() {
        return aj.vozDoApp || !leitorLigado();
    }

    /** Aviso do app, em português. */
    void aviso(String s) {
        mostrar(s, true);
    }

    private void mostrar(String s, boolean portugues) {
        ultimaFala = s;
        ultima.setText(s);
        if (sonora != null) sonora.legenda(s);
        falar(s, portugues);
    }

    private void falar(String s) {
        falar(s, false);
    }

    private void falar(String s, boolean portugues) {
        if (usaVozDoApp()) {
            fala.dizer(s, portugues, false);
        } else {
            ultima.announceForAccessibility(s);
        }
    }

    /** Linhas vindas do jogo; as que começam com § são avisos do app, em português. */
    private void receber(String falas) {
        StringBuilder jogo = new StringBuilder();
        for (String l : falas.split("\n")) {
            if (l.startsWith("¤")) { // estado para a tela, não é fala
                if (painel != null) painel.receber(l);
                if (modoVoz != null) modoVoz.receber(l);
                continue;
            }
            String s = l.replace("▶", "").replace("→", "").trim();
            if (s.isEmpty()) continue;
            if (s.startsWith("§")) {
                entregar(jogo, false);
                entregar(new StringBuilder(s.substring(1)), true);
            } else {
                jogo.append(jogo.length() > 0 ? ". " : "").append(s);
            }
        }
        entregar(jogo, false);
    }

    private void entregar(StringBuilder s, boolean portugues) {
        if (s.length() == 0) return;
        historico.insert(0, s + "\n");
        if (historico.length() > 4000) historico.setLength(4000);
        mostrar(s.toString(), portugues);
        s.setLength(0);
    }

    private void tocar(String sons) {
        for (String l : sons.split("\n")) {
            String[] c = l.split("\t");
            if (c.length < 3) continue;
            if (aj.vibrar && vibrador != null) {
                boolean parede = c[0].contains("s_wall") || c[0].contains("no_pass");
                if (parede || c[0].contains("s_default") || c[0].contains("s_grass")) {
                    vibrador.vibrate(VibrationEffect.createOneShot(parede ? 80 : 12, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            }
            Integer id = carregados.get(new File(c[0]).getAbsolutePath());
            if (id == null) continue;
            float pan = Integer.parseInt(c[1]) / 100f, v = Integer.parseInt(c[2]) / 100f;
            efeitos.play(id, v * Math.min(1, 1 - pan), v * Math.min(1, 1 + pan), 1, 0, 1);
        }
    }

    // ---- a linha do jogo: só ela mexe no núcleo

    private void rodar() {
        synchronized (Nucleo.class) { // o núcleo é um só: nunca duas linhas ao mesmo tempo
            try {
                jogar();
            } catch (Throwable e) {
                Relatorio.anotar(this, e);
                runOnUiThread(() -> aviso("O jogo parou: " + e + ". Volte à tela inicial para copiar o relatório."));
            }
        }
    }

    private void jogar() {
        File saves = new File(getFilesDir(), "saves"), dados = new File(getFilesDir(), "dados");
        saves.mkdirs();
        dados.mkdirs();
        // o script lê a base escolhida deste jogo ao abrir
        File escolha = new File(dados, "base.txt");
        String base1 = aj.p.getString("base_" + rom.getName(), "");
        if (base1.isEmpty()) escolha.delete();
        else try (java.io.FileWriter w = new java.io.FileWriter(escolha)) {
            w.write(base1);
        } catch (java.io.IOException e) {
            Relatorio.anotar(this, e);
        }
        boolean ok = Nucleo.abrir(rom.getAbsolutePath(), new File(saves, rom.getName() + ".sav").getAbsolutePath(),
                new File(base, "lua").getAbsolutePath(), new File(base, "vba.lua").getAbsolutePath(), dados.getAbsolutePath());
        if (!ok) {
            String erro = Nucleo.texto(Nucleo.erro());
            runOnUiThread(() -> aviso("Não abriu: " + erro));
            Nucleo.fechar();
            return;
        }
        Relatorio.etapa(this, "núcleo aberto, " + rom.getName());
        // volta de onde parou
        File auto = new File(getFilesDir(), rom.getName() + ".auto");
        if (auto.isFile()) Nucleo.estado(auto.getAbsolutePath(), false);
        Nucleo.comando("batalha " + (aj.batalha ? "sim" : "nao"));
        final int taxa = 44100;
        AudioTrack som = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build(),
                new AudioFormat.Builder().setSampleRate(taxa).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build(),
                // o tamanho tem de ser múltiplo de 4 (estéreo de 16 bits), senão o AudioTrack estoura
                Math.max(AudioTrack.getMinBufferSize(taxa, AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT), taxa / 5 * 4), AudioTrack.MODE_STREAM, 0);
        som.setVolume(0.5f);
        som.play();
        Relatorio.etapa(this, "som criado, rodando " + rom.getName());
        short[] amostras = new short[8192];
        String erroVisto = "";
        final long passo = 16_742_706L; // 59,73 quadros por segundo
        long proximo = System.nanoTime();
        int apertado = 0, restam = 0, n = 0, pendentes = 0;
        while (rodando) {
            for (Runnable p = pedidos.poll(); p != null; p = pedidos.poll()) {
                p.run();
                pendentes = 8; // pausado, roda uns quadros para o comando responder
            }
            int voltas = pausado || emMenu ? (pendentes > 0 ? 1 : 0) : rapidez;
            if (pendentes > 0) pendentes--;
            for (int v = 0; v < voltas; v++) {
                if (restam == 0) {
                    Integer t = toques.poll();
                    if (t != null) {
                        apertado = t;
                        restam = TOQUE + FOLGA;
                    }
                }
                int teclas = segurando;
                if (restam > 0) {
                    if (restam > FOLGA) teclas |= apertado;
                    restam--;
                }
                if ((!aj.classico || aj.propria) && n % 30 == 0 && v == 0) Nucleo.comando("tela");
                Nucleo.quadro(teclas);
                int quantos = Nucleo.audio(amostras, taxa);
                if (aj.comSom && rapidez == 1 && quantos > 0) som.write(amostras, 0, quantos * 2, AudioTrack.WRITE_NON_BLOCKING);
                String falas = Nucleo.texto(Nucleo.falas()), sons = Nucleo.texto(Nucleo.sons());
                if (!falas.isEmpty()) runOnUiThread(() -> receber(falas));
                if (!sons.isEmpty()) tocar(sons);
            }
            if (++n % 2 == 0) {
                Nucleo.tela(quadro);
                View i = imagem;
                i.postInvalidate();
            }
            if (n % 60 == 0) {
                String erro = Nucleo.texto(Nucleo.erro());
                if (!erro.equals(erroVisto)) {
                    erroVisto = erro;
                    Relatorio.anotar(this, new RuntimeException("script: " + erro));
                    runOnUiThread(() -> aviso("Erro no script: " + erro));
                }
            }
            proximo += passo;
            long espera = proximo - System.nanoTime();
            if (espera > 0) {
                try {
                    Thread.sleep(espera / 1_000_000L, (int) (espera % 1_000_000L));
                } catch (InterruptedException e) {
                    break;
                }
            } else if (espera < -200_000_000L) {
                proximo = System.nanoTime();
            }
        }
        som.release();
        Nucleo.estado(auto.getAbsolutePath(), true);
        Nucleo.fechar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if ((sonora != null) != comVozPropria()) montar(); // ligou ou desligou o TalkBack
        else if (sonora != null) telaCheia();
        rodando = true;
        linha = new Thread(this::rodar);
        linha.start();
    }

    @Override
    protected void onPause() {
        rodando = false;
        segurando = 0;
        try {
            if (linha != null) linha.join(3000);
        } catch (InterruptedException ignorado) {
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        getSystemService(AccessibilityManager.class).removeTouchExplorationStateChangeListener(trocaDeLeitor);
        fala.fechar();
        sons.soltar();
        efeitos.release();
        super.onDestroy();
    }
}

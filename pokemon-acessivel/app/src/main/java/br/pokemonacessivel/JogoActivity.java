package br.pokemonacessivel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.SoundPool;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

public class JogoActivity extends Activity {
    // bits do mGBA
    private static final int A = 1, B = 2, SELECT = 4, START = 8, DIREITA = 16, ESQUERDA = 32,
            CIMA = 64, BAIXO = 128, R = 256, L = 512;
    private static final int TOQUE = 10, FOLGA = 6; // quadros apertado e solto a cada toque do leitor de tela

    private final ConcurrentLinkedQueue<Runnable> pedidos = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Integer> toques = new ConcurrentLinkedQueue<>();
    private volatile int segurando;
    private volatile boolean rodando, comSom = true;
    private Thread linha;
    private File base, rom;
    private ImageView imagem;
    private TextView ultima;
    private Bitmap quadro;
    private TextToSpeech tts;
    private boolean vozDoApp;
    private SoundPool efeitos;
    private final Map<String, Integer> carregados = new HashMap<>();
    private final StringBuilder historico = new StringBuilder();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTitle(getIntent().getStringExtra("nome"));
        Relatorio.etapa(this, "abrindo " + getIntent().getStringExtra("rom"));
        base = new File(getFilesDir(), "p");
        rom = new File(base, "jogos/" + getIntent().getStringExtra("rom"));
        boolean gba = rom.getName().endsWith(".gba");
        quadro = Bitmap.createBitmap(gba ? 240 : 160, gba ? 160 : 144, Bitmap.Config.ARGB_8888);
        SharedPreferences p = getPreferences(MODE_PRIVATE);
        vozDoApp = p.getBoolean("vozDoApp", false);
        comSom = p.getBoolean("comSom", true);
        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("es", "ES"));
        });
        efeitos = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build();
        carregarSons(new File(base, "lua/sounds"));
        montar(gba);
    }

    private void carregarSons(File d) {
        File[] f = d.listFiles();
        if (f == null) return;
        for (File x : f) {
            if (x.isDirectory()) carregarSons(x);
            else if (x.getName().endsWith(".wav")) carregados.put(x.getAbsolutePath(), efeitos.load(x.getAbsolutePath(), 1));
        }
    }

    // ---- tela

    private void montar(boolean gba) {
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setBackgroundColor(Visual.FUNDO);
        imagem = new ImageView(this);
        BitmapDrawable d = new BitmapDrawable(getResources(), quadro);
        d.setFilterBitmap(false);
        imagem.setImageDrawable(d);
        imagem.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tela.addView(imagem, new LinearLayout.LayoutParams(-1, 0, 1.6f));
        ultima = new TextView(this);
        ultima.setTextColor(Visual.AMARELO);
        ultima.setTextSize(15);
        ultima.setMaxLines(3);
        ultima.setText("Carregando.");
        ultima.setPadding(16, 8, 16, 8);
        ultima.setOnClickListener(v -> falar(ultima.getText().toString()));
        tela.addView(ultima);

        linha(tela, tecla("L", L), tecla("Cima", CIMA), tecla("R", R));
        linha(tela, tecla("Esquerda", ESQUERDA), tecla("Baixo", BAIXO), tecla("Direita", DIREITA));
        linha(tela, tecla("Select", SELECT), tecla("Start", START), tecla("B", B), tecla("A", A));
        linha(tela, leitor("Item anterior", "J"), leitor("Item atual", "K"), leitor("Próximo item", "L"));
        linha(tela, leitor("Caminho", "P"), leitor("Onde estou", "M"), leitor("Ler texto", "T"));
        Button mais = Visual.botao(this, "Mais opções", Visual.VERDE);
        mais.setOnClickListener(v -> menu());
        linha(tela, mais);
        Visual.margens(tela);
        setContentView(tela);
    }

    private void linha(LinearLayout tela, Button... botoes) {
        LinearLayout l = new LinearLayout(this);
        for (Button b : botoes) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            int m = Visual.dp(this, 3);
            p.setMargins(m, m, m, m);
            l.addView(b, p);
        }
        tela.addView(l, new LinearLayout.LayoutParams(-1, Visual.dp(this, 58)));
    }

    /** Com o dedo, segura enquanto encostar; com o TalkBack, dois toques dão um aperto. */
    private Button tecla(String nome, int bit) {
        Button b = Visual.botao(this, nome, bit == A || bit == B ? Visual.VERMELHO : Visual.AZUL);
        b.setOnClickListener(v -> toques.add(bit));
        b.setOnTouchListener((v, e) -> {
            int acao = e.getActionMasked();
            if (acao == MotionEvent.ACTION_DOWN) {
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

    private Button leitor(String nome, String teclas) {
        Button b = Visual.botao(this, nome, Visual.VERDE);
        b.setOnClickListener(v -> comando(teclas));
        return b;
    }

    private void comando(String teclas) {
        if (vozDoApp && tts != null) tts.stop();
        pedidos.add(() -> Nucleo.comando(teclas));
    }

    private void menu() {
        String[] nomes = {"Posição", "Filtro anterior", "Próximo filtro", "Vida do inimigo", "Minha vida",
                "Caminhos usando golpes de campo", "Câmera para a esquerda", "Câmera para a direita",
                "Câmera para cima", "Câmera para baixo", "Câmera volta ao personagem", "Caminho até a câmera",
                "Salvar ponto", "Voltar ao ponto salvo", "Últimas falas",
                vozDoApp ? "Falar pelo TalkBack" : "Falar com voz em espanhol",
                comSom ? "Desligar o som do jogo" : "Ligar o som do jogo"};
        String[] teclas = {"Y", "J shift", "L shift", "H", "H shift", "P shift", "D", "G", "R", "V", "F", "F shift"};
        new AlertDialog.Builder(this).setTitle("Mais opções").setItems(nomes, (d, i) -> {
            if (i < teclas.length) comando(teclas[i]);
            else if (i == 12 || i == 13) ponto(i == 12);
            else if (i == 14) {
                new AlertDialog.Builder(this).setTitle("Últimas falas").setMessage(historico.toString())
                        .setPositiveButton("Fechar", null).show();
            } else {
                if (i == 15) vozDoApp = !vozDoApp;
                else comSom = !comSom;
                getPreferences(MODE_PRIVATE).edit().putBoolean("vozDoApp", vozDoApp).putBoolean("comSom", comSom).apply();
            }
        }).setNegativeButton("Fechar", null).show();
    }

    private void ponto(boolean salvar) {
        String f = new File(getFilesDir(), rom.getName() + ".ponto").getAbsolutePath();
        pedidos.add(() -> {
            boolean ok = Nucleo.estado(f, salvar);
            runOnUiThread(() -> mostrar(ok ? (salvar ? "Ponto salvo." : "Voltei ao ponto salvo.")
                    : (salvar ? "Não consegui salvar." : "Não há ponto salvo.")));
        });
    }

    // ---- teclado e controle físico

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int bit;
        String leitor = null;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: bit = CIMA; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: bit = BAIXO; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: bit = ESQUERDA; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: bit = DIREITA; break;
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_Z: bit = A; break;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_X: bit = B; break;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_A: bit = L; break;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_S: bit = R; break;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: bit = START; break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_DEL: bit = SELECT; break;
            case KeyEvent.KEYCODE_J: bit = 0; leitor = "J"; break;
            case KeyEvent.KEYCODE_K: bit = 0; leitor = "K"; break;
            case KeyEvent.KEYCODE_L: bit = 0; leitor = "L"; break;
            case KeyEvent.KEYCODE_P: bit = 0; leitor = "P"; break;
            case KeyEvent.KEYCODE_M: bit = 0; leitor = "M"; break;
            case KeyEvent.KEYCODE_T: bit = 0; leitor = "T"; break;
            default: return super.dispatchKeyEvent(e);
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (leitor != null && e.getRepeatCount() == 0) comando(e.isShiftPressed() ? leitor + " shift" : leitor);
            segurando |= bit;
        } else {
            segurando &= ~bit;
        }
        return true;
    }

    // ---- fala

    private void mostrar(String s) {
        ultima.setText(s);
        falar(s);
    }

    @SuppressWarnings("deprecation")
    private void falar(String s) {
        if (vozDoApp && tts != null) tts.speak(s, TextToSpeech.QUEUE_ADD, null, "f");
        else ultima.announceForAccessibility(s);
    }

    private void receber(String falas) {
        String s = falas.trim().replaceAll("\\s*\n\\s*", ". ").replace("▶", "").replace("→", "").trim();
        if (s.isEmpty()) return;
        historico.insert(0, s + "\n");
        if (historico.length() > 4000) historico.setLength(4000);
        mostrar(s);
    }

    private void tocar(String sons) {
        for (String l : sons.split("\n")) {
            String[] c = l.split("\t");
            if (c.length < 3) continue;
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
                runOnUiThread(() -> mostrar("O jogo parou: " + e + ". Volte à tela inicial para copiar o relatório."));
            }
        }
    }

    private void jogar() {
        File saves = new File(getFilesDir(), "saves"), dados = new File(getFilesDir(), "dados");
        saves.mkdirs();
        dados.mkdirs();
        boolean ok = Nucleo.abrir(rom.getAbsolutePath(), new File(saves, rom.getName() + ".sav").getAbsolutePath(),
                new File(base, "lua").getAbsolutePath(), new File(base, "vba.lua").getAbsolutePath(), dados.getAbsolutePath());
        if (!ok) {
            String erro = Nucleo.texto(Nucleo.erro());
            runOnUiThread(() -> mostrar("Não abriu: " + erro));
            Nucleo.fechar();
            return;
        }
        Relatorio.etapa(this, "núcleo aberto, " + rom.getName());
        // volta de onde parou
        File auto = new File(getFilesDir(), rom.getName() + ".auto");
        if (auto.isFile()) Nucleo.estado(auto.getAbsolutePath(), false);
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
        int apertado = 0, restam = 0, n = 0;
        while (rodando) {
            for (Runnable p = pedidos.poll(); p != null; p = pedidos.poll()) p.run();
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
            Nucleo.quadro(teclas);
            int quantos = Nucleo.audio(amostras, taxa);
            if (comSom && quantos > 0) som.write(amostras, 0, quantos * 2, AudioTrack.WRITE_NON_BLOCKING);
            String falas = Nucleo.texto(Nucleo.falas()), sons = Nucleo.texto(Nucleo.sons());
            if (!falas.isEmpty()) runOnUiThread(() -> receber(falas));
            if (!sons.isEmpty()) tocar(sons);
            if (++n % 2 == 0) {
                Nucleo.tela(quadro);
                imagem.postInvalidate();
            }
            if (n % 60 == 0) {
                String erro = Nucleo.texto(Nucleo.erro());
                if (!erro.equals(erroVisto)) {
                    erroVisto = erro;
                    String e = erro;
                    runOnUiThread(() -> mostrar("Erro no script: " + e));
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
        if (tts != null) tts.shutdown();
        efeitos.release();
        super.onDestroy();
    }
}

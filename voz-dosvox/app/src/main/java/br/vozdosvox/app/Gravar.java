package br.vozdosvox.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.List;

/** Grava a voz própria, um pedaço de cada vez: ouve o original, fala igual, confere. */
public class Gravar extends Activity {
    private Montador banco;
    private List<String> nomes;
    private int atual;
    private TextView qual, aviso;
    private volatile boolean ocupado;
    private AudioTrack tocando;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Gravar uma voz");
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        int m = Math.round(20 * getResources().getDisplayMetrics().density);
        tela.setPadding(m, m, m, m);
        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(tela);
        rolagem.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            }
            return insets;
        });
        setContentView(rolagem);
        qual = texto(tela, 22);
        texto(tela, 16).setText("Ouça o original e toque em Gravar. Depois do bipe, fale só o pedaço, "
                + "curtinho; a gravação dura um segundo e meio e toca de volta. Com fone o resultado fica melhor.");
        botao(tela, "Ouvir o original", () -> tocar(banco.original(nomes.get(atual))));
        botao(tela, "Gravar", this::gravar);
        botao(tela, "Ouvir o meu", () -> {
            byte[] meu = meu();
            if (meu == null) avisar("Este pedaço ainda não foi gravado.");
            else tocar(meu);
        });
        botao(tela, "Próximo", () -> ir(atual + 1));
        botao(tela, "Anterior", () -> ir(atual - 1));
        botao(tela, "Ir para o próximo que falta", this::proximoQueFalta);
        botao(tela, "Apagar este", () -> {
            boolean havia = arquivo().delete();
            Dados.mudou(this);
            avisar(havia ? "Apagado. Volta a valer o original." : "Não havia gravação.");
            mostrar();
        });
        aviso = texto(tela, 16);
        aviso.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        try {
            if (!Dados.garantir(this)) throw new IOException("sem a voz carregada");
            File p = Dados.pasta(this);
            banco = new Montador(new File(p, "difones2.ind"), new File(p, "difones2.dif"), 300, 1200, 0);
        } catch (IOException e) {
            avisar("Carregue a voz na tela anterior.");
            return;
        }
        nomes = banco.nomes();
        Dados.gravacoes(this).mkdirs();
        ir(getPreferences(MODE_PRIVATE).getInt("atual", 0));
    }

    private File arquivo() {
        return new File(Dados.gravacoes(this), nomes.get(atual));
    }

    private byte[] meu() {
        try {
            return arquivo().isFile() ? Files.readAllBytes(arquivo().toPath()) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private void ir(int i) {
        if (nomes == null) return;
        atual = Math.floorMod(i, nomes.size());
        getPreferences(MODE_PRIVATE).edit().putInt("atual", atual).apply();
        mostrar();
        avisar((atual + 1) + ": " + Aparar.descrever(nomes.get(atual)));
    }

    private void proximoQueFalta() {
        for (int k = 1; k <= nomes.size(); k++) {
            int i = (atual + k) % nomes.size();
            if (!new File(Dados.gravacoes(this), nomes.get(i)).isFile()) {
                ir(i);
                return;
            }
        }
        avisar("Todos os pedaços já foram gravados.");
    }

    private void mostrar() {
        String[] feitos = Dados.gravacoes(this).list();
        qual.setText("Pedaço " + (atual + 1) + " de " + nomes.size() + ": " + Aparar.descrever(nomes.get(atual))
                + (arquivo().isFile() ? ", gravado" : "") + ". Total gravado: " + (feitos == null ? 0 : feitos.length) + ".");
    }

    private void gravar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        ocupado = true;
        String nome = nomes.get(atual);
        new Thread(() -> {
            String erro = null;
            byte[] pronto = null;
            try {
                Thread.sleep(700); // deixa o leitor de tela terminar de falar
                bipe();
                pronto = Aparar.pedaco(ouvir(), banco.original(nome));
                if (pronto == null) erro = "Não ouvi nada. Tente de novo, mais perto do microfone.";
                else try (OutputStream s = new FileOutputStream(new File(Dados.gravacoes(this), nome))) {
                    s.write(pronto);
                }
            } catch (Exception e) {
                erro = "Não consegui gravar: " + e.getMessage() + ".";
            }
            byte[] som = pronto;
            String falha = erro;
            runOnUiThread(() -> {
                ocupado = false;
                if (falha != null) {
                    avisar(falha);
                    return;
                }
                Dados.mudou(this);
                mostrar();
                tocar(som);
            });
        }).start();
    }

    private void bipe() throws InterruptedException {
        ToneGenerator t = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
        t.startTone(ToneGenerator.TONE_PROP_BEEP, 120);
        Thread.sleep(220);
        t.release();
    }

    @SuppressWarnings("MissingPermission")
    private short[] ouvir() {
        int taxa = Montador.TAXA;
        int min = AudioRecord.getMinBufferSize(taxa, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, taxa,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, taxa));
        try {
            short[] a = new short[taxa * 3 / 2];
            r.startRecording();
            int lidos = 0;
            while (lidos < a.length) {
                int n = r.read(a, lidos, a.length - lidos);
                if (n <= 0) throw new IllegalStateException("o microfone não respondeu");
                lidos += n;
            }
            r.stop();
            return a;
        } finally {
            r.release();
        }
    }

    private void tocar(byte[] som8) {
        if (som8 == null || som8.length == 0) return;
        if (tocando != null) tocando.release();
        tocando = null;
        // meio segundo de folga para não se misturar com o leitor de tela;
        // em 16 bits o tamanho e o começo têm de ser pares, senão o AudioTrack estoura
        int folga = Montador.TAXA / 2 * 2;
        byte[] meio = Som.para16bits(Som.de8bits(som8), 1f);
        byte[] pcm = new byte[folga + meio.length];
        System.arraycopy(meio, 0, pcm, folga, meio.length);
        try {
            tocando = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(),
                    new AudioFormat.Builder().setSampleRate(Montador.TAXA).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    pcm.length, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE);
            tocando.write(pcm, 0, pcm.length);
            tocando.play();
        } catch (RuntimeException e) {
            avisar("Não consegui tocar: " + e.getMessage() + ".");
        }
    }

    @Override
    protected void onDestroy() {
        if (tocando != null) tocando.release();
        super.onDestroy();
    }

    private void avisar(String s) {
        aviso.setText(s);
    }

    private TextView texto(LinearLayout tela, int tamanho) {
        TextView t = new TextView(this);
        t.setTextSize(tamanho);
        t.setPadding(0, 0, 0, 16);
        tela.addView(t);
        return t;
    }

    private void botao(LinearLayout tela, String s, Runnable acao) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(v -> {
            if (!ocupado && nomes != null) acao.run();
        });
        tela.addView(b);
    }
}

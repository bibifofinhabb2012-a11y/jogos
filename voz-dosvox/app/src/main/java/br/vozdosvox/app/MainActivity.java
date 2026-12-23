package br.vozdosvox.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;

/** Tela única: carregar os arquivos da voz, escolher o som e testar. */
public class MainActivity extends Activity {
    private static final int ESCOLHER_ZIP = 1;
    private LinearLayout tela;
    private TextView estado;
    private TextView velocidade;
    private TextView timbre;
    private EditText frase;
    private TextToSpeech teste;
    private boolean testePronto;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }
        tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        int m = dp(20);
        tela.setPadding(m, m, m, m);
        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(tela);
        rolagem.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            }
            return insets;
        });
        setContentView(rolagem);

        titulo("Voz do DOSVOX", 26);
        estado = texto("");
        estado.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        botao("Carregar o zip da voz", v -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                ESCOLHER_ZIP));

        titulo("Som", 20);
        escolha(new String[]{"Original, 11 quilohertz", "Limpo, 22 quilohertz"},
                Dados.ajustes(this).getBoolean("limpo", false) ? 1 : 0,
                i -> Dados.ajustes(this).edit().putBoolean("limpo", i == 1).apply());

        titulo("Faixa do DOSVOX", 20);
        escolha(new String[]{"3, a padrão", "2, média", "1, a mais lenta"},
                3 - Dados.ajustes(this).getInt("faixa", 3),
                i -> Dados.ajustes(this).edit().putInt("faixa", 3 - i).apply());
        titulo("Timbre", 20);
        timbre = texto("");
        timbre.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        botao("Mais grosso", v -> mudarTimbre(-5));
        botao("Mais fino", v -> mudarTimbre(5));
        botao("Timbre original", v -> mudarTimbre(0));
        mudarTimbre(null);

        titulo("Voz própria", 20);
        CheckBox minha = new CheckBox(this);
        minha.setText("Usar os pedaços que eu gravei");
        minha.setChecked(Dados.ajustes(this).getBoolean("minhaVoz", false));
        minha.setOnCheckedChangeListener((b2, sim) -> {
            Dados.ajustes(this).edit().putBoolean("minhaVoz", sim).apply();
            Dados.mudou(this);
        });
        adicionar(minha);
        botao("Gravar uma voz", v -> startActivity(new Intent(this, Gravar.class)));

        titulo("Velocidade", 20);
        velocidade = texto("");
        velocidade.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        botao("Mais rápido", v -> mudarVelocidade(10));
        botao("Mais devagar", v -> mudarVelocidade(-10));
        botao("Velocidade normal", v -> mudarVelocidade(0));
        mudarVelocidade(null);
        texto("A velocidade daqui se soma à ajustada no Android ou no TalkBack. O tom segue o ajuste do Android.");

        titulo("Testar", 20);
        frase = new EditText(this);
        frase.setHint("Frase de teste");
        frase.setText("Olá! Esta é a voz do DOSVOX.");
        adicionar(frase);
        botao("Falar a frase", v -> falar());

        titulo("Usar no celular", 20);
        texto("Nos ajustes de voz do Android, escolha Voz do DOSVOX como mecanismo preferido. "
                + "Para voltar, escolha o mecanismo anterior na mesma tela. Teste a frase aqui antes de trocar.");
        botao("Abrir os ajustes de voz do Android", v -> {
            try {
                startActivity(new Intent("com.android.settings.TTS_SETTINGS"));
            } catch (Exception e) {
                avisar("Não achei essa tela. Procure por conversão de texto em voz nos ajustes do celular.");
            }
        });

        texto("DOSVOX: projeto do Instituto Tércio Pacitti (NCE) da UFRJ, coordenado por José Antonio Borges. "
                + "Tradutor fonético de Alexandre Plastino de Carvalho, Sylvia de Oliveira e Cruz e "
                + "Verônica Lourenço de Herval Costa. Versão " + versao() + ".");
        mostrarEstado();
        new Thread(() -> {
            Dados.garantir(this);
            runOnUiThread(this::mostrarEstado);
        }).start();
    }

    private void mudarTimbre(Integer passo) {
        int v = Dados.ajustes(this).getInt("timbre", 100);
        if (passo != null) {
            v = passo == 0 ? 100 : Math.max(70, Math.min(140, v + passo));
            Dados.ajustes(this).edit().putInt("timbre", v).apply();
            Dados.mudou(this);
        }
        timbre.setText("Timbre: " + v + " por cento.");
    }

    /** passo em pontos percentuais; 0 volta ao normal; null só mostra. */
    private void mudarVelocidade(Integer passo) {
        int v = Dados.ajustes(this).getInt("velocidade", 100);
        if (passo != null) {
            v = passo == 0 ? 100 : Math.max(50, Math.min(300, v + passo));
            Dados.ajustes(this).edit().putInt("velocidade", v).apply();
        }
        velocidade.setText("Velocidade: " + v + " por cento.");
    }

    @Override
    protected void onDestroy() {
        if (teste != null) teste.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != ESCOLHER_ZIP || resultado != RESULT_OK || dados == null || dados.getData() == null) return;
        Uri zip = dados.getData();
        avisar("Carregando a voz.");
        new Thread(() -> {
            String resposta;
            try (InputStream e = getContentResolver().openInputStream(zip)) {
                Dados.carregar(this, e);
                resposta = "Voz carregada. Já pode testar.";
            } catch (Exception e) {
                resposta = "Não deu para carregar: " + e.getMessage() + ".";
            }
            String r = resposta;
            runOnUiThread(() -> avisar(r));
        }).start();
    }

    private void falar() {
        if (!Dados.tem(this)) {
            avisar("Primeiro carregue o zip da voz.");
            return;
        }
        if (testePronto) {
            teste.speak(frase.getText().toString(), TextToSpeech.QUEUE_FLUSH, null, "teste");
            return;
        }
        if (teste != null) teste.shutdown();
        teste = new TextToSpeech(this, s -> {
            testePronto = s == TextToSpeech.SUCCESS;
            if (testePronto) falar();
            else avisar("O mecanismo de voz não abriu.");
        }, getPackageName());
    }

    private void mostrarEstado() {
        estado.setText(Dados.tem(this) ? "Voz carregada." : "Falta carregar os arquivos da voz (zip com os difones).");
    }

    private void avisar(String s) {
        estado.setText(s);
    }

    private String versao() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void adicionar(View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(12);
        tela.addView(v, p);
    }

    private TextView texto(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        adicionar(t);
        return t;
    }

    private void titulo(String s, int tamanho) {
        TextView t = texto(s);
        t.setTextSize(tamanho);
        t.setTextColor(0xFFFFD54A);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
    }

    private void botao(String s, View.OnClickListener acao) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(acao);
        adicionar(b);
    }

    private interface Escolhido {
        void em(int i);
    }

    private void escolha(String[] opcoes, int marcada, Escolhido acao) {
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < opcoes.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setText(opcoes[i]);
            r.setTextSize(16);
            r.setMinHeight(dp(48));
            r.setId(View.generateViewId());
            g.addView(r);
            if (i == marcada) g.check(r.getId());
        }
        g.setOnCheckedChangeListener((grupo, id) -> acao.em(grupo.indexOfChild(grupo.findViewById(id))));
        adicionar(g);
    }
}

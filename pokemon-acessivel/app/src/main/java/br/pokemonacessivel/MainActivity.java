package br.pokemonacessivel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Escolha do jogo. Na primeira vez copia os scripts, os sons e os jogos para a pasta do app. */
public class MainActivity extends Activity {
    private static final String[][] JOGOS = {
            {"Cristal", "cristal.gbc"}, {"Amarelo", "amarelo.gbc"},
            {"Fire Red (Rojo Fuego)", "rojo.gba"}, {"Esmeralda", "esmeralda.gba"}};
    private boolean pronto;
    private String situacao = "Preparando os jogos.";
    private TelaSonora sonora; // escolha do jogo com o TalkBack desligado
    private Fala fala;
    private Sons sons;
    private Ajustes aj;
    private final AccessibilityManager.TouchExplorationStateChangeListener trocaDeLeitor = ligado -> {
        if ((sonora != null) != comVozPropria()) recreate();
    };

    private boolean comVozPropria() {
        return aj.propria && !getSystemService(AccessibilityManager.class).isTouchExplorationEnabled();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        aj = new Ajustes(this);
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        int m = Visual.dp(this, 20);
        tela.setPadding(m, m, m, m);
        TextView titulo = new TextView(this);
        titulo.setText("Pokémon Acessível");
        titulo.setTextSize(28);
        titulo.setTextColor(Visual.AMARELO);
        titulo.setAccessibilityHeading(true);
        tela.addView(titulo);
        TextView estado = new TextView(this);
        estado.setTextColor(0xffffffff);
        estado.setTextSize(16);
        estado.setText(situacao);
        estado.setPadding(0, m / 2, 0, m / 2);
        estado.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        tela.addView(estado);
        for (String[] j : JOGOS) {
            Button bt = Visual.botao(this, j[0], Visual.AZUL);
            bt.setTextSize(20);
            bt.setOnClickListener(v -> {
                if (pronto) startActivity(new Intent(this, JogoActivity.class).putExtra("rom", j[1]).putExtra("nome", j[0]));
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Visual.dp(this, 72));
            p.topMargin = m / 2;
            tela.addView(bt, p);
        }
        File[] meus = new File(getFilesDir(), "meus").listFiles();
        if (meus != null) {
            for (File rom : meus) {
                String nome = rom.getName().replaceFirst("\\.[^.]+$", "");
                Button bt = Visual.botao(this, nome, Visual.AZUL);
                bt.setTextSize(20);
                bt.setOnClickListener(v -> {
                    if (pronto) abrirMeu(rom, nome);
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Visual.dp(this, 72));
                p.topMargin = m / 2;
                tela.addView(bt, p);
            }
        }
        Button outro = Visual.botao(this, "Adicionar outro jogo de Game Boy", Visual.VERDE);
        outro.setOnClickListener(v -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1));
        LinearLayout.LayoutParams po = new LinearLayout.LayoutParams(-1, Visual.dp(this, 64));
        po.topMargin = m;
        tela.addView(outro, po);
        String relatorio = Relatorio.pegar(this);
        if (relatorio != null) {
            Button copiar = Visual.botao(this, "Copiar relatório do último erro", Visual.VERMELHO);
            copiar.setOnClickListener(v -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("erro", relatorio));
                copiar.setText("Relatório copiado. Cole na conversa.");
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Visual.dp(this, 72));
            p.topMargin = m;
            tela.addView(copiar, p);
        }
        ScrollView r = new ScrollView(this);
        r.setBackgroundColor(Visual.FUNDO);
        r.addView(tela);
        Visual.margens(r);
        setContentView(r);
        getSystemService(AccessibilityManager.class).addTouchExplorationStateChangeListener(trocaDeLeitor);
        if (comVozPropria()) montarSonora();
        new Thread(() -> {
            String s;
            try {
                instalar();
                s = "Escolha o jogo. As falas do jogo são em espanhol.";
            } catch (IOException e) {
                s = "Não consegui preparar os arquivos: " + e.getMessage() + ".";
            }
            String fim = s;
            runOnUiThread(() -> {
                pronto = true;
                situacao = fim;
                estado.setText(fim);
                if (sonora != null) fala.dizer(fim, true, false);
            });
        }).start();
    }

    private void montarSonora() {
        fala = new Fala(this, aj);
        sons = new Sons(this);
        sonora = new TelaSonora(this, sons, new TelaSonora.Saida() {
            public void falar(String s) {
                fala.dizer(s, true, true);
            }

            public void emMenu(boolean sim) {
            }

            public void voltarSemLista() {
                finish();
            }

            public void repetir() {
                fala.dizer(situacao, true, true);
            }

            public void maisOpcoes() {
                fala.dizer("Escolha um jogo.", true, true);
            }
        });
        List<String> n = new ArrayList<>();
        List<Runnable> f = new ArrayList<>();
        for (String[] j : JOGOS) {
            n.add(j[0]);
            f.add(() -> {
                if (pronto) startActivity(new Intent(this, JogoActivity.class).putExtra("rom", j[1]).putExtra("nome", j[0]));
                else fala.dizer("Ainda preparando os jogos.", true, true);
            });
        }
        File[] meus = new File(getFilesDir(), "meus").listFiles();
        if (meus != null) {
            for (File rom : meus) {
                String nome = rom.getName().replaceFirst("\\.[^.]+$", "");
                n.add(nome);
                f.add(() -> {
                    if (pronto) abrirMeu(rom, nome);
                });
            }
        }
        n.add("Adicionar outro jogo");
        f.add(() -> fala.dizer("Para adicionar um jogo, ligue o TalkBack.", true, true));
        sonora.base("Pokémon Acessível", new TelaSonora.Lista("Jogos", n, f, 1));
        Visual.margens(sonora);
        setContentView(sonora);
    }

    @Override
    protected void onDestroy() {
        getSystemService(AccessibilityManager.class).removeTouchExplorationStateChangeListener(trocaDeLeitor);
        if (fala != null) fala.fechar();
        if (sons != null) sons.soltar();
        super.onDestroy();
    }

    /** Os jogos da pessoa ficam fora da pasta dos scripts; o núcleo lê do mesmo lugar que os outros. */
    private void abrirMeu(File rom, String nome) {
        startActivity(new Intent(this, JogoActivity.class)
                .putExtra("rom", "../../meus/" + rom.getName()).putExtra("nome", nome));
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (pedido != 1 || resultado != RESULT_OK || dados == null) return;
        Uri uri = dados.getData();
        String nome = null;
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) nome = c.getString(0);
        }
        if (nome == null || !nome.toLowerCase(Locale.ROOT).matches(".*\\.(gb|gbc|gba)")) {
            avisar("Escolha um arquivo de Game Boy: gb, gbc ou gba. Arquivo compactado precisa ser extraído antes.");
            return;
        }
        File pasta = new File(getFilesDir(), "meus");
        pasta.mkdirs();
        int ponto = nome.lastIndexOf('.');
        File destino = new File(pasta, nome.substring(0, ponto).replace('/', ' ') + nome.substring(ponto).toLowerCase(Locale.ROOT));
        try (InputStream e = getContentResolver().openInputStream(uri); OutputStream s = new FileOutputStream(destino)) {
            byte[] b = new byte[65536];
            for (int n = e.read(b); n > 0; n = e.read(b)) s.write(b, 0, n);
        } catch (IOException x) {
            destino.delete();
            avisar("Não consegui copiar o jogo.");
            return;
        }
        recreate();
    }

    private void avisar(String s) {
        new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Fechar", null).show();
    }

    private void instalar() throws IOException {
        String versao;
        try {
            versao = String.valueOf(getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime);
        } catch (Exception e) {
            versao = "?";
        }
        if (versao.equals(getPreferences(MODE_PRIVATE).getString("instalado", ""))) return;
        copiar(getAssets(), "p", new File(getFilesDir(), "p"));
        getPreferences(MODE_PRIVATE).edit().putString("instalado", versao).apply();
    }

    private static void copiar(AssetManager a, String de, File para) throws IOException {
        String[] filhos = a.list(de);
        if (filhos != null && filhos.length > 0) {
            para.mkdirs();
            for (String f : filhos) copiar(a, de + "/" + f, new File(para, f));
            return;
        }
        try (InputStream e = a.open(de); OutputStream s = new FileOutputStream(para)) {
            byte[] b = new byte[65536];
            for (int n = e.read(b); n > 0; n = e.read(b)) s.write(b, 0, n);
        }
    }
}

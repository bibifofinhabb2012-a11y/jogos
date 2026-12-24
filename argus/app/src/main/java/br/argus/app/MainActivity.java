package br.argus.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

/** Situação do Argus, começo e fim do teste e o último relatório. */
public final class MainActivity extends Activity {
    private Visual vi;
    private boolean mudouTema;
    private TextView situacao, ajudaLigar, resumo;
    private Button ligar, notificacao, comecar, voltar, terminar, ver, copiar, compartilhar;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Argus");
        vi = new Visual(this);
        LinearLayout c = vi.coluna();

        LinearLayout topo = new LinearLayout(this);
        topo.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView olho = new ImageView(this);
        olho.setImageResource(R.drawable.olho_branco);
        olho.setImageTintList(ColorStateList.valueOf(vi.escuro ? vi.suave : vi.destaque));
        olho.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        topo.addView(olho, new LinearLayout.LayoutParams(vi.dp(44), vi.dp(44)));
        TextView nome = vi.titulo("Argus", 30);
        LinearLayout.LayoutParams ln = new LinearLayout.LayoutParams(-2, -2);
        ln.leftMargin = vi.dp(12);
        topo.addView(nome, ln);
        c.addView(topo);
        c.addView(vi.texto("Os olhos do teste: anota as telas de um app, acha problemas de acessibilidade e gera um relatório para você mandar.", 17, vi.suave));

        situacao = vi.texto("", 19, vi.letra);
        situacao.setBackground(vi.caixa(vi.cartao, 0));
        situacao.setPadding(vi.dp(16), vi.dp(16), vi.dp(16), vi.dp(16));
        situacao.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        c.addView(situacao);
        ligar = vi.botao("Abrir ajustes de acessibilidade", true, this::ajustes);
        c.addView(ligar);
        ajudaLigar = vi.texto("Nos ajustes, entre em Argus, na parte de apps baixados, e ligue. Se o Android disser que é uma configuração restrita, abra as informações do app Argus, toque em mais opções e permita configurações restritas. O Poco Wifi, no computador, também liga o Argus.", 16, vi.suave);
        c.addView(ajudaLigar);
        notificacao = vi.botao("Permitir notificações", false, this::pedirNotificacao);
        c.addView(notificacao);

        c.addView(vi.titulo("Teste", 22));
        c.addView(vi.texto("Escolha um app e use normalmente. Quando algo der errado, marque o problema pela notificação do Argus ou pelo botão de acessibilidade. O relatório guarda o que aparece nas telas desse app, menos senhas.", 16, vi.suave));
        comecar = vi.botao("Escolher app e começar", true, () -> startActivity(new Intent(this, EscolherActivity.class)));
        voltar = vi.botao("Voltar ao app em teste", true, this::voltarAoApp);
        terminar = vi.botao("Terminar teste", false, () -> { OlhoService s = OlhoService.eu; if (s != null) s.pedir(s::terminar); });
        c.addView(comecar);
        c.addView(voltar);
        c.addView(terminar);

        c.addView(vi.titulo("Último relatório", 22));
        resumo = vi.texto("", 17, vi.letra);
        c.addView(resumo);
        ver = vi.botao("Ver relatório", false, () -> startActivity(new Intent(this, RelatorioActivity.class)));
        copiar = vi.botao("Copiar texto", false, () -> copiar(this, situacao));
        compartilhar = vi.botao("Compartilhar texto e imagens", false, () -> compartilhar(this, situacao));
        c.addView(ver);
        c.addView(copiar);
        c.addView(compartilhar);

        c.addView(vi.titulo("Aparência", 22));
        RadioGroup g = new RadioGroup(this);
        String[] temas = {"Igual ao sistema", "Clara", "Escura"};
        int atual = Pasta.prefs(this).getInt("tema", 0);
        for (int i = 0; i < temas.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(100 + i);
            r.setText(temas[i]);
            r.setTextSize(18);
            r.setTextColor(vi.letra);
            r.setButtonTintList(ColorStateList.valueOf(vi.escuro ? vi.suave : vi.destaque));
            r.setMinHeight(vi.dp(52));
            r.setChecked(i == atual);
            g.addView(r, new RadioGroup.LayoutParams(-1, -2));
        }
        g.setOnCheckedChangeListener((x, id) -> { Pasta.prefs(this).edit().putInt("tema", id - 100).apply(); mudouTema = true; recreate(); });
        c.addView(g);
        c.addView(vi.texto("Versão " + OlhoService.versao(this) + ". Apps de banco, de pagamento e o teclado ficam sempre de fora.", 15, vi.suave));

        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(c);
        vi.mostrar(s);
        if (b != null && b.getBoolean("tema")) { // a tela foi refeita pela troca de aparência: volta para a opção escolhida
            View r = g.getChildAt(atual);
            r.postDelayed(() -> {
                r.requestRectangleOnScreen(new android.graphics.Rect(0, 0, r.getWidth(), r.getHeight()), true);
                r.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            }, 300);
        }
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putBoolean("tema", mudouTema);
    }

    @Override protected void onResume() {
        super.onResume();
        OlhoService.aoMudar = this::atualizar;
        atualizar();
        if (OlhoService.eu == null && !OlhoService.ligado(this)) // teste que ficou aberto quando o Argus foi desligado
            new Thread(() -> { if (Pasta.recuperar(getApplicationContext())) runOnUiThread(this::atualizar); }).start();
    }

    @Override protected void onPause() {
        OlhoService.aoMudar = null;
        super.onPause();
    }

    private static void mostrar(View v, boolean sim) { v.setVisibility(sim ? View.VISIBLE : View.GONE); }

    private void atualizar() {
        boolean ligado = OlhoService.ligado(this), pronto = OlhoService.eu != null, testando = !OlhoService.emTeste.isEmpty();
        String t = !ligado ? "O Argus está desligado na acessibilidade." : testando ? "Testando " + OlhoService.nomeEmTeste + "."
            : pronto ? "O Argus está ligado e pronto." : "O Argus está ligado, mas o Android ainda não abriu o serviço. Se continuar assim, desligue e ligue de novo.";
        if (!t.contentEquals(situacao.getText())) situacao.setText(t);
        mostrar(ligar, !pronto);
        mostrar(ajudaLigar, !ligado);
        mostrar(notificacao, !OlhoService.podeNotificar(this));
        comecar.setEnabled(pronto);
        comecar.setAlpha(pronto ? 1f : 0.5f);
        mostrar(comecar, !testando);
        mostrar(voltar, testando);
        mostrar(terminar, testando);
        boolean tem = Pasta.temUltimo(this);
        resumo.setText(tem ? Pasta.resumoDoUltimo(this) + ". Fica em Download, Argus." : "Nenhum relatório ainda.");
        mostrar(ver, tem);
        mostrar(copiar, tem);
        mostrar(compartilhar, tem);
    }

    private void ajustes() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch (ActivityNotFoundException e) { situacao.announceForAccessibility("Não achei os ajustes de acessibilidade. Abra pelos ajustes do Android."); }
    }

    private void pedirNotificacao() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean jaNegou = Pasta.prefs(this).getBoolean("pediu_notificacao", false) && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS);
        Pasta.prefs(this).edit().putBoolean("pediu_notificacao", true).apply();
        if (jaNegou) startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        else requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override public void onRequestPermissionsResult(int n, String[] p, int[] r) {
        super.onRequestPermissionsResult(n, p, r);
        situacao.announceForAccessibility(OlhoService.podeNotificar(this) ? "Notificações permitidas." : "Notificações não permitidas. O botão de acessibilidade continua servindo.");
        atualizar();
    }

    private void voltarAoApp() {
        Intent i = getPackageManager().getLaunchIntentForPackage(OlhoService.emTeste);
        if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    static void copiar(Activity a, View fala) {
        String t = Pasta.textoDoUltimo(a);
        // a área de transferência passa por uma transação de tamanho limitado
        if (t.length() > 200_000) { fala.announceForAccessibility("O relatório é grande demais para copiar. Use Compartilhar."); return; }
        a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Relatório do Argus", t));
        fala.announceForAccessibility("Texto do relatório copiado.");
    }

    static void compartilhar(Activity a, View fala) {
        ArrayList<Uri> u = new ArrayList<>(Pasta.urisDoUltimo(a));
        Intent i = new Intent(u.isEmpty() ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        i.putExtra(Intent.EXTRA_SUBJECT, "Relatório do Argus: " + Pasta.resumoDoUltimo(a));
        if (u.isEmpty()) { // Android antigo: só o texto
            i.setType("text/plain").putExtra(Intent.EXTRA_TEXT, Analise.curto(Pasta.textoDoUltimo(a), 200_000));
        } else {
            i.setType("*/*").putExtra(Intent.EXTRA_TEXT, "Relatório do Argus: " + Pasta.resumoDoUltimo(a)).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u);
            ClipData c = ClipData.newRawUri("Relatório do Argus", u.get(0));
            for (int k = 1; k < u.size(); k++) c.addItem(new ClipData.Item(u.get(k)));
            i.setClipData(c);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try { a.startActivity(Intent.createChooser(i, "Compartilhar relatório")); }
        catch (RuntimeException e) { fala.announceForAccessibility("Não consegui compartilhar: " + e.getMessage()); }
    }
}

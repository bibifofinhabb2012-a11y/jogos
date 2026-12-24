package br.argus.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Lista de apps que podem ser testados. Tocar num deles começa o teste. */
public final class EscolherActivity extends Activity {
    private static final class App { String nome, pacote; Drawable icone; }

    private final Handler h = new Handler(Looper.getMainLooper());
    private List<App> todos = new ArrayList<>();
    private Lista<App> lista;
    private TextView quantos;
    private EditText busca;
    private Visual vi;
    private boolean escolheu;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        vi = new Visual(this);
        LinearLayout c = vi.coluna();
        c.setPadding(vi.dp(20), vi.dp(16), vi.dp(20), 0);
        c.addView(vi.titulo("Escolher app para testar", 26));
        busca = vi.campo("Procurar app pelo nome");
        busca.setSingleLine(true);
        c.addView(busca);
        quantos = vi.texto("Carregando a lista de apps.", 16, vi.suave);
        quantos.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        c.addView(quantos);
        lista = new Lista<>(true, this::linha);
        ListView l = new ListView(this);
        l.setDivider(null);
        l.setAdapter(lista);
        l.setOnItemClickListener((p, v, i, id) -> escolher(lista.getItem(i)));
        c.addView(l, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout raiz = new LinearLayout(this);
        raiz.addView(c, new LinearLayout.LayoutParams(-1, -1));
        vi.mostrar(raiz);
        busca.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int n, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int n, int d) { }
            @Override public void afterTextChanged(Editable e) { h.removeCallbacks(filtrar); h.postDelayed(filtrar, 400); }
        });
        new Thread(this::carregar).start();
    }

    private void carregar() {
        PackageManager pm = getPackageManager();
        List<App> r = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (ResolveInfo i : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            App a = new App();
            a.pacote = i.activityInfo.packageName;
            a.nome = Analise.limpo(i.activityInfo.applicationInfo.loadLabel(pm));
            if (!vistos.add(a.pacote) || OlhoService.recusa(this, a.pacote, a.nome) != null) continue;
            a.icone = i.activityInfo.applicationInfo.loadIcon(pm);
            r.add(a);
        }
        Collator ordem = Collator.getInstance(Teste.BR);
        r.sort((x, y) -> ordem.compare(x.nome, y.nome));
        runOnUiThread(() -> { todos = r; filtrar.run(); });
    }

    private final Runnable filtrar = () -> {
        String q = Restritos.semAcento(busca.getText().toString()).trim();
        List<App> r = new ArrayList<>();
        for (App a : todos) if (q.isEmpty() || Restritos.semAcento(a.nome).contains(q)) r.add(a);
        lista.trocar(r);
        quantos.setText(r.isEmpty() ? "Nenhum app com esse nome." : r.size() == 1 ? "1 app." : r.size() + " apps. Os de banco e de pagamento não aparecem.");
    };

    private View linha(App a, View velha) {
        LinearLayout l = (LinearLayout) velha;
        if (l == null) {
            l = new LinearLayout(this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setMinimumHeight(vi.dp(64));
            ImageView i = new ImageView(this);
            i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            l.addView(i, new LinearLayout.LayoutParams(vi.dp(44), vi.dp(44)));
            TextView t = vi.texto("", 18, vi.letra);
            t.setPadding(vi.dp(16), vi.dp(8), 0, vi.dp(8));
            l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        ((ImageView) l.getChildAt(0)).setImageDrawable(a.icone);
        ((TextView) l.getChildAt(1)).setText(a.nome);
        return l;
    }

    private void escolher(App a) {
        OlhoService s = OlhoService.eu;
        if (s == null) { quantos.setText("Não deu: " + OlhoService.DESLIGADO + "."); return; }
        if (escolheu) return;
        escolheu = true;
        s.pedir(() -> s.comecar(a.pacote));
        finish();
    }

    @Override protected void onDestroy() { h.removeCallbacks(filtrar); super.onDestroy(); }
}

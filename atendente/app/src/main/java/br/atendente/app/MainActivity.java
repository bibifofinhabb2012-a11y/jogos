package br.atendente.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * A tela do app. Na primeira vez: pede as permissões (notificações e bateria) e mostra um formulário com o que o
 * instalador do Termux perguntava (seu nome, usuário e senha do painel, números, Pix). Depois: uma barra com o estado
 * do atendimento e os botões, e embaixo o painel (a mesma página do computador, servida pelo próprio celular).
 * O painel importa perfis (escolher arquivo) e exporta (salvar arquivo): o WebView entrega isso ao Android.
 * Tudo em views nativas com rótulos, para o TalkBack ler bem.
 */
public class MainActivity extends Activity implements Atualizar.Ouvinte {
    private static final int PEDIDO_NOTIFICACAO = 1;
    private static final int PEDIDO_ARQUIVO = 2;
    private static final int PEDIDO_SALVAR = 3;
    private android.webkit.ValueCallback<Uri[]> escolha;
    private String baixando;
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout raiz;
    private TextView estado;
    private Button ligar, atualizar;
    private WebView painel;
    private boolean painelAberto = false;
    private Atualizar atualizador;
    private JSONObject versaoNova;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        atualizador = new Atualizar(this);
        Atualizar.ouvinte = this;
        if (!Node.prefs(this).getBoolean("configurado", false)) mostrarFormulario();
        else mostrarPainel();
        pedirPermissoes();
    }

    @Override protected void onResume() {
        super.onResume();
        Atualizar.ouvinte = this;
        Atualizar.telaAberta = this;
        Servico.aoMudar = this::mostrarEstado;
        mostrarEstado();
        // estava ligado, mas o Android não deixou religar em segundo plano: com a tela aberta, pode
        if (Node.prefs(this).getBoolean("configurado", false) && Servico.deveFicarLigado(this) && "desligado".equals(Servico.estado)) {
            try { Servico.ligar(this); } catch (Exception e) { /* tenta no botão */ }
        }
        String novo = atualizador.acabouDeAtualizar();
        if (!novo.isEmpty()) {
            try {
                JSONObject j = new JSONObject(novo);
                mostrarAviso("Atualizado para a versão " + j.optString("versao"), j.optString("novidades"));
            } catch (Exception e) { /* nada */ }
        }
        verificarAtualizacao(false);
    }

    @Override protected void onPause() {
        Servico.aoMudar = null;
        super.onPause();
    }

    // ---------- permissões ----------

    /** Notificações (Android 13 ou mais novo), depois ficar fora da economia de bateria. Cada uma é pedida uma vez sozinha; o botão Permissões pede de novo. */
    private void pedirPermissoes() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !Node.prefs(this).getBoolean("pediuNotificacao", false)) {
            Node.prefs(this).edit().putBoolean("pediuNotificacao", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PEDIDO_NOTIFICACAO);
            return;
        }
        if (!semEconomia() && !Node.prefs(this).getBoolean("pediuBateria", false)) {
            Node.prefs(this).edit().putBoolean("pediuBateria", true).apply();
            pedirBateria();
        }
    }

    @Override public void onRequestPermissionsResult(int pedido, String[] p, int[] r) {
        if (pedido == PEDIDO_NOTIFICACAO) h.postDelayed(this::pedirPermissoes, 400);
    }

    private boolean semEconomia() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    @SuppressWarnings("BatteryLife")
    private void pedirBateria() {
        try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception x) { /* nada */ }
        }
    }

    private void telaPermissoes() {
        boolean notif = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean bat = semEconomia();
        boolean det = Detector.permitido(this);
        String txt = "Notificações: " + (notif ? "permitidas." : "não permitidas. Sem elas você não vê o aviso de que o atendimento está ligado.")
                + "\nBateria: " + (bat ? "sem restrição. O Android não desliga o atendimento." : "com economia. O Android pode desligar o atendimento com a tela apagada.")
                + "\nChamada do WhatsApp e Não perturbe: " + (det ? "detectados. As situações entram sozinhas." : "não detectados. Sem isso, a situação Em chamada só liga se você escolher ou se o Lançador avisar. Só lê a categoria da notificação, nunca as mensagens.");
        AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle("Permissões").setMessage(txt).setNegativeButton("Fechar", null);
        if (!notif) d.setPositiveButton("Permitir notificações", (x, y) -> {
            if (Build.VERSION.SDK_INT >= 33 && (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) || !Node.prefs(this).getBoolean("pediuNotificacao", false))) {
                Node.prefs(this).edit().putBoolean("pediuNotificacao", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PEDIDO_NOTIFICACAO);
            } else {
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            }
        });
        else if (!bat) d.setPositiveButton("Tirar da economia de bateria", (x, y) -> pedirBateria());
        if (!det) d.setNeutralButton("Detectar chamadas", (x, y) -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { /* nada */ }
        });
        d.show();
    }

    // ---------- primeira vez: formulário ----------

    private EditText campo(LinearLayout l, String rotulo, String dica, int tipo, String valor) {
        TextView t = new TextView(this);
        t.setText(rotulo);
        t.setTextSize(17);
        t.setPadding(0, dp(14), 0, dp(2));
        EditText e = new EditText(this);
        e.setInputType(tipo);
        e.setHint(dica);
        e.setText(valor);
        e.setId(View.generateViewId());
        t.setLabelFor(e.getId());
        l.addView(t);
        l.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private TextView titulo(LinearLayout l, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(21);
        t.setPadding(0, dp(22), 0, dp(4));
        t.setAccessibilityHeading(true);
        l.addView(t);
        return t;
    }

    private void mostrarFormulario() {
        painelAberto = false;
        ScrollView sv = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(12), dp(18), dp(40));
        sv.addView(l);
        sv.setFitsSystemWindows(true);

        boolean refazendo = Node.prefs(this).getBoolean("configurado", false);
        titulo(l, "Atendente");
        TextView intro = new TextView(this);
        intro.setText(refazendo
                ? "Refazer a configuração. Pedidos, clientes e a conexão do WhatsApp continuam como estão."
                : "Boas-vindas ao Atendente. Responda estas perguntas uma vez. Depois o painel abre aqui mesmo e o atendimento fica ligado com uma notificação, sem Termux.");
        intro.setTextSize(16);
        l.addView(intro);

        titulo(l, "Você, para entrar no painel");
        int texto = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        EditText nome = campo(l, "Seu nome", "", texto, "");
        EditText usuario = campo(l, "Nome de usuário, sem espaços", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, Node.prefs(this).getString("usuario", ""));
        EditText senha = campo(l, "Senha do painel, com pelo menos 8 letras ou números", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, "");
        EditText tel = campo(l, "Seu WhatsApp, com DDD, para receber links de acesso ao painel", "Por exemplo, 51999990000", InputType.TYPE_CLASS_PHONE, "");

        titulo(l, "O atendimento");
        TextView rm = new TextView(this);
        rm.setText("Tipo de atendimento. Dá para trocar depois no painel, em Perfil, e importar um perfil seu.");
        rm.setTextSize(17);
        rm.setPadding(0, dp(14), 0, dp(2));
        l.addView(rm);
        java.util.List<String> nomesModelos = new java.util.ArrayList<>();
        java.util.List<String> idsModelos = new java.util.ArrayList<>();
        if (refazendo) { nomesModelos.add("Manter o atendimento de agora"); idsModelos.add(""); }
        String[][] modelos = {
                {"mago", "Mago: oráculos e trabalhos espirituais, com Pix"},
                {"agendamento", "Agendamento de horários, sem pagamento antes"},
                {"loja", "Loja com entrega: pedido, endereço e Pix"},
                {"duvidas", "Só dúvidas: respostas prontas e falar com uma pessoa"},
                {"mensagens", "Mensagens programadas: carta do dia, signos"},
                {"-", "Em branco: monto tudo no painel"}};
        for (String[] m : modelos) { idsModelos.add(m[0]); nomesModelos.add(m[1]); }
        Spinner modelo = new Spinner(this);
        modelo.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, nomesModelos));
        modelo.setContentDescription("Tipo de atendimento");
        l.addView(modelo);
        EditText nomeAtendente = campo(l, "Nome de quem atende, para as mensagens (pode ficar em branco)", "Por exemplo, Mago, ou o nome da loja", texto, "");
        EditText telAtendente = campo(l, "WhatsApp que vai atender os clientes, com DDD", "Por exemplo, 51988880000", InputType.TYPE_CLASS_PHONE, "");

        titulo(l, "Pix, se você cobra antes");
        TextView rt = new TextView(this);
        rt.setText("Tipo de chave Pix. Deixe a chave em branco se não cobra pelo Pix; dá para preencher depois no painel.");
        rt.setTextSize(17);
        rt.setPadding(0, dp(14), 0, dp(2));
        l.addView(rt);
        Spinner tipo = new Spinner(this);
        tipo.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"CPF", "Celular", "E-mail", "Aleatória", "CNPJ"}));
        tipo.setContentDescription("Tipo de chave Pix");
        l.addView(tipo);
        EditText chave = campo(l, "Chave Pix", "", InputType.TYPE_CLASS_TEXT, "");
        EditText titular = campo(l, "Nome do titular da conta", "", texto, "");
        EditText banco = campo(l, "Banco", "Por exemplo, Nubank", texto, "");

        TextView aviso = new TextView(this);
        aviso.setTextSize(16);
        aviso.setPadding(0, dp(16), 0, dp(8));
        aviso.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Button salvar = new Button(this);
        salvar.setText(refazendo ? "Salvar" : "Salvar e ligar o atendimento");
        l.addView(salvar);
        l.addView(aviso);
        if (refazendo) {
            Button cancelar = new Button(this);
            cancelar.setText("Cancelar e voltar ao painel");
            cancelar.setOnClickListener(v -> mostrarPainel());
            l.addView(cancelar);
        }

        salvar.setOnClickListener(v -> {
            String n = nome.getText().toString().trim();
            String u = usuario.getText().toString().replace(" ", "").toLowerCase(java.util.Locale.ROOT);
            String s = senha.getText().toString();
            String t = digitos(tel.getText().toString());
            String na = nomeAtendente.getText().toString().trim();
            String ta = digitos(telAtendente.getText().toString());
            String idModelo = idsModelos.get(modelo.getSelectedItemPosition());
            String erro = n.isEmpty() ? "Falta o seu nome." : u.isEmpty() ? "Falta o nome de usuário." : s.length() < 8 ? "A senha precisa de pelo menos 8 caracteres."
                    : t.length() < 12 ? "O seu WhatsApp precisa ter DDD e número." : ta.length() < 12 ? "O WhatsApp que vai atender precisa ter DDD e número." : "";
            if (!erro.isEmpty()) { aviso.setText(erro); aviso.announceForAccessibility(erro); return; }
            salvar.setEnabled(false);
            aviso.setText("Preparando o atendimento. Na primeira vez leva até um minuto.");
            aviso.announceForAccessibility(aviso.getText());
            String pixTipo = tipo.getSelectedItem().toString();
            String pc = chave.getText().toString().trim(), pt = titular.getText().toString().trim(), pb = banco.getText().toString().trim();
            new Thread(() -> {
                try {
                    Map<String, String> env = new HashMap<>();
                    env.put("SENHA_PAINEL", s);
                    Node.rodar(this, env, "scripts/usuario.js", "--nome", n, "--usuario", u, "--numero", t);
                    // o número que atende também entra no painel: ele pede o link escrevendo "painel" para si mesmo
                    if (!ta.equals(t)) Node.rodar(this, null, "scripts/usuario.js", "--nome", na.isEmpty() ? "Atendimento" : na, "--numero", ta);
                    if (!idModelo.isEmpty() && !idModelo.equals("-")) Node.rodar(this, null, "scripts/perfil.js", "usar", idModelo);
                    java.util.List<String> aj = new java.util.ArrayList<>();
                    aj.add("scripts/ajustes.js");
                    if (!na.isEmpty()) aj.add("nome_atendente=" + na); // em branco: fica o do modelo
                    if (!pc.isEmpty()) {
                        aj.add("pix_tipo=" + pixTipo);
                        aj.add("pix_chave=" + pc);
                        if (!pt.isEmpty()) aj.add("pix_titular=" + pt);
                        if (!pb.isEmpty()) aj.add("pix_banco=" + pb);
                    }
                    if (aj.size() > 1) Node.rodar(this, null, aj.toArray(new String[0]));
                    Node.prefs(this).edit().putBoolean("configurado", true).putString("usuario", u).apply();
                    runOnUiThread(() -> {
                        Toast.makeText(this, "Pronto. Ligando o atendimento.", Toast.LENGTH_LONG).show();
                        Servico.ligar(this); // já ligado: continua; o programa lê os ajustes novos na hora
                        mostrarPainel();
                    });
                } catch (Exception e) {
                    String m = "Não deu certo: " + e.getMessage();
                    runOnUiThread(() -> { salvar.setEnabled(true); aviso.setText(m); aviso.announceForAccessibility(m); });
                }
            }).start();
        });
        setContentView(sv);
    }

    private static String digitos(String s) {
        String d = s.replaceAll("[^0-9]", "");
        if (d.length() >= 10 && d.length() <= 11) d = "55" + d; // número brasileiro sem o 55
        return d;
    }

    // ---------- painel ----------

    private Button botao(LinearLayout l, String texto, View.OnClickListener c) {
        Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setOnClickListener(c);
        l.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return b;
    }

    private void mostrarPainel() {
        painelAberto = true;
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setFitsSystemWindows(true);

        estado = new TextView(this);
        estado.setTextSize(16);
        estado.setPadding(dp(12), dp(8), dp(12), dp(4));
        estado.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        raiz.addView(estado);

        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        ligar = botao(barra, "Ligar", v -> {
            if (Servico.deveFicarLigado(this)) Servico.desligar(this); else Servico.ligar(this);
            h.postDelayed(this::mostrarEstado, 300);
        });
        botao(barra, "Recarregar", v -> abrirPainel());
        botao(barra, "Mais opções", v -> menu());
        raiz.addView(barra);

        atualizar = new Button(this);
        atualizar.setAllCaps(false);
        atualizar.setVisibility(View.GONE);
        atualizar.setOnClickListener(v -> baixarAtualizacao());
        raiz.addView(atualizar);

        painel = new WebView(this);
        WebSettings ws = painel.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setTextZoom(100);
        CookieManager.getInstance().setAcceptCookie(true);
        painel.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost() == null ? "" : u.getHost();
                if (host.equals("127.0.0.1") || host.equals("localhost")) {
                    if (host.equals("localhost")) { v.loadUrl(u.toString().replaceFirst("//localhost", "//127.0.0.1")); return true; }
                    return false;
                }
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* nada */ }
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                v.loadDataWithBaseURL(null, "<html lang='pt-BR'><body style='font-size:20px;padding:16px'><h1>O painel ainda não abriu</h1><p>"
                        + (Servico.deveFicarLigado(MainActivity.this) ? "O atendimento está ligando. O painel abre sozinho em alguns segundos." : "O atendimento está desligado. Toque em Ligar, no alto da tela.")
                        + "</p></body></html>", "text/html", "UTF-8", null);
                if (Servico.deveFicarLigado(MainActivity.this)) h.postDelayed(() -> { if (painelAberto) abrirPainel(); }, 4000);
            }
        });
        painel.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, android.webkit.ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (escolha != null) escolha.onReceiveValue(null);
                escolha = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, PEDIDO_ARQUIVO); } catch (Exception e) { escolha = null; return false; }
                return true;
            }
        });
        // Exportar perfil: o painel manda baixar o arquivo; aqui a pessoa escolhe onde salvar
        painel.setDownloadListener((url, agente, disposicao, tipo, tamanho) -> {
            String nome = "perfil.json";
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("filename=\"?([^\";]+)").matcher(disposicao == null ? "" : disposicao);
            if (m.find()) nome = m.group(1);
            baixando = url;
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, nome);
            try { startActivityForResult(i, PEDIDO_SALVAR); } catch (Exception e) { Toast.makeText(this, "Não consegui abrir a tela de salvar.", Toast.LENGTH_LONG).show(); }
        });
        raiz.addView(painel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(raiz);
        mostrarEstado();
        abrirPainel();
    }

    private void abrirPainel() {
        if (painel == null) return;
        String atual = painel.getUrl();
        if (atual != null && atual.startsWith(Node.ENDERECO)) painel.reload();
        else painel.loadUrl(Node.ENDERECO + "/");
    }

    private String ultimoEstado = "";

    private void mostrarEstado() {
        if (!painelAberto || estado == null) return;
        String f = Servico.frase();
        boolean quer = Servico.deveFicarLigado(this);
        if (!quer && !"desligado".equals(Servico.estado)) f = "Desligando o atendimento.";
        estado.setText(f);
        ligar.setText(quer ? "Desligar" : "Ligar");
        ligar.setContentDescription(quer ? "Desligar o atendimento" : "Ligar o atendimento");
        // acabou de ligar: abre o painel
        if ("ligado".equals(Servico.estado) && !"ligado".equals(ultimoEstado)) h.postDelayed(this::abrirPainel, 1500);
        ultimoEstado = Servico.estado;
    }

    private void menu() {
        String[] itens = {"Registro do atendimento", "Permissões", "Procurar atualização", "Refazer a configuração inicial",
                Lancador.ligado(this) ? "Desligar do Lançador" : "Ligar ao Lançador Acessível", "Sobre"};
        new AlertDialog.Builder(this).setTitle("Mais opções").setItems(itens, (d, i) -> {
            switch (i) {
                case 0: verRegistro(); break;
                case 1: telaPermissoes(); break;
                case 2: verificarAtualizacao(true); procurarPrograma(); break;
                case 3:
                    new AlertDialog.Builder(this).setTitle("Refazer a configuração?")
                            .setMessage("Você responde as perguntas de novo: usuário, senha, números, tipo de atendimento e Pix. Pedidos, clientes e a conexão do WhatsApp continuam como estão.")
                            .setPositiveButton("Refazer", (x, y) -> mostrarFormulario()).setNegativeButton("Cancelar", null).show();
                    break;
                case 4:
                    if (Lancador.ligado(this)) {
                        Lancador.desligar(this);
                        mostrarAviso("Desligado do Lançador", "O Lançador não vê mais os pedidos nem manda comandos. Os avisos continuam nas notificações. Para ligar de novo, use o Lançador: Configurações, Apps que complementam o Lançador, Atendente.");
                    } else {
                        mostrarAviso("Ligar ao Lançador Acessível", "A ligação se faz pelo Lançador: Configurações, Apps que complementam o Lançador, Atendente, Ligar ao Lançador. Ele pergunta aqui se você aceita.");
                    }
                    break;
                default:
                    String v = "";
                    try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { /* nada */ }
                    mostrarAviso("Atendente " + v, "Node.js " + Node.versaoDoNode(this) + ".\nPrograma do atendimento: " + Node.versaoPrograma(this) + (Node.usaBaixado(this) ? ", baixado depois do app" : ", o que veio no app")
                            + ".\nO painel também abre no navegador deste celular, em " + Node.ENDERECO + ".");
            }
        }).setNegativeButton("Fechar", null).show();
    }

    private void verRegistro() {
        String txt = "Ainda vazio.";
        File f = Node.registro(this);
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long ini = Math.max(0, r.length() - 6000);
            byte[] b = new byte[(int) (r.length() - ini)];
            r.seek(ini);
            r.readFully(b);
            txt = new String(b, StandardCharsets.UTF_8);
            if (ini > 0) txt = txt.substring(Math.max(0, txt.indexOf('\n') + 1));
        } catch (Exception e) { /* sem registro */ }
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextIsSelectable(true);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        String copia = txt;
        new AlertDialog.Builder(this).setTitle("Registro do atendimento (o fim)").setView(sv)
                .setPositiveButton("Compartilhar", (d, i) -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, copia), "Compartilhar o registro")))
                .setNegativeButton("Fechar", null).show();
        h.post(() -> sv.fullScroll(View.FOCUS_DOWN));
    }

    private void mostrarAviso(String titulo, String texto) {
        new AlertDialog.Builder(this).setTitle(titulo).setMessage(texto).setPositiveButton("Certo", null).show();
    }

    @Override public void onBackPressed() {
        if (painelAberto && painel != null && painel.canGoBack()) painel.goBack();
        else super.onBackPressed();
    }

    @Override protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        Uri uri = resultado == RESULT_OK && dados != null ? dados.getData() : null;
        if (pedido == PEDIDO_ARQUIVO && escolha != null) {
            escolha.onReceiveValue(uri == null ? null : new Uri[]{uri});
            escolha = null;
        } else if (pedido == PEDIDO_SALVAR && uri != null && baixando != null) {
            String url = baixando;
            baixando = null;
            new Thread(() -> {
                String msg;
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) c.setRequestProperty("Cookie", cookie);
                    try (java.io.InputStream in = c.getInputStream(); java.io.OutputStream o = getContentResolver().openOutputStream(uri)) {
                        byte[] b = new byte[65536];
                        int n;
                        while ((n = in.read(b)) > 0) o.write(b, 0, n);
                    } finally { c.disconnect(); }
                    msg = "Perfil salvo.";
                } catch (Exception e) { msg = "Não consegui salvar o perfil: " + e.getMessage(); }
                String fm = msg;
                runOnUiThread(() -> { Toast.makeText(this, fm, Toast.LENGTH_LONG).show(); if (estado != null) estado.announceForAccessibility(fm); });
            }).start();
        }
    }

    private void procurarPrograma() {
        new Thread(() -> {
            ProgramaNovo.Resultado r = ProgramaNovo.procurar(this);
            if (r.novo) Servico.reiniciar(this);
            runOnUiThread(() -> mostrarAviso("Programa do atendimento", r.texto));
        }).start();
    }

    // ---------- atualização ----------

    private boolean perguntouAgora = false;

    private void verificarAtualizacao(boolean pedido) {
        long ultima = Atualizar.prefs(this).getLong("verificou", 0);
        if (!pedido && System.currentTimeMillis() - ultima < 6 * 3600_000L) return;
        Atualizar.prefs(this).edit().putLong("verificou", System.currentTimeMillis()).apply();
        perguntouAgora = pedido;
        atualizador.verificar();
    }

    private void baixarAtualizacao() {
        if (atualizar != null) { atualizar.setEnabled(false); atualizar.setText("Baixando a atualização."); }
        atualizador.baixar();
    }

    @Override public void verificada(JSONObject j, String erro) {
        boolean pedido = perguntouAgora;
        perguntouAgora = false;
        if (j == null) { if (pedido) mostrarAviso("Atualização", "Não consegui ver: " + erro); return; }
        if (j.optInt("versionCode") <= Atualizar.versaoInstalada(this)) {
            if (pedido) mostrarAviso("Atualização", "Você já tem a versão mais nova.");
            return;
        }
        versaoNova = j;
        String txt = "Atualizar para a versão " + j.optString("versionName");
        if (atualizar != null) { atualizar.setText(txt); atualizar.setEnabled(true); atualizar.setVisibility(View.VISIBLE); }
        if (pedido || j.optBoolean("baixada")) {
            new AlertDialog.Builder(this).setTitle("Versão " + j.optString("versionName") + " disponível")
                    .setMessage(j.optString("novidades", "Melhorias."))
                    .setPositiveButton("Atualizar", (d, i) -> baixarAtualizacao()).setNegativeButton("Depois", null).show();
        }
    }

    @Override public void progresso(int pct) {
        if (atualizar != null) atualizar.setText("Baixando a atualização: " + pct + " por cento.");
    }

    @Override public void baixada(boolean ok, String erro) {
        if (!ok) {
            if (atualizar != null) { atualizar.setEnabled(true); atualizar.setText("Tentar atualizar de novo"); }
            mostrarAviso("Atualização", "Não consegui baixar: " + erro);
            return;
        }
        if (atualizar != null) atualizar.setText("Instalando a atualização.");
        atualizador.instalar();
    }

    @Override public void resultado(String tipo, String erro) {
        if (atualizar != null) { atualizar.setEnabled(true); atualizar.setText(versaoNova == null ? "Atualizar" : "Atualizar para a versão " + versaoNova.optString("versionName")); }
        switch (tipo) {
            case "permissao": mostrarAviso("Atualização", "Permita que o Atendente instale apps, volte aqui e toque em Atualizar de novo."); break;
            case "perguntar": break; // o Android pergunta na primeira vez
            case "cancelada": Toast.makeText(this, "Atualização cancelada.", Toast.LENGTH_LONG).show(); break;
            default: mostrarAviso("Atualização", "Não consegui instalar: " + erro);
        }
    }
}

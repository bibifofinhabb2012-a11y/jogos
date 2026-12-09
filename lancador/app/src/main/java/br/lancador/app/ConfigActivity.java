package br.lancador.app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Configurações (1.4): uma janela com as categorias, como os Ajustes do Android 15; cada categoria abre outra janela
 * (outra ConfigActivity com o extra "secao"). Opções de ligar e desligar são interruptores; escolhas abrem uma lista
 * de opções na mesma janela (Voltar volta à categoria). Nada de caixas de diálogo para ajustes.
 */
public class ConfigActivity extends TelaBase {
    private static final int P_BLOQUEIO = 1, P_SALVAR = 2, P_ABRIR = 3, P_PERM = 4;
    private String secao;
    private Dados d;
    private Runnable naEscolha = null; // escolhendo uma opção: Voltar volta para a categoria

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        secao = getIntent().getStringExtra("secao");
        if (secao == null) secao = "";
        botaoBarra("Voltar", this::onBackPressed);
    }

    @Override protected void onResume() { super.onResume(); d = Dados.ler(this); if (naEscolha == null) desenhar(); }

    @Override public void onBackPressed() {
        if (naEscolha != null) { naEscolha = null; desenhar(); return; }
        super.onBackPressed();
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx > 0) { onBackPressed(); return true; } return false; }

    private void abrir(String s) { startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", s)); }
    private void mudou() { MainActivity.recarregar = true; }
    private void lancador(String fazer) { startActivity(new Intent(this, MainActivity.class).putExtra("fazer", fazer)); }

    private void desenhar() {
        limpar();
        switch (secao) {
            case "telas": telas(); break;
            case "gestos": gestos(); break;
            case "ia": ia(); break;
            case "chave": chave(); break;
            case "notificacoes": notificacoes(); break;
            case "aparencia": aparencia(); break;
            case "widgets": widgets(); break;
            case "copia": copia(); break;
            case "atualizacoes": atualizacoes(); break;
            case "ajuda": ajuda(); break;
            default: inicio();
        }
    }

    // ---------------------------------------------------------------- Início

    private void inicio() {
        fixarTitulo("Configurações");
        entrada("Telas e ícones", "colunas, tamanho, nomes, apps novos, tela inicial padrão", () -> abrir("telas"));
        entrada("Gestos e botões", Visual.botoesFixos(this) ? "botões fixos aparecendo" : "só gestos, sem botões fixos", () -> abrir("gestos"));
        entrada("Funções de IA", IA.chave(this).isEmpty() ? "falta a chave" : IA.nomeServico(this) + ", " + quantosModoIA() + " funções automáticas ligadas", () -> abrir("ia"));
        entrada("Notificações", Avisos.permitido(this) ? "acesso dado" : "falta o acesso", () -> abrir("notificacoes"));
        entrada("Aparência", "papel de parede, modo escuro, ícones, letras, relógio, doca, animações", () -> abrir("aparencia"));
        entrada("Widgets", "bateria, tempo e agenda embaixo da data", () -> abrir("widgets"));
        entrada("Central de controle e Shizuku", Privilegio.estado(this), () -> startActivity(new Intent(this, CentralActivity.class)));
        entrada("Arquivos e conectar ao computador", null, () -> startActivity(new Intent(this, ArquivosActivity.class)));
        entrada("Bateria", "deixar o Lançador sem restrições, para os números de notificação não pararem", this::semRestricoes);
        entrada("Cópia de segurança", "guardar e restaurar telas, doca e ajustes", () -> abrir("copia"));
        entrada("Atualizações", "versão " + versao() + (MainActivity.versaoNova != null ? ", há a " + MainActivity.versaoNova : ""), () -> abrir("atualizacoes"));
        entrada("Tornar este o lançador do celular", null, this::virarPadrao);
        entrada("Como usar", null, () -> abrir("ajuda"));
    }

    private int quantosModoIA() {
        int n = 0;
        for (String k : new String[]{ModoIA.ICONES, ModoIA.RESUMO, ModoIA.RESPOSTAS, ModoIA.ARQUIVOS, ModoIA.DESBLOQUEAR, ModoIA.SACUDIR}) if (ModoIA.marcado(this, k)) n++;
        return n;
    }

    private String versao() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    // ---------------------------------------------------------------- Escolhas (como os botões de rádio dos Ajustes)

    interface AoEscolher { void escolheu(int k); }

    private void escolher(String titulo, String[] nomes, int atual, AoEscolher ao) {
        naEscolha = () -> {};
        limpar();
        fixarTitulo(titulo);
        android.widget.Button foco = null;
        for (int k = 0; k < nomes.length; k++) {
            int j = k;
            android.widget.Button b = opcao(nomes[k], k == atual, () -> { ao.escolheu(j); naEscolha = null; desenhar(); });
            if (k == atual) foco = b;
        }
        focar(foco != null ? foco : titulo());
    }
    private android.view.View titulo() { return titulo; }

    // ---------------------------------------------------------------- Telas e ícones

    private void telas() {
        fixarTitulo("Telas e ícones");
        entrada("Colunas", String.valueOf(d.colunas), () -> escolher("Colunas", new String[]{"3", "4", "5", "6"}, d.colunas - 3, k -> { d.colunas = k + 3; d.salvar(); mudou(); }));
        String[] tam = {"Pequeno", "Normal", "Grande"};
        entrada("Tamanho dos ícones", tam[d.tamanho].toLowerCase(Locale.ROOT), () -> escolher("Tamanho dos ícones", tam, d.tamanho, k -> { d.tamanho = k; d.salvar(); mudou(); }));
        String[] forma = {"Como cada app desenhou", "Redondo", "Quadrado arredondado"};
        entrada("Formato dos ícones", forma[d.formaIcone].toLowerCase(Locale.ROOT), () -> escolher("Formato dos ícones", forma, d.formaIcone, k -> { d.formaIcone = k; d.salvar(); mudou(); }));
        entrada("Pacote de ícones", nomePacote(), this::escolherPacote);
        interruptor("Nomes embaixo dos ícones", "o leitor de tela fala os nomes de qualquer jeito", d.mostrarNomes, v -> { d.mostrarNomes = v; d.salvar(); mudou(); });
        interruptor("Apps instalados vão para a última tela", "desligado, ficam só em Todos os apps", d.novosNaTela, v -> { d.novosNaTela = v; d.salvar(); mudou(); });
        interruptor("Número de notificações nos ícones", "o leitor de tela fala quantas de qualquer jeito", Visual.contador(this), v -> { Visual.prefs(this).edit().putBoolean("contador", v).apply(); mudou(); });
        cabecalho("Começar do zero");
        linha("Esvaziar todas as telas", "Esvaziar todas as telas: fica uma tela vazia; a doca não muda; dá para desfazer", () -> {
            d.lembrar();
            d.telas.clear();
            d.telas.add(new Dados.Tela());
            d.salvar();
            mudou();
            falar("Telas esvaziadas. Para voltar: nas ações do título da tela, Desfazer a última mudança.");
        }, null);
    }

    private String nomePacote() {
        String pac = Visual.pacoteEscolhido(this);
        if (pac.isEmpty()) return "nenhum, os ícones dos apps";
        Map<String, String> ps = Visual.pacotes(this);
        return ps.containsKey(pac) ? ps.get(pac) : pac;
    }

    private void escolherPacote() {
        Map<String, String> ps = Visual.pacotes(this);
        List<String> ids = new ArrayList<>(ps.keySet());
        String[] nomes = new String[ids.size() + 2];
        nomes[0] = "Nenhum: os ícones dos próprios apps";
        for (int k = 0; k < ids.size(); k++) nomes[k + 1] = ps.get(ids.get(k));
        nomes[nomes.length - 1] = "Procurar pacotes de ícones na Play Store";
        int atual = ids.indexOf(Visual.pacoteEscolhido(this)) + 1;
        escolher("Pacote de ícones", nomes, atual, k -> {
            if (k == nomes.length - 1) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=icon%20pack&c=apps"))); } catch (Exception e) { falar("Não achei a Play Store."); }
                return;
            }
            Visual.prefs(this).edit().putString("pacoteIcones", k == 0 ? "" : ids.get(k - 1)).apply();
            mudou();
        });
    }

    // ---------------------------------------------------------------- Gestos

    private void gestos() {
        fixarTitulo("Gestos e botões");
        texto("Na tela inicial, com o TalkBack, deslize com dois dedos (sem o TalkBack, com um):\n"
                + "• Para a esquerda e a direita: troca de tela. Antes da primeira fica O que chegou; depois da última, Funções de IA.\n"
                + "• Para baixo, com a lista no alto: Central de controle.\n"
                + "• Para cima, com a lista no fim: Todos os apps.\n"
                + "Nas outras janelas, deslizar para o lado de volta fecha a janela.\n"
                + "O título da tela (o nome, como Tela 1) tem todas as ações: deslize para cima ou para baixo sobre ele, ou abra o menu de ações do TalkBack.");
        interruptor("Botões fixos na tela inicial", "a barra de cima (Procurar, Central, Chegou, Arquivos) e a de baixo (Anterior, Apps, IA, Ajustes, Próxima)",
                Visual.botoesFixos(this), v -> { Visual.prefs(this).edit().putBoolean("botoes", v).apply(); mudou(); falar(v ? "Botões aparecendo." : "Só gestos e as ações do título."); });
        interruptor("Sacudir o celular para falar com o Lançador", "só com o Lançador na frente; precisa da chave da IA",
                ModoIA.marcado(this, ModoIA.SACUDIR), v -> { ModoIA.marcar(this, ModoIA.SACUDIR, v); mudou(); });
    }

    // ---------------------------------------------------------------- Funções de IA

    private void ia() {
        fixarTitulo("Funções de IA");
        entrada("Serviço, chave e modelo", IA.chave(this).isEmpty() ? IA.nomeServico(this) + ", sem chave" : IA.nomeServico(this) + ", chave guardada", () -> abrir("chave"));
        entrada("Abrir as Funções de IA", "a página à direita da última tela", () -> startActivity(new Intent(this, FuncoesIAActivity.class)));
        cabecalho("Modo IA: o que a IA faz sozinha");
        texto("Cada função manda textos ou imagens para o " + IA.nomeServico(this) + ", com a sua chave. As do celular todo (ícones, arquivos) só rodam no Wi-Fi.");
        interruptor("Descrever os ícones", "a IA conta o desenho de cada ícone e para que o app serve; fica guardado e é lido junto com o nome",
                ModoIA.marcado(this, ModoIA.ICONES), v -> { ModoIA.marcar(this, ModoIA.ICONES, v); mudou(); });
        interruptor("Resumir o que chegou", "ao abrir O que chegou, um resumo no alto: primeiro o importante, propaganda no fim",
                ModoIA.marcado(this, ModoIA.RESUMO), v -> ModoIA.marcar(this, ModoIA.RESUMO, v));
        interruptor("Sugerir respostas", "ao responder uma mensagem, três respostas prontas para escolher",
                ModoIA.marcado(this, ModoIA.RESPOSTAS), v -> ModoIA.marcar(this, ModoIA.RESPOSTAS, v));
        interruptor("Descrever fotos nos Arquivos", "as imagens de cada pasta ganham uma descrição curta, lida junto com o nome",
                ModoIA.marcado(this, ModoIA.ARQUIVOS), v -> ModoIA.marcar(this, ModoIA.ARQUIVOS, v));
        interruptor("Resumo ao desbloquear", "hora, tempo, agenda e o que chegou, em poucas frases; no máximo a cada 3 horas",
                ModoIA.marcado(this, ModoIA.DESBLOQUEAR), v -> { ModoIA.marcar(this, ModoIA.DESBLOQUEAR, v); mudou(); });
        interruptor("Sacudir o celular para falar com o Lançador", null,
                ModoIA.marcado(this, ModoIA.SACUDIR), v -> { ModoIA.marcar(this, ModoIA.SACUDIR, v); mudou(); });
        cabecalho("Guardado");
        int n = ModoIA.quantosIcones(this);
        linha("Apagar as descrições de ícones guardadas", "Apagar as descrições de ícones guardadas, " + n, () -> { ModoIA.esquecerIcones(this); mudou(); falar("Apagadas."); desenhar(); }, null);
    }

    private void chave() {
        boolean groq = IA.eGroq(this);
        fixarTitulo("Serviço e chave da IA");
        String[] serv = {"Groq: muito rápido, transcreve áudio", "Gemini, da Google"};
        entrada("Serviço", IA.nomeServico(this), () -> escolher("Serviço da IA", serv, groq ? 0 : 1, k -> {
            IA.prefs(this).edit().putString("provedor", k == 0 ? "groq" : "gemini").apply();
            falar("Agora a IA usa o " + IA.nomeServico(this) + "." + (IA.chave(this).isEmpty() ? " Falta a chave dele." : ""));
        }));
        String atual = IA.chave(this);
        texto(atual.isEmpty() ? "Sem chave do " + IA.nomeServico(this) + "." : "Chave do " + IA.nomeServico(this) + " guardada.");
        linha("Obter a chave do " + IA.nomeServico(this), "Obter a chave do " + IA.nomeServico(this) + ": abre o site; copie a chave e volte", () -> {
            String site = groq ? "https://console.groq.com/keys" : "https://aistudio.google.com/apikey";
            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(site))); } catch (Exception e) { falar("Não achei um navegador."); }
        }, null);
        linha("Colar a chave copiada", null, this::colarChave, null);
        if (groq) {
            entrada("Modelo de texto", IA.modeloGroq(this), () -> modelosGroq("modelo_groq", "Modelo de texto", IA.GROQ_TEXTO, IA.modeloGroq(this)));
            entrada("Modelo de imagem", IA.modeloGroqVisao(this), () -> modelosGroq("modelo_groq_visao", "Modelo de imagem", IA.GROQ_VISAO, IA.modeloGroqVisao(this)));
        } else {
            int m = java.util.Arrays.asList(IA.MODELOS).indexOf(IA.modelo(this));
            entrada("Modelo", m >= 0 ? IA.NOMES_MODELOS[m] : IA.modelo(this), () -> escolher("Modelo do Gemini", IA.NOMES_MODELOS, m, k -> IA.prefs(this).edit().putString("modelo", IA.MODELOS[k]).apply()));
        }
        if (!atual.isEmpty()) linha("Apagar a chave do " + IA.nomeServico(this), null, () -> {
            IA.prefs(this).edit().remove(groq ? "chave_groq" : "chave").apply(); falar("Chave apagada."); desenhar(); }, null);
    }

    private void colarChave() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        CharSequence t = cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).coerceToText(this) : null;
        String c = t == null ? "" : t.toString().trim();
        if (c.length() < 20 || c.contains(" ")) { falar("A área de transferência não tem uma chave. Copie a chave no site e tente de novo."); return; }
        if (c.startsWith("gsk_")) IA.prefs(this).edit().putString("provedor", "groq").apply();
        else if (c.startsWith("AIza")) IA.prefs(this).edit().putString("provedor", "gemini").apply();
        IA.prefs(this).edit().putString(IA.eGroq(this) ? "chave_groq" : "chave", c).apply();
        falar("Chave do " + IA.nomeServico(this) + " guardada. A IA está pronta.");
        desenhar();
    }

    private void modelosGroq(String pref, String titulo, String[] conhecidos, String atual) {
        falar("Buscando os modelos…");
        rodarFora(() -> {
            List<String> l;
            try { l = IA.modelosDoGroq(this); } catch (Exception e) { l = new ArrayList<>(); }
            if (l.isEmpty()) l = new ArrayList<>(java.util.Arrays.asList(conhecidos));
            else {
                List<String> r = new ArrayList<>();
                for (String c : conhecidos) if (l.contains(c)) r.add(c);
                for (String c : l) if (!r.contains(c) && !c.contains("whisper") && !c.contains("guard") && !c.contains("tts")) r.add(c);
                l = r;
            }
            String[] nomes = l.toArray(new String[0]);
            h.post(() -> escolher(titulo, nomes, java.util.Arrays.asList(nomes).indexOf(atual), k -> IA.prefs(this).edit().putString(pref, nomes[k]).apply()));
        });
    }

    // ---------------------------------------------------------------- Notificações

    private void notificacoes() {
        fixarTitulo("Notificações");
        boolean ok = Avisos.permitido(this);
        texto(ok ? "O Lançador tem o Acesso a notificações: O que chegou e os números nos ícones funcionam." : "Falta o Acesso a notificações. Nada sai do celular.");
        if (!ok && Privilegio.pronto()) linha("Liberar pelo Shizuku", "Liberar pelo Shizuku: libera a configuração restrita e dá o acesso de uma vez",
                () -> ChegouActivity.liberarPeloShizuku(this, r -> h.post(() -> { falar(r ? "Acesso dado." : "O Shizuku não conseguiu."); desenhar(); })), null);
        linha(ok ? "Tela do Acesso a notificações" : "Dar o acesso a notificações", null, () -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { falar("Não achei a tela de ajuste."); }
        }, null);
        if (!ok && Build.VERSION.SDK_INT >= 33) linha("Abrir as informações do app", "Abrir as informações do app, para Permitir configurações restritas", () -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception e) { falar("Não achei a tela do app."); }
        }, null);
        interruptor("Número de notificações nos ícones", null, Visual.contador(this), v -> { Visual.prefs(this).edit().putBoolean("contador", v).apply(); mudou(); });
        interruptor("Resumir o que chegou com a IA", null, ModoIA.marcado(this, ModoIA.RESUMO), v -> ModoIA.marcar(this, ModoIA.RESUMO, v));
        interruptor("Sugerir respostas com a IA", null, ModoIA.marcado(this, ModoIA.RESPOSTAS), v -> ModoIA.marcar(this, ModoIA.RESPOSTAS, v));
    }

    // ---------------------------------------------------------------- Aparência

    private void visualInt(String chave, int v) { Visual.prefs(this).edit().putInt(chave, v).apply(); mudou(); }

    private void aparencia() {
        fixarTitulo("Aparência");
        SharedPreferences vp = Visual.prefs(this);
        entrada("Papel de parede da tela inicial", "HyperOS, foto da galeria ou outro app; com descrição", () -> lancador("papel"));
        entrada("Papel da tela de bloqueio", "uma foto da galeria", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(Intent.createChooser(i, "Escolha a imagem"), P_BLOQUEIO); } catch (Exception e) { falar("Não achei a galeria."); }
        });
        boolean escuro = vp.getInt("escuro", 0) == 2 && vp.getInt("cartao", 2) >= 3;
        interruptor("Modo escuro", "papel escurecido, cartão e doca escuros", escuro, v -> {
            vp.edit().putInt("escuro", v ? 2 : 0).putInt("cartao", v ? 3 : 2).putInt("doca", 0).apply(); mudou(); });
        entrada("Escurecer o papel de parede", Visual.NOMES_ESCURO[vp.getInt("escuro", 0)], () -> escolher("Escurecer o papel", Visual.NOMES_ESCURO, vp.getInt("escuro", 0), k -> visualInt("escuro", k)));
        entrada("Fundo do cartão dos ícones", Visual.NOMES_CARTAO[vp.getInt("cartao", 2)], () -> escolher("Fundo do cartão", Visual.NOMES_CARTAO, vp.getInt("cartao", 2), k -> visualInt("cartao", k)));
        entrada("Tamanho das letras", Visual.NOMES_LETRA[vp.getInt("letra", 1)], () -> escolher("Tamanho das letras", Visual.NOMES_LETRA, vp.getInt("letra", 1), k -> visualInt("letra", k)));
        entrada("Relógio", Visual.NOMES_RELOGIO[Visual.relogio(this)], () -> escolher("Relógio", Visual.NOMES_RELOGIO, Visual.relogio(this), k -> visualInt("relogio", k)));
        entrada("Estilo da doca", Visual.NOMES_DOCA[Visual.docaEstilo(this)], () -> escolher("Estilo da doca", Visual.NOMES_DOCA, Visual.docaEstilo(this), k -> visualInt("doca", k)));
        if (Visual.docaEstilo(this) == 3) entrada("Cor da doca", Visual.NOMES_COR_DOCA[vp.getInt("docaCor", 0)], () -> escolher("Cor da doca", Visual.NOMES_COR_DOCA, vp.getInt("docaCor", 0), k -> visualInt("docaCor", k)));
        entrada("Cor do contorno de foco", Visual.NOMES_COR[vp.getInt("corFoco", 0)], () -> escolher("Cor do contorno de foco", Visual.NOMES_COR, vp.getInt("corFoco", 0), k -> { visualInt("corFoco", k); recreate(); }));
        entrada("Animações", Visual.NOMES_ANIMACAO[Visual.animacao(this)], () -> escolher("Animações", Visual.NOMES_ANIMACAO, Visual.animacao(this), k -> visualInt("animacao", k)));
        entrada("Velocidade das animações", Visual.NOMES_VELOCIDADE[vp.getInt("velocidade", 1)], () -> escolher("Velocidade das animações", Visual.NOMES_VELOCIDADE, vp.getInt("velocidade", 1), k -> visualInt("velocidade", k)));
        entrada("Telas e ícones", "colunas, tamanho e formato dos ícones, pacote de ícones", () -> abrir("telas"));
        entrada("Widgets", null, () -> abrir("widgets"));
    }

    // ---------------------------------------------------------------- Widgets

    private void widgets() {
        fixarTitulo("Widgets");
        texto("Aparecem embaixo da data, na tela inicial. Tocar num widget abre o que ele mostra.");
        interruptor("Bateria", null, Widgets.ligado(this, "bateria"), v -> { Widgets.prefs(this).edit().putBoolean("bateria", v).apply(); mudou(); });
        interruptor("Tempo", "Open-Meteo, sem chave", Widgets.ligado(this, "tempo"), v -> {
            Widgets.prefs(this).edit().putBoolean("tempo", v).apply(); mudou();
            if (v && Widgets.prefs(this).getString("cidade", "").isEmpty() && !Widgets.temLocalizacao(this))
                requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION}, P_PERM);
        });
        String cid = Widgets.prefs(this).getString("cidade", "");
        entrada("Lugar do tempo", cid.isEmpty() ? "pela localização do celular" : cid, () -> pedirTexto("Cidade do tempo (vazio: pela localização)", cid, nome -> {
            Widgets.prefs(this).edit().putString("cidade", nome).putLong("tempoEm", 0).apply(); mudou(); desenhar(); }));
        if (!cid.isEmpty()) linha("Usar a localização do celular", null, () -> {
            Widgets.prefs(this).edit().putString("cidade", "").putLong("tempoEm", 0).apply(); mudou();
            if (!Widgets.temLocalizacao(this)) requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION}, P_PERM);
            desenhar(); }, null);
        interruptor("Agenda", "os próximos compromissos de hoje e amanhã", Widgets.ligado(this, "agenda"), v -> {
            Widgets.prefs(this).edit().putBoolean("agenda", v).apply(); mudou();
            if (v && !Widgets.temAgenda(this)) requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, P_PERM);
        });
    }

    // ---------------------------------------------------------------- Cópia, bateria, atualizações, padrão

    private void copia() {
        fixarTitulo("Cópia de segurança");
        texto("A cópia leva as telas, as pastas, a doca e os ajustes. As chaves da IA não vão na cópia.");
        linha("Guardar uma cópia", null, () -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, Copia.nomeSugerido());
            try { startActivityForResult(i, P_SALVAR); } catch (Exception e) { falar("Não achei onde guardar."); }
        }, null);
        linha("Restaurar uma cópia", null, () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(i, P_ABRIR); } catch (Exception e) { falar("Não achei onde escolher."); }
        }, null);
    }

    private void semRestricoes() {
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        String fab = Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        boolean xiaomi = fab.contains("xiaomi") || fab.contains("poco") || fab.contains("redmi");
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + getPackageName())));
                falar(xiaomi ? "Toque em Permitir. No HyperOS, confira também Início automático na tela do app." : "Toque em Permitir.");
                return;
            } catch (Exception e) { /* abre a tela do app */ }
        }
        try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { falar("Não achei a tela do app."); return; }
        falar(xiaomi ? "Na tela do app: Economia de bateria, Sem restrições; e ligue Início automático." : "Na tela do app: Bateria, Sem restrições.");
    }

    private void atualizacoes() {
        fixarTitulo("Atualizações");
        texto("Versão instalada: " + versao() + (MainActivity.versaoNova != null ? ". Há a versão " + MainActivity.versaoNova + "." : "."));
        if (MainActivity.versaoNova != null) linha("Instalar a versão " + MainActivity.versaoNova, null, () -> lancador("atualizarAgora"), null);
        linha("Procurar atualização agora", null, () -> lancador("procurarAt"), null);
        SharedPreferences aj = getSharedPreferences("ajustes", MODE_PRIVATE);
        String modo = aj.getString("atualizar", "sozinho");
        String[] ids = {"sozinho", "avisar", "nao"};
        String[] nomes = {"Atualizar sozinho (baixa no Wi-Fi e instala com o Lançador parado)", "Só avisar das versões novas", "Não procurar sozinho"};
        int atual = java.util.Arrays.asList(ids).indexOf(modo);
        entrada("Como atualizar", nomes[Math.max(0, atual)], () -> escolher("Como atualizar", nomes, atual, k -> aj.edit().putString("atualizar", ids[k]).apply()));
    }

    private void virarPadrao() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); } catch (Exception x) { falar("Abra os Ajustes do Android, Apps, Apps padrão, Tela inicial."); return; }
        }
        falar("Escolha Lançador Acessível como tela inicial.");
    }

    @Override
    protected void onActivityResult(int p, int r, Intent dados) {
        super.onActivityResult(p, r, dados);
        if (r != RESULT_OK || dados == null || dados.getData() == null) return;
        android.net.Uri u = dados.getData();
        if (p == P_BLOQUEIO) Visual.papelDeBloqueio(this, u);
        else if (p == P_SALVAR) Copia.salvar(this, u, Dados.ler(this).json());
        else if (p == P_ABRIR) { MainActivity.recarregar = true; Copia.abrir(this, u); }
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { mudou(); }

    // ---------------------------------------------------------------- Como usar

    private void ajuda() {
        fixarTitulo("Como usar");
        String[] t = {
                "As telas começam vazias: você monta cada uma com os apps que quiser. Numa tela vazia, toque em Inserir apps nesta tela, marque os apps e toque em Inserir os marcados.",
                "Gestos na tela inicial (com o TalkBack, dois dedos): para os lados troca de tela; antes da primeira tela fica O que chegou e depois da última, Funções de IA. Para baixo, com a lista no alto, abre a Central de controle. Para cima, com a lista no fim, abre Todos os apps. Nas outras janelas, deslizar de volta fecha.",
                "O título da tela (o nome, como Tela 1) tem todas as ações: trocar de tela, Todos os apps, O que chegou, Central, Funções de IA, Falar com o Lançador, Procurar, Arquivos, Configurações, e as da própria tela (nova tela, nome, mudar de lugar, apagar, ordenar, ouvir tudo, desfazer). Deslize para cima ou para baixo sobre o título, ou abra o menu de ações do TalkBack.",
                "Quem prefere botões: Configurações, Gestos e botões, Botões fixos na tela inicial.",
                "Doca: 5 lugares fixos embaixo, iguais em todas as telas. Toque num lugar vazio para escolher o app. Em cada lugar, as ações: trocar o app, mover, tirar da doca.",
                "Para organizar com o TalkBack, use as ações do item: mover uma casa, uma linha, para o começo ou o fim, para outra tela, para uma pasta, para a doca. Mover pega o item; depois, em outro item: Soltar antes, Soltar depois ou Juntar numa pasta.",
                "Apagar e mudar não pedem confirmação: tudo se desfaz com Desfazer a última mudança, nas ações do título.",
                "Falar com o Lançador: peça falando, como abrir o WhatsApp, mandar mensagem para alguém, ligar o Bluetooth, alarme às 7, pôr um app na tela 2 ou uma pergunta. Fica nas ações do título e nas Funções de IA; e, se ligar em Configurações, sacudindo o celular.",
                "Modo IA, em Configurações, Funções de IA: descrever os ícones, resumir o que chegou, sugerir respostas, descrever as fotos dos Arquivos e um resumo ao desbloquear. Cada um tem o seu interruptor e começa desligado.",
                "Bateria no HyperOS (Poco, Xiaomi, Redmi): para os números de notificação não pararem, em Configurações, Bateria; e ligue Início automático na tela do app. O Shizuku precisa ser iniciado de novo depois de cada reinício do celular.",
                "Conectar ao computador, em Arquivos: desliga sozinho depois de 20 minutos sem uso.",
                "Quem enxerga: segure um ícone e arraste. Soltar no meio de outro junta numa pasta; nas bordas, fica antes ou depois."};
        for (String x : t) texto(x);
        focarTitulo();
    }
}

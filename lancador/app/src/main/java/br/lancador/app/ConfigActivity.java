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
    private static final int P_BLOQUEIO = 1, P_SALVAR = 2, P_ABRIR = 3, P_PERM = 4, P_MODELO = 5, P_CLONE = 6, P_SOM = 7, P_FOTO_AVATAR = 8;
    private String secao;
    private Dados d;
    private String evImport; // 2.13: evento para o qual se está importando um som
    private String ajudaTela = null; // seção da Ajuda desta tela (botão Ajuda na barra)
    private android.widget.Button botaoAjuda;
    private String focoRotulo = null;
    private Runnable naEscolha = null; // escolhendo uma opção: Voltar volta para a categoria

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        secao = getIntent().getStringExtra("secao");
        if (secao == null) secao = "";
        botaoBarra("Voltar", this::onBackPressed);
        botaoAjuda = botaoBarra("Ajuda", () -> { if (ajudaTela != null) abrir("ajuda:" + ajudaTela); });
        botaoAjuda.setVisibility(android.view.View.GONE);
    }

    @Override protected void onResume() { super.onResume(); d = Dados.ler(this); if (naEscolha == null) desenhar(); }
    // Ao sair desta tela, volta o perfil de avatar ao normal (a tela "avatar_ausente" mexe num perfil à parte).
    @Override protected void onPause() { super.onPause(); Avatar.usarPerfil("avatar"); }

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
        ajudaTela = null;
        // 2.19: a tela "avatar_ausente" edita o avatar do Modo ausente; qualquer outra tela usa o avatar normal.
        Avatar.usarPerfil(secao.equals("avatar_ausente") ? Ausente.PERFIL_AVATAR : "avatar");
        switch (secao) {
            case "gestos": gestos(); break;
            case "ia": ia(); break;
            case "ia_mensagens": case "ia_ver": case "ia_sozinha": iaSozinha(); break;
            case "ia_para": iaPara(); break;
            case "agata": agata(); break;
            case "recursos": recursos(); break;
            case "passou": passou(); break;
            case "ligado": ligado(); break;
            case "chave": chave(); break;
            case "notificacoes": notificacoes(); break;
            case "aparencia": aparencia(); break;
            case "widgets": widgets(); break;
            case "blocos": blocos(); break;
            case "copia": copia(); break;
            case "atualizacoes": atualizacoes(); break;
            case "ajuda": ajuda(null); break;
            case "ajudante": ajudante(); break;
            case "ajudante_faz": ajudanteFaz(); break;
            case "ajudante_apps": ajudanteApps(); break;
            case "banco": banco(); break;
            case "assistente": assistente(); break;
            case "ausente": startActivity(new Intent(this, RespostasActivity.class)); finish(); return;
            case "sons": sons(); break;
            case "avatar": case "avatar_ausente": avatar(); break;
            case "ialocal": iaLocal(); break;
            case "importantes": importantes(); break;
            case "complementos": complementos(); break;
            default:
                if (secao.startsWith("servico:")) servico(secao.substring(8));
                else if (secao.startsWith("app:")) complemento(secao.substring(4));
                else if (secao.startsWith("busca:")) buscaResultado(secao.substring(6));
                else if (secao.startsWith("ajuda:")) ajuda(secao.substring(6));
                else inicio();
        }
        botaoAjuda.setVisibility(ajudaTela != null ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    // ---------------------------------------------------------------- Início

    private void inicio() {
        // 2.0: nomes curtos e só o estado; as explicações ficam na Ajuda
        fixarTitulo("Configurações");
        entrada("Procurar nos ajustes", null, () -> pedirTexto("Procurar nos ajustes", "", t -> abrir("busca:" + t)));
        int faltaPerm = PermissoesActivity.faltando(this);
        entrada("Permissões", faltaPerm == 0 ? "tudo liberado" : faltaPerm == 1 ? "falta 1" : "faltam " + faltaPerm, () -> startActivity(new Intent(this, PermissoesActivity.class)));
        int lig = Leve.ligados(this).size();
        entrada("Modo leve e o que está ligado", Leve.ativo(this) ? "modo leve" : lig == 1 ? "1 coisa" : lig + " coisas", () -> abrir("ligado"));
        entrada("Gestos e botões", Visual.botoesFixos(this) ? "com botões" : "só gestos", () -> abrir("gestos"));
        entrada("IA e assistente", Persona.nome(this), () -> abrir("ia"));
        entrada("Notificações", Avisos.permitido(this) ? null : "falta o acesso", () -> abrir("notificacoes"));
        entrada("Aparência", null, () -> abrir("aparencia"));
        entrada("Tela inicial e tela Agora", d.colunas + " colunas", () -> abrir("widgets"));
        entrada("Pastas", NOMES_PASTA[Visual.prefs(this).getInt("pastaFala", 0)], () -> escolher("Ao passar numa pasta, falar", NOMES_PASTA, Visual.prefs(this).getInt("pastaFala", 0),
                k -> { Visual.prefs(this).edit().putInt("pastaFala", k).apply(); mudou(); }));
        entrada("Blocos nos ajustes rápidos", null, () -> abrir("blocos"));
        entrada("Shizuku (central de controle)", null, () -> startActivity(new Intent(this, CentralActivity.class)));
        entrada("Notas em braille", null, () -> startActivity(new Intent(this, NotasActivity.class)));
        entrada("Arquivos e computador", null, () -> startActivity(new Intent(this, ArquivosActivity.class)));
        entrada("Bateria sem restrições", null, this::semRestricoes);
        entrada("Cópia de segurança", null, () -> abrir("copia"));
        entrada("Mais apps", resumoComplementos(), () -> abrir("complementos"));
        entrada("Atualizações", versao() + (MainActivity.versaoNova != null ? ", há a " + MainActivity.versaoNova : ""), () -> abrir("atualizacoes"));
        entrada("Tornar este o lançador do celular", null, this::virarPadrao);
        entrada("Ajuda", null, () -> abrir("ajuda"));
    }

    // ---------------------------------------------------------------- 2.26: procurar nos ajustes
    private static String semAcento(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    /** Cada item: rótulo visível, palavras-chave (para casar) e o que abrir. */
    private java.util.List<Object[]> indiceBusca() {
        java.util.List<Object[]> l = new java.util.ArrayList<>();
        l.add(new Object[]{"Permissões", "permissao acesso liberar conceder", (Runnable) () -> startActivity(new Intent(this, PermissoesActivity.class))});
        l.add(new Object[]{"Modo leve e o que está ligado", "leve ligado funcoes economizar", (Runnable) () -> abrir("ligado")});
        l.add(new Object[]{"Gestos e botões", "gesto botao deslizar toque", (Runnable) () -> abrir("gestos")});
        l.add(new Object[]{"IA e assistente", "ia assistente agata inteligencia chave voz", (Runnable) () -> abrir("ia")});
        l.add(new Object[]{"Serviços e chaves da IA", "chave api gemini groq claude gpt grok openrouter ollama personalizado modelo local", (Runnable) () -> abrir("chave")});
        l.add(new Object[]{"IA local no celular", "ia local offline sem internet mediapipe modelo", (Runnable) () -> abrir("ialocal")});
        l.add(new Object[]{"O que " + Persona.nome(this) + " faz sozinha", "resumo responder golpe sozinha automatico", (Runnable) () -> abrir("ia_sozinha")});
        l.add(new Object[]{"Falar as mensagens e calar ao gravar", "falar mensagens fone aviso calar gravar voz emoji", (Runnable) () -> abrir("ia_ver")});
        l.add(new Object[]{"IA para cada tarefa", "tarefa texto imagem audio reserva escolher", (Runnable) () -> abrir("ia_para")});
        l.add(new Object[]{"Assistente nos outros apps", "ajudante acessibilidade botoes sem nome ler tela talkback figurinha", (Runnable) () -> abrir("ajudante")});
        l.add(new Object[]{"O que faz nos outros apps", "ajudante talkback figurinha botao descrever", (Runnable) () -> abrir("ajudante_faz")});
        l.add(new Object[]{"Apps de banco", "banco nubank acessibilidade pausar shizuku", (Runnable) () -> abrir("banco")});
        l.add(new Object[]{"Respostas automáticas", "respostas automaticas responder sozinha recado ausente atendimento atendente agata quem responde horario", (Runnable) () -> startActivity(new Intent(this, RespostasActivity.class))});
        l.add(new Object[]{"Atendimento dos clientes (Atendente)", "atendente cliente whatsapp bot robo recado agata horario", (Runnable) () -> startActivity(new Intent(this, RespostasActivity.class))});
        l.add(new Object[]{"Modo ausente", "ausente responder sozinha longe dormindo horario", (Runnable) () -> startActivity(new Intent(this, RespostasActivity.class))});
        l.add(new Object[]{"Sons", "som sons efeito volume miado agata", (Runnable) () -> abrir("sons")});
        l.add(new Object[]{"Avatar", "avatar rosto bichinho aparencia cara agata", (Runnable) () -> abrir("avatar")});
        l.add(new Object[]{"Notificações", "notificacao aviso acesso", (Runnable) () -> abrir("notificacoes")});
        l.add(new Object[]{"Tela da Ágata: situação, pausa e interruptores", "agata painel fazendo pausar pausa desligar ligar tudo interruptores hoje situacao reuniao dormindo", (Runnable) () -> startActivity(new Intent(this, FuncoesIAActivity.class))});
        l.add(new Object[]{"Recursos da Ágata", "recursos agata silencio freios aviso quer responder golpe dinheiro perfil quieta equilibrada", (Runnable) () -> abrir("recursos")});
        l.add(new Object[]{"O que a Ágata deixou passar", "passar deixou calada silencio mensagens ignoradas", (Runnable) () -> abrir("passou")});
        l.add(new Object[]{"Aparência", "aparencia papel de parede cor cores icone icones doca barra barras letra", (Runnable) () -> abrir("aparencia")});
        l.add(new Object[]{"Tela inicial e tela Agora", "tela inicial agora colunas doca leitura trabalho esvaziar", (Runnable) () -> abrir("widgets")});
        l.add(new Object[]{"Blocos nos ajustes rápidos", "bloco ajustes rapidos", (Runnable) () -> abrir("blocos")});
        l.add(new Object[]{"Shizuku (central de controle)", "shizuku central controle wifi arquivos bateria desenvolvedor", (Runnable) () -> startActivity(new Intent(this, CentralActivity.class))});
        l.add(new Object[]{"Notas em braille", "nota notas braille seis dedos atalho texto emoji", (Runnable) () -> startActivity(new Intent(this, NotasActivity.class))});
        l.add(new Object[]{"Arquivos e computador", "arquivo arquivos computador pc wifi rede", (Runnable) () -> startActivity(new Intent(this, ArquivosActivity.class))});
        l.add(new Object[]{"Bateria sem restrições", "bateria otimizacao energia economia", (Runnable) this::semRestricoes});
        l.add(new Object[]{"Cópia de segurança", "copia backup seguranca salvar restaurar", (Runnable) () -> abrir("copia")});
        l.add(new Object[]{"Mais apps", "apps complementos baixar instalar atualizar ânima orfeu atendente", (Runnable) () -> abrir("complementos")});
        l.add(new Object[]{"Atualizações", "atualizacao versao novidades", (Runnable) () -> abrir("atualizacoes")});
        l.add(new Object[]{"Tornar este o lançador do celular", "padrao tela inicial lancador home", (Runnable) this::virarPadrao});
        l.add(new Object[]{"Ajuda", "ajuda duvida como usar", (Runnable) () -> abrir("ajuda")});
        return l;
    }

    private void buscaResultado(String termo) {
        fixarTitulo("Procurar: " + termo);
        String t = semAcento(termo.trim());
        int achei = 0;
        if (!t.isEmpty()) for (Object[] item : indiceBusca()) {
            String rotulo = (String) item[0], chaves = (String) item[1];
            if (semAcento(rotulo).contains(t) || semAcento(chaves).contains(t)) {
                entrada(rotulo, null, (Runnable) item[2]);
                achei++;
            }
        }
        if (achei == 0) {
            texto("Nada encontrado para \"" + termo + "\". Tente outra palavra (por exemplo: voz, cor, ícone, bateria, chave, atendente).");
            linha("Procurar outra coisa", null, () -> pedirTexto("Procurar nos ajustes", "", x -> abrir("busca:" + x)), null);
        }
    }

    private int quantosModoIA() {
        int n = 0;
        for (String k : new String[]{ModoIA.ICONES, ModoIA.RESUMO, ModoIA.RESPOSTAS, ModoIA.ARQUIVOS, ModoIA.DESBLOQUEAR, ModoIA.SACUDIR, Transcricoes.LIGADO}) if (ModoIA.marcado(this, k)) n++;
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
        botaoAjuda.setVisibility(android.view.View.GONE);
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

    /**
     * 2.28: regra de escolha. Até 4 opções: botões de opção na própria tela, sob um título (o leitor diz "opção, marcada").
     * Mais que isso: uma entrada com o valor atual que abre a lista de opções.
     */
    private void seletor(String rotulo, String resumo, String tituloLista, String[] nomes, int atual, AoEscolher ao) {
        if (nomes.length > 4) { entrada(rotulo, resumo, () -> escolher(tituloLista, nomes, atual, ao)); return; }
        cabecalho(rotulo);
        for (int k = 0; k < nomes.length; k++) {
            final int j = k;
            android.widget.Button b = opcao(nomes[k], k == atual, () -> { focoRotulo = rotulo; ao.escolheu(j); desenhar(); });
            if (k == atual && rotulo.equals(focoRotulo)) { focoRotulo = null; focar(b); }
        }
    }

    // (2.8) "Telas e ícones" foi desfeito: o jeito dos ícones foi para Aparência, e colunas, perfil de trabalho,
    // leitura e esvaziar foram para "Tela inicial e tela Agora" — para não haver dois lugares sobre a tela inicial.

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
        interruptor("Botões fixos na tela inicial", null,
                Visual.botoesFixos(this), v -> { Visual.prefs(this).edit().putBoolean("botoes", v).apply(); mudou(); falar(v ? "Botões aparecendo." : "Só gestos e as ações do título."); });
        // 2.12: "Sacudir para falar" foi para IA e assistente > Ágata > Como chamar (junto dos outros jeitos de chamá-la).
        String[] baixo = {"Uma vez: Central de controle; duas vezes: tela Agora", "Uma vez: tela Agora; duas vezes: Central de controle"};
        int kb = Visual.prefs(this).getInt("gestoBaixo", 0);
        seletor("Deslizar para baixo", baixo[kb], "Deslizar para baixo", baixo, kb, k -> Visual.prefs(this).edit().putInt("gestoBaixo", k).apply());
        ajudaSobre("Gestos e o título da tela");
    }

    // ---------------------------------------------------------------- 2.2: IA e assistente (uma seção só)

    private void ia() {
        String n = Persona.nome(this);
        fixarTitulo("Ajustes de " + n);
        entrada("Tela de " + n, "situação, pausa e interruptores do dia a dia", () -> startActivity(new Intent(this, FuncoesIAActivity.class)));
        cabecalho("Quem é " + n);
        entrada("Nome, jeito e voz", Persona.NOMES_VOZES[Persona.indice(Persona.VOZES, Persona.voz(this))], () -> abrir("assistente"));
        entrada("Avatar", Avatar.temFoto(this) ? "uma foto sua" : Avatar.TIPOS[Avatar.tipo(this)], () -> abrir("avatar"));
        entrada("Sons", resumoSons(), () -> abrir("sons"));
        cabecalho("A IA por trás");
        entrada("Serviços e chaves", IA.resumoServicos(this), () -> abrir("chave"));
        entrada("Qual IA para quê", resumoPara(), () -> abrir("ia_para"));
        entrada("IA local", IaLocal.temModelo(this) ? "instalada" : "nenhuma", () -> abrir("ialocal"));
        cabecalho("O que " + n + " faz por você");
        entrada("Mensagens, ícones e fotos: detalhes", quantasSozinha() + " ligadas", () -> abrir("ia_sozinha"));
        entrada("Recursos de " + n, Recursos.quantosLigados(this) + " de " + Recursos.LISTA.length + " ligados", () -> abrir("recursos"));
        int qp = Recursos.listaPassou(this).size();
        entrada("O que " + n + " deixou passar", qp == 0 ? "vazia" : qp + " mensagens", () -> abrir("passou"));
        entrada(Persona.nosOutrosApps(this), Ajudante.ligado(this) ? "ligad" + Persona.a(this) : "desligad" + Persona.a(this), () -> abrir("ajudante"));
        entrada("Apps de banco", resumoBanco(), () -> abrir("banco"));
        cabecalho("Quando você não pode atender");
        List<String> on = RespostasActivity.ligados(this);
        entrada("Respostas automáticas", on.isEmpty() ? "ninguém responde" : on.size() == 1 ? "uma forma ligada" : on.size() + " formas ligadas",
                () -> startActivity(new Intent(this, RespostasActivity.class)));
        // 2.12: "Abrir a tela da Ágata" saiu daqui — o painel é tela de uso, alcançado pelo gesto (deslizar depois da última tela).
        ajudaSobre("IA e assistente");
    }

    /** Um texto da Ajuda numa janela, só com Fechar. */
    private void ler(String t, String msg) { new android.app.AlertDialog.Builder(this).setTitle(t).setMessage(msg).setPositiveButton("Fechar", null).show(); }

    private int contar(String... chaves) { int n = 0; for (String k : chaves) if (ModoIA.marcado(this, k)) n++; return n; }

    /** 2.28: a seção da Ajuda desta tela abre pelo botão Ajuda da barra (antes era um botão no fim da tela). */
    private void ajudaSobre(String secaoAjuda) {
        if (!Ajuda.secao(this, secaoAjuda).isEmpty()) ajudaTela = secaoAjuda; // o botão Ajuda fica na barra, ao lado de Voltar
    }

    private int quantasSozinha() {
        return contar(ModoIA.DESBLOQUEAR, ModoIA.RESPOSTAS, Transcricoes.LIGADO, Transcricoes.FALAR, ModoIA.ICONES, ModoIA.ARQUIVOS)
                + (Anuncios.golpe(this) ? 1 : 0) + (Perguntador.modo(this).equals(Perguntador.MODOS[0]) ? 0 : 1);
    }

    /** 2.2: tudo o que a assistente faz sem pedir, numa lista só (antes espalhado em Mensagens, Ícones e Notificações). */
    private void iaSozinha() {
        String n = Persona.nome(this);
        fixarTitulo("O que " + n + " faz por você");
        if (!IA.temTexto(this)) texto("Nada disso funciona sem uma IA. Insira uma chave em Serviços e chaves.");
        cabecalho("Mensagens");
        interruptor("Resumo ao desbloquear", null, ModoIA.marcado(this, ModoIA.DESBLOQUEAR), v -> { ModoIA.marcar(this, ModoIA.DESBLOQUEAR, v); mudou(); });
        int kp = Persona.indice(Perguntador.MODOS, Perguntador.modo(this));
        seletor("Perguntar se quer responder", Perguntador.NOMES_MODOS[kp], "Perguntar se quer responder", Perguntador.NOMES_MODOS, kp, k -> {
            pp().edit().putString("perguntar", Perguntador.MODOS[k]).apply();
            if (k > 0 && !Avisos.permitido(this)) falar("Falta o acesso às notificações, em Configurações, Notificações.");
        });
        if (kp > 0) {
            int kz = Perguntador.pausaIndice(this);
            seletor("Pausar o Quer responder", Perguntador.PAUSAS[kz], "Pausar o Quer responder", Perguntador.PAUSAS, kz, k -> { Perguntador.pausar(this, k); falar(k == 0 ? "Pausa desfeita." : "Pausado: " + Perguntador.PAUSAS[k].toLowerCase() + "."); });
        }
        interruptor("Sugerir respostas", null, ModoIA.marcado(this, ModoIA.RESPOSTAS), v -> ModoIA.marcar(this, ModoIA.RESPOSTAS, v));
        interruptor("Avisar mensagens com cara de golpe", null, Anuncios.golpe(this), v -> Anuncios.prefs(this).edit().putBoolean("golpe", v).apply());
        interruptor("Transcrever áudios do WhatsApp", null, ModoIA.marcado(this, Transcricoes.LIGADO), v -> {
            ModoIA.marcar(this, Transcricoes.LIGADO, v);
            if (v && !ArquivosActivity.temAcessoTotal()) { falar("Falta o acesso a todos os arquivos. Abrindo."); pedirAcessoTotal(); }
        });
        interruptor("Falar a transcrição", null, ModoIA.marcado(this, Transcricoes.FALAR), v -> ModoIA.marcar(this, Transcricoes.FALAR, v));
        cabecalho("Ícones e fotos");
        interruptor("Descrever os ícones", null, ModoIA.marcado(this, ModoIA.ICONES), v -> { ModoIA.marcar(this, ModoIA.ICONES, v); mudou(); });
        interruptor("Descrever fotos nos Arquivos", null, ModoIA.marcado(this, ModoIA.ARQUIVOS), v -> ModoIA.marcar(this, ModoIA.ARQUIVOS, v));
        int ni = ModoIA.quantosIcones(this);
        if (ni > 0) linha("Apagar descrições guardadas", "Apagar descrições de ícones guardadas, " + ni, () -> { ModoIA.esquecerIcones(this); mudou(); falar("Apagadas."); desenhar(); }, null);
        ajudaSobre("IA e assistente");
    }

    /** 2.31: painel "O que a Ágata está fazendo": tudo o que ela faz sozinha, cada coisa com interruptor, e a pausa geral. */
    private void agata() {
        String n = Persona.nome(this);
        fixarTitulo("O que " + n + " está fazendo");
        int[] ct = Painel.contas(this);
        boolean pausada = Perguntador.pausado(this);
        texto((pausada ? n + " está pausada " + Painel.ate(this) + ". Não pergunta nem fala nada sozinha. " : n + " está ativa. ")
                + ct[0] + " de " + ct[1] + " recursos ligados. Cada linha é um interruptor. Segure ou use as ações para ver os detalhes.");
        int kz = Perguntador.pausaIndice(this);
        seletor("Pausar tudo que fala ou pergunta sozinha", Perguntador.PAUSAS[kz], "Pausar tudo", Perguntador.PAUSAS, kz, k -> {
            Perguntador.pausar(this, k);
            falar(k == 0 ? n + " religada." : n + " pausada " + Painel.ate(this) + ".");
        });
        texto("A pausa vale para perguntar se quer responder, falar mensagens, resumo ao desbloquear e aviso de golpe. O Ajudante, as rotinas e as tarefas nos apps não param.");
        for (String bloco : Painel.blocos()) {
            cabecalho(bloco);
            for (String[] it : Painel.ITENS) {
                if (!it[1].equals(bloco)) continue;
                final Leve.Item i = Painel.achar(it[0]);
                if (i == null) continue;
                List<Object[]> acoes = new ArrayList<>();
                if (!it[3].isEmpty()) { final String det = it[3]; acoes.add(new Object[]{"Detalhes", (Runnable) () -> abrir(det)}); }
                interruptor(i.nome, it[2] + Painel.contagem(this, it[0]), i.ligado(this), v -> { i.ligar(this, v); mudou(); }, acoes);
            }
            if (bloco.equals("Atendimento")) {
                List<String> on = RespostasActivity.ligados(this);
                entrada("Respostas automáticas", on.isEmpty() ? "ninguém responde" : on.size() + (on.size() == 1 ? " forma ligada" : " formas ligadas"),
                        () -> startActivity(new Intent(this, RespostasActivity.class)));
            }
        }
        cabecalho("Cuidados e silêncio");
        entrada("Recursos de " + n, Recursos.quantosLigados(this) + " de " + Recursos.LISTA.length + " ligados. Perfis Quieta, Equilibrada e Tudo ligado", () -> abrir("recursos"));
        int q = Recursos.listaPassou(this).size();
        entrada("O que " + n + " deixou passar", q == 0 ? "vazia" : q + " mensagens", () -> abrir("passou"));
        entrada("Configurações da IA e da assistente", "chave, voz, qual IA para quê", () -> abrir("ia"));
    }

    /** 2.30: janela dos Recursos da Ágata (plano em PLANO-AGATA.md): perfis prontos e um interruptor por recurso. */
    private void recursos() {
        String n = Persona.nome(this);
        fixarTitulo("Recursos de " + n);
        texto("Cada recurso é um interruptor. Os de cuidado já vêm ligados; os outros, desligados. Cada interruptor diz o que faz e se usa IA. "
                + "Estes recursos cuidam de mensagens e não substituem a sua atenção, principalmente em assuntos de saúde e de dinheiro.");
        cabecalho("Perfis prontos");
        for (int k = 0; k < Recursos.PERFIS.length; k++) {
            final int j = k;
            String o = k == 0 ? "liga os de silêncio e de cuidado, menos o resumo de rajada" : k == 1 ? "os essenciais, sem usar a IA a mais" : "tudo ligado";
            linha("Perfil " + Recursos.PERFIS[k], o, () -> { int q = Recursos.aplicarPerfil(this, j); desenhar(); falar("Perfil " + Recursos.PERFIS[j] + ". " + q + " recursos ligados."); }, null);
        }
        for (int b = 0; b < Recursos.BLOCOS.length; b++) {
            cabecalho(Recursos.BLOCOS[b]);
            String bloco = b == 0 ? "A" : "B";
            for (String[] r : Recursos.LISTA) {
                if (!r[4].equals(bloco)) continue;
                final String id = r[0];
                interruptor(r[1], r[2], Recursos.ligado(this, id), v -> Recursos.ligar(this, id, v));
            }
        }
        cabecalho("O que ela deixou passar");
        int q = Recursos.listaPassou(this).size();
        entrada("Ver a lista", q == 0 ? "vazia" : q + " mensagens", () -> abrir("passou"));
        ajudaSobre("Recursos da Ágata");
    }

    private void passou() {
        String n = Persona.nome(this);
        fixarTitulo("O que " + n + " deixou passar");
        texto("Mensagens em que " + n + " ficou calada, da mais nova para a mais velha. Só guarda se o recurso \"Guardar o que ela deixou passar\" estiver ligado.");
        List<String[]> l = Recursos.listaPassou(this);
        if (l.isEmpty()) { texto("Nada por enquanto."); return; }
        for (String[] e : l) {
            String fala = e[0] + ", " + (e[1].isEmpty() ? "alguém" : e[1]) + ": " + (e[2].isEmpty() ? "sem texto" : e[2]) + ". Motivo: " + e[3] + ".";
            texto(fala);
        }
        linha("Apagar a lista", null, () -> { Recursos.limparPassou(this); desenhar(); falar("Lista apagada."); }, null);
    }

    private String resumoBanco() {
        if (!Banco.pausarLigado(this)) return "desligado";
        return Privilegio.pronto() ? "ligado, volta sozinho pelo Shizuku" : "ligado, mas falta o Shizuku para voltar sozinho";
    }

    /**
     * 2.8: nos apps de banco, o Ajudante se desliga de verdade (os bancos recusam serviços de acessibilidade de
     * terceiros, porque é assim que os golpes agem). O TalkBack continua lendo. Volta sozinho pelo Shizuku ao sair.
     */
    private void banco() {
        fixarTitulo("Apps de banco (pausar o Ajudante)");
        texto("Os bancos (Nubank e outros) bloqueiam o acesso quando veem um serviço de acessibilidade de terceiros, "
                + "porque é assim que os golpes de banco agem. Com isto ligado, ao abrir um app de banco o Ajudante se "
                + "desliga de verdade; o celular fica limpo, não disfarçado. O TalkBack continua lendo normalmente no "
                + "banco. Ao sair, o Ajudante volta sozinho pelo Shizuku.");
        interruptor("Pausar o Ajudante nos apps de banco", null, Banco.pausarLigado(this), v -> { Banco.pausarLigado(this, v); Ajudante.reconfigurar(); desenhar(); });
        if (Banco.pausarLigado(this) && !Privilegio.pronto())
            linha("Falta o Shizuku", "Falta o Shizuku. Abre a Central.",
                    () -> startActivity(new Intent(this, CentralActivity.class)), null);
        linha("Copiar relatório do banco", "Copiar relatório do banco. Copia o que a pausa fez da última vez que abriu um banco.", () -> {
            String t;
            try { t = new String(java.nio.file.Files.readAllBytes(new java.io.File("/sdcard/lancador-banco.txt").toPath()), "UTF-8"); }
            catch (Exception e) { t = "Sem relatório ainda: abra um banco pelo Lançador primeiro. (" + e.getMessage() + ")"; }
            t = "Lançador " + "2.31+" + "\nAjudante ligado agora: " + (Ajudante.ativo != null) + "\nShizuku pronto: " + Privilegio.pronto() + "\n" + t;
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Banco", t));
            Leitura.dizer(this, "Relatório copiado. Cole na conversa.");
        }, null);
        android.content.pm.PackageManager pm = getPackageManager();
        java.util.List<String> bancos = Banco.lista(this);
        java.util.Set<String> jaBanco = new java.util.HashSet<>(bancos);
        cabecalho("Tratados como banco");
        for (String p : bancos) {
            final String pac = p;
            interruptor(nomeDoPacote(pm, pac), instalado(pm, pac) ? null : "não instalado", true, v -> { Banco.por(this, pac, v); desenhar(); });
        }
        java.util.TreeMap<String, String> outros = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        try {
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                String p = r.activityInfo.packageName;
                if (p.equals(getPackageName()) || jaBanco.contains(p)) continue;
                outros.put(r.loadLabel(pm) + "\u0000" + p, p);
            }
        } catch (Exception e) { /* nada */ }
        cabecalho("Acrescentar outro app");
        for (Map.Entry<String, String> e : outros.entrySet()) {
            final String pac = e.getValue();
            interruptor(e.getKey().substring(0, e.getKey().indexOf('\u0000')), null, false, v -> { Banco.por(this, pac, v); desenhar(); });
        }
    }

    private static boolean instalado(android.content.pm.PackageManager pm, String p) {
        try { pm.getApplicationInfo(p, 0); return true; } catch (Exception e) { return false; }
    }

    private String resumoPara() {
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < IA.TAREFAS.length; k++) {
            String e = IA.escolhido(this, IA.TAREFAS[k]);
            if (!e.equals("auto")) s.append(s.length() == 0 ? "" : ", ").append(IA.NOMES_TAREFAS[k].toLowerCase(Locale.ROOT)).append(": ").append(IA.nome(e));
        }
        return s.length() == 0 ? "automático" : s.toString();
    }

    /** 2.2: para cada tarefa, qual serviço vai primeiro. Se ele falhar, os outros com chave entram no lugar. */
    private void iaPara() {
        fixarTitulo("Qual IA para quê");
        texto("Se a IA escolhida falhar ou ficar sem cota, as outras que têm chave entram no lugar, sozinhas.");
        for (int k = 0; k < IA.TAREFAS.length; k++) {
            String t = IA.TAREFAS[k], nt = IA.NOMES_TAREFAS[k];
            List<String> ids = new ArrayList<>(), nomes = new ArrayList<>();
            ids.add("auto"); nomes.add("Automático (a primeira que tiver chave)");
            for (String s : IA.SERVICOS) if (IA.faz(s, t)) { ids.add(s); nomes.add(IA.nome(s) + (IA.tem(this, s) ? "" : " (falta a chave)")); }
            int atual = Math.max(0, ids.indexOf(IA.escolhido(this, t)));
            entrada(nt, nomes.get(atual), () -> escolher(nt, nomes.toArray(new String[0]), atual, j -> {
                IA.prefs(this).edit().putString("para_" + t, ids.get(j)).apply();
                if (j > 0 && !IA.tem(this, ids.get(j))) falar("Falta a chave do " + IA.nome(ids.get(j)) + ", em Serviços e chaves.");
            }));
        }
        texto("Áudios só funcionam com Groq, GPT ou Gemini.");
    }

    // ---------------------------------------------------------------- 2.0: O que está ligado e modo leve

    private void ligado() {
        fixarTitulo("O que está ligado");
        boolean leve = Leve.ativo(this);
        if (leve) linha("Desfazer o modo leve", null, () -> { Leve.desfazer(this); mudou(); falar("Voltou como estava."); desenhar(); }, null);
        else linha("Modo leve", "Modo leve: desliga o que mais pesa", () -> { int n = Leve.ligar(this); mudou(); falar(n == 0 ? "Nada pesado estava ligado." : n == 1 ? "1 coisa desligada." : n + " coisas desligadas."); desenhar(); }, null);
        List<Leve.Item> l = Leve.ligados(this);
        if (l.isEmpty()) texto("Nada rodando sozinho.");
        else cabecalho("Ligado agora");
        for (Leve.Item i : l) interruptor(i.nome, null, true, v -> { i.ligar(this, v); mudou(); });
        ajudaSobre("Deixar mais leve");
    }

    // ---------------------------------------------------------------- 2.2: Serviços e chaves

    private void chave() {
        fixarTitulo("Serviços e chaves");
        texto("Pode ter mais de um serviço. A chave fica só neste celular e não vai na cópia de segurança.");
        for (int k = 0; k < IA.SERVICOS.length; k++) {
            String s = IA.SERVICOS[k];
            String estado = s.equals("custom") ? (IA.tem(this, s) ? "endereço guardado" : "sem endereço") : (IA.tem(this, s) ? "chave guardada" : "sem chave");
            entrada(IA.NOMES[k], estado, () -> abrir("servico:" + s));
        }
        linha("Colar uma chave copiada", "Colar uma chave copiada: descubro de qual serviço ela é", () -> colarChave(null), null);
        texto("Groq, com Q, é um serviço rápido e gratuito. Grok, com K, é a IA da xAI, paga.");
    }

    private void servico(String s) {
        int k = IA.indice(s);
        String nome = IA.NOMES[k];
        fixarTitulo(nome);
        texto(nome + ": " + IA.SOBRE[k] + ".");
        boolean tem = IA.tem(this, s);
        texto(s.equals("custom") ? (tem ? "Endereço guardado." : "Sem endereço.") : (tem ? "Chave guardada." : "Sem chave."));
        linha("Obter a chave do " + nome, "Obter a chave do " + nome + ": abre o site; copie a chave e volte", () -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(IA.SITES[k]))); } catch (Exception e) { falar("Não achei um navegador."); }
        }, null);
        linha("Colar a chave copiada", null, () -> colarChave(s), null);
        switch (s) {
            case "gemini": {
                int m = java.util.Arrays.asList(IA.MODELOS).indexOf(IA.modelo(this));
                seletor("Modelo", m >= 0 ? IA.NOMES_MODELOS[m] : IA.modelo(this), "Modelo do Gemini", IA.NOMES_MODELOS, m, j -> IA.prefs(this).edit().putString("modelo", IA.MODELOS[j]).apply());
                break;
            }
            case "groq":
                entrada("Modelo de texto", IA.modeloGroq(this), () -> modelos("groq", "modelo_groq", "Modelo de texto", IA.GROQ_TEXTO, IA.modeloGroq(this)));
                entrada("Modelo de imagem", IA.modeloGroqVisao(this), () -> modelos("groq", "modelo_groq_visao", "Modelo de imagem", IA.GROQ_VISAO, IA.modeloGroqVisao(this)));
                break;
            case "claude": {
                int m = Math.max(0, java.util.Arrays.asList(IA.CLAUDE_MODELOS).indexOf(IA.modeloClaude(this)));
                seletor("Modelo", IA.CLAUDE_NOMES[m], "Modelo do Claude", IA.CLAUDE_NOMES, m, j -> IA.prefs(this).edit().putString("modelo_claude", IA.CLAUDE_MODELOS[j]).apply());
                break;
            }
            case "openai":
                entrada("Modelo", IA.modeloOpenai(this), () -> modelos("openai", "modelo_openai", "Modelo do GPT", new String[]{IA.OPENAI_PADRAO}, IA.modeloOpenai(this)));
                break;
            case "grok":
                entrada("Modelo", IA.modeloGrok(this), () -> modelos("grok", "modelo_grok", "Modelo do Grok", new String[]{IA.GROK_PADRAO}, IA.modeloGrok(this)));
                break;
            case "openrouter":
                entrada("Modelo", IA.modeloOpenrouter(this), () -> pedirTexto("Modelo do OpenRouter (ex.: openrouter/auto, openai/gpt-4o-mini)", IA.modeloOpenrouter(this),
                        t -> { IA.prefs(this).edit().putString("modelo_openrouter", t.trim()).apply(); desenhar(); }));
                break;
            case "custom": {
                String base = IA.baseCustom(this);
                entrada("Endereço do serviço", base.isEmpty() ? "falta — ex.: http://192.168.0.10:11434/v1" : base,
                        () -> pedirTexto("Endereço (compatível com a OpenAI; para o Ollama, termina em /v1)", IA.baseCustom(this),
                                t -> { IA.prefs(this).edit().putString("base_custom", t.trim()).apply(); desenhar(); }));
                String mc = IA.modeloCustom(this);
                entrada("Modelo", mc.isEmpty() ? "falta — ex.: llama3.2" : mc,
                        () -> pedirTexto("Modelo (o nome no serviço; no Ollama, ex.: llama3.2, qwen2.5)", IA.modeloCustom(this),
                                t -> { IA.prefs(this).edit().putString("modelo_custom", t.trim()).apply(); desenhar(); }));
                texto("O serviço personalizado não ouve áudio nem precisa de chave (o Ollama, por exemplo, dispensa). Use a chave abaixo só se o seu serviço pedir.");
                break;
            }
        }
        if (tem) linha("Testar", "Testar: faço uma pergunta curta ao " + nome, () -> {
            falar("Testando…");
            rodarFora(() -> {
                String r;
                try {
                    List<Object> p = new ArrayList<>();
                    p.add("Responda só: tudo certo.");
                    r = nome + " respondeu: " + IA.com(this, s, p, "Responda em português do Brasil, bem curto.");
                } catch (Exception e) { r = "Não deu: " + e.getMessage(); }
                String fr = r;
                h.post(() -> falar(fr));
            });
        }, null);
        if (tem) linha("Apagar a chave do " + nome, null, () -> { IA.prefs(this).edit().remove(IA.prefChave(s)).apply(); falar("Chave apagada."); desenhar(); }, null);
    }

    /** Cola a chave da área de transferência. Sem serviço (null), descobre pelo começo da chave. */
    private void colarChave(String s) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        CharSequence t = cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).coerceToText(this) : null;
        String c = t == null ? "" : t.toString().trim();
        if (c.length() < 20 || c.contains(" ")) { falar("A área de transferência não tem uma chave. Copie a chave no site e tente de novo."); return; }
        String pelaChave = IA.servicoDaChave(c);
        if (s == null) s = pelaChave;
        if (s == null) { falar("Não reconheci de qual serviço é esta chave. Abra o serviço na lista e cole por lá."); return; }
        if (pelaChave != null && !pelaChave.equals(s)) { falar("Esta chave parece ser do " + IA.nome(pelaChave) + ", não do " + IA.nome(s) + ". Guardei no " + IA.nome(pelaChave) + "."); s = pelaChave; }
        IA.prefs(this).edit().putString(IA.prefChave(s), c).apply();
        falar("Chave do " + IA.nome(s) + " guardada. " + (IA.quantos(this) == 1 ? "A IA está pronta." : "Agora são " + IA.quantos(this) + " serviços."));
        desenhar();
    }

    private void modelos(String s, String pref, String titulo, String[] conhecidos, String atual) {
        falar("Buscando os modelos…");
        rodarFora(() -> {
            List<String> l;
            try { l = IA.modelosDe(this, s); } catch (Exception e) { l = new ArrayList<>(); }
            List<String> r = new ArrayList<>(java.util.Arrays.asList(conhecidos));
            for (String c : l) if (!r.contains(c) && !c.contains("whisper") && !c.contains("guard") && !c.contains("tts") && !c.contains("embedding")
                    && !c.contains("dall-e") && !c.contains("image") && !c.contains("audio") && !c.contains("realtime") && !c.contains("moderation") && !c.contains("transcribe")) r.add(c);
            if (!r.contains(atual)) r.add(0, atual);
            String[] nomes = r.toArray(new String[0]);
            h.post(() -> escolher(titulo, nomes, java.util.Arrays.asList(nomes).indexOf(atual), k -> IA.prefs(this).edit().putString(pref, nomes[k]).apply()));
        });
    }

    // ---------------------------------------------------------------- Notificações

    private void notificacoes() {
        fixarTitulo("Notificações");
        boolean ok = Avisos.permitido(this);
        texto(ok ? "O Lançador tem o Acesso a notificações: O que chegou e os números nos ícones funcionam." : "Falta o Acesso a notificações. Nada sai do celular.");
        if (!ok && Privilegio.pronto()) linha("Liberar pelo Shizuku", null,
                () -> ChegouActivity.liberarPeloShizuku(this, r -> h.post(() -> { falar(r ? "Acesso dado." : "O Shizuku não conseguiu."); desenhar(); })), null);
        linha(ok ? "Tela do Acesso a notificações" : "Dar o acesso a notificações", null, () -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { falar("Não achei a tela de ajuste."); }
        }, null);
        if (!ok && Build.VERSION.SDK_INT >= 33) linha("Abrir as informações do app", "Abrir as informações do app", () -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName()))); } catch (Exception e) { falar("Não achei a tela do app."); }
        }, null);
        cabecalho("Falar as mensagens");
        interruptor("Calar " + Persona.nome(this) + " ao gravar voz", "enquanto você grava uma nota de voz, ela fica quieta, para não falar por cima nem entrar na gravação",
                Fala.calarAoGravar(this), v -> Fala.calarAoGravar(this, v));
        interruptor("Falar as mensagens com fone", "com fone de ouvido (com fio ou Bluetooth), o Lançador lê as mensagens que chegam",
                Anuncios.comFone(this), v -> Anuncios.prefs(this).edit().putBoolean("fone", v).apply());
        interruptor("Com fone, só das pessoas importantes", null, Anuncios.soImportantes(this), v -> Anuncios.prefs(this).edit().putBoolean("so_importantes", v).apply());
        interruptor("Pessoas importantes: falar sempre", "mesmo sem fone, com uma vibração diferente", Anuncios.prefs(this).getBoolean("importantes_sempre", true),
                v -> Anuncios.prefs(this).edit().putBoolean("importantes_sempre", v).apply());
        entrada("Pessoas importantes", Anuncios.importantes(this).isEmpty() ? "nenhuma" : String.join(", ", Anuncios.importantes(this)), () -> abrir("importantes"));
        interruptor("Falar quem está ligando", "o nome do contato, quando o telefone toca", Anuncios.chamadaLigada(this), v -> {
            Anuncios.prefs(this).edit().putBoolean("chamada", v).apply();
            if (v) requestPermissions(new String[]{android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.READ_CONTACTS}, P_PERM);
            if (v && !Ajudante.ligado(this)) falar("Ligue também " + Persona.nosOutrosApps(this) + ", em Configurações, IA e assistente.");
        });
        entrada("Resumo, respostas e golpe com a IA", null, () -> abrir("ia_sozinha"));
        linha("Apagar o histórico das conversas", null,
                () -> { Anuncios.apagarHistorico(this); falar("Apagado."); }, null);
    }

    private void importantes() {
        fixarTitulo("Pessoas importantes");
        linha("Inserir uma pessoa ou grupo", null, () -> pedirTexto("Nome como aparece na notificação (contato ou grupo)", "", t -> {
            java.util.List<String> l = Anuncios.importantes(this); l.add(t); Anuncios.salvarImportantes(this, l); desenhar(); falar("Inserida.");
        }), null);
        texto("As mensagens destas pessoas ou grupos são faladas e vibram diferente.");
        java.util.List<String> l = Anuncios.importantes(this);
        if (l.isEmpty()) texto("Nenhuma ainda.");
        for (int k = 0; k < l.size(); k++) {
            int j = k;
            java.util.List<Object[]> as = new java.util.ArrayList<>();
            as.add(acao("Tirar", () -> { java.util.List<String> n = Anuncios.importantes(this); n.remove(j); Anuncios.salvarImportantes(this, n); desenhar(); falar("Tirada."); }));
            linha(l.get(k), null, null, as);
        }
    }

    private void pedirAcessoTotal() {
        if (Build.VERSION.SDK_INT < 30) return;
        try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Exception x) { falar("Não abriu."); } }
    }

    // ---------------------------------------------------------------- Assistente nos outros apps (serviço Ajudante)

    private static final float[] VELOCIDADES = {0.8f, 1.0f, 1.2f, 1.5f, 1.8f, 2.2f, 2.8f, 3.5f};
    private static final String[] NOMES_VELOCIDADE = {"Devagar", "Normal", "Um pouco rápida", "Rápida", "Muito rápida", "Bem rápida", "Rapidíssima (bom para o Eloquence)", "A mais rápida"};

    private void atalhoAcessibilidade() {
        String msg = "Nos ajustes que vou abrir, ligue o atalho de " + Persona.nosOutrosApps(this) + " e escolha Botão de acessibilidade (ou Gesto de acessibilidade). "
                + "Com o TalkBack ligado, o gesto é deslizar três dedos de baixo para cima, a partir da borda de baixo da tela. "
                + "Se o TalkBack também usar esse gesto, o Android pergunta qual serviço chamar: escolha o do Lançador. "
                + "Numa figurinha com o foco, o gesto descreve a figurinha; fora dela, abre o que estiver escolhido logo abaixo.";
        confirmar("Atalho de acessibilidade", msg, "Abrir os ajustes", () -> {
            Intent i = new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME, new android.content.ComponentName(this, Ajudante.class).flattenToString());
            try { startActivity(i); } catch (Exception e) {
                try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception x) { falar("Não consegui abrir."); }
            }
        });
    }

    private void ajudante() {
        fixarTitulo(Persona.nosOutrosApps(this));
        boolean lig = Ajudante.ligado(this);
        texto("É " + Persona.nome(this) + " dentro dos outros apps: dá nome a botões, descreve figurinhas, lê a tela e faz tarefas com você. É um serviço de acessibilidade.");
        if (!lig) {
            entrada("Ligar", Privilegio.pronto() ? "pelo Shizuku" : null,
                    () -> Ajudante.ligar(this, () -> h.post(() -> { desenhar(); falar(Ajudante.ligado(this) ? "Ligada." : "Ligue Assistente do Lançador nos outros apps, na lista."); })));
        } else if (Ajudante.ativo == null) {
            entrada("Parado: desligar e ligar de novo", null, () -> Ajudante.ligar(this, null));
        } else texto("Ligado.");
        entrada("O que faz nos outros apps", resumoAjudas(), () -> abrir("ajudante_faz"));
        entrada("Apps de banco", resumoBanco(), () -> abrir("banco"));
        // 2.12: "Como chamar" (gesto/botão de acessibilidade, o que abre, sacudir) foi para IA e assistente > Ágata > Como chamar.
        boolean asst = Assistente.escolhido(this);
        if (asst) Assistente.marcarQuis(this); // 2.15: lembra a escolha para reaplicar depois de reboot/atualização
        entrada("Assistente do Android", asst ? "escolhido, volta sozinho" : null, () -> {
            if (Privilegio.pronto()) rodarFora(() -> { boolean ok = Assistente.escolher(this); h.post(() -> { if (!ok) abrirAssistentePadrao(); else falar("Escolhido."); desenhar(); }); });
            else abrirAssistentePadrao();
        });
        ajudaSobre("Assistente nos outros apps");
    }

    /** 1.9.1: resumo do que está ligado no Ajudante, para a entrada "O que faz nos outros apps". */
    private String resumoAjudas() {
        int n = 0, t = 1 + Ajudante.AJUDAS.length;
        if (Ajudante.prefs(this).getBoolean("botoes", false)) n++;
        for (String[] a : Ajudante.AJUDAS) if (Ajudante.faz(this, a[0])) n++;
        return n == t ? "tudo ligado" : n + " de " + t + " ajudas ligadas";
    }

    /** 1.9.1: cada ajuda do Ajudante se liga e desliga aqui. */
    private void ajudanteFaz() {
        fixarTitulo("O que faz nos outros apps");
        interruptor("Ler pelo TalkBack, se ligado", "as descrições de botões e figurinhas saem pela voz do leitor de tela, não pela de " + Persona.nome(this) + " — uma voz só, sem confusão",
                Leitura.peloLeitor(this), v -> Leitura.peloLeitor(this, v));
        interruptor("Dar nome a botões sem nome", null,
                Ajudante.prefs(this).getBoolean("botoes", false), v -> { Ajudante.prefs(this).edit().putBoolean("botoes", v).apply(); if (v && IA.chave(this).isEmpty()) falar("Precisa de uma chave de IA, em " + IA.CAMINHO_CHAVES + "."); });
        int kf = java.util.Arrays.asList(Ajudante.MODOS_FIGURINHAS).indexOf(Ajudante.modoFigurinhas(this));
        seletor("Descrever figurinhas", Ajudante.NOMES_FIGURINHAS[Math.max(0, kf)], "Descrever figurinhas", Ajudante.NOMES_FIGURINHAS, kf, k -> {
            Ajudante.prefs(this).edit().putString("figurinhas", Ajudante.MODOS_FIGURINHAS[k]).apply();
            if (k < 2 && IA.chave(this).isEmpty()) falar("Precisa de uma chave de IA, em " + IA.CAMINHO_CHAVES + ".");
        });
        int nf = Ajudante.quantasFigurinhas(this);
        if (nf > 0) linha("Esquecer descrições de figurinhas", "Esquecer descrições de figurinhas, " + nf, () -> { Ajudante.esquecerFigurinhas(this); falar("Esquecidas."); desenhar(); }, null);
        Map<String, Integer> comNomes = Ajudante.appsComBotoes(this);
        entrada("Em quais apps dar nome a botões", comNomes.isEmpty() ? null : comNomes.size() + (comNomes.size() == 1 ? " app com nomes" : " apps com nomes"), () -> abrir("ajudante_apps"));
        for (String[] a : Ajudante.AJUDAS) {
            final String id = a[0];
            interruptor(a[1], null, Ajudante.faz(this, id), v -> Ajudante.fazer(this, id, v));
            if (id.equals("agente"))
                interruptor("Tarefas: mandar a foto da tela", null,
                        ModoIA.prefs(this).getBoolean("agente_foto", true), v -> ModoIA.prefs(this).edit().putBoolean("agente_foto", v).apply());
        }
    }

    /** 1.9.1: apps em que o Ajudante dá (ou não) nome a botões. Primeiro os que já têm nomes guardados, depois os outros. */
    private void ajudanteApps() {
        fixarTitulo("Em quais apps dar nome a botões");
        android.content.pm.PackageManager pm = getPackageManager();
        Map<String, Integer> comNomes = Ajudante.appsComBotoes(this);
        java.util.TreeMap<String, String> outros = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        try {
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                String p = r.activityInfo.packageName;
                if (p.equals(getPackageName()) || comNomes.containsKey(p)) continue;
                outros.put(r.loadLabel(pm) + "\u0000" + p, p);
            }
        } catch (Exception e) { /* nada */ }
        if (!comNomes.isEmpty()) {
            cabecalho("Com nomes guardados");
            for (Map.Entry<String, Integer> e : comNomes.entrySet()) {
                final String p = e.getKey();
                String nome = nomeDoPacote(pm, p);
                List<Object[]> acs = new ArrayList<>();
                acs.add(acao("Esquecer os nomes deste app", () -> { Ajudante.esquecerBotoesDe(this, p); falar("Esquecidos."); desenhar(); }));
                interruptor(nome, e.getValue() == 1 ? "1 botão com nome" : e.getValue() + " botões com nome", !Ajudante.foraDosBotoes(this, p), v -> Ajudante.botoesNoApp(this, p, v), acs);
            }
            int nb = Ajudante.quantosBotoes(this);
            linha("Esquecer os nomes de todos os apps", "Esquecer os nomes de botões guardados em todos os apps, " + nb, () -> { Ajudante.esquecerBotoes(this); falar("Esquecidos."); desenhar(); }, null);
        }
        cabecalho("Outros apps");
        for (Map.Entry<String, String> e : outros.entrySet()) {
            final String p = e.getValue();
            interruptor(e.getKey().substring(0, e.getKey().indexOf('\u0000')), null, !Ajudante.foraDosBotoes(this, p), v -> Ajudante.botoesNoApp(this, p, v));
        }
    }

    private static String nomeDoPacote(android.content.pm.PackageManager pm, String p) {
        try { return pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(); } catch (Exception e) { return p; }
    }

    private int kvDe() {
        float vel = ModoIA.prefs(this).getFloat("velocidade_voz", 1.2f);
        for (int k = 0; k < VELOCIDADES.length; k++) if (Math.abs(VELOCIDADES[k] - vel) < 0.05f) return k;
        return 2;
    }

    private void abrirAssistentePadrao() {
        falar("Escolha Lançador Acessível em Assistente digital.");
        for (String a : new String[]{Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS}) {
            try { startActivity(new Intent(a)); return; } catch (Exception e) { /* próximo */ }
        }
    }



    // ---------------------------------------------------------------- 1.6: Assistente (nome, jeito, voz)

    private android.content.SharedPreferences pp() { return Persona.prefs(this); }

    private void assistente() {
        fixarTitulo(Persona.nome(this) + ": nome, jeito e voz");
        entrada("Nome", Persona.nome(this), this::escolherNome);
        seletor("Como me refiro a " + Persona.nome(this), Persona.NOMES_GENERO[Persona.genero(this)], "Feminino ou masculino", Persona.NOMES_GENERO, Persona.genero(this),
                k -> { pp().edit().putInt("genero", k).apply(); desenhar(); });
        int kj = Persona.indice(Persona.JEITOS, Persona.jeito(this));
        seletor("Jeito de falar", Persona.NOMES_JEITOS[kj], "Jeito de falar", Persona.NOMES_JEITOS, kj, k -> {
            pp().edit().putString("jeito", Persona.JEITOS[k]).apply();
            if (Persona.JEITOS[k].equals("livre")) h.post(() -> pedirTexto("Descreva o jeito dela (ex.: fala como uma amiga baiana, faz piada, me anima)", pp().getString("jeito_livre", ""),
                    t -> { pp().edit().putString("jeito_livre", t).apply(); desenhar(); }));
        });
        entrada("Como ela chama você", Persona.chamarDe(this).isEmpty() ? "pelo jeito que ela quiser" : Persona.chamarDe(this),
                () -> pedirTexto("Como ela deve chamar você (nome ou apelido)", Persona.chamarDe(this), t -> { pp().edit().putString("chamar_de", t).apply(); desenhar(); }));

        cabecalho("Voz");
        String v = Persona.voz(this);
        int kv = Persona.indice(Persona.VOZES, v);
        seletor("Voz", Persona.NOMES_VOZES[kv], "Voz da assistente", Persona.NOMES_VOZES, kv, k -> {
            pp().edit().putString("voz", Persona.VOZES[k]).apply();
            Fala.reiniciar();
        });
        if (v.equals("sistema")) {
            String motor = pp().getString("motor", "");
            entrada("Voz instalada", motor.isEmpty() ? "a padrão do Android" : motor, () -> {
                java.util.List<String[]> ms = Fala.motores(this);
                if (ms.isEmpty()) { falar("Não achei vozes instaladas."); return; }
                String[] nomes = new String[ms.size()];
                int atual = 0;
                for (int k = 0; k < nomes.length; k++) { nomes[k] = ms.get(k)[1]; if (ms.get(k)[0].equals(motor)) atual = k; }
                escolher("Voz instalada", nomes, atual, k -> { pp().edit().putString("motor", ms.get(k)[0]).apply(); Fala.reiniciar(); });
            });
            entrada("Ajustes de voz do Android", null, () -> { try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); } catch (Exception e) { falar("Não abriu."); } });
        } else if (v.equals("gemini")) {
            int kg = Persona.indice(Persona.VOZES_GEMINI, Persona.vozGemini(this));
            String[] nomes = new String[Persona.VOZES_GEMINI.length];
            for (int k = 0; k < nomes.length; k++) nomes[k] = Persona.VOZES_GEMINI[k] + ", " + Persona.DESCRICAO_GEMINI[k];
            entrada("Voz do Gemini", nomes[kg], () -> escolher("Voz do Gemini", nomes, kg, k -> {
                pp().edit().putString("voz_gemini", Persona.VOZES_GEMINI[k]).apply();
                Voz.dizer(this, "Oi, eu sou " + Persona.nome(this) + ". Gostou desta voz?", true);
            }));
        } else if (v.equals("eleven")) {
            texto("ElevenLabs é um serviço de vozes muito naturais, com vozes prontas e clonagem de voz. Crie uma conta em elevenlabs.io e copie a chave da API. "
                    + "Clonar uma voz costuma precisar de um plano pago. A chave fica só neste celular.");
            entrada("Chave do ElevenLabs", Voz.chaveEleven(this).isEmpty() ? "falta" : "guardada", () -> pedirTexto("Chave da API do ElevenLabs", "",
                    t -> { pp().edit().putString("eleven_chave", t.trim()).apply(); desenhar(); falar("Chave guardada."); }));
            entrada("Escolher a voz", pp().getString("eleven_voz_nome", "nenhuma"), this::escolherVozEleven);
            entrada("Clonar uma voz", "com gravações de quem deu permissão", this::avisoClonar);
            String[] mods = {"eleven_multilingual_v2", "eleven_flash_v2_5", "eleven_turbo_v2_5"};
            String[] nomesMods = {"Multilíngue v2 (mais natural)", "Flash v2.5 (mais rápida, gasta menos)", "Turbo v2.5"};
            int km = Persona.indice(mods, pp().getString("eleven_modelo", mods[0]));
            seletor("Modelo de voz", nomesMods[km], "Modelo de voz", nomesMods, km, k -> pp().edit().putString("eleven_modelo", mods[k]).apply());
        }
        if (v.equals("leitor") || v.equals("sistema"))
            seletor("Velocidade da voz", NOMES_VELOCIDADE[kvDe()], "Velocidade da voz", NOMES_VELOCIDADE, kvDe(),
                    k -> { Fala.velocidade(this, VELOCIDADES[k]); Fala.falar(this, "Assim.", true); });
        linha("Ouvir a voz", null, () -> Voz.dizer(this, "Oi" + (Persona.chamarDe(this).isEmpty() ? "" : ", " + Persona.chamarDe(this)) + "! Eu sou "
                + Persona.nome(this) + ". Tô aqui pro que você precisar.", true), null);
        interruptor("Sininho antes de falar", null, Persona.somAntes(this), x -> pp().edit().putBoolean("som_antes", x).apply());

        cabecalho("Como chamar " + Persona.nome(this));
        entrada("Gesto ou botão de acessibilidade", "abre os ajustes do Android; use para voltar o botão do assistente, se você o tirou", this::atalhoAcessibilidade);
        String at = Persona.atalho(this);
        String[] ats = {"comando", "conversa", "resumo"};
        String[] nomesAt = {Persona.falarCom(this) + " (uma pergunta)", "Conversa ao vivo", "Falar o resumo do que chegou, sem sair do app (o botão de ligar e o bloco abrem " + Persona.falarCom(this) + ")"};
        int ka = Math.max(0, java.util.Arrays.asList(ats).indexOf(at));
        seletor("O gesto, o botão de ligar e o bloco abrem", nomesAt[ka], "O que abre", nomesAt, ka, k -> pp().edit().putString("atalho", ats[k]).apply());
        interruptor("Sacudir para falar", null, ModoIA.marcado(this, ModoIA.SACUDIR), lig -> { ModoIA.marcar(this, ModoIA.SACUDIR, lig); mudou(); });

        cabecalho("Conversa ao vivo");
        texto("A conversa ao vivo abre pelo gesto (se você escolheu acima) e no painel de " + Persona.nome(this) + ", depois da última tela. A voz rápida do Gemini é a mais ágil.");
        interruptor("Voz de " + Persona.nome(this) + " na conversa", "desligado, usa a voz rápida do Gemini", Persona.conversaComVoz(this), lig -> pp().edit().putBoolean("conversa_voz", lig).apply());
        String mv = pp().getString("modelo_vivo", "");
        entrada("Modelo da conversa ao vivo", mv.isEmpty() ? "automático (o mais novo do Gemini)" : mv, () -> escolherModelo("modelo_vivo", "bidiGenerateContent", "Modelo da conversa ao vivo"));
        String mt = pp().getString("modelo_tts", "");
        entrada("Modelo da voz do Gemini", mt.isEmpty() ? "automático" : mt, () -> escolherModelo("modelo_tts", "tts", "Modelo da voz"));
        ajudaSobre("Assistente");
    }

    /** 2.12: nome da assistente — sugestões (femininas, masculinas e neutras) ou escrever um nome livre. */
    private void escolherNome() {
        String[] sug = Persona.SUGESTOES_NOME;
        String[] nomes = new String[sug.length + 1];
        System.arraycopy(sug, 0, nomes, 0, sug.length);
        nomes[nomes.length - 1] = "Escrever outro nome";
        int atual = java.util.Arrays.asList(sug).indexOf(Persona.nome(this));
        escolher("Nome da assistente", nomes, atual, k -> {
            if (k == nomes.length - 1) {
                h.post(() -> pedirTexto("Nome da assistente", pp().getString("nome", ""), t -> {
                    pp().edit().putString("nome", t).apply(); desenhar(); Voz.dizer(this, "Oi! Agora eu sou " + t + ".", true); }));
                return;
            }
            pp().edit().putString("nome", sug[k]).apply(); desenhar(); Voz.dizer(this, "Oi! Agora eu sou " + sug[k] + ".", true);
        });
    }

    // ---------------------------------------------------------------- Sons da assistente (2.13)

    private String resumoSons() {
        if (!Sons.ligado(this)) return "desligados";
        int n = 0;
        for (String ev : Sons.EVENTOS) if (Sons.evOn(this, ev)) n++;
        return "ligados, " + n + (n == 1 ? " evento" : " eventos") + ", " + Sons.NOMES_VOLUME[Sons.idxVolume(this)].toLowerCase(Locale.getDefault());
    }

    private void sons() {
        String nome = Persona.nome(this);
        fixarTitulo("Sons de " + nome);
        interruptor("Ligar os sons", "sons curtos quando " + nome + " faz coisas", Sons.ligado(this),
                x -> { Sons.prefs(this).edit().putBoolean("ligado", x).apply(); desenhar(); });
        if (Sons.ligado(this)) {
            int kp = Sons.pacote(this);
            seletor("De onde vêm os sons", Sons.NOMES_PACOTE[kp], "De onde vêm os sons", Sons.NOMES_PACOTE, kp,
                    k -> { Sons.prefs(this).edit().putInt("pacote", k).apply(); Sons.preview(this, "resumo"); });
            int kv = Sons.idxVolume(this);
            seletor("Volume", Sons.NOMES_VOLUME[kv], "Volume dos sons", Sons.NOMES_VOLUME, kv,
                    k -> { Sons.prefs(this).edit().putInt("volume", Sons.VALS_VOLUME[k]).apply(); Sons.preview(this, "resumo"); });
            int kc = Sons.idxCaracter(this);
            String rc = Sons.CARACTER_NOMES[kc] + (kc == 0 ? " — " + Sons.caracterNomeAtual(this) : "");
            seletor("Tipo de som (voz de " + nome + ")", rc, "Tipo de som", Sons.CARACTER_NOMES, kc,
                    k -> { Sons.prefs(this).edit().putString("caracter", Sons.CARACTERES[k]).apply(); Sons.preview(this, "sucesso"); });
            if (kp == 1) {
                texto("As gravações reais seguem o tipo acima (que segue o avatar): gatinho mia, cachorrinho late, coruja pia, passarinho chilra, sininho toca. Para Vozinha e Toninhos suaves não há gravação, então cai nos sons gerados.");
                entrada("Créditos dos sons", "autores e licenças (Freesound)", () -> ler("Créditos dos sons reais", Sons.creditos(this)));
            }
            texto("Toque num evento para ligar ou desligar, ouvir o som ou pôr um som seu.");
            cabecalho("Eventos");
            for (int i = 0; i < Sons.EVENTOS.length; i++) {
                final String ev = Sons.EVENTOS[i];
                String est = Sons.evOn(this, ev) ? (Sons.temImport(this, ev) ? "ligado, som seu" : "ligado") : "desligado";
                entrada(Sons.NOMES[i], Sons.DESC[i] + " (" + est + ")", () -> menuSom(ev));
            }
        }
        ajudaSobre("Assistente");
    }

    private void menuSom(String ev) {
        boolean on = Sons.evOn(this, ev);
        List<String> ops = new ArrayList<>();
        List<Runnable> acs = new ArrayList<>();
        ops.add(on ? "Desligar este som" : "Ligar este som");
        acs.add(() -> { Sons.evLigar(this, ev, !on); if (!on) Sons.preview(this, ev); });
        ops.add("Ouvir");
        acs.add(() -> Sons.preview(this, ev));
        ops.add("Pôr um som meu (do celular)");
        acs.add(() -> importarSom(ev));
        if (Sons.temImport(this, ev)) {
            ops.add("Voltar ao som padrão");
            acs.add(() -> { Sons.limparImport(this, ev); falar("Voltou ao som padrão."); });
        }
        escolherAcao("O som de " + Sons.nomeDe(ev).toLowerCase(Locale.getDefault()), ops.toArray(new String[0]), acs);
    }

    /** Como escolher(), mas uma lista de ações (sem opção "atual" marcada): roda a ação e volta à tela. */
    private void escolherAcao(String titulo, String[] nomes, List<Runnable> acoes) {
        naEscolha = () -> {};
        limpar();
        fixarTitulo(titulo);
        for (int k = 0; k < nomes.length; k++) {
            int j = k;
            opcao(nomes[k], false, () -> { naEscolha = null; acoes.get(j).run(); desenhar(); });
        }
        focar(titulo());
    }

    private void importarSom(String ev) {
        evImport = ev;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
        try { startActivityForResult(i, P_SOM); } catch (Exception e) { falar("Não achei onde escolher o som."); }
    }

    // ---------------------------------------------------------------- Avatar da assistente (2.14)

    private void avatar() {
        String nome = Persona.nome(this);
        boolean ausente = secao.equals("avatar_ausente");
        fixarTitulo(ausente ? "Avatar do Modo ausente" : "Avatar de " + nome);
        if (ausente) texto("Um avatar à parte, só para o Modo ausente — diferente do que você usa na tela inicial. Aparece na notificação enquanto o modo está ligado.");
        // 2.22: desligar o avatar da assistente e os sons dela, logo no topo (fácil de achar).
        interruptor("Mostrar o avatar", "quando desligado, " + nome + " funciona sem rosto — no painel, na tela Agora e nas notificações", Avatar.mostrar(this),
                x -> { Avatar.mostrar(this, x); desenhar(); });
        if (!ausente)
            interruptor("Sons de " + nome, "os sons curtos que ela faz; abra \"Sons de " + nome + "\" para ajustar cada um", Sons.ligado(this),
                    x -> { Sons.prefs(this).edit().putBoolean("ligado", x).apply(); });
        if (!Avatar.mostrar(this)) {
            texto("O avatar está desligado. Dá para montar e ajustar aqui mesmo; ele só volta a aparecer quando você ligar \"Mostrar o avatar\".");
        }
        Avatar.esquecer();
        // prévia (quem enxerga vê; o leitor de tela lê a descrição)
        android.widget.ImageView iv = new android.widget.ImageView(this);
        int tam = dp(132);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(tam, tam);
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(10); lp.bottomMargin = dp(6);
        iv.setLayoutParams(lp);
        iv.setImageBitmap(Avatar.bitmap(this, tam, Avatar.FELIZ));
        iv.setContentDescription("Prévia do avatar. " + Avatar.descrever(this));
        iv.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        lista.addView(iv);

        linha("Descrever meu avatar", null, () -> falar(Avatar.descrever(this)), null);
        linha("Avatar aleatório", "monta um do nada, para experimentar", () -> { Avatar.aleatorio(this); desenhar(); falar(Avatar.descrever(this)); }, null);
        if (Avatar.temFoto(this))
            linha("Tirar a foto e voltar ao desenho", null, () -> { Avatar.prefs(this).edit().remove("foto").apply(); Avatar.esquecer(); MainActivity.recarregar = true; desenhar(); }, null);
        else
            linha("Pôr uma foto como avatar", "da galeria; é recortada num círculo", this::importarFotoAvatar, null);

        if (!Avatar.temFoto(this)) {
            cabecalho("Montar");
            opAv("Tipo", Avatar.TIPOS, "tipo", 0);
            int t = Avatar.tipo(this);
            if (t == 2) opAv("Animal", Avatar.BICHO_NOMES, "bicho", 0);
            if (t == 1) opAv("Orelhas", Avatar.ORELHA_NOMES, "orelha", 0);
            opAv("Cor de fundo", Avatar.FUNDO_NOMES, "fundo", 0);
            if (t != 2) {
                opAv("Tom de pele", Avatar.PELE_NOMES, "pele", 2);
                opAv("Formato do rosto", Avatar.ROSTO_NOMES, "rosto", 1);
                opAv("Cabelo", Avatar.CABELO_NOMES, "cabelo", 3);
                opAv("Cor do cabelo", Avatar.COR_CABELO_NOMES, "corCabelo", 2);
                opAv("Boca", Avatar.BOCA_NOMES, "boca", 0);
                opAv("Óculos", Avatar.OCULOS_NOMES, "oculos", 0);
                opAv("Roupa", Avatar.ROUPA_NOMES, "roupa", 0);
                opAv("Estilo (tema)", Avatar.ESTILO_NOMES, "estilo", 0);
                opAv("Maquiagem", Avatar.MAQ_NOMES, "maquiagem", 0);
                opAv("Marca no rosto", Avatar.MARCA_NOMES, "marca", 0);
                opAv("Joia (brinco, piercing)", Avatar.JOIA_NOMES, "joia", 0);
                opAv("Profissão ou acessório", Avatar.PROF_NOMES, "prof", 0);
            }
            opAv("Cor dos olhos", Avatar.OLHOS_NOMES, "olhos", 0);
            if (t == 1) opAv("Cor das orelhas", Avatar.CAT_COR_NOMES, "catCor", 0);
            else if (t == 2) opAv("Cor do bichinho", Avatar.CAT_COR_NOMES, "catCor", 0);
        }
        cabecalho("Onde aparece");
        interruptor("No painel de " + nome, "no alto da tela da assistente", Avatar.mostrarPainel(this),
                x -> { Avatar.prefs(this).edit().putBoolean("noPainel", x).apply(); MainActivity.recarregar = true; });
        interruptor("Na tela Agora", null, Avatar.mostrarAgora(this),
                x -> Avatar.prefs(this).edit().putBoolean("naAgora", x).apply());
        interruptor("Caras e emoções nas notificações", "o avatar com a expressão da hora (feliz, surpresa, urgente)", Avatar.get(this, "notif", 1) == 1,
                x -> Avatar.set(this, "notif", x ? 1 : 0));
        ajudaSobre("Assistente");
    }

    /** Uma opção do avatar: mostra o valor atual e, ao tocar, a lista de opções; ao escolher, redesenha a prévia. */
    private void opAv(String titulo, String[] nomes, String chave, int padrao) {
        int atual = Avatar.get(this, chave, padrao);
        if (atual < 0 || atual >= nomes.length) atual = 0;
        final int a = atual;
        seletor(titulo, nomes[a], titulo, nomes, a, k -> { Avatar.set(this, chave, k); Avatar.esquecer(); });
    }

    private void importarFotoAvatar() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(Intent.createChooser(i, "Escolha a foto"), P_FOTO_AVATAR); } catch (Exception e) { falar("Não achei a galeria."); }
    }

    /** Lista os modelos do Gemini com um método (ou "tts" no nome) para escolher; o primeiro é Automático. */
    private void escolherModelo(String pref, String filtro, String titulo) {
        falar("Procurando os modelos…");
        rodarFora(() -> {
            java.util.List<String> l = new java.util.ArrayList<>();
            l.add("Automático");
            try {
                Persona.prefs(this).edit().remove("modelos").apply();
                for (String[] x : Voz.modelosGemini(this)) if (filtro.equals("tts") ? x[0].contains("tts") : x[1].contains(filtro)) l.add(x[0]);
            } catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); return; }
            String[] nomes = l.toArray(new String[0]);
            String atual = pp().getString(pref, "");
            int k0 = Math.max(0, l.indexOf(atual));
            h.post(() -> escolher(titulo, nomes, k0, k -> pp().edit().putString(pref, k == 0 ? "" : nomes[k]).apply()));
        });
    }

    private void escolherVozEleven() {
        if (Voz.chaveEleven(this).isEmpty()) { falar("Primeiro, a chave."); return; }
        falar("Procurando as vozes…");
        rodarFora(() -> {
            try {
                java.util.List<String[]> vs = Voz.vozesEleven(this);
                String[] nomes = new String[vs.size()];
                int atual = 0;
                for (int k = 0; k < nomes.length; k++) {
                    nomes[k] = vs.get(k)[1] + (vs.get(k)[2].equals("cloned") ? " (clonada)" : "");
                    if (vs.get(k)[0].equals(pp().getString("eleven_voz", ""))) atual = k;
                }
                int fa = atual;
                h.post(() -> {
                    if (nomes.length == 0) { falar("A conta não tem vozes."); return; }
                    escolher("Voz do ElevenLabs", nomes, fa, k -> {
                        pp().edit().putString("eleven_voz", vs.get(k)[0]).putString("eleven_voz_nome", nomes[k]).apply();
                        Voz.dizer(this, "Oi, eu sou " + Persona.nome(this) + ". Gostou desta voz?", true);
                    });
                });
            } catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); }
        });
    }

    private void avisoClonar() {
        if (Voz.chaveEleven(this).isEmpty()) { falar("Primeiro, a chave do ElevenLabs."); return; }
        confirmar("Clonar uma voz", "Só clone a sua voz ou a de alguém que deu permissão. Escolha de 1 a 5 gravações de áudio da pessoa falando sozinha, "
                + "sem música, somando pelo menos um minuto (o ideal são uns três). A voz fica na sua conta do ElevenLabs.", "A pessoa deu permissão, escolher os áudios", () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(i, P_CLONE); } catch (Exception e) { falar("Não achei onde escolher os áudios."); }
        });
    }

    private void clonar(java.util.List<android.net.Uri> us) {
        pedirTexto("Nome para esta voz", Persona.nome(this), nome -> {
            falar("Clonando a voz. Pode levar um minuto.");
            rodarFora(() -> {
                try {
                    String id = Voz.clonarEleven(this, nome, us);
                    pp().edit().putString("eleven_voz", id).putString("eleven_voz_nome", nome + " (clonada)").putString("voz", "eleven").apply();
                    h.post(() -> { desenhar(); Voz.dizer(this, "Pronto! Esta é a voz " + nome + ". Ficou parecida?", true); });
                } catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); }
            });
        });
    }

    // ---------------------------------------------------------------- 1.5: IA local

    private void iaLocal() {
        fixarTitulo("IA local, sem internet");
        texto("Um modelo pequeno roda no próprio celular, sem internet e sem chave: serve para falar com a assistente, rotinas, resumos, respostas e o atendimento, "
                + "só com texto (fotos e áudios continuam no Gemini ou no Groq). É mais simples e mais lento que o Gemini. "
                + "O modelo não vem junto com o app porque tem de 600 megabytes a 1,6 gigabyte: o Lançador ficaria grande demais para atualizar. Baixe aqui uma vez, de preferência no Wi-Fi.");
        boolean tem = IaLocal.temModelo(this);
        texto(tem ? "Modelo instalado: " + IA.prefs(this).getString("ia_local_nome", "sem nome") + ", " + Relatorio.tamanho(IaLocal.arquivo(this).length()) + "." : "Nenhum modelo instalado ainda.");
        if (IaLocal.baixando(this)) {
            String st = IaLocal.conferirDownload(this);
            if (IaLocal.baixando(this)) {
                linha(st, st + " Toque para atualizar", () -> { desenhar(); falar(IaLocal.conferirDownload(this)); }, null);
                linha("Cancelar o download", null, () -> { IaLocal.cancelarDownload(this); desenhar(); falar("Cancelado."); }, null);
            } else { tem = IaLocal.temModelo(this); falar(st); h.post(this::desenhar); return; }
        } else {
            cabecalho(tem ? "Trocar por outro modelo" : "Baixar um modelo");
            for (String[] m : IaLocal.CATALOGO) linha("Baixar: " + m[0], null, () -> baixarModelo(m[1]), null);
            entrada("Token do Hugging Face", IaLocal.tokenHf(this).isEmpty() ? "vazio; só o Gemma precisa" : "guardado",
                    () -> pedirTexto("Token de leitura do Hugging Face (hf_...). Crie em huggingface.co, Settings, Access Tokens", IaLocal.tokenHf(this),
                            t -> { IA.prefs(this).edit().putString("hf_token", t.trim()).apply(); desenhar(); falar("Token guardado."); }));
        }
        entrada(tem ? "Usar um arquivo que já tenho" : "Escolher um arquivo .task que já tenho", "arquivo .task do MediaPipe", () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(i, P_MODELO); } catch (Exception e) { falar("Não achei onde escolher o arquivo."); }
        });
        if (!tem) return;
        cabecalho("Quando usar");
        String u = IaLocal.uso(this);
        opcao("Só sem internet (ou sem chave)", u.equals("sem_internet"), () -> { IA.prefs(this).edit().putString("ia_local", "sem_internet").apply(); desenhar(); });
        opcao("Sempre, para tudo que é texto", u.equals("sempre"), () -> { IA.prefs(this).edit().putString("ia_local", "sempre").apply(); desenhar(); });
        opcao("Nunca", u.equals("nunca"), () -> { IA.prefs(this).edit().putString("ia_local", "nunca").apply(); desenhar(); });
        linha("Testar", null, () -> { falar("Carregando o modelo. A primeira vez demora."); rodarFora(() -> {
            String r; try { r = IaLocal.testar(this); } catch (Exception e) { r = "Não deu: " + e.getMessage(); }
            String f = r; h.post(() -> { focar(texto(f)); falar(f); });
        }); }, null);
        linha("Apagar o modelo", null, () -> confirmar("Apagar o modelo?", "Libera " + Relatorio.tamanho(IaLocal.arquivo(this).length()) + ".", "Apagar", () -> { IaLocal.apagar(this); desenhar(); falar("Apagado."); }), null);
    }

    private void baixarModelo(String repo) {
        falar("Procurando o arquivo do modelo.");
        rodarFora(() -> {
            try {
                Object[] a = IaLocal.escolherArquivo(this, repo);
                String nome = (String) a[0];
                long tam = (Long) a[1];
                h.post(() -> confirmar("Baixar o modelo?", nome + (tam > 0 ? ", " + Relatorio.tamanho(tam) : "") + ". Continua baixando com o Lançador fechado; o progresso fica nas notificações.",
                        "Baixar", () -> { IaLocal.baixar(this, repo, nome); desenhar(); falar("Download começou."); }));
            } catch (Exception e) {
                String m = e.getMessage();
                h.post(() -> falar("Não deu: " + m));
            }
        });
    }

    private void instalarModelo(android.net.Uri u) {
        String nome = "";
        try (android.database.Cursor c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) nome = c.getString(0);
        } catch (Exception e) { /* nada */ }
        if (!nome.toLowerCase(Locale.ROOT).endsWith(".task") && !nome.toLowerCase(Locale.ROOT).endsWith(".bin")) falar("Atenção: o arquivo não termina em .task. Tentando mesmo assim.");
        falar("Copiando o modelo. Pode demorar alguns minutos.");
        String n = nome;
        rodarFora(() -> {
            String r;
            try { IaLocal.instalar(this, u, n); r = "Modelo instalado. Toque em Testar."; } catch (Exception e) { r = "Não deu: " + e.getMessage(); }
            String f = r;
            h.post(() -> { desenhar(); falar(f); });
        });
    }

    // ---------------------------------------------------------------- Aparência

    private void visualInt(String chave, int v) { Visual.prefs(this).edit().putInt(chave, v).apply(); mudou(); }

    private void aparencia() {
        fixarTitulo("Aparência");
        SharedPreferences vp = Visual.prefs(this);
        cabecalho("Papel de parede");
        entrada("Papel de parede da tela inicial", "HyperOS, foto da galeria ou outro app; com descrição", () -> lancador("papel"));
        entrada("Papel da tela de bloqueio", "uma foto da galeria", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(Intent.createChooser(i, "Escolha a imagem"), P_BLOQUEIO); } catch (Exception e) { falar("Não achei a galeria."); }
        });
        seletor("Escurecer o papel de parede", Visual.NOMES_ESCURO[vp.getInt("escuro", 0)], "Escurecer o papel", Visual.NOMES_ESCURO, vp.getInt("escuro", 0), k -> visualInt("escuro", k));
        cabecalho("Lista Todos os apps");
        interruptor("Ícone em cada app da lista", "desligado a lista abre mais rápido e o leitor lê só o nome", Visual.gavetaIcones(this), v -> vp.edit().putBoolean("gaveta_icones", v).apply());
        long gms = vp.getLong("gaveta_ms", -1);
        if (gms >= 0) texto("Última vez que abriu: " + gms + " milissegundos, com " + vp.getInt("gaveta_apps", 0) + " apps.");
        cabecalho("Cores e letras");
        interruptor("Cores que seguem o papel de parede", "o cartão, a doca e as janelas ganham o tom do papel", Visual.corDoPapel(this), v -> {
            vp.edit().putBoolean("corPapel", v).apply(); Visual.esquecerCorPapel(); mudou(); });
        boolean escuro = vp.getInt("escuro", 0) == 2 && vp.getInt("cartao", 2) >= 3;
        interruptor("Modo escuro", "papel escurecido, cartão e doca escuros", escuro, v -> {
            vp.edit().putInt("escuro", v ? 2 : 0).putInt("cartao", v ? 3 : 2).putInt("doca", 0).apply(); mudou(); });
        seletor("Fundo do cartão dos ícones", Visual.NOMES_CARTAO[vp.getInt("cartao", 2)], "Fundo do cartão", Visual.NOMES_CARTAO, vp.getInt("cartao", 2), k -> visualInt("cartao", k));
        seletor("Cor do contorno de foco", Visual.NOMES_COR[vp.getInt("corFoco", 0)], "Cor do contorno de foco", Visual.NOMES_COR, vp.getInt("corFoco", 0), k -> { visualInt("corFoco", k); recreate(); });
        seletor("Tamanho das letras", Visual.NOMES_LETRA[vp.getInt("letra", 1)], "Tamanho das letras", Visual.NOMES_LETRA, vp.getInt("letra", 1), k -> visualInt("letra", k));
        seletor("Relógio", Visual.NOMES_RELOGIO[Visual.relogio(this)], "Relógio", Visual.NOMES_RELOGIO, Visual.relogio(this), k -> visualInt("relogio", k));
        cabecalho("Cores das telas de ajustes");
        texto("O fundo e as abas arredondadas destas telas de Configurações. Vêm índigo com abas num azul mais claro.");
        seletor("Cor de fundo das telas", Visual.NOMES_COR_TELAS[Visual.corTelas(this)], "Cor de fundo das telas", Visual.NOMES_COR_TELAS, Visual.corTelas(this), k -> { visualInt("corTelas", k); recreate(); });
        seletor("Cor das abas das linhas", Visual.NOMES_COR_ABAS[Visual.corAbasIdx(this)], "Cor das abas das linhas", Visual.NOMES_COR_ABAS, Visual.corAbasIdx(this), k -> { visualInt("corAbas", k); recreate(); });
        cabecalho("Ícones");
        String[] tam = {"Pequeno", "Normal", "Grande"};
        seletor("Tamanho dos ícones", tam[d.tamanho].toLowerCase(Locale.ROOT), "Tamanho dos ícones", tam, d.tamanho, k -> { d.tamanho = k; d.salvar(); mudou(); });
        String[] forma = {"Como cada app desenhou", "Redondo", "Quadrado arredondado"};
        seletor("Formato dos ícones", forma[d.formaIcone].toLowerCase(Locale.ROOT), "Formato dos ícones", forma, d.formaIcone, k -> { d.formaIcone = k; d.salvar(); mudou(); });
        // 2.11: estilo dos ícones, como no iPhone (claro, escuro, tingido, transparência); padrão transparência (branco suave)
        seletor("Estilo dos ícones", Visual.NOMES_ICONE_MODO[Visual.iconeModo(this)], "Estilo dos ícones", Visual.NOMES_ICONE_MODO, Visual.iconeModo(this), k -> visualInt("iconeModo", k));
        if (Visual.iconeModo(this) == 3) entrada("Cor do tingido", Visual.NOMES_ICONE_COR[Visual.iconeCorIdx(this)], () -> escolher("Cor do tingido", Visual.NOMES_ICONE_COR, Visual.iconeCorIdx(this), k -> visualInt("iconeCor", k)));
        texto("O estilo fica melhor nos apps que trazem o ícone temático (Android 13 ou mais novo). Transparência deixa todos com um branco suave.");
        interruptor("Legenda embaixo dos ícones", "o nome do app escrito sob cada ícone; o leitor de tela fala de qualquer jeito", d.mostrarNomes, v -> { d.mostrarNomes = v; d.salvar(); mudou(); });
        entrada("Pacote de ícones", nomePacote(), this::escolherPacote);
        cabecalho("Doca e animações");
        seletor("Estilo da doca", Visual.NOMES_DOCA[Visual.docaEstilo(this)], "Estilo da doca", Visual.NOMES_DOCA, Visual.docaEstilo(this), k -> visualInt("doca", k));
        if (Visual.docaEstilo(this) == 3) entrada("Cor da doca", Visual.NOMES_COR_DOCA[vp.getInt("docaCor", 0)], () -> escolher("Cor da doca", Visual.NOMES_COR_DOCA, vp.getInt("docaCor", 0), k -> visualInt("docaCor", k)));
        seletor("Animações", Visual.NOMES_ANIMACAO[Visual.animacao(this)], "Animações", Visual.NOMES_ANIMACAO, Visual.animacao(this), k -> visualInt("animacao", k));
        seletor("Velocidade das animações", Visual.NOMES_VELOCIDADE[vp.getInt("velocidade", 1)], "Velocidade das animações", Visual.NOMES_VELOCIDADE, vp.getInt("velocidade", 1), k -> visualInt("velocidade", k));
        cabecalho("Barras do sistema");
        texto("A barra de cima (relógio, sinal) e a de baixo (voltar, início, recentes). Transparentes, o papel de parede aparece atrás, sem as faixas opacas.");
        seletor("Barras", Visual.NOMES_BARRAS[Visual.barras(this)], "Barras do sistema", Visual.NOMES_BARRAS, Visual.barras(this), k -> {
            vp.edit().putInt("barras", k).apply(); Visual.aplicarBarras(this); mudou(); });
        seletor("Ícones das barras", Visual.NOMES_BARRAS_ICONES[Visual.barrasIcones(this)], "Ícones das barras", Visual.NOMES_BARRAS_ICONES, Visual.barrasIcones(this), k -> {
            vp.edit().putInt("barrasIcones", k).apply(); Visual.aplicarBarras(this); mudou(); });
    }

    // ---------------------------------------------------------------- Widgets

    private void widgets() {
        fixarTitulo("Tela inicial e tela Agora");
        // 2.8: colunas, perfil de trabalho e leitura vieram de "Telas e ícones" (desfeito)
        cabecalho("Telas e apps");
        if (Apps.temTrabalho(this)) {
            interruptor("Apps do perfil de trabalho", "aparecem com (trabalho) no nome; desligado, saem também das telas e da doca", Apps.mostrarTrabalho(this),
                    v -> { Visual.prefs(this).edit().putBoolean("trabalho", v).apply(); mudou(); });
            boolean pausado = Apps.trabalhoPausado(this);
            entrada(pausado ? "Voltar o perfil de trabalho" : "Pausar o perfil de trabalho", pausado ? "pausado agora" : "ligado agora", () -> {
                if (Apps.pausarTrabalho(this, !pausado)) { falar(pausado ? "Pedido para voltar o trabalho. O Android pode pedir o PIN do trabalho." : "Trabalho pausado: os apps dele não abrem nem avisam."); h.postDelayed(this::desenhar, 1500); }
                else falar("O Android só deixa a tela inicial padrão fazer isso. Use Tornar este o lançador do celular, ou pause pelo painel de ajustes rápidos.");
            });
        }
        seletor("Colunas", String.valueOf(d.colunas), "Colunas", new String[]{"3", "4", "5", "6"}, d.colunas - 3, k -> { d.colunas = k + 3; d.salvar(); mudou(); });
        interruptor("Nomes embaixo dos ícones", "o leitor de tela fala os nomes de qualquer jeito", d.mostrarNomes, v -> { d.mostrarNomes = v; d.salvar(); mudou(); });
        interruptor("Apps instalados vão para a última tela", "desligado, ficam só em Todos os apps", d.novosNaTela, v -> { d.novosNaTela = v; d.salvar(); mudou(); });
        interruptor("Número de notificações nos ícones", "o leitor de tela fala quantas de qualquer jeito", Visual.contador(this), v -> { Visual.prefs(this).edit().putBoolean("contador", v).apply(); mudou(); });
        cabecalho("Tempo e agenda");
        // 2.3: bateria, tempo e agenda saíram da tela inicial; ficam na tela Agora
        String cid = Widgets.prefs(this).getString("cidade", "");
        entrada("Lugar do tempo", cid.isEmpty() ? "pela localização do celular" : cid, () -> pedirTexto("Cidade do tempo (vazio: pela localização)", cid, nome -> {
            Widgets.prefs(this).edit().putString("cidade", nome).putLong("tempoEm", 0).apply(); mudou(); desenhar(); }));
        if (cid.isEmpty() && !Widgets.temLocalizacao(this)) linha("Permitir a localização, para o tempo", null,
                () -> requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION}, P_PERM), null);
        if (!Widgets.temAgenda(this)) linha("Permitir ler a agenda", null,
                () -> requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, P_PERM), null);
        cabecalho("Doca");
        String[] tams = new String[8];
        for (int k = 0; k < 8; k++) tams[k] = (k + 4) + " lugares" + (k + 4 > 6 ? " (rola de lado)" : "");
        seletor("Tamanho da doca", d.tamDoca + " lugares", "Tamanho da doca", tams, d.tamDoca - 4, k -> { d.tamDoca = k + 4; d.salvar(); mudou(); });
        // 2.6: várias docas; na tela inicial, troca-se pelas ações de qualquer app da doca (Próxima doca, Doca anterior)
        for (int k = 0; k < d.docas.size(); k++) {
            final int j = k;
            int n = 0;
            for (int m = 0; m < d.tamDoca; m++) if (!d.docas.get(k)[m].isEmpty()) n++;
            List<Object[]> as = new ArrayList<>();
            if (k != d.docaAtual) as.add(acao("Usar esta doca agora", () -> { d.trocarDoca(j); d.salvar(); mudou(); desenhar(); falar("Agora na " + d.nomeDaDoca(j) + "."); }));
            as.add(acao("Renomear", () -> pedirTexto("Nome da " + d.nomeDaDoca(j), d.nomesDocas.get(j), t -> { d.nomesDocas.set(j, t.trim()); d.salvar(); mudou(); desenhar(); falar("Renomeada."); })));
            if (d.docas.size() > 1) as.add(acao("Apagar", () -> confirmar("Apagar a " + d.nomeDaDoca(j) + "?", "Os apps continuam no celular e nas telas; só esta doca some.", "Apagar",
                    () -> { d.apagarDoca(j); d.salvar(); mudou(); desenhar(); falar("Doca apagada."); })));
            String txt = d.nomeDaDoca(k) + (k == d.docaAtual && d.docas.size() > 1 ? ", em uso" : "") + ", " + (n == 1 ? "1 app" : n + " apps");
            linha(txt, null, null, as);
        }
        entrada("Adicionar doca", d.docas.size() == 1 ? "para ter mais de uma doca" : d.docas.size() + " docas", () -> {
            d.adicionarDoca(""); d.salvar(); mudou(); desenhar();
            falar(d.nomeDaDoca(d.docaAtual) + " criada e em uso. Na tela inicial, toque num lugar vazio da doca para inserir um app. Para dar um nome, use a ação Renomear.");
        });
        interruptor("Dizer \"na doca\" junto com o nome do app", Build.VERSION.SDK_INT >= 34 ? "desligado, o TalkBack fala Doca ao entrar nela" : null,
                Visual.prefs(this).getBoolean("docaNoNome", Build.VERSION.SDK_INT < 34), v -> { Visual.prefs(this).edit().putBoolean("docaNoNome", v).apply(); mudou(); });
        cabecalho("Leitura da tela inicial");
        interruptor("Dizer a posição dos apps", "como \"3 de 20\"; movendo um app, a posição é dita sempre",
                Visual.prefs(this).getBoolean("posicaoFala", false), v -> { Visual.prefs(this).edit().putBoolean("posicaoFala", v).apply(); mudou(); });
        interruptor("Dizer linha e coluna", "como \"linha 2, coluna 3\", para achar o app pelo lugar na tela",
                Visual.prefs(this).getBoolean("linhaColuna", false), v -> { Visual.prefs(this).edit().putBoolean("linhaColuna", v).apply(); mudou(); });
        interruptor("Ao abrir uma pasta, ir para o primeiro app", "desligado, o foco vai para o nome da pasta, como antes",
                Visual.prefs(this).getBoolean("pastaPrimeiro", true), v -> Visual.prefs(this).edit().putBoolean("pastaPrimeiro", v).apply());
        cabecalho("Na tela inicial");
        interruptor("Resumo do que chegou", "uma linha curta; tocar abre o resumo inteiro", Widgets.ligado(this, "resumo"), v -> {
            Widgets.prefs(this).edit().putBoolean("resumo", v).apply(); mudou();
            if (v && !IA.temTexto(this)) falar("Precisa de uma chave de IA, em " + IA.CAMINHO_CHAVES + ".");
            else if (v && !Avisos.permitido(this)) falar("Precisa do Acesso a notificações, em Configurações, Notificações.");
        });
        int kr = Resumo.indiceIntervalo(this);
        seletor("Refazer o resumo sozinho", Resumo.NOMES_INTERVALO[kr], "Refazer o resumo sozinho", Resumo.NOMES_INTERVALO, kr,
                k -> { Resumo.prefs(this).edit().putInt("intervalo", Resumo.INTERVALOS[k]).apply(); mudou(); });
        cabecalho("O que aparece na tela Agora");
        for (int k = 0; k < AgoraActivity.CARTOES.length; k++) {
            String id = AgoraActivity.CARTOES[k][0];
            interruptor(AgoraActivity.CARTOES[k][1], null, AgoraActivity.mostra(this, id), v -> Widgets.prefs(this).edit().putBoolean("agora_" + id, v).apply());
        }
        linha("Abrir a tela Agora", null, () -> startActivity(new Intent(this, AgoraActivity.class)), null);
        cabecalho("Começar do zero");
        linha("Esvaziar todas as telas", null, () -> {
            d.lembrar();
            d.telas.clear();
            d.telas.add(new Dados.Tela());
            d.salvar();
            mudou();
            falar("Telas esvaziadas. Para voltar: nas ações do título da tela, Desfazer a última mudança.");
        }, null);
    }

    // ---------------------------------------------------------------- 2.3: blocos dos ajustes rápidos

    /** Ligar um bloco põe ele na lista do Editar dos ajustes rápidos; desligar tira de lá e do painel (o Android some com ele). */
    private void blocos() {
        fixarTitulo("Blocos nos ajustes rápidos");
        texto("Desligado, o bloco some dos ajustes rápidos. Ligado, ele volta para a lista do Editar; para pôr no painel, toque em Pedir para pôr.");
        Object[][] bs = {{BlocoFalar.class, Persona.falarCom(this)}, {BlocoDescrever.class, "Descrever o foco ou a tela"}, {BlocoCentral.class, "Central de controle"}, {BlocoNota.class, "Nova nota em braille"}};
        android.content.pm.PackageManager pm = getPackageManager();
        for (Object[] x : bs) {
            android.content.ComponentName cn = new android.content.ComponentName(this, (Class<?>) x[0]);
            String nome = (String) x[1];
            boolean lig = pm.getComponentEnabledSetting(cn) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            List<Object[]> as = new ArrayList<>();
            if (lig) as.add(acao("Pedir para pôr no painel", () -> pedirBloco(cn, nome)));
            interruptor(nome, null, lig, v -> {
                pm.setComponentEnabledSetting(cn, v ? android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP);
                falar(v ? "Ligado. Para pôr no painel, use a ação Pedir para pôr no painel." : "Bloco tirado dos ajustes rápidos.");
                desenhar();
            }, as);
        }
    }

    private void pedirBloco(android.content.ComponentName cn, String nome) {
        if (Build.VERSION.SDK_INT < 33) { falar("Neste Android, insira o bloco pelo Editar dos ajustes rápidos."); return; }
        try {
            android.app.StatusBarManager sb = getSystemService(android.app.StatusBarManager.class);
            sb.requestAddTileService(cn, nome, android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher), getMainExecutor(),
                    r -> falar(r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                            ? "O bloco está nos ajustes rápidos." : "O bloco não foi adicionado."));
        } catch (Exception e) { falar("Não consegui pedir. Insira o bloco pelo Editar dos ajustes rápidos."); }
    }

    static final String[] NOMES_PASTA = {"Só o nome da pasta", "O nome e quantos apps", "O nome, quantos apps e os três primeiros"};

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
        // 2.30: procurar e instalar acontecem aqui mesmo, sem ir para a tela inicial (antes era preciso tocar duas vezes).
        if (atu == null) atu = new Atualizar(this);
        Atualizar.ouvinte = ouvinteAt;
        if (MainActivity.versaoNova != null) linha("Instalar a versão " + MainActivity.versaoNova, null, this::atualizarAgora, null);
        linha("Procurar atualização agora", null, () -> { instalarSeHouver = false; falar("Procurando."); atu.verificar(); }, null);
        SharedPreferences aj = getSharedPreferences("ajustes", MODE_PRIVATE);
        String modo = aj.getString("atualizar", "sozinho");
        String[] ids = {"sozinho", "avisar", "nao"};
        String[] nomes = {"Atualizar sozinho (baixa no Wi-Fi e instala com o Lançador parado)", "Só avisar das versões novas", "Não procurar sozinho"};
        int atual = java.util.Arrays.asList(ids).indexOf(modo);
        seletor("Como atualizar", nomes[Math.max(0, atual)], "Como atualizar", nomes, atual, k -> aj.edit().putString("atualizar", ids[k]).apply());
    }

    // ---------------------------------------------------------------- Mais apps (1.9; nome novo na 2.0)

    private String resumoComplementos() {
        int inst = 0, novas = 0;
        for (Complementos.App a : Complementos.APPS) {
            if (Complementos.instalado(this, a) != null) inst++;
            if (Complementos.temNova(this, a)) novas++;
        }
        String s = inst == 0 ? "Atendente, Ânima e outros: nenhum instalado" : inst == 1 ? "1 instalado" : inst + " instalados";
        if (novas > 0) s += novas == 1 ? ", 1 com versão nova" : ", " + novas + " com versão nova";
        return s;
    }

    private final Map<String, android.widget.Button> botoesApps = new java.util.HashMap<>();

    private void complementos() {
        fixarTitulo("Mais apps");
        botoesApps.clear();
        for (Complementos.App a : Complementos.APPS) {
            botoesApps.put(a.id, entrada(a.nome, Complementos.resumo(this, a), () -> abrir("app:" + a.id)));
        }
        // procura as versões novas sem redesenhar (o foco do leitor não pula): só troca o resumo de cada um
        ouvirComplementos();
        if (!verificouApps) {
            verificouApps = true;
            for (Complementos.App a : Complementos.APPS) if (a.json != null && Complementos.instalado(this, a) != null) Complementos.verificar(this, a);
        }
    }

    private void ouvirComplementos() {
        Complementos.ouvinte = new Complementos.Ouvinte() {
            @Override public void verificada(Complementos.App a, org.json.JSONObject j, String erro) {
                if (secao.equals("complementos")) {
                    android.widget.Button b = botoesApps.get(a.id);
                    String r = Complementos.resumo(ConfigActivity.this, a);
                    if (b != null) { b.setText(a.nome + "\n" + r); b.setContentDescription(a.nome + ", " + r); }
                } else if (secao.equals("app:" + a.id)) {
                    if (j == null) { if (estadoApp != null) estadoApp.setText("Não consegui ver a versão do site: " + erro); }
                    else if (naEscolha == null && !Complementos.versaoVista(ConfigActivity.this, a).equals(vistaNaTela)) desenhar(); // só se mudou
                }
            }
            @Override public void progresso(Complementos.App a, int pct) { if (pct < 100) falar("Baixando o " + a.nome + ", " + pct + " por cento."); }
            @Override public void resultado(Complementos.App a, String tipo, String texto) {
                falar(texto);
                if (!tipo.equals("instalando") && !tipo.equals("perguntar") && naEscolha == null) h.postDelayed(ConfigActivity.this::desenhar, 400);
            }
        };
    }

    // ---------------------------------------------------------------- Atualizar o Lançador sem sair da tela (2.30)

    private Atualizar atu;
    private org.json.JSONObject novaAt;
    private boolean baixadaAt = false, instalarSeHouver = false;

    private void atualizarAgora() {
        if (atu == null) return;
        if (novaAt == null) { instalarSeHouver = true; falar("Procurando a atualização."); atu.verificar(); return; }
        comecarAt();
    }

    private void comecarAt() {
        if (baixadaAt) instalarAt();
        else { falar("Baixando a versão " + novaAt.optString("versionName") + ". Eu aviso quando estiver pronta."); atu.baixar(); }
    }

    private void instalarAt() {
        if (!atu.podeInstalar()) {
            atu.pedirPermissao();
            falar("Antes, o Android precisa deixar o Lançador instalar atualizações. Abri o ajuste: ative Permitir desta fonte, volte e toque em Instalar.");
            return;
        }
        falar("Atualizando o Lançador para a versão " + novaAt.optString("versionName") + ". Ele fecha e abre sozinho." + (atu.semPerguntar() ? "" : " O Android vai perguntar: toque em Atualizar."));
        h.postDelayed(() -> atu.instalar(), 2500);
    }

    private final Atualizar.Ouvinte ouvinteAt = new Atualizar.Ouvinte() {
        @Override public void verificada(org.json.JSONObject j, String erro) {
            boolean instalar = instalarSeHouver;
            instalarSeHouver = false;
            if (j == null) { falar("Não consegui procurar a atualização: " + erro); return; }
            if (j.optInt("versionCode") > j.optInt("instalada")) {
                novaAt = j;
                baixadaAt = j.optBoolean("baixada");
                MainActivity.versaoNova = j.optString("versionName");
                String nov = j.optString("novidades").isEmpty() ? "" : " Novidades: " + j.optString("novidades");
                if (instalar) { falar("Há a versão " + j.optString("versionName") + "." + nov); comecarAt(); return; }
                if ("atualizacoes".equals(secao) && naEscolha == null) desenhar();
                falar("Há uma versão nova: " + j.optString("versionName") + "." + nov + " Toque em Instalar.");
            } else {
                novaAt = null; baixadaAt = false; MainActivity.versaoNova = null;
                if ("atualizacoes".equals(secao) && naEscolha == null) desenhar();
                falar("O Lançador já está na versão mais nova.");
            }
        }
        @Override public void progresso(int pct) { if (pct > 0 && pct < 100 && pct % 30 < 10) falar("Baixando, " + pct + " por cento."); }
        @Override public void baixada(boolean ok, String erro) {
            if (ok) { baixadaAt = true; if (novaAt != null) instalarAt(); }
            else falar("Não consegui baixar a atualização: " + erro);
        }
        @Override public void resultado(String tipo, String erro) {
            if ("perguntar".equals(tipo)) return;
            if ("permissao".equals(tipo)) falar("Falta permitir que o Lançador instale atualizações. Abri o ajuste: ative Permitir desta fonte, volte e toque em Instalar.");
            else if ("cancelada".equals(tipo)) falar("Atualização cancelada. Quando quiser, toque em Instalar.");
            else falar("Não consegui instalar a atualização" + (erro.isEmpty() ? "." : ": " + erro));
        }
    };

    @Override protected void onDestroy() {
        if (atu != null) { if (Atualizar.telaAberta == this) Atualizar.telaAberta = null; if (Atualizar.ouvinte == ouvinteAt) Atualizar.ouvinte = null; }
        if (secao != null && (secao.equals("complementos") || secao.startsWith("app:"))) Complementos.ouvinte = null;
        super.onDestroy();
    }

    private android.widget.TextView estadoApp;
    private String vistaNaTela = "";
    private boolean verificouApps = false; // uma vez por janela: a resposta redesenha

    private void complemento(String id) {
        Complementos.App a = Complementos.app(id);
        if (a == null) { inicio(); return; }
        fixarTitulo(a.nome);
        ouvirComplementos();
        texto(a.descricao);
        android.content.pm.PackageInfo p = Complementos.instalado(this, a);
        String vista = Complementos.versaoVista(this, a);
        vistaNaTela = vista;
        String est;
        if (p == null) est = "Não instalado." + (vista.isEmpty() ? "" : " Versão no site: " + vista + ".");
        else est = "Instalado, versão " + p.versionName + "." + (Complementos.temNova(this, a) ? " Há a versão " + vista + "." : vista.isEmpty() ? "" : " É a mais nova.");
        estadoApp = texto(est);
        if (Complementos.baixando(a)) texto("Baixando agora. Eu aviso quando terminar.");
        else if (p == null) linha("Baixar e instalar o " + a.nome, null, () -> { falar("Baixando o " + a.nome + "."); Complementos.instalar(this, a); }, null);
        else if (Complementos.temNova(this, a)) linha("Atualizar o " + a.nome + " para a versão " + vista, null, () -> { falar("Baixando a versão " + vista + "."); Complementos.instalar(this, a); }, null);
        if (p != null) {
            linha("Abrir o " + a.nome, null, () -> {
                android.content.Intent i = getPackageManager().getLaunchIntentForPackage(a.pacote);
                if (i != null) startActivity(i); else falar("Não consegui abrir.");
            }, null);
            if (a.json == null) linha("Baixar de novo a versão do site", null, () -> Complementos.instalar(this, a), null);
        }
        if (a.id.equals("atendente") && p != null) atendente();
        if (a.json != null && !verificouApps) { verificouApps = true; Complementos.verificar(this, a); }
    }

    /** O que o Lançador faz com o Atendente. */
    private void atendente() {
        cabecalho("Ligação com o Lançador");
        boolean lig = AtendenteApp.ligado(this);
        if (!lig) {
            texto("Ligado ao Lançador, eu falo os pedidos novos e você pode pedir falando: como está o atendimento, pedidos de hoje, pagou o pedido 12, mande a carta do dia, ligue o atendimento.");
            linha("Ligar ao Lançador", "Ligar ao Lançador: o Atendente pergunta se você aceita", () -> {
                if (!AtendenteApp.pedirLigacao(this)) falar("Esta versão do Atendente ainda não liga ao Lançador. Atualize o Atendente.");
            }, null);
        } else {
            texto("Ligado. Peça falando ao Lançador: como está o atendimento, pedidos de hoje, pedidos esperando, pagou o pedido 12, mande a carta do dia, ligue ou desligue o atendimento.");
            linha("Como está o atendimento", null, () -> rodarFora(() -> {
                String t;
                try { t = AtendenteApp.fazer(this, new org.json.JSONObject()); } catch (Exception e) { t = e.getMessage(); }
                String tt = t;
                h.post(() -> { focar(texto(tt)); falar(tt); });
            }), null);
            linha("Usar no Atendente a mesma IA do Lançador", null, () -> rodarFora(() -> {
                String t;
                try { t = AtendenteApp.mandarIA(this); } catch (Exception e) { t = e.getMessage(); }
                String tt = t;
                h.post(() -> falar(tt));
            }), null);
            linha("Ligar o atendimento", null, () -> AtendenteApp.comando(this, "ligar"), null);
            linha("Desligar o atendimento", null, () -> AtendenteApp.comando(this, "desligar"), null);
            linha("Desligar do Atendente", null, () -> { AtendenteApp.esquecer(this); desenhar(); falar("Desligado do Atendente."); }, null);

            entrada("Respostas automáticas", RespostasActivity.atendenteLigado(this) ? Persona.nome(this) + " responde pelo Atendente" : "ninguém responde pelo Atendente",
                    () -> startActivity(new Intent(this, RespostasActivity.class)));
        }
        interruptor("Falar os avisos do Atendente", "pedido novo, comprovante e WhatsApp desconectado, mesmo sem fone",
                AtendenteApp.falarAvisos(this), v -> AtendenteApp.prefs(this).edit().putBoolean("falar", v).apply());
        interruptor("Atendimento quieto com o Atendente", "para os dois não responderem o mesmo cliente",
                AtendenteApp.quieto(this), v -> AtendenteApp.prefs(this).edit().putBoolean("quieto", v).apply());
    }

    private void virarPadrao() {
        if (Comandos.pronto()) {
            final String comp = getPackageName() + "/" + MainActivity.class.getName();
            new Thread(() -> {
                Privilegio.Saida s = Comandos.lancadorPadrao(this, comp);
                runOnUiThread(() -> {
                    if (s.ok()) falar("Pronto: o Lançador Acessível é a tela inicial.");
                    else { falar("O celular não deixou pelo Shizuku; escolha na tela."); virarPadraoPelaTela(); }
                });
            }).start();
            return;
        }
        virarPadraoPelaTela();
    }

    private void virarPadraoPelaTela() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); } catch (Exception x) { falar("Abra os Ajustes do Android, Apps, Apps padrão, Tela inicial."); return; }
        }
        falar("Escolha Lançador Acessível como tela inicial.");
    }

    @Override
    protected void onActivityResult(int p, int r, Intent dados) {
        super.onActivityResult(p, r, dados);
        if (p == AtendenteApp.PEDIDO_LIGAR) { String t = AtendenteApp.recebeuLigacao(this, r, dados); desenhar(); falar(t); return; }
        if (r != RESULT_OK || dados == null) return;
        if (p == P_CLONE) {
            java.util.List<android.net.Uri> us = new java.util.ArrayList<>();
            if (dados.getClipData() != null) for (int k = 0; k < dados.getClipData().getItemCount() && k < 5; k++) us.add(dados.getClipData().getItemAt(k).getUri());
            else if (dados.getData() != null) us.add(dados.getData());
            if (!us.isEmpty()) clonar(us);
            return;
        }
        if (dados.getData() == null) return;
        android.net.Uri u = dados.getData();
        if (p == P_MODELO) { instalarModelo(u); return; }
        if (p == P_BLOQUEIO) Visual.papelDeBloqueio(this, u);
        else if (p == P_SALVAR) Copia.salvar(this, u, Dados.ler(this).json());
        else if (p == P_ABRIR) { MainActivity.recarregar = true; Copia.abrir(this, u); }
        else if (p == P_SOM && evImport != null) { boolean ok = Sons.importar(this, evImport, u); falar(ok ? "Som importado." : "Não deu pra importar esse som."); }
        else if (p == P_FOTO_AVATAR) { Avatar.usarPerfil(secao.equals("avatar_ausente") ? Ausente.PERFIL_AVATAR : "avatar"); boolean ok = Avatar.salvarFoto(this, u); falar(ok ? "Foto posta como avatar." : "Não deu pra usar essa foto."); }
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { mudou(); }

    // ---------------------------------------------------------------- Como usar

    /** Seções da Ajuda abertas nesta tela (2.28: cada assunto recolhe e expande). */
    private final java.util.Set<String> ajudaAbertas = new java.util.HashSet<>();
    private boolean ajudaIniciada = false;

    /** Ajuda: títulos de verdade (o leitor pula de título em título); tocar abre ou fecha o assunto. aberta0 = assunto que já abre aberto. */
    private void ajuda(String aberta0) {
        fixarTitulo("Ajuda");
        if (!ajudaIniciada) { ajudaIniciada = true; if (aberta0 != null && !aberta0.isEmpty()) ajudaAbertas.add(aberta0); }
        linha("Perguntar sobre o Lançador", null, () -> {
            if (!IA.temTexto(this)) { falar("Falta a chave da IA."); abrir("chave"); return; }
            pedirTexto("Sua dúvida", "", q -> {
                falar("Consultando a ajuda…");
                rodarFora(() -> {
                    try { String r = Ajuda.responder(this, q); h.post(() -> Respostas.mostrarTexto(this, "Ajuda", r, null)); }
                    catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); }
                });
            });
        }, null);
        android.widget.Button foco = null;
        for (String[] sec : Ajuda.secoes(this)) {
            final boolean aberta = ajudaAbertas.contains(sec[0]);
            final android.widget.Button b = linha(sec[0], null, () -> {
                if (ajudaAbertas.contains(sec[0])) ajudaAbertas.remove(sec[0]); else ajudaAbertas.add(sec[0]);
                focoAjuda = sec[0];
                desenhar();
            }, null);
            if (Build.VERSION.SDK_INT >= 30) b.setStateDescription(aberta ? "aberto" : "fechado");
            if (Build.VERSION.SDK_INT >= 28) b.setAccessibilityHeading(true);
            b.setAccessibilityDelegate(new android.view.View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(android.view.View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.addAction(aberta ? android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE
                            : android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
                }
                @Override public boolean performAccessibilityAction(android.view.View host, int a, Bundle args) {
                    if (a == android.view.accessibility.AccessibilityNodeInfo.ACTION_EXPAND || a == android.view.accessibility.AccessibilityNodeInfo.ACTION_COLLAPSE) { host.performClick(); return true; }
                    return super.performAccessibilityAction(host, a, args);
                }
            });
            if (aberta) texto(sec[1]);
            if (sec[0].equals(focoAjuda) || (focoAjuda == null && sec[0].equals(aberta0))) foco = b;
        }
        focoAjuda = null;
        if (foco != null) focar(foco); else focarTitulo();
    }
    private String focoAjuda = null;
}

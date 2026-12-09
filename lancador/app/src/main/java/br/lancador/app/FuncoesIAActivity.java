package br.lancador.app;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;

/**
 * Funções de IA (1.4): a página à direita da última tela (deslizar com dois dedos para a esquerda chega aqui; para a direita, volta).
 * Tudo o que a IA faz quando a pessoa pede; o que ela faz sozinha liga em Configurações, Funções de IA.
 */
public class FuncoesIAActivity extends TelaBase {
    private static final int P_FOTO_DESCREVER = 1, P_FOTO_LER = 2, P_CAMERA = 3, P_AUDIO = 4;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Funções de IA");
        botaoBarra("Voltar às telas", () -> voltarDeslizando(1));
        botaoBarra("Ajustes da IA", () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "ia")));
        h.postDelayed(this::focarTitulo, 200);
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx > 0) { voltarDeslizando(1); return true; } return false; }

    private void desenhar() {
        limpar();
        boolean chave = !IA.chave(this).isEmpty();
        titulo.setContentDescription("Funções de IA" + (chave ? ", com o " + IA.nomeServico(this) : ", falta a chave"));
        if (!chave) {
            texto("A IA usa o Groq ou o Gemini, com uma chave sua (os dois têm uso grátis).");
            linha("Escolher o serviço e inserir a chave", null, () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave")), null);
        }
        cabecalho("Pedir");
        if (!IA.chaveGemini(this).isEmpty()) linha("Conversar com " + Persona.nome(this), "Conversar com " + Persona.nome(this) + ": conversa ao vivo por voz, como uma ligação",
                () -> startActivity(new Intent(this, ConversaActivity.class)), null);
        linha("Assistente: nome, jeito e voz", (Persona.temNome(this) ? Persona.nome(this) : "Sem nome ainda") + ". Assistente: nome, jeito e voz",
                () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "assistente")), null);
        linha("Falar com o Lançador", "Falar com o Lançador: peça qualquer coisa falando, como abrir um app, mandar mensagem, ligar o Wi-Fi ou perguntar",
                () -> startActivity(new Intent(this, ComandoActivity.class)), null);
        linha("Perguntar escrevendo", null, () -> { if (temChave()) pedirTexto("Sua pergunta", "", q -> Respostas.perguntar(this, "Resposta da IA", null, IA.PERGUNTAR, q, null)); }, null);
        linha("Atendimento dos clientes", "Atendimento dos clientes: responde no WhatsApp com mensagens prontas e IA, e marca consultas. "
                + (Atendimento.ligado(this) ? "Ligado" : "Desligado"), () -> startActivity(new Intent(this, AtendimentoActivity.class)), null);
        linha("Rotinas", "Rotinas: quando algo acontece, o Lançador faz sozinho. " + Rotinas.lista(this).size() + " criadas",
                () -> startActivity(new Intent(this, RotinasActivity.class)), null);
        linha("Fazer uma tarefa num app", "Fazer uma tarefa num app: o Lançador toca nos apps por você e pergunta antes de enviar ou pagar", () -> {
            if (!Ajudante.ligado(this)) { falar("Primeiro ligue o Ajudante."); startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "ajudante")); return; }
            pedirTexto("Qual tarefa? Por exemplo: manda no WhatsApp para a Ana que vou atrasar", "", t -> {
                try { Agente.comecar(this, t); moveTaskToBack(true); } catch (Exception e) { falar(e.getMessage()); }
            });
        }, null);
        linha("Memória", "Memória: o que você pediu para o Lançador lembrar", () -> startActivity(new Intent(this, MemoriaActivity.class)), null);
        cabecalho("Câmera ao vivo");
        for (String[] m : CameraActivity.MODOS) linha(m[1], null, () -> startActivity(new Intent(this, CameraActivity.class).putExtra("modo", m[0])), null);
        cabecalho("Onde estou");
        linha("Lugares", "Lugares: onde estou, lugares salvos, caminho e bússola", () -> startActivity(new Intent(this, LugaresActivity.class)), null);
        linha("Bússola", null, () -> startActivity(new Intent(this, BussolaActivity.class)), null);
        cabecalho("Ver e ouvir");
        linha("Áudios transcritos", "Áudios transcritos: mensagens de voz do WhatsApp em texto", () -> startActivity(new Intent(this, AudiosActivity.class)), null);
        linha("Descrever uma foto da galeria", null, () -> escolherImagem(P_FOTO_DESCREVER), null);
        linha("Tirar uma foto e descrever", null, this::tirarFoto, null);
        linha("Ler o texto de uma foto", null, () -> escolherImagem(P_FOTO_LER), null);
        linha("Transcrever um áudio", "Transcrever um áudio, como uma mensagem de voz", this::escolherAudio, null);
        linha("Descrever a tela de qualquer app", null, this::ajudaTela, null);
        linha("Descrever o papel de parede", null, () -> { startActivity(new Intent(this, MainActivity.class).putExtra("fazer", "ouvirPapel")); }, null);
        cabecalho("Organizar e resumir");
        linha("Resumir o que chegou", "Resumir o que chegou: a IA junta as notificações por app e por pessoa", () -> startActivity(new Intent(this, ChegouActivity.class).putExtra("resumir", true)), null);
        linha("Organizar as telas em pastas", "Organizar as telas em pastas: a IA propõe, você ouve e decide", () -> startActivity(new Intent(this, OrganizarActivity.class)), null);
        int feitos = ModoIA.quantosIcones(this);
        linha("Descrever os ícones agora", "Descrever os ícones agora" + (feitos > 0 ? ", " + feitos + " já descritos" : ""),
                () -> { if (temChave()) { startActivity(new Intent(this, MainActivity.class).putExtra("fazer", "descreverIcones")); } }, null);
        cabecalho("Celular");
        linha("Bateria e espaço", "Bateria e espaço: o que mais gasta e o que mais ocupa", () -> startActivity(new Intent(this, RelatorioActivity.class)), null);
        cabecalho("Outros assistentes");
        linha("Abrir o assistente do celular", null, this::abrirAssistente, null);
        linha("Abrir o Google Lens", null, this::abrirLens, null);
    }

    private boolean temChave() {
        if (!IA.chave(this).isEmpty()) return true;
        falar("Falta a chave da IA.");
        startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave"));
        return false;
    }

    private void escolherImagem(int pedido) {
        if (!temChave()) return;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(Intent.createChooser(i, "Escolha a imagem"), pedido); } catch (Exception e) { falar("Não achei a galeria."); }
    }

    private void tirarFoto() {
        if (!temChave()) return;
        Intent i = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, Arquivos.uriDaFoto());
        i.setClipData(ClipData.newRawUri("foto", Arquivos.uriDaFoto()));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        new java.io.File(getCacheDir(), "foto.jpg").delete();
        try { startActivityForResult(i, P_CAMERA); } catch (Exception e) { falar("Não achei o app da câmera."); }
    }

    private void escolherAudio() {
        if (!temChave()) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
        try { startActivityForResult(i, P_AUDIO); } catch (Exception e) { falar("Não achei onde escolher o áudio."); }
        falar("Dica: no WhatsApp, segure a mensagem de voz, toque em Compartilhar e escolha Transcrever com o Lançador.");
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (resultado != RESULT_OK) return;
        android.net.Uri u = pedido == P_CAMERA ? Arquivos.uriDaFoto() : dados == null ? null : dados.getData();
        if (u == null) return;
        if (pedido == P_AUDIO) {
            String mime = getContentResolver().getType(u);
            falar("Transcrevendo o áudio…");
            rodarFora(() -> {
                try { String t = IA.transcrever(this, u, mime); h.post(() -> Respostas.mostrarTexto(this, "Transcrição do áudio", t, null)); }
                catch (Exception e) { h.post(() -> falar("Não consegui transcrever: " + e.getMessage())); }
            });
            return;
        }
        rodarFora(() -> {
            try {
                Bitmap img = IA.imagem(this, u, 1600);
                h.post(() -> {
                    if (pedido == P_FOTO_LER) Respostas.perguntar(this, "Texto da foto", img, IA.LER_TEXTO, "Transcreva o texto desta imagem.", null);
                    else Respostas.perguntar(this, "Descrição da foto", img, IA.DESCREVER, "Descreva esta imagem.", null);
                });
            } catch (Exception e) { h.post(() -> falar("Não consegui abrir a imagem: " + e.getMessage())); }
        });
    }

    private void ajudaTela() {
        if (Ajudante.ativo != null) {
            falar("Com o Ajudante ligado: em qualquer app, segure o volume para cima. Descrevendo esta tela agora.");
            h.postDelayed(() -> { if (Ajudante.ativo != null) Ajudante.ativo.descreverTela(false); }, 2500);
            return;
        }
        String t = "Para a IA descrever o que está na tela de qualquer app:\n\n"
                + "1. Abra os ajustes rápidos (no TalkBack: deslize dois dedos de cima para baixo, duas vezes).\n"
                + "2. Toque em Editar e insira o bloco Descrever a tela, do Lançador Acessível. Só precisa fazer uma vez.\n"
                + "3. Em qualquer app, abra os ajustes rápidos e toque em Descrever a tela. O Android pergunta se pode capturar a tela: toque em Iniciar agora.\n"
                + "4. Em alguns segundos, a descrição aparece, com Perguntar mais e Copiar.\n\n"
                + "Para uma foto ou texto de outro app: Compartilhar, Descrever com o Lançador.";
        new android.app.AlertDialog.Builder(this).setTitle("Descrever a tela").setMessage(t)
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Inserir o bloco agora", (x, k) -> porBloco()).show();
    }

    private void porBloco() {
        if (Build.VERSION.SDK_INT < 33) { falar("Neste Android, insira o bloco pelo Editar dos ajustes rápidos."); return; }
        try {
            android.app.StatusBarManager sb = getSystemService(android.app.StatusBarManager.class);
            sb.requestAddTileService(new android.content.ComponentName(this, BlocoDescrever.class), "Descrever a tela",
                    android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher), getMainExecutor(),
                    r -> falar(r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                            ? "O bloco Descrever a tela está nos ajustes rápidos." : "O bloco não foi adicionado."));
        } catch (Exception e) { falar("Não consegui pedir. Insira o bloco pelo Editar dos ajustes rápidos."); }
    }

    private void abrirAssistente() {
        for (String a : new String[]{Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST}) {
            try { startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception e) { /* próximo */ }
        }
        falar("Não achei um assistente. Escolha um nos Ajustes do Android, Apps padrão, Assistente digital.");
    }

    private void abrirLens() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.google.ar.lens");
        if (i != null) { try { startActivity(i); return; } catch (Exception e) { /* tenta o app Google */ } }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("googleapp://lens")).setPackage("com.google.android.googlequicksearchbox").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { falar("Não achei o Google Lens. Ele vem no app Google."); }
    }
}

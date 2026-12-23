package br.cenafalada.app;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.webkit.JavascriptInterface;

import java.io.File;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Métodos que a página chama pelo objeto window.Android. */
public class Ponte {
    private final MainActivity tela;

    Ponte(MainActivity tela) { this.tela = tela; }

    // ---------- Atualização automática (2.7) ----------

    @JavascriptInterface public String versao() { try { return tela.getPackageManager().getPackageInfo(tela.getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }
    @JavascriptInterface public int versaoNumero() { return Atualizar.versaoInstalada(tela); }
    @JavascriptInterface public void atualizacaoVerificar() { tela.atualizar.verificar(); }
    @JavascriptInterface public void atualizacaoBaixar() { tela.atualizar.baixar(); }
    @JavascriptInterface public void atualizacaoInstalar() { tela.atualizar.instalar(); }
    @JavascriptInterface public void atualizacaoPermitir() { tela.atualizar.pedirPermissao(); }
    @JavascriptInterface public boolean atualizacaoPodeInstalar() { return tela.atualizar.podeInstalar(); }
    @JavascriptInterface public boolean atualizacaoRedeLivre() { return tela.atualizar.redeLivre(); }
    @JavascriptInterface public String atualizacaoAcabou() { return tela.atualizar.acabouDeAtualizar(); }

    // ---------- Permissões e entrada ----------

    @JavascriptInterface public boolean temPermissoes() { return tela.temPermissoes(); }

    @JavascriptInterface public void pedirPermissoes() { tela.pedirPermissoes(); }

    /**
     * 4.2: copia um arquivo do projeto de exemplo (assets/exemplo/nome) para a memória do app e devolve o caminho.
     * refazer = true joga fora a cópia e copia de novo (Restaurar o exemplo). Vazio se falhar.
     */
    @JavascriptInterface
    public String copiarExemplo(String nome, boolean refazer) {
        try {
            if (nome == null || nome.contains("/") || nome.contains("..") || nome.isEmpty()) return "";
            File pasta = new File(tela.getFilesDir(), "exemplo");
            if (!pasta.exists() && !pasta.mkdirs()) return "";
            File f = new File(pasta, nome);
            long esperado = -1;
            try (android.content.res.AssetFileDescriptor fd = tela.getAssets().openFd("exemplo/" + nome)) { esperado = fd.getLength(); } catch (Exception semTamanho) { /* asset comprimido: sem tamanho */ }
            boolean bom = f.exists() && f.length() > 0 && (esperado < 0 || f.length() == esperado);
            if (refazer || !bom) {
                // grava num arquivo temporário e só troca no fim: cópia que cai no meio não vira "boa"
                File tmp = new File(pasta, nome + ".tmp");
                try (java.io.InputStream in = tela.getAssets().open("exemplo/" + nome); java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.getFD().sync();
                }
                if (esperado >= 0 && tmp.length() != esperado) { tmp.delete(); return ""; }
                if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) { tmp.delete(); return ""; } }
            }
            return f.getAbsolutePath();
        } catch (Exception e) { return ""; }
    }

    @JavascriptInterface public String videoRecebido() { return tela.pegarVideoRecebido(); }

    @JavascriptInterface public void escolherVideos() { tela.escolher("video"); }

    @JavascriptInterface public void escolherMusica() { tela.escolher("musica"); }

    @JavascriptInterface public void escolherFundo() { tela.escolher("fundo"); }

    /** {duracao, largura, altura, temVideo, temAudio} ou {erro}. */
    @JavascriptInterface
    public String info(String uri) {
        try { return Midia.info(tela, Midia.uri(uri)).toString(); }
        catch (Exception e) { return "{\"erro\":" + org.json.JSONObject.quote(String.valueOf(e.getMessage())) + "}"; }
    }

    // ---------- Câmera ----------

    @JavascriptInterface public void abrirCamera(boolean frente, String qualidade) { tela.gravador.abrir(frente, qualidade); }

    @JavascriptInterface public void fecharCamera() { tela.gravador.fechar(); }

    @JavascriptInterface public String diagnosticoCamera() { return tela.gravador.diagnostico(); }

    @JavascriptInterface public void cameraModoNormal() { tela.runOnUiThread(tela.gravador::zerarModoSeguro); }

    /** Ajustes que pedem religar a câmera de gravar: {estabilizacao, sessenta, espelhar}. Chamar antes de abrirCamera. */
    @JavascriptInterface public void configurarCamera(String json) { tela.gravador.configurar(json); }

    /** O que a câmera aberta oferece (a da live, se estiver no ar). */
    @JavascriptInterface
    public String opcoesCamera() {
        FutureTask<String> f = new FutureTask<>(() -> tela.aoVivo.ativo() ? tela.aoVivo.opcoes() : tela.gravador.opcoes());
        tela.runOnUiThread(f);
        try { return f.get(3, TimeUnit.SECONDS); } catch (Exception e) { return "{}"; }
    }

    /** lanterna (desligada|ligada|auto), forca, zoom, exposicao (EV), foco (auto|centro|rosto|travar), brancos, estabilizacao (live). */
    @JavascriptInterface
    public void ajustarCamera(String nome, String valor) {
        if (tela.aoVivo.ativo()) tela.aoVivo.ajustar(nome, valor); else tela.gravador.ajustar(nome, valor);
    }

    /** Tela branca no brilho máximo, para iluminar o rosto na câmera da frente. */
    @JavascriptInterface public void luzDaTela(boolean ligada) { tela.luzDaTela(ligada); }

    @JavascriptInterface
    public String gravar() {
        FutureTask<String> f = new FutureTask<>(tela.gravador::gravar);
        tela.runOnUiThread(f);
        try { return f.get(5, TimeUnit.SECONDS); } catch (Exception e) { return "Não consegui começar a gravar: o celular demorou mais de 5 segundos para responder. Feche os outros apps que usam o microfone ou a câmera e tente de novo."; }
    }

    @JavascriptInterface public void pausarGravacao() { tela.runOnUiThread(tela.gravador::pausar); }

    @JavascriptInterface public void continuarGravacao() { tela.runOnUiThread(tela.gravador::continuar); }

    @JavascriptInterface public void pararGravacao() { tela.runOnUiThread(tela.gravador::parar); }

    @JavascriptInterface public long tempoGravado() { return tela.gravador.tempo(); }

    // ---------- Webcam do computador ----------

    /** Liga o servidor da webcam (a câmera abre pela página, com configurarCamera {webcam:true}). Respostas: window.webcamEstado, webcamMedida, webcamErro. */
    @JavascriptInterface public void webcamLigar() { tela.webcam.ligar(); tela.manterTela(true); }

    @JavascriptInterface public void webcamDesligar() { tela.webcam.desligar(); tela.manterTela(false); tela.escurecer(false); }

    /** qualidade do JPEG (40 a 95) e preencher (corta as bordas para encher o quadro do computador). */
    @JavascriptInterface public void webcamOpcoes(int qualidade, boolean preencher) {
        tela.webcam.qualidade = Math.max(40, Math.min(95, qualidade));
        tela.webcam.preencher = preencher;
    }

    @JavascriptInterface public String webcamEnderecos() { return Webcam.enderecos().toString(); }

    @JavascriptInterface public void escurecerTela(boolean sim) { tela.escurecer(sim); }

    // ---------- Live ----------

    /** pedido: {destinos:[{nome,url}], emPe, qualidade, frente, copia, filtro}. Fecha a câmera de gravar antes. */
    @JavascriptInterface
    public void comecarLive(String pedido) {
        tela.gravador.fechar();
        tela.runOnUiThread(() -> {
            ServicoLive.ligar(tela);
            tela.manterTela(true);
            // dá tempo da outra câmera soltar
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> tela.aoVivo.comecar(pedido), 900);
        });
    }

    @JavascriptInterface
    public void pararLive() {
        tela.aoVivo.parar();
        tela.comentarios.parar();
        tela.voz.calar();
        tela.runOnUiThread(() -> { ServicoLive.desligar(tela); tela.manterTela(false); });
    }

    @JavascriptInterface public String estadoLive() { return tela.aoVivo.estado(); }

    @JavascriptInterface public boolean liveAtiva() { return tela.aoVivo.ativo(); }

    @JavascriptInterface public void microfoneMudo(boolean mudo) { tela.aoVivo.mudo(mudo); }

    @JavascriptInterface public void trocarCameraLive() { tela.aoVivo.trocarCamera(); }

    @JavascriptInterface
    public boolean lanternaLive() {
        FutureTask<Boolean> f = new FutureTask<>(tela.aoVivo::lanterna);
        tela.runOnUiThread(f);
        try { return f.get(3, TimeUnit.SECONDS); } catch (Exception e) { return false; }
    }

    @JavascriptInterface public void filtroLive(String nome) { tela.aoVivo.filtro(nome); }

    /** Começa a ler os comentários. youtube: canal (@nome) ou link da live. */
    @JavascriptInterface
    public void lerComentarios(String canalTwitch, String youtube, String chaveYoutube) { tela.comentarios.comecar(canalTwitch, youtube, chaveYoutube); }

    @JavascriptInterface public void pararComentarios() { tela.comentarios.parar(); }

    @JavascriptInterface public void falar(String texto, double velocidade) { tela.voz.falar(texto, velocidade); }

    @JavascriptInterface public void calar() { tela.voz.calar(); }

    // ---------- Tocador ----------

    @JavascriptInterface public void abrirTocador(String uri, double ini, double fim, double volume) { tela.tocador.abrir(uri, (long) ini, (long) fim, (float) volume); }

    @JavascriptInterface public void tocar() { tela.tocador.tocar(); }

    @JavascriptInterface public void pausar() { tela.tocador.pausar(); }

    @JavascriptInterface public void irPara(double ms) { tela.tocador.irPara((long) ms); }

    @JavascriptInterface public void volumeTocador(double v) { tela.tocador.volume((float) v); }

    @JavascriptInterface public void velocidadeTocador(double v) { tela.tocador.velocidade((float) v); }

    @JavascriptInterface public void trecho(double a, double b) { tela.tocador.trecho((long) a, (long) b); }

    @JavascriptInterface public double posicao() { return tela.tocador.posicao; }

    @JavascriptInterface public boolean tocando() { return tela.tocador.tocando; }

    @JavascriptInterface public void fecharTocador() { tela.tocador.fechar(); }

    // ---------- Descrever ----------

    @JavascriptInterface
    public void descreverMomento(String id, String uri, double ms, String modo, String chave, String modelo) {
        Descritor.momento(tela, id, uri, (long) ms, modo, chave, modelo);
    }

    @JavascriptInterface
    public void descreverClipe(String id, String uri, double ini, double fim, String modo, String chave, String modelo) {
        Descritor.clipe(tela, id, uri, (long) ini, (long) fim, modo, chave, modelo);
    }

    @JavascriptInterface
    public void descreverCamera(String id, String modo, String chave, String modelo) { Descritor.camera(tela, id, modo, chave, modelo); }

    @JavascriptInterface
    public void descreverImagem(String id, String caminho, String modo, String chave, String modelo) { Descritor.imagem(tela, id, caminho, modo, chave, modelo); }

    /** Seletor de fotos com descrição: lista a galeria (window.galeriaListada), descreve um lote (window.descricaoLote) e dá a miniatura (data URL). */
    @JavascriptInterface
    public void listarGaleria(int limite) { tela.listarGaleria(Math.max(1, Math.min(limite, 2000))); }

    @JavascriptInterface
    public void descreverLote(String id, String urisJson, String modo, String chave, String modelo) { Descritor.lote(tela, id, urisJson, modo, chave, modelo); }

    @JavascriptInterface
    public String miniaturaGaleria(String uri, int lado) { return Galeria.miniaturaUrl(tela, uri, Math.max(64, Math.min(lado, 640))); }

    // ---------- Fundos: bibliotecas e imagem gerada ----------

    /** fonte: "pixabay" ou "pexels"; tipo: "foto" ou "video". Resposta: window.fundosEncontrados(id, json, erro). */
    @JavascriptInterface
    public void buscarFundos(String id, String fonte, String tipo, String termo, String chaveBiblioteca, String chaveGemini, String modelo, boolean descrever) {
        Biblioteca.buscar(tela, id, fonte, tipo, termo, chaveBiblioteca, chaveGemini, modelo, descrever);
    }

    /** Resposta: window.fundoBaixado(id, caminho, erro). */
    @JavascriptInterface public void baixarFundo(String id, String url, String tipo) { Biblioteca.baixar(tela, id, url, tipo); }

    @JavascriptInterface
    public void gerarFundo(String id, String pedido, String proporcao, String chave, String modelo) { Biblioteca.gerar(tela, id, pedido, proporcao, chave, modelo); }

    // ---------- Exportar e compartilhar ----------

    @JavascriptInterface public void exportar(String json) { tela.exportador.exportar(json); }

    @JavascriptInterface public void cancelarExportacao() { tela.exportador.cancelar(); }

    @JavascriptInterface
    public void compartilhar(String uri) {
        tela.runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_SEND).setType("video/mp4")
                    .putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { tela.startActivity(Intent.createChooser(i, "Mandar o vídeo")); } catch (Exception e) { /* nada */ }
        });
    }

    /** Manda um texto (um link, por exemplo) por qualquer app: WhatsApp, e-mail, para si mesma. */
    @JavascriptInterface
    public void mandarTexto(String texto) {
        tela.runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto);
            try { tela.startActivity(Intent.createChooser(i, "Mandar o link")); } catch (Exception e) { /* nada */ }
        });
    }

    /** Apaga um arquivo gravado pelo próprio app (nunca da galeria). */
    @JavascriptInterface
    public boolean apagarGravacao(String caminho) {
        File f = new File(caminho);
        File pasta = tela.getExternalFilesDir(null);
        if (pasta == null || !f.getAbsolutePath().startsWith(pasta.getAbsolutePath())) return false;
        return f.delete();
    }

    // ---------- Fotos ----------

    @JavascriptInterface public void tirarFoto() { tela.runOnUiThread(tela.gravador::tirarFoto); }

    @JavascriptInterface public void fotoParaClipe(String id, String caminho, String edicao) { Foto.paraClipe(tela, id, caminho, edicao); }

    @JavascriptInterface public void fotoPrevia(String id, String caminho, String edicao) { Foto.previa(tela, id, caminho, edicao); }

    @JavascriptInterface public void salvarFoto(String id, String caminho, String edicao, String nome) { Foto.salvar(tela, id, caminho, edicao, nome); }

    @JavascriptInterface
    public void descreverFoto(String id, String caminho, String edicao, String modo, String chave, String modelo) { Descritor.foto(tela, id, caminho, edicao, modo, chave, modelo); }

    @JavascriptInterface
    public void compartilharFoto(String uri) {
        tela.runOnUiThread(() -> {
            Uri u = Uri.parse(uri);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { tela.startActivity(Intent.createChooser(i, "Mandar a foto")); } catch (Exception e) { /* nada */ }
        });
    }

    // ---------- Clipe criado por IA ----------

    /** Resposta: window.videoIA(id, json, erro); andamento em window.videoIAProgresso(id, texto). */
    @JavascriptInterface public void criarVideoIA(String id, String pedido, String chave) { VideoIA.criar(tela, id, pedido, chave); }

    @JavascriptInterface public void cancelarVideoIA() { VideoIA.cancelar(); }

    @JavascriptInterface public void escolherFoto() { tela.escolher("foto"); }

    // ---------- Montagem rápida ----------

    /** Várias fotos e vídeos de uma vez. Resposta: window.arquivosEscolhidos('montagem', json). */
    @JavascriptInterface public void escolherMontagem() { tela.escolher("montagem"); }

    /** Batidas da música. Resposta: window.batidas(id, json, erro). */
    @JavascriptInterface public void batidas(String id, String uri) { Batidas.analisar(tela, id, uri); }

    /** Revisão do vídeo pronto (tela preta, trechos mudos, som estourado). Resposta: window.revisao(id, json, erro); andamento em window.revisaoProgresso(id, texto). */
    @JavascriptInterface public void revisarVideo(String id, String uri) { Revisao.revisar(tela, id, uri); }

    /** Fotos da galeria em fotos de clipe. Resposta: window.fotosPreparadas(id, json, erro). */
    @JavascriptInterface public void prepararFotos(String id, String lista) { Foto.prepararVarias(tela, id, lista); }

    // ---------- Áudio: voz gravada, ouvir com a posição exata, som tirado de vídeo ----------

    @JavascriptInterface public String gravarVoz() {
        tela.manterTela(true);
        String r = tela.audio.gravar();
        if (!r.isEmpty()) tela.manterTela(false);
        return r;
    }
    @JavascriptInterface public boolean pausarVoz() { return tela.audio.pausar(); }
    @JavascriptInterface public boolean continuarVoz() { return tela.audio.continuar(); }
    @JavascriptInterface public long tempoVoz() { return tela.audio.tempoGravado(); }
    /** guardar: false joga fora. Resposta (guardar): window.vozGravada(json). */
    @JavascriptInterface public void pararVoz(boolean guardar) { tela.manterTela(false); tela.audio.parar(guardar); }

    @JavascriptInterface public String tocarAudio(String uri, long desdeMs, float volume) {
        FutureTask<String> f = new FutureTask<>(() -> tela.audio.tocar(uri, desdeMs, volume));
        tela.runOnUiThread(f);
        try { return f.get(8, TimeUnit.SECONDS); } catch (Exception e) { return "Não consegui tocar: o celular demorou mais de 8 segundos para abrir o áudio. Tente de novo; se repetir, escolha o áudio outra vez."; }
    }
    @JavascriptInterface public long posicaoAudio() { return tela.audio.posicao(); }
    @JavascriptInterface public boolean tocandoAudio() { return tela.audio.tocando(); }
    @JavascriptInterface public void pausarAudio() { tela.runOnUiThread(tela.audio::pausarTocar); }
    @JavascriptInterface public void continuarAudio() { tela.runOnUiThread(tela.audio::continuarTocar); }
    @JavascriptInterface public void pularAudio(long ms) { tela.runOnUiThread(() -> tela.audio.pularPara(ms)); }
    @JavascriptInterface public void pararAudio() { tela.runOnUiThread(tela.audio::pararDeTocar); }

    /** O som de um vídeo vira arquivo de áudio. Resposta: window.audioExtraido(id, json, erro). */
    @JavascriptInterface public void extrairAudio(String id, String uri, String nome) { tela.audio.extrair(id, uri, nome); }

    /** Estúdio de áudio: trata um áudio (cortar, limpar, normalizar, ganho, fades) e guarda.
     *  Progresso: window.estudioAudio(id, pct). Resposta: window.audioProcessado(id, json, erro). */
    @JavascriptInterface public void processarAudio(final String id, String uri, String nome, String opcoes) {
        tela.estudio.processar(uri, nome, opcoes, new EstudioAudio.Retorno() {
            @Override public void progresso(int pct) {
                tela.js("window.estudioAudio && window.estudioAudio(" + org.json.JSONObject.quote(id) + "," + pct + ")");
            }
            @Override public void pronto(String json, String erro) {
                tela.js("window.audioProcessado && window.audioProcessado(" + org.json.JSONObject.quote(id) + ","
                        + org.json.JSONObject.quote(json == null ? "" : json) + ","
                        + org.json.JSONObject.quote(erro == null ? "" : erro) + ")");
            }
        });
    }

    /** Áudio do celular (um só). Resposta: window.arquivosEscolhidos('audio', json). */
    @JavascriptInterface public void escolherAudio() { tela.escolher("audio"); }

    /** Abre o protótipo nativo do cursor (3.4), pra comparar com o teste em HTML. */
    @JavascriptInterface public void abrirCursorNativo() { tela.startActivity(new android.content.Intent(tela, TelaCursorNativo.class)); }

    /** Abre o cursor de precisão no clipe aberto (json: uri, ini, fim, volume, vel, clipe, total, marcaA, marcaB, pos). */
    @JavascriptInterface public void abrirCursorClipe(String json) { tela.startActivity(new android.content.Intent(tela, TelaCursorNativo.class).putExtra("clipe", json)); }

    /** 4.0: cursor num áudio inteiro do projeto (json: uri, ini 0, fim = duração, nome, trecho, marcaA, marcaB, pos). Ações: window.cursorFonteAcao. */
    @JavascriptInterface public void abrirCursorFonte(String json) { tela.startActivity(new android.content.Intent(tela, TelaCursorNativo.class).putExtra("fonte", json)); }

    /** 4.0: busca não oficial no YouTube. filtro: tudo, musicas, videos. Resposta: window.youtubeResultados(id, json, erro). */
    @JavascriptInterface public void youtubeBuscar(String id, String texto, String filtro) { BuscaYoutube.buscar(tela, id, texto, filtro); }
    /** Mais resultados da última busca, pela mesma resposta. */
    @JavascriptInterface public void youtubeMais(String id) { BuscaYoutube.mais(tela, id); }
    /** Título, canal, duração e endereços de áudio e vídeo. Resposta: window.youtubeDetalhes(id, json, erro). */
    @JavascriptInterface public void youtubeDetalhes(String id, String url) { BuscaYoutube.detalhes(tela, id, url); }
    /** Fase 3: baixa para o aparelho. tipo "audio" ou "video"; altura máxima (720); soWifi recusa nos dados móveis.
     *  Andamento: window.youtubeBaixando(id, pct, texto). Fim: window.youtubeBaixou(id, json, erro) — erro "cancelado" se cancelou. */
    @JavascriptInterface public void youtubeBaixar(String id, String url, String tipo, int altura, boolean soWifi) { BaixarYoutube.baixar(tela, id, url, tipo, altura, soWifi); }
    @JavascriptInterface public void youtubeCancelar(String id) { BaixarYoutube.cancelar(id); }

    /** 4.0: cursor do projeto inteiro (json: nome, pos, cenas [id, uri, nome, ini, fim, vel, volume, foto, temAudio], marcadores [nome, pos]). */
    @JavascriptInterface public void rodaAtualizar(String json) { tela.runOnUiThread(() -> { if (tela.roda != null) tela.roda.atualizar(json); }); }
    /** Prévia e linha do tempo do projeto para o TalkBack (PecasVisuais): {previa, linha} ou vazio. */
    @JavascriptInterface public void pecasAtualizar(String json) { tela.runOnUiThread(() -> { if (tela.pecas != null) tela.pecas.atualizar(json); }); }
    /** Leva o foco do leitor de tela para uma das peças: "titulo" ou "linha" (modo enxuto). */
    @JavascriptInterface public void pecasFocar(String qual) { tela.runOnUiThread(() -> { if (tela.pecas != null) tela.pecas.focar(qual); }); }
    @JavascriptInterface public void rodaVolume(boolean sim) { tela.volumeDaRoda = sim; }

    @JavascriptInterface public void abrirCursorProjeto(String json) { tela.startActivity(new android.content.Intent(tela, TelaCursorProjeto.class).putExtra("projeto", json)); }

    /** A página aplicou a ação do cursor do projeto: linha do tempo como ficou (ou {fechar:true}) e o que ela falaria. */
    @JavascriptInterface public void cursorProjetoAtualizar(String json, String fala) {
        tela.runOnUiThread(() -> { TelaCursorProjeto t = TelaCursorProjeto.atual; if (t != null) t.receber(json, fala); });
    }

    /** A página aplicou a ação do cursor: devolve o clipe como ficou (json, ou "{fechar:true}") e o que ela falaria. */
    @JavascriptInterface public void cursorAtualizar(String json, String fala) {
        tela.runOnUiThread(() -> { TelaCursorNativo t = TelaCursorNativo.atual; if (t != null) t.receber(json, fala); });
    }

    /** Várias fotos, na ordem escolhida. Resposta: window.arquivosEscolhidos('slides', json). */
    @JavascriptInterface public void escolherSlides() { tela.escolher("slides"); }

    /** Um vídeo para tirar o som. Resposta: window.arquivosEscolhidos('somDoVideo', json). */
    @JavascriptInterface public void escolherVideoParaSom() { tela.escolher("somDoVideo"); }

    /** Manda o áudio (a cópia em Música, content://) por outro app. */
    @JavascriptInterface public void mandarAudio(String caminho) {
        tela.runOnUiThread(() -> {
            try {
                Uri u = Uri.parse(caminho); // a cópia em Música (content://)
                Intent i = new Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                tela.startActivity(Intent.createChooser(i, "Mandar o áudio"));
            } catch (Exception e) { tela.js("window.anunciarDoAndroid && window.anunciarDoAndroid(" + org.json.JSONObject.quote("Não consegui mandar: " + e.getMessage()) + ")"); }
        });
    }

    /** Plano da montagem pela IA. Resposta: window.montagemPlano(id, json, erro). */
    @JavascriptInterface
    public void planejarMontagem(String id, String pedido, String chave, String modelo) { Montador.planejar(tela, id, pedido, chave, modelo); }

    // ---------- Imagem na tela (para quem enxerga) ----------

    /** Onde fica o quadro de imagem, em pixels da tela, e qual imagem mostrar: camera, video, projeto, live ou vazio. */
    @JavascriptInterface
    public void palco(String qual, double x, double y, double w, double h) {
        tela.runOnUiThread(() -> {
            tela.palco.mostrar(qual, (int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h));
            if ("live".equals(qual)) tela.aoVivo.mostrarImagem(true);
            else tela.aoVivo.mostrarImagem(false);
        });
    }

    /** Cor do fundo atrás da página (igual ao tema), em #rrggbb. */
    @JavascriptInterface
    public void corDeFundo(String cor) {
        tela.runOnUiThread(() -> { try { tela.palco.corDeFundo(android.graphics.Color.parseColor(cor)); } catch (Exception e) { /* cor ruim */ } });
    }

    @JavascriptInterface public boolean leitorDeTela() { return tela.leitorDeTela(); }
    @JavascriptInterface public void barrasClaras(boolean fundoClaro) { tela.barrasClaras(fundoClaro); }
    @JavascriptInterface public void telaEconomica(boolean sim) { tela.telaEconomica(sim); }

    /** Imagem da câmera na tela ligada ou não (religa a câmera se estiver aberta e sem gravar). */
    @JavascriptInterface public void imagemCamera(boolean sim) { tela.runOnUiThread(() -> tela.gravador.imagem(sim)); }

    /** Toque no quadro da câmera: foca ali. x e y de 0 a 1. */
    @JavascriptInterface
    public void focarEm(double x, double y) {
        tela.runOnUiThread(() -> { if (tela.aoVivo.ativo()) tela.aoVivo.focarEm((float) x, (float) y); else tela.gravador.focarEm((float) x, (float) y); });
    }

    /** Zoom da câmera aberta agora (para o gesto de pinça). */
    @JavascriptInterface
    public double zoomAgora() {
        FutureTask<Float> f = new FutureTask<>(() -> tela.aoVivo.ativo() ? tela.aoVivo.zoomAgora() : tela.gravador.zoomAgora());
        tela.runOnUiThread(f);
        try { return f.get(2, TimeUnit.SECONDS); } catch (Exception e) { return 1; }
    }

    /** Efeitos do clipe na imagem do tocador (o mesmo pedido da exportação, com um clipe só), ou vazio. */
    @JavascriptInterface public void efeitosPrevia(String pedido) { tela.tocador.efeitos(pedido); }

    @JavascriptInterface public void tocarProjeto(String pedido) { tela.tocador.tocarProjeto(pedido); }

    /** Pula para um ponto do projeto que está tocando. */
    @JavascriptInterface public void projetoIrPara(double ms) { tela.tocador.projetoIrPara((long) ms); }
    /** Prévia parada: a cena no ponto da agulha e, se pedido, um pedacinho de tudo que soa ali. */
    @JavascriptInterface public void cenaPrevia(String json) { tela.tocador.cenaPrevia(json); }
    @JavascriptInterface public void pausarProjeto(boolean pausa) { tela.tocador.pausarProjeto(pausa); }

    @JavascriptInterface public void pararProjeto() { tela.runOnUiThread(tela.tocador::pararProjeto); }

    /** Fotos pequenas ao longo do clipe. Resposta: window.miniaturas(id, [dataURL...]). */
    @JavascriptInterface
    public void miniaturas(String id, String uri, double ini, double fim, int n) { Miniaturas.pedir(tela, id, uri, (long) ini, (long) fim, n); }

    // ---------- Utilidades ----------

    /** Padrão em milissegundos: "0,200,100,200" (espera, vibra, espera, vibra…). */
    @JavascriptInterface
    @SuppressWarnings("deprecation")
    public void vibrar(String padrao) {
        try {
            String[] p = padrao.split(",");
            long[] t = new long[p.length];
            for (int i = 0; i < p.length; i++) t[i] = Long.parseLong(p[i].trim());
            Vibrator v = (Vibrator) tela.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(t, -1));
            else v.vibrate(t, -1);
        } catch (Exception e) { /* sem vibração */ }
    }

    @JavascriptInterface public void manterTela(boolean ligada) { tela.manterTela(ligada); }

    @JavascriptInterface public boolean temFone() { return tela.temFone(); }

    /** Códigos de tecla (separados por vírgula) que o controle Bluetooth usa e a página quer receber agora. */
    @JavascriptInterface public void capturarControle(String lista) { tela.capturarControle(lista == null ? "" : lista); }

    /** O próximo botão apertado é avisado em window.botaoAprendido(codigo, nome). */
    @JavascriptInterface public void aprenderBotao(boolean sim) { tela.aprenderBotao(sim); }

    /** Aparelho, memória e decodificadores, para o relatório de diagnóstico (4.3). */
    @JavascriptInterface public String relatorioAparelho() { try { return Diagnostico.aparelho(tela); } catch (Throwable e) { return "Aparelho: não consegui ler (" + e.getClass().getSimpleName() + ")\n"; } }

    /** Uma linha sobre um arquivo do projeto: abre ou não, tamanho, duração, formato. */
    @JavascriptInterface public String sondarArquivo(String uri) { return Diagnostico.arquivo(tela, uri); }

    /** Coloca um texto na área de transferência (o link do vídeo, por exemplo). */
    @JavascriptInterface public void copiar(String texto) {
        tela.runOnUiThread(() -> {
            ClipboardManager cm = (ClipboardManager) tela.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Linear Video", texto == null ? "" : texto));
        });
    }

    @JavascriptInterface
    public String colar() {
        FutureTask<String> ler = new FutureTask<>(() -> {
            ClipboardManager cm = (ClipboardManager) tela.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) return "";
            CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(tela);
            return t == null ? "" : t.toString();
        });
        tela.runOnUiThread(ler);
        try { return ler.get(3, TimeUnit.SECONDS); } catch (Exception e) { return ""; }
    }
}

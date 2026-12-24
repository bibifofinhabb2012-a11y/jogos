package br.tarotacessivel.app;

import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** window.Android na página. */
class Ponte {
    private final MainActivity tela;

    Ponte(MainActivity tela) { this.tela = tela; }

    @JavascriptInterface public String versao() {
        try { return tela.getPackageManager().getPackageInfo(tela.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    // ---------- Atualizar o app ----------

    @JavascriptInterface public int versaoNumero() { return tela.atualizar.versaoInstalada(); }
    @JavascriptInterface public void atualizacaoVerificar() { tela.atualizar.verificar(); }
    @JavascriptInterface public void atualizacaoBaixar() { tela.atualizar.baixar(); }

    // ---------- Baralhos ----------

    @JavascriptInterface public String listarBaralhos() { return tela.baralhos.listar(); }
    @JavascriptInterface public boolean salvarBaralho(String id, String json) { return tela.baralhos.salvar(id, json); }
    @JavascriptInterface public boolean apagarBaralho(String id) { return tela.baralhos.apagar(id); }
    @JavascriptInterface public boolean apagarFoto(String id, String carta) { return tela.baralhos.apagarFoto(id, carta); }
    @JavascriptInterface public void fotografar(String id, String carta) { tela.fotografar(id, carta); }
    @JavascriptInterface public void escolherFotos(String id, String cartas) { tela.escolherFotos(id, cartas); }
    @JavascriptInterface public void ajustarFoto(String id, String carta, String ajuste) { Fotos.ajustar(tela, id, carta, ajuste); }
    @JavascriptInterface public void exportarBaralho(String id, String modo) { tela.baralhos.exportar(id, modo); }
    @JavascriptInterface public void importarBaralho() { tela.abrirBaralho(); }
    @JavascriptInterface public void pdfBaralhoEscolher() { tela.escolherPdf(); }
    @JavascriptInterface public void pdfBaralhoImportar(String baralho, String pedido) { tela.pdfBaralho.importar(baralho, pedido); }

    // ---------- Celular como baralho do computador e sincronia (versão 1.23) ----------

    @JavascriptInterface public void remotoBuscar() { tela.remoto.buscar(); }
    @JavascriptInterface public void remotoConectar(String ip, int porta, String hash, String nome) { tela.remoto.conectar(ip, porta, hash, nome); }
    @JavascriptInterface public void remotoMandar(String linha) { tela.remoto.mandar(linha); }
    @JavascriptInterface public void remotoDesligar() { tela.remoto.desligar(); }
    @JavascriptInterface public String remotoManifesto() { return tela.remoto.manifesto(); }
    @JavascriptInterface public String remotoInfo(String c) { return tela.remoto.info(c); }
    @JavascriptInterface public String remotoLer(String c, double off, int n) { return tela.remoto.ler(c, (long) off, n); }
    @JavascriptInterface public int remotoEscrever(String c, String b64, boolean primeiro, boolean ultimo, double m) { return tela.remoto.escrever(c, b64, primeiro, ultimo, (long) m); }
    @JavascriptInterface public boolean remotoApagar(String c) { return tela.remoto.apagar(c); }
    @JavascriptInterface public void remotoApagados(String json) { tela.baralhos.gravarApagados(json); }
    @JavascriptInterface public String perfilArquivos() { return tela.remoto.perfilArquivos(); }
    @JavascriptInterface public String perfilInfo(String c) { return tela.remoto.perfilInfo(c); }
    @JavascriptInterface public String perfilLer(String c, double off, int n) { return tela.remoto.perfilLer(c, (long) off, n); }
    @JavascriptInterface public int perfilEscrever(String c, String b64, boolean primeiro, boolean ultimo, double m) { return tela.remoto.perfilEscrever(c, b64, primeiro, ultimo, (long) m); }
    /** Tela sempre acesa (enquanto o celular é o baralho do computador). */
    @JavascriptInterface public void telaAcesa(boolean sim) {
        tela.runOnUiThread(() -> {
            if (sim) tela.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else tela.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    // ---------- Embaralhar ----------

    @JavascriptInterface public boolean temAcelerometro() { return tela.sacudir.existe(); }
    @JavascriptInterface public void sacudirLigar(int sensibilidade) { tela.runOnUiThread(() -> tela.sacudir.ligar(sensibilidade, "embaralhar")); }
    /** modo: "embaralhar" (balançar de lado, parar, duas batidinhas nas costas) ou "mesa" (virar de tela para baixo e voltar). */
    @JavascriptInterface public void sacudirModo(int sensibilidade, String modo) { tela.runOnUiThread(() -> tela.sacudir.ligar(sensibilidade, modo)); }
    @JavascriptInterface public boolean temGiroscopio() { return tela.sacudir.existeGiro(); }
    /** Versão 1.14: {modo, embaralhar, cortar, tirar, sEmbaralhar, sCortar, sTirar} (gestos à escolha, sensibilidade 5 a 100). */
    @JavascriptInterface public void sacudirConfig(String json) { tela.runOnUiThread(() -> tela.sacudir.configurar(json)); }
    /** Força da vibração, 5 a 100. */
    @JavascriptInterface public void vibracaoIntensidade(int pct) { tela.sacudir.intensidade(pct); }
    /** Chamada com o consulente: enquanto durar, o som e a câmera seguem com o app escondido. */
    @JavascriptInterface public void chamadaAtiva(boolean sim) { tela.chamada(sim); }
    /** Na mesa, com a opção ligada: as teclas de volume vão para a página (window.teclaVolume). */
    @JavascriptInterface public void teclasVolume(boolean sim) { tela.teclasVolume = sim; }
    /** Roda de ações: o botão Ações é nativo (menu de ações do TalkBack); a página manda a lista do momento. */
    @JavascriptInterface public boolean rodaNativa() { return true; }
    @JavascriptInterface public void rodaAtualizar(String json) { tela.runOnUiThread(() -> { if (tela.roda != null) tela.roda.atualizar(json); }); }
    /** TalkBack ligado: a página mostra todas as explicações; desligado, guarda atrás de um botão "?". */
    @JavascriptInterface public boolean leitorDeTela() { return tela.leitorLigado(); }
    /** Economia de bateria: tela a 60 quadros por segundo. */
    @JavascriptInterface public void telaEconomica(boolean sim) { tela.telaEconomica(sim); }
    @JavascriptInterface public void barras(String cor) { tela.barras(cor); }
    /** Cópia de segurança: modo "guardar" (pasta Download) ou "mandar". */
    @JavascriptInterface public void copiaFazer(String ajustes, String modo) { tela.copia.fazer(ajustes, modo); }
    @JavascriptInterface public void copiaEscolher() { tela.escolherCopia(); }
    @JavascriptInterface public String copiaAjustes() { return tela.copia.ajustes(); }

    // diário: bloqueio (Cofre) e cópia só do diário (Copia)
    @JavascriptInterface public String cofreEstado(String perfil) { return tela.cofre.estado(perfil); }
    @JavascriptInterface public boolean cofreDefinir(String perfil, String senha, String modo) { return tela.cofre.definir(perfil, senha, modo); }
    @JavascriptInterface public boolean cofreModo(String perfil, String modo) { return tela.cofre.mudarModo(perfil, modo); }
    @JavascriptInterface public String cofreVerificar(String perfil, String senha) { return tela.cofre.verificar(perfil, senha); }
    @JavascriptInterface public void cofreLimpar(String perfil) { tela.cofre.limpar(perfil); }
    @JavascriptInterface public void autenticar() { tela.cofre.autenticar(); }
    @JavascriptInterface public void diarioFazer(String json, String modo) { tela.copia.diarioFazer(json, modo); }
    @JavascriptInterface public void diarioEscolher() { tela.escolherDiario(); }
    @JavascriptInterface public String diarioConteudo() { return tela.copia.diarioConteudo(); }
    /** Mercado Pago (cobrança automática): resposta em window.mpResposta(pedido, status, texto). */
    @JavascriptInterface public void mercadoPago(String pedido, String metodo, String caminho, String corpo, String token) { MercadoPago.pedir(tela, pedido, metodo, caminho, corpo, token); }
    /** Abre um endereço https no navegador (link de pagamento, painel do Mercado Pago). */
    @JavascriptInterface public void abrirNavegador(String url) {
        if (url == null || !url.startsWith("https://")) return;
        tela.runOnUiThread(() -> { try { tela.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))); } catch (Exception e) { } });
    }

    // ---------- Perfis de oraculista (artes e som de abertura) ----------

    @JavascriptInterface public void escolherArte(String perfil, String nome) { tela.perfis.escolherImagem(perfil, nome); }
    @JavascriptInterface public void escolherSom(String perfil) { tela.perfis.escolherSom(perfil); }
    @JavascriptInterface public void gravarSom(String perfil) { tela.perfis.gravarComecar(perfil); }
    @JavascriptInterface public void escolherSomDe(String perfil, String nome) { tela.perfis.escolherSomDe(perfil, nome); }
    @JavascriptInterface public void gravarSomDe(String perfil, String nome) { tela.perfis.gravarComecarDe(perfil, nome); }
    @JavascriptInterface public void pararGravacao() { tela.runOnUiThread(() -> tela.perfis.gravarParar()); }
    @JavascriptInterface public void apagarArquivoPerfil(String perfil, String nome) { tela.perfis.apagarArquivo(perfil, nome); }
    @JavascriptInterface public void apagarPerfil(String id) { tela.perfis.apagarPerfil(id); }
    @JavascriptInterface public void copiarPerfil(String de, String para) { tela.perfis.copiarPerfil(de, para); }
    @JavascriptInterface public void exportarPerfil(String id, String json, String nome, String modo) { tela.perfis.exportar(id, json, nome, modo); }
    @JavascriptInterface public void importarPerfil() { tela.abrirBaralho(); }
    /** Recarrega a página (trocar de perfil). */
    @JavascriptInterface public void recarregar() { tela.runOnUiThread(() -> { tela.paginaPronta = false; tela.web.reload(); }); }
    @JavascriptInterface public void sacudirDesligar() { tela.runOnUiThread(() -> tela.sacudir.desligar()); }
    // ---- experimento: áudio da leitura com uma voz do Kendra (Voz.java)
    @JavascriptInterface public void vozPreparar() { tela.runOnUiThread(() -> tela.voz.preparar()); }
    @JavascriptInterface public void vozGerar(String pedacos, String voz, String nome) { tela.voz.gerar(pedacos, voz, nome); }
    @JavascriptInterface public void vozCancelar() { tela.runOnUiThread(() -> tela.voz.cancelar()); }
    @JavascriptInterface public void vozOuvir() { tela.runOnUiThread(() -> tela.voz.ouvir()); }
    @JavascriptInterface public void vozParar() { tela.runOnUiThread(() -> tela.voz.parar()); }
    @JavascriptInterface public void vozMandar(boolean comPdf) { tela.voz.mandar(comPdf ? pdf : null); }
    @JavascriptInterface public void vibrar(int ms) { tela.sacudir.vibrar(ms); }
    /** Efeito pronto do motor de vibração; false quando o aparelho não tem (a página usa o ritmo). */
    @JavascriptInterface public boolean vibrarEfeito(String nome, int n, int espaco) { return tela.sacudir.vibrarEfeito(nome, n, espaco); }
    /** Ritmo de vibração: "pausa,toque,pausa,toque" em milissegundos. */
    @JavascriptInterface public void vibrarRitmo(String ritmo) {
        try {
            String[] p = ritmo.split(",");
            long[] t = new long[Math.min(p.length, 40)];
            for (int i = 0; i < t.length; i++) t[i] = Math.max(0, Math.min(2000, Long.parseLong(p[i].trim())));
            tela.sacudir.vibrarRitmo(t);
        } catch (Exception e) { }
    }

    // ---------- Fotografar sem ajuda ----------

    @JavascriptInterface public void soloAbrir() { tela.comCamera(() -> tela.sozinha.abrir(false)); }
    /** modo "visivel": a câmera aparece na tela e a foto é tirada no botão. */
    @JavascriptInterface public void soloAbrirModo(String modo) { tela.comCamera(() -> tela.sozinha.abrir("visivel".equals(modo))); }
    @JavascriptInterface public void soloFoco(float x, float y) { tela.sozinha.foco(x, y); }
    @JavascriptInterface public void soloVisor(float topo, float altura) { tela.posicionarPrevia(topo, altura); }
    @JavascriptInterface public void soloFechar() { tela.sozinha.fechar(); }
    @JavascriptInterface public void soloContinuar() { tela.sozinha.continuar(); }
    @JavascriptInterface public void soloTirar() { tela.sozinha.tirarAgora(); }
    @JavascriptInterface public boolean soloLanterna(boolean ligar) { return tela.sozinha.lanterna(ligar); }
    @JavascriptInterface public void lerCarta(String chave, String modelo, String nomes) { Gemini.lerCarta(tela, chave, modelo, nomes); }
    @JavascriptInterface public void conferirFoto(String baralho, String carta, String chave, String modelo) { Gemini.conferirFoto(tela, baralho, carta, chave, modelo); }
    /** Montagem do baralho: a foto editada na página (JPEG em base64) vira a foto pronta da carta; a original fica. */
    @JavascriptInterface public void guardarEditada(String baralho, String carta, String base64) { Fotos.guardarEditada(tela, baralho, carta, base64); }
    @JavascriptInterface public void soloEndireitar(boolean sim) { Sozinha.endireitar = sim; }
    @JavascriptInterface public void guardarSolo(String baralho, String carta, int giro) { Fotos.guardarSolo(tela, baralho, carta, giro); }

    /** Texto copiado (para colar a chave do Gemini sem digitar). */
    @JavascriptInterface public String colar() {
        final String[] r = {""};
        final java.util.concurrent.CountDownLatch pronto = new java.util.concurrent.CountDownLatch(1);
        tela.runOnUiThread(() -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) tela.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(tela);
                    if (t != null) r[0] = t.toString();
                }
            } catch (Exception e) { /* nada */ }
            pronto.countDown();
        });
        try { pronto.await(2, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* nada */ }
        return r[0];
    }

    /** Copia um texto (o link da mesa). */
    @JavascriptInterface public boolean copiarTexto(String texto) {
        final boolean[] ok = {false};
        final java.util.concurrent.CountDownLatch pronto = new java.util.concurrent.CountDownLatch(1);
        tela.runOnUiThread(() -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) tela.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                if (cm != null) { cm.setPrimaryClip(android.content.ClipData.newPlainText("Link da mesa", texto)); ok[0] = true; }
            } catch (Exception e) { /* nada */ }
            pronto.countDown();
        });
        try { pronto.await(2, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* nada */ }
        return ok[0];
    }

    /** Abre o compartilhar do Android com um texto (o link da mesa para o consulente). */
    @JavascriptInterface public void mandarTexto(String texto) {
        tela.runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, texto);
            try { tela.startActivity(Intent.createChooser(i, "Mandar")); }
            catch (Exception e) { tela.js("window.falar && window.falar('Nenhum app para mandar o link.', true)"); }
        });
    }

    // ---------- Imagem da tiragem ----------

    private File gravarImagem(String base64, String nome) throws Exception {
        String dados = base64.contains(",") ? base64.substring(base64.indexOf(',') + 1) : base64;
        byte[] bytes = Base64.decode(dados, Base64.DEFAULT);
        File pasta = new File(tela.getCacheDir(), "compartilhar");
        if (!pasta.exists()) pasta.mkdirs();
        File[] velhos = pasta.listFiles();
        if (velhos != null) for (File v : velhos) if (v.getName().endsWith(".jpg")) v.delete();
        File f = new File(pasta, nome);
        try (OutputStream out = new FileOutputStream(f)) { out.write(bytes); }
        return f;
    }

    static String nomeDeArquivo(String nome) {
        String n = nome == null ? "" : nome.replaceAll("[\\\\/:*?\"<>|\\n\\r]", "").trim();
        if (n.isEmpty()) n = "Tiragem";
        if (n.length() > 80) n = n.substring(0, 80);
        return n + ".jpg";
    }

    /** Abre o "compartilhar" do Android com a imagem (e, se vier, o texto como legenda). */
    @JavascriptInterface public void mandarImagem(String base64, String texto, String nome) {
        try {
            File f = gravarImagem(base64, nomeDeArquivo(nome));
            Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (texto != null && !texto.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, texto);
            i.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
            tela.runOnUiThread(() -> {
                try { tela.startActivity(Intent.createChooser(i, "Mandar a tiragem")); }
                catch (Exception e) { tela.js("window.aviso && window.aviso('Não achei app para mandar a imagem.')"); }
            });
        } catch (Exception e) {
            tela.js("window.aviso && window.aviso(" + JSONObject.quote("Não consegui preparar a imagem: " + e.getMessage()) + ")");
        }
    }

    /** Guarda em Imagens/Ânima. Resposta: window.imagemGuardada(ok, mensagem). */
    @JavascriptInterface public void guardarImagem(String base64, String nome) {
        Baralhos.fila.execute(() -> {
            try {
                File f = gravarImagem(base64, nomeDeArquivo(nome));
                naGaleria(f, f.getName().replace(".jpg", "") + " " + System.currentTimeMillis() % 100000 + ".jpg", System.currentTimeMillis());
                tela.js("window.imagemGuardada && window.imagemGuardada(true," + JSONObject.quote("Guardei na galeria, na pasta Ânima.") + ")");
            } catch (Exception e) {
                tela.js("window.imagemGuardada && window.imagemGuardada(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    private void naGaleria(File f, String arq, long quando) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, arq);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.DATE_TAKEN, quando);
        Uri colecao;
        if (Build.VERSION.SDK_INT >= 29) {
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Ânima");
            colecao = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        } else {
            File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Ânima");
            if (!pasta.exists()) pasta.mkdirs();
            v.put(MediaStore.Images.Media.DATA, new File(pasta, arq).getAbsolutePath());
            colecao = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        }
        Uri u = tela.getContentResolver().insert(colecao, v);
        if (u == null) throw new Exception("o Android não criou o arquivo");
        try (java.io.InputStream in = new java.io.FileInputStream(f); OutputStream out = tela.getContentResolver().openOutputStream(u)) {
            if (out == null) throw new Exception("o Android não abriu o arquivo");
            byte[] buf = new byte[1 << 16];
            int k;
            while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
        }
    }

    // ---- PDF do material para o consulente: a página monta o arquivo e manda em pedaços (base64), depois pede mandar ou guardar.
    private File pdf;
    private OutputStream pdfSaida;

    @JavascriptInterface public boolean pdfComecar(String nome) {
        try {
            if (pdfSaida != null) { try { pdfSaida.close(); } catch (Exception e) { /* nada */ } }
            File pasta = new File(tela.getCacheDir(), "pdf");
            if (!pasta.exists()) pasta.mkdirs();
            File[] velhos = pasta.listFiles();
            if (velhos != null) for (File v : velhos) v.delete();
            pdf = new File(pasta, nomeDeArquivo(nome).replaceAll("\\.jpg$", ".pdf"));
            pdfSaida = new java.io.BufferedOutputStream(new FileOutputStream(pdf), 1 << 16);
            return true;
        } catch (Exception e) { pdfSaida = null; return false; }
    }

    @JavascriptInterface public boolean pdfParte(String base64) {
        try {
            if (pdfSaida == null) return false;
            pdfSaida.write(Base64.decode(base64, Base64.DEFAULT));
            return true;
        } catch (Exception e) { return false; }
    }

    /** acao: "mandar" (compartilhar) ou "guardar" (pasta Download/Ânima). Resposta: window.pdfPronto(ok, mensagem). */
    @JavascriptInterface public void pdfFim(String acao) {
        try {
            if (pdfSaida == null || pdf == null) throw new Exception("o arquivo não foi começado");
            pdfSaida.close(); pdfSaida = null;
        } catch (Exception e) {
            tela.js("window.pdfPronto && window.pdfPronto(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            return;
        }
        final File f = pdf;
        if ("manter".equals(acao)) return; // fica no cache para ir junto com o áudio
        if ("mandar".equals(acao)) {
            try {
                Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, f);
                Intent i = new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
                tela.runOnUiThread(() -> {
                    try { tela.startActivity(Intent.createChooser(i, "Mandar o PDF")); tela.js("window.pdfPronto && window.pdfPronto(true,'')"); }
                    catch (Exception e) { tela.js("window.pdfPronto && window.pdfPronto(false,'não achei app para mandar o PDF')"); }
                });
            } catch (Exception e) {
                tela.js("window.pdfPronto && window.pdfPronto(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
            return;
        }
        Baralhos.fila.execute(() -> {
            try {
                String arq = f.getName();
                OutputStream out;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, arq);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Ânima");
                    Uri u = tela.getContentResolver().insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                    if (u == null) throw new Exception("o Android não criou o arquivo");
                    out = tela.getContentResolver().openOutputStream(u);
                } else {
                    File pasta = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Ânima");
                    if (!pasta.exists()) pasta.mkdirs();
                    out = new FileOutputStream(new File(pasta, arq));
                }
                if (out == null) throw new Exception("o Android não abriu o arquivo");
                try (java.io.InputStream in = new java.io.FileInputStream(f); OutputStream o = out) {
                    byte[] buf = new byte[1 << 16];
                    int k;
                    while ((k = in.read(buf)) > 0) o.write(buf, 0, k);
                }
                tela.js("window.pdfPronto && window.pdfPronto(true," + JSONObject.quote("Guardei o PDF na pasta Download, dentro de Ânima, com o nome " + arq + ".") + ")");
            } catch (Exception e) {
                tela.js("window.pdfPronto && window.pdfPronto(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    // ---- Carrossel: a página manda as imagens uma a uma (carrosselParte) e depois pede para mandar ou guardar.
    private final java.util.List<File> carrossel = new java.util.ArrayList<>();

    @JavascriptInterface public void carrosselComecar() {
        synchronized (carrossel) {
            carrossel.clear();
            File pasta = new File(tela.getCacheDir(), "carrossel");
            File[] velhos = pasta.listFiles();
            if (velhos != null) for (File v : velhos) v.delete();
        }
    }

    @JavascriptInterface public boolean carrosselParte(String base64, String nome) {
        try {
            String dados = base64.contains(",") ? base64.substring(base64.indexOf(',') + 1) : base64;
            byte[] bytes = Base64.decode(dados, Base64.DEFAULT);
            File pasta = new File(tela.getCacheDir(), "carrossel");
            if (!pasta.exists()) pasta.mkdirs();
            synchronized (carrossel) {
                File f = new File(pasta, String.format(java.util.Locale.ROOT, "%02d ", carrossel.size() + 1) + nomeDeArquivo(nome));
                try (OutputStream out = new FileOutputStream(f)) { out.write(bytes); }
                carrossel.add(f);
            }
            return true;
        } catch (Exception e) { return false; }
    }

    /** Todas as imagens, na ordem, para o Instagram (ou outro app) montar o carrossel. */
    @JavascriptInterface public void carrosselMandar(String texto) {
        try {
            java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
            android.content.ClipData clip = null;
            synchronized (carrossel) {
                for (File f : carrossel) {
                    Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, f);
                    uris.add(u);
                    if (clip == null) clip = android.content.ClipData.newRawUri(f.getName(), u);
                    else clip.addItem(new android.content.ClipData.Item(u));
                }
            }
            if (uris.isEmpty()) throw new Exception("nenhuma imagem");
            Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (texto != null && !texto.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, texto);
            i.setClipData(clip);
            tela.runOnUiThread(() -> {
                try { tela.startActivity(Intent.createChooser(i, "Mandar o carrossel")); }
                catch (Exception e) { tela.js("window.aviso && window.aviso('Não achei app para mandar as imagens.')"); }
            });
        } catch (Exception e) {
            tela.js("window.aviso && window.aviso(" + JSONObject.quote("Não consegui preparar as imagens: " + e.getMessage()) + ")");
        }
    }

    /**
     * Guarda todas na galeria. A última é guardada primeiro e a capa por último, com um segundo entre elas:
     * assim a capa fica no topo da galeria (a mais nova) e as outras seguem na ordem do carrossel.
     */
    @JavascriptInterface public void carrosselGuardar() {
        Baralhos.fila.execute(() -> {
            try {
                java.util.List<File> lista;
                synchronized (carrossel) { lista = new java.util.ArrayList<>(carrossel); }
                if (lista.isEmpty()) throw new Exception("nenhuma imagem");
                long base = System.currentTimeMillis();
                String marca = " " + base % 100000;
                for (int k = lista.size() - 1; k >= 0; k--) {
                    File f = lista.get(k);
                    naGaleria(f, f.getName().replace(".jpg", "") + marca + ".jpg", base + (lista.size() - k) * 1000L);
                    if (k > 0) Thread.sleep(1100);
                }
                tela.js("window.imagemGuardada && window.imagemGuardada(true," + JSONObject.quote("Guardei as " + lista.size() + " imagens na galeria, na pasta Ânima. A capa é a mais nova.") + ")");
            } catch (Exception e) {
                tela.js("window.imagemGuardada && window.imagemGuardada(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }
}

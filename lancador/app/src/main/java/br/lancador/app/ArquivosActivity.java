package br.lancador.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.KeyEvent;
import android.widget.Button;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Arquivos (1.3): gerenciador de arquivos feito para o TalkBack. Cada arquivo é uma linha com nome, tipo, tamanho e data;
 * as ações (deslizar para cima ou para baixo) abrem, compartilham, copiam, recortam, renomeiam, apagam, descrevem a
 * imagem ou transcrevem o áudio com a IA. Lugares rápidos: Downloads, WhatsApp, Fotos, Documentos...
 * Conectar ao computador: o celular vira um site na rede Wi-Fi (ServidorArquivos), aberto no navegador do PC.
 */
public class ArquivosActivity extends TelaBase {
    private File raiz, atual;
    private final List<File> area = new ArrayList<>();
    private boolean recortar, ocultos, porData;
    private String focarNome;
    private Button colar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        raiz = Environment.getExternalStorageDirectory();
        String ir = getIntent().getStringExtra("pasta");
        atual = ir != null ? new File(ir) : null; // null = lugares rápidos
        porData = getSharedPreferences("ajustes", MODE_PRIVATE).getBoolean("arqPorData", false);
        montarBarra();
        h.postDelayed(this::focarTitulo, 200);
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }

    static boolean temAcessoTotal() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return true;
    }

    private boolean temAcesso() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void pedirAcesso() {
        if (Build.VERSION.SDK_INT >= 30) {
            falar("Ligue Permitir acesso para gerenciar todos os arquivos e volte.");
            try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
        } else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { desenhar(); }

    private void montarBarra() {
        barra.removeAllViews();
        botaoBarra("Voltar", this::voltar);
        colar = botaoBarra("Colar", this::colar);
        botaoBarra("Nova pasta", this::novaPasta);
        botaoBarra("Mais", this::mais);
        textoColar();
    }

    private void textoColar() {
        boolean pode = !area.isEmpty() && atual != null;
        colar.setText(area.isEmpty() ? "Colar" : (recortar ? "Mover aqui (" : "Colar aqui (") + area.size() + ")");
        colar.setEnabled(pode);
        colar.setAlpha(pode ? 1f : 0.45f);
        colar.setContentDescription(area.isEmpty() ? "Colar, nada copiado" : (recortar ? "Mover para esta pasta " : "Colar nesta pasta ") + (area.size() == 1 ? area.get(0).getName() : area.size() + " itens"));
    }

    // ---------------------------------------------------------------- Desenhar

    private String nomeDaPasta(File f) {
        if (f == null) return "Lugares";
        if (f.equals(raiz)) return "Armazenamento interno";
        return f.getName();
    }

    private void desenhar() {
        limpar();
        if (!temAcesso()) {
            fixarTitulo("Arquivos");
            texto("Para mostrar e mexer nos arquivos, o Lançador precisa do Acesso a todos os arquivos.");
            linha("Dar o acesso", null, this::pedirAcesso, null);
            return;
        }
        if (atual == null) { desenharLugares(); textoColar(); return; }
        File[] fs = atual.listFiles();
        List<File> pastas = new ArrayList<>(), arqs = new ArrayList<>();
        if (fs != null) for (File f : fs) {
            if (!ocultos && f.getName().startsWith(".")) continue;
            (f.isDirectory() ? pastas : arqs).add(f);
        }
        Collator c = Collator.getInstance(new Locale("pt", "BR"));
        c.setStrength(Collator.PRIMARY);
        pastas.sort((a, b2) -> c.compare(a.getName(), b2.getName()));
        if (porData) arqs.sort((a, b2) -> Long.compare(b2.lastModified(), a.lastModified()));
        else arqs.sort((a, b2) -> c.compare(a.getName(), b2.getName()));
        fixarTitulo(nomeDaPasta(atual));
        titulo.setContentDescription("Pasta " + nomeDaPasta(atual) + ", " + quantos(pastas.size(), "pasta", "pastas") + " e " + quantos(arqs.size(), "arquivo", "arquivos"));
        if (fs == null) texto("Não consegui abrir esta pasta (o Android protege algumas).");
        else if (pastas.isEmpty() && arqs.isEmpty()) texto("Pasta vazia.");
        Button focar = null;
        for (File f : pastas) { Button b = linhaArquivo(f); if (f.getName().equals(focarNome)) focar = b; }
        linhasImagens.clear();
        for (File f : arqs) { Button b = linhaArquivo(f); if (f.getName().equals(focarNome)) focar = b; if (ModoIA.eImagem(f)) linhasImagens.put(f, b); }
        focarNome = null;
        descreverSozinho();
        if (focar != null) focar(focar);
        textoColar();
    }

    private String quantos(int n, String um, String varios) { return n == 0 ? "nenhum" + (um.endsWith("a") ? "a " : " ") + um : n == 1 ? "1 " + um : n + " " + varios; }

    private void desenharLugares() {
        fixarTitulo("Arquivos");
        titulo.setContentDescription("Arquivos, lugares");
        cabecalho("Lugares");
        lugar("Downloads", new File(raiz, Environment.DIRECTORY_DOWNLOADS));
        File wa = new File(raiz, "Android/media/com.whatsapp/WhatsApp/Media");
        if (!wa.exists()) wa = new File(raiz, "WhatsApp/Media");
        lugar("WhatsApp: fotos, áudios, vídeos e documentos recebidos", wa);
        lugar("Fotos da câmera", new File(raiz, Environment.DIRECTORY_DCIM + "/Camera"));
        lugar("Imagens e capturas de tela", new File(raiz, Environment.DIRECTORY_PICTURES));
        lugar("Documentos", new File(raiz, Environment.DIRECTORY_DOCUMENTS));
        lugar("Músicas", new File(raiz, Environment.DIRECTORY_MUSIC));
        lugar("Gravações", new File(raiz, "Recordings"));
        lugar("Vídeos", new File(raiz, Environment.DIRECTORY_MOVIES));
        lugar("Armazenamento interno (tudo)", raiz);
        cabecalho("Computador");
        linha(ServidorArquivos.rodando ? "Conectado ao computador: " + ServidorArquivos.endereco + ". Toque para ver o código ou parar" : "Conectar ao computador (pelo Wi-Fi, sem programa no PC)",
                null, this::conectar, null);
        String fs = Formatter.formatShortFileSize(this, raiz.getFreeSpace());
        texto("Espaço livre: " + fs + " de " + Formatter.formatShortFileSize(this, raiz.getTotalSpace()) + ".");
    }

    private void lugar(String nome, File f) {
        if (!f.exists()) return;
        linha(nome, null, () -> ir(f), null);
    }

    private void ir(File f) { atual = f; desenhar(); focarTitulo(); falar(titulo.getContentDescription().toString()); }

    private void voltar() {
        if (atual == null) { finish(); return; }
        String nome = atual.getName();
        File pai = atual.getParentFile();
        if (atual.equals(raiz) || pai == null || !pai.getAbsolutePath().startsWith(raiz.getAbsolutePath())) atual = null;
        else atual = pai;
        focarNome = nome;
        desenhar();
        if (atual == null) focarTitulo();
    }

    @Override public void onBackPressed() { voltar(); }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) { voltar(); return true; }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) return true;
        return super.dispatchKeyEvent(e);
    }

    static String tipoFalado(String nome) {
        String t = Compartilhar.tipo(nome);
        if (t.startsWith("image/")) return "imagem";
        if (t.startsWith("audio/")) return "áudio";
        if (t.startsWith("video/")) return "vídeo";
        if (t.equals("application/pdf")) return "PDF";
        if (t.equals("application/vnd.android.package-archive")) return "app para instalar";
        if (t.contains("zip") || t.contains("rar") || t.contains("7z")) return "arquivo compactado";
        if (t.startsWith("text/")) return "texto";
        if (t.contains("word") || t.contains("document")) return "documento";
        if (t.contains("sheet") || t.contains("excel")) return "planilha";
        return "arquivo";
    }

    private String quando(long t) {
        return DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
                + ", " + DateUtils.formatDateTime(this, t, DateUtils.FORMAT_SHOW_TIME);
    }

    // 1.4, Modo IA: as imagens da pasta ganham uma descrição curta (no Wi-Fi), trocada no lugar, sem mexer no foco
    private final java.util.Map<File, Button> linhasImagens = new java.util.LinkedHashMap<>();
    private Thread descrevendo;

    private void descreverSozinho() {
        if (!ModoIA.ligado(this, ModoIA.ARQUIVOS) || !ModoIA.redeLivre(this) || (descrevendo != null && descrevendo.isAlive())) return;
        List<File> falta = new ArrayList<>();
        for (File f : linhasImagens.keySet()) if (ModoIA.descricaoDoArquivo(this, f).isEmpty()) falta.add(f);
        if (falta.isEmpty()) return;
        File pasta = atual;
        descrevendo = new Thread(() -> {
            int n = 0;
            for (File f : falta) {
                if (n++ >= 15 || pasta != atual || isFinishing()) break;
                try {
                    ModoIA.descreverArquivo(this, f);
                    h.post(() -> { Button b = linhasImagens.get(f); if (b != null && pasta == atual) { b.setText(mostradoDe(f)); b.setContentDescription(faladoDe(f)); } });
                    Thread.sleep(1500);
                } catch (Exception e) { break; }
            }
        });
        descrevendo.start();
    }

    private String mostradoDe(File f) {
        String d = f.isDirectory() ? "" : ModoIA.descricaoDoArquivo(this, f);
        return (f.isDirectory() ? "📁 " : "") + f.getName() + (d.isEmpty() ? "" : "\n" + d);
    }

    private String faladoDe(File f) {
        if (f.isDirectory()) {
            String[] dentro = f.list();
            int n = dentro == null ? 0 : dentro.length;
            return "Pasta " + f.getName() + ", " + (n == 0 ? "vazia" : n == 1 ? "1 item" : n + " itens");
        }
        String d = ModoIA.descricaoDoArquivo(this, f);
        return f.getName() + (d.isEmpty() ? "" : ", " + d) + ", " + tipoFalado(f.getName()) + ", " + Formatter.formatShortFileSize(this, f.length()) + ", " + quando(f.lastModified());
    }

    private void renomearPelaIA(File f) {
        if (IA.chave(this).isEmpty()) { falar("Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves."); return; }
        falar("A IA está olhando a imagem…");
        rodarFora(() -> {
            try {
                String d = ModoIA.descricaoDoArquivo(this, f);
                if (d.isEmpty()) d = ModoIA.descreverArquivo(this, f);
                String nome = f.getName(), ext = nome.lastIndexOf('.') > 0 ? nome.substring(nome.lastIndexOf('.')) : "";
                String novo = ModoIA.nomePelaDescricao(d, ext);
                h.post(() -> pedirTexto("Novo nome de " + f.getName(), novo, n -> {
                    File nf = new File(f.getParentFile(), n);
                    if (n.contains("/") || nf.exists()) { falar("Esse nome não dá: já existe ou tem barra."); return; }
                    if (f.renameTo(nf)) { focarNome = n; desenhar(); falar("Agora se chama " + n + "."); } else falar("Não consegui renomear.");
                }));
            } catch (Exception e) { h.post(() -> falar("Não deu: " + e.getMessage())); }
        });
    }

    private Button linhaArquivo(File f) {
        List<Object[]> as = new ArrayList<>();
        String falado;
        if (f.isDirectory()) {
            String[] dentro = f.list();
            int n = dentro == null ? 0 : dentro.length;
            falado = "Pasta " + f.getName() + ", " + (n == 0 ? "vazia" : n == 1 ? "1 item" : n + " itens");
            as.add(acao("Abrir a pasta", () -> ir(f)));
        } else {
            falado = f.getName() + ", " + tipoFalado(f.getName()) + ", " + Formatter.formatShortFileSize(this, f.length()) + ", " + quando(f.lastModified());
            as.add(acao("Abrir", () -> abrir(f)));
            as.add(acao("Compartilhar", () -> compartilhar(f)));
            String t = Compartilhar.tipo(f.getName());
            if (t.startsWith("image/")) {
                as.add(acao("Descrever a imagem com a IA", () -> imagemIA(f, false)));
                as.add(acao("Ler o texto da imagem com a IA", () -> imagemIA(f, true)));
                as.add(acao("Renomear pelo que a imagem mostra (IA)", () -> renomearPelaIA(f)));
            }
            if (t.startsWith("audio/") || t.startsWith("video/")) as.add(acao("Transcrever com a IA", () -> transcrever(f)));
        }
        as.add(acao("Copiar", () -> pegar(f, false)));
        as.add(acao("Recortar (para mover)", () -> pegar(f, true)));
        as.add(acao("Renomear", () -> renomear(f)));
        as.add(acao("Apagar", () -> apagar(f)));
        as.add(acao("Detalhes", () -> detalhes(f)));
        String mostrado = mostradoDe(f);
        falado = faladoDe(f);
        return linha(mostrado, falado, f.isDirectory() ? () -> ir(f) : () -> abrir(f), as);
    }

    // ---------------------------------------------------------------- Ações

    private void abrir(File f) {
        Uri u = Compartilhar.uri(f);
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, Compartilhar.tipo(f.getName())).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, "Abrir " + f.getName() + " com")); }
        catch (Exception e) { falar("Nenhum app abre este tipo de arquivo."); }
    }

    private void compartilhar(File f) {
        Intent i = new Intent(Intent.ACTION_SEND).setType(Compartilhar.tipo(f.getName()))
                .putExtra(Intent.EXTRA_STREAM, Compartilhar.uri(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, "Compartilhar " + f.getName())); }
        catch (Exception e) { falar("Não achei com quem compartilhar."); }
    }

    private void imagemIA(File f, boolean ler) {
        if (IA.chave(this).isEmpty()) { falar("Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves."); return; }
        rodarFora(() -> {
            try {
                Bitmap img = IA.imagem(this, Uri.fromFile(f), 1600);
                h.post(() -> Respostas.perguntar(this, ler ? "Texto de " + f.getName() : "Descrição de " + f.getName(), img,
                        ler ? IA.LER_TEXTO : IA.DESCREVER, ler ? "Transcreva o texto desta imagem." : "Descreva esta imagem.", null));
            } catch (Exception e) { h.post(() -> falar("Não consegui abrir a imagem: " + e.getMessage())); }
        });
    }

    private void transcrever(File f) {
        if (IA.chaveGroq(this).isEmpty() && IA.chaveGemini(this).isEmpty()) { falar("Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves."); return; }
        falar("Transcrevendo…");
        rodarFora(() -> {
            try {
                String t = IA.transcrever(this, Uri.fromFile(f), Compartilhar.tipo(f.getName()));
                h.post(() -> Respostas.mostrarTexto(this, "Transcrição de " + f.getName(), t, null));
            } catch (Exception e) { h.post(() -> falar("Não consegui transcrever: " + e.getMessage())); }
        });
    }

    private void pegar(File f, boolean cortar) {
        if (recortar != cortar) area.clear();
        recortar = cortar;
        if (!area.contains(f)) area.add(f);
        textoColar();
        falar((cortar ? "Recortado: " : "Copiado: ") + f.getName() + (area.size() > 1 ? ". " + area.size() + " itens guardados" : "")
                + ". Vá até a pasta de destino e toque em " + (cortar ? "Mover aqui." : "Colar aqui."));
    }

    private void colar() {
        if (area.isEmpty() || atual == null) return;
        File destino = atual;
        List<File> itens = new ArrayList<>(area);
        boolean mover = recortar;
        falar(mover ? "Movendo…" : "Copiando…");
        rodarFora(() -> {
            int ok = 0;
            String erro = null;
            for (File f : itens) {
                try {
                    if (destino.getCanonicalPath().startsWith(f.getCanonicalPath() + "/") || destino.getCanonicalFile().equals(f.getCanonicalFile())) throw new Exception("não dá para pôr uma pasta dentro dela mesma");
                    File alvo = livre(destino, f.getName());
                    if (mover) { if (!f.renameTo(alvo)) { copiarTudo(f, alvo); apagarTudo(f); } }
                    else copiarTudo(f, alvo);
                    ok++;
                } catch (Exception e) { erro = f.getName() + ": " + e.getMessage(); }
            }
            int fok = ok;
            String fe = erro;
            h.post(() -> {
                area.clear();
                textoColar();
                desenhar();
                falar((mover ? "Movido" : "Copiado") + (fok == 1 ? " 1 item." : " " + fok + " itens.") + (fe == null ? "" : " Erro em " + fe));
            });
        });
    }

    /** Um nome que ainda não existe na pasta: "foto.jpg", "foto (2).jpg"... */
    static File livre(File pasta, String nome) {
        File f = new File(pasta, nome);
        if (!f.exists()) return f;
        int p = nome.lastIndexOf('.');
        String base = p > 0 ? nome.substring(0, p) : nome, ext = p > 0 ? nome.substring(p) : "";
        for (int k = 2; ; k++) { f = new File(pasta, base + " (" + k + ")" + ext); if (!f.exists()) return f; }
    }

    static void copiarTudo(File de, File para) throws Exception {
        if (de.isDirectory()) {
            if (!para.mkdirs() && !para.isDirectory()) throw new Exception("não consegui criar a pasta");
            File[] fs = de.listFiles();
            if (fs != null) for (File f : fs) copiarTudo(f, new File(para, f.getName()));
            return;
        }
        try (InputStream in = new FileInputStream(de); OutputStream out = new FileOutputStream(para)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        }
        para.setLastModified(de.lastModified());
    }

    static void apagarTudo(File f) {
        if (f.isDirectory()) { File[] fs = f.listFiles(); if (fs != null) for (File x : fs) apagarTudo(x); }
        f.delete();
    }

    private void renomear(File f) {
        pedirTexto("Novo nome de " + f.getName(), f.getName(), n -> {
            if (n.contains("/")) { falar("O nome não pode ter barra."); return; }
            File novo = new File(f.getParentFile(), n);
            if (novo.exists()) { falar("Já existe um item com esse nome."); return; }
            if (f.renameTo(novo)) { focarNome = n; desenhar(); falar("Agora se chama " + n + "."); }
            else falar("Não consegui renomear.");
        });
    }

    private void apagar(File f) {
        confirmar("Apagar " + f.getName() + "?", f.isDirectory() ? "A pasta e tudo o que tem dentro somem. Não dá para desfazer." : "O arquivo some. Não dá para desfazer.", "Apagar", () -> {
            rodarFora(() -> {
                apagarTudo(f);
                h.post(() -> { area.remove(f); desenhar(); falar(f.exists() ? "Não consegui apagar." : "Apagado."); });
            });
        });
    }

    private void detalhes(File f) {
        String t = "Nome: " + f.getName() + "\nTipo: " + (f.isDirectory() ? "pasta" : tipoFalado(f.getName()) + " (" + Compartilhar.tipo(f.getName()) + ")")
                + (f.isDirectory() ? "" : "\nTamanho: " + Formatter.formatFileSize(this, f.length()))
                + "\nMudado: " + DateUtils.formatDateTime(this, f.lastModified(), DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_SHOW_TIME)
                + "\nLugar: " + f.getParent();
        new AlertDialog.Builder(this).setTitle(f.getName()).setMessage(t).setPositiveButton("Fechar", null).show();
    }

    private void novaPasta() {
        if (atual == null) { falar("Escolha um lugar primeiro."); return; }
        pedirTexto("Nome da nova pasta", "", n -> {
            File p = new File(atual, n);
            if (p.exists()) { falar("Já existe."); return; }
            if (p.mkdirs()) { focarNome = n; desenhar(); falar("Pasta " + n + " criada."); }
            else falar("Não consegui criar a pasta.");
        });
    }

    private void mais() {
        List<Object[]> op = new ArrayList<>();
        op.add(acao("Lugares (Downloads, WhatsApp, Fotos...)", () -> { atual = null; desenhar(); focarTitulo(); }));
        op.add(acao(porData ? "Ordem: mais novos primeiro. Trocar para pelo nome" : "Ordem: pelo nome. Trocar para mais novos primeiro", () -> {
            porData = !porData; getSharedPreferences("ajustes", MODE_PRIVATE).edit().putBoolean("arqPorData", porData).apply(); desenhar();
            falar(porData ? "Mais novos primeiro." : "Pelo nome."); }));
        op.add(acao(ocultos ? "Esconder os arquivos ocultos" : "Mostrar os arquivos ocultos", () -> { ocultos = !ocultos; desenhar(); }));
        if (!area.isEmpty()) op.add(acao("Esquecer o que foi copiado ou recortado", () -> { area.clear(); textoColar(); falar("Esquecido."); }));
        op.add(acao(ServidorArquivos.rodando ? "Conexão com o computador: ver o código ou parar" : "Conectar ao computador", this::conectar));
        menu("Mais", op);
    }

    // ---------------------------------------------------------------- Computador

    private void conectar() {
        if (ServidorArquivos.rodando) { mostrarConexao(); return; }
        if (!temAcesso()) { pedirAcesso(); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        ServidorArquivos.aoComecar = (ok, erro) -> h.post(() -> {
            if (ok) { mostrarConexao(); desenhar(); }
            else falar("Não consegui ligar a conexão: " + erro);
        });
        try { startForegroundService(new Intent(this, ServidorArquivos.class)); }
        catch (Exception e) { falar("Não consegui ligar: " + e.getMessage()); }
    }

    static String soletrar(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c).append(' ');
        return b.toString().trim();
    }

    private void mostrarConexao() {
        String end = ServidorArquivos.endereco, cod = ServidorArquivos.codigo;
        String msg = "No computador (ligado no mesmo Wi-Fi), abra o navegador e digite o endereço:\n\n" + end
                + "\n\nDepois, digite o código: " + soletrar(cod)
                + "\n\nNo site dá para entrar nas pastas, baixar arquivos e pastas inteiras, mandar vários arquivos de uma vez para o celular e criar pastas. Com o NVDA: H passa pelos títulos, K pelos links."
                + "\n\nA conexão fica ligada até você tocar em Parar (ou por até 6 horas).";
        new AlertDialog.Builder(this).setTitle("Conectado ao computador").setMessage(msg)
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Copiar o endereço", (x, k) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Endereço", end));
                    falar("Endereço copiado.");
                })
                .setNegativeButton("Parar", (x, k) -> {
                    stopService(new Intent(this, ServidorArquivos.class));
                    falar("Conexão com o computador desligada.");
                    h.postDelayed(this::desenhar, 400);
                }).show();
    }
}

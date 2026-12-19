package br.tarotacessivel.app;

import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Cópia de segurança (versão 1.17): um .zip com tudo o que é da pessoa.
 *   copia-anima.json   marca do arquivo (versão do formato, do app e a data)
 *   ajustes.json       o localStorage da página (perfis, ajustes, tiragens, materiais, montes), sem a chave do Gemini
 *   baralhos/ID/...    files/baralhos (baralho.json e as fotos, inclusive as originais)
 *   perfis/ID/...      files/perfis (artes e som de abertura)
 * Restaurar troca tudo deste celular pelo que está na cópia. Respostas: window.copiaFeita(ok, mensagem) e
 * window.copiaRestaurada(ok, erro); o localStorage da cópia a página lê em Ponte.copiaAjustes().
 */
class Copia {
    private static final String MARCA = "copia-anima.json";
    private final MainActivity tela;

    Copia(MainActivity tela) { this.tela = tela; }

    private File arquivoAjustes() {
        File d = new File(tela.getCacheDir(), "copia");
        if (!d.exists()) d.mkdirs();
        return new File(d, "ajustes.json");
    }

    void fazer(String ajustes, String modo) {
        Baralhos.fila.execute(() -> {
            try {
                new JSONObject(ajustes); // confere
                String data = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                String arq = "Cópia do Ânima " + data + ".zip";
                File pastaSaida = new File(tela.getCacheDir(), "compartilhar");
                if (!pastaSaida.exists()) pastaSaida.mkdirs();
                File[] velhas = pastaSaida.listFiles();
                if (velhas != null) for (File f : velhas) if (f.getName().startsWith("Cópia do Ânima")) f.delete();
                File zip = new File(pastaSaida, arq);
                try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
                    JSONObject marca = new JSONObject();
                    marca.put("formato", 1);
                    marca.put("app", tela.atualizar.versaoInstalada());
                    marca.put("data", System.currentTimeMillis());
                    texto(z, MARCA, marca.toString());
                    texto(z, "ajustes.json", ajustes);
                    pasta(z, tela.baralhos.raiz, "baralhos/");
                    pasta(z, tela.perfis.raiz, "perfis/");
                }
                String mb = String.format(Locale.US, "%.1f", zip.length() / 1048576.0).replace('.', ',');
                if ("guardar".equals(modo)) {
                    tela.baralhos.guardarEmDownload(zip, arq);
                    tela.js("window.copiaFeita && window.copiaFeita(true," + JSONObject.quote("Guardei " + arq + " na pasta Download, " + mb + " megabytes.") + ")");
                } else {
                    Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, zip);
                    Intent i = new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, u)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    i.setClipData(android.content.ClipData.newRawUri(arq, u));
                    tela.runOnUiThread(() -> {
                        try { tela.startActivity(Intent.createChooser(i, "Mandar a cópia de segurança")); } catch (Exception e) { /* nada */ }
                    });
                    tela.js("window.copiaFeita && window.copiaFeita(true," + JSONObject.quote("Cópia pronta, " + mb + " megabytes. Escolha para onde mandar.") + ")");
                }
            } catch (Exception e) {
                tela.js("window.copiaFeita && window.copiaFeita(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    private static void texto(ZipOutputStream z, String nome, String conteudo) throws Exception {
        z.putNextEntry(new ZipEntry(nome));
        z.write(conteudo.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    /** Cada subpasta de raiz (um baralho, um perfil) com os seus arquivos; pastas de trabalho e .tmp ficam fora. */
    private static void pasta(ZipOutputStream z, File raiz, String prefixo) throws Exception {
        File[] ds = raiz.listFiles();
        if (ds == null) return;
        byte[] buf = new byte[1 << 16];
        for (File d : ds) {
            if (!d.isDirectory() || !d.getName().matches("[a-z0-9-]{1,60}") || d.getName().startsWith("importando")) continue;
            File[] fs = d.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                String n = f.getName();
                if (!f.isFile() || n.endsWith(".tmp") || n.startsWith("gravando")) continue;
                z.putNextEntry(new ZipEntry(prefixo + d.getName() + "/" + n));
                try (InputStream in = new FileInputStream(f)) {
                    int k;
                    while ((k = in.read(buf)) > 0) z.write(buf, 0, k);
                }
                z.closeEntry();
            }
        }
    }

    /** Só entra no celular o que tem cara de Ânima: nada de caminhos que saiam das pastas. */
    private static boolean nomeAceito(String n) {
        return n.equals(MARCA) || n.equals("ajustes.json")
                || n.matches("baralhos/[a-z0-9-]{1,60}/(baralho\\.json|[a-z0-9-]{1,60}\\.jpg)")
                || n.matches("perfis/[a-z0-9-]{1,40}/" + Perfis.NOME_ARQ);
    }

    void restaurar(Uri u) {
        Baralhos.fila.execute(() -> {
            long agora = System.currentTimeMillis();
            File tmp = new File(tela.getFilesDir(), "restaurando-" + agora);
            try {
                tmp.mkdirs();
                long total = 0;
                byte[] buf = new byte[1 << 16];
                try (InputStream in = tela.getContentResolver().openInputStream(u); ZipInputStream z = new ZipInputStream(in)) {
                    ZipEntry e;
                    while ((e = z.getNextEntry()) != null) {
                        String n = e.getName();
                        if (e.isDirectory() || !nomeAceito(n)) continue;
                        File f = new File(tmp, n);
                        f.getParentFile().mkdirs();
                        try (OutputStream out = new FileOutputStream(f)) {
                            int k;
                            while ((k = z.read(buf)) > 0) {
                                total += k;
                                if (total > 2000L * 1024 * 1024) throw new Exception("o arquivo é grande demais");
                                out.write(buf, 0, k);
                            }
                        }
                    }
                }
                if (!new File(tmp, MARCA).exists()) throw new Exception("este arquivo não é uma cópia de segurança do Ânima");
                File aj = new File(tmp, "ajustes.json");
                new JSONObject(Baralhos.ler(aj)); // confere antes de trocar qualquer coisa
                // troca as pastas: a antiga só é apagada depois que a nova entrou
                trocar(new File(tmp, "baralhos"), tela.baralhos.raiz, agora);
                trocar(new File(tmp, "perfis"), tela.perfis.raiz, agora);
                File destino = arquivoAjustes();
                destino.delete();
                if (!aj.renameTo(destino)) throw new Exception("não consegui ler os ajustes da cópia");
                Baralhos.apagarTudo(tmp);
                tela.js("window.copiaRestaurada && window.copiaRestaurada(true,'')");
            } catch (Exception e) {
                Baralhos.apagarTudo(tmp);
                tela.js("window.copiaRestaurada && window.copiaRestaurada(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    private static void trocar(File nova, File atual, long agora) throws Exception {
        if (!nova.exists()) nova.mkdirs();
        File velha = new File(atual.getParentFile(), atual.getName() + "-antes-" + agora);
        if (atual.exists() && !atual.renameTo(velha)) throw new Exception("não consegui trocar " + atual.getName());
        if (!nova.renameTo(atual)) {
            velha.renameTo(atual); // volta como estava
            throw new Exception("não consegui trocar " + atual.getName());
        }
        Baralhos.apagarTudo(velha);
    }

    // ---------- Cópia só do diário (versão 1.50, fase 9c): um .json pequeno, sem fotos nem baralhos ----------

    private File arquivoDiario() {
        File d = new File(tela.getCacheDir(), "copia");
        if (!d.exists()) d.mkdirs();
        return new File(d, "diario.json");
    }

    /** Resposta: window.diarioCopiaFeita(ok, mensagem). O json vem pronto da página. */
    void diarioFazer(String json, String modo) {
        Baralhos.fila.execute(() -> {
            try {
                JSONObject conf = new JSONObject(json); // confere
                if (!"anima-diario".equals(conf.optString("formato"))) throw new Exception("o arquivo não tem a marca do diário");
                String data = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                String arq = "Diário do Ânima " + data + ".json";
                File pastaSaida = new File(tela.getCacheDir(), "compartilhar");
                if (!pastaSaida.exists()) pastaSaida.mkdirs();
                File[] velhas = pastaSaida.listFiles();
                if (velhas != null) for (File f : velhas) if (f.getName().startsWith("Diário do Ânima")) f.delete();
                File saida = new File(pastaSaida, arq);
                try (OutputStream o = new FileOutputStream(saida)) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
                String kb = String.format(Locale.US, "%.0f", Math.max(1, saida.length() / 1024.0));
                if ("guardar".equals(modo)) {
                    tela.baralhos.guardarEmDownload(saida, arq, "application/json");
                    tela.js("window.diarioCopiaFeita && window.diarioCopiaFeita(true," + JSONObject.quote("Guardei " + arq + " na pasta Download, " + kb + " quilobytes.") + ")");
                } else {
                    Uri u = FileProvider.getUriForFile(tela, MainActivity.AUTORIDADE, saida);
                    Intent i = new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, u)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    i.setClipData(android.content.ClipData.newRawUri(arq, u));
                    tela.runOnUiThread(() -> {
                        try { tela.startActivity(Intent.createChooser(i, "Mandar a cópia do diário")); } catch (Exception e) { /* nada */ }
                    });
                    tela.js("window.diarioCopiaFeita && window.diarioCopiaFeita(true," + JSONObject.quote("Cópia do diário pronta, " + kb + " quilobytes. Escolha para onde mandar.") + ")");
                }
            } catch (Exception e) {
                tela.js("window.diarioCopiaFeita && window.diarioCopiaFeita(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** Lê o .json escolhido (até 30 MB) para a cache; a página busca o texto em diarioConteudo(). Resposta: window.diarioEscolhido(ok, erro). */
    void diarioLer(Uri u) {
        Baralhos.fila.execute(() -> {
            try {
                File f = arquivoDiario();
                long total = 0;
                byte[] buf = new byte[1 << 16];
                try (InputStream in = tela.getContentResolver().openInputStream(u); OutputStream out = new FileOutputStream(f)) {
                    if (in == null) throw new Exception("o Android não abriu o arquivo");
                    int k;
                    while ((k = in.read(buf)) > 0) {
                        total += k;
                        if (total > 30L * 1024 * 1024) throw new Exception("o arquivo é grande demais para ser um diário");
                        out.write(buf, 0, k);
                    }
                }
                tela.js("window.diarioEscolhido && window.diarioEscolhido(true,'')");
            } catch (Exception e) {
                arquivoDiario().delete();
                tela.js("window.diarioEscolhido && window.diarioEscolhido(false," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        });
    }

    /** O texto do diário escolhido; depois de lido, o arquivo some. */
    String diarioConteudo() {
        File f = arquivoDiario();
        try {
            if (!f.exists()) return "";
            String s = Baralhos.ler(f);
            f.delete();
            return s;
        } catch (Exception e) { return ""; }
    }

    /** O localStorage da cópia, para a página gravar; depois de lido, o arquivo some. */
    String ajustes() {
        File f = arquivoAjustes();
        try {
            if (!f.exists()) return "";
            String s = Baralhos.ler(f);
            f.delete();
            return s;
        } catch (Exception e) { return ""; }
    }
}

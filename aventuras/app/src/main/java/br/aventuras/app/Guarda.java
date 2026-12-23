package br.aventuras.app;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import br.aventuras.app.motor.Partida;

/** Partidas em arquivo: uma automática por jogo e quantos pontos salvos a pessoa quiser. */
final class Guarda {
    /** Um ponto salvo da lista. */
    static final class Salvo {
        final File arquivo;
        final String nome, resumo;
        final long quando;

        Salvo(File arquivo, String nome, String resumo, long quando) {
            this.arquivo = arquivo;
            this.nome = nome;
            this.resumo = resumo;
            this.quando = quando;
        }
    }

    private Guarda() {
    }

    private static File automatico(Context c, String jogo) {
        return new File(c.getFilesDir(), "auto-" + jogo + ".txt");
    }

    static boolean temAutomatico(Context c, String jogo) {
        return automatico(c, jogo).exists();
    }

    static void automatico(Context c, Partida p) throws IOException {
        grava(automatico(c, p.jogo.id()), "resumo=" + p.resumo() + "\n" + p.salva());
    }

    static Partida abreAutomatico(Context c, String jogo) throws IOException {
        return abre(automatico(c, jogo));
    }

    /** O que mostrar na tela inicial, ou vazio se não há partida. */
    static String resumoAutomatico(Context c, String jogo) {
        return campo(automatico(c, jogo), "resumo=");
    }

    static void salva(Context c, Partida p, String nome) throws IOException {
        long agora = System.currentTimeMillis();
        grava(new File(c.getFilesDir(), "salvo-" + p.jogo.id() + "-" + agora + ".txt"),
                "titulo=" + nome.replaceAll("\\s+", " ").trim() + "\nresumo=" + p.resumo() + "\n" + p.salva());
    }

    /** Do mais novo para o mais antigo. */
    static List<Salvo> salvos(Context c, String jogo) {
        String inicio = "salvo-" + jogo + "-";
        File[] f = c.getFilesDir().listFiles((d, n) -> n.startsWith(inicio) && n.endsWith(".txt"));
        List<Salvo> r = new ArrayList<>();
        if (f == null) return r;
        Arrays.sort(f, (a, b) -> b.getName().compareTo(a.getName()));
        for (File x : f) {
            String n = x.getName();
            long quando;
            try {
                quando = Long.parseLong(n.substring(inicio.length(), n.length() - 4));
            } catch (NumberFormatException e) {
                continue;
            }
            r.add(new Salvo(x, campo(x, "titulo="), campo(x, "resumo="), quando));
        }
        return r;
    }

    static Partida abre(File f) throws IOException {
        String t = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        try {
            return Partida.abre(t);
        } catch (RuntimeException e) {
            throw new IOException("O arquivo está estragado: " + e.getMessage(), e);
        }
    }

    static void apagaTudo(Context c, String jogo) {
        automatico(c, jogo).delete();
        for (Salvo s : salvos(c, jogo)) s.arquivo.delete();
    }

    static String leTabuleiro(Context c, String id) {
        File f = new File(c.getFilesDir(), "tabuleiro-" + id + ".txt");
        try {
            return f.exists() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            return "";
        }
    }

    static void gravaTabuleiro(Context c, String id, String texto) throws IOException {
        grava(new File(c.getFilesDir(), "tabuleiro-" + id + ".txt"), texto);
    }

    private static String campo(File f, String nome) {
        if (!f.exists()) return "";
        try (BufferedReader b = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            for (int i = 0; i < 3; i++) {
                String l = b.readLine();
                if (l != null && l.startsWith(nome)) return l.substring(nome.length());
            }
        } catch (IOException e) {
            return "não consegui ler";
        }
        return "";
    }

    /** Grava ao lado e troca, para uma queda no meio não estragar o que já estava salvo. */
    private static void grava(File f, String texto) throws IOException {
        File novo = new File(f.getPath() + ".novo");
        try (FileOutputStream o = new FileOutputStream(novo)) {
            o.write(texto.getBytes(StandardCharsets.UTF_8));
            o.getFD().sync();
        }
        if (!novo.renameTo(f)) throw new IOException("Não consegui trocar o arquivo salvo.");
    }
}

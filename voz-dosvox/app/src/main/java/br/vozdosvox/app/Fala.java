package br.vozdosvox.app;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Junta tudo: texto, fonemas, difones e tratamento, um pedaço de cada vez. */
final class Fala {
    /** As três faixas do dosvox.ini original: banco, CORTEFON, SOBRAFON, INTERPAL e pausas em ms. */
    private static final String[] BANCOS = {"difones", "difones3", "difones2"};
    private static final int[][] PARAMETROS = {
            {0, 0, 2000, 400, 250, 300}, {400, 1000, 400, 250, 150, 200}, {300, 1200, 0, 200, 100, 150}};

    interface Saida {
        /** Devolve false para parar. */
        boolean som(byte[] pcm16);
    }

    private final File pasta;
    private final Tradutor tradutor;
    private final Montador[] montadores = new Montador[3];
    private File gravacoes;
    private float timbre = 1f;

    Fala(File pasta) throws IOException {
        this.pasta = pasta;
        tradutor = new Tradutor(new File(pasta, "regras.rgr"), new File(pasta, "portug.exc"));
        montador(3); // a faixa padrão já fica pronta
    }

    /** Timbre: 1 é o original, menor engrossa, maior afina. Gravações: pasta da voz própria, ou null. */
    void ajustar(float timbre, File gravacoes) {
        this.timbre = timbre;
        this.gravacoes = gravacoes;
        for (Montador m : montadores) if (m != null) usarGravacoes(m);
    }

    private void usarGravacoes(Montador m) {
        m.meus.clear();
        File[] arquivos = gravacoes == null ? null : gravacoes.listFiles();
        if (arquivos == null) return;
        for (File f : arquivos) {
            try {
                m.meus.put(f.getName(), java.nio.file.Files.readAllBytes(f.toPath()));
            } catch (IOException ignorado) {
                // um pedaço que não abre só volta a ser o original
            }
        }
    }

    static int taxa(boolean limpo) {
        return limpo ? Montador.TAXA * 2 : Montador.TAXA;
    }

    /** Faixa 1, 2 ou 3; se os arquivos dela não vieram, usa a 3. */
    private Montador montador(int faixa) throws IOException {
        int i = faixa - 1;
        if (i < 0 || i > 2) i = 2;
        if (i != 2 && !(new File(pasta, BANCOS[i] + ".ind").isFile() && new File(pasta, BANCOS[i] + ".dif").isFile())) i = 2;
        if (montadores[i] == null) {
            int[] p = PARAMETROS[i];
            montadores[i] = new Montador(new File(pasta, BANCOS[i] + ".ind"), new File(pasta, BANCOS[i] + ".dif"),
                    p[0], p[1], p[2]);
            usarGravacoes(montadores[i]);
        }
        return montadores[i];
    }

    void falar(String texto, int faixa, boolean limpo, float rapidez, float tom, Saida saida) throws IOException {
        Montador m = montador(faixa);
        int[] p = PARAMETROS[faixa >= 1 && faixa <= 3 ? faixa - 1 : 2];
        rapidez = Math.max(0.4f, Math.min(4f, rapidez));
        tom = Math.max(0.5f, Math.min(2f, tom * timbre));
        int taxa = taxa(limpo);
        for (Texto.Pedaco t : Texto.preparar(texto)) {
            if (t.palavra == null) {
                int ms = p[t.pausa == Texto.PONTO ? 3 : t.pausa == Texto.VIRGULA ? 4 : 5];
                if (!saida.som(new byte[(int) (taxa * ms / 1000f / rapidez) * 2])) return;
                continue;
            }
            String f = tradutor.fonemas(t.palavra);
            if (f == null) { // só consoantes: soletra
                for (char c : t.palavra.toCharArray()) {
                    for (String nome : Texto.nomeDaLetra(c).split(" ")) {
                        String fn = nome.isEmpty() ? null : tradutor.fonemas(nome);
                        if (fn != null && !saida.som(som(m, fn, limpo, rapidez, tom))) return;
                    }
                }
            } else if (!saida.som(som(m, f, limpo, rapidez, tom))) {
                return;
            }
        }
    }

    private static byte[] som(Montador m, String fonemas, boolean limpo, float rapidez, float tom) {
        List<Integer> cortes = new ArrayList<>();
        float[] a = Som.de8bits(m.palavra(fonemas, cortes));
        if (limpo) Som.alisar(a, cortes);
        a = Som.rapidezETom(a, rapidez, tom);
        if (limpo) a = Som.limpar(a);
        return Som.para16bits(a, limpo ? 0.8f : 1f);
    }
}

package br.pokemonacessivel;

/** javac Gestos.java GestosTeste.java && java br.pokemonacessivel.GestosTeste */
public class GestosTeste {
    static final StringBuilder log = new StringBuilder();
    static final Gestos g = new Gestos(new Gestos.Ouvinte() {
        public void toque(int d, float x, float y) { log.append("toque").append(d).append(' '); }
        public void duplo(int d) { log.append("duplo").append(d).append(' '); }
        public void deslizou(int d, int dir) { log.append("desliza").append(d).append('.').append(dir).append(' '); }
        public void segurou(int d, float x, float y) { log.append("segura").append(d).append(' '); }
        public void arrastando(int d, float x, float y, int dir) { if (log.indexOf("arrasta." + dir) < 0) log.append("arrasta.").append(dir).append(' '); }
        public void soltou() { log.append("soltou "); }
    }, 24);
    static int falhas;

    static void confere(String nome, String esperado) {
        String s = log.toString().trim();
        if (!s.equals(esperado)) {
            falhas++;
            System.out.println(nome + ": esperado [" + esperado + "], veio [" + s + "]");
        }
        log.setLength(0);
    }

    public static void main(String[] a) {
        g.desce(1, 0, 0, 0); g.sobe(50); g.relogio(100); confere("toque espera o segundo", "");
        g.relogio(400); confere("toque simples", "toque1");
        g.desce(1, 0, 0, 1000); g.sobe(1050); g.desce(1, 0, 0, 1150); g.sobe(1200); g.relogio(2000); confere("duplo", "duplo1");
        g.desce(1, 0, 0, 3000); g.move(1, 100, 5, 3060); g.sobe(3100); confere("peteleco", "desliza1.3");
        g.desce(1, 0, 0, 4000); g.move(1, 0, -100, 4300); g.sobe(4500); confere("arrasto", "arrasta.0 soltou");
        g.desce(1, 0, 0, 5000); g.move(1, -90, 0, 5050); g.relogio(5300); g.sobe(5900); confere("arrasto parado", "arrasta.2 soltou");
        g.desce(1, 0, 0, 6000); g.relogio(6700); g.sobe(6800); g.relogio(7500); confere("segurar", "segura1");
        g.desce(1, 0, 0, 8000); g.desce(2, 50, 0, 8020); g.move(1, 0, 0, 8040); g.sobe(8100); g.relogio(8500); confere("dois dedos", "toque2");
        g.desce(1, 0, 0, 9000); g.desce(2, 50, 0, 9020); g.move(2, 50, -120, 9080); g.sobe(9120); confere("dois dedos para cima", "desliza2.0");
        g.desce(1, 0, 0, 10000); g.desce(2, 5, 0, 10010); g.desce(3, 9, 0, 10020); g.sobe(10090); confere("tres dedos", "toque3");
        g.desce(1, 0, 0, 11000); g.sobe(11050); g.desce(1, 0, 0, 11100); g.move(1, 0, 90, 11150); g.sobe(11180); confere("toque e deslize", "toque1 desliza1.1");
        System.out.println(falhas == 0 ? "gestos: ok" : "gestos: " + falhas + " falhas");
        System.exit(falhas == 0 ? 0 : 1);
    }
}

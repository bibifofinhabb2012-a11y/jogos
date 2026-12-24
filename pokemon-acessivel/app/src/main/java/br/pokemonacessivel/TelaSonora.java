package br.pokemonacessivel;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * A tela de quem joga com o TalkBack desligado. Mostra a imagem em cima e, embaixo, ou uma lista (navegada
 * como no TalkBack: arrastar, tocar direto, deslizar, dois toques) ou a área livre dos gestos do jogo.
 */
final class TelaSonora extends View implements Gestos.Ouvinte {
    static final class Lista {
        final String titulo;
        final List<String> nomes;
        final List<Runnable> fazer;
        final int colunas;
        /** Chamado quando um item recebe o foco (para mover o cursor do jogo junto). */
        java.util.function.IntConsumer aoFocar;
        /** Dois dedos segurando um item: mais ações. */
        java.util.function.IntConsumer aoSegurar;
        /** Deslizou além do fim (+1) ou do começo (-1) numa lista do jogo que rola. */
        java.util.function.IntConsumer alem;
        int foco = -1, pagina;

        Lista(String titulo, List<String> nomes, List<Runnable> fazer, int colunas) {
            this.titulo = titulo;
            this.nomes = nomes;
            this.fazer = fazer;
            this.colunas = colunas;
        }
    }

    /** Gestos do jogo, quando não há lista na tela. */
    interface Jogo {
        void toque(int dedos);
        void duplo(int dedos);
        void deslizou(int dedos, int direcao);
        void segurou(int dedos);
        void arrastando(int direcao);
        void soltou();
        /** Joystick na tela: direção ou -1 ao soltar. */
        void joystick(int direcao);
    }

    interface Saida {
        void falar(String s);
        /** Abriu ou fechou a primeira lista do app. */
        void emMenu(boolean sim);
        void voltarSemLista();
        void repetir();
        void maisOpcoes();
    }

    private static final int LINHAS = 7; // itens por página em lista de uma coluna

    private final Sons sons;
    private final Saida saida;
    private Jogo jogo;
    private Lista base; // conteúdo do momento (batalha, itens do jogo); null = gestos
    private final ArrayList<Lista> pilha = new ArrayList<>(); // menus do app por cima
    private final Gestos gestos;
    private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG), semFiltro = new Paint();
    private final Rect alvo = new Rect();
    private final float dp;
    private Bitmap imagem;
    private String titulo = "", legenda = "";
    private boolean joystick;
    private int noJoystick = -2; // direção atual do joystick, -2 = dedo fora dele
    private final Runnable relogio = this::rodarRelogio;
    private int abriu; // conta aberturas, para saber se uma ação abriu outra lista

    TelaSonora(Context c, Sons sons, Saida saida) {
        super(c);
        this.sons = sons;
        this.saida = saida;
        dp = c.getResources().getDisplayMetrics().density;
        gestos = new Gestos(this, 24 * dp);
        semFiltro.setFilterBitmap(false);
        setBackgroundColor(Visual.contraste ? 0xff000000 : Visual.FUNDO);
        setFocusable(true);
    }

    void jogo(Jogo j) {
        jogo = j;
    }

    void imagem(Bitmap b) {
        imagem = b;
    }

    void joystick(boolean ligado) {
        joystick = ligado;
        invalidate();
    }

    void legenda(String s) {
        legenda = s;
        invalidate();
    }

    void base(String nome, Lista l) {
        titulo = nome;
        if (l != null && base != null && base.titulo.equals(l.titulo) && base.nomes.equals(l.nomes)) return;
        base = l;
        invalidate();
    }

    Lista base() {
        return base;
    }

    boolean emMenu() {
        return !pilha.isEmpty();
    }

    void abrir(Lista l) {
        boolean primeira = pilha.isEmpty();
        pilha.add(l);
        abriu++;
        sons.abrir();
        if (primeira) saida.emMenu(true);
        saida.falar(l.titulo + ". " + l.nomes.size() + (l.nomes.size() == 1 ? " item." : " itens."));
        invalidate();
    }

    /** A ação escolhida é um ajuste: a lista fica aberta para repetir. */
    void manter() {
        abriu++;
    }

    void fecharTudo() {
        if (pilha.isEmpty()) return;
        pilha.clear();
        saida.emMenu(false);
        invalidate();
    }

    void voltar() {
        if (pilha.isEmpty()) {
            saida.voltarSemLista();
            return;
        }
        pilha.remove(pilha.size() - 1);
        sons.voltar();
        if (pilha.isEmpty()) {
            saida.emMenu(false);
            saida.falar("De volta ao jogo.");
        } else {
            saida.falar(atual().titulo);
        }
        invalidate();
    }

    private Lista atual() {
        return pilha.isEmpty() ? base : pilha.get(pilha.size() - 1);
    }

    // ---- desenho e posições

    private float topo() {
        if (imagem == null) return getPaddingTop() + 8 * dp;
        int vezes = Math.max(1, getWidth() / imagem.getWidth());
        return getPaddingTop() + Math.min(vezes * imagem.getHeight(), getHeight() * 0.4f);
    }

    private float inicioDosItens() {
        return topo() + 72 * dp;
    }

    private int porPagina(Lista l) {
        return l.colunas == 2 ? 4 : LINHAS;
    }

    private RectF quadro(Lista l, int i) {
        int n = i % porPagina(l);
        int linhas = l.colunas == 2 ? 2 : LINHAS;
        float alto = (getHeight() - inicioDosItens() - 8 * dp) / linhas, largo = (getWidth() - 24 * dp) / l.colunas;
        float x = 12 * dp + (n % l.colunas) * largo, y = inicioDosItens() + (n / l.colunas) * alto;
        return new RectF(x + 3 * dp, y + 3 * dp, x + largo - 3 * dp, y + alto - 3 * dp);
    }

    private int emBaixoDoDedo(Lista l, float x, float y) {
        int primeiro = l.pagina * porPagina(l);
        for (int i = primeiro; i < Math.min(l.nomes.size(), primeiro + porPagina(l)); i++) {
            if (quadro(l, i).contains(x, y)) return i;
        }
        return -1;
    }

    private RectF areaDoJoystick() {
        float r = 70 * dp;
        return new RectF(getWidth() - 2 * r - 16 * dp, getHeight() - 2 * r - 16 * dp, getWidth() - 16 * dp,
                getHeight() - 16 * dp);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (imagem != null) {
            int w = imagem.getWidth(), h = imagem.getHeight();
            int y = getPaddingTop();
            int vezes = Math.max(1, Math.min(getWidth() / w, (int) (topo() - y) / h));
            int x = (getWidth() - w * vezes) / 2;
            alvo.set(x, y, x + w * vezes, y + h * vezes);
            c.drawBitmap(imagem, null, alvo, semFiltro);
        }
        Lista l = atual();
        tinta.setColor(Visual.AMARELO);
        tinta.setTextAlign(Paint.Align.LEFT);
        tinta.setTextSize(20 * dp);
        escrever(c, l != null && !pilha.isEmpty() ? l.titulo : titulo, 16 * dp, topo() + 30 * dp);
        tinta.setTextSize(15 * dp);
        tinta.setColor(0xffffffff);
        escrever(c, legenda, 16 * dp, topo() + 58 * dp);
        if (l == null) {
            desenharArea(c);
            return;
        }
        int primeiro = l.pagina * porPagina(l);
        for (int i = primeiro; i < Math.min(l.nomes.size(), primeiro + porPagina(l)); i++) {
            RectF q = quadro(l, i);
            tinta.setStyle(Paint.Style.FILL);
            tinta.setColor(Visual.contraste ? 0xff000000 : Visual.AZUL);
            c.drawRoundRect(q, 14 * dp, 14 * dp, tinta);
            if (Visual.contraste || i == l.foco) {
                tinta.setStyle(Paint.Style.STROKE);
                tinta.setStrokeWidth((i == l.foco ? 5 : 2) * dp);
                tinta.setColor(Visual.AMARELO);
                c.drawRoundRect(q, 14 * dp, 14 * dp, tinta);
                tinta.setStyle(Paint.Style.FILL);
            }
            tinta.setColor(0xffffffff);
            tinta.setTextSize(18 * dp);
            tinta.setTextAlign(Paint.Align.CENTER);
            escrever(c, l.nomes.get(i), q.centerX(), q.centerY() + 6 * dp);
        }
        tinta.setTextAlign(Paint.Align.LEFT);
    }

    private void escrever(Canvas c, String s, float x, float y) {
        float cabe = getWidth() - 32 * dp;
        int n = tinta.breakText(s, true, cabe, null);
        c.drawText(n < s.length() ? s.substring(0, Math.max(0, n - 1)) + "…" : s, x, y, tinta);
    }

    private void desenharArea(Canvas c) {
        tinta.setColor(0x33ffffff);
        tinta.setStyle(Paint.Style.STROKE);
        tinta.setStrokeWidth(2 * dp);
        c.drawRoundRect(new RectF(12 * dp, inicioDosItens(), getWidth() - 12 * dp, getHeight() - 12 * dp),
                18 * dp, 18 * dp, tinta);
        if (joystick) {
            RectF j = areaDoJoystick();
            c.drawOval(j, tinta);
            c.drawCircle(j.centerX(), j.centerY(), 24 * dp, tinta);
        }
        tinta.setStyle(Paint.Style.FILL);
        tinta.setColor(0x99ffffff);
        tinta.setTextAlign(Paint.Align.CENTER);
        tinta.setTextSize(16 * dp);
        c.drawText("Área de gestos", getWidth() / 2f, (inicioDosItens() + getHeight()) / 2, tinta);
        tinta.setTextAlign(Paint.Align.LEFT);
    }

    // ---- toques

    @Override
    @SuppressWarnings("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent e) {
        int acao = e.getActionMasked();
        float x = 0, y = 0;
        int n = e.getPointerCount();
        for (int i = 0; i < n; i++) {
            x += e.getX(i) / n;
            y += e.getY(i) / n;
        }
        long t = e.getEventTime();
        if (acao == MotionEvent.ACTION_DOWN && joystick && atual() == null && areaDoJoystick().contains(x, y)) {
            noJoystick = -1;
        }
        if (noJoystick != -2) {
            mexerNoJoystick(acao, e.getX(), e.getY());
            return true;
        }
        if (acao == MotionEvent.ACTION_DOWN || acao == MotionEvent.ACTION_POINTER_DOWN) gestos.desce(n, x, y, t);
        else if (acao == MotionEvent.ACTION_MOVE) gestos.move(n, x, y, t);
        else if (acao == MotionEvent.ACTION_UP) gestos.sobe(t);
        else if (acao == MotionEvent.ACTION_CANCEL) gestos.cancela();
        marcarRelogio();
        return true;
    }

    private void mexerNoJoystick(int acao, float x, float y) {
        int d = -1;
        if (acao != MotionEvent.ACTION_UP && acao != MotionEvent.ACTION_CANCEL) {
            RectF j = areaDoJoystick();
            float dx = x - j.centerX(), dy = y - j.centerY();
            if (Math.hypot(dx, dy) > 20 * dp) {
                d = Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? Gestos.ESQUERDA : Gestos.DIREITA)
                        : (dy < 0 ? Gestos.CIMA : Gestos.BAIXO);
            }
        }
        if (d != noJoystick && jogo != null) jogo.joystick(d);
        noJoystick = acao == MotionEvent.ACTION_UP || acao == MotionEvent.ACTION_CANCEL ? -2 : d;
    }

    private void rodarRelogio() {
        gestos.relogio(SystemClock.uptimeMillis());
        marcarRelogio();
    }

    private void marcarRelogio() {
        removeCallbacks(relogio);
        long quando = gestos.alarme();
        if (quando >= 0) postDelayed(relogio, Math.max(0, quando - SystemClock.uptimeMillis()) + 5);
    }

    private void focar(Lista l, int i) {
        l.foco = i;
        l.pagina = i / porPagina(l);
        RectF q = quadro(l, i);
        sons.item(i % porPagina(l), Math.min(l.nomes.size(), porPagina(l)),
                l.colunas == 2 ? (q.centerX() < getWidth() / 2f ? -0.8f : 0.8f) : 0);
        saida.falar(l.nomes.get(i));
        if (l.aoFocar != null) l.aoFocar.accept(i);
        invalidate();
    }

    private void passar(Lista l, int passo) {
        int i = l.foco < 0 ? (passo > 0 ? l.pagina * porPagina(l) : l.nomes.size() - 1) : l.foco + passo;
        if (i < 0 || i >= l.nomes.size()) {
            sons.fim();
            if (l.alem != null) l.alem.accept(passo);
            return;
        }
        focar(l, i);
    }

    private void paginar(Lista l, int passo) {
        int paginas = Math.max(1, (l.nomes.size() + porPagina(l) - 1) / porPagina(l));
        int p = l.pagina + passo;
        if (p < 0 || p >= paginas) {
            sons.fim();
            return;
        }
        l.pagina = p;
        l.foco = -1;
        sons.abrir();
        saida.falar("Página " + (p + 1) + " de " + paginas + ".");
        invalidate();
    }

    private void ativar(Lista l) {
        if (l.foco < 0 || l.foco >= l.nomes.size()) {
            if (pilha.isEmpty() && jogo != null) jogo.duplo(1); // sem item escolhido, dois toques é A
            return;
        }
        Runnable r = l.fazer.get(l.foco);
        sons.escolher();
        if (pilha.isEmpty()) {
            l.foco = -1;
            r.run();
        } else {
            int antes = abriu;
            r.run();
            if (antes == abriu) fecharTudo(); // como numa caixa de opções: escolheu, fechou
        }
        invalidate();
    }

    @Override
    public void toque(int dedos, float x, float y) {
        Lista l = atual();
        if (dedos >= 3) {
            saida.maisOpcoes();
        } else if (l == null) {
            if (jogo != null) jogo.toque(dedos);
        } else if (dedos == 2) {
            if (pilha.isEmpty()) {
                if (jogo != null) jogo.toque(2);
            } else voltar();
        } else {
            int i = emBaixoDoDedo(l, x, y);
            if (i >= 0) focar(l, i);
        }
    }

    @Override
    public void duplo(int dedos) {
        Lista l = atual();
        if (l != null && dedos == 1) ativar(l);
        else if (l == null || pilha.isEmpty()) {
            if (jogo != null) jogo.duplo(dedos);
        } else {
            voltar();
        }
    }

    @Override
    public void deslizou(int dedos, int direcao) {
        Lista l = atual();
        if (l != null && dedos == 1) {
            if (l.colunas == 2 && (direcao == Gestos.CIMA || direcao == Gestos.BAIXO)) {
                passar(l, direcao == Gestos.CIMA ? -2 : 2);
            } else {
                passar(l, direcao == Gestos.ESQUERDA || direcao == Gestos.CIMA ? -1 : 1);
            }
        } else if (l != null && (!pilha.isEmpty() || jogo == null)) {
            paginar(l, direcao == Gestos.CIMA || direcao == Gestos.ESQUERDA ? 1 : -1);
        } else if (jogo != null) {
            jogo.deslizou(dedos, direcao);
        }
    }

    @Override
    public void segurou(int dedos, float x, float y) {
        Lista l = atual();
        if (dedos == 2) {
            saida.repetir();
        } else if (l == null) {
            if (jogo != null) jogo.segurou(dedos);
        } else if (l.aoSegurar != null) {
            int i = emBaixoDoDedo(l, x, y);
            if (i >= 0) l.aoSegurar.accept(i);
        }
    }

    @Override
    public void arrastando(int dedos, float x, float y, int direcao) {
        Lista l = atual();
        if (dedos != 1) return;
        if (l == null) {
            if (jogo != null) jogo.arrastando(direcao);
        } else {
            int i = emBaixoDoDedo(l, x, y);
            if (i >= 0 && i != l.foco) focar(l, i);
        }
    }

    @Override
    public void soltou() {
        if (atual() == null && jogo != null) jogo.soltou();
    }
}

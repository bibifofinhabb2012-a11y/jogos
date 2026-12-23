package br.cenafalada.app;

import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.SilenceMediaSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cursor do projeto inteiro (4.0): anda pela linha do tempo atravessando as emendas, com o som das cenas,
 * a música, a narração e as faixas (um tocador para cada). Fotos e cenas sem som viram silêncio
 * do mesmo tamanho, então o tempo do cursor é o tempo do vídeo.
 *
 * Mesmo desenho do TelaCursorNativo, que foi confirmado no Poco com TalkBack (3.4): botões Voltar e Avançar como
 * caminho principal, SeekBar com o passo assumido pelas ações de ajuste do TalkBack, ações personalizadas no menu
 * do TalkBack (lista fixa, sempre na mesma ordem) e o mesmo menu no toque longo e no botão Ações.
 *
 * O projeto vive na página: cada corte vai para window.cursorProjetoAcao(acao, ms) e volta pelo
 * Ponte.cursorProjetoAtualizar(json, fala) com a linha do tempo como ficou.
 *
 * Pausas (fala mais baixa que 12% da média, 0,6 s ou mais) e quadros pretos vêm da Revisao, cena por cena, numa
 * fila em segundo plano: o som primeiro (rápido), a imagem depois. O resultado fica guardado por arquivo enquanto
 * o app estiver aberto, e é recalculado para o tempo do projeto a cada corte.
 */
public class TelaCursorProjeto extends ComponentActivity {
    private static final long PREVIEW_MS = 450;
    private static final int BASE_ACAO = 0x7f0a0200;

    static TelaCursorProjeto atual;
    private static final Map<String, JSONArray> cacheSom = new HashMap<>(), cacheImagem = new HashMap<>();
    private static final ExecutorService fila = Executors.newSingleThreadExecutor();

    private static class Cena {
        String id, uri, nome; long ini, fim, comeco, dur; float vel, vol; boolean foto, comSom;
        boolean silencio() { return foto || !comSom || uri.isEmpty(); }
    }
    private static class Marca { String nome; long pos; }
    /** Música, narração ou faixa: um tocador próprio, com silêncio nos vãos, na mesma linha do tempo das cenas. */
    private static class Trilha {
        ExoPlayer p; float vol = 1f, nivel = 1f; final List<Long> comecos = new ArrayList<>();
        final List<long[]> sons = new ArrayList<>(), abaixar = new ArrayList<>(); long acertada;
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private ExoPlayer tocador;
    private final List<Trilha> trilhas = new ArrayList<>();
    private boolean pedacinhoEsperando = false, arrastando = false;
    private final List<Cena> cenas = new ArrayList<>();
    private final List<Marca> marcas = new ArrayList<>();
    private final List<long[]> pausas = new ArrayList<>(), pretos = new ArrayList<>();
    private String nomeProjeto = "", assinatura = "";
    private long total = 1, passoMs = 1000;
    private boolean tocando = false, ouvirAoMover = true, esperando = false, somPronto = false, imagemPronta = false;
    private volatile boolean fechada = false;
    private int cenaFalada = -1;

    private TextView situacao, posTexto, analise;
    private Button btTocar, btPasso, btOuvir, btVoltar, btAvancar;
    /** Valor da barra falado em tempo ao focar (stateDescription). Se o TalkBack repetir a fala a cada passo, ponha false. */
    private static final boolean ESTADO_FALADO = true;
    private SeekBar barra;

    private final Runnable pararPreview = () -> { pedacinhoEsperando = false; if (!tocando) pausarTudo(); };
    private final Runnable pularDepois = () -> porSom(barra.getProgress(), true);
    private final Runnable respostaDemorou = () -> {
        esperando = false;
        dizer("O projeto não respondeu. Feche o cursor e abra de novo.", "O projeto não respondeu.");
    };
    /** Tocando: a barra acompanha o som e, ao entrar numa cena nova, fala o número dela. */
    private final Runnable acompanhar = new Runnable() {
        @Override public void run() {
            if (tocador == null || !tocando) return;
            long p = posTocador();
            if (arrastando) { h.postDelayed(this, 250); return; }
            barra.setProgress((int) p);
            atualizarPosTexto(p);
            acertarTrilhas(p);
            int i = cenaEm(p);
            if (i != cenaFalada) { cenaFalada = i; barra.announceForAccessibility("Cena " + (i + 1)); }
            h.postDelayed(this, 250);
        }
    };

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        atual = this;
        int pad = dp(16);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding(pad, pad, pad, pad);

        TextView titulo = new TextView(this);
        titulo.setText("Cursor do projeto");
        titulo.setTextSize(22);
        if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
        raiz.addView(titulo, linha());

        TextView ajuda = new TextView(this);
        ajuda.setText(("A linha do tempo inteira, com o som das cenas, a música, a narração e as faixas. Voltar e Avançar andam um passo exato e "
                + "atravessam as emendas; com o som parado, cada passo toca um pedacinho. Os botões de salto vão para "
                + "a próxima emenda, pausa da fala, quadro preto ou marcador. Para dividir, cortar, marcar ou desfazer "
                + "no ponto do cursor, use Ações no cursor, o toque longo na barra ou o menu de ações do TalkBack em "
                + "cima dela. O projeto muda na hora, e esta tela fica aberta.") + " Com o foco na barra, os botões de volume do celular também andam um passo.");
        ajuda.setPadding(0, dp(4), 0, dp(12));
        raiz.addView(ajuda, linha());

        situacao = new TextView(this);
        raiz.addView(situacao, linha());

        btTocar = botao(raiz, "Tocar", v -> alternarTocar());
        btVoltar = botao(raiz, "", v -> irPara(barra.getProgress() - passoMs, ""));
        btAvancar = botao(raiz, "", v -> irPara(barra.getProgress() + passoMs, ""));

        barra = new SeekBar(this);
        barra.setContentDescription("Cursor do projeto");
        barra.setOnLongClickListener(v -> { menuDeAcoes(); return true; });
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean doUsuario) {
                atualizarPosTexto(p);
                if (doUsuario) { h.removeCallbacks(pularDepois); h.postDelayed(pularDepois, 120); }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { arrastando = true; }
            @Override public void onStopTrackingTouch(SeekBar s) { arrastando = false; porSom(s.getProgress(), true); }
        });
        barra.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                // O valor do cursor em palavras ("2 minutos e 3 segundos"), em vez dos "por cento" da barra.
                if (ESTADO_FALADO && Build.VERSION.SDK_INT >= 30 && !cenas.isEmpty()) info.setStateDescription(falarTempo(barra.getProgress()));
                List<Object[]> as = acoes();
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACAO_PASSO_MAIS, "Aumentar o passo, agora " + nomePasso(passoMs)));
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACAO_PASSO_MENOS, "Diminuir o passo"));
                for (int k = 0; k < as.size(); k++)
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(BASE_ACAO + k, (String) as.get(k)[0]));
            }
            @Override public boolean performAccessibilityAction(View host, int acao, Bundle args) {
                List<Object[]> as = acoes();
                int k = acao - BASE_ACAO;
                if (k >= 0 && k < as.size()) { ((Runnable) as.get(k)[1]).run(); return true; }
                if (acao == ACAO_PASSO_MAIS) { mudarPasso(1); return true; }
                if (acao == ACAO_PASSO_MENOS) { mudarPasso(-1); return true; }
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) { irPara(barra.getProgress() + passoMs, ""); return true; }
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { irPara(barra.getProgress() - passoMs, ""); return true; }
                if (Build.VERSION.SDK_INT >= 24 && acao == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && args != null) {
                    irPara(Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, barra.getProgress())), "");
                    return true;
                }
                return super.performAccessibilityAction(host, acao, args);
            }
        });
        LinearLayout.LayoutParams lpBarra = linha();
        lpBarra.topMargin = dp(8);
        raiz.addView(barra, lpBarra);

        posTexto = new TextView(this);
        posTexto.setGravity(Gravity.END);
        posTexto.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        raiz.addView(posTexto, linha());

        botao(raiz, "Ações no cursor", v -> menuDeAcoes());
        botao(raiz, "Onde estou", v -> ondeEstou());
        botao(raiz, "Próxima emenda", v -> emenda(1));
        botao(raiz, "Emenda anterior", v -> emenda(-1));
        botao(raiz, "Próxima pausa da fala", v -> saltar(pausas, 1, "pausa"));
        botao(raiz, "Pausa anterior", v -> saltar(pausas, -1, "pausa"));
        botao(raiz, "Próximo quadro preto", v -> saltar(pretos, 1, "preto"));
        botao(raiz, "Próximo marcador", v -> marcador(1));
        botao(raiz, "Marcador anterior", v -> marcador(-1));
        btPasso = botao(raiz, "", v -> mudarPasso(0));
        btOuvir = botao(raiz, "", v -> {
            ouvirAoMover = !ouvirAoMover;
            atualizarRotulos();
            btOuvir.announceForAccessibility(ouvirAoMover ? "Toca um pedacinho a cada passo." : "Não toca nada ao mover.");
        });
        analise = new TextView(this);
        analise.setPadding(0, dp(8), 0, 0);
        raiz.addView(analise, linha());
        botao(raiz, "Voltar ao projeto", v -> finish());

        atualizarRotulos();
        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(raiz);
        setContentView(rolagem);

        try {
            String pj = getIntent().getStringExtra("projeto");
            if (pj == null || pj.isEmpty()) throw new Exception("a página não mandou o projeto");
            aplicar(new JSONObject(pj), -1);
        }
        catch (Exception e) { dizer("Não consegui abrir o projeto: " + e.getMessage(), "Não consegui abrir o projeto: " + e.getMessage()); return; }
        dizer(nomeProjeto + ": " + cenas.size() + (cenas.size() == 1 ? " cena, " : " cenas, ") + falarTempo(total) + ". " + falarPos(barra.getProgress()),
                cenas.size() + " cenas, " + falarTempo(total) + ".");
        analisar();
    }

    // ---------- linha do tempo ----------

    /** Coloca na tela a linha do tempo que a página mandou. posNova negativo: usa "pos" do json. */
    private void aplicar(JSONObject o, long posNova) throws Exception {
        nomeProjeto = o.optString("nome", "Projeto");
        JSONArray cs = o.getJSONArray("cenas");
        StringBuilder ass = new StringBuilder();
        cenas.clear();
        long t = 0;
        for (int k = 0; k < cs.length(); k++) {
            JSONObject j = cs.getJSONObject(k);
            Cena c = new Cena();
            c.id = j.optString("id"); c.uri = j.optString("uri"); c.nome = j.optString("nome");
            c.ini = j.optLong("ini"); c.fim = j.optLong("fim");
            c.vel = (float) Math.max(0.1, j.optDouble("vel", 1));
            c.vol = (float) (j.optDouble("volume", 100) / 100.0);
            c.foto = j.optBoolean("foto"); c.comSom = j.optBoolean("temAudio", true);
            // igual a duracaoFinal() da página: (fim - ini) / velocidade, tenha som ou não
            c.dur = Math.max(1, Math.round((c.fim - c.ini) / c.vel));
            c.comeco = t; t += c.dur;
            cenas.add(c);
            ass.append(c.uri).append('|').append(c.ini).append('|').append(c.fim).append('|').append(c.vel).append('|').append(c.foto).append(';');
        }
        total = Math.max(1, t);
        marcas.clear();
        JSONArray ms = o.optJSONArray("marcadores");
        if (ms != null) for (int k = 0; k < ms.length(); k++) {
            Marca m = new Marca(); m.nome = ms.getJSONObject(k).optString("nome", "Marcador"); m.pos = ms.getJSONObject(k).optLong("pos");
            marcas.add(m);
        }
        java.util.Collections.sort(marcas, (a, b) -> Long.compare(a.pos, b.pos));
        long pos = Math.max(0, Math.min(total, posNova >= 0 ? posNova : o.optLong("pos", 0)));
        barra.setMax((int) total);
        barra.setProgress((int) pos);
        atualizarPosTexto(pos);
        JSONArray sons = o.optJSONArray("sons");
        ass.append(total).append(sons == null ? "" : sons.toString());
        if (!ass.toString().equals(assinatura) || tocador == null) {
            assinatura = ass.toString();
            montarTocador();
            montarTrilhas(sons);
        }
        mapear();
        pular(pos);
        cenaFalada = cenaEm(pos);
    }

    /** Uma fonte por cena, na ordem: o trecho do arquivo, ou silêncio do tamanho da cena. */
    private void montarTocador() {
        boolean tocava = tocando;
        soltarTocador();
        if (cenas.isEmpty()) return;
        try {
            ExoPlayer novo = new ExoPlayer.Builder(this).build();
            novo.setSeekParameters(SeekParameters.EXACT);
            DefaultMediaSourceFactory fab = new DefaultMediaSourceFactory(this);
            List<MediaSource> fontes = new ArrayList<>();
            for (Cena c : cenas) {
                if (c.silencio()) fontes.add(new SilenceMediaSource.Factory().setDurationUs(c.dur * 1000).createMediaSource());
                else fontes.add(fab.createMediaSource(new MediaItem.Builder().setUri(Midia.uri(c.uri)).setClippingConfiguration(
                        new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(c.ini).setEndPositionMs(c.fim).build()).build()));
            }
            novo.setTrackSelectionParameters(novo.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build());
            novo.addListener(new Player.Listener() {
                @Override public void onPlayerError(PlaybackException e) {
                    tocando = false; atualizarRotulos();
                    for (Trilha t : trilhas) t.p.pause();
                    dizer("Erro no som da cena " + (tocador == null ? "" : tocador.getCurrentMediaItemIndex() + 1) + ": " + e.getErrorCodeName() + ", " + e.getMessage(), "Erro no som: " + e.getErrorCodeName() + ".");
                }
                @Override public void onMediaItemTransition(MediaItem item, int motivo) { ajustarCena(); }
                @Override public void onPlaybackStateChanged(int estado) {
                    // o tempo do pedacinho só conta a partir de quando o som carregou
                    contarPedacinho();
                    if (estado == Player.STATE_ENDED && tocando) { pausarTudo(); tocando = false; atualizarRotulos(); dizer("Fim do projeto.", "Fim do projeto."); }
                }
            });
            novo.setMediaSources(fontes);
            novo.prepare();
            tocador = novo;
            ajustarCena();
            if (tocava) dizer("A linha do tempo mudou. O som parou.", "A linha do tempo mudou.");
        } catch (Exception e) {
            tocador = null;
            dizer("Não consegui preparar o som do projeto: " + e.getMessage(), "Erro no som: " + e.getMessage());
        }
    }

    private void montarTrilhas(JSONArray sons) {
        if (sons == null) return;
        DefaultMediaSourceFactory fab = new DefaultMediaSourceFactory(this);
        for (int k = 0; k < sons.length(); k++) {
            try {
                JSONObject s = sons.getJSONObject(k);
                Trilha t = new Trilha();
                t.vol = (float) Math.min(1.0, s.optDouble("volume", 100) / 100.0);
                t.nivel = (float) s.optDouble("nivel", 1);
                JSONArray ab = s.optJSONArray("abaixar");
                if (ab != null) for (int a = 0; a < ab.length(); a++) t.abaixar.add(new long[]{ab.getJSONArray(a).getLong(0), ab.getJSONArray(a).getLong(1)});
                List<MediaSource> fontes = new ArrayList<>();
                long agora = 0;
                JSONArray trs = s.getJSONArray("trechos");
                for (int n = 0; n < trs.length(); n++) {
                    JSONObject tr = trs.getJSONObject(n);
                    long ini = Math.max(0, tr.optLong("ini")), fim = tr.optLong("fim"), entra = Math.max(agora, tr.optLong("entra"));
                    long falta = Math.min(tr.optLong("ocupa"), total - entra);
                    if (falta <= 20) continue;
                    long len = fim > ini ? fim - ini : falta;
                    if (entra > agora) { t.comecos.add(agora); fontes.add(new SilenceMediaSource.Factory().setDurationUs((entra - agora) * 1000).createMediaSource()); }
                    agora = entra;
                    Uri u = Midia.uri(tr.getString("uri"));
                    // repetir: cópias do trecho até preencher o que ele ocupa
                    while (falta > 20 && fontes.size() < 400) {
                        long pedaco = Math.min(len, falta);
                        t.comecos.add(agora);
                        fontes.add(fab.createMediaSource(new MediaItem.Builder().setUri(u).setClippingConfiguration(
                                new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(ini).setEndPositionMs(ini + pedaco).build()).build()));
                        t.sons.add(new long[]{agora, agora + pedaco});
                        agora += pedaco; falta -= pedaco;
                    }
                }
                if (t.sons.isEmpty()) continue;
                if (total > agora + 20) { t.comecos.add(agora); fontes.add(new SilenceMediaSource.Factory().setDurationUs((total - agora) * 1000).createMediaSource()); }
                t.p = new ExoPlayer.Builder(this).build();
                t.p.setSeekParameters(SeekParameters.EXACT);
                t.p.setTrackSelectionParameters(t.p.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build());
                t.p.addListener(new Player.Listener() {
                    @Override public void onPlaybackStateChanged(int estado) { contarPedacinho(); }
                    @Override public void onPlayerError(PlaybackException e) { dizer("Erro numa faixa de áudio: " + e.getErrorCodeName() + ", " + e.getMessage(), "Erro numa faixa: " + e.getErrorCodeName() + "."); }
                });
                t.p.setMediaSources(fontes);
                t.p.prepare();
                trilhas.add(t);
            } catch (Exception e) {
                dizer("Não consegui preparar uma faixa de áudio: " + e.getMessage(), "Erro numa faixa: " + e.getMessage());
            }
        }
    }

    private static boolean carregado(ExoPlayer m) { return m == null || m.getPlaybackState() != Player.STATE_BUFFERING; }

    private void contarPedacinho() {
        if (!pedacinhoEsperando || !carregado(tocador)) return;
        for (Trilha t : trilhas) if (!carregado(t.p)) return;
        pedacinhoEsperando = false;
        h.removeCallbacks(pararPreview);
        h.postDelayed(pararPreview, PREVIEW_MS);
    }

    private void pularTrilha(Trilha t, long p) {
        int i = t.comecos.size() - 1;
        while (i > 0 && t.comecos.get(i) > p) i--;
        t.p.seekTo(i, Math.max(0, p - t.comecos.get(i)));
        if (t.p.getPlaybackState() == Player.STATE_IDLE) t.p.prepare(); // depois de um erro, o tocador só volta assim
    }

    private float volumeEm(Trilha t, long p) {
        for (long[] a : t.abaixar) if (p >= a[0] && p < a[1]) return t.vol * t.nivel;
        return t.vol;
    }

    /** Tocando: abaixa a música onde o vídeo pronto abaixa e puxa a faixa que se desencontrou das cenas. */
    private void acertarTrilhas(long p) {
        for (Trilha t : trilhas) {
            t.p.setVolume(volumeEm(t, p));
            int i = t.p.getCurrentMediaItemIndex();
            if (i < t.comecos.size() && t.p.getPlaybackState() == Player.STATE_READY && Math.abs(t.comecos.get(i) + t.p.getCurrentPosition() - p) > 400 && SystemClock.elapsedRealtime() - t.acertada > 3000) {
                t.acertada = SystemClock.elapsedRealtime();
                pularTrilha(t, p);
            }
        }
    }

    private void tocarTudo() { tocador.play(); for (Trilha t : trilhas) t.p.play(); }
    private void pausarTudo() { if (tocador != null) tocador.pause(); for (Trilha t : trilhas) t.p.pause(); }

    /** O que soa no ponto do cursor, para o Onde estou. */
    private String somAqui(long p) {
        if (cenas.isEmpty()) return "";
        Cena c = cenas.get(cenaEm(p));
        int n = 0;
        for (Trilha t : trilhas) for (long[] s : t.sons) if (p >= s[0] && p < s[1] && t.vol > 0) { n++; break; }
        String cena = c.silencio() || c.vol <= 0 ? "a cena não tem som" : "som da cena";
        return " Aqui toca: " + cena + (n == 0 ? ", nenhuma faixa de áudio." : n == 1 ? " e 1 faixa de áudio." : " e " + n + " faixas de áudio.");
    }

    /** Volume e velocidade da cena que está tocando (o tocador troca de cena sozinho ao atravessar a emenda). */
    private void ajustarCena() {
        if (tocador == null) return;
        int i = tocador.getCurrentMediaItemIndex();
        if (i < 0 || i >= cenas.size()) return;
        Cena c = cenas.get(i);
        tocador.setPlaybackParameters(new PlaybackParameters(c.silencio() ? 1f : c.vel));
        tocador.setVolume(c.silencio() ? 1f : Math.min(1f, c.vol));
    }

    private int cenaEm(long p) {
        for (int i = cenas.size() - 1; i >= 0; i--) if (p >= cenas.get(i).comeco) return i;
        return 0;
    }

    /** Tempo do projeto → (cena, posição no arquivo cortado). */
    private void pular(long p) {
        if (tocador == null || cenas.isEmpty()) return;
        int i = cenaEm(p);
        Cena c = cenas.get(i);
        long dentro = Math.max(0, Math.min(c.dur - 1, p - c.comeco));
        long noArquivo = c.silencio() ? dentro : Math.round(dentro * (double) c.vel);
        tocador.seekTo(i, noArquivo);
        if (tocador.getPlaybackState() == Player.STATE_IDLE) tocador.prepare(); // depois de um erro, só volta assim
        ajustarCena();
        for (Trilha t : trilhas) { pularTrilha(t, p); t.p.setVolume(volumeEm(t, p)); }
    }

    private long posTocador() {
        if (tocador == null || cenas.isEmpty()) return barra.getProgress();
        int i = Math.max(0, Math.min(cenas.size() - 1, tocador.getCurrentMediaItemIndex()));
        Cena c = cenas.get(i);
        long p = tocador.getCurrentPosition();
        return Math.min(total, c.comeco + (c.silencio() ? p : Math.round(p / (double) c.vel)));
    }

    // ---------- andar ----------

    private void irPara(long ms, String antes) {
        long novo = Math.max(0, Math.min(total, ms));
        barra.setProgress((int) novo);
        atualizarPosTexto(novo);
        porSom(novo, true);
        int i = cenaEm(novo);
        // ao atravessar a emenda, diz em que cena entrou
        String fala = antes + falarTempo(novo) + (i != cenaFalada ? ". Cena " + (i + 1) + nomeCena(i) : "")
                + (novo == 0 || novo == total ? ", limite" : "");
        cenaFalada = i;
        barra.announceForAccessibility(fala);
    }


    /** Com o foco do TalkBack na barra, os botões de volume do celular andam um passo (para mais e para menos). */
    private boolean teclaDeVolume(int tecla) {
        return (tecla == KeyEvent.KEYCODE_VOLUME_UP || tecla == KeyEvent.KEYCODE_VOLUME_DOWN)
                && barra != null && !cenas.isEmpty() && (barra.isAccessibilityFocused() || barra.hasFocus());
    }

    @Override public boolean onKeyDown(int tecla, KeyEvent ev) {
        if (teclaDeVolume(tecla)) {
            irPara(barra.getProgress() + (tecla == KeyEvent.KEYCODE_VOLUME_UP ? passoMs : -passoMs), "");
            return true;
        }
        return super.onKeyDown(tecla, ev);
    }

    @Override public boolean onKeyUp(int tecla, KeyEvent ev) {
        return teclaDeVolume(tecla) || super.onKeyUp(tecla, ev);
    }

    private void porSom(long ms, boolean pedacinho) {
        if (tocador == null) return;
        pular(ms);
        if (tocando || !pedacinho || !ouvirAoMover) return;
        h.removeCallbacks(pararPreview);
        pedacinhoEsperando = true;
        tocarTudo();
        h.postDelayed(pararPreview, 2000); // reserva
        contarPedacinho(); // já carregado: conta agora
    }

    private void alternarTocar() {
        if (tocador == null) return;
        h.removeCallbacks(pararPreview);
        if (tocando) { pausarTudo(); tocando = false; long p = posTocador(); barra.setProgress((int) p); atualizarPosTexto(p); dizer("Parado em " + falarTempo(p) + ".", "Parado."); }
        else { pedacinhoEsperando = false; if (barra.getProgress() >= total - 50) barra.setProgress(0); pular(barra.getProgress()); tocarTudo(); tocando = true; h.removeCallbacks(acompanhar); cenaFalada = cenaEm(barra.getProgress()); h.post(acompanhar); }
        atualizarRotulos();
    }

    private void ouvirDaqui() {
        if (tocador == null) return;
        h.removeCallbacks(pararPreview);
        pedacinhoEsperando = false;
        if (barra.getProgress() >= total - 50) barra.setProgress(0);
        pular(barra.getProgress());
        h.removeCallbacks(acompanhar);
        tocarTudo(); tocando = true; h.post(acompanhar);
        atualizarRotulos();
    }

    private void ondeEstou() { String t = falarPos(barra.getProgress()) + somAqui(barra.getProgress()); dizer(t, t); }

    private void emenda(int dir) {
        long p = barra.getProgress();
        if (cenas.size() < 2) { dizer("O projeto tem uma cena só, sem emendas.", "Sem emendas."); return; }
        long alvo = -1;
        if (dir > 0) { for (int i = 1; i < cenas.size(); i++) if (cenas.get(i).comeco > p + 50) { alvo = cenas.get(i).comeco; break; } }
        else { for (int i = cenas.size() - 1; i >= 1; i--) if (cenas.get(i).comeco < p - 50) { alvo = cenas.get(i).comeco; break; } }
        if (alvo < 0) { dizer(dir > 0 ? "Não há emenda depois daqui." : "Não há emenda antes daqui.", "Sem emenda."); return; }
        int i = cenaEm(alvo);
        irParaSem(alvo);
        barra.announceForAccessibility("Emenda entre a cena " + i + " e a cena " + (i + 1) + nomeCena(i) + ", aos " + falarTempo(alvo) + ".");
    }

    /** Toca 2 s antes e 2 s depois da emenda mais perto: o tocador atravessa sozinho, é a junção de verdade. */
    private void ouvirEmenda() {
        if (tocador == null || cenas.size() < 2) { dizer("Sem emendas para ouvir.", "Sem emendas."); return; }
        long p = barra.getProgress(), melhor = cenas.get(1).comeco;
        for (int i = 1; i < cenas.size(); i++) if (Math.abs(cenas.get(i).comeco - p) < Math.abs(melhor - p)) melhor = cenas.get(i).comeco;
        final long emenda = melhor;
        h.removeCallbacks(pararPreview);
        h.removeCallbacks(acompanhar);
        tocando = false;
        atualizarRotulos();
        pedacinhoEsperando = false;
        pular(Math.max(0, emenda - 2000));
        tocarTudo();
        h.postDelayed(pararPreview, 4000);
        barra.announceForAccessibility("Emenda aos " + falarTempo(emenda) + ".");
    }

    private void saltar(List<long[]> lista, int dir, String tipo) {
        boolean pronto = tipo.equals("pausa") ? somPronto : imagemPronta;
        long p = barra.getProgress();
        long[] alvo = null;
        if (dir > 0) { for (long[] tr : lista) if (meio(tr, tipo) > p + 200) { alvo = tr; break; } }
        else { for (int k = lista.size() - 1; k >= 0; k--) if (meio(lista.get(k), tipo) < p - 200) { alvo = lista.get(k); break; } }
        if (alvo == null) {
            String onde = dir > 0 ? "depois daqui." : "antes daqui.";
            String t = tipo.equals("pausa")
                    ? (pronto ? "Nenhuma pausa " : "Ainda procurando as pausas. Até agora, nenhuma ") + onde
                    : (pronto ? "Nenhum quadro preto " : "Ainda procurando os quadros pretos. Até agora, nenhum ") + onde;
            dizer(t, t);
            return;
        }
        long m = meio(alvo, tipo);
        irParaSem(m);
        barra.announceForAccessibility((tipo.equals("pausa") ? "Pausa de " : "Quadro preto de ") + falarTempo(alvo[1] - alvo[0]) + ". " + falarPos(m));
    }
    /** Na pausa, o meio (bom para dividir); no quadro preto, o começo. */
    private long meio(long[] tr, String tipo) { return tipo.equals("pausa") ? (tr[0] + tr[1]) / 2 : tr[0]; }

    private void marcador(int dir) {
        long p = barra.getProgress();
        Marca alvo = null;
        if (dir > 0) { for (Marca m : marcas) if (m.pos > p + 50) { alvo = m; break; } }
        else { for (int k = marcas.size() - 1; k >= 0; k--) if (marcas.get(k).pos < p - 50) { alvo = marcas.get(k); break; } }
        if (alvo == null) { String t = marcas.isEmpty() ? "Nenhum marcador. Use Colocar um marcador aqui." : dir > 0 ? "Nenhum marcador depois daqui." : "Nenhum marcador antes daqui."; dizer(t, t); return; }
        irParaSem(alvo.pos);
        barra.announceForAccessibility(alvo.nome + ". " + falarPos(alvo.pos));
    }

    /** Move sem falar o tempo (quem chama fala uma frase própria). */
    private void irParaSem(long ms) {
        long novo = Math.max(0, Math.min(total, ms));
        barra.setProgress((int) novo);
        atualizarPosTexto(novo);
        porSom(novo, true);
        cenaFalada = cenaEm(novo);
    }

    // ---------- pausas e quadros pretos ----------

    private void analisar() {
        final List<String[]> arquivos = new ArrayList<>(); // {uri, temImagem}
        java.util.Set<String> vistos = new java.util.HashSet<>();
        for (Cena c : cenas) if (!c.foto && !c.uri.isEmpty() && vistos.add(c.uri)) arquivos.add(new String[]{c.uri, c.comSom ? "1" : "0"});
        if (arquivos.isEmpty()) { somPronto = imagemPronta = true; analise.setText("Sem vídeo para procurar pausas ou quadros pretos."); return; }
        analise.setText("Procurando as pausas da fala…");
        fila.execute(() -> {
            int feitos = 0;
            for (String[] a : arquivos) {
                if (fechada) return;
                if (a[1].equals("1") && !temCache(cacheSom, a[0])) {
                    try { guardar(cacheSom, a[0], Revisao.analisar(this, a[0], null, false, true, 600).optJSONArray("achados")); }
                    catch (Throwable e) { guardar(cacheSom, a[0], new JSONArray()); }
                }
                feitos++;
                final int f = feitos;
                h.post(() -> { if (!fechada) { mapear(); analise.setText("Procurando as pausas da fala: " + f + " de " + arquivos.size() + " vídeos."); } });
            }
            h.post(() -> {
                if (fechada) return;
                somPronto = true; mapear();
                String t = "Pausas prontas: " + (pausas.size() == 1 ? "1 pausa" : pausas.size() + " pausas") + ". Procurando quadros pretos…";
                analise.setText(t); analise.announceForAccessibility(t);
            });
            for (String[] a : arquivos) {
                if (fechada) return;
                if (!temCache(cacheImagem, a[0])) {
                    try { guardar(cacheImagem, a[0], Revisao.analisar(this, a[0], null, true, false, 0).optJSONArray("achados")); }
                    catch (Throwable e) { guardar(cacheImagem, a[0], new JSONArray()); }
                }
            }
            h.post(() -> {
                if (fechada) return;
                imagemPronta = true; mapear();
                String t = "Pronto: " + (pausas.size() == 1 ? "1 pausa" : pausas.size() + " pausas") + " e " + (pretos.isEmpty() ? "nenhum quadro preto" : pretos.size() == 1 ? "1 quadro preto" : pretos.size() + " quadros pretos") + ".";
                analise.setText(t); analise.announceForAccessibility(t);
            });
        });
    }
    private static synchronized boolean temCache(Map<String, JSONArray> m, String k) { return m.containsKey(k); }
    private static synchronized void guardar(Map<String, JSONArray> m, String k, JSONArray v) { m.put(k, v == null ? new JSONArray() : v); }
    private static synchronized JSONArray ler(Map<String, JSONArray> m, String k) { return m.get(k); }

    /** Achados de cada arquivo (tempo do arquivo) → tempo do projeto, só o que cai dentro do corte de cada cena. */
    private void mapear() {
        pausas.clear(); pretos.clear();
        for (Cena c : cenas) {
            if (c.foto || c.uri.isEmpty()) continue;
            juntar(c, ler(cacheSom, c.uri), "pausa", pausas);
            juntar(c, ler(cacheImagem, c.uri), "preto", pretos);
        }
        java.util.Collections.sort(pausas, (a, b) -> Long.compare(a[0], b[0]));
        java.util.Collections.sort(pretos, (a, b) -> Long.compare(a[0], b[0]));
    }
    private void juntar(Cena c, JSONArray achados, String tipo, List<long[]> destino) {
        if (achados == null) return;
        for (int k = 0; k < achados.length(); k++) {
            JSONObject a = achados.optJSONObject(k);
            if (a == null || !tipo.equals(a.optString("tipo"))) continue;
            long de = Math.max(c.ini, a.optLong("de")), ate = Math.min(c.fim, a.optLong("ate"));
            if (ate - de < 200) continue;
            double v = c.vel; // achados vêm no tempo do arquivo; a cena anda na velocidade dela
            destino.add(new long[]{c.comeco + Math.round((de - c.ini) / v), c.comeco + Math.round((ate - c.ini) / v)});
        }
    }

    // ---------- ações (lista fixa: o TalkBack guarda o número de cada uma) ----------

    private List<Object[]> acoes() {
        List<Object[]> as = new ArrayList<>();
        as.add(new Object[]{"Ouvir daqui", (Runnable) this::ouvirDaqui});
        as.add(new Object[]{"Onde estou", (Runnable) this::ondeEstou});
        as.add(new Object[]{"Próxima emenda", (Runnable) () -> emenda(1)});
        as.add(new Object[]{"Emenda anterior", (Runnable) () -> emenda(-1)});
        as.add(new Object[]{"Ouvir a emenda mais perto", (Runnable) this::ouvirEmenda});
        as.add(new Object[]{"Próxima pausa da fala", (Runnable) () -> saltar(pausas, 1, "pausa")});
        as.add(new Object[]{"Pausa anterior", (Runnable) () -> saltar(pausas, -1, "pausa")});
        as.add(new Object[]{"Próximo quadro preto", (Runnable) () -> saltar(pretos, 1, "preto")});
        as.add(new Object[]{"Próximo marcador", (Runnable) () -> marcador(1)});
        as.add(new Object[]{"Marcador anterior", (Runnable) () -> marcador(-1)});
        as.add(new Object[]{"Colocar um marcador aqui", (Runnable) () -> enviar("marcar")});
        as.add(new Object[]{"Tirar o marcador mais perto", (Runnable) () -> enviar("tirarMarcador")});
        as.add(new Object[]{"Dividir a cena aqui", (Runnable) () -> enviar("dividir")});
        as.add(new Object[]{"Começar a cena aqui (tira o que vem antes, só nesta cena)", (Runnable) () -> enviar("comecar")});
        as.add(new Object[]{"Terminar a cena aqui (tira o que vem depois, só nesta cena)", (Runnable) () -> enviar("terminar")});
        as.add(new Object[]{"Abrir esta cena no editor", (Runnable) () -> enviar("abrirCena")});
        as.add(new Object[]{"Desfazer a última ação", (Runnable) () -> enviar("desfazer")});
        as.add(new Object[]{"Fechar o cursor e voltar ao projeto", (Runnable) this::finish});
        return as;
    }

    private void menuDeAcoes() {
        List<Object[]> as = acoes();
        String[] rotulos = new String[as.size()];
        for (int k = 0; k < as.size(); k++) rotulos[k] = (String) as.get(k)[0];
        new android.app.AlertDialog.Builder(this)
                .setTitle("Ações em " + falarTempo(barra.getProgress()))
                .setItems(rotulos, (d, k) -> ((Runnable) as.get(k)[1]).run())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void enviar(String acao) {
        MainActivity m = MainActivity.atual;
        if (m == null) { dizer("O app principal não está aberto. Feche esta tela e abra o cursor de novo.", "O app principal não está aberto."); return; }
        if (esperando) { dizer("Ainda aplicando a ação anterior.", "Ainda aplicando a ação anterior."); return; }
        esperando = true;
        h.removeCallbacks(pararPreview);
        pausarTudo();
        tocando = false;
        atualizarRotulos();
        h.postDelayed(respostaDemorou, 6000);
        m.js("window.cursorProjetoAcao && window.cursorProjetoAcao(" + JSONObject.quote(acao) + "," + barra.getProgress() + ")");
    }

    /** A página respondeu (Ponte.cursorProjetoAtualizar): linha do tempo nova e o que ela falaria. */
    void receber(String json, String fala) {
        h.removeCallbacks(respostaDemorou);
        esperando = false;
        String falado = fala == null || fala.isEmpty() ? "Pronto." : fala;
        try {
            if (json != null && !json.isEmpty()) {
                JSONObject o = new JSONObject(json);
                if (o.optBoolean("fechar")) { dizer(falado, falado); h.postDelayed(this::finish, 1200); return; }
                aplicar(o, o.optLong("pos", 0));
            }
        } catch (Exception e) { falado = "Não consegui atualizar a linha do tempo: " + e.getMessage() + ". " + falado; }
        dizer(falado, falado);
    }

    // ---------- texto ----------

    private String nomeCena(int i) {
        if (i < 0 || i >= cenas.size()) return "";
        Cena c = cenas.get(i);
        return c.foto ? ", foto" : c.nome.isEmpty() ? "" : ", " + c.nome;
    }

    /** "12 segundos. Cena 2, praia, 3 segundos dentro dela, de 20." */
    private String falarPos(long p) {
        if (cenas.isEmpty()) return falarTempo(p) + ".";
        int i = cenaEm(p);
        Cena c = cenas.get(i);
        return falarTempo(p) + " de " + falarTempo(total) + ". Cena " + (i + 1) + " de " + cenas.size() + nomeCena(i) + ", " + falarTempo(p - c.comeco) + " dentro dela, que tem " + falarTempo(c.dur) + ".";
    }

    /** Escada de passos do cursor: do ajuste fino depois de dividir (100 milésimos) até pular 1 minuto. */
    private static final long[] PASSOS = {100, 1000, 10000, 30000, 60000};
    private static final int ACAO_PASSO_MAIS = BASE_ACAO + 0x80, ACAO_PASSO_MENOS = BASE_ACAO + 0x81;

    private static String nomePasso(long ms) {
        if (ms < 1000) return ms + " milésimos";
        if (ms == 60000) return "1 minuto";
        long s = ms / 1000;
        return s + (s == 1 ? " segundo" : " segundos");
    }

    /** dir +1 aumenta, -1 diminui, 0 volta ao fim da escada (botão Passo: dá a volta). */
    private void mudarPasso(int dir) {
        int i = 0;
        for (int k = 0; k < PASSOS.length; k++) if (PASSOS[k] == passoMs) i = k;
        int n = dir == 0 ? (i + 1) % PASSOS.length : Math.max(0, Math.min(PASSOS.length - 1, i + dir));
        if (n == i) { barra.announceForAccessibility(dir > 0 ? "Já é o maior passo, " + nomePasso(passoMs) + "." : "Já é o menor passo, " + nomePasso(passoMs) + "."); return; }
        passoMs = PASSOS[n];
        atualizarRotulos();
        barra.announceForAccessibility("Passo de " + nomePasso(passoMs) + ".");
    }

    private void atualizarRotulos() {
        String s = nomePasso(passoMs);
        btVoltar.setText("Voltar " + s);
        btAvancar.setText("Avançar " + s);
        btPasso.setText("Passo: " + s + " (trocar)");
        btOuvir.setText(ouvirAoMover ? "Ouvir ao mover: sim" : "Ouvir ao mover: não");
        btTocar.setText(tocando ? "Parar" : "Tocar");
    }

    private void dizer(String falado, String escrito) {
        situacao.setText(escrito);
        situacao.announceForAccessibility(falado);
    }

    private void atualizarPosTexto(long ms) {
        long s = ms / 1000;
        posTexto.setText((s / 60) + ":" + String.format(java.util.Locale.US, "%02d", s % 60) + " / " + (total / 1000 / 60) + ":" + String.format(java.util.Locale.US, "%02d", total / 1000 % 60));
    }

    /** Com décimos abaixo de 1 minuto: pausas e emendas não caem em segundo redondo. */
    private String falarTempo(long ms) {
        double s = Math.max(0, ms) / 1000.0;
        if (s < 59.95) {
            String n = String.format(java.util.Locale.US, "%.1f", s).replace(".0", "").replace('.', ',');
            return n + (n.equals("1") || n.startsWith("0,") ? " segundo" : " segundos");
        }
        long m = (long) (s / 60), r = Math.round(s - m * 60);
        if (r == 60) { m++; r = 0; }
        String min = m + (m == 1 ? " minuto" : " minutos");
        return r == 0 ? min : min + " e " + r + (r == 1 ? " segundo" : " segundos");
    }

    private Button botao(LinearLayout raiz, String texto, View.OnClickListener ao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setOnClickListener(ao);
        LinearLayout.LayoutParams lp = linha();
        lp.topMargin = dp(6);
        raiz.addView(b, lp);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams linha() { return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); }

    private void soltarTocador() {
        h.removeCallbacks(pararPreview);
        h.removeCallbacks(acompanhar);
        ExoPlayer m = tocador;
        tocador = null;
        tocando = false;
        if (m != null) m.release();
        for (Trilha t : trilhas) t.p.release();
        trilhas.clear();
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(pararPreview);
        pedacinhoEsperando = false;
        pausarTudo();
        if (tocando) { tocando = false; atualizarRotulos(); }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        fechada = true;
        soltarTocador();
        h.removeCallbacksAndMessages(null);
        if (atual == this) atual = null;
        MainActivity m = MainActivity.atual;
        if (m != null) m.js("window.cursorProjetoFechou && window.cursorProjetoFechou(" + barra.getProgress() + ")");
    }
}

package br.lancador.app;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aparência (1.3), nas preferências "visual": relógio, doca, cartão dos ícones, escurecer o papel, animações,
 * cor do contorno de foco, tamanho das letras, contador nos ícones e pacote de ícones (os mesmos dos lançadores
 * Nova, ADW e outros: o app do pacote traz um appfilter.xml que diz qual desenho usar para cada app).
 * Também põe a imagem escolhida como papel da tela de bloqueio.
 */
class Visual {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("visual", Context.MODE_PRIVATE); }

    static final String[] NOMES_LETRA = {"Pequena", "Normal", "Grande", "Muito grande"};
    static final float[] ESCALAS = {0.88f, 1f, 1.18f, 1.38f};
    static float escalaLetra(Context c) { return ESCALAS[Math.max(0, Math.min(3, prefs(c).getInt("letra", 1)))]; }

    // ---------------------------------------------------------------- Barras do sistema (2.8)
    // A barra de cima (relógio, sinal) e a de baixo (voltar, início, recentes). Antes o Lançador não mexia nelas,
    // então a de baixo ficava com uma faixa clara opaca e a de cima com uma faixa escura — feio sobre o papel.
    // Agora o app vai até as bordas e deixa as barras transparentes (ou levemente escurecidas, ou escondidas).
    static final String[] NOMES_BARRAS = {"Transparentes (o papel aparece atrás)", "Escurecidas de leve", "Escondidas (tela cheia)"};
    static final String[] NOMES_BARRAS_ICONES = {"Automático", "Claros (bom sobre fundo escuro)", "Escuros (bom sobre fundo claro)"};
    static int barras(Context c) { return Math.max(0, Math.min(2, prefs(c).getInt("barras", 0))); }
    static int barrasIcones(Context c) { return Math.max(0, Math.min(2, prefs(c).getInt("barrasIcones", 0))); }

    /** Põe a janela até as bordas e aplica a escolha das barras. Chame depois de setContentView e no onResume. */
    static void aplicarBarras(Activity a) {
        Window w = a.getWindow();
        if (w == null) return;
        int modo = barras(a), ic = barrasIcones(a);
        try {
            if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
            else w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } catch (Exception e) { /* nada */ }
        WindowInsetsController ctl = Build.VERSION.SDK_INT >= 30 ? w.getInsetsController() : null;
        if (modo == 2) { // esconder, tela cheia; volta por um instante ao deslizar da borda
            try {
                if (ctl != null) { ctl.hide(WindowInsets.Type.systemBars()); ctl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); }
            } catch (Exception e) { /* nada */ }
            return;
        }
        try { if (ctl != null) ctl.show(WindowInsets.Type.systemBars()); } catch (Exception e) { /* nada */ }
        int cor = modo == 1 ? 0x55000000 : Color.TRANSPARENT; // escurecidas de leve, ou transparentes
        try { w.setStatusBarColor(cor); w.setNavigationBarColor(cor); } catch (Exception e) { /* nada */ }
        try { // sem isto, o sistema põe uma faixa opaca atrás da barra de baixo (a "linha branca" feia)
            if (Build.VERSION.SDK_INT >= 29) { w.setStatusBarContrastEnforced(false); w.setNavigationBarContrastEnforced(false); }
        } catch (Exception e) { /* nada */ }
        try {
            if (ctl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                int val = ic == 2 ? mask : 0; // escuros = ícones pretos (fundo claro); automático/claros = ícones brancos
                ctl.setSystemBarsAppearance(val, mask);
            }
        } catch (Exception e) { /* nada */ }
    }

    static final String[] NOMES_COR = {"Amarelo", "Branco", "Ciano", "Verde", "Rosa", "Laranja", "Lilás"};
    static final int[] CORES = {0xFFFFC43D, 0xFFFFFFFF, 0xFF4DD8FF, 0xFF6BEA7A, 0xFFFF6FB5, 0xFFFF9A3D, 0xFFB79CFF};
    static int corFoco(Context c) { return CORES[Math.max(0, Math.min(CORES.length - 1, prefs(c).getInt("corFoco", 0)))]; }

    static final String[] NOMES_RELOGIO = {"Grande", "Pequeno", "Escondido"};
    static int relogio(Context c) { return prefs(c).getInt("relogio", 0); }

    static final String[] NOMES_DOCA = {"Vidro escuro", "Vidro claro", "Transparente (sem fundo)", "Cor sólida"};
    static int docaEstilo(Context c) { return prefs(c).getInt("doca", 0); }
    static final String[] NOMES_COR_DOCA = {"Azul-noite", "Preto", "Roxo", "Verde-escuro", "Vinho", "Cinza"};
    static final int[] CORES_DOCA = {0xFF1B2A4A, 0xFF000000, 0xFF3B1E5E, 0xFF12402E, 0xFF5A1A2A, 0xFF3A3F4A};
    static int docaCor(Context c) { return CORES_DOCA[Math.max(0, Math.min(CORES_DOCA.length - 1, prefs(c).getInt("docaCor", 0)))]; }
    /** Fundo da doca e da barra de baixo, conforme o estilo. */
    static int fundoDoca(Context c, int padrao) {
        switch (docaEstilo(c)) {
            case 1: return 0x80E8ECF8;
            case 2: return 0x00000000;
            case 3: return docaCor(c);
            default: return tingir(c, padrao);
        }
    }

    // ---------------------------------------------------------------- 2.2: cores que seguem o papel de parede (como o Material You)

    static boolean corDoPapel(Context c) { return prefs(c).getBoolean("corPapel", true); }
    private static int corCache = 0;
    private static long corEm = 0;

    /** A cor principal do papel de parede (0 = desligado ou sem cor). Guardada por 30 segundos. */
    static int corPapel(Context c) {
        if (!corDoPapel(c) || android.os.Build.VERSION.SDK_INT < 27) return 0;
        long agora = System.currentTimeMillis();
        if (agora - corEm < 30000) return corCache;
        int cor = 0;
        try {
            android.app.WallpaperColors w = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            if (w != null) cor = w.getPrimaryColor().toArgb() | 0xFF000000;
        } catch (Exception e) { cor = 0; }
        corCache = cor;
        corEm = agora;
        return cor;
    }

    static void esquecerCorPapel() { corEm = 0; }

    /** Mistura duas cores (t = quanto de b). */
    static int misturar(int a, int b, float t) {
        int ra = (a >> 16) & 255, ga = (a >> 8) & 255, ba = a & 255;
        int rb = (b >> 16) & 255, gb = (b >> 8) & 255, bb = b & 255;
        return (a & 0xFF000000) | (Math.round(ra + (rb - ra) * t) << 16) | (Math.round(ga + (gb - ga) * t) << 8) | Math.round(ba + (bb - ba) * t);
    }

    /** Puxa uma cor escura para o tom do papel de parede, sem clarear (o texto branco continua legível). */
    static int tingir(Context c, int cor) {
        int p = corPapel(c);
        if (p == 0) return cor;
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(p, hsv);
        hsv[1] = Math.min(hsv[1], 0.6f);
        hsv[2] = Math.min(hsv[2], 0.28f); // escuro, para o contraste com o branco
        return misturar(cor, android.graphics.Color.HSVToColor(hsv), 0.55f);
    }

    // ---------------------------------------------------------------- 2.9: cores das telas de ajustes (fundo e abas), escolhíveis em Aparência
    static final String[] NOMES_COR_TELAS = {"Índigo (padrão)", "Azul-noite", "Roxo", "Azul-aço", "Verde-escuro", "Vinho", "Grafite", "Automático (segue o papel)"};
    // Três paradas de degradê, todas escuras, para o texto branco continuar legível. A última opção ("Automático")
    // não está aqui: ela segue o papel de parede, como era antes (base azul-noite).
    private static final int[][] CORES_TELAS = {
            {0xFF1A2060, 0xFF232B7A, 0xFF2E2A6E}, // índigo
            {0xFF0B0F1C, 0xFF121A33, 0xFF1E1538}, // azul-noite (o de antes)
            {0xFF1E1230, 0xFF2A1A47, 0xFF3A1E5E}, // roxo
            {0xFF0E1A2A, 0xFF16293F, 0xFF1C3350}, // azul-aço
            {0xFF0C1E16, 0xFF123022, 0xFF154030}, // verde-escuro
            {0xFF24101A, 0xFF3A1626, 0xFF4A1A2A}, // vinho
            {0xFF17181C, 0xFF212329, 0xFF2A2D34}, // grafite
    };
    static int corTelas(Context c) { return Math.max(0, Math.min(NOMES_COR_TELAS.length - 1, prefs(c).getInt("corTelas", 0))); }

    static final String[] NOMES_COR_ABAS = {"Azul claro (padrão)", "Branco suave", "Índigo", "Roxo", "Verde", "Rosa", "Âmbar", "Grafite"};
    // Cor-base das abas (linhas) das telas de ajustes. O alfa dá a transparência; vidro() clareia o topo num degradê leve.
    private static final int[] CORES_ABAS = {
            0xC05C6BC0, // azul claro translúcido (índigo 400) — padrão: um azul mais claro com leve transparência
            0x1CFFFFFF, // branco suave (o de antes)
            0xC03F51B5, // índigo
            0xC07E57C2, // roxo
            0xC02E8B57, // verde
            0xC0C85C8E, // rosa
            0xC0C9971F, // âmbar
            0xB0343842, // grafite
    };
    static int corAbasIdx(Context c) { return Math.max(0, Math.min(CORES_ABAS.length - 1, prefs(c).getInt("corAbas", 0))); }
    static int corAbas(Context c) { return CORES_ABAS[corAbasIdx(c)]; }

    /** O degradê do fundo das telas de ajustes: índigo por padrão, ou a cor escolhida, ou (Automático) o tom do papel. */
    static int[] fundoJanelas(Context c) {
        int idx = corTelas(c);
        if (idx >= CORES_TELAS.length) { // "Automático (segue o papel)" — o comportamento de antes, base azul-noite
            int[] base = CORES_TELAS[1];
            if (corPapel(c) == 0) return base.clone();
            return new int[]{tingir(c, base[0]), tingir(c, base[1]), tingir(c, base[2])};
        }
        return CORES_TELAS[idx].clone();
    }

    /** Uma cor de destaque clara, do papel de parede (para enfeites; o contorno de foco continua o escolhido). */
    static int destaque(Context c) {
        int p = corPapel(c);
        if (p == 0) return 0xFF8FB4FF;
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(p, hsv);
        hsv[1] = Math.max(0.35f, Math.min(hsv[1], 0.7f));
        hsv[2] = 0.95f;
        return android.graphics.Color.HSVToColor(hsv);
    }

    static final String[] NOMES_CARTAO = {"Sem fundo", "Leve", "Médio (padrão)", "Forte", "Quase sólido"};
    static final int[] ALFA_CARTAO = {0x00, 0x22, 0x38, 0x70, 0xD0};
    static int fundoCartao(Context c) { return tingir(c, (ALFA_CARTAO[Math.max(0, Math.min(4, prefs(c).getInt("cartao", 2)))] << 24) | 0x101830); }

    static final String[] NOMES_ESCURO = {"Não escurecer", "Escurecer um pouco", "Escurecer bastante"};
    static int escurecer(Context c) { return new int[]{0, 0x55000000, 0x99000000}[Math.max(0, Math.min(2, prefs(c).getInt("escuro", 0)))]; }

    static final String[] NOMES_ANIMACAO = {"Nenhuma", "Pulinho (padrão)", "Aparecer devagar", "Deslizar ao trocar de tela"};
    static int animacao(Context c) { return prefs(c).getInt("animacao", 1); }
    static final String[] NOMES_VELOCIDADE = {"Rápida", "Normal", "Lenta"};
    static float velocidade(Context c) { return new float[]{0.6f, 1f, 1.6f}[Math.max(0, Math.min(2, prefs(c).getInt("velocidade", 1)))]; }

    static boolean contador(Context c) { return prefs(c).getBoolean("contador", true); }
    /** 1.4: botões fixos (barra de atalhos no alto e Anterior, Apps, IA, Ajustes, Próxima embaixo). Sem eles, gestos e as ações do título. */
    static boolean botoesFixos(Context c) { return prefs(c).getBoolean("botoes", false); }

    // ---------------------------------------------------------------- 2.11: estilo dos ícones (como no iPhone): normal, claro, escuro, tingido, transparência
    static final String[] NOMES_ICONE_MODO = {"Normal (cada app)", "Claro", "Escuro", "Tingido com uma cor", "Transparência (padrão)"};
    /** 2.31: ícone em cada linha da lista Todos os apps (padrão desligado: a lista abre mais rápido). */
    static boolean gavetaIcones(Context c) { return prefs(c).getBoolean("gaveta_icones", false); }
    static int iconeModo(Context c) { return Math.max(0, Math.min(NOMES_ICONE_MODO.length - 1, prefs(c).getInt("iconeModo", 4))); } // 4 = Transparência (padrão)

    static final String[] NOMES_ICONE_COR = {"Branco suave", "Azul", "Índigo", "Roxo", "Verde", "Rosa", "Âmbar", "Vermelho", "Ciano", "Cinza-claro"};
    private static final int[] ICONE_CORES = {0xFFEFF2F8, 0xFF5B9DFF, 0xFF8A93FF, 0xFFB69CFF, 0xFF6BEA7A, 0xFFFF8FBE, 0xFFFFC43D, 0xFFFF6B6B, 0xFF4DD8FF, 0xFFC7CDD9};
    static int iconeCorIdx(Context c) { return Math.max(0, Math.min(ICONE_CORES.length - 1, prefs(c).getInt("iconeCor", 0))); }
    static int iconeCor(Context c) { return ICONE_CORES[iconeCorIdx(c)]; }

    /**
     * Devolve o ícone no estilo escolhido (modo != 0). Quando o app oferece a camada monocromática temática
     * (Android 13+), vira um glifo limpo (como no iPhone); senão, no modo Transparência faz um efeito universal
     * de "branco suave" pela luminância, e nos outros modos mantém o ícone (só sobre a plaquinha do modo).
     * `moldado` é o ícone já recortado no formato; `original` é o desenho cru (para pegar a camada monocromática).
     */
    static android.graphics.Bitmap iconeEstilo(Context ctx, Drawable original, android.graphics.Bitmap moldado, int t, int forma, int modo, int cor) {
        if (modo == 0 || moldado == null || t <= 0) return moldado;
        int plaquinha, glifo; boolean fosco = false;
        switch (modo) {
            case 1: plaquinha = 0xF5EEF1F7; glifo = 0xFF21252E; break;          // claro: plaquinha clara, glifo escuro
            case 2: plaquinha = 0xF01A1D26; glifo = 0xFFECEFF5; break;          // escuro: plaquinha escura, glifo claro
            case 3: plaquinha = 0xE6191C24; glifo = cor; break;                 // tingido: glifo na cor escolhida
            default: plaquinha = 0x1FFFFFFF; glifo = 0xF2EFF2F8; fosco = true; break; // transparência: branco suave
        }
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(t, t, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        float raio = forma == 1 ? t / 2f : t * 0.3f;
        android.graphics.Path f = new android.graphics.Path();
        if (forma == 1) f.addCircle(t / 2f, t / 2f, t / 2f, android.graphics.Path.Direction.CW);
        else f.addRoundRect(new android.graphics.RectF(0, 0, t, t), raio, raio, android.graphics.Path.Direction.CW);
        c.save();
        c.clipPath(f);
        android.graphics.Paint pl = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        pl.setColor(plaquinha);
        c.drawRect(0, 0, t, t, pl);
        Drawable mono = null;
        if (android.os.Build.VERSION.SDK_INT >= 33 && original instanceof android.graphics.drawable.AdaptiveIconDrawable) {
            try { mono = ((android.graphics.drawable.AdaptiveIconDrawable) original).getMonochrome(); } catch (Exception e) { mono = null; }
        }
        if (mono != null) {
            // glifo temático do app: usa só o alfa dele, pintado na cor do modo
            int extra = Math.round(t * 0.25f);
            android.graphics.Bitmap mk = android.graphics.Bitmap.createBitmap(t, t, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas mc = new android.graphics.Canvas(mk);
            try { mono = mono.mutate(); } catch (Exception e) { /* nada */ }
            mono.setBounds(-extra, -extra, t + extra, t + extra);
            mono.draw(mc);
            android.graphics.Paint pg = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
            pg.setColorFilter(new android.graphics.PorterDuffColorFilter(glifo, android.graphics.PorterDuff.Mode.SRC_IN));
            float ins = t * 0.12f;
            c.drawBitmap(mk, null, new android.graphics.RectF(ins, ins, t - ins, t - ins), pg);
        } else if (fosco) {
            // transparência sem camada temática: branco suave pela luminância (as partes claras do ícone viram branco)
            android.graphics.Paint pi = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
            float[] m = {
                    0, 0, 0, 0, 239,
                    0, 0, 0, 0, 242,
                    0, 0, 0, 0, 248,
                    0.33f, 0.5f, 0.17f, 0, 0};
            pi.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
            pi.setAlpha(230);
            float ins = t * 0.1f;
            c.drawBitmap(moldado, null, new android.graphics.RectF(ins, ins, t - ins, t - ins), pi);
        } else {
            // claro/escuro/tingido sem camada temática: mantém o ícone (dessaturado de leve), sobre a plaquinha
            android.graphics.Paint pi = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
            android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setSaturation(0.65f);
            pi.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
            float ins = t * 0.1f;
            c.drawBitmap(moldado, null, new android.graphics.RectF(ins, ins, t - ins, t - ins), pi);
        }
        c.restore();
        if (fosco) {
            android.graphics.Paint pb = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            pb.setStyle(android.graphics.Paint.Style.STROKE);
            pb.setStrokeWidth(Math.max(1f, t * 0.03f));
            pb.setColor(0x40FFFFFF);
            if (forma == 1) c.drawCircle(t / 2f, t / 2f, t / 2f - pb.getStrokeWidth() / 2, pb);
            else c.drawRoundRect(new android.graphics.RectF(1, 1, t - 1, t - 1), raio, raio, pb);
        }
        return out;
    }

    // ---------------------------------------------------------------- Papel da tela de bloqueio

    static void papelDeBloqueio(Activity a, Uri u) {
        new Thread(() -> {
            String msg;
            try (InputStream in = a.getContentResolver().openInputStream(u)) {
                WallpaperManager.getInstance(a).setStream(in, null, true, WallpaperManager.FLAG_LOCK);
                msg = "Papel da tela de bloqueio trocado.";
            } catch (Exception e) { msg = "Não consegui trocar o papel da tela de bloqueio: " + e.getMessage(); }
            String m = msg;
            new Handler(Looper.getMainLooper()).post(() -> {
                a.getWindow().getDecorView().announceForAccessibility(m);
                AccessibilityManager am = (AccessibilityManager) a.getSystemService(Context.ACCESSIBILITY_SERVICE);
                if (am == null || !am.isEnabled()) android.widget.Toast.makeText(a, m, android.widget.Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    // ---------------------------------------------------------------- Pacote de ícones

    private static final String[] TEMAS = {"org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.teslacoilsw.launcher.THEME",
            "com.gau.go.launcherex.theme", "com.dlto.atom.launcher.THEME", "com.anddoes.launcher.THEME"};

    /** Pacotes de ícones instalados: pacote → nome. */
    static Map<String, String> pacotes(Context c) {
        Map<String, String> r = new LinkedHashMap<>();
        PackageManager pm = c.getPackageManager();
        for (String t : TEMAS) {
            List<ResolveInfo> l;
            try { l = pm.queryIntentActivities(new Intent(t), PackageManager.GET_META_DATA); } catch (Exception e) { continue; }
            for (ResolveInfo ri : l) {
                String p = ri.activityInfo.packageName;
                if (!r.containsKey(p)) r.put(p, String.valueOf(ri.loadLabel(pm)));
            }
        }
        return r;
    }

    static String pacoteEscolhido(Context c) { return prefs(c).getString("pacoteIcones", ""); }

    private static String carregado = null;
    private static Resources recursos;
    private static final Map<String, String> mapa = new HashMap<>();
    private static final Map<String, Integer> ids = new HashMap<>();

    /** O desenho do pacote escolhido para este app, ou null (fica o ícone do próprio app). */
    static synchronized Drawable iconeDoPacote(Context c, ComponentName cn) {
        String p = pacoteEscolhido(c);
        if (p.isEmpty()) return null;
        if (!p.equals(carregado)) carregar(c, p);
        if (recursos == null) return null;
        String nome = mapa.get(cn.getPackageName() + "/" + cn.getClassName());
        if (nome == null) return null;
        Integer id = ids.get(nome);
        if (id == null) { id = recursos.getIdentifier(nome, "drawable", p); ids.put(nome, id); }
        if (id == 0) return null;
        try { return recursos.getDrawable(id, null); } catch (Exception e) { return null; }
    }

    private static void carregar(Context c, String p) {
        carregado = p;
        recursos = null;
        mapa.clear();
        ids.clear();
        try {
            Resources res = c.getPackageManager().getResourcesForApplication(p);
            XmlPullParser x;
            InputStream in = null;
            int id = res.getIdentifier("appfilter", "xml", p);
            if (id != 0) x = res.getXml(id);
            else {
                in = c.createPackageContext(p, 0).getAssets().open("appfilter.xml");
                x = XmlPullParserFactory.newInstance().newPullParser();
                x.setInput(in, "UTF-8");
            }
            int e;
            while ((e = x.next()) != XmlPullParser.END_DOCUMENT) {
                if (e != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
                String comp = x.getAttributeValue(null, "component"), des = x.getAttributeValue(null, "drawable");
                if (comp == null || des == null || !comp.startsWith("ComponentInfo{")) continue;
                String k = comp.substring(14, comp.length() - (comp.endsWith("}") ? 1 : 0));
                int barra = k.indexOf('/');
                if (barra > 0 && barra + 1 < k.length() && k.charAt(barra + 1) == '.') k = k.substring(0, barra + 1) + k.substring(0, barra) + k.substring(barra + 1);
                mapa.put(k, des);
            }
            if (in != null) in.close();
            recursos = res;
        } catch (Exception ex) { recursos = null; }
    }

    static List<String> listaDeNomes(String[] nomes, int atual) {
        List<String> r = new ArrayList<>();
        for (int k = 0; k < nomes.length; k++) r.add(nomes[k] + (k == atual ? " (agora)" : ""));
        return r;
    }

    /** 1.9.1: vidro com brilho em cima e um fio claro na borda (só aparência; o leitor de tela não vê). */
    static android.graphics.drawable.GradientDrawable vidro(int cor, int raio, int borda) {
        int a = (cor >>> 24);
        android.graphics.drawable.GradientDrawable g;
        if (a == 0) { g = new android.graphics.drawable.GradientDrawable(); g.setColor(0); }
        else {
            int r = (cor >> 16) & 255, gr = (cor >> 8) & 255, b = cor & 255;
            int claro = (Math.min(255, a + 24) << 24) | (Math.min(255, r + 28) << 16) | (Math.min(255, gr + 28) << 8) | Math.min(255, b + 36);
            g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{claro, cor});
            if (borda > 0) g.setStroke(borda, 0x30FFFFFF);
        }
        g.setCornerRadius(raio);
        return g;
    }
}

package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.File;

/**
 * 2.14: o avatar da assistente (Ágata), montado peça por peça — bem completo e, acima de tudo, acessível:
 * cada parte é uma lista de opções com nome falado (nada de "arrastar o nariz"), com "Descrever meu avatar" e
 * "Avatar aleatório". Dá para ser uma pessoa (com cabelo, olhos, roupa, profissões como piloto e comissária),
 * uma garota-gato (nekomimi: orelhas de gato) ou um bichinho (um gatinho, no espírito do assistente do Office).
 * Também aceita uma FOTO como avatar (recortada num círculo) para quem enxerga.
 *
 * O desenho é feito em código (Canvas), então não depende de artes externas, escala para qualquer tamanho e
 * aceita uma EMOÇÃO (feliz, surpresa, assustada, triste, pensando, dançando) — isso serve ao painel, à tela Agora
 * e às caras nas notificações.
 */
public final class Avatar {
    private Avatar() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("avatar", Context.MODE_PRIVATE); }

    // ---------------------------------------------------------------- Emoções
    static final int NEUTRO = 0, FELIZ = 1, MUITO_FELIZ = 2, SURPRESA = 3, ASSUSTADA = 4, TRISTE = 5, PENSANDO = 6, PISCANDO = 7;

    // ---------------------------------------------------------------- Opções (nome falado + valor)
    static final String[] TIPOS = {"Pessoa", "Garota-gato (nekomimi)", "Bichinho (gatinho)"};

    static final String[] PELE_NOMES = {"Bem clara", "Clara", "Morena clara", "Morena", "Morena escura", "Negra", "Oliva", "Dourada"};
    static final int[] PELE = {0xFFFDE3D2, 0xFFF6C9A8, 0xFFECB38B, 0xFFD39A6A, 0xFFB07749, 0xFF7A4B2A, 0xFFC9A77C, 0xFFE8B98A};

    static final String[] ROSTO_NOMES = {"Redondo", "Oval", "Coração", "Quadrado"};

    static final String[] CABELO_NOMES = {"Careca", "Curtinho", "Franja", "Médio", "Longo", "Bem longo", "Coque", "Chiquinhas", "Moicano", "Cacheado", "Trança"};

    static final String[] COR_CABELO_NOMES = {"Preto", "Castanho escuro", "Castanho", "Castanho claro", "Loiro", "Ruivo", "Grisalho", "Branco", "Azul", "Rosa", "Roxo", "Verde", "Turquesa", "Vermelho"};
    static final int[] COR_CABELO = {0xFF201A18, 0xFF3B2A20, 0xFF5A3A26, 0xFF8A5A33, 0xFFD9A441, 0xFFB5531F, 0xFF9AA0A6, 0xFFEDEDED, 0xFF3A6EA5, 0xFFE87FB0, 0xFF8A5CC0, 0xFF4CA36A, 0xFF3FB3B0, 0xFFC0392B};

    static final String[] OLHOS_NOMES = {"Castanho", "Preto", "Mel", "Azul", "Verde", "Cinza", "Âmbar", "Roxo"};
    static final int[] OLHOS = {0xFF5A3A26, 0xFF201A18, 0xFF9A6B2F, 0xFF3A6EA5, 0xFF3C8A5A, 0xFF7A8085, 0xFFC7872B, 0xFF7A4FA3};

    static final String[] BOCA_NOMES = {"Sorriso", "Sereno", "Sorriso aberto", "Discreto"};

    static final String[] CAT_COR_NOMES = {"Igual ao cabelo", "Preto", "Branco", "Laranja", "Cinza", "Rosa"};
    static final int[] CAT_COR = {0, 0xFF201A18, 0xFFF2EEE8, 0xFFE08A3C, 0xFF9AA0A6, 0xFFE87FB0};

    static final String[] PROF_NOMES = {"Nenhuma", "Piloto de avião", "Comissária de bordo", "Chef de cozinha", "Enfermagem", "Medicina", "Polícia", "Bombeiro", "Formatura", "Realeza (coroa)", "Flor no cabelo", "Fone de ouvido", "Chapéu de bruxa", "Boina de artista"};

    static final String[] OCULOS_NOMES = {"Sem óculos", "Óculos de grau", "Óculos redondo", "Óculos escuro"};

    static final String[] FUNDO_NOMES = {"Lavanda", "Céu", "Menta", "Pêssego", "Rosa", "Amarelo", "Cinza", "Índigo", "Grafite", "Pôr do sol"};
    static final int[] FUNDO = {0xFFE7E0FB, 0xFFD9ECFB, 0xFFDDF4E6, 0xFFFCE6D6, 0xFFFBE0EC, 0xFFFBF2CF, 0xFFE9ECF0, 0xFF2E2A6E, 0xFF2A2E35, 0xFFF6B48A};

    static final String[] ROUPA_NOMES = {"Índigo", "Vinho", "Verde", "Azul", "Rosa", "Roxo", "Mostarda", "Grafite", "Branco", "Turquesa"};
    static final int[] ROUPA = {0xFF3A3F8F, 0xFF7A2E3A, 0xFF2E6E4A, 0xFF2E6ECC, 0xFFD36A98, 0xFF7A4FA3, 0xFFCB9A2E, 0xFF3A3F45, 0xFFF0F0F2, 0xFF2BA6A0};

    // ---------------------------------------------------------------- Leitura da configuração
    static int tipo(Context c) { return prefs(c).getInt("tipo", 0); }
    static int pele(Context c) { return prefs(c).getInt("pele", 2); }
    static int rosto(Context c) { return prefs(c).getInt("rosto", 1); }
    static int cabelo(Context c) { return prefs(c).getInt("cabelo", 3); }
    static int corCabelo(Context c) { return prefs(c).getInt("corCabelo", 2); }
    static int olhos(Context c) { return prefs(c).getInt("olhos", 0); }
    static int boca(Context c) { return prefs(c).getInt("boca", 0); }
    static int catCor(Context c) { return prefs(c).getInt("catCor", 0); }
    static int oculos(Context c) { return prefs(c).getInt("oculos", 0); }
    static int prof(Context c) { return prefs(c).getInt("prof", 0); }
    static int fundo(Context c) { return prefs(c).getInt("fundo", 0); }
    static int roupa(Context c) { return prefs(c).getInt("roupa", 0); }
    static String foto(Context c) { return prefs(c).getString("foto", ""); }
    static boolean temFoto(Context c) { String f = foto(c); return !f.isEmpty() && new File(f).exists(); }
    static boolean mostrarPainel(Context c) { return prefs(c).getBoolean("noPainel", true); }
    static boolean mostrarAgora(Context c) { return prefs(c).getBoolean("naAgora", true); }
    static boolean caraNasNotificacoes(Context c) { return prefs(c).getInt("notif", 1) == 1; }

    /** Avatar para ser o ícone grande de uma notificação, com a emoção da hora; null se a pessoa desligou as caras. */
    static Bitmap paraNotificacao(Context c, int emocao) {
        if (!caraNasNotificacoes(c)) return null;
        try { return bitmap(c, 128, emocao); } catch (Exception e) { return null; }
    }

    static int get(Context c, String chave, int padrao) { return prefs(c).getInt(chave, padrao); }
    static void set(Context c, String chave, int v) { prefs(c).edit().putInt(chave, v).apply(); MainActivity.recarregar = true; }

    /** Copia a foto escolhida para dentro do app e a usa como avatar. Devolve se deu certo. */
    static boolean salvarFoto(Context c, android.net.Uri u) {
        try {
            File dir = new File(c.getFilesDir(), "avatar");
            dir.mkdirs();
            File f = new File(dir, "foto.jpg");
            java.io.InputStream in = c.getContentResolver().openInputStream(u);
            java.io.OutputStream out = new java.io.FileOutputStream(f);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            in.close();
            out.close();
            prefs(c).edit().putString("foto", f.getAbsolutePath()).apply();
            esquecer();
            MainActivity.recarregar = true;
            return true;
        } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- Descrição falada
    static String descrever(Context c) {
        if (temFoto(c)) return "O avatar é uma foto que você escolheu.";
        int t = tipo(c);
        StringBuilder s = new StringBuilder();
        if (t == 2) {
            s.append("Um gatinho ").append(CAT_COR_NOMES[Math.max(1, catCor(c))].toLowerCase());
            s.append(", de olhos ").append(OLHOS_NOMES[olhos(c)].toLowerCase());
            s.append(", num fundo ").append(FUNDO_NOMES[fundo(c)].toLowerCase()).append(".");
            return s.toString();
        }
        s.append("Uma pessoa de pele ").append(PELE_NOMES[pele(c)].toLowerCase());
        if (cabelo(c) == 0) s.append(", careca");
        else s.append(", cabelo ").append(CABELO_NOMES[cabelo(c)].toLowerCase()).append(" ").append(COR_CABELO_NOMES[corCabelo(c)].toLowerCase());
        s.append(", olhos ").append(OLHOS_NOMES[olhos(c)].toLowerCase());
        if (oculos(c) > 0) s.append(", ").append(OCULOS_NOMES[oculos(c)].toLowerCase());
        if (t == 1) s.append(", com orelhas de gato (").append(CAT_COR_NOMES[catCor(c)].toLowerCase()).append(")");
        if (prof(c) > 0) s.append(", com ").append(PROF_NOMES[prof(c)].toLowerCase());
        s.append(", de roupa ").append(ROUPA_NOMES[roupa(c)].toLowerCase());
        s.append(", num fundo ").append(FUNDO_NOMES[fundo(c)].toLowerCase()).append(".");
        return s.toString();
    }

    static void aleatorio(Context c) {
        java.util.Random r = new java.util.Random();
        SharedPreferences.Editor e = prefs(c).edit();
        int t = r.nextInt(3);
        e.putInt("tipo", t);
        e.putInt("pele", r.nextInt(PELE.length));
        e.putInt("rosto", r.nextInt(ROSTO_NOMES.length));
        e.putInt("cabelo", r.nextInt(CABELO_NOMES.length));
        e.putInt("corCabelo", r.nextInt(COR_CABELO.length));
        e.putInt("olhos", r.nextInt(OLHOS.length));
        e.putInt("boca", r.nextInt(BOCA_NOMES.length));
        e.putInt("catCor", r.nextInt(CAT_COR.length));
        e.putInt("oculos", r.nextInt(OCULOS_NOMES.length));
        e.putInt("prof", r.nextInt(PROF_NOMES.length));
        e.putInt("fundo", r.nextInt(FUNDO.length));
        e.putInt("roupa", r.nextInt(ROUPA.length));
        e.remove("foto");
        e.apply();
        MainActivity.recarregar = true;
    }

    // ---------------------------------------------------------------- Desenho
    private static final java.util.Map<String, Bitmap> CACHE = new java.util.HashMap<>();

    static Bitmap bitmap(Context c, int tam, int emocao) {
        String chave = tam + "|" + emocao + "|" + (temFoto(c) ? "foto:" + foto(c) : config(c));
        synchronized (CACHE) {
            Bitmap b = CACHE.get(chave);
            if (b != null && !b.isRecycled()) return b;
            b = desenhar(c, tam, emocao);
            CACHE.put(chave, b);
            return b;
        }
    }
    static void esquecer() { synchronized (CACHE) { CACHE.clear(); } }

    private static String config(Context c) {
        return tipo(c) + "," + pele(c) + "," + rosto(c) + "," + cabelo(c) + "," + corCabelo(c) + "," + olhos(c) + "," + boca(c)
                + "," + catCor(c) + "," + oculos(c) + "," + prof(c) + "," + fundo(c) + "," + roupa(c);
    }

    private static int corCat(Context c) {
        int k = catCor(c);
        if (k == 0) return COR_CABELO[corCabelo(c)];
        return CAT_COR[k];
    }

    static Bitmap desenhar(Context c, int tam, int emocao) {
        Bitmap bmp = Bitmap.createBitmap(tam, tam, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float S = tam;

        // fundo em círculo
        int corFundo = FUNDO[fundo(c)];
        p.setColor(corFundo);
        cv.drawCircle(S / 2, S / 2, S / 2, p);

        if (temFoto(c)) { foto(cv, c, S, p); return bmp; }

        if (tipo(c) == 2) { gatinho(cv, c, S, p, emocao); return bmp; }
        else pessoa(cv, c, S, p, emocao);
        return bmp;
    }

    // -------- foto recortada no círculo
    private static void foto(Canvas cv, Context c, float S, Paint p) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(foto(c), o);
            int alvo = (int) S;
            int amostra = 1;
            while (o.outWidth / amostra > alvo * 2 || o.outHeight / amostra > alvo * 2) amostra *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = amostra;
            Bitmap src = BitmapFactory.decodeFile(foto(c), o2);
            if (src == null) return;
            int lado = Math.min(src.getWidth(), src.getHeight());
            Bitmap quad = Bitmap.createBitmap(src, (src.getWidth() - lado) / 2, (src.getHeight() - lado) / 2, lado, lado);
            Bitmap esc = Bitmap.createScaledBitmap(quad, (int) S, (int) S, true);
            BitmapShader sh = new BitmapShader(esc, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Paint pf = new Paint(Paint.ANTI_ALIAS_FLAG);
            pf.setShader(sh);
            cv.drawCircle(S / 2, S / 2, S / 2, pf);
        } catch (Exception e) { /* se falhar, fica só o fundo */ }
    }

    // -------- pessoa / garota-gato
    private static void pessoa(Canvas cv, Context c, float S, Paint p, int emo) {
        float cx = S / 2, cyRosto = S * 0.46f;
        int cPele = PELE[pele(c)];
        int cCab = COR_CABELO[corCabelo(c)];

        // ombros/roupa
        p.setColor(ROUPA[roupa(c)]);
        RectF ombros = new RectF(S * 0.14f, S * 0.80f, S * 0.86f, S * 1.18f);
        cv.drawRoundRect(ombros, S * 0.22f, S * 0.22f, p);
        p.setColor(escurecer(ROUPA[roupa(c)], 0.85f));
        cv.drawRoundRect(new RectF(S * 0.40f, S * 0.80f, S * 0.60f, S * 0.90f), S * 0.04f, S * 0.04f, p); // gola

        // cabelo de trás (volume)
        desenharCabeloTras(cv, c, S, p, cx, cyRosto, cCab);

        // rosto
        p.setColor(cPele);
        float rw = S * 0.30f, rh = S * 0.34f;
        int fr = rosto(c);
        if (fr == 3) { // quadrado
            cv.drawRoundRect(new RectF(cx - rw, cyRosto - rh, cx + rw, cyRosto + rh), S * 0.10f, S * 0.10f, p);
        } else {
            float ew = fr == 0 ? rw * 1.06f : rw; // redondo mais largo
            float eh = fr == 1 ? rh * 1.04f : rh; // oval mais alto
            cv.drawOval(new RectF(cx - ew, cyRosto - eh, cx + ew, cyRosto + eh * (fr == 2 ? 1.12f : 1f)), p);
            if (fr == 2) { // coração: queixo mais fino
                Path q = new Path();
                q.moveTo(cx - ew * 0.7f, cyRosto + eh * 0.5f);
                q.lineTo(cx, cyRosto + eh * 1.18f);
                q.lineTo(cx + ew * 0.7f, cyRosto + eh * 0.5f);
                q.close();
                cv.drawPath(q, p);
            }
        }
        // orelhas humanas
        p.setColor(cPele);
        cv.drawCircle(cx - rw * 0.98f, cyRosto + rh * 0.08f, S * 0.045f, p);
        cv.drawCircle(cx + rw * 0.98f, cyRosto + rh * 0.08f, S * 0.045f, p);

        // bochecha rosada de leve
        p.setColor(0x33E06A82);
        cv.drawCircle(cx - rw * 0.55f, cyRosto + rh * 0.30f, S * 0.045f, p);
        cv.drawCircle(cx + rw * 0.55f, cyRosto + rh * 0.30f, S * 0.045f, p);

        // olhos
        float olhoY = cyRosto + rh * 0.02f, dx = rw * 0.42f, olhoR = S * 0.052f;
        desenharOlhos(cv, S, p, cx, olhoY, dx, olhoR, OLHOS[olhos(c)], emo);
        // sobrancelhas
        desenharSobrancelhas(cv, S, p, cx, olhoY - rh * 0.28f, dx, cCab, emo);
        // nariz
        p.setColor(escurecer(cPele, 0.85f));
        p.setStrokeWidth(S * 0.012f);
        p.setStyle(Paint.Style.STROKE);
        cv.drawLine(cx, olhoY + rh * 0.12f, cx - S * 0.02f, olhoY + rh * 0.26f, p);
        p.setStyle(Paint.Style.FILL);
        // boca
        desenharBoca(cv, S, p, cx, cyRosto + rh * 0.55f, rw, emo, boca(c));

        // cabelo da frente (franja etc.)
        desenharCabeloFrente(cv, c, S, p, cx, cyRosto, rw, rh, cCab);

        // orelhas de gato (nekomimi) por cima do cabelo, para aparecerem
        if (tipo(c) == 1) orelhasGato(cv, c, S, p, cx, cyRosto);

        // óculos
        if (oculos(c) > 0) desenharOculos(cv, S, p, cx, olhoY, dx, olhoR, oculos(c));

        // profissão (chapéu/acessório)
        if (prof(c) > 0) profissao(cv, c, S, p, cx, cyRosto, rw, rh);
    }

    private static void orelhasGato(Canvas cv, Context c, float S, Paint p, float cx, float cy) {
        int cor = corCat(c);
        p.setColor(cor);
        float topo = cy - S * 0.30f;
        tri(cv, p, cx - S * 0.22f, topo, S * 0.12f, S * 0.16f);
        tri(cv, p, cx + S * 0.22f, topo, S * 0.12f, S * 0.16f);
        p.setColor(0x66FFB6C1); // interior rosado
        tri(cv, p, cx - S * 0.22f, topo + S * 0.03f, S * 0.06f, S * 0.09f);
        tri(cv, p, cx + S * 0.22f, topo + S * 0.03f, S * 0.06f, S * 0.09f);
    }

    private static void tri(Canvas cv, Paint p, float cx, float baseY, float meiaLargura, float altura) {
        Path t = new Path();
        t.moveTo(cx - meiaLargura, baseY);
        t.lineTo(cx, baseY - altura);
        t.lineTo(cx + meiaLargura, baseY);
        t.close();
        cv.drawPath(t, p);
    }

    private static void desenharCabeloTras(Canvas cv, Context c, float S, Paint p, float cx, float cy, int cor) {
        int est = cabelo(c);
        if (est == 0) return; // careca
        p.setColor(cor);
        float w = S * 0.36f;
        if (est == 4 || est == 5 || est == 10) { // longo / bem longo / trança
            float h = est == 5 ? S * 0.52f : S * 0.42f;
            cv.drawRoundRect(new RectF(cx - w, cy - S * 0.30f, cx + w, cy + h), w, w * 0.6f, p);
        } else if (est >= 1) {
            cv.drawCircle(cx, cy - S * 0.08f, w, p); // volume geral atrás
        }
    }

    private static void desenharCabeloFrente(Canvas cv, Context c, float S, Paint p, float cx, float cy, float rw, float rh, int cor) {
        int est = cabelo(c);
        if (est == 0) return;
        p.setColor(cor);
        float topo = cy - rh * 0.98f;
        switch (est) {
            case 8: { // moicano
                cv.drawRoundRect(new RectF(cx - S * 0.05f, cy - rh * 1.35f, cx + S * 0.05f, cy - rh * 0.3f), S * 0.03f, S * 0.03f, p);
                return;
            }
            case 6: // coque
                cv.drawCircle(cx, cy - rh * 1.15f, S * 0.08f, p);
                break;
            case 7: // chiquinhas
                cv.drawCircle(cx - rw * 1.05f, cy - rh * 0.5f, S * 0.09f, p);
                cv.drawCircle(cx + rw * 1.05f, cy - rh * 0.5f, S * 0.09f, p);
                break;
            default:
                break;
        }
        // calota/franja por cima da testa
        Path fr = new Path();
        fr.moveTo(cx - rw * 1.05f, cy - rh * 0.1f);
        fr.lineTo(cx - rw * 1.05f, topo);
        fr.quadTo(cx, cy - rh * 1.45f, cx + rw * 1.05f, topo);
        fr.lineTo(cx + rw * 1.05f, cy - rh * 0.1f);
        // recorte da franja (onda)
        if (est == 2) { // franja reta mais baixa
            fr.quadTo(cx + rw * 0.5f, cy - rh * 0.35f, cx, cy - rh * 0.42f);
            fr.quadTo(cx - rw * 0.5f, cy - rh * 0.35f, cx - rw * 1.05f, cy - rh * 0.1f);
        } else {
            fr.quadTo(cx + rw * 0.4f, cy - rh * 0.62f, cx - S * 0.02f, cy - rh * 0.55f);
            fr.quadTo(cx - rw * 0.55f, cy - rh * 0.5f, cx - rw * 1.05f, cy - rh * 0.1f);
        }
        fr.close();
        cv.drawPath(fr, p);
    }

    private static void desenharOlhos(Canvas cv, float S, Paint p, float cx, float y, float dx, float r, int corIris, int emo) {
        float escalaY = 1f;
        boolean fechado = false;
        if (emo == SURPRESA || emo == ASSUSTADA || emo == MUITO_FELIZ) escalaY = 1.35f;
        if (emo == PISCANDO) fechado = true;
        for (int lado = -1; lado <= 1; lado += 2) {
            float ox = cx + lado * dx;
            if (fechado) {
                p.setColor(0xFF3A2E2A);
                p.setStrokeWidth(S * 0.012f);
                p.setStyle(Paint.Style.STROKE);
                cv.drawArc(new RectF(ox - r, y - r, ox + r, y + r), 20, 140, false, p);
                p.setStyle(Paint.Style.FILL);
                continue;
            }
            // branco
            p.setColor(0xFFFFFFFF);
            cv.drawOval(new RectF(ox - r, y - r * escalaY, ox + r, y + r * escalaY), p);
            // íris
            float ir = r * 0.68f;
            float py = emo == TRISTE ? y + r * 0.2f : (emo == PENSANDO ? y - r * 0.1f : y);
            float px = emo == PENSANDO ? ox + lado * r * 0.25f : ox;
            p.setColor(corIris);
            cv.drawCircle(px, py, ir, p);
            // pupila
            p.setColor(0xFF15100E);
            cv.drawCircle(px, py, ir * 0.5f, p);
            // brilho
            p.setColor(0xFFFFFFFF);
            cv.drawCircle(px - ir * 0.3f, py - ir * 0.3f, ir * 0.22f, p);
        }
    }

    private static void desenharSobrancelhas(Canvas cv, float S, Paint p, float cx, float y, float dx, int cor, int emo) {
        p.setColor(cor);
        p.setStrokeWidth(S * 0.018f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStyle(Paint.Style.STROKE);
        float w = S * 0.06f;
        for (int lado = -1; lado <= 1; lado += 2) {
            float ox = cx + lado * dx;
            float inclina = 0;
            if (emo == TRISTE) inclina = lado * S * 0.02f;
            else if (emo == ASSUSTADA) inclina = lado * S * 0.025f;
            else if (emo == SURPRESA) y -= S * 0.015f;
            cv.drawLine(ox - w, y + inclina, ox + w, y - inclina * 0.3f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void desenharBoca(Canvas cv, float S, Paint p, float cx, float y, float rw, int emo, int bocaEstilo) {
        p.setColor(0xFF9B4A52);
        p.setStrokeWidth(S * 0.018f);
        p.setStrokeCap(Paint.Cap.ROUND);
        float w = rw * 0.5f;
        boolean aberta = emo == SURPRESA || emo == ASSUSTADA || emo == MUITO_FELIZ || bocaEstilo == 2;
        if (aberta) {
            p.setStyle(Paint.Style.FILL);
            if (emo == SURPRESA || emo == ASSUSTADA) cv.drawOval(new RectF(cx - w * 0.4f, y - S * 0.01f, cx + w * 0.4f, y + S * 0.06f), p);
            else { // sorrisão
                Path s = new Path();
                s.moveTo(cx - w, y);
                s.quadTo(cx, y + S * 0.09f, cx + w, y);
                s.quadTo(cx, y + S * 0.03f, cx - w, y);
                s.close();
                cv.drawPath(s, p);
            }
            p.setStyle(Paint.Style.FILL);
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        float curva = S * 0.05f;
        if (emo == TRISTE) curva = -S * 0.045f;
        else if (bocaEstilo == 1) curva = S * 0.015f; // sereno
        else if (bocaEstilo == 3) curva = S * 0.025f; // discreto
        Path m = new Path();
        m.moveTo(cx - w, y);
        m.quadTo(cx, y + curva, cx + w, y);
        cv.drawPath(m, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void desenharOculos(Canvas cv, float S, Paint p, float cx, float y, float dx, float r, int tipo) {
        if (tipo == 3) p.setColor(0xDD202020); else p.setColor(0xFF2A2A2A);
        p.setStrokeWidth(S * 0.014f);
        boolean escuro = tipo == 3;
        for (int lado = -1; lado <= 1; lado += 2) {
            float ox = cx + lado * dx;
            if (escuro) { p.setStyle(Paint.Style.FILL); }
            else p.setStyle(Paint.Style.STROKE);
            if (tipo == 2) cv.drawCircle(ox, y, r * 1.15f, p);
            else cv.drawRoundRect(new RectF(ox - r * 1.2f, y - r, ox + r * 1.2f, y + r), r * 0.3f, r * 0.3f, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setColor(escuro ? 0xDD202020 : 0xFF2A2A2A);
        cv.drawLine(cx - dx + r, y, cx + dx - r, y, p); // ponte
        p.setStyle(Paint.Style.FILL);
    }

    private static void profissao(Canvas cv, Context c, float S, Paint p, float cx, float cy, float rw, float rh) {
        float topo = cy - rh * 1.0f;
        switch (prof(c)) {
            case 1: case 6: { // quepe de piloto / policial
                int base = prof(c) == 1 ? 0xFF1C2A4A : 0xFF263142;
                p.setColor(base);
                cv.drawRoundRect(new RectF(cx - rw * 1.1f, topo - S * 0.02f, cx + rw * 1.1f, topo + S * 0.08f), S * 0.02f, S * 0.02f, p);
                p.setColor(base);
                cv.drawRoundRect(new RectF(cx - rw * 1.3f, topo + S * 0.06f, cx + rw * 1.3f, topo + S * 0.11f), S * 0.02f, S * 0.02f, p); // aba
                p.setColor(0xFFF2C94C); // emblema dourado
                cv.drawCircle(cx, topo + S * 0.03f, S * 0.028f, p);
                break;
            }
            case 2: { // comissária: lenço no pescoço + chapeuzinho
                p.setColor(0xFFB23A48);
                tri(cv, p, cx, cy + rh * 1.2f, S * 0.09f, S * 0.07f); // lenço
                p.setColor(0xFF1C2A4A);
                cv.drawRoundRect(new RectF(cx - rw * 0.55f, topo - S * 0.01f, cx + rw * 0.55f, topo + S * 0.06f), S * 0.03f, S * 0.03f, p); // chapéu lateral
                p.setColor(0xFFB23A48);
                cv.drawCircle(cx + rw * 0.4f, topo + S * 0.025f, S * 0.016f, p);
                break;
            }
            case 3: { // chef: toque branca
                p.setColor(0xFFFFFFFF);
                cv.drawRoundRect(new RectF(cx - rw * 0.7f, topo - S * 0.02f, cx + rw * 0.7f, topo + S * 0.08f), S * 0.02f, S * 0.02f, p); // faixa
                cv.drawCircle(cx - rw * 0.4f, topo - S * 0.06f, S * 0.07f, p);
                cv.drawCircle(cx + rw * 0.4f, topo - S * 0.06f, S * 0.07f, p);
                cv.drawCircle(cx, topo - S * 0.09f, S * 0.08f, p);
                break;
            }
            case 4: case 5: { // enfermagem / medicina: touca branca com cruz
                p.setColor(0xFFFFFFFF);
                cv.drawRoundRect(new RectF(cx - rw * 0.9f, topo - S * 0.01f, cx + rw * 0.9f, topo + S * 0.07f), S * 0.02f, S * 0.02f, p);
                p.setColor(0xFFCB2B3A);
                cv.drawRect(cx - S * 0.006f, topo - S * 0.005f, cx + S * 0.006f, topo + S * 0.045f, p);
                cv.drawRect(cx - S * 0.02f, topo + S * 0.014f, cx + S * 0.02f, topo + S * 0.026f, p);
                break;
            }
            case 7: { // bombeiro: capacete
                p.setColor(0xFFC0392B);
                cv.drawArc(new RectF(cx - rw * 1.1f, topo - S * 0.04f, cx + rw * 1.1f, topo + S * 0.12f), 180, 180, true, p);
                cv.drawRoundRect(new RectF(cx - rw * 1.25f, topo + S * 0.06f, cx + rw * 1.25f, topo + S * 0.11f), S * 0.02f, S * 0.02f, p);
                break;
            }
            case 8: { // formatura: capelo
                p.setColor(0xFF20242C);
                cv.drawRect(cx - rw * 1.2f, topo, cx + rw * 1.2f, topo + S * 0.03f, p);
                cv.drawRoundRect(new RectF(cx - rw * 0.8f, topo - S * 0.04f, cx + rw * 0.8f, topo + S * 0.01f), S * 0.01f, S * 0.01f, p);
                p.setColor(0xFFF2C94C);
                cv.drawCircle(cx + rw * 0.9f, topo + S * 0.01f, S * 0.012f, p);
                break;
            }
            case 9: { // coroa
                p.setColor(0xFFF2C94C);
                Path k = new Path();
                k.moveTo(cx - rw * 0.8f, topo + S * 0.06f);
                k.lineTo(cx - rw * 0.8f, topo - S * 0.02f);
                k.lineTo(cx - rw * 0.4f, topo + S * 0.03f);
                k.lineTo(cx, topo - S * 0.05f);
                k.lineTo(cx + rw * 0.4f, topo + S * 0.03f);
                k.lineTo(cx + rw * 0.8f, topo - S * 0.02f);
                k.lineTo(cx + rw * 0.8f, topo + S * 0.06f);
                k.close();
                cv.drawPath(k, p);
                break;
            }
            case 10: { // flor no cabelo
                int[] petala = {0xFFE87FB0, 0xFFF2C94C};
                float fx = cx + rw * 0.85f, fy = cy - rh * 0.75f;
                p.setColor(petala[0]);
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI * 2 * i / 5;
                    cv.drawCircle(fx + (float) Math.cos(a) * S * 0.03f, fy + (float) Math.sin(a) * S * 0.03f, S * 0.022f, p);
                }
                p.setColor(petala[1]);
                cv.drawCircle(fx, fy, S * 0.02f, p);
                break;
            }
            case 11: { // fone de ouvido
                p.setColor(0xFF2A2E35);
                p.setStrokeWidth(S * 0.02f);
                p.setStyle(Paint.Style.STROKE);
                cv.drawArc(new RectF(cx - rw * 1.15f, cy - rh * 1.1f, cx + rw * 1.15f, cy + rh * 0.2f), 200, 140, false, p);
                p.setStyle(Paint.Style.FILL);
                cv.drawRoundRect(new RectF(cx - rw * 1.2f, cy - rh * 0.1f, cx - rw * 0.95f, cy + rh * 0.3f), S * 0.02f, S * 0.02f, p);
                cv.drawRoundRect(new RectF(cx + rw * 0.95f, cy - rh * 0.1f, cx + rw * 1.2f, cy + rh * 0.3f), S * 0.02f, S * 0.02f, p);
                break;
            }
            case 12: { // chapéu de bruxa
                p.setColor(0xFF3A2E5A);
                tri(cv, p, cx, topo + S * 0.04f, rw * 0.6f, S * 0.22f);
                cv.drawRoundRect(new RectF(cx - rw * 1.25f, topo + S * 0.02f, cx + rw * 1.25f, topo + S * 0.07f), S * 0.03f, S * 0.03f, p);
                p.setColor(0xFFF2C94C);
                cv.drawRoundRect(new RectF(cx - rw * 0.55f, topo - S * 0.005f, cx + rw * 0.55f, topo + S * 0.03f), S * 0.01f, S * 0.01f, p);
                break;
            }
            case 13: { // boina de artista
                p.setColor(0xFF2E2E2E);
                cv.drawOval(new RectF(cx - rw * 0.9f, topo - S * 0.03f, cx + rw * 0.6f, topo + S * 0.06f), p);
                cv.drawCircle(cx + rw * 0.6f, topo - S * 0.04f, S * 0.02f, p);
                break;
            }
        }
    }

    // -------- bichinho (gatinho, no espírito do assistente do Office)
    private static void gatinho(Canvas cv, Context c, float S, Paint p, int emo) {
        float cx = S / 2, cy = S * 0.52f;
        int cor = corCat(c) == 0 ? CAT_COR[3] : corCat(c);
        if (catCor(c) == 0) cor = CAT_COR[3]; // sem "igual ao cabelo" num gato puro: laranja
        // orelhas
        p.setColor(cor);
        tri(cv, p, cx - S * 0.22f, cy - S * 0.20f, S * 0.11f, S * 0.15f);
        tri(cv, p, cx + S * 0.22f, cy - S * 0.20f, S * 0.11f, S * 0.15f);
        p.setColor(0x66FFB6C1);
        tri(cv, p, cx - S * 0.22f, cy - S * 0.18f, S * 0.05f, S * 0.08f);
        tri(cv, p, cx + S * 0.22f, cy - S * 0.18f, S * 0.05f, S * 0.08f);
        // cabeça
        p.setColor(cor);
        cv.drawCircle(cx, cy, S * 0.30f, p);
        // focinho claro
        p.setColor(0x55FFFFFF);
        cv.drawOval(new RectF(cx - S * 0.16f, cy + S * 0.02f, cx + S * 0.16f, cy + S * 0.24f), p);
        // olhos
        float olhoY = cy, dx = S * 0.13f, r = S * 0.055f;
        desenharOlhos(cv, S, p, cx, olhoY, dx, r, OLHOS[olhos(c)], emo);
        // nariz
        p.setColor(0xFFE0788A);
        tri(cv, p, cx, cy + S * 0.11f, S * 0.025f, S * 0.03f);
        // boca de gato (duas curvas)
        p.setColor(0xFF6A4A3A);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(S * 0.012f);
        float by = cy + S * 0.12f;
        cv.drawArc(new RectF(cx - S * 0.07f, by, cx, by + S * 0.05f), 300, 120, false, p);
        cv.drawArc(new RectF(cx, by, cx + S * 0.07f, by + S * 0.05f), 120, 120, false, p);
        // bigodes
        p.setStrokeWidth(S * 0.008f);
        p.setColor(0x99FFFFFF);
        for (int i = -1; i <= 1; i++) {
            float yy = cy + S * 0.08f + i * S * 0.03f;
            cv.drawLine(cx - S * 0.12f, yy, cx - S * 0.30f, yy - i * S * 0.015f, p);
            cv.drawLine(cx + S * 0.12f, yy, cx + S * 0.30f, yy - i * S * 0.015f, p);
        }
        p.setStyle(Paint.Style.FILL);
        // profissão também cabe num gatinho (chapéu)
        if (prof(c) > 0) profissao(cv, c, S, p, cx, cy, S * 0.30f, S * 0.30f);
    }

    // ---------------------------------------------------------------- Animações
    /** Respiração sutil, para o avatar parecer vivo (não incomoda o leitor de tela: é só visual). */
    static void respira(android.view.View v) {
        try {
            android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(v, "scaleX", 1f, 1.05f, 1f);
            android.animation.ObjectAnimator b = android.animation.ObjectAnimator.ofFloat(v, "scaleY", 1f, 1.05f, 1f);
            a.setDuration(2800); b.setDuration(2800);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            b.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            a.start(); b.start();
        } catch (Exception e) { /* sem animação */ }
    }

    /** Dancinha de comemoração (sucesso, ou ao tocar no avatar). */
    static void danca(android.view.View v) {
        try {
            float d = v.getResources().getDisplayMetrics().density;
            android.animation.ObjectAnimator r = android.animation.ObjectAnimator.ofFloat(v, "rotation", 0, -13, 13, -9, 9, 0);
            android.animation.ObjectAnimator t = android.animation.ObjectAnimator.ofFloat(v, "translationY", 0, -14 * d, 0, -9 * d, 0);
            r.setDuration(750); t.setDuration(750);
            r.start(); t.start();
        } catch (Exception e) { /* sem animação */ }
    }

    // ---------------------------------------------------------------- util
    private static int escurecer(int cor, float f) {
        int r = (int) (Color.red(cor) * f), g = (int) (Color.green(cor) * f), b = (int) (Color.blue(cor) * f);
        return Color.rgb(Math.min(255, r), Math.min(255, g), Math.min(255, b));
    }
}

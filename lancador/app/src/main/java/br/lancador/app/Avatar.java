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

    // Perfil de avatar ativo: "avatar" é o normal (tela inicial); "avatar_ausente" é o do Modo ausente.
    // Troca-se com usarPerfil(...) só na thread principal (desenho e edição), restaurando logo em seguida.
    static volatile String perfil = "avatar";
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(perfil, Context.MODE_PRIVATE); }

    /** Troca o perfil ativo (limpa o cache de bitmaps). Use e restaure para "avatar" na mesma thread. */
    static void usarPerfil(String p) { if (!perfil.equals(p)) { perfil = p; esquecer(); } }

    // 2.22: liga/desliga único do avatar visual inteiro, global (vale para os dois perfis, "avatar" e "avatar_ausente").
    // A irmã da pessoa achou o avatar estranho; com isto a Ágata funciona sem rosto nenhum (no painel, na tela Agora
    // e nas caras das notificações) até a pessoa quiser mexer. Guardado num prefs fixo para não depender do perfil.
    static boolean mostrar(Context c) { return c.getSharedPreferences("avatar-geral", Context.MODE_PRIVATE).getBoolean("mostrar", true); }
    static void mostrar(Context c, boolean v) { c.getSharedPreferences("avatar-geral", Context.MODE_PRIVATE).edit().putBoolean("mostrar", v).apply(); esquecer(); MainActivity.recarregar = true; }

    /** Desenha o avatar de um perfil (p.ex. "avatar_ausente") para notificação, sem mexer no perfil atual fora daqui. */
    static Bitmap paraNotificacaoDoPerfil(Context c, String p, int emocao) {
        if (!mostrar(c)) return null;
        synchronized (CACHE) {
            String antes = perfil;
            try { usarPerfil(p); return bitmap(c, 128, emocao); }
            catch (Exception e) { return null; }
            finally { usarPerfil(antes); }
        }
    }

    // ---------------------------------------------------------------- Emoções
    static final int NEUTRO = 0, FELIZ = 1, MUITO_FELIZ = 2, SURPRESA = 3, ASSUSTADA = 4, TRISTE = 5, PENSANDO = 6, PISCANDO = 7;

    // ---------------------------------------------------------------- Opções (nome falado + valor)
    static final String[] TIPOS = {"Pessoa", "Garota-bicho (orelhas)", "Bichinho (animal)"};

    // qual animal, quando o tipo é "Bichinho"
    static final String[] BICHO_NOMES = {"Gatinho", "Cachorrinho", "Coruja", "Águia", "Raposa", "Coelho"};
    // orelhas da "garota-bicho" (nekomimi e companhia)
    static final String[] ORELHA_NOMES = {"De gato (nekomimi)", "De raposa", "De coelho", "De cachorro"};

    static final String[] PELE_NOMES = {"Bem clara", "Clara", "Morena clara", "Morena", "Morena escura", "Negra", "Oliva", "Dourada"};
    static final int[] PELE = {0xFFFDE3D2, 0xFFF6C9A8, 0xFFECB38B, 0xFFD39A6A, 0xFFB07749, 0xFF7A4B2A, 0xFFC9A77C, 0xFFE8B98A};

    static final String[] ROSTO_NOMES = {"Redondo", "Oval", "Coração", "Quadrado"};

    static final String[] CABELO_NOMES = {"Careca", "Curtinho", "Franja", "Médio", "Longo", "Bem longo", "Coque", "Chiquinhas", "Moicano", "Cacheado", "Trança",
            "Espetado", "Rocker (repicado longo)", "Rabo de cavalo", "Dois coques (K-pop)", "Franjão K-pop"};

    static final String[] COR_CABELO_NOMES = {"Preto", "Castanho escuro", "Castanho", "Castanho claro", "Loiro", "Ruivo", "Grisalho", "Branco", "Azul", "Rosa", "Roxo", "Verde", "Turquesa", "Vermelho"};
    static final int[] COR_CABELO = {0xFF201A18, 0xFF3B2A20, 0xFF5A3A26, 0xFF8A5A33, 0xFFD9A441, 0xFFB5531F, 0xFF9AA0A6, 0xFFEDEDED, 0xFF3A6EA5, 0xFFE87FB0, 0xFF8A5CC0, 0xFF4CA36A, 0xFF3FB3B0, 0xFFC0392B};

    static final String[] OLHOS_NOMES = {"Castanho", "Preto", "Mel", "Azul", "Verde", "Cinza", "Âmbar", "Roxo", "Vermelho", "Rosa", "Branco", "Dourado"};
    static final int[] OLHOS = {0xFF5A3A26, 0xFF201A18, 0xFF9A6B2F, 0xFF3A6EA5, 0xFF3C8A5A, 0xFF7A8085, 0xFFC7872B, 0xFF7A4FA3, 0xFFB01B2E, 0xFFE87FB0, 0xFFD8DDE2, 0xFFE0B13A};

    static final String[] BOCA_NOMES = {"Sorriso", "Sereno", "Sorriso aberto", "Discreto"};

    static final String[] CAT_COR_NOMES = {"Igual ao cabelo", "Preto", "Branco", "Laranja", "Cinza", "Rosa"};
    static final int[] CAT_COR = {0, 0xFF201A18, 0xFFF2EEE8, 0xFFE08A3C, 0xFF9AA0A6, 0xFFE87FB0};

    static final String[] PROF_NOMES = {"Nenhuma", "Piloto de avião", "Comissária de bordo", "Chef de cozinha", "Enfermagem", "Medicina", "Polícia", "Bombeiro", "Formatura", "Realeza (coroa)", "Flor no cabelo", "Fone de ouvido", "Chapéu de bruxa", "Boina de artista"};

    static final String[] OCULOS_NOMES = {"Sem óculos", "Óculos de grau", "Óculos redondo", "Óculos escuro"};

    static final String[] FUNDO_NOMES = {"Lavanda", "Céu", "Menta", "Pêssego", "Rosa", "Amarelo", "Cinza", "Índigo", "Grafite", "Pôr do sol"};
    static final int[] FUNDO = {0xFFE7E0FB, 0xFFD9ECFB, 0xFFDDF4E6, 0xFFFCE6D6, 0xFFFBE0EC, 0xFFFBF2CF, 0xFFE9ECF0, 0xFF2E2A6E, 0xFF2A2E35, 0xFFF6B48A};

    static final String[] ROUPA_NOMES = {"Índigo", "Vinho", "Verde", "Azul", "Rosa", "Roxo", "Mostarda", "Grafite", "Branco", "Turquesa", "Preto", "Couro preto", "Vermelho", "Preto e dourado"};
    static final int[] ROUPA = {0xFF3A3F8F, 0xFF7A2E3A, 0xFF2E6E4A, 0xFF2E6ECC, 0xFFD36A98, 0xFF7A4FA3, 0xFFCB9A2E, 0xFF3A3F45, 0xFFF0F0F2, 0xFF2BA6A0, 0xFF1C1C22, 0xFF26222A, 0xFFB02A33, 0xFF201A18};

    // Estilo/tema: ajusta maquiagem, acessórios e às vezes a pele. Em cima do resto.
    static final String[] ESTILO_NOMES = {"Nenhum", "Rockeira", "K-pop", "Gótica", "Vampira", "Fantasma", "Fada", "Punk", "Princesa", "Cyber"};
    // Marcas no rosto (tatuagem/pintura/sardas)
    static final String[] MARCA_NOMES = {"Nenhuma", "Sardas", "Estrela na bochecha", "Coração na bochecha", "Pintura de guerra", "Lágrima gótica", "Raio", "Bolinhas (sonho)"};
    // Maquiagem
    static final String[] MAQ_NOMES = {"Nenhuma", "Batom", "Delineado", "Sombra colorida", "Blush forte", "Glitter", "Batom escuro"};
    // Joias (brincos e piercings)
    static final String[] JOIA_NOMES = {"Nenhuma", "Brinco de argola", "Brinco de estrela", "Piercing no nariz", "Piercing na sobrancelha", "Brinco comprido"};

    // ---------------------------------------------------------------- Leitura da configuração
    static int tipo(Context c) { return prefs(c).getInt("tipo", 0); }
    static int bicho(Context c) { return prefs(c).getInt("bicho", 0); }
    static int orelha(Context c) { return prefs(c).getInt("orelha", 0); }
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
    static int estilo(Context c) { return prefs(c).getInt("estilo", 0); }
    static int marca(Context c) { return prefs(c).getInt("marca", 0); }
    static int maquiagem(Context c) { return prefs(c).getInt("maquiagem", 0); }
    static int joia(Context c) { return prefs(c).getInt("joia", 0); }
    static String foto(Context c) { return prefs(c).getString("foto", ""); }
    static boolean temFoto(Context c) { String f = foto(c); return !f.isEmpty() && new File(f).exists(); }
    /** Qual caráter de som combina com o bichinho escolhido (usado por Sons quando o caráter é "auto"). */
    static String somDoBicho(Context c) {
        switch (prefs(c).getInt("bicho", 0)) {
            case 1: return "cachorro";
            case 2: return "coruja";
            case 3: return "passaro"; // águia: grito agudo, no caráter do passarinho
            case 4: return "gato";    // raposa: mia/ganido parecido
            case 5: return "voz";     // coelho: vozinha fofa
            default: return "gato";   // gatinho
        }
    }

    static boolean mostrarPainel(Context c) { return mostrar(c) && prefs(c).getBoolean("noPainel", true); }
    static boolean mostrarAgora(Context c) { return mostrar(c) && prefs(c).getBoolean("naAgora", true); }
    static boolean caraNasNotificacoes(Context c) { return mostrar(c) && prefs(c).getInt("notif", 1) == 1; }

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
            String[] art = {"Um gatinho", "Um cachorrinho", "Uma coruja", "Uma águia", "Uma raposa", "Um coelho"};
            int bi = bicho(c);
            s.append(art[bi]);
            if (bi == 0 || bi == 1 || bi == 4) s.append(" ").append(CAT_COR_NOMES[Math.max(1, catCor(c))].toLowerCase());
            s.append(", de olhos ").append(OLHOS_NOMES[olhos(c)].toLowerCase());
            s.append(", num fundo ").append(FUNDO_NOMES[fundo(c)].toLowerCase()).append(".");
            return s.toString();
        }
        s.append("Uma pessoa de pele ").append(PELE_NOMES[pele(c)].toLowerCase());
        if (cabelo(c) == 0) s.append(", careca");
        else s.append(", cabelo ").append(CABELO_NOMES[cabelo(c)].toLowerCase()).append(" ").append(COR_CABELO_NOMES[corCabelo(c)].toLowerCase());
        s.append(", olhos ").append(OLHOS_NOMES[olhos(c)].toLowerCase());
        if (oculos(c) > 0) s.append(", ").append(OCULOS_NOMES[oculos(c)].toLowerCase());
        if (t == 1) s.append(", com orelhas ").append(ORELHA_NOMES[orelha(c)].toLowerCase().replace("de ", "").replace(" (nekomimi)", "")).append(" (").append(CAT_COR_NOMES[catCor(c)].toLowerCase()).append(")");
        if (estilo(c) > 0) s.append(", estilo ").append(ESTILO_NOMES[estilo(c)].toLowerCase());
        if (maquiagem(c) > 0) s.append(", com ").append(MAQ_NOMES[maquiagem(c)].toLowerCase());
        if (marca(c) > 0) s.append(", ").append(MARCA_NOMES[marca(c)].toLowerCase());
        if (joia(c) > 0) s.append(", ").append(JOIA_NOMES[joia(c)].toLowerCase());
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
        e.putInt("bicho", r.nextInt(BICHO_NOMES.length));
        e.putInt("orelha", r.nextInt(ORELHA_NOMES.length));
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
        e.putInt("estilo", r.nextInt(ESTILO_NOMES.length));
        e.putInt("marca", r.nextInt(MARCA_NOMES.length));
        e.putInt("maquiagem", r.nextInt(MAQ_NOMES.length));
        e.putInt("joia", r.nextInt(JOIA_NOMES.length));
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
                + "," + catCor(c) + "," + oculos(c) + "," + prof(c) + "," + fundo(c) + "," + roupa(c)
                + "," + bicho(c) + "," + orelha(c)
                + "," + estilo(c) + "," + marca(c) + "," + maquiagem(c) + "," + joia(c);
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

        if (tipo(c) == 2) { bichinho(cv, c, S, p, emocao); return bmp; }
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
        int cPele = peleEfetiva(c);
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

        // estilo/tema, maquiagem, marcas e joias (por cima)
        enfeites(cv, c, S, p, cx, cyRosto, rw, rh, olhoY, dx, olhoR, cPele);
    }

    private static int peleEfetiva(Context c) {
        switch (estilo(c)) {
            case 4: return 0xFFF2E6E6; // vampira: pálida
            case 5: return 0xFFE6EEF6; // fantasma: pálida azulada
            default: return PELE[pele(c)];
        }
    }

    private static void estrela(Canvas cv, Paint p, float cx, float cy, float r) {
        Path s = new Path();
        for (int i = 0; i < 10; i++) {
            double ang = Math.PI / 2 + i * Math.PI / 5;
            float rr = (i % 2 == 0) ? r : r * 0.45f;
            float x = cx + (float) Math.cos(ang) * rr, y = cy - (float) Math.sin(ang) * rr;
            if (i == 0) s.moveTo(x, y); else s.lineTo(x, y);
        }
        s.close();
        cv.drawPath(s, p);
    }

    private static void coracao(Canvas cv, Paint p, float cx, float cy, float r) {
        Path h = new Path();
        h.moveTo(cx, cy + r);
        h.cubicTo(cx - r * 1.4f, cy - r * 0.3f, cx - r * 0.5f, cy - r * 1.1f, cx, cy - r * 0.35f);
        h.cubicTo(cx + r * 0.5f, cy - r * 1.1f, cx + r * 1.4f, cy - r * 0.3f, cx, cy + r);
        h.close();
        cv.drawPath(h, p);
    }

    /** Maquiagem, marcas, joias e extras do estilo — desenhados por cima do rosto pronto. */
    private static void enfeites(Canvas cv, Context c, float S, Paint p, float cx, float cy, float rw, float rh,
                                 float olhoY, float dx, float olhoR, int cPele) {
        int est = estilo(c), maq = maquiagem(c), mar = marca(c), jo = joia(c);

        // -------- sombra colorida (k-pop, fada ou escolhida)
        if (maq == 3 || est == 2 || est == 6) {
            int cor = est == 2 ? 0x553A6EA5 : (est == 6 ? 0x55E87FB0 : 0x558A5CC0);
            p.setColor(cor);
            for (int lado = -1; lado <= 1; lado += 2) {
                float ox = cx + lado * dx;
                cv.drawArc(new RectF(ox - olhoR, olhoY - olhoR * 1.6f, ox + olhoR, olhoY), 180, 180, false, p);
            }
        }
        // -------- delineado (rockeira, gótica, vampira, punk, cyber ou escolhido)
        if (maq == 2 || est == 1 || est == 3 || est == 4 || est == 7 || est == 9) {
            p.setColor(0xFF1A1418);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(S * 0.012f);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int lado = -1; lado <= 1; lado += 2) {
                float ox = cx + lado * dx;
                cv.drawLine(ox - olhoR, olhoY - olhoR * 0.65f, ox + olhoR, olhoY - olhoR * 0.55f, p);
                cv.drawLine(ox + lado * olhoR, olhoY - olhoR * 0.55f, ox + lado * olhoR * 1.7f, olhoY - olhoR * 1.15f, p); // rabinho
            }
            p.setStyle(Paint.Style.FILL);
        }
        // -------- blush forte (k-pop ou escolhido)
        if (maq == 4 || est == 2) {
            p.setColor(0x55E0607F);
            cv.drawCircle(cx - rw * 0.55f, cy + rh * 0.34f, S * 0.058f, p);
            cv.drawCircle(cx + rw * 0.55f, cy + rh * 0.34f, S * 0.058f, p);
        }
        // -------- lábios pintados
        int lip = 0;
        if (maq == 1 || est == 2) lip = 0xFFC0405C;              // batom rosa/vermelho
        if (maq == 6 || est == 3 || est == 4) lip = 0xFF4A1A2A;  // escuro (gótica/vampira)
        if (lip != 0) {
            p.setColor(lip);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(S * 0.028f);
            p.setStrokeCap(Paint.Cap.ROUND);
            float my = cy + rh * 0.55f, w = rw * 0.33f;
            Path m = new Path();
            m.moveTo(cx - w, my);
            m.quadTo(cx, my + S * 0.03f, cx + w, my);
            cv.drawPath(m, p);
            p.setStyle(Paint.Style.FILL);
        }
        // -------- glitter (fada, cyber, glitter): estrelinhas no rosto
        if (maq == 5 || est == 6 || est == 9) {
            p.setColor(0xDDFFF3B0);
            estrela(cv, p, cx - rw * 0.62f, cy + rh * 0.18f, S * 0.022f);
            estrela(cv, p, cx + rw * 0.58f, cy + rh * 0.30f, S * 0.016f);
            p.setColor(0xCCFFFFFF);
            estrela(cv, p, cx + rw * 0.66f, cy + rh * 0.02f, S * 0.012f);
        }

        // -------- marcas no rosto
        switch (mar) {
            case 1: { // sardas
                p.setColor(0x66A05A3A);
                for (int lado = -1; lado <= 1; lado += 2)
                    for (int i = 0; i < 4; i++)
                        cv.drawCircle(cx + lado * (rw * 0.4f + i % 2 * S * 0.03f), cy + rh * 0.30f + (i / 2) * S * 0.03f, S * 0.008f, p);
                break;
            }
            case 2: p.setColor(0xFFE0B13A); estrela(cv, p, cx + rw * 0.6f, cy + rh * 0.28f, S * 0.035f); break; // estrela
            case 3: p.setColor(0xFFE0607F); coracao(cv, p, cx + rw * 0.6f, cy + rh * 0.28f, S * 0.03f); break; // coração
            case 4: { // pintura de guerra: duas faixas sob os olhos
                p.setColor(0xCCB0352E);
                for (int lado = -1; lado <= 1; lado += 2) {
                    float ox = cx + lado * dx;
                    cv.drawRoundRect(new RectF(ox - olhoR * 1.1f, olhoY + olhoR * 1.2f, ox + olhoR * 1.1f, olhoY + olhoR * 1.7f), S * 0.01f, S * 0.01f, p);
                }
                break;
            }
            case 5: { // lágrima gótica
                p.setColor(0xFF2A2A33);
                triBaixo(cv, p, cx - dx, olhoY + olhoR * 1.3f, S * 0.012f, S * 0.03f);
                break;
            }
            case 6: { // raio (no estilo Bowie)
                p.setColor(0xFFE23B4A);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(S * 0.02f);
                Path r = new Path();
                float rx = cx + dx + olhoR * 1.2f;
                r.moveTo(rx, olhoY - rh * 0.3f);
                r.lineTo(rx - S * 0.03f, olhoY);
                r.lineTo(rx + S * 0.02f, olhoY + S * 0.01f);
                r.lineTo(rx - S * 0.02f, olhoY + rh * 0.35f);
                cv.drawPath(r, p);
                p.setStyle(Paint.Style.FILL);
                break;
            }
            case 7: { // bolinhas (sonho/fada)
                int[] cs = {0xDDFFFFFF, 0xDDFFF3B0, 0xDDBFE3FF};
                for (int i = 0; i < 3; i++) { p.setColor(cs[i]); cv.drawCircle(cx - rw * 0.6f + i * S * 0.03f, cy + rh * 0.12f + i * S * 0.02f, S * 0.012f, p); }
                break;
            }
        }

        // -------- joias (brincos/piercings)
        float orelhaY = cy + rh * 0.2f;
        switch (jo) {
            case 1: // argolas
                p.setColor(0xFFF2C94C); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.01f);
                cv.drawCircle(cx - rw * 1.0f, orelhaY, S * 0.022f, p);
                cv.drawCircle(cx + rw * 1.0f, orelhaY, S * 0.022f, p);
                p.setStyle(Paint.Style.FILL);
                break;
            case 2: // estrelas
                p.setColor(0xFFF2C94C);
                estrela(cv, p, cx - rw * 1.0f, orelhaY, S * 0.02f);
                estrela(cv, p, cx + rw * 1.0f, orelhaY, S * 0.02f);
                break;
            case 3: // piercing no nariz
                p.setColor(0xFFE2E2E8); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.008f);
                cv.drawCircle(cx - S * 0.03f, olhoY + rh * 0.3f, S * 0.014f, p);
                p.setStyle(Paint.Style.FILL);
                break;
            case 4: // piercing na sobrancelha
                p.setColor(0xFFE2E2E8);
                cv.drawCircle(cx + dx + olhoR, olhoY - rh * 0.26f, S * 0.012f, p);
                cv.drawCircle(cx + dx + olhoR, olhoY - rh * 0.16f, S * 0.012f, p);
                break;
            case 5: // brinco comprido
                p.setColor(0xFFF2C94C); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.008f);
                cv.drawLine(cx - rw * 1.0f, orelhaY, cx - rw * 1.0f, orelhaY + S * 0.07f, p);
                cv.drawLine(cx + rw * 1.0f, orelhaY, cx + rw * 1.0f, orelhaY + S * 0.07f, p);
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(cx - rw * 1.0f, orelhaY + S * 0.08f, S * 0.015f, p);
                cv.drawCircle(cx + rw * 1.0f, orelhaY + S * 0.08f, S * 0.015f, p);
                break;
        }

        // -------- extras do estilo
        if (est == 4) { // vampira: presas
            p.setColor(0xFFFFFFFF);
            float my = cy + rh * 0.55f;
            triBaixo(cv, p, cx - rw * 0.18f, my + S * 0.005f, S * 0.012f, S * 0.03f);
            triBaixo(cv, p, cx + rw * 0.18f, my + S * 0.005f, S * 0.012f, S * 0.03f);
        }
        if (est == 3 || est == 7) { // gótica / punk: gargantilha
            p.setColor(est == 3 ? 0xFF201A22 : 0xFF2A2A30);
            cv.drawRoundRect(new RectF(cx - rw * 0.7f, cy + rh * 1.02f, cx + rw * 0.7f, cy + rh * 1.16f), S * 0.02f, S * 0.02f, p);
            p.setColor(est == 3 ? 0xFF8A5CC0 : 0xFFC0392B);
            cv.drawCircle(cx, cy + rh * 1.09f, S * 0.016f, p);
        }
        if (est == 8) { // princesa: tiara delicada
            p.setColor(0xFFF2C94C);
            float topo = cy - rh * 0.95f;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.012f);
            cv.drawArc(new RectF(cx - rw * 0.7f, topo - S * 0.02f, cx + rw * 0.7f, topo + S * 0.1f), 190, 160, false, p);
            p.setStyle(Paint.Style.FILL);
            cv.drawCircle(cx, topo + S * 0.005f, S * 0.02f, p);
            p.setColor(0xFF7FB0E8);
            cv.drawCircle(cx, topo + S * 0.005f, S * 0.01f, p);
        }
        if (est == 9) { // cyber: visor neon num olho
            p.setColor(0xCC27E0C0);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.014f);
            float ox = cx + dx;
            cv.drawRoundRect(new RectF(ox - olhoR * 1.5f, olhoY - olhoR * 1.1f, ox + olhoR * 1.6f, olhoY + olhoR * 1.1f), olhoR * 0.5f, olhoR * 0.5f, p);
            p.setStyle(Paint.Style.FILL);
        }
        if (est == 5) { // fantasma: brilho suave em volta
            p.setColor(0x33FFFFFF);
            cv.drawCircle(cx, cy, S * 0.33f, p);
        }
    }

    private static void orelhasGato(Canvas cv, Context c, float S, Paint p, float cx, float cy) {
        orelhasBicho(cv, p, S, cx, cy - S * 0.30f, corCat(c), orelha(c));
    }

    /** Orelhas por cima da cabeça da garota-bicho: 0 gato, 1 raposa, 2 coelho, 3 cachorro. */
    private static void orelhasBicho(Canvas cv, Paint p, float S, float cx, float topo, int cor, int tipoOrelha) {
        float dx = S * 0.22f;
        switch (tipoOrelha) {
            case 2: { // coelho: orelhas compridas em pé
                p.setColor(cor);
                cv.drawRoundRect(new RectF(cx - dx - S * 0.05f, topo - S * 0.14f, cx - dx + S * 0.05f, topo + S * 0.14f), S * 0.05f, S * 0.05f, p);
                cv.drawRoundRect(new RectF(cx + dx - S * 0.05f, topo - S * 0.14f, cx + dx + S * 0.05f, topo + S * 0.14f), S * 0.05f, S * 0.05f, p);
                p.setColor(0x88FFB6C1);
                cv.drawRoundRect(new RectF(cx - dx - S * 0.022f, topo - S * 0.10f, cx - dx + S * 0.022f, topo + S * 0.10f), S * 0.02f, S * 0.02f, p);
                cv.drawRoundRect(new RectF(cx + dx - S * 0.022f, topo - S * 0.10f, cx + dx + S * 0.022f, topo + S * 0.10f), S * 0.02f, S * 0.02f, p);
                return;
            }
            case 3: { // cachorro: orelhas caídas ao lado
                p.setColor(cor);
                cv.drawRoundRect(new RectF(cx - dx - S * 0.10f, topo + S * 0.02f, cx - dx + S * 0.03f, topo + S * 0.26f), S * 0.06f, S * 0.06f, p);
                cv.drawRoundRect(new RectF(cx + dx - S * 0.03f, topo + S * 0.02f, cx + dx + S * 0.10f, topo + S * 0.26f), S * 0.06f, S * 0.06f, p);
                return;
            }
            case 1: { // raposa: triângulos largos com ponta escura
                p.setColor(cor);
                tri(cv, p, cx - dx, topo + S * 0.02f, S * 0.14f, S * 0.18f);
                tri(cv, p, cx + dx, topo + S * 0.02f, S * 0.14f, S * 0.18f);
                p.setColor(0xDD201A18); // ponta escura
                tri(cv, p, cx - dx, topo - S * 0.08f, S * 0.055f, S * 0.08f);
                tri(cv, p, cx + dx, topo - S * 0.08f, S * 0.055f, S * 0.08f);
                p.setColor(0x66FFF0F0);
                tri(cv, p, cx - dx, topo + S * 0.03f, S * 0.06f, S * 0.09f);
                tri(cv, p, cx + dx, topo + S * 0.03f, S * 0.06f, S * 0.09f);
                return;
            }
            default: { // gato
                p.setColor(cor);
                tri(cv, p, cx - dx, topo, S * 0.12f, S * 0.16f);
                tri(cv, p, cx + dx, topo, S * 0.12f, S * 0.16f);
                p.setColor(0x66FFB6C1);
                tri(cv, p, cx - dx, topo + S * 0.03f, S * 0.06f, S * 0.09f);
                tri(cv, p, cx + dx, topo + S * 0.03f, S * 0.06f, S * 0.09f);
            }
        }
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
        if (est == 4 || est == 5 || est == 10 || est == 12) { // longo / bem longo / trança / rocker
            float h = est == 5 ? S * 0.52f : (est == 12 ? S * 0.5f : S * 0.42f);
            cv.drawRoundRect(new RectF(cx - w, cy - S * 0.30f, cx + w, cy + h), w, w * 0.6f, p);
            if (est == 12) { // rocker: pontas repicadas embaixo
                for (int i = -2; i <= 2; i++) tri2(cv, p, cx + i * w * 0.42f, cy + h, S * 0.05f, S * 0.08f);
            }
        } else if (est == 13) { // rabo de cavalo: volume + rabo atrás à direita
            cv.drawCircle(cx, cy - S * 0.08f, w, p);
            cv.drawRoundRect(new RectF(cx + w * 0.7f, cy - S * 0.22f, cx + w * 1.15f, cy + S * 0.28f), S * 0.08f, S * 0.08f, p);
        } else if (est >= 1) {
            cv.drawCircle(cx, cy - S * 0.08f, w, p); // volume geral atrás
        }
    }

    /** Triângulo com a ponta para baixo (mechas repicadas). */
    private static void tri2(Canvas cv, Paint p, float cx, float topY, float meia, float altura) {
        Path t = new Path(); t.moveTo(cx - meia, topY); t.lineTo(cx + meia, topY); t.lineTo(cx, topY + altura); t.close(); cv.drawPath(t, p);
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
            case 14: // dois coques (K-pop space buns) no alto
                cv.drawCircle(cx - rw * 0.75f, cy - rh * 1.2f, S * 0.09f, p);
                cv.drawCircle(cx + rw * 0.75f, cy - rh * 1.2f, S * 0.09f, p);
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
        if (est == 15) { // franjão K-pop: franja cheia e baixa, cobrindo a testa
            fr.quadTo(cx + rw * 0.5f, cy - rh * 0.22f, cx, cy - rh * 0.28f);
            fr.quadTo(cx - rw * 0.5f, cy - rh * 0.22f, cx - rw * 1.05f, cy - rh * 0.1f);
        } else if (est == 2) { // franja reta mais baixa
            fr.quadTo(cx + rw * 0.5f, cy - rh * 0.35f, cx, cy - rh * 0.42f);
            fr.quadTo(cx - rw * 0.5f, cy - rh * 0.35f, cx - rw * 1.05f, cy - rh * 0.1f);
        } else {
            fr.quadTo(cx + rw * 0.4f, cy - rh * 0.62f, cx - S * 0.02f, cy - rh * 0.55f);
            fr.quadTo(cx - rw * 0.55f, cy - rh * 0.5f, cx - rw * 1.05f, cy - rh * 0.1f);
        }
        fr.close();
        cv.drawPath(fr, p);

        // espetado: mechas em pé no alto
        if (est == 11) {
            for (int i = -2; i <= 2; i++) tri(cv, p, cx + i * rw * 0.42f, topo + S * 0.02f, S * 0.045f, S * 0.12f);
        }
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

    // -------- bichinho (vários animais, no espírito do assistente do Office)
    private static void bichinho(Canvas cv, Context c, float S, Paint p, int emo) {
        float cx = S / 2, cy = S * 0.52f;
        switch (bicho(c)) {
            case 1: desCachorro(cv, c, S, p, emo, cx, cy); break;
            case 2: desCoruja(cv, c, S, p, emo, cx, cy); break;
            case 3: desAguia(cv, c, S, p, emo, cx, cy); break;
            case 4: desRaposa(cv, c, S, p, emo, cx, cy); break;
            case 5: desCoelho(cv, c, S, p, emo, cx, cy); break;
            default: desGato(cv, c, S, p, emo, cx, cy);
        }
        if (prof(c) > 0) profissao(cv, c, S, p, cx, cy, S * 0.30f, S * 0.30f);
    }

    private static int corFur(Context c, int padrao) { return catCor(c) == 0 ? padrao : corCat(c); }
    private static void triBaixo(Canvas cv, Paint p, float cx, float topY, float meia, float altura) {
        Path t = new Path(); t.moveTo(cx - meia, topY); t.lineTo(cx + meia, topY); t.lineTo(cx, topY + altura); t.close(); cv.drawPath(t, p);
    }
    private static void contorno(Canvas cv, Paint p, float cx, float cy, float r) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * 0.035f); p.setColor(0x22000000);
        cv.drawCircle(cx, cy, r, p); p.setStyle(Paint.Style.FILL);
    }
    private static void bigodes(Canvas cv, Paint p, float S, float cx, float cy) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.008f); p.setColor(0x99FFFFFF);
        for (int i = -1; i <= 1; i++) {
            float yy = cy + S * 0.08f + i * S * 0.03f;
            cv.drawLine(cx - S * 0.12f, yy, cx - S * 0.30f, yy - i * S * 0.015f, p);
            cv.drawLine(cx + S * 0.12f, yy, cx + S * 0.30f, yy - i * S * 0.015f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void desGato(Canvas cv, Context c, float S, Paint p, int emo, float cx, float cy) {
        int cor = corFur(c, CAT_COR[3]); // sem cor escolhida: laranja
        p.setColor(cor);
        tri(cv, p, cx - S * 0.22f, cy - S * 0.20f, S * 0.11f, S * 0.15f);
        tri(cv, p, cx + S * 0.22f, cy - S * 0.20f, S * 0.11f, S * 0.15f);
        p.setColor(0x66FFB6C1);
        tri(cv, p, cx - S * 0.22f, cy - S * 0.18f, S * 0.05f, S * 0.08f);
        tri(cv, p, cx + S * 0.22f, cy - S * 0.18f, S * 0.05f, S * 0.08f);
        p.setColor(cor);
        cv.drawCircle(cx, cy, S * 0.30f, p);
        contorno(cv, p, cx, cy, S * 0.30f);
        p.setColor(0x55FFFFFF);
        cv.drawOval(new RectF(cx - S * 0.16f, cy + S * 0.02f, cx + S * 0.16f, cy + S * 0.24f), p);
        desenharOlhos(cv, S, p, cx, cy, S * 0.13f, S * 0.055f, OLHOS[olhos(c)], emo);
        p.setColor(0xFFE0788A);
        tri(cv, p, cx, cy + S * 0.11f, S * 0.025f, S * 0.03f);
        p.setColor(0xFF6A4A3A);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(S * 0.012f);
        float by = cy + S * 0.12f;
        cv.drawArc(new RectF(cx - S * 0.07f, by, cx, by + S * 0.05f), 300, 120, false, p);
        cv.drawArc(new RectF(cx, by, cx + S * 0.07f, by + S * 0.05f), 120, 120, false, p);
        p.setStyle(Paint.Style.FILL);
        bigodes(cv, p, S, cx, cy);
    }

    private static void desCachorro(Canvas cv, Context c, float S, Paint p, int emo, float cx, float cy) {
        int cor = corFur(c, 0xFFB07749); // marrom
        // orelhas caídas ao lado
        p.setColor(escurecer(cor, 0.82f));
        cv.drawRoundRect(new RectF(cx - S * 0.34f, cy - S * 0.14f, cx - S * 0.16f, cy + S * 0.18f), S * 0.09f, S * 0.09f, p);
        cv.drawRoundRect(new RectF(cx + S * 0.16f, cy - S * 0.14f, cx + S * 0.34f, cy + S * 0.18f), S * 0.09f, S * 0.09f, p);
        p.setColor(cor);
        cv.drawCircle(cx, cy, S * 0.30f, p);
        contorno(cv, p, cx, cy, S * 0.30f);
        // focinho claro
        p.setColor(0x66FFFFFF);
        cv.drawOval(new RectF(cx - S * 0.17f, cy + S * 0.05f, cx + S * 0.17f, cy + S * 0.27f), p);
        desenharOlhos(cv, S, p, cx, cy - S * 0.02f, S * 0.13f, S * 0.055f, OLHOS[olhos(c)], emo);
        // nariz grande preto
        p.setColor(0xFF201A18);
        cv.drawOval(new RectF(cx - S * 0.05f, cy + S * 0.10f, cx + S * 0.05f, cy + S * 0.17f), p);
        // boca
        p.setColor(0xFF3A2E28); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.014f);
        cv.drawLine(cx, cy + S * 0.17f, cx, cy + S * 0.21f, p);
        float by = cy + S * 0.21f;
        cv.drawArc(new RectF(cx - S * 0.08f, by - S * 0.03f, cx, by + S * 0.03f), 20, 120, false, p);
        cv.drawArc(new RectF(cx, by - S * 0.03f, cx + S * 0.08f, by + S * 0.03f), 40, 120, false, p);
        p.setStyle(Paint.Style.FILL);
        // línguinha quando feliz
        if (emo == FELIZ || emo == MUITO_FELIZ) {
            p.setColor(0xFFE0788A);
            cv.drawRoundRect(new RectF(cx - S * 0.03f, cy + S * 0.21f, cx + S * 0.03f, cy + S * 0.28f), S * 0.03f, S * 0.03f, p);
        }
    }

    private static void desRaposa(Canvas cv, Context c, float S, Paint p, int emo, float cx, float cy) {
        int cor = corFur(c, 0xFFE0783C); // laranja raposa
        // orelhas grandes pontudas com ponta escura
        p.setColor(cor);
        tri(cv, p, cx - S * 0.21f, cy - S * 0.16f, S * 0.12f, S * 0.22f);
        tri(cv, p, cx + S * 0.21f, cy - S * 0.16f, S * 0.12f, S * 0.22f);
        p.setColor(0xDD201A18);
        tri(cv, p, cx - S * 0.21f, cy - S * 0.26f, S * 0.05f, S * 0.09f);
        tri(cv, p, cx + S * 0.21f, cy - S * 0.26f, S * 0.05f, S * 0.09f);
        p.setColor(cor);
        cv.drawCircle(cx, cy, S * 0.28f, p);
        contorno(cv, p, cx, cy, S * 0.28f);
        // focinho branco pontudo
        p.setColor(0xFFF4F0EA);
        cv.drawOval(new RectF(cx - S * 0.14f, cy + S * 0.02f, cx + S * 0.14f, cy + S * 0.20f), p);
        triBaixo(cv, p, cx, cy + S * 0.16f, S * 0.09f, S * 0.16f);
        desenharOlhos(cv, S, p, cx, cy - S * 0.01f, S * 0.12f, S * 0.05f, OLHOS[olhos(c)], emo);
        // nariz preto na ponta
        p.setColor(0xFF201A18);
        triBaixo(cv, p, cx, cy + S * 0.14f, S * 0.03f, S * 0.045f);
        bigodes(cv, p, S, cx, cy);
    }

    private static void desCoelho(Canvas cv, Context c, float S, Paint p, int emo, float cx, float cy) {
        int cor = corFur(c, 0xFFF2EEE8); // branco
        // orelhas compridas em pé
        p.setColor(cor);
        cv.drawRoundRect(new RectF(cx - S * 0.18f, cy - S * 0.44f, cx - S * 0.05f, cy - S * 0.02f), S * 0.06f, S * 0.06f, p);
        cv.drawRoundRect(new RectF(cx + S * 0.05f, cy - S * 0.44f, cx + S * 0.18f, cy - S * 0.02f), S * 0.06f, S * 0.06f, p);
        contorno(cv, p, cx - S * 0.115f, cy - S * 0.23f, S * 0.065f);
        contorno(cv, p, cx + S * 0.115f, cy - S * 0.23f, S * 0.065f);
        p.setColor(0x88FFB6C1);
        cv.drawRoundRect(new RectF(cx - S * 0.145f, cy - S * 0.40f, cx - S * 0.075f, cy - S * 0.06f), S * 0.03f, S * 0.03f, p);
        cv.drawRoundRect(new RectF(cx + S * 0.075f, cy - S * 0.40f, cx + S * 0.145f, cy - S * 0.06f), S * 0.03f, S * 0.03f, p);
        p.setColor(cor);
        cv.drawCircle(cx, cy, S * 0.27f, p);
        contorno(cv, p, cx, cy, S * 0.27f);
        desenharOlhos(cv, S, p, cx, cy - S * 0.01f, S * 0.12f, S * 0.05f, OLHOS[olhos(c)], emo);
        // nariz rosa
        p.setColor(0xFFE0788A);
        triBaixo(cv, p, cx, cy + S * 0.09f, S * 0.025f, S * 0.035f);
        // dentinhos
        p.setColor(0xFFFFFFFF);
        cv.drawRoundRect(new RectF(cx - S * 0.028f, cy + S * 0.13f, cx - S * 0.004f, cy + S * 0.19f), S * 0.006f, S * 0.006f, p);
        cv.drawRoundRect(new RectF(cx + S * 0.004f, cy + S * 0.13f, cx + S * 0.028f, cy + S * 0.19f), S * 0.006f, S * 0.006f, p);
        p.setColor(0x33000000); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(S * 0.006f);
        cv.drawRoundRect(new RectF(cx - S * 0.028f, cy + S * 0.13f, cx + S * 0.028f, cy + S * 0.19f), S * 0.006f, S * 0.006f, p);
        p.setStyle(Paint.Style.FILL);
        bigodes(cv, p, S, cx, cy);
    }

    private static void desCoruja(Canvas cv, Context c, float S, Paint p, int emo, float cx, float cy) {
        int cor = corFur(c, 0xFF8A6A4A); // marrom pena
        // tufos de orelha
        p.setColor(cor);
        tri(cv, p, cx - S * 0.19f, cy - S * 0.20f, S * 0.07f, S * 0.14f);
        tri(cv, p, cx + S * 0.19f, cy - S * 0.20f, S * 0.07f, S * 0.14f);
        // cabeça/corpo
        cv.drawCircle(cx, cy, S * 0.31f, p);
        contorno(cv, p, cx, cy, S * 0.31f);
        // barriga de penas clara
        p.setColor(0x55FFF4E8);
        cv.drawOval(new RectF(cx - S * 0.20f, cy + S * 0.02f, cx + S * 0.20f, cy + S * 0.36f), p);
        // discos faciais
        p.setColor(0x40FFFFFF);
        cv.drawCircle(cx - S * 0.12f, cy - S * 0.03f, S * 0.13f, p);
        cv.drawCircle(cx + S * 0.12f, cy - S * 0.03f, S * 0.13f, p);
        // olhos grandes
        desenharOlhos(cv, S, p, cx, cy - S * 0.03f, S * 0.12f, S * 0.08f, OLHOS[olhos(c)], emo);
        // bico pequeno para baixo
        p.setColor(0xFFE2A33C);
        triBaixo(cv, p, cx, cy + S * 0.07f, S * 0.035f, S * 0.07f);
    }

    private static void desAguia(Canvas cv, Context c, float S, Paint p, int emo, float cx, float cy) {
        // corpo/pescoço marrom
        p.setColor(0xFF5A3A26);
        cv.drawCircle(cx, cy + S * 0.06f, S * 0.30f, p);
        // cabeça branca
        p.setColor(0xFFF0ECE6);
        cv.drawCircle(cx, cy - S * 0.03f, S * 0.27f, p);
        contorno(cv, p, cx, cy - S * 0.03f, S * 0.27f);
        // sobrancelhas ferozes (angulares escuras)
        p.setColor(0xFF6A5030);
        Path sb = new Path();
        sb.moveTo(cx - S * 0.24f, cy - S * 0.14f); sb.lineTo(cx - S * 0.03f, cy - S * 0.04f); sb.lineTo(cx - S * 0.04f, cy - S * 0.12f); sb.close();
        cv.drawPath(sb, p);
        Path sb2 = new Path();
        sb2.moveTo(cx + S * 0.24f, cy - S * 0.14f); sb2.lineTo(cx + S * 0.03f, cy - S * 0.04f); sb2.lineTo(cx + S * 0.04f, cy - S * 0.12f); sb2.close();
        cv.drawPath(sb2, p);
        // olhos
        desenharOlhos(cv, S, p, cx, cy - S * 0.01f, S * 0.12f, S * 0.05f, OLHOS[olhos(c)], emo);
        // bico amarelo adunco
        p.setColor(0xFFE2A33C);
        Path bk = new Path();
        bk.moveTo(cx - S * 0.06f, cy + S * 0.06f);
        bk.lineTo(cx + S * 0.06f, cy + S * 0.06f);
        bk.lineTo(cx + S * 0.02f, cy + S * 0.17f);
        bk.quadTo(cx, cy + S * 0.22f, cx - S * 0.03f, cy + S * 0.18f); // gancho
        bk.close();
        cv.drawPath(bk, p);
        p.setColor(0xFFC78A2E);
        cv.drawLine(cx - S * 0.05f, cy + S * 0.09f, cx + S * 0.05f, cy + S * 0.09f, p);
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

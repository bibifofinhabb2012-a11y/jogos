package br.figurinhas.app;

import android.content.Context;
import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Os pacotes de figurinhas, em files/pacotes/<id>/:
 *   pacote.json  {id, nome, autor, animado, versao, figurinhas:[{id, tipo, descricao, escrito, posicao, enquadrar, emojis[]}]}
 *   <figurinha>.webp      a figurinha pronta, que o WhatsApp lê
 *   <figurinha>/          a fonte (imagem ou quadros), para mudar o texto depois
 *   bandeja.png           o ícone do pacote (96x96), feito da primeira figurinha
 * Regras do WhatsApp: 3 a 30 figurinhas, todas paradas ou todas animadas; descrição até 125 (parada) ou 255 (animada).
 */
final class Pacotes {
    private Pacotes() {}

    static final int MIN = 3, MAX = 30, TEXTO_PARADA = 125, TEXTO_ANIMADA = 255;

    static File raiz(Context c) { File f = new File(c.getFilesDir(), "pacotes"); f.mkdirs(); return f; }
    static File pasta(Context c, String id) {
        if (!id.matches("[A-Za-z0-9_.-]{1,64}")) throw new IllegalArgumentException("pacote inválido");
        return new File(raiz(c), id);
    }

    static JSONObject ler(Context c, String id) throws Exception {
        File f = new File(pasta(c, id), "pacote.json");
        if (!f.exists()) throw new Exception("Esse pacote não existe mais.");
        return new JSONObject(new String(WebP.ler(f), "UTF-8"));
    }

    static synchronized void gravar(Context c, JSONObject p) throws Exception {
        p.put("versao", p.optInt("versao", 0) + 1);
        Rascunho.escrever(new File(pasta(c, p.getString("id")), "pacote.json"), p.toString().getBytes("UTF-8"));
        bandeja(c, p);
    }

    static List<JSONObject> todos(Context c) {
        List<JSONObject> l = new ArrayList<>();
        File[] fs = raiz(c).listFiles();
        if (fs == null) return l;
        java.util.Arrays.sort(fs);
        for (File f : fs) {
            try { if (new File(f, "pacote.json").exists()) l.add(ler(c, f.getName())); } catch (Exception e) { /* pula */ }
        }
        return l;
    }

    static JSONObject novo(Context c, String nome, String autor, boolean animado) throws Exception {
        String id = "p" + System.currentTimeMillis();
        JSONObject p = new JSONObject().put("id", id).put("nome", corta(nome.isEmpty() ? "Minhas figurinhas" : nome, 128))
                .put("autor", corta(autor.isEmpty() ? "Figurinhas Acessíveis" : autor, 128))
                .put("animado", animado).put("versao", 0).put("figurinhas", new JSONArray());
        pasta(c, id).mkdirs();
        gravar(c, p);
        return p;
    }

    static String corta(String s, int n) { s = s.trim(); return s.length() > n ? s.substring(0, n) : s; }

    /** O texto que o leitor de tela lê: a descrição e, se houver, o que a pessoa escreveu na figurinha. */
    static String acessivel(String descricao, String escrito) {
        descricao = descricao == null ? "" : descricao.trim();
        escrito = escrito == null ? "" : escrito.trim();
        if (escrito.isEmpty()) return descricao;
        String d = descricao.endsWith(".") || descricao.isEmpty() ? descricao : descricao + ".";
        return (d.isEmpty() ? "" : d + " ") + "Escrito: " + escrito;
    }

    static int limite(String tipo) { return "parada".equals(tipo) ? TEXTO_PARADA : TEXTO_ANIMADA; }
    static boolean animadoDe(String tipo) { return !"parada".equals(tipo); }

    /** Salva a figurinha do rascunho (nova ou mudada) num pacote. f: os campos; devolve o pacote. */
    static JSONObject salvar(Context c, String pacoteId, String figId, JSONObject f) throws Exception {
        JSONObject p = ler(c, pacoteId);
        String tipo = f.getString("tipo");
        if (p.optBoolean("animado") != animadoDe(tipo))
            throw new Exception(p.optBoolean("animado") ? "Este pacote é de figurinhas animadas; esta é parada." : "Este pacote é de figurinhas paradas; esta é animada.");
        String texto = acessivel(f.optString("descricao"), f.optString("escrito"));
        if (texto.isEmpty()) throw new Exception("Falta a descrição.");
        if (texto.length() > limite(tipo)) throw new Exception("A descrição ficou com " + texto.length() + " letras; o WhatsApp aceita até " + limite(tipo) + ". Encurte.");
        JSONArray fs = p.getJSONArray("figurinhas");
        int lugar = -1;
        if (figId != null && !figId.isEmpty()) for (int i = 0; i < fs.length(); i++) if (figId.equals(fs.getJSONObject(i).optString("id"))) lugar = i;
        if (lugar < 0 && fs.length() >= MAX) throw new Exception("Este pacote já tem " + MAX + " figurinhas, o máximo do WhatsApp. Escolha outro ou crie um novo.");
        String id = lugar >= 0 ? figId : "f" + System.currentTimeMillis();
        File dir = pasta(c, pacoteId);
        // a fonte vai do rascunho para o pacote
        File fonte = new File(dir, id);
        File rasc = Rascunho.pasta(c);
        if (!fonte.getCanonicalPath().equals(rasc.getCanonicalPath())) {
            Rascunho.apagar(fonte);
            copiarPasta(rasc, fonte);
        }
        byte[] w = Rascunho.montar(fonte, tipo, f.optString("enquadrar", "inteira"), f.optString("escrito"), f.optString("posicao", "baixo"));
        Rascunho.escrever(new File(dir, id + ".webp"), w);
        JSONArray em = f.optJSONArray("emojis");
        if (em == null || em.length() == 0) em = new JSONArray().put("😀");
        JSONArray em3 = new JSONArray();
        for (int i = 0; i < Math.min(3, em.length()); i++) em3.put(em.getString(i));
        JSONObject x = new JSONObject().put("id", id).put("tipo", tipo).put("descricao", f.optString("descricao").trim())
                .put("escrito", f.optString("escrito").trim()).put("posicao", f.optString("posicao", "baixo"))
                .put("enquadrar", f.optString("enquadrar", "inteira")).put("emojis", em3).put("tamanho", w.length);
        if (lugar >= 0) fs.put(lugar, x); else fs.put(x);
        gravar(c, p);
        return p;
    }

    /** Leva uma figurinha guardada de volta para o rascunho, para mudar. */
    static JSONObject editar(Context c, String pacoteId, String figId) throws Exception {
        JSONObject p = ler(c, pacoteId);
        JSONArray fs = p.getJSONArray("figurinhas");
        for (int i = 0; i < fs.length(); i++) {
            JSONObject x = fs.getJSONObject(i);
            if (!figId.equals(x.optString("id"))) continue;
            Rascunho.limpar(c);
            copiarPasta(new File(pasta(c, pacoteId), figId), Rascunho.pasta(c));
            Rascunho.gravar(c, new JSONObject().put("tipo", x.getString("tipo")).put("origem", "figurinha do pacote"));
            return x;
        }
        throw new Exception("Essa figurinha não existe mais.");
    }

    static JSONObject apagarFigurinha(Context c, String pacoteId, String figId) throws Exception {
        JSONObject p = ler(c, pacoteId);
        JSONArray fs = p.getJSONArray("figurinhas"), n = new JSONArray();
        for (int i = 0; i < fs.length(); i++) if (!figId.equals(fs.getJSONObject(i).optString("id"))) n.put(fs.get(i));
        p.put("figurinhas", n);
        Rascunho.apagar(new File(pasta(c, pacoteId), figId));
        new File(pasta(c, pacoteId), figId + ".webp").delete();
        gravar(c, p);
        return p;
    }

    static JSONObject mover(Context c, String pacoteId, String figId, int passo) throws Exception {
        JSONObject p = ler(c, pacoteId);
        JSONArray fs = p.getJSONArray("figurinhas");
        List<Object> l = new ArrayList<>();
        int k = -1;
        for (int i = 0; i < fs.length(); i++) { l.add(fs.get(i)); if (figId.equals(fs.getJSONObject(i).optString("id"))) k = i; }
        int novo = k + passo;
        if (k < 0 || novo < 0 || novo >= l.size()) return p;
        Object x = l.remove(k);
        l.add(novo, x);
        p.put("figurinhas", new JSONArray(l));
        gravar(c, p);
        return p;
    }

    static JSONObject renomear(Context c, String pacoteId, String nome, String autor) throws Exception {
        JSONObject p = ler(c, pacoteId);
        if (nome != null && !nome.trim().isEmpty()) p.put("nome", corta(nome, 128));
        if (autor != null && !autor.trim().isEmpty()) p.put("autor", corta(autor, 128));
        gravar(c, p);
        return p;
    }

    static void apagarPacote(Context c, String pacoteId) { Rascunho.apagar(pasta(c, pacoteId)); }

    /** O ícone do pacote: a primeira figurinha em 96x96. */
    private static void bandeja(Context c, JSONObject p) {
        try {
            JSONArray fs = p.getJSONArray("figurinhas");
            File dir = pasta(c, p.getString("id"));
            File b = new File(dir, "bandeja.png");
            if (fs.length() == 0) { b.delete(); return; }
            JSONObject x = fs.getJSONObject(0);
            Bitmap img = Rascunho.primeiro(new File(dir, x.getString("id")), x.getString("tipo"), x.optString("enquadrar"), x.optString("escrito"), x.optString("posicao"));
            if (img != null) Rascunho.escrever(b, WebP.bandeja(img));
        } catch (Exception e) { /* sem ícone: o WhatsApp recusa, e a tela avisa */ }
    }

    static void copiarPasta(File de, File para) throws Exception {
        para.mkdirs();
        File[] fs = de.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.getName().equals("rascunho.json")) continue;
            File d = new File(para, f.getName());
            if (f.isDirectory()) copiarPasta(f, d);
            else java.nio.file.Files.copy(f.toPath(), d.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

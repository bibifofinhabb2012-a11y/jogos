package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * O que está ligado e modo leve (2.0). Junta num lugar tudo o que o Lançador faz sozinho, em segundo plano,
 * com um interruptor para cada coisa. O modo leve desliga de uma vez o que mais pesa no celular e guarda
 * como estava, para "Desfazer o modo leve" voltar tudo.
 */
final class Leve {
    private Leve() {}

    interface Ler { boolean ligado(Context c); }
    interface Mudar { void mudar(Context c, boolean v); }

    static final class Item {
        final String id, nome;
        final boolean pesado;
        private final Ler ler;
        private final Mudar mudar;
        Item(String id, String nome, boolean pesado, Ler ler, Mudar mudar) { this.id = id; this.nome = nome; this.pesado = pesado; this.ler = ler; this.mudar = mudar; }
        boolean ligado(Context c) { try { return ler.ligado(c); } catch (Exception e) { return false; } }
        void ligar(Context c, boolean v) { mudar.mudar(c, v); }
    }

    private static Item modo(String id, String nome, boolean pesado) {
        return new Item(id, nome, pesado, c -> ModoIA.marcado(c, id), (c, v) -> ModoIA.marcar(c, id, v));
    }

    static List<Item> itens() {
        List<Item> l = new ArrayList<>();
        l.add(modo(ModoIA.ICONES, "Descrever os ícones", true));
        l.add(modo(ModoIA.ARQUIVOS, "Descrever fotos nos Arquivos", true));
        l.add(modo(Transcricoes.LIGADO, "Transcrever áudios do WhatsApp", true));
        l.add(modo(ModoIA.DESBLOQUEAR, "Resumo ao desbloquear", true));
        l.add(modo(ModoIA.SACUDIR, "Sacudir para falar", true));
        l.add(new Item("botoes", "Dar nome a botões sem nome", true,
                c -> Ajudante.prefs(c).getBoolean("botoes", false), (c, v) -> Ajudante.prefs(c).edit().putBoolean("botoes", v).apply()));
        l.add(new Item("figurinhas", "Descrever figurinhas sozinho", true, c -> Ajudante.ligado(c) && "auto".equals(Ajudante.modoFigurinhas(c)),
                (c, v) -> Ajudante.prefs(c).edit().putString("figurinhas", v ? "auto" : "pedir").apply()));
        l.add(new Item("golpe", "Avisar golpe", true, Anuncios::golpe, (c, v) -> Anuncios.prefs(c).edit().putBoolean("golpe", v).apply()));
        l.add(new Item("animacao", "Animações", true, c -> Visual.animacao(c) != 0, (c, v) -> {
            SharedPreferences p = Visual.prefs(c);
            if (v) p.edit().putInt("animacao", Math.max(1, p.getInt("animacao_antes", 1))).apply();
            else p.edit().putInt("animacao_antes", Visual.animacao(c)).putInt("animacao", 0).apply();
        }));
        // leves: aparecem na lista, mas o modo leve não mexe
        l.add(modo(ModoIA.RESUMO, "Resumir o que chegou", false));
        l.add(modo(ModoIA.RESPOSTAS, "Sugerir respostas", false));
        l.add(modo(Transcricoes.FALAR, "Falar a transcrição", false));
        l.add(new Item("fone", "Falar as mensagens com fone", false, Anuncios::comFone, (c, v) -> Anuncios.prefs(c).edit().putBoolean("fone", v).apply()));
        l.add(new Item("chamada", "Falar quem está ligando", false, Anuncios::chamadaLigada, (c, v) -> Anuncios.prefs(c).edit().putBoolean("chamada", v).apply()));
        l.add(new Item("perguntar", "Perguntar se quer responder", false, c -> !"nunca".equals(Perguntador.modo(c)),
                (c, v) -> {
                    SharedPreferences p = Persona.prefs(c);
                    if (v) p.edit().putString("perguntar", p.getString("perguntar_antes", "importantes")).apply();
                    else p.edit().putString("perguntar_antes", Perguntador.modo(c)).putString("perguntar", "nunca").apply();
                }));
        l.add(new Item("atendimento", "Atendimento dos clientes", false, Atendimento::ligado, (c, v) -> Atendimento.prefs(c).edit().putBoolean("ligado", v).apply()));
        l.add(new Item("volume", "Atalho do volume", false, c -> Ajudante.ligado(c) && Ajudante.atalhoVolume(c), (c, v) -> Ajudante.prefs(c).edit().putBoolean("volume", v).apply()));
        for (String[] a : Ajudante.AJUDAS) {
            final String id = a[0];
            l.add(new Item("faz_" + id, a[1], false, c -> Ajudante.ligado(c) && Ajudante.faz(c, id), (c, v) -> Ajudante.fazer(c, id, v)));
        }
        return l;
    }

    static List<Item> ligados(Context c) {
        List<Item> r = new ArrayList<>();
        for (Item i : itens()) if (i.ligado(c)) r.add(i);
        return r;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("leve", Context.MODE_PRIVATE); }
    static boolean ativo(Context c) { return prefs(c).contains("antes"); }

    /** Liga o modo leve: desliga o que pesa e guarda o que estava ligado. Devolve quantas coisas desligou. */
    static int ligar(Context c) {
        JSONObject antes = new JSONObject();
        int n = 0;
        for (Item i : itens()) {
            if (!i.pesado || !i.ligado(c)) continue;
            try { antes.put(i.id, true); } catch (Exception e) { /* nada */ }
            i.ligar(c, false);
            n++;
        }
        prefs(c).edit().putString("antes", antes.toString()).apply();
        Ajudante.reconfigurar();
        return n;
    }

    /** Volta o que o modo leve desligou. */
    static void desfazer(Context c) {
        try {
            JSONObject antes = new JSONObject(prefs(c).getString("antes", "{}"));
            for (Item i : itens()) if (antes.optBoolean(i.id)) i.ligar(c, true);
        } catch (Exception e) { /* nada */ }
        prefs(c).edit().remove("antes").apply();
        Ajudante.reconfigurar();
    }
}

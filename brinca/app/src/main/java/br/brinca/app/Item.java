package br.brinca.app;

import org.json.JSONObject;

/** Um vídeo da lista. */
class Item {
    String k = "", t = "", d = "", v = "", n = "";

    static Item de(JSONObject o) {
        Item i = new Item();
        i.k = o.optString("k"); i.t = o.optString("t"); i.d = o.optString("d"); i.v = o.optString("v"); i.n = o.optString("n");
        return i;
    }
    JSONObject json() {
        try { return new JSONObject().put("k", k).put("t", t).put("d", d).put("v", v).put("n", n); }
        catch (Exception e) { return new JSONObject(); }
    }
    /** Texto falado numa frase só. */
    String falado() {
        StringBuilder s = new StringBuilder(t.isEmpty() ? "Sem título" : t);
        if (!d.isEmpty()) s.append(", ").append(duracaoFalada(d));
        if (!v.isEmpty()) s.append(", ").append(v).append(" visualizações");
        if (!n.isEmpty()) s.append(", nota ").append(n);
        return s.toString();
    }
    /** "12:05" vira "12 minutos e 5 segundos"; "1:02:03" vira "1 hora, 2 minutos e 3 segundos". */
    static String duracaoFalada(String d) {
        try {
            String[] p = d.trim().split(":");
            int h = 0, m, s;
            if (p.length == 3) { h = Integer.parseInt(p[0]); m = Integer.parseInt(p[1]); s = Integer.parseInt(p[2]); }
            else if (p.length == 2) { m = Integer.parseInt(p[0]); s = Integer.parseInt(p[1]); }
            else return d;
            return tempo(h * 3600 + m * 60 + s);
        } catch (Exception e) { return d; }
    }
    static String tempo(int seg) {
        int h = seg / 3600, m = seg % 3600 / 60, s = seg % 60;
        java.util.ArrayList<String> p = new java.util.ArrayList<>();
        if (h > 0) p.add(h + (h == 1 ? " hora" : " horas"));
        if (m > 0) p.add(m + (m == 1 ? " minuto" : " minutos"));
        if (s > 0 || p.isEmpty()) p.add(s + (s == 1 ? " segundo" : " segundos"));
        if (p.size() == 1) return p.get(0);
        return String.join(", ", p.subList(0, p.size() - 1)) + " e " + p.get(p.size() - 1);
    }
}

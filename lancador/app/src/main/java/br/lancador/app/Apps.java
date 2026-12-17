package br.lancador.app;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Settings;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Os apps instalados que aparecem no lançador (os que têm ícone), com nome e ícone, e avisos de instalar e remover. */
class Apps {
    static class App {
        final String comp, nome;
        final ComponentName cn;
        final UserHandle usuario;
        private final LauncherActivityInfo info;
        private Drawable icone;
        /** 2.7: app do perfil de trabalho (outro usuário do celular). */
        final boolean trabalho;
        App(LauncherActivityInfo i, long serial) {
            info = i;
            cn = i.getComponentName();
            usuario = i.getUser();
            trabalho = serial >= 0;
            // o mesmo app pode estar nos dois perfis: o de trabalho ganha "#número do perfil" no fim
            comp = cn.flattenToString() + (trabalho ? "#" + serial : "");
            CharSequence n = i.getLabel();
            String nn = n == null ? cn.getPackageName() : n.toString().trim();
            nome = trabalho ? nn + " (trabalho)" : nn;
        }
        private long instalado = -1;
        /** Quando o app foi instalado (para o ponto de "novo"). */
        long instaladoEm(Context c) {
            if (instalado < 0) {
                try { instalado = c.getPackageManager().getPackageInfo(cn.getPackageName(), 0).firstInstallTime; }
                catch (Exception e) { instalado = 0; }
            }
            return instalado;
        }
        synchronized Drawable icone() {
            if (icone == null) { try { icone = info.getBadgedIcon(0); } catch (Exception e) { icone = null; } }
            return icone;
        }
    }

    private final Context ctx;
    private final LauncherApps la;
    private final Map<String, App> porComp = new HashMap<>();
    private final List<App> todos = new ArrayList<>();
    private Runnable aoMudar;
    private final Handler principal = new Handler(Looper.getMainLooper());

    Apps(Context ctx) {
        this.ctx = ctx;
        la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        carregar();
        la.registerCallback(new LauncherApps.Callback() {
            @Override public void onPackageRemoved(String p, UserHandle u) { mudou(); }
            @Override public void onPackageAdded(String p, UserHandle u) { mudou(); }
            @Override public void onPackageChanged(String p, UserHandle u) { mudou(); }
            @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { mudou(); }
            @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { mudou(); }
        }, principal);
    }

    private void mudou() {
        // várias mensagens seguidas numa instalação: espera um pouco e recarrega uma vez
        principal.removeCallbacks(recarregar);
        principal.postDelayed(recarregar, 400);
    }
    private final Runnable recarregar = () -> { carregar(); if (aoMudar != null) aoMudar.run(); };

    void aoMudar(Runnable r) { aoMudar = r; }

    void carregar() {
        porComp.clear();
        todos.clear();
        String meu = ctx.getPackageName();
        android.os.UserManager um = (android.os.UserManager) ctx.getSystemService(Context.USER_SERVICE);
        boolean comTrabalho = mostrarTrabalho(ctx);
        for (UserHandle u : la.getProfiles()) {
            // 2.7: o perfil de trabalho entra também (dá para esconder em Configurações, Telas e ícones)
            boolean eu = u.equals(Process.myUserHandle());
            if (!eu && !comTrabalho) continue;
            long serial = eu || um == null ? -1 : um.getSerialNumberForUser(u);
            for (LauncherActivityInfo i : la.getActivityList(null, u)) {
                if (eu && meu.equals(i.getComponentName().getPackageName())) continue;
                App a = new App(i, serial);
                if (porComp.containsKey(a.comp)) continue;
                porComp.put(a.comp, a);
                todos.add(a);
            }
        }
        Collator c = Collator.getInstance(new Locale("pt", "BR"));
        c.setStrength(Collator.PRIMARY);
        todos.sort((a, b) -> c.compare(a.nome, b.nome));
    }

    List<App> todos() { return todos; }

    static boolean mostrarTrabalho(Context c) { return Visual.prefs(c).getBoolean("trabalho", true); }

    /** Há perfil de trabalho neste celular? */
    static boolean temTrabalho(Context ctx) {
        LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        try { for (UserHandle u : la.getProfiles()) if (!u.equals(Process.myUserHandle())) return true; } catch (Exception e) { /* nada */ }
        return false;
    }

    /** O perfil de trabalho está pausado? */
    static boolean trabalhoPausado(Context ctx) {
        LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        android.os.UserManager um = (android.os.UserManager) ctx.getSystemService(Context.USER_SERVICE);
        try { for (UserHandle u : la.getProfiles()) if (!u.equals(Process.myUserHandle()) && um.isQuietModeEnabled(u)) return true; } catch (Exception e) { /* nada */ }
        return false;
    }

    /** Pausa ou volta o perfil de trabalho (o Android deixa só a tela inicial padrão fazer isso; pode pedir o PIN do trabalho). */
    static boolean pausarTrabalho(Context ctx, boolean pausar) {
        LauncherApps la = (LauncherApps) ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        android.os.UserManager um = (android.os.UserManager) ctx.getSystemService(Context.USER_SERVICE);
        boolean ok = false;
        try { for (UserHandle u : la.getProfiles()) if (!u.equals(Process.myUserHandle())) { um.requestQuietModeEnabled(pausar, u); ok = true; } } catch (Exception e) { ok = false; }
        return ok;
    }
    App app(String comp) { return comp == null ? null : porComp.get(comp); }
    Set<String> comps() { return porComp.keySet(); }
    String nome(String comp) { App a = app(comp); return a == null ? "App" : a.nome; }

    boolean abrir(String comp, Rect origem) {
        App a = app(comp);
        if (a == null) return false;
        // 2.31: banco: desliga o Ajudante ANTES de abrir (o banco checa ao abrir; depois é tarde)
        if (!a.trabalho && Banco.pausaAutomatica(ctx) && Banco.eBanco(ctx, a.cn.getPackageName()) && Ajudante.ativo != null) {
            Banco.avisarRisco(ctx);
            Ajudante.pausarPorBanco(ctx, false);
            final long ini = System.currentTimeMillis();
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.post(new Runnable() { @Override public void run() {
                if (Ajudante.ativo == null || System.currentTimeMillis() - ini > 3000) abrirDireto(a, origem);
                else h.postDelayed(this, 150);
            } });
            return true;
        }
        return abrirDireto(a, origem);
    }

    private boolean abrirDireto(App a, Rect origem) {
        try {
            // 2.7: app do trabalho com o perfil pausado: pede para voltar (o Android pode pedir o PIN do trabalho)
            if (a.trabalho) {
                android.os.UserManager um = (android.os.UserManager) ctx.getSystemService(Context.USER_SERVICE);
                if (um != null && um.isQuietModeEnabled(a.usuario)) { try { um.requestQuietModeEnabled(false, a.usuario); } catch (Exception x) { /* sem permissão */ } return true; }
            }
            la.startMainActivity(a.cn, a.usuario, origem, null);
            return true;
        } catch (Exception e) {
            if (a.trabalho) return false;
            try {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(a.cn)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                ctx.startActivity(i);
                return true;
            } catch (ActivityNotFoundException x) { return false; }
        }
    }

    void informacoes(String comp) {
        App a = app(comp);
        if (a == null) return;
        try { la.startAppDetailsActivity(a.cn, a.usuario, null, null); }
        catch (Exception e) {
            ctx.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.cn.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    void desinstalar(String comp) {
        App a = app(comp);
        if (a == null) return;
        if (a.trabalho) { informacoes(comp); return; } // o do trabalho se desinstala pela tela do app, no perfil dele
        try {
            ctx.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.cn.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { informacoes(comp); }
    }

    // ---------------------------------------------------------------- Atalhos dos apps (1.3)

    private final Map<String, List<android.content.pm.ShortcutInfo>> atalhos = new HashMap<>();
    private final Map<String, Long> atalhosEm = new HashMap<>();

    /** O Android só mostra atalhos de apps ao lançador que está como tela inicial. */
    boolean podeAtalhos() {
        try { return la.hasShortcutHostPermission(); } catch (Exception e) { return false; }
    }

    /** Atalhos do app (Nova conversa, Câmera de selfie...), os mesmos de segurar o ícone em outros lançadores. Guardados 1 minuto. */
    List<android.content.pm.ShortcutInfo> atalhos(String comp) {
        App a = app(comp);
        if (a == null || !podeAtalhos()) return new ArrayList<>();
        Long em = atalhosEm.get(comp);
        if (em != null && System.currentTimeMillis() - em < 60000) return atalhos.get(comp);
        List<android.content.pm.ShortcutInfo> r = new ArrayList<>();
        try {
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setPackage(a.cn.getPackageName());
            q.setActivity(a.cn);
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<android.content.pm.ShortcutInfo> l = la.getShortcuts(q, a.usuario);
            if (l != null) for (android.content.pm.ShortcutInfo si : l) if (si.isEnabled()) r.add(si);
            r.sort((x, y) -> Integer.compare(x.isDynamic() ? x.getRank() : x.getRank() - 1000, y.isDynamic() ? y.getRank() : y.getRank() - 1000));
        } catch (Exception e) { /* sem permissão ou app sem atalhos */ }
        atalhos.put(comp, r);
        atalhosEm.put(comp, System.currentTimeMillis());
        return r;
    }

    static String nomeDoAtalho(android.content.pm.ShortcutInfo si) {
        CharSequence n = si.getLongLabel();
        if (n == null || n.length() == 0) n = si.getShortLabel();
        return n == null ? si.getId() : n.toString();
    }

    boolean abrirAtalho(android.content.pm.ShortcutInfo si) {
        try { la.startShortcut(si, null, null); return true; } catch (Exception e) { return false; }
    }
}

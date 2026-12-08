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
        App(LauncherActivityInfo i) {
            info = i;
            cn = i.getComponentName();
            comp = cn.flattenToString();
            CharSequence n = i.getLabel();
            nome = n == null ? cn.getPackageName() : n.toString().trim();
            usuario = i.getUser();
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
        Drawable icone() {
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
        for (UserHandle u : la.getProfiles()) {
            // por enquanto só o usuário principal (perfil de trabalho fica para depois)
            if (!u.equals(Process.myUserHandle())) continue;
            for (LauncherActivityInfo i : la.getActivityList(null, u)) {
                if (meu.equals(i.getComponentName().getPackageName())) continue;
                App a = new App(i);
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
    App app(String comp) { return comp == null ? null : porComp.get(comp); }
    Set<String> comps() { return porComp.keySet(); }
    String nome(String comp) { App a = app(comp); return a == null ? "App" : a.nome; }

    boolean abrir(String comp, Rect origem) {
        App a = app(comp);
        if (a == null) return false;
        try {
            la.startMainActivity(a.cn, a.usuario, origem, null);
            return true;
        } catch (Exception e) {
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
        try {
            ctx.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.cn.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { informacoes(comp); }
    }
}

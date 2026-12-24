package br.argus.app;

import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;

import java.util.ArrayList;
import java.util.List;

/** Adaptador curto: uma lista e quem desenha cada linha. */
final class Lista<T> extends BaseAdapter {
    interface Desenha<T> { View linha(T item, View velha); }

    List<T> itens = new ArrayList<>();
    private final Desenha<T> desenha;
    private final boolean clicavel;

    Lista(boolean clicavel, Desenha<T> d) { this.clicavel = clicavel; desenha = d; }

    void trocar(List<T> novos) { itens = novos; notifyDataSetChanged(); }

    @Override public int getCount() { return itens.size(); }
    @Override public T getItem(int i) { return itens.get(i); }
    @Override public long getItemId(int i) { return i; }
    @Override public boolean areAllItemsEnabled() { return clicavel; }
    @Override public boolean isEnabled(int i) { return clicavel; }
    @Override public View getView(int i, View velha, ViewGroup pai) { return desenha.linha(itens.get(i), velha); }
}

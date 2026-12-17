# Padrões de acessibilidade (TalkBack)

Fonte: `lancador/` (Java nativo, o app que melhor resolve foco e ações do TalkBack) e `tarot-acessivel/` (página em WebView). Trechos copiados do código real; o arquivo e a função estão indicados.

## 1. Título como cabeçalho (navegação por títulos)
`lancador/.../TelaBase.java`
```java
if (Build.VERSION.SDK_INT >= 28) titulo.setAccessibilityHeading(true);
```

## 2. Faixa visual que o leitor não lê duas vezes
A faixa só aparece; quem fala é o `announceForAccessibility`.
```java
aviso.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
```

## 3. Falar uma mudança (anúncio + faixa que some)
`TelaBase.falar`
```java
protected void falar(String t) {
    if (titulo == null) return;
    titulo.announceForAccessibility(t);
    aviso.setText(t);
    aviso.setVisibility(View.VISIBLE);
    h.removeCallbacks(esconder);
    h.postDelayed(esconder, Math.min(9000, 3000 + t.length() * 45));
}
private final Runnable esconder = () -> aviso.setVisibility(View.GONE);
```

## 4. Levar o foco do TalkBack a uma view (depois de refazer a tela)
`TelaBase.focar` — a espera de 150 ms deixa a tela terminar de montar.
```java
protected void focar(View v) {
    if (v == null) return;
    h.postDelayed(() -> {
        v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), false);
        v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
    }, 150);
}
```
Use `focarTitulo()` ao abrir tela e `focar(botãoQueExistia)` ao voltar de um diálogo.

## 5. Ações do TalkBack num botão (menu "ações" do leitor)
`TelaBase` (botão da lista). Rótulo falado separado do texto, toque longo abre o menu, e cada ação aparece no menu de ações do TalkBack.
```java
if (falado != null) b.setContentDescription(falado);
b.setOnLongClickListener(v -> { if (!as.isEmpty()) menu(falado != null ? falado : texto, as); return true; });
b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
    @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        if (!as.isEmpty()) info.addAction(new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "ver todas as ações"));
        for (int k = 0; k < as.size(); k++) info.addAction(new AccessibilityAction(BASE_ACAO + k, (String) as.get(k)[0]));
    }
    @Override public boolean performAccessibilityAction(View host, int a, Bundle args) {
        int k = a - BASE_ACAO;
        if (k >= 0 && k < as.size()) { ((Runnable) as.get(k)[1]).run(); return true; }
        return super.performAccessibilityAction(host, a, args);
    }
});
```
`as` é uma lista de `{rótulo, Runnable}`. Mantenha o menu por toque longo também: quem não usa o menu de ações precisa do mesmo caminho.

## 6. Arrastar e soltar por ações (Android 14+)
`MainActivity.java` (item da grade): nomes próprios para as ações de arrastar.
```java
if (Build.VERSION.SDK_INT >= 34) {
    if (pegado == null) info.addAction(new AccessibilityAction(AccessibilityAction.ACTION_DRAG_START.getId(), "arrastar"));
    else if (pegado == it) info.addAction(new AccessibilityAction(AccessibilityAction.ACTION_DRAG_CANCEL.getId(), "cancelar o arrasto"));
}
```

## 7. Campo de texto com rótulo e teclado aberto
`TelaBase.pedirTexto`
```java
e.setContentDescription(rotulo);
...
dlg.setOnShowListener(x -> e.requestFocus());
dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
```
Botão com altura mínima de toque: `b.setMinHeight(dp(56));`. Estado de foco visível: `st.addState(new int[]{android.R.attr.state_focused}, foco);`.

## 8. Página em WebView: regiões que o leitor ouve
`tarot-acessivel/web/index.html` e `web/app.js`. Duas regiões escondidas (sem `role="status"`, para o TalkBack não dizer "status"): uma educada, uma urgente.
```html
<div id="fala" class="so-leitor" aria-live="polite" aria-atomic="true"></div>
<div id="alerta" class="so-leitor" aria-live="assertive" aria-atomic="true"></div>
```
```js
function falar(texto, urgente) {
  const r = urgente ? $('alerta') : $('fala');
  r.textContent = '';
  setTimeout(() => { r.textContent = texto; }, 60);   // espera: o leitor percebe até o mesmo texto repetido
  clearTimeout(falaRelogio[r.id]);
  falaRelogio[r.id] = setTimeout(() => { r.textContent = ''; }, 2500 + texto.length * 60);
}
```
Esvazie a região depois, para ela não ser lida ao passar o dedo. Nos apps pequenos a região se chama `#status` (`aria-live`).

## 9. Diálogos na WebView
`prompt()` e `confirm()` não funcionam na WebView: use um diálogo da própria página (`perguntar(texto, opcoes)` em `tarot-acessivel/web/app.js`, com `Promise`), com foco levado ao primeiro campo ao abrir e devolvido ao botão de origem ao fechar.

## 10. Configuração segura da WebView
`tarot-acessivel/.../MainActivity.java`
```java
WebSettings ws = web.getSettings();
float escala = getResources().getConfiguration().fontScale;
if (ws.getTextZoom() == 100 && Math.abs(escala - 1f) > 0.01f) ws.setTextZoom(Math.round(escala * 100)); // segue o tamanho de letra do sistema
ws.setJavaScriptEnabled(true);
ws.setAllowFileAccess(false);
web.addJavascriptInterface(new Ponte(this), "Android");
```
Métodos da ponte levam `@JavascriptInterface` e só devolvem texto, números ou booleanos (JSON como `String`).

## Regras que valem sempre
- Todo controle tem rótulo; toda ação é anunciada; nada depende de cor, gesto ou imagem.
- Texto do rótulo falado ≠ texto visível, quando o visível for curto (`setContentDescription`).
- Aparência e barras do sistema: `CONVENCOES.md` (`Visual.aplicarBarras`).

## Telas de ajustes (regras do Lançador 2.28)
`lancador/.../ConfigActivity.java` e `RespostasActivity.java`.

### Escolher uma opção
Até 4 opções: botões de opção na própria tela, sob um título (`seletor` chama `opcao`; o leitor diz "opção, marcada"). Mais que 4: uma `entrada` com o valor atual que abre a lista (`escolher`). Nada de Spinner nem caixa combinada: o popup do Spinner perde o foco do TalkBack.
```java
private void seletor(String rotulo, String resumo, String tituloLista, String[] nomes, int atual, AoEscolher ao) {
    if (nomes.length > 4) { entrada(rotulo, resumo, () -> escolher(tituloLista, nomes, atual, ao)); return; }
    cabecalho(rotulo);
    for (int k = 0; k < nomes.length; k++) { final int j = k;
        opcao(nomes[k], k == atual, () -> { focoRotulo = rotulo; ao.escolheu(j); desenhar(); }); }
}
```

### Nomes curtos
O nome do botão tem até uns 5 palavras: só o que a coisa é. O estado vem logo depois ("Voz, Gemini"). Explicação longa não vai no nome nem no texto falado: vai para a Ajuda. O menu principal mostra só o nome e, no máximo, uma palavra de estado.

### Ajuda na barra
O botão Ajuda fica na barra de baixo, ao lado de Voltar, sempre no mesmo lugar (`botaoAjuda`, preenchido por `ajudaSobre(secao)`). Abre a seção daquela tela na tela Ajuda (`secao` = `"ajuda:" + título`).

### Ajuda com assuntos que abrem e fecham
Cada assunto é um título de verdade (`setAccessibilityHeading(true)`), com `setStateDescription("aberto"/"fechado")` e as ações `ACTION_EXPAND`/`ACTION_COLLAPSE` do leitor. O texto aparece logo abaixo quando aberto. O HTML para ler fora do app sai do mesmo `ajuda.md`: `python3 lancador/ferramentas/ajuda-html.py` gera `lancador/ajuda.html` (um `<details>` por assunto).


# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).

## Estado Atual
Versão 1.31 (compilada, sem teste no aparelho): inclui a tela Diagnóstico (lista da 1.31 em `DIAG_LISTAS`, com os 15 itens da 1.30 que ficaram sem teste): tela `Diagnóstico` na tela inicial (`web/diagnostico.js`), lista por versão em `DIAG_LISTAS`, botões que alternam, nota por item, relatório guardado no aparelho e que dá para mandar. Relatórios por versão em `diagnosticos/<versão>.md`, bugs em `diagnosticos/BUGS.md`. Na versão nova, acrescentar a lista dela em `DIAG_LISTAS`. 1.30: 7 funcionaram, 0 com problema, 15 não testados.
Versão 1.30 (compilada, ainda **sem teste no aparelho**; testada só na página com Playwright): runas (baralhos Elder Futhark 24 e Futhark Mais Novo 16, textos curto/poético, nove runas que não invertem, tiragem Três Nornes) e I Ching (tela própria, três moedas por toque ou sacudida, 64 hexagramas, linhas que mudam, consultas guardadas).

## Próximo Passo
Fases 1 (runas) e 6 (I Ching) de `PLANO.md` feitas no código (13/12/2026). Falta: testar no aparelho com TalkBack (runas: fala dos textos; I Ching: sacudir e foco), a pessoa revisar os 64 textos em `web/iching-dados.js`, e compilar de novo se mudar algo. Texto das runas: edite `RUNAS-RASCUNHO.md` e rode `python3 ferramentas/gerar_runas.py` (refaz `web/runas-dados.js` e as imagens). Próximas: Fase 2 (ogham, sim ou não, pêndulo, carta do dia).

# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).

## Estado Atual
Versão 1.29 (Ajustes em categorias).

## Próximo Passo
Plano de outros oráculos (runas, ogham, I Ching, búzios e mais) em `PLANO.md`: só planejado, nada feito. Começa pela Fase 1 (runas) quando mandarem; rascunhos das runas em dois estilos estão em `RUNAS-RASCUNHO.md`, falta a revisão da pessoa.

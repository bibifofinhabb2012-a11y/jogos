# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).

## Estado Atual
Versão publicada: 1.29. No código, pronto e testado só na página (Playwright), **sem compilar e sem testar no aparelho**: runas (baralhos Elder Futhark 24 e Futhark Mais Novo 16, textos curto/poético, nove runas que não invertem, tiragem Três Nornes) e I Ching (tela própria, três moedas por toque ou sacudida, 64 hexagramas, linhas que mudam, consultas guardadas). `versionName` ainda é 1.29: subir para 1.30 ao mandarem compilar.

## Próximo Passo
Fases 1 (runas) e 6 (I Ching) de `PLANO.md` feitas no código (13/12/2026). Falta: testar no aparelho com TalkBack (runas: fala dos textos; I Ching: sacudir e foco), a pessoa revisar os 64 textos em `web/iching-dados.js`, e mandar compilar. Texto das runas: edite `RUNAS-RASCUNHO.md` e rode `python3 ferramentas/gerar_runas.py` (refaz `web/runas-dados.js` e as imagens). Próximas: Fase 2 (ogham, sim ou não, pêndulo, carta do dia).

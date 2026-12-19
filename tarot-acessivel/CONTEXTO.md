# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).
- **Planos e testes:** `PLANO.md` (fases dos oráculos); testes do motor do mapa: `node tarot-acessivel/ferramentas/testar_mapa.js` e `testar_sinastria.js`.

## Estado Atual
**Versão 1.48 enviada para compilar em 19/12/2026 (só testada no Chromium com Playwright, nada no TalkBack):** baralho embutido **Sibilla Italiana** (52 cartas, arte da dona, `web/sibilla/`, nomes em `SIBILLA_52` no `dados.js`, também em `PASTAS` do `mesa/mesa.js`; soma ~6,2 MB; o link da mesa só mostra a Sibilla depois de publicar o Worker). E o "Guardei na galeria" voltou a ser falado: o botão fica no popup modal Ações da tiragem, que deixa `#fala`/`#alerta` inertes, então `falar` também escreve numa região viva dentro do popup aberto (`falarNoPopup`); "Guardar a imagem" ganhou trava de 15 s contra guardar 2 ou 3 vezes. Lista em `DIAG_LISTAS`.
**Versão 1.47 enviada para compilar em 18/12/2026 (só testada no navegador com Playwright)**: correções de acessibilidade depois da 1.46. Texto órfão da tela inicial tirado; "Consultente" virou "Consulente"; apagar consulente agora apaga de vez (a migração `csMigrar()` recriava o consulente a cada abertura; tiragens soltas ganham `semConsulente`); Predefinições tirado; todo `<details>` nativo virou botão com `aria-expanded` (`web/detalhes.js`) porque o TalkBack lê o marcador como "triângulo de divulgação". Falta achatar os `<details>` criados por JavaScript (`csDesenharItem` e `somLinha`). Detalhe das versões 1.42 a 1.47: `HISTORICO.md`.
**A 1.46** (menos informação solta pro TalkBack: Início enxuto, popup "Consulente", Mais oráculos em 4 grupos, dois bugs corrigidos) saiu em APK e também não foi testada no aparelho. A 1.41 (telas enxutas) ficou preparada antes dela.

## Próximo Passo
1. Testar no TalkBack, no aparelho, tudo desde a 1.37 (nenhuma versão desde então foi testada lá): entrada e Consultar/Jogar agora/Repetir, os popups "Ações"/"Adicionar"/"Quem é"/oráculos, os `<details>` recolhidos (agora botões), Mais oráculos em grupos, sinastria por temas, consulentes (criar, apagar e reabrir o app depois), sons por oráculo, e as correções da 1.47 (texto órfão da tela inicial, Consultente/Consulente, apagar consulente, Predefinições fora, botões no lugar dos `<details>`). Lista detalhada por versão em `HISTORICO.md` e em `DIAG_LISTAS`.
2. Teste de temperamentos (Fase 10 do `PLANO.md`): esperar o arquivo de perguntas da pessoa.
3. Falta: mapa de Davison, GPS no mapa, lembrete diário da carta do dia, imagens do Ogham.
4. Ao compilar: subir versão, acrescentar a lista em `DIAG_LISTAS`, atualizar este arquivo (curto) e mandar o detalhe para `HISTORICO.md`.

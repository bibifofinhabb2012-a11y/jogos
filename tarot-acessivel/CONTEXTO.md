# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).
- **Planos e testes:** `PLANO.md` (fases dos oráculos); testes do motor do mapa: `node tarot-acessivel/ferramentas/testar_mapa.js` e `testar_sinastria.js`.

## Estado Atual
**Versão 1.47 enviada para compilar em 18/12/2026 (só testada no navegador com Playwright)**: correções de acessibilidade depois da 1.46. Texto órfão da tela inicial tirado; "Consultente" virou "Consulente"; apagar consulente agora apaga de vez (a migração `csMigrar()` recriava o consulente a cada abertura; tiragens soltas ganham `semConsulente`); Predefinições tirado; todo `<details>` nativo virou botão com `aria-expanded` (`web/detalhes.js`) porque o TalkBack lê o marcador como "triângulo de divulgação". Detalhe das versões 1.42 a 1.47: `HISTORICO.md`.
**A 1.46** (menos informação solta pro TalkBack: Início enxuto, popup "Consulente", Mais oráculos em 4 grupos, dois bugs corrigidos) saiu em APK e também não foi testada no aparelho. A 1.41 (telas enxutas) ficou preparada antes dela.

**Piloto de teste de acessibilidade automático (19/12/2026):** `node tarot-acessivel/ferramentas/testar_acessibilidade.js` (fluxo `teste-acessibilidade.yml`, manual ou em PR; não roda em push). Abre 38 de 47 telas e confere nome acessível, alt, foco em aria-hidden, `<details>`, ids repetidos. Resultado atual: 0 falhas e 0 avisos (nomes repetidos de aparência e diagnóstico distinguidos por aria-label). Corrigido a partir dele, ainda sem compilar e sem teste no aparelho: `<details>` criados por JavaScript (`somLinha` em `sons-oraculos.js` e `csDesenharItem` em `consulta-mesa.js`) agora viram botão com `aria-expanded` pelo `detalhesCriar()` de `detalhes.js`; ids repetidos da tela de montagem renomeados para `mo-titulo` e `mo-guardar` (antes `montagem.js` agia nos elementos da tela de material). Sem teste automático: consulente, consulta, embaralhar, mesa, material, pagina, baralho, carta, montagem (precisam de estado).

## Próximo Passo
1. Testar no TalkBack, no aparelho, tudo desde a 1.37 (nenhuma versão desde então foi testada lá): entrada e Consultar/Jogar agora/Repetir, os popups "Ações"/"Adicionar"/"Quem é"/oráculos, os `<details>` recolhidos (agora botões), Mais oráculos em grupos, sinastria por temas, consulentes (criar, apagar e reabrir o app depois), sons por oráculo, e as correções da 1.47 (texto órfão da tela inicial, Consultente/Consulente, apagar consulente, Predefinições fora, botões no lugar dos `<details>`). Lista detalhada por versão em `HISTORICO.md` e em `DIAG_LISTAS`.
2. Teste de temperamentos (Fase 10 do `PLANO.md`): esperar o arquivo de perguntas da pessoa.
3. Falta: mapa de Davison, GPS no mapa, lembrete diário da carta do dia, imagens do Ogham.
4. Ao compilar: subir versão, acrescentar a lista em `DIAG_LISTAS`, atualizar este arquivo (curto) e mandar o detalhe para `HISTORICO.md`.

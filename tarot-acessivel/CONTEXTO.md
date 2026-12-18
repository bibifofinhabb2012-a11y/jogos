# Ânima (pasta `tarot-acessivel`) — contexto
- **O que faz:** tarot virtual: tiragens viram imagem alinhada para mandar ao consulente, baralhos próprios por foto, embaralhar sacudindo, link da mesa para o consulente.
- **Tecnologia:** página em `web/` lida como assets dentro de WebView; Java em `app/` (`br.tarotacessivel.app`); ponte `Ponte.java` com `@JavascriptInterface`.
- **Integra com:** servidor `mesa/` (Cloudflare Worker `anima-mesa`); Windows em `pc/` (Electron) e teste em `pc-tauri/`; Lançador a lista em Mais apps.
- **Arquivos principais:** `web/index.html`, `web/app.js`, `web/anima.js` (perfis de oraculista, abertura, aparência), `web/consulta.js`, `app/src/main/java/br/tarotacessivel/app/Ponte.java`, `Baralhos.java`, `Sacudir.java`.
- **Fluxos:** `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), `anima-pc.yml`, `anima-mesa.yml`, `anima-pc-tauri.yml`.
- **Detalhe:** `ANOTACOES.md` (estado de hoje). Versões antigas em `HISTORICO.md`: leia só a seção (`grep -n '^## ' tarot-acessivel/HISTORICO.md`).
- **Planos e testes:** `PLANO.md` (fases dos oráculos); testes do motor do mapa: `node tarot-acessivel/ferramentas/testar_mapa.js` e `testar_sinastria.js`.

## Estado Atual
**Versão 1.46 enviada para compilar em 18/12/2026 (só testada no navegador com Playwright)**: menos informação solta pro TalkBack. Início perdeu os botões Jogar agora (virou atalho `cnv-jogar-agora` dentro de Nova consulta), Repetir fixo (virou ajuste liga/desliga em Aparência e abertura, desligado por padrão) e Atualizar o Ânima (a atualização agora só vive em Perfil e ajustes > Bateria e atualização). Nova consulta: o `<select>` "Quem é", que repetia o `<h3>` "Quem é o consulente" acima dele, virou popup (`cnv-consulente-abrir`), no estilo do popup de oráculos. Dois bugs de verdade corrigidos: um parágrafo de ajuda em Jogar agora (catálogo) misturava a descrição de dois botões diferentes (Cálculos e Mais oráculos) um atrás do outro; e `PREPARAR.inicio()` rodava cedo demais na abertura do app (antes de `consulta-mesa.js` carregar), então Repetir e "Voltar para a consulta em andamento" nunca apareciam direito na primeira tela, só depois de navegar e voltar. Mais oráculos: os 9 botões soltos viraram 4 grupos com `<h3>` (Rápidos, Corpo e símbolos, Palavras e frases, Lançamentos). Detalhe completo das versões 1.42 a 1.46: `HISTORICO.md`.
**Antes dela, a 1.41 (preparada, não compilada)**: telas enxutas — Início com 3 botões fixos, "um lugar para cada coisa" entre Consultar/Arquivo e baralhos/Perfil e ajustes. Detalhe em `HISTORICO.md`.

## Próximo Passo
1. Testar no TalkBack, no aparelho, tudo desde a 1.37 (nenhuma versão desde então foi testada lá): entrada e Consultar/Jogar agora/Repetir, os popups "Ações"/"Adicionar"/"Quem é"/oráculos, os `<details>` recolhidos, Mais oráculos em grupos, sinastria por temas, consulentes, sons por oráculo, e os dois bugs novos corrigidos na 1.46 (texto de ajuda em Jogar agora e Repetir/consulta em andamento aparecendo já na abertura do app). Lista detalhada por versão em `HISTORICO.md` e em `DIAG_LISTAS`.
2. Teste de temperamentos (Fase 10 do `PLANO.md`): esperar o arquivo de perguntas da pessoa.
3. Falta: mapa de Davison, GPS no mapa, lembrete diário da carta do dia, imagens do Ogham.
4. Ao compilar: subir versão, acrescentar a lista em `DIAG_LISTAS`, atualizar este arquivo (curto) e mandar o detalhe para `HISTORICO.md`.

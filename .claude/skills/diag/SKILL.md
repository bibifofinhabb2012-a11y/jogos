---
name: diag
description: Gera a página de diagnóstico (lista com botões que alternam, nota por item e relatório) de um app do repositório. Use quando a pessoa disser "diag <app>" ou "diagnóstico <app> [versão]".
---

# Diagnóstico de app

Gatilho: `diag <app>` ou `diagnóstico <app> [versão]` (ex.: `diag anima`, `diag lancador`). Sem versão, use a atual do app (`versionName` em `<app>/app/build.gradle`).

1. Leia só o `CONTEXTO.md` do app. Se existir `<app>/diagnosticos/<versão>.md`, **mostre-o** e pare (é o "diagnóstico <app> <versão>" para rever relatório antigo).
2. Rode `bash _padroes/ferramentas/diag-extrair.sh <app>`: ele já traz versão, novidades, pendências do último relatório e bugs corrigidos (extração por texto: confira se faz sentido). Monte a lista: (a) novidades da versão; (b) itens que ficaram "não testado" ou "com problema" no último relatório em `<app>/diagnosticos/`; (c) bugs de `diagnosticos/BUGS.md` que já foram corrigidos (conferir se voltaram); (d) regressão fixa do app (o que já funcionava). Texto de cada item: uma frase verificável. Aviso: o que já foi conferido e onde ("testado no navegador", "não testado").
3. Copie `.claude/skills/diag/modelo.html` para o scratchpad, troque `{{APP}}`, `{{VERSAO}}` e o bloco `AREAS`. Nome do app com acento como o usuário vê (Ânima, Lançador).
4. Publique como artefato privado (`publish_files`, ícone `checklist`; leia o `guide` de páginas antes da primeira publicação da sessão). Mande só o link e 2 linhas de como usar.
5. Quando ela colar o relatório: salve o texto num arquivo do scratchpad e rode `bash _padroes/ferramentas/diag-gravar.sh <app> <versão> <arquivo>`. Ele grava `<app>/diagnosticos/<versão>.md`, cria bug novo no `BUGS.md` para cada item "Com problema" e marca "Voltou em" quando um bug corrigido reaparece. Depois atualize o Estado Atual do `CONTEXTO.md` com o resumo que ele imprime e rode `fecha.sh`.
6. Apps com tela de Diagnóstico dentro (hoje só o Ânima: `web/diagnostico.js`, lista em `DIAG_LISTAS`): ao lançar versão nova, acrescente a lista dela lá. Nos outros apps a página fica só no chat.

Regras: não mexer em outro app além do pedido; não compilar nem ir para a `main` sem ordem; lista sem suposição de gênero.

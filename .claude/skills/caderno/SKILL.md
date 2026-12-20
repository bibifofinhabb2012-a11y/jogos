---
name: caderno
description: Anotar uma ideia no CADERNO.md ("Anote ...") ou listar as ideias por app ("Mostre as ideias"), e passar uma ideia feita para "Feitas". Use só com essas palavras ou quando a pessoa pedir para anotar ou listar ideias.
---

# Caderno de ideias

O `CADERNO.md` fica na raiz e tem três partes: `## Para fazer` (com `### <App>` por assunto), `## Desenvolvimento` (ideias já começadas) e `## Feitas`. Nunca leia o arquivo inteiro: ache a seção com `grep -n '^## \|^### ' CADERNO.md` e leia só o trecho necessário.

## "Anote ..."
1. Descubra o app citado (se não houver, use "Vários apps") e o título da ideia. Não pergunte.
2. Acrescente, no fim da seção `### <App>` de `## Para fazer` (crie a seção se não existir), neste formato:
   `- **<título curto>** (anotada em DD/MM/AAAA)` e embaixo, com dois espaços de recuo, um ou mais itens `  - <detalhe>` com o que a pessoa disse, sem inventar.
3. Pare. Nada de implementar nem comentar a ideia. Responda em uma linha: "Anotado em <App>.". O arquivo é da raiz, então ele entra no próximo commit da branch de trabalho (com `[skip ci]`).

## "Mostre as ideias"
1. Liste por app, só os títulos (`grep -n '^### \|^- \*\*' CADERNO.md`, cortando em `## Feitas`), com as ideias de `## Desenvolvimento` marcadas como "em andamento".
2. Uma linha por ideia, sem detalhes. Se a pessoa pedir um app ou uma ideia, aí leia só aquele trecho.

## Ideia feita
Quando a pessoa mandar compilar uma versão que realiza uma ideia, mova a ideia para `## Feitas` com a versão (`nova-versao` avisa).

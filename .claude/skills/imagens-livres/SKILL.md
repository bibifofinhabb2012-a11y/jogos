---
name: imagens-livres
description: Buscar e escolher imagens livres do Wikimedia Commons para os apps (fotos do exemplo do Linear Video, cartas do Ânima etc.). A rede da sessão recebe 429 do Commons, então a busca roda no GitHub Actions. Use só quando pedirem imagens novas.
---

# Imagens livres (Wikimedia Commons)

- A rede da sessão recebe 429 do Commons. Não tente baixar daqui: a busca roda no GitHub Actions, no fluxo "Buscar imagens no Wikimedia Commons" (`.github/workflows/commons-imagens.yml`).
- O fluxo usa o texto de busca da variável `BUSCA` (hoje `Lenormand`). `.github/commons/buscar.py` grava `commons-candidatos/lista.json` e as miniaturas na branch `imagens-candidatas`. Cada item traz url, largura, altura, `licenca` e `autor`. O fluxo roda quando o arquivo dele ou `.github/commons/**` mudam num push, ou à mão (só vale à mão depois de estar na `main`).
- Busca nova: troque `BUSCA` no fluxo e faça o push. Se `commons-candidatos/lista.json` já existe na branch, o fluxo pula a busca; apague esse arquivo na branch antes.
- `.github/commons/baixar.py` baixa os escolhidos em 900 px de altura, mas hoje só conhece os baralhos de Lenormand da BnF. Para outros temas, acrescente a lista no próprio script.

## Como escolher
1. Puxe a branch (`git fetch origin imagens-candidatas`) e leia o `lista.json` com um script, em vez de abrir miniatura por miniatura. Filtre por licença: domínio público e CC0 primeiro; CC BY e CC BY-SA exigem crédito.
2. Olhe só as miniaturas dos finalistas (`node _padroes/ferramentas/captura.js` ou leitura direta de poucas imagens).
3. Reduza para o tamanho que o app precisa (JPEG, até uns 900 px) antes de pôr na pasta do app.
4. Registre autor, licença e endereço da página nos créditos do app (como "Como jogar" no Meu Bebê). Imagem sem licença clara fica de fora.

Sem chave no repositório. Commit na branch de trabalho com `[skip ci]`.

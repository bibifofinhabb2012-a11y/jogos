---
name: freesound
description: Buscar e escolher sons do Freesound para os apps (Meu Bebê etc.). A rede da sessão recebe 403 do Freesound, então a busca roda no GitHub Actions. Use só quando pedirem sons novos.
---

# Sons do Freesound

- A rede da sessão recebe 403 do Freesound (mesmo com acesso completo). Não tente baixar daqui.
- A busca roda no GitHub Actions: fluxo "Buscar sons no Freesound" (`.github/workflows/freesound.yml`), com o segredo `FREESOUND_API_KEY` do repositório. Os candidatos vão para a branch `sons-candidatos`, com `creditos.json`.
- Depois: puxe a branch, passe no classificador e mande para ela só os melhores.
- Sons do Meu Bebê ficam em `meu-bebe/sons/` e entram no jogo com `python3 meu-bebe/ferramentas/embutir_sons.py`. Registre autor e licença nos créditos de "Como jogar".
- Nada de chave no repositório.

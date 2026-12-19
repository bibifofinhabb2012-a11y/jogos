# Automações fixas do repositório

Tudo abaixo roda sem ninguém pedir. Nada aqui compila app nem faz push.

## Fluxos do GitHub (só valem depois de estar na `main`)
- `teste-acessibilidade.yml`: em push na `main` e em pull request que mexe em `tarot-acessivel/web/**`, e toda segunda. Abre as 47 telas do Ânima e 19 cenários com dados de mentira. Falha se achar erro estrutural; o motivo de cada falha vem no resumo da execução. O teste é `tarot-acessivel/ferramentas/testar_acessibilidade.js` (`A11Y_VERBOSO=1` lista cada cenário).
- `teste-acessibilidade-apps.yml`: o mesmo tipo de teste para Linear Video, Estúdio Subliminal, Voz Inteira, Meu Bebê, Orfeu e Figurinhas (`node _padroes/a11y/rodar.js [app]`). Motor compartilhado em `_padroes/a11y/auditar.js`; como abrir cada app em `_padroes/a11y/apps.js`. App com `rigido: true` derruba o fluxo se aparecer falha; com `false` só relata. Meu Bebê está em `false` até trocar o `<details id="ajuda">` por botão com `aria-expanded`. App novo em WebView: acrescentar uma linha em `apps.js`.
- `validar-mudancas.yml`: em todo pull request. Falha só se entrar keystore, `.env` ou texto que parece chave ou token. Avisa se o app mudou sem subir `versionCode`, se subiu a versão sem mexer em `novidades.txt` e se o `CONTEXTO.md` do app não entrou. Script: `.github/scripts/validar-mudancas.sh <base> <topo>`.
- `motivo-da-falha.yml`: quando qualquer outro fluxo falha, escreve a etapa que quebrou e o motivo, sem abrir o log (resumo, artefato `motivo-da-falha` e comentário no commit). Fluxo novo: acrescentar o nome dele na lista `workflows:` do arquivo. Script: `.github/scripts/motivo-da-falha.sh`.
- `copia-atrasada.yml`: só no `elliphas/apps`, todo dia. Falha se houver commit do original esperando há mais de 36 horas.

## Como mudar ou desligar
- Mudar o que um fluxo confere: editar o arquivo dele ou o script em `.github/scripts/`. Tudo é texto; rode o script à mão num repositório de teste antes.
- Desligar um fluxo: Actions, escolher o fluxo, menu dos três pontos, "Disable workflow". Nada é apagado.

## O que não é automático
- Telas de jogo e as que só abrem com resposta do app Android (Meu Bebê, `refinar` do Orfeu) ficam parcialmente sem teste.
- Teste no aparelho com TalkBack (câmera, microfone, sensor, ordem de foco, fala real).
- Compilar e lançar versão: só com ordem direta (skill `nova-versao`).

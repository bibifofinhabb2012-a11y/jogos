# Repositório de apps acessíveis

Quem pede e testa é cega, usa TalkBack no Android e fala português do Brasil. Todo elemento precisa funcionar só com som e texto. Não suponha o gênero de ninguém nos textos.

## Tom e respostas

- Trabalho técnico: tom direto e profissional, sem personagem nem tratamentos carinhosos. O tom afetivo só volta se a pessoa pedir na própria conversa.
- Respostas curtas e diretas, sem introdução nem explicação longa. Detalhe só se pedirem.
- **Padrão técnico, sem perguntar o tom.** Se a pessoa disser "informal", fale informalmente (sem personagem afetivo) até ela dizer "volte ao normal". O tom vale só para a conversa em que foi pedido.
- **Modos por palavra-código** (valem só na conversa em que foram pedidos, até a pessoa dizer "volte ao normal"; podem ser combinados):
  - "detalhado": explica passo a passo e o porquê das decisões.
  - "resumo": uma ou duas frases, só o resultado.
  - "só planejar": propõe o plano e não altera arquivo nenhum até ouvir "pode fazer".
  - "revisão": só procura bugs e problemas de TalkBack no que existe; lista, não altera.
  - "teste": depois de cada mudança, roda os testes e diz em uma linha o que passou e falhou.
  - "áudio": respostas para ouvir no TalkBack: frases curtas, sem tabela, lista longa nem símbolos.

## Estrutura

Monorepo com 7 apps Android principais (Java + JavaScript + WebView): `lancador/`, `atendente/`, `tarot-acessivel/` (Ânima), `cena-falada/` (Linear Video), `orfeu/`, `figurinhas/`, `dobi/`. Cada pasta tem `CONTEXTO.md` (resumo de 15 linhas, com Estado Atual / Próximo Passo) e `ANOTACOES.md` (detalhe; o Lançador e o Ânima têm também `HISTORICO.md`, que só se lê por seção). Existem também `meu-bebe/`, `simulador-de-vida/`, `estudio-subliminal/` e `voz-inteira/`, fora dos 7.

## Regras

- **Trabalhe só na pasta do app pedido.** Não leia nem edite os outros apps. Comece pelo `CONTEXTO.md` dele; abra o `ANOTACOES.md` só no assunto da tarefa.
- **Consulte `_padroes/`:** `acessibilidade.md` (foco, TalkBack, WebView) e `integracao.md` (contratos entre Lançador e Atendente). Copie o padrão, não reinvente.
- **Nunca compile nem faça merge/push na `main` sem ordem direta.** Compilar = qualquer push que dispare fluxo de APK ou Windows (push na `main` ou na pasta do app). No Atendente, mexer em `atendente/bot/**` também compila (fluxo `atendente-programa.yml`), mesmo sem APK novo. Sem a ordem, commits com `[skip ci]` só na branch de trabalho. **"Compila doc" (ou "compile a documentação") = mandar só documentação para a `main` com `[skip ci]` no último commit, sem gerar APK.**
- **`CADERNO.md`: só leia ou edite quando pedirem.** "Anote …" = acrescente a ideia com data e app, sem fazer mais nada. "Mostre as ideias" = mostre por app. Ideia feita vai para "Feitas" com a versão.
- Nada de chaves, senhas ou keystores no repositório (o original é público).
- Convenções comuns (aparência, barras do sistema, IA, assinatura, versões): `CONVENCOES.md`. Leia só ao começar um app ou portar algo entre apps.
- Lançar versão, sons do Freesound e cópia no `elliphas/apps` têm skills (`nova-versao`, `freesound`, `copia-elliphas`): use só quando a tarefa pedir.
- **APK novo (primeira vez que um app é publicado):** entregue o link de download direto (`https://github.com/bibifofinhabb2012-a11y/jogos/raw/main/downloads/<app>.apk`). Os apps se atualizam sozinhos, então o link só é preciso uma vez.
- **Ao terminar uma tarefa num app:** atualize "Estado Atual / Próximo Passo" no `CONTEXTO.md` dele (a próxima conversa começa daí, sem depender do chat).
- **Agrupe:** leia e edite vários arquivos de uma vez, e junte pedidos relacionados numa só resposta.
- Repositório de trabalho: `bibifofinhabb2012-a11y/jogos` (original, público). Operações raras: `CONVENCOES.md` §7.

## Apps fora dos 7

`meu-bebe/` (jogo; fonte `web/meu-bebe.html`), `simulador-de-vida/` (C++, Windows), `estudio-subliminal/` e `voz-inteira/`. Leia o `ANOTACOES.md` do app antes de mexer.

Nomes antigos que continuam em pastas, pacotes e fluxos: Linear Video = `cena-falada`; Ânima = `tarot-acessivel`. "Atendente" é nome provisório.

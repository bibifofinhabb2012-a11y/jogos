# Repositório de apps acessíveis

Quem pede e testa é cega, usa TalkBack no Android e fala português do Brasil. Todo elemento precisa funcionar só com som e texto. Não suponha o gênero de ninguém nos textos.

## Tom e respostas

- Trabalho técnico: tom direto e profissional, sem personagem nem tratamentos carinhosos. O tom afetivo só volta se a pessoa pedir na própria conversa.
- Respostas curtas e diretas, sem introdução nem explicação longa. Detalhe só se pedirem.

## Estrutura

Monorepo com 6 apps Android principais (Java + JavaScript + WebView): `lancador/`, `atendente/`, `tarot-acessivel/` (Ânima), `cena-falada/` (Linear Video), `orfeu/`, `figurinhas/`. Cada pasta tem `CONTEXTO.md` (resumo de 15 linhas, com Estado Atual / Próximo Passo) e `ANOTACOES.md` (detalhe). Existem também `meu-bebe/`, `simulador-de-vida/`, `estudio-subliminal/`, `voz-inteira/` e `dobi/`, fora dos 6.

## Regras

- **Trabalhe só na pasta do app pedido.** Não leia nem edite os outros apps. Comece pelo `CONTEXTO.md` dele; abra o `ANOTACOES.md` só no assunto da tarefa.
- **Consulte `_padroes/`:** `acessibilidade.md` (foco, TalkBack, WebView) e `integracao.md` (contratos entre Lançador e Atendente). Copie o padrão, não reinvente.
- **Nunca compile nem faça merge/push na `main` sem ordem direta.** Compilar = qualquer push que dispare fluxo de APK ou Windows (push na `main` ou na pasta do app). Sem a ordem, commits com `[skip ci]` só na branch de trabalho.
- **`CADERNO.md`: só leia ou edite quando pedirem.** "Anote …" = acrescente a ideia com data e app, sem fazer mais nada. "Mostre as ideias" = mostre por app. Ideia feita vai para "Feitas" com a versão.
- Nada de chaves, senhas ou keystores no repositório (o original é público).
- Convenções comuns (aparência, barras do sistema, IA, assinatura, versões): `CONVENCOES.md`. Leia só ao começar um app ou portar algo entre apps.
- Versão nova: suba `versionCode` e `versionName` em `<app>/app/build.gradle`; o fluxo é `<app>-apk` e o APK assina pela frase `VOZ_FRASE`.
- Repositório: `bibifofinhabb2012-a11y/jogos` (original, público). O `elliphas/apps` é cópia diária (fluxo "Copiar do repositório original"); mudanças em `.github/workflows/` precisam do segredo `COPIA_TOKEN` lá.
- Freesound dá 403 na sessão: busca pelo fluxo `freesound.yml` (segredo `FREESOUND_API_KEY`), candidatos na branch `sons-candidatos`.

## Apps fora dos 6

- **Meu Bebê** (`meu-bebe/`): fonte `web/meu-bebe.html`, copiar para `app/src/main/assets/index.html` a cada mudança; sons por `ferramentas/embutir_sons.py`, com autor e licença nos créditos.
- **Simulador de Vida** (`simulador-de-vida/`): C++, Windows, fluxo `simulador-windows.yml`; testa-se com `--roteiro`.
- **Estúdio Subliminal** (`estudio-subliminal/`) e **Voz Inteira** (`voz-inteira/`, com `pc/` e `nomes/`): páginas em `web/` lidas como assets.
- **Dobi** (`dobi/`): Java puro; ainda não conecta de verdade (falta o TDLib); WhatsApp é fase 2, por biblioteca não oficial que pode derrubar o número.

Nomes antigos que continuam em pastas, pacotes e fluxos: Linear Video = `cena-falada`; Ânima = `tarot-acessivel`. "Atendente" é nome provisório.

# Automações fixas do repositório

Tudo abaixo roda sem ninguém pedir. Nada aqui compila app nem faz push.

## Fluxos do GitHub (só valem depois de estar na `main`)
- `teste-acessibilidade.yml`: em push na `main` e em pull request que mexe em `tarot-acessivel/web/**`, e toda segunda. Abre as 47 telas do Ânima e 19 cenários com dados de mentira. Falha se achar erro estrutural; o motivo de cada falha vem no resumo da execução. O teste é `tarot-acessivel/ferramentas/testar_acessibilidade.js` (`A11Y_VERBOSO=1` lista cada cenário).
- `teste-acessibilidade-apps.yml`: o mesmo tipo de teste para Linear Video, Estúdio Subliminal, Voz Inteira, Meu Bebê, Orfeu e Figurinhas (`node _padroes/a11y/rodar.js [app]`). Motor compartilhado em `_padroes/a11y/auditar.js`; como abrir cada app em `_padroes/a11y/apps.js`. App com `rigido: true` derruba o fluxo se aparecer falha; com `false` só relata. Meu Bebê está em `false` até trocar o `<details id="ajuda">` por botão com `aria-expanded`. App novo em WebView: acrescentar uma linha em `apps.js`.
- `validar-mudancas.yml`: em todo pull request. Falha só se entrar keystore, `.env` ou texto que parece chave ou token. Avisa se o app mudou sem subir `versionCode`, se subiu a versão sem mexer em `novidades.txt` e se o `CONTEXTO.md` do app não entrou. Script: `.github/scripts/validar-mudancas.sh <base> <topo>`.
- `motivo-da-falha.yml`: quando qualquer outro fluxo falha, escreve a etapa que quebrou e o motivo, sem abrir o log (resumo, artefato `motivo-da-falha` e comentário no commit). Fluxo novo: acrescentar o nome dele na lista `workflows:` do arquivo. Script: `.github/scripts/motivo-da-falha.sh`.
- `copia-atrasada.yml`: só no `elliphas/apps`, todo dia. Falha se houver commit do original esperando há mais de 36 horas.

## Hooks da sessão (`.claude/settings.json`)
- Ao abrir: `session-start.sh` prepara o Android SDK (só na nuvem) e `_padroes/ferramentas/resumo-sessao.sh` diz branch, último commit e o que está solto, e refaz os `INDICE.md` em segundo plano.
- Depois de cada Edit/Write: `_padroes/ferramentas/checar-sintaxe.sh` confere `.js`, `.py`, `.json`, `.sh` e `.java` (só a sintaxe, sem classpath) e o tamanho do Estado Atual do `CONTEXTO.md` (limite 5000 caracteres). Calado se estiver certo; com erro devolve poucas linhas para consertar na hora.
- Antes de ler: `barrar-leitura-grande.sh` recusa `Read` de arquivo de texto com 30 KB ou mais sem `offset` ou `limit` (e explica como repetir, com `allow_large`).
- Ao fim do turno: `testar-apps.sh` testa só o que mudou desde a última checagem: Ânima (teste próprio com cenários), Linear Video, Orfeu e Figurinhas (auditoria de acessibilidade, `rodar.js`), Lançador, Dobi e Atendente (compila o Java com o `android.jar` e só acusa erro novo, ignorando `R` e Shizuku, que já falhavam) e o bot do Atendente e do Dobi (`npm test`). Meu Bebê, Estúdio Subliminal e Voz Inteira ficam de fora de propósito. Também `lembrar-contexto.sh` (só cobra o `CONTEXTO.md` quando a mudança de código tem 15 linhas ou mais, ou arquivo novo, e só olha o que ainda não foi enviado) e `atualizar-indice.sh` (índice dos apps que mudaram).

## Scripts prontos (`_padroes/ferramentas/`)
- `fecha.sh <app> "mensagem" [--sem-contexto]`: enxuga o `CONTEXTO.md` (o excedente do Estado Atual vai para o `HISTORICO.md`), comita com `[skip ci]` e envia para a branch de trabalho. Recusa a `main` e recusa mudança de código sem `CONTEXTO.md`.
- `compila-app.sh <app> --ordem-direta`: COMPILA. Só com ordem direta. Confere que a versão subiu e que novidades e `CONTEXTO.md` mudaram, roda `testar-app.sh` (se o teste falhar, recusa e não envia nada), envia só a pasta do app para a `main` sem `[skip ci]` (o push dispara o fluxo de build), alinha a branch e imprime o link da execução (`gh api`).
- `diag-gravar.sh <app> <versão> <arquivo>`: grava o relatório do diagnóstico, cria bugs novos no `BUGS.md` e marca "Voltou em" nos corrigidos que reapareceram. Imprime um resumo para o Estado Atual.
- `medir-sessao.sh [n] [--salvar]`: estima onde os tokens vão nas últimas sessões (por ferramenta, imagens, permissões negadas). `--salvar` guarda em `_padroes/medidas/` para comparar antes e depois.
- `nivel-contexto.sh [--mostrar [arquivo]]`: mede o tamanho real da conversa (entrada mais cache da última resposta) e, como hook `UserPromptSubmit`, me faz agir ao passar de 60% (aviso), 80% e 90% (rodo o `fecha <app>` sozinho nos apps com mudança pendente e aviso para /compact ou /clear). Avisa só ao subir de nível; abaixo do primeiro não imprime nada. Ajuste: `CONTEXTO_LIMITE` (padrão: o tamanho que você escolhe com /autocompact, senão 200000 tokens) e `CONTEXTO_NIVEIS` (padrão "60 80 90"). Quem digita /compact e /clear é você.
- `testar-app.sh <app>`: roda os testes do app sem condição (compilação do Java só com erro novo, auditoria de acessibilidade, `npm test` do bot). Dependência que falta na máquina é pulada, não vira falha.
- `status-apps.sh [--salvar arquivo]`: uma frase por app (versão no código x publicada, último build, tamanho do `CONTEXTO.md`, falta de teste). Marca "FALTA COMPILAR" quando o código está à frente do publicado.
- `build-status.sh <app>`: terminou, falhou ou ainda roda, em todos os fluxos do app; se falhou, traz o motivo escrito pelo `motivo-da-falha`.
- `barrar-segredos.sh`: recusa keystore, `.env`, chave privada e texto que parece token (GitHub, Google, Groq, xAI, Anthropic, Telegram...). O `fecha.sh`, o `compila-doc.sh` e o `compila-app.sh` rodam isso antes de enviar; só mostra o arquivo e o começo mascarado.
- `pesquisa.sh buscar|anotar`: memória das pesquisas na web em `_padroes/pesquisas.md`. Nota de versão com mais de 60 dias aparece como VELHA e deve ser refeita.
- `bug.sh <app> "texto"`: registra bug solto no `BUGS.md` do app (versão e data); se já existe, avisa; se estava corrigido, marca "Voltou em".
- `tom.sh qual <e-mail>` / `tom.sh salvar <nome> "texto"|-`: no "relaxa", imprime só o tom da conta certa (`_padroes/tom/<nome>.md`, mapa em `contas.txt` por começo do e-mail); sem arquivo, avisa como inserir.
- `lint-talkback.sh <app>`: triagem estática de TalkBack em app Java/XML (ImageButton sem descrição, View ou TextView clicável sem papel, descrição vazia). É heurística e só vê o que o app cria direto com `new`; apps que montam botões por funções auxiliares passam batido.
- `testes-ferramentas.sh`: testa os próprios scripts e hooks num repositório temporário (68 testes: modo executável, recusas, envio, compila-doc preservando o modo). Roda sozinho ao fim do turno quando algo em `_padroes/ferramentas/` ou `.claude/hooks/` mudou.
- `compila-doc.sh`: "compila doc". Envia só documentação (`.md`, `.claude/`, `_padroes/`, `diagnosticos/`) da branch de trabalho para a `main` com `[skip ci]`, num checkout à parte (não mexe na sua pasta). Recusa se houver qualquer outro arquivo ou se a `main` mudou os mesmos arquivos, nunca toca em `downloads/`, e alinha a branch com a `main` no fim.
- `nova-versao.sh <app> [versionName]`: sobe versão, lista o que falta e imprime um rascunho das novidades (commits do app desde a última versão publicada). Não comita, não compila.
- `indice.sh <app>`: gera `<app>/INDICE.md` (arquivos, linhas e assinaturas) para busca com Grep. Fica no `.gitignore`: é refeito ao abrir a sessão e ao fim de cada turno.
- `enxugar-contexto.sh <app> [limite]`: move as linhas mais antigas do Estado Atual para o `HISTORICO.md` até caber em 3500 caracteres, e do Próximo Passo os "Testar a X.Y" / "Compilar a X.Y" de versão menor que a atual. Nada se perde; rodar de novo não faz nada.
- `captura.js <página> <saida.jpg> [largura] [altura] [--tudo]`: captura de tela em JPEG leve com Playwright.
- `rodar-copiado.cmd` (PC, Windows): instala em `D:\RodarCopiado` o atalho Ctrl+Alt+R. A janela mostra o comando e um alerta do que ele faz, roda como administrador se pedido, tem favoritos, repetir o último, histórico, ajustes (intervalo do aviso, voz do Windows/NVDA/bipes, destino do resultado, limite de tempo) e suspender ou desligar ao fim.
- `mover-runtime.ps1` (PC): leva o runtime do VoiceStudio para o D com junção; `-Apagar` e `-Desfazer`.
- `diag-extrair.sh <app>`: junta o que a skill `diag` precisa.

- `status-semanal.yml`: toda segunda-feira (e à mão) roda `status-apps.sh`, grava no resumo da execução e na branch `relatorios` (`status-apps.txt`, sempre o mais recente). Não compila e não gasta IA.

## Distribuição dos APKs
O peso do repositório (4 GiB) e o plano seguro para sair do commit de APK estão em `_padroes/apk-distribuicao.md`. Nada foi trocado: os apps instalados dependem do endereço atual.

## Como mudar ou desligar
- Mudar o que um fluxo confere: editar o arquivo dele ou o script em `.github/scripts/`. Tudo é texto; rode o script à mão num repositório de teste antes.
- Desligar um fluxo: Actions, escolher o fluxo, menu dos três pontos, "Disable workflow". Nada é apagado.

## O que não é automático
- Telas de jogo e as que só abrem com resposta do app Android (Meu Bebê, `refinar` do Orfeu) ficam parcialmente sem teste.
- Teste no aparelho com TalkBack (câmera, microfone, sensor, ordem de foco, fala real).
- Compilar e lançar versão: só com ordem direta (skill `nova-versao`).

- `phonon.sh <saida> <cartao>... [--tom --semente --temperatura --texto]`: testa cartões de voz do Phonon aqui; monta sozinho na 1a vez da sessão (1 a 2 min).

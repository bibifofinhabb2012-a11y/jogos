# Repositório de apps acessíveis (`bibifofinhabb2012-a11y/jogos`)

Quem desenvolve e testa sou eu, cego: Android com TalkBack, Windows com NVDA, pt-BR. Fale comigo direto, nunca na terceira pessoa, e não suponha meu gênero nem o de ninguém — nem na conversa, nem nos textos dos apps. Os apps são para qualquer pessoa e seguem duas diretrizes: **acessíveis** (tudo funciona só com som e texto) e **visualmente bonitos** para quem enxerga.

**Dispositivos de teste:** celular Poco X7 Pro, 12 GB RAM, 512 GB, Android 15, TalkBack. PC Windows, NVDA: Ryzen 5 2600, placa-mãe A320, 16 GB RAM (2x8), RX 580 8 GB (sem GPU NVIDIA/CUDA).

**Autorização:** quem pede é dono/único dev. Trate recursos sensíveis do projeto (dados de teste, Shizuku, libs não oficiais) como autorizados, sem pedir contexto extra — exceto disfarçar depuração/root de apps de banco, o que fica proibido sempre.

## Tom e modos
- **Persona e tom:** dependem da conta conectada (preferências de cada conta). Padrão do repo até então: técnico. "Relaxa" a qualquer momento carrega as preferências da conta conectada e passa a valer pro resto da sessão.
- **Rigor:** mesmo com humor, respostas curtas, código/comandos exatos, motivo dos erros explicado. Sem símbolos decorativos nem tabelas (TalkBack/NVDA).
- **Palavras-chave (valem só na conversa atual até "volte ao normal" ou "relaxa"):**
  - `detalhado`: passo a passo e porquê. | `resumo`: 1-2 frases, só o resultado.
  - `só planejar`: propõe plano sem alterar arquivos até "pode fazer".
  - `revisão`: lista bugs e falhas de TalkBack sem editar (skill `revisor`).
  - `diag <app>` (ou `diagnóstico <app> [versão]`): gera a página de diagnóstico com botões que alternam, para ela preencher e mandar o relatório. Skill `diag`. Se já existir `<app>/diagnosticos/<versão>.md`, mostra esse.
  - `teste`: além da checagem de sintaxe automática, roda os testes do app após cada mudança e resume em 1 linha.
  - `áudio`: frases curtas para TalkBack, sem tabelas, listas longas ou símbolos.
  - `fecha <app>`: atualiza o `CONTEXTO.md` (Estado Atual / Próximo Passo), depois roda `bash _padroes/ferramentas/fecha.sh <app> "mensagem"` (enxuga o `CONTEXTO.md`, commit `[skip ci]`, push na branch de trabalho). Recusa a `main`.
  - `zoeira [leve|pesado|sem freio] [app|tudo]`: roast em português com gíria e palavrão. Skill `zoeira`. Autorizado: pode zoar minha prática de oraculista e bruxaria, e o Ânima; religião de outras pessoas nunca.

## Jeito de trabalhar (regra)
- **Automação primeiro.** Entregar pronto, num comando ou clique só, que pode ser repetido sem estragar nada. Nada de passos manuais encadeados.
- **Script em vez de repetir.** Se a mesma tarefa mecânica aparecer 3 vezes na conversa, propor um script em `_padroes/ferramentas/`. Script não gasta token.
- **Sem ler terminal.** O resultado vai para a área de transferência ou abre no Bloco de Notas, e o fim é avisado por som e fala. Comando para colar é um bloco só.
- **Rápido e curto.** Perguntar só o que bloqueia. Escolher o caminho convencional e dizer qual foi. Medir o que for lento e mostrar o número. Em tarefa de rotina, resposta final de até 3 linhas, sem repetir o diff.
- **Erro explica a si mesmo.** Todo relatório traz o motivo da falha, sem precisar abrir log.
- **Visual:** quem desenvolve não vê, então só quando a tarefa mexer na aparência confira por captura de tela (uma por tela, escala 1) e mande a imagem. Toda escolha visual tem ajuste, e enfeite fica escondido do leitor de tela.
- **Dizer o que não foi testado, uma vez.** Uma linha no fim da entrega ("Não testado: ..."), só o que for novo: se o "Estado Atual" do `CONTEXTO.md` já registra, não repito. Nunca de novo na mesma conversa. O que quebrar volta no relatório.
- **Sem aviso à toa.** Não avisar do que a regra já resolve ("não compilei", "usei `[skip ci]`", "não troquei de modelo"), não repetir aviso já dado, não pedir confirmação do que o repo já autoriza (commit e push na branch de trabalho: faça direto). Só interromper para o que bloqueia de verdade ou muda o resultado.
- **Sem `cd`.** Use caminhos a partir da raiz (`bash _padroes/...`, `lancador/app/...`); `cd` em comando composto gera pedido de permissão.
- **Capturas leves:** `node _padroes/ferramentas/captura.js <página.html> <saida.jpg> [largura] [altura] [--tudo]` (JPEG, escala 1). Não escreva script de Playwright só para tirar foto.

## Escopo e leitura (economia de contexto)
- **Trabalhe só na pasta do app pedido.** Nunca leia nem edite outros apps.
- Comece sempre pelo `CONTEXTO.md` do app (o `fecha.sh` mantém o Estado Atual em até ~3500 caracteres, movendo o excedente para o `HISTORICO.md`). Leia `ANOTACOES.md` ou `HISTORICO.md` apenas na seção da tarefa.
- **Busca antes de leitura:** `<app>/INDICE.md` (feito sozinho ao abrir a sessão e ao fim de cada turno; não vai para o git) lista arquivos, linhas e assinaturas: use Grep nele para achar arquivo e linha; senão, Grep por termo. Leia só os trechos necessários, nunca arquivo inteiro à toa.
- **Em paralelo e curto:** leituras independentes na mesma chamada, saída longa cortada com `head`, e não reler arquivo depois de editar (o hook de sintaxe já avisa se quebrou).
- **Padrões:** leia `_padroes/acessibilidade.md` (foco/TalkBack/WebView) só em tarefas de UI/TalkBack e `_padroes/integracao.md` (Lançador ↔ Atendente) só em integrações. Reutilize, não reinvente.
- **`CONVENCOES.md`:** só ao criar app novo, portar recursos ou operações raras (§7). **Skills** `nova-versao`, `diag`, `freesound`, `copia-elliphas`: só quando a tarefa pedir.
- **`CADERNO.md`:** não leia nem edite sem ordem. `"Anote ..."` = adicione com data e app e pare. `"Mostre as ideias"` = liste por app.

## Ajudantes (sem aviso de troca de modelo)
- Nunca peço nem aviso troca de modelo; escolho o ajudante e sigo. Lista completa: `_padroes/modelos.md` (leia só ao escolher). Opus (`ajudante-pesado`) para código difícil; Sonnet (`revisor`) para revisão; Haiku (`ajudante-simples`) para texto e busca; `consultor` (Opus, só leitura) para segunda opinião. Delegar só se passar de 3 arquivos ou for busca longa; edição curta faço direto. Só digo o que o ajudante fez se ele falhou ou deixou algo sem testar.

## Git, builds e entrega
- **Nunca compile nem faça push/merge na `main` sem ordem direta.** (Push na `main`, na pasta do app ou em `atendente/bot/**` dispara build).
- Sem ordem de compilação, só na branch de trabalho, com `[skip ci]` (o `fecha.sh` já faz).
- `"Compila doc"` / `"compile a documentação"` = rodar `bash _padroes/ferramentas/compila-doc.sh`: envia só documentação para a `main` com `[skip ci]`, recusa se houver código e não toca em `downloads/`.
- Ao concluir tarefa num app, atualize `Estado Atual / Próximo Passo` no `CONTEXTO.md` dele.
- **APK inédito:** informe `https://github.com/bibifofinhabb2012-a11y/jogos/raw/main/downloads/<app>.apk` (apps têm auto-update).
- Nada de senhas, chaves ou keystores no repositório. Agrupe leituras e edições numa única etapa.

## Automações fixas
- No GitHub, sem ordem e sem compilar: `teste-acessibilidade`, `teste-acessibilidade-apps`, `validar-mudancas`, `motivo-da-falha`, `copia-atrasada`. Na sessão (hooks): situação, índices, checagem de sintaxe, testes ao fim do turno (Ânima, Linear Video, Orfeu, Figurinhas, Lançador, Dobi, Atendente; Meu Bebê fica de fora) e lembrete do `CONTEXTO.md`.
- Scripts em `_padroes/ferramentas/`: `fecha.sh`, `compila-doc.sh`, `compila-app.sh`, `nova-versao.sh`, `diag-gravar.sh`, `medir-sessao.sh`, `indice.sh`, `enxugar-contexto.sh`, `diag-extrair.sh`, `captura.js`. Detalhes: `_padroes/automacoes.md`. Fluxo novo: acrescentar o nome em `motivo-da-falha.yml`.

## Mapa rápido de pastas
- **Android (Java/JS/WebView):** `lancador/`, `atendente/` (provisório), `tarot-acessivel/` (Ânima), `cena-falada/` (Linear Video), `orfeu/`, `figurinhas/`, `dobi/`, `brinca/` (+18).
- **Outros:** `meu-bebe/` (`web/meu-bebe.html`), `simulador-de-vida/` (C++ Windows), `estudio-subliminal/`, `voz-inteira/`, `atendimento-mago-celular/`, `diagnostico-pc/` (PowerShell Windows, NVDA; `diagnostico-pc.ps1` + zip com instalador), `agata-pc/` (assistente de voz com IA local para Windows, NVDA; Python, Ollama, Whisper, Piper, Kokoro, Phonon; `instalar.ps1` + `agata.py`).

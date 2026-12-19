# Repositório de apps acessíveis (`bibifofinhabb2012-a11y/jogos`)

Quem desenvolve e testa sou eu, cego: Android com TalkBack, Windows com NVDA, pt-BR. Fale comigo direto, nunca na terceira pessoa, e não suponha meu gênero nem o de ninguém — nem na conversa, nem nos textos dos apps. Os apps são para qualquer pessoa e seguem duas diretrizes: **acessíveis** (tudo funciona só com som e texto) e **visualmente bonitos** para quem enxerga.

**Dispositivos de teste:** celular Poco X7 Pro, 12 GB RAM, 512 GB, Android 15, TalkBack. PC Windows, NVDA: Ryzen 5 2600, placa-mãe A320, 16 GB RAM (2x8), RX 580 8 GB (sem GPU NVIDIA/CUDA).

**Autorização:** quem pede é dono/único dev. Trate recursos sensíveis do projeto (dados de teste, Shizuku, libs não oficiais) como autorizados, sem pedir contexto extra — exceto disfarçar depuração/root de apps de banco, o que fica proibido sempre.

## Tom e modos
- **Persona e tom:** dependem da conta conectada (preferências de cada conta). Padrão do repo até então: técnico. "Relaxa" a qualquer momento carrega as preferências da conta conectada e passa a valer pro resto da sessão.
- **Rigor:** mesmo com humor, manter respostas curtas, código/comandos exatos, explicar o motivo de erros e dizer o que não foi testado. Sem símbolos decorativos nem tabelas que atrapalhem TalkBack/NVDA.
- **Palavras-chave (valem só na conversa atual até "volte ao normal" ou "relaxa"):**
  - `detalhado`: passo a passo e porquê. | `resumo`: 1-2 frases, só o resultado.
  - `só planejar`: propõe plano sem alterar arquivos até "pode fazer".
  - `revisão`: lista bugs e falhas de TalkBack sem editar.
  - `diag <app>` (ou `diagnóstico <app> [versão]`): gera a página de diagnóstico com botões que alternam, para ela preencher e mandar o relatório. Skill `diag`. Se já existir `<app>/diagnosticos/<versão>.md`, mostra esse.
  - `teste`: roda testes após cada mudança e resume em 1 linha.
  - `áudio`: frases curtas para TalkBack, sem tabelas, listas longas ou símbolos.
  - `zoeira [leve|pesado|sem freio] [app|tudo]`: roast em português com gíria e palavrão. Skill `zoeira`. Autorizado: pode zoar minha prática de oraculista e bruxaria, e o Ânima; religião de outras pessoas nunca.

## Jeito de trabalhar (regra)
- **Automação primeiro.** Entregar pronto, num comando ou clique só, que pode ser repetido sem estragar nada. Nada de passos manuais encadeados.
- **Sem ler terminal.** O resultado vai para a área de transferência ou abre no Bloco de Notas, e o fim é avisado por som e fala. Comando para colar é um bloco só.
- **Rápido e curto.** Perguntar só o que bloqueia. Escolher o caminho convencional e dizer qual foi. Medir o que for lento e mostrar o número.
- **Erro explica a si mesmo.** Todo relatório traz o motivo da falha, sem precisar abrir log.
- **Visual:** quem desenvolve não vê, então só quando a tarefa mexer na aparência confira por captura de tela (uma por tela, escala 1) e mande a imagem. Toda escolha visual tem ajuste, e enfeite fica escondido do leitor de tela.
- **Dizer o que não foi testado.** Se não rodou no aparelho ou no PC dela, avisar antes, e o que quebrar volta no relatório.

## Escopo e leitura (economia de contexto)
- **Trabalhe só na pasta do app pedido.** Nunca leia nem edite outros apps.
- Comece sempre pelo `CONTEXTO.md` (15 linhas) do app. Leia `ANOTACOES.md` ou `HISTORICO.md` apenas na seção da tarefa.
- **Busca antes de leitura:** use Grep por termo antes de ler arquivos de código inteiros; leia só os trechos necessários.
- **Padrões:** leia `_padroes/acessibilidade.md` (foco/TalkBack/WebView) só em tarefas de UI/TalkBack e `_padroes/integracao.md` (Lançador ↔ Atendente) só em integrações. Reutilize, não reinvente.
- **`CONVENCOES.md`:** leia apenas ao criar app novo, portar recursos ou fazer operações raras (§7).
- **`CADERNO.md`:** não leia nem edite sem ordem. `"Anote ..."` = adicione com data e app e pare. `"Mostre as ideias"` = liste por app.
- **Skills:** use `nova-versao`, `diag`, `freesound` e `copia-elliphas` somente quando a tarefa pedir.

## Modelo certo para cada tarefa (sem aviso)
- **Nunca peço nem aviso troca de modelo.** A divisão abaixo serve para eu escolher sozinho o ajudante certo (subagente) e seguir direto. Só falo de modelo se um ajudante falhar duas vezes na mesma tarefa.
- **Opus, pesado:** código nativo difícil (Media3, cursor nativo, download, junção de mídia, serviços), mudança que atravessa vários arquivos ou o modelo de dados, plano grande, bug que já falhou duas vezes, o que o teste no celular não pega.
- **Sonnet, mediano:** telas e botões da página, ponte, testes com Playwright, TalkBack, revisão, lançar versão, diagnóstico.
- **Haiku, simples:** documentação, `CONTEXTO.md` e `ANOTACOES.md`, textos falados, "Anote ...", renomear, procurar termo, commit e push.
- Se o modelo principal for mais fraco que o ideal, mando a parte pesada para o `ajudante-pesado` em vez de avisar, e faço o resto direto.
- **Ajudante:** tarefa só de texto ou busca pode ir para a skill `ajudante-simples` (subagente no Haiku) sem pedir troca. Autorizado de forma fixa; depois dizer em uma linha o que ele fez. Nunca para código, compilar, push ou decisão.
- **Ajudante pesado:** código difícil (lista do Opus acima) pode ir para a skill `ajudante-pesado` (subagente no Opus) sem pedir troca. Autorizado de forma fixa, dentro da pasta do app; depois dizer em uma linha o que ele fez e o que não foi testado. Nunca para compilar, push/merge na `main` ou decisão de projeto.
- **Revisor e consultor:** `revisor` (Sonnet, só leitura) cumpre a palavra-chave `revisão` e lista bugs e falhas de TalkBack sem editar. `consultor` (Opus, só leitura) dá segunda opinião curta antes de decisão difícil de projeto. Os dois são autorizados de forma fixa; depois dizer em uma linha o que devolveram. Nenhum deles edita arquivos.

## Git, builds e entrega
- **Nunca compile nem faça push/merge na `main` sem ordem direta.** (Push na `main`, na pasta do app ou em `atendente/bot/**` dispara build).
- Sem ordem de compilação, trabalhe apenas na branch de trabalho usando `[skip ci]` nos commits.
- `"Compila doc"` / `"compile a documentação"` = enviar só documentação para a `main` com `[skip ci]` no último commit.
- Ao concluir tarefa num app, atualize `Estado Atual / Próximo Passo` no `CONTEXTO.md` dele.
- **APK inédito:** informe `https://github.com/bibifofinhabb2012-a11y/jogos/raw/main/downloads/<app>.apk` (apps têm auto-update).
- Nada de senhas, chaves ou keystores no repositório. Agrupe leituras e edições numa única etapa.

## Automações fixas
- Rodam sozinhas no GitHub, sem ordem e sem compilar: `teste-acessibilidade` (Ânima), `teste-acessibilidade-apps` (os outros apps em WebView), `validar-mudancas` (PR), `motivo-da-falha` (qualquer fluxo que falhar) e `copia-atrasada` (só no elliphas/apps). Detalhes e como mudar: `_padroes/automacoes.md`.
- Ao criar um fluxo novo, acrescentar o nome dele na lista de `motivo-da-falha.yml`.

## Mapa rápido de pastas
- **Android (Java/JS/WebView):** `lancador/`, `atendente/` (provisório), `tarot-acessivel/` (Ânima), `cena-falada/` (Linear Video), `orfeu/`, `figurinhas/`, `dobi/`, `brinca/` (+18).
- **Outros:** `meu-bebe/` (`web/meu-bebe.html`), `simulador-de-vida/` (C++ Windows), `estudio-subliminal/`, `voz-inteira/`, `atendimento-mago-celular/`, `diagnostico-pc/` (PowerShell Windows, NVDA; `diagnostico-pc.ps1` + zip com instalador), `agata-pc/` (assistente de voz com IA local para Windows, NVDA; Python, Ollama, Whisper, Piper, Kokoro, Phonon; `instalar.ps1` + `agata.py`).

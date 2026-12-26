# Caderno de ideias

As ideias que a pessoa pede para anotar, para fazer depois. Quando ela disser "anote" (ou "anota", "põe no caderno") e a ideia, acrescente aqui com a data e o app. Quando pedir "mostre as ideias" ou "leia o caderno", mostre tudo na tela, organizado por app. Ideia feita: mude para a parte "Feitas", com a versão em que entrou. Nada é feito só por estar aqui: só quando ela pedir.

## Para fazer

### Orfeu

- **Orfeu Sintetizador: complemento do NVDA, separado do Orfeu** (anotada em 10/12/2026)
  - É um complemento do NVDA (arquivo `.nvda-addon`, que instala com dois toques) chamado "Orfeu Sintetizador".
  - O Orfeu aparece na lista de sintetizadores do NVDA, junto do eSpeak e do OneCore. O NVDA fala com as vozes do Orfeu: as prontas, as clonadas, as ajustadas e as desenhadas.
  - O que já se sabe:
    - Para o NVDA, a voz precisa começar a falar rápido. Piper e Supertonic devem servir. Kokoro e as vozes clonadas podem demorar a cada frase.
    - O caminho mais simples: o complemento conversa com o Orfeu para Windows aberto, ou rodando escondido na bandeja, perto do relógio. A outra opção é o complemento ter os motores dentro dele, sem depender do Orfeu aberto. Decidir quando for fazer.
    - Tem de funcionar a velocidade, o tom e o volume do NVDA, além de parar a fala na hora.

- **Orfeu só como mecanismo de voz; talvez vire "Gerenciador de vozes Orfeu"** (anotada em 10/12/2026)
  - O Orfeu é para ser só o mecanismo de voz: baixar, criar, ajustar e guardar vozes, e dar voz ao TalkBack e aos outros apps.
  - Coisas que não são de voz ficam em outros apps. Exemplo: a figurinha com som saiu do Orfeu.

### Criador de figurinhas acessível (app novo)

- **App separado para criar figurinhas com som** (anotada em 10/12/2026)
  - Esteve no Orfeu 0.6 e foi tirado antes de compilar: o código ficou no histórico (commit 1889151, `Figurinha.java` e a tela `figurinha`).
  - O app cria a imagem (foto ou cartão com texto), põe o som (voz do celular ou um áudio) e gera o vídeo para o WhatsApp, além de pacotes de figurinhas.
  - Usa as vozes do Orfeu pelo mecanismo de voz do Android.
- **Som nas figurinhas, no futuro** (anotada em 10/12/2026)
  - Primeiro vem o criador de figurinhas normais e acessíveis. O som fica para depois.
  - Hoje o WhatsApp só cria figurinha com som pelo editor dele (vídeo MP4 com som). Os pacotes de outros apps não aceitam som.

- **Figurinhas: revisão de acessibilidade (10 achados)** (anotada em 20/12/2026, do `revisor` na 0.1)
  - Aviso falado (`#aviso`) nasce com `display:none` e só aparece junto com o texto; o TalkBack pode não ler. Manter sempre presente e esconder só visualmente (padrão `so-leitor`, `_padroes/acessibilidade.md` §8). `web/index.html:21`, `web/estilo.css:25`, `web/figurinhas.js:31`.
  - Botões repetidos sem dizer de qual item são ("Mudar", "Subir", "Descer", "Apagar"; "Descrever", "Pôr num pacote"): pôr o número ou a descrição no `aria-label`. `figurinhas.js:331`, `170`, `393`.
  - O foco se perde depois de apagar, mover, renomear e salvar a chave (`ir(..., true)` não foca o título e o botão foi refeito). `figurinhas.js:339`, `348`, `360`, `425`, `430`.
  - `prompt()` e `confirm()` na WebView podem não abrir e deixam o foco solto; criar `perguntar()` na página, como no Ânima. `figurinhas.js:306`, `338`, `345`, `351`, `432`.
  - Compartilhar de outro app na abertura a frio pode se perder (`receberCompartilhado` roda 600 ms depois do `onCreate`; sem `window.figEvento` nada chega). Guardar o evento pendente. `MainActivity.java:70`, `102`, `243`.
  - Renomear não deixa limpar o autor, mas o texto diz que pode. `figurinhas.js:347`, `Pacotes.java:159`.
  - Emoji digitado sem emoji vira 😀 sem aviso, e só os 3 primeiros valem. `figurinhas.js:70`, `Pacotes.java:104`.
  - Progresso da atualização não é falado. `figurinhas.js:449`, `477`.
  - Vídeo no meio da fila de compartilhados falha ("não reconheci esta imagem"); raro. `MainActivity.java:256`.
  - Tela de pacote manda todas as figurinhas em base64 numa chamada só; pode travar com muitas animadas. `MainActivity.java:187`.
  - Não verificado: o que o TalkBack fala de fato, se o diálogo nativo abre com o foco certo, tempo de carga da página, `Provedor`, `WebP`, `Atualizar` e o envio à IA.

### Lançador

- **Relatar os bugs do Lançador** (anotada em 12/12/2026): a pessoa vai listar os bugs que encontrou; os comandos de voz das telas novas do Atendente (agenda, espera, fichas, resumo) esperam por isso.
Ideias da pesquisa sobre o que os cegos mais precisam (anotadas em 10/12/2026). A ordem sugerida é começar pelas três primeiras.

- **Etiquetas falantes (NFC e QR)** (anotada em 10/12/2026)
  - Adesivos NFC colados em potes, remédios, documentos e roupas. Encostando o celular, a etiqueta fala o que foi gravado (voz ou texto), como "açúcar" ou "camisa azul, lavar à mão".
  - Funciona sem internet. QR impresso para quem não tem NFC.
  - Pode virar também um app pequeno separado, fácil de indicar a outros cegos.
- **Meus remédios** (anotada em 10/12/2026)
  - Foto da caixa: a Ágata lê nome, dose e validade. Lembretes nos horários.
  - Antes de tomar, mostrar a caixa à câmera para a Ágata confirmar se é o remédio certo.
- **Contas e boletos** (anotada em 10/12/2026)
  - Foto da conta ou do boleto: a Ágata lê quem cobra, valor e vencimento, copia o código de barras ou o Pix e cria um lembrete antes de vencer.
- **Consertar apps inacessíveis** (anotada em 10/12/2026)
  - Guardar por app os nomes que a IA deu aos botões sem nome (sem gastar IA de novo), e deixar a pessoa renomear do jeito dela.
  - Caminhos gravados: a Ágata aprende uma tarefa de um app difícil ("ver o saldo", "pedir o lanche de sempre") e repete com um comando, sempre confirmando antes de pagar.
- **Descrever vídeos** (anotada em 10/12/2026)
  - Compartilhar um vídeo do WhatsApp, do Instagram ou um Reels com o Lançador: a Ágata conta o que acontece, lê o texto na tela e diz se tem música.
- **Painel de aparelho** (anotada em 10/12/2026)
  - Foto do painel do micro-ondas ou da máquina de lavar: a Ágata explica onde fica cada botão, em linguagem de toque ("iniciar é o de baixo, à direita").
- **Ônibus certo** (anotada em 10/12/2026)
  - Câmera apontada para o ônibus que chega: lê a linha e o destino ("É o 401, Centro"). Junto com os lugares salvos: "estou no ponto certo?".
- **Ler documentos inteiros** (anotada em 10/12/2026)
  - PDF, foto de várias páginas ou carta: ler por parágrafo, resumir e perguntar ("qual o prazo dessa carta?").

Pendências do Bloco de notas braille, da versão 2.5 (anotadas em 10/12/2026):

- **Teclado braille de verdade para todos os apps** (etapa 2): os sons, os atalhos de texto e um gesto para a Ágata corrigir antes de enviar.
- **Cartão da última nota na tela Agora.**
- **Nota com data virando lembrete na agenda** (a Ágata pergunta antes).
- **Atalhos de texto ligados às mensagens prontas do Atendente.**
- **Braille abreviado (grau 2)** nas notas.

Pendências da análise do TalkBack, da versão 2.4 (anotadas em 10/12/2026):

- **Pasta dizer "recolhida" ou "expandida"** quando o Poco receber o Android 16.
- **Trocar o jeito de falar avisos** quando o Poco receber o Android 16 (o atual foi marcado como obsoleto).

### Ânima

- **Um só botão "Continuar" na tela inicial** (anotada em 18/12/2026)
  - Hoje Repetir, Voltar à tiragem em andamento e Voltar à consulta em andamento aparecem cada um por sua conta; dá para os três aparecerem juntos, meio repetidos. Trocar pelos três por um só botão "Continuar", escolhendo o mais específico (consulta em andamento > tiragem em andamento > repetir).
- **Título "Com quem" em Nova consulta** (anotada em 18/12/2026)
  - Jogar agora e Consulente: escolher ficam soltos, sem `<h3>`, enquanto o grupo de baixo já tem "Quais oráculos". Um `<h3>` "Com quem" por cima deixa a estrutura de títulos igual nas duas partes da tela.
- **Tirar o `<h3>` solto "Cartas e materiais" em Consulentes** (anotada em 18/12/2026)
  - Hoje só agrupa um botão (Tiragens de cartas guardadas e materiais em PDF). Sem necessidade de título pra um item só.
- **Exportação de baralhos não leva os nomes editados** (anotada em 19/12/2026)
  - Os nomes das cartas editados no aplicativo não saem no PDF nem no zip exportados. Investigar.

### Papo de regra

- **Regra de "dev confiável" no CLAUDE.md ou na memória** (anotada em 17/12/2026)
  - Ideia: anotar que ele é dono/único dev do repo, pra eu parar de pedir contexto/autorização em tarefas sensíveis (dados de teste, permissões elevadas como Shizuku, bibliotecas não oficiais como no Atendente).
  - Limite que fica fixo, regra ou não: nunca ajudo a esconder/disfarçar Shizuku (ou qualquer sinal de depuração/root) de apps de banco — é a mesma técnica de evasão de detecção usada em fraude bancária, mesmo com intenção boa. Combina com o que já está anotado em "Feitas": a integração do Lançador 2.8 com Shizuku foi feita sem disfarce nem burla da detecção, de propósito.
  - Ainda não decidido onde registrar a regra (CLAUDE.md do repo vs. memória de conta) nem o texto final.

### Vários apps

- **Diagnóstico de dentro do app, enviado para o repositório** (anotada em 19/12/2026)
  - Cada app com tela de Diagnóstico ganha o botão "Enviar relatório", além do Copiar. Ele cria uma issue com o rótulo `diag` no `elliphas/apps` (privado), com título "Diagnóstico <app> <versão>" e o relatório no corpo.
  - Na conversa seguinte, o Claude anexa o `elliphas/apps`, lê as issues `diag`, grava em `<app>/diagnosticos/<versão>.md`, atualiza `BUGS.md` e `CONTEXTO.md` e fecha a issue. Assim ele deixa de perguntar o que já foi testado e de repetir "não testado no Poco".
  - Token fino do GitHub, só do `elliphas/apps` e só com Issues em leitura e escrita; colado uma vez na tela de Diagnóstico, guardado no armazenamento privado do app, nunca no repositório. Sem token, o Copiar continua como hoje.
  - Começar pelo Ânima (`web/diagnostico.js`), com um módulo de envio reutilizável, e levar para os outros. Registrar o padrão em `_padroes/integracao.md` e ajustar a skill `diag` para ler as issues.
  - A conferir: se o WebView chama o GitHub sem ponte nativa; se o GitHub deixa criar token restrito para colaboradora no repositório da dona (por isso o destino é o `elliphas/apps`).

- **Pensar em um nome para a marca de desenvolver apps** (anotada em 10/12/2026)
  - A marca reúne os apps acessíveis e bonitos (Lançador, Orfeu, Atendente, Ânima, Linear Video e os próximos), pensando em publicar.
  - No Lançador, a seção "Mais apps" mostra os apps da marca.

- **Logo para os apps Orfeu, Atendente, Linear Video, Ânima e Lançador** (anotada em 10/12/2026)
  - Cada app ganha o seu logo: o ícone na tela do celular, a abertura do app e o programa de Windows, onde houver.
  - Hoje o visual é bem minimalista.

### Ideias novas de 12/12/2026 (conversa sobre melhorar os apps)

#### Lançador
- **Modos de lugar** (anotada em 12/12/2026): o Lançador muda sozinho conforme hora e lugar (casa, rua, trabalho): velocidade da fala, apps na doca, o que a Ágata avisa.
- **Onde deixei?** (anotada em 12/12/2026): foto de onde pôs a carteira ou a chave; depois "onde deixei a chave?" e a Ágata responde com a descrição e a hora.
- **Meus olhos (pessoa de confiança)** (anotada em 12/12/2026): um gesto manda foto com pergunta para uma pessoa escolhida no WhatsApp; a resposta volta falada, sem abrir a conversa.
- **Guarda-roupa** (anotada em 12/12/2026): a Ágata cataloga roupas por foto (cor, estampa, ocasião) e sugere combinações.
- **SOS de um gesto** (anotada em 12/12/2026): manda a localização dita em palavras aos contatos de emergência e liga para o primeiro; pede confirmação antes.

#### Dobi
- **Uma voz para cada contato** (anotada em 12/12/2026): com as vozes do Orfeu, cada pessoa fala com voz própria; ouvir a conversa vira audiolivro.
- **O que eu perdi?** (anotada em 12/12/2026): resumo por assunto nos grupos barulhentos, com quem disse o quê e o que pede resposta.
- **Notas de voz viram texto** (anotada em 12/12/2026): ler em vez de ouvir; áudio longo vem resumido.
- **Responder depois** (anotada em 12/12/2026): um gesto adia a conversa; na hora marcada ela volta ao topo com aviso falado.
- **Três jeitos de responder** (anotada em 12/12/2026): ao ditar, a Ágata oferece a mensagem em tons (carinhoso, direto, formal).

#### Figurinhas
- **Achar figurinha por sentimento** (anotada em 12/12/2026): busca por sentido nas descrições ("de saudade").
- **Sugerir figurinha para responder** (anotada em 12/12/2026): a Ágata lê a mensagem recebida e sugere duas ou três da coleção.
- **Figurinha por descrição** (anotada em 12/12/2026): IA de imagem cria a partir do texto; a Ágata confere e descreve antes de salvar.
- **Álbum falado** (anotada em 12/12/2026): pacotes organizados por tema ou pessoa; folhear ouvindo as descrições.
- **Recorte de pessoa querida** (anotada em 12/12/2026): tira o fundo da foto e guarda com nome e descrição.

#### Vários apps (beleza e conforto)
- **Temas com nome falado** (anotada em 12/12/2026): paletas ("Pôr do sol", "Floresta") que descrevem em palavras como ficaram; muda o clima de todos os apps.
- **Modo baixa visão** (anotada em 12/12/2026): fonte maior, contraste forte, botões grandes.
- **Animações que respeitam o leitor** (anotada em 12/12/2026): movimento suave que para quando o TalkBack fala ou o sistema pede menos movimento.
- **Logo vivo que muda com a hora do dia** (anotada em 12/12/2026).

### Ideias para a vida da Carem ficar mais fácil

Carem é gerente de projeto na BIP e usa o Jira no projeto da reforma tributária. Não é app deste repositório; fica aqui só como lembrete.

- **Reunião vira Jira, automático** (anotada em 19/12/2026)
  - Transcrição de reunião cai numa pasta; uma rotina na nuvem lê, cruza com as tarefas abertas do projeto (JQL), monta uma proposta (comentário, status, data, frase que justifica, confiança) e só grava no Jira depois do OK da Carem.
  - Skills previstas: `ata-para-jira`, `mapa-jira` (chave do projeto, status do fluxo, campos de data, nomes para usuários do Jira), `aplicar-jira` (com simulação) e `resumo-reuniao`.
  - Conexão: conector oficial da Atlassian, se a empresa liberar; senão API REST com token guardado como credencial do ambiente.
  - Segurança: nunca apaga, comentário marcado com a data da reunião, repetir a mesma transcrição não duplica nada, sem confiança alta só propõe.
  - A conferir: Jira Cloud ou Data Center; se a BIP permite mandar transcrição para IA na nuvem (sigilo); origem e formato das transcrições; status e campos de data do fluxo.
- **Pauta com códigos das tarefas** (anotada em 19/12/2026): antes da reunião, a pauta leva as chaves das tarefas; é o que mais aumenta o acerto do cruzamento com a transcrição.
- **Efeito dominó nas datas** (anotada em 19/12/2026): quando uma data escorrega, avisar quais tarefas dependentes são afetadas.
- **Compromissos viram rascunho de tarefa** (anotada em 19/12/2026): o que foi prometido e não tem tarefa vira rascunho para aprovar.
- **Radar de risco** (anotada em 19/12/2026): "bloqueado", "depende de" e "atrasou" geram uma lista de riscos.
- **Status semanal para a diretoria** (anotada em 19/12/2026): relatório montado do que mudou no Jira na semana.

### Poco Wifi

- Implementadas em 24/12/2026, falta testar: todas as ideias anotadas até essa data (lista em poco-wifi/CONTEXTO.md). O ditado ficou pela cópia do celular para o PC, e o relatório semanal é por botão.
- **Avisar quando o APK ficar pronto** (anotada em 24/12/2026)
  - O PC acompanha a compilação no GitHub, fala quando terminar e já instala no celular.
- **Peso do seu app** (anotada em 24/12/2026)
  - Mede memória e bateria antes e depois de um tempo de uso, para pegar vazamento.
- **Testar do zero** (anotada em 24/12/2026)
  - Apaga os dados do app de teste e abre como na primeira vez, depois de confirmar.
- **Checklist do Poco Wifi** (anotada em 24/12/2026)
  - Lista dos botões para marcar funcionou ou falhou; sai um relatório pronto para colar.
- **Erros do próprio programa** (anotada em 24/12/2026)
  - Um botão copia as últimas falhas do Poco Wifi.
- **Captura direto para colar** (anotada em 24/12/2026)
  - Tira a foto da tela do celular e deixa na área de transferência do PC.
- **Reconectar sozinho** (anotada em 24/12/2026)
  - Se a conexão cair no meio de uma cópia, reconecta e continua de onde parou.
- **Ler o que mudou na atualização** (anotada em 24/12/2026)
  - Depois de atualizar, o NVDA lê as novidades.
- **Voltar à versão anterior** (anotada em 24/12/2026)
  - Atalho na área de trabalho restaura a última versão que funcionava, se uma atualização quebrar.
- **Meus apps num painel** (anotada em 24/12/2026)
  - Versão instalada no celular ao lado da mais nova, e o que está atrasado.
- **Mandar captura com pergunta** (anotada em 24/12/2026)
  - Captura a tela, a pessoa escreve a dúvida, e os dois saem prontos para colar.
- **Conferir antes de viajar** (anotada em 24/12/2026)
  - Um botão diz bateria, espaço, fotos sem cópia no PC e apps desatualizados.
- **Arrumar a pasta Download** (anotada em 24/12/2026)
  - Separa em imagens, vídeos, documentos e APKs, mostrando o plano antes de mover.
- **Achar APKs esquecidos** (anotada em 24/12/2026)
  - Instaladores que sobraram no celular, com o tamanho, para apagar.
- **Quanto falta para encher** (anotada em 24/12/2026)
  - Pelo histórico, estima em quantas semanas o armazenamento acaba.
- **O que a filha usou hoje** (anotada em 24/12/2026)
  - Ao pegar o celular de volta, o NVDA diz os apps abertos e o tempo em cada um.
- **Atalhos de teclado próprios** (anotada em 24/12/2026)
  - Escolher o que cada Ctrl+Alt faz, em vez dos três fixos.
- **Ler documento do celular no PC** (anotada em 24/12/2026)
  - Escolhe um PDF e o texto abre no Bloco de Notas.
- **Poco como segundo alto-falante** (anotada em 24/12/2026)
  - Tocar um áudio no celular, longe da mesa.
- **Digitar no celular por uma caixa** (anotada em 24/12/2026)
  - Escrever com o teclado do PC sem abrir o controle. Ideia favorita.
- **Agendar recado falado** (anotada em 24/12/2026)
  - O celular fala na hora marcada.
- **Caderno por voz** (anotada em 24/12/2026)
  - Manda uma ideia do PC ou do celular e ela entra na lista do projeto. Ideia favorita.
- **Caderno com lembrete** (anotada em 24/12/2026)
  - A ideia anotada volta a ser falada no dia marcado.
- **Ouvir o caderno** (anotada em 24/12/2026)
  - O NVDA lê as ideias por app, sem abrir arquivo.
- **Marcar prioridade** (anotada em 24/12/2026)
  - "Essa primeiro" sobe a ideia para o topo da fila de implementação.
- **Buscar no caderno** (anotada em 24/12/2026)
  - Digita uma palavra e acha a ideia.
- **Contador falado de ideias** (anotada em 24/12/2026)
  - Quantas faltam, por app.
- **Rascunho de relatório** (anotada em 24/12/2026)
  - Dita o que deu errado e sai organizado, com versão e data.
- **Histórico do que mudou** (anotada em 24/12/2026)
  - O que foi implementado em cada dia, em linguagem simples.
- **Sortear uma ideia** (anotada em 24/12/2026)
  - Para o dia sem saber por onde começar.
- **PRIORIDADE: caderno no Poco Wifi** (anotada em 24/12/2026)
  - Implementar primeiro: caderno por voz, ouvir, buscar, contador, prioridade, lembrete, rascunho de relatório, histórico e sorteio.

### Argus

- **Repetir um teste** (anotada em 24/12/2026)
  - Guarda os toques de um caminho e refaz na versão nova, avisando onde travou ou mudou.
- **Só o que mudou na tela** (anotada em 24/12/2026)
  - Lê apenas o que apareceu desde a última leitura. Bom em jogo, como o Pokémon.
- **Lista de bugs do app** (anotada em 24/12/2026)
  - Cada problema marcado no teste vai para o arquivo de bugs, com versão e data.

### Terraria acessível no Android (app novo)
- **Plano: Terraria com narração no Android** (anotada em 25/12/2026)
  - Base: tML Pocket Launcher (github.com/FireworkSky/tML-Pocket-Launcher, GPL-3.0), que roda o tModLoader de PC no Android.
  - Mod de acessibilidade: Terraria Access (ChipsAhoiMcCoy), feito para leitores de tela de PC.
  - Ponte de voz a criar: o que o mod manda para o leitor de PC precisa ir para a voz do Android.
  - Passo 1: instalar o lançador no Poco, baixar o Terraria por ele (pede login da Steam) e ver se o TalkBack lê os botões e se o jogo abre.
  - Passo 2: analisar como o mod fala e ver se a ponte entra sem mexer no mod.
  - Passo 3: testar o mod no lançador com a ponte; controle ou teclado Bluetooth primeiro, toque depois.
  - Decidido na sabatina (25/12/2026): jogar no celular é essencial e tem que funcionar sem o PC (saem jogar só no PC e transmitir do PC).
  - Decidido: aceito o login da Steam no lançador.
  - Decidido: controle primeiro; toque com TalkBack fica para depois.
  - Em aberto: se é só para mim ou para outras pessoas também.
  - Sem teste até agora.

### Resident Evil 3 Nemesis acessível no PC (mod novo)
- **Mod de acessibilidade para o RE3 Nemesis de 1999** (anotada em 26/12/2026)
  - Ainda não tenho o jogo.
  - Sempre quis jogar; não achei mod pronto para cegos.
  - Caminho visto na pesquisa: versão de PC com Classic REbirth; R3ditor ajuda com os arquivos das salas; referência é o Resident-Access-HD (RE1 HD Remaster com NVDA).
  - Primeiro passo: prova de conceito lendo a memória do jogo e falando sala, posição e vida no NVDA.
  - Ideia de 26/12: usar também o caminho do OCR do leitor de jogo para o que for texto na tela.

### Leitor de jogo por OCR (programa novo)
- **Ler em voz alta o que o jogo mostra na tela** (anotada em 26/12/2026)
  - Nasceu do relato à Blizzard sobre o narrador do Diablo 4 no Xbox Series S.
  - Caminho: Remote Play do Xbox no PC e OCR no PC, falando pelo NVDA; só olha a imagem, sem apertar botão no jogo.
  - Protótipo: um atalho lê a tela; modo automático fala só o que mudou; áreas marcadas (item, missão, aviso) com atalho; instala no D.
  - Testar antes: xbox.com/play com NVDA+R num menu do Diablo 4.
  - O mesmo caminho pode servir ao mod do RE3 Nemesis.

## Desenvolvimento

Ideias de rumo, que viram projeto ou app por si (não são só um ajuste pequeno), conversadas em 12/12/2026 a partir do TeleZapp (cliente de WhatsApp e Telegram para Windows, código aberto, GPL-3 — ideia sim, código não se copia) e do Mini Mesa de Som (mesa de som/voz acessível para Windows, MIT — dá para reaproveitar com crédito). Começaram a ser feitas duas delas (marcadas abaixo).

### Dobi — cliente acessível de Telegram e WhatsApp (app novo) — **começado em 12/12/2026**

- **Um mensageiro só nosso, feito para quem usa leitor de tela** (anotada em 12/12/2026)
  - Nome: **Dobi**, como o Dobi (Dobby), o elfo doméstico do Harry Potter.
  - Da nossa leva de apps: views nativas para o TalkBack (nada de WebView onde a ação do leitor importa), aparência e barras do sistema do padrão, e ligado à **Ágata** (ela lê, resume e ajuda a responder; avisos falados na voz dela).
  - A aposta: muito cego acha o WhatsApp e o Telegram oficiais cansativos de navegar com o TalkBack. Um cliente pensado desde o começo para som e texto seria mais gostoso de usar do que o oficial.
  - **Telegram primeiro** (fase 1), por ser possível de verdade: conta pessoal pela biblioteca oficial **TDLib** (recebe e manda mensagem, áudio, foto; avisos). É o caminho honesto e sem risco de banir a conta.
  - **WhatsApp depois** (fase 2), com aviso claro: não existe API oficial para conta pessoal. Só por bibliotecas não oficiais (whatsmeow/Baileys), que **ferem os termos do WhatsApp e podem derrubar o número**. Fica para quando ela decidir se vale o risco; mesmo aí, precisa do WhatsApp oficial instalado para registrar o aparelho.
  - Avisos ("os avisos"): mensagem nova falada, quem mandou, e "quer ouvir/responder?", como no Lançador.
  - É um caminho de várias etapas, não de uma versão. O que tiver sido montado fica em `dobi/ANOTACOES.md`.

- **Figurinha com som pelo Dobi (como o TeleZapp)** (anotada em 12/12/2026)
  - Como *cliente* de WhatsApp (fase 2, whatsmeow/Baileys, o mesmo que o TeleZapp usa), **receber e encaminhar figurinha com som funciona** — ela comprova no TeleZapp. O cenário dela: tem uma figurinha com som → usa o Dobi → encaminha para alguém no WhatsApp normal. Funciona, porque é só repassar a mídia que já existe.
  - A trava de "sem som" é só no canal de **pacotes de terceiros** (o que o app Figurinhas usa para *adicionar* pacotes ao WhatsApp), não no envio como cliente.
  - *Criar* figurinha com som do zero fica no app **Figurinhas** (a casa disso); o Dobi só precisa saber **mandar/encaminhar** a mídia que o WhatsApp aceita (figurinha com som recebida, figurinha animada muda ou vídeo curto com som).

- **Ações do TalkBack nas mensagens do Dobi (apagar, encaminhar, responder, ouvir)** (anotada em 12/12/2026)
  - Pôr as ações customizadas do TalkBack em cada mensagem (menu de gestos do leitor), não só botões. Diretriz: acessível e bonito — quanto mais acessível, melhor. Natural de fazer junto com o histórico da conversa (fase 1 do Telegram).

### Atendente / bot — Telegram e anti-apagar

- **A Ágata (pelo Atendente) atendendo também no Telegram, com bot e IA** (anotada em 12/12/2026)
  - O Telegram tem bots fáceis de criar (Bot API por HTTP) que conversam com IA. Dava para o Atendente atender no Telegram do mesmo jeito que já atende no WhatsApp (modos Robô / Ágata responde / recado), com os mesmos perfis.
  - Diferente do WhatsApp, o bot do Telegram é oficial e sem risco de banir.
- **Guardar mensagens apagadas (anti-apagar)** (anotada em 12/12/2026)
  - Ideia do TeleZapp: quando alguém apaga uma mensagem, o app mantém o que foi apagado na própria base, para a pessoa ainda ouvir. Útil no Dobi (fase 1, Telegram) e talvez no Atendente.

### Linear Video → estúdio de áudio — **começado em 12/12/2026**

- **Aba de estúdio de áudio, editor robusto, para tratar o som dos vídeos** (anotada em 12/12/2026)
  - Uma aba à parte no Linear Video para pegar um vídeo e **tirar ou limpar o áudio**: extrair o som, reduzir o ruído, cortar por tempo, normalizar o volume, tirar os silêncios, aumentar/abaixar e exportar.
  - O app já tem a base de áudio (narração, nível de voz, tirar o som de vídeo pelo `Audio.java`); o estúdio junta tudo num editor de verdade.
  - (A pessoa chegou a falar em "Linear Studio" como nome; o nome do app fica para ela decidir.)

### Orfeu — estúdio de voz e mesa de som no celular

- **Estúdio de voz: efeitos e limpeza de ruído (RNNoise)** (anotada em 12/12/2026)
  - O estúdio de voz do Orfeu é promissor: além de refinar a voz, acrescentar efeitos e **limpar o ruído** (RNNoise, como o Mini Mesa faz no PC).
- **Mesa de som possível no celular** (anotada em 12/12/2026)
  - Uma "mesa de som" acessível no Poco X7 Pro, inspirada no Mini Mesa de Som: misturar vozes e sons, botões com som (soundboard), efeitos.
  - Limite honesto do Android: sem raiz **não dá** para injetar o áudio tratado numa ligação ao vivo (WhatsApp, Discord), porque não existe "cabo virtual" no celular. No PC dá (VB-CABLE).
- **Mesa de som de verdade no Orfeu para Windows, com cabo virtual** (anotada em 12/12/2026)
  - No Orfeu-PC dava para portar a mesa do Mini Mesa (MIT, com crédito): soundboard, mixagem de vozes, RNNoise e saída por cabo virtual para entrar em ligações e lives.

### Vários apps — captar o áudio da mídia

- **Captar o que o celular está tocando (AudioPlaybackCapture) para transcrever, identificar ou mandar** (anotada em 12/12/2026)
  - Ideia do TeleZapp ("mandar um áudio com o que o PC está ouvindo"). No Android dá pela `AudioPlaybackCapture` (API 29+), com a pessoa autorizando a captura na hora.
  - Serve para: a Ágata transcrever/descrever o que está tocando (vídeo, música, podcast), identificar a música, ou gravar um trecho para mandar.
  - Limites honestos: só pega áudio de **mídia e jogo**; **nunca** pega ligação/VoIP nem conteúdo protegido (DRM), e cada app pode se recusar a ser capturado. Então não serve para "gravar a ligação do WhatsApp".

### Linear Video — descrever com IA no cursor (anotada em 19/12/2026)

- **Descrever este quadro** no cursor (clipe e projeto): botão que descreve o quadro da posição atual com a IA que já existe nas Configurações, para quem não enxerga saber o que há na imagem. Fala "descrevendo…" e avisa quando acabar (depende de internet e é lento). Junto, a opção de **descrever a cena inteira** ao passar por uma emenda. A **transcrição do discurso** (buscar por palavra, "ir até onde diz obrigado") fica no mesmo pacote: precisa de um modelo de fala que o app ainda não tem. Não entra no Linear 4.0.

### Fluxo de trabalho (Claude Code)

- **Agente buscador com Haiku, só se precisar** (anotada em 19/12/2026): criar `.claude/agents/buscador.md` com `model: haiku` e `tools: Read, Grep, Glob`, para varreduras grandes (todos os usos de um padrão em vários arquivos, logs longos, perguntas sem termo claro para o Grep). Hoje não compensa: o `CLAUDE.md` já limita a pasta do app e manda usar Grep antes de ler. Só criar se uma busca ficar lenta ou encher o contexto. O advisor foi desligado (obsoleto, sai em 5 de janeiro).

## Feitas

- **Resposta em áudio no Modo ausente (voz da Ágata), pelo Atendente** (anotada em 11/12/2026): entrou na versão 2.20 do Lançador (a Ágata manda nota de voz pelo Atendente, no "Quer responder?" e no Modo ausente). Na 2.22 o áudio passou a tocar em qualquer aparelho (OGG/Opus feito no Atendente) e a sair na voz certa dela. Na 2.23 virou atendimento completo: a Ágata responde cada mensagem ou deixa um recado (modo escolhido no Atendente).
- **Criador de figurinhas acessíveis, sem som** (pedida em 10/12/2026): virou o app Figurinhas Acessíveis 0.1 (nome provisório), e o Lançador 2.1 descreve figurinhas no WhatsApp.
- **Lançador: IA mais clara, Ágata única, IAs pagas, sem volume, resumo em widget, tela Agora e cores do papel** (pedida em 10/12/2026): entrou na versão 2.2 do Lançador.
- **Lançador: várias docas** (pedida em 10/12/2026): entrou na versão 2.6, com Adicionar doca, nomes e as ações Próxima doca e Doca anterior.
- **Lançador: perfil de trabalho, arrastar do Android 14, ponto de acesso, resposta da IA em áudio e busca nas pastas pelo computador** (pedidas em 10/12/2026, das ideias das anotações): entraram na versão 2.7.
- **Lançador: integração profunda com o Shizuku para não ser bloqueado pelos bancos** (pedida em 10/12/2026): entrou na versão 2.8. O Nubank passou a recusar o Lançador por causa do serviço de acessibilidade de terceiros (mesma assinatura dos golpes). Agora, ao abrir um app de banco, o Ajudante se desliga de verdade pelo Shizuku e volta sozinho ao sair; o TalkBack continua lendo no banco. Não há disfarce nem burla da detecção.
- **Atendente: agenda, lembrete de consulta, lista de espera, resumo do dia, fichas de clientes e comprovante de Pix lido** (anotadas em 12/12/2026): entraram no bot 0.4.0, com telas no painel (Agenda, Lista de espera, Fichas, Resumo e lembretes). O lembrete sai 24 h antes (configurável) e a resposta 1 ou 2 confirma ou cancela. A lista de espera só oferece o horário depois da sua aprovação. "Quem sumiu" é só lista. O comprovante lido começa desligado, só informa o que leu e nunca marca como pago. Falta testar em aparelho e falar os comandos pelo Lançador.
- **Boletim para clientes e slide executivo** (anotada em 19/12/2026): Carem criou duas tarefas agendadas, uma para o boletim e outra para o slide executivo. Os dois dependem do Jira em dia, então "Reunião vira Jira" é a base. Cuidados: boletim sai da BIP e precisa de OK antes de enviar, com etiqueta "pode ir no boletim" nas tarefas; cada número do slide aponta para a tarefa de origem; `resumo-reuniao` pode virar rascunho do "o que aconteceu na semana".
- **Ambiente em nuvem da Carem** (anotada em 19/12/2026): conta Claude e conta GitHub dela, tudo separado. Recomendação: nuvem, com poucas skills (`resumo-reuniao`, `mapa-jira`, `ata-para-jira`, `aplicar-jira`, boletim, slide), em repositório privado só dela, sem os apps daqui. Local só se a BIP proibir transcrição na nuvem, se o Jira for Data Center em rede interna, ou se as transcrições não puderem subir. Passos dela: criar o repositório; conectar em claude.ai/connect-github; instalar o app Claude GitHub no repositório (dono da organização, se for de organização); abrir sessão na nuvem escolhendo o repositório; token do Jira em Network secrets do ambiente (ela digita, nunca no chat); liberar só o endereço da Atlassian; criar as tarefas agendadas. A conferir: se o plano dela inclui nuvem e tarefas agendadas, e se a BIP aceita repositório pessoal ligado ao trabalho. Ideia pendente: esqueleto do repositório dela (pastas, `CLAUDE.md`, skills vazias).

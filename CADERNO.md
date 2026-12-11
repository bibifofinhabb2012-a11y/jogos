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

### Lançador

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

- **Resposta em áudio no Modo ausente (voz da Ágata)** (anotada em 11/12/2026)
  - No Modo ausente (2.19), hoje a Ágata responde em TEXTO, porque o WhatsApp só deixa um app de fora responder pela ação da notificação, que aceita só texto. Não dá para mandar nota de voz por aí.
  - Desejo: quando a pessoa ligar o modo, a Ágata responder com um ÁUDIO na voz escolhida dela.
  - Caminho possível: pelo **Atendente**, que conecta ao WhatsApp pelo protocolo (Baileys) e consegue, sim, enviar nota de voz (ptt). A ideia é o Modo ausente do Lançador pedir ao Atendente (por `/api/lancador`) para gerar o áudio (TTS na voz da Ágata, via Orfeu/mecanismo de voz) e enviar como nota de voz à conversa. Precisa do Atendente pareado ao mesmo WhatsApp.
  - Enquanto isso não existe, fica o texto no Lançador e, com a pessoa presente, o "Enviar o áudio" da resposta da IA (2.7).

### Vários apps

- **Pensar em um nome para a marca de desenvolver apps** (anotada em 10/12/2026)
  - A marca reúne os apps acessíveis e bonitos (Lançador, Orfeu, Atendente, Ânima, Linear Video e os próximos), pensando em publicar.
  - No Lançador, a seção "Mais apps" mostra os apps da marca.

- **Logo para os apps Orfeu, Atendente, Linear Video, Ânima e Lançador** (anotada em 10/12/2026)
  - Cada app ganha o seu logo: o ícone na tela do celular, a abertura do app e o programa de Windows, onde houver.
  - Hoje o visual é bem minimalista.

## Feitas

- **Criador de figurinhas acessíveis, sem som** (pedida em 10/12/2026): virou o app Figurinhas Acessíveis 0.1 (nome provisório), e o Lançador 2.1 descreve figurinhas no WhatsApp.
- **Lançador: IA mais clara, Ágata única, IAs pagas, sem volume, resumo em widget, tela Agora e cores do papel** (pedida em 10/12/2026): entrou na versão 2.2 do Lançador.
- **Lançador: várias docas** (pedida em 10/12/2026): entrou na versão 2.6, com Adicionar doca, nomes e as ações Próxima doca e Doca anterior.
- **Lançador: perfil de trabalho, arrastar do Android 14, ponto de acesso, resposta da IA em áudio e busca nas pastas pelo computador** (pedidas em 10/12/2026, das ideias das anotações): entraram na versão 2.7.
- **Lançador: integração profunda com o Shizuku para não ser bloqueado pelos bancos** (pedida em 10/12/2026): entrou na versão 2.8. O Nubank passou a recusar o Lançador por causa do serviço de acessibilidade de terceiros (mesma assinatura dos golpes). Agora, ao abrir um app de banco, o Ajudante se desliga de verdade pelo Shizuku e volta sozinho ao sair; o TalkBack continua lendo no banco. Não há disfarce nem burla da detecção.

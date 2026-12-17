# PLANO-AGATA: recursos da Ágata (Lançador)

Catálogo das ideias discutidas com a usuária para a Ágata e a janela "Recursos da Ágata". Serve de consulta em chats futuros.
Implementado até agora: a reorganização das configurações (2.28) e, em código na 2.30 (ainda sem compilar), os itens 1 a 9, 11, 12, 40 e 41 do catálogo, os perfis e uma janela simples de interruptores (sem famílias, favoritos nem votação). Faltam o 10 e o 43 do primeiro passo. O resto segue como plano. Ordem de trabalho e decisões estão no começo.

Legenda: **SIM** aprovado. **NÃO** recusado. **DEPOIS** aprovado para mais tarde. **?** sem resposta.

## 1. Decisões tomadas

- Tudo vira uma janela dentro do app, "Recursos da Ágata", com um interruptor por recurso. Só a usuária usa o app.
- Cada recurso nasce desligado. Nascem ligados só os de cuidado (itens 3, 11, 40, 41, 43).
- Perfis prontos: Quieta (só o bloco Acalmar), Equilibrada (Acalmar mais o essencial de Entender), Tudo ligado.
- Aparelho: Poco X7 Pro, 12 GB de RAM, 512 GB internos, HyperOS. O limite real é a RAM: nunca carregar dois modelos grandes juntos. Regra geral: local para o simples e o privado, nuvem para o difícil.
- HyperOS mata processos em segundo plano: usar "sem restrições de bateria", como já se faz para o Atendente.
- **Modelos locais:** tela "Modelos locais" com download direto no app (nome, finalidade, tamanho, estado; Baixar com progresso falado, pausar e retomar, Testar, Apagar, só no Wi-Fi, aviso de espaço). Generaliza o `IaLocal.CATALOGO` (Hugging Face).
- **App companheiro "Motor local" (decidido):** guarda as bibliotecas nativas pesadas (fala, voz, imagem). Baixado por Mais apps. Conversa com o Lançador por Intent e API local, como o Atendente. O Lançador continua leve.
- Aviso de saúde: recursos de saúde e emoção sempre dizem que não substituem orientação médica nem apoio de uma pessoa.
- Dinheiro: a Ágata nunca toca no botão de pagar. Só lê e confirma.

## 2. Ordem de trabalho proposta

1. Leva 1 do Perguntador (acalmar) mais a janela "Recursos da Ágata", com os interruptores 1 a 12.
2. Tela "Modelos locais" com download, usando o catálogo atual de texto.
3. App "Motor local" (começar pelo companheiro, depois ligar fala, voz e imagem).
4. Recursos por blocos, uma versão por tema, testada com TalkBack antes da próxima.
5. Antes de construir a janela: agrupar em famílias, votação de prioridade (a usuária marca os 5 primeiros), modo consolidar.

## 3. Bugs que originaram o plano (Perguntador)

- Janela "Quer responder?" reabre para a mesma mensagem depois da resposta. Causa: não há memória por mensagem nem checagem de "a última é minha". O filtro de atualização velha só descarta aviso `ONLY_ALERT_ONCE` com mais de 60 s.
- Ela avisa em toda mensagem, mesmo com "quando a IA achar que pede resposta" ligado. Causa: em `Perguntador.mostrar`, quando `!precisa` ainda fala em voz alta (`Voz.dizer`).
- Plano: assinatura da última mensagem (texto mais horário), marcar "respondida por mim", ignorar mensagem própria, silêncio quando não precisa (exceto com fone ou pessoa importante), IA com nível de certeza, atalhos sem IA (emoji, figurinha, "ok", grupos), freios (um aviso por conversa a cada N minutos, teto por hora, rajada vira uma pergunta).

## 4. Catálogo base (itens 1 a 66)

Todos SIM, exceto o 66 (NÃO). O 45 (privacidade) entrou como SIM depois.

**Acalmar o que avisa**
1. Lembrar de que mensagem já perguntou.
2. Ignorar mensagem sua e marcar a conversa como respondida.
3. Silêncio quando não precisa responder. (nasce ligado)
4. Só perguntar com certeza alta.
5. Atalhos sem IA: emoji, figurinha, "ok", grupos.
6. Freios: um aviso por conversa a cada alguns minutos, teto por hora.
7. Juntar rajada em uma pergunta.
8. Resumir rajada em uma frase.
9. Considerar o momento: ligação, silencioso, Não perturbe, fora do horário.
10. Aprender com o que você faz, por contato.
11. Prioridade por conteúdo: dinheiro, saúde, urgência, código. (nasce ligado)
12. Lista "o que ela deixou passar" em Respostas automáticas.

**Entender o que chega**
13. Resumir áudio, foto e figurinha numa frase.
14. Reconhecer o tipo de mensagem e mudar o jeito de falar.
15. Dizer do que trata um link e avisar se parece golpe.
16. Entender a conversa inteira.
17. Memória de pessoas.
18. Descrever fotos recebidas usando quem é a pessoa.
19. Perfil de horário de cada contato.

**Conversar melhor**
20. Tom da resposta conforme a pessoa.
21. Perguntar a você quando ficar em dúvida. (DEPOIS)
22. Guardar o motivo quando você corrigir.
23. Pedir a resposta falando.
24. Ler a resposta de volta e refazer em outro tom.
25. Três jeitos para tom difícil (firme, gentil, curto).
26. Avisar quando duvida da própria resposta.
27. Voz que acompanha o clima.
28. Responder em uma só fala: "responde a Ana".
29. Modo pé na estrada.
30. Conversa de duas vias com contato frequente.

**Fazer coisas por você**
31. Resumo de manhã e à noite.
32. Lembrar de responder mensagem importante parada.
33. Perguntar sobre mensagens antigas.
34. Aviso de pessoa que sumiu.
35. Datas importantes pelas mensagens.
36. Lista de contas e cobranças.
37. Resumo do que você prometeu.
38. Avisar quando uma resposta contradiz uma anterior.
39. Detector de cansaço na escrita.

**Cuidados**
40. Nunca responder sozinha sobre dinheiro, endereço ou senha. (nasce ligado)
41. Alerta alto de contato novo falando de dinheiro ou código. (nasce ligado)
42. Não ler código ou senha em voz alta com fone em lugar público.
43. Registro do que ela fez, com opção de desfazer. (nasce ligado)
44. Modo teste: mostra o que faria sem enviar.
45. Modo de privacidade: conversas marcadas só na IA local (modelo).
46. Explicar por que decidiu algo.

**Mais esperta por dentro**
47. Modelo barato para decidir e outro para escrever.
48. Guardar decisões repetidas.
49. Aprender exemplos pelas correções.
50. Palavras suas: gírias e apelidos.
51. Revisão semanal com duas ou três perguntas.
52. Reconhecer o lugar para ajustar volume e tamanho do aviso.

**Local no Poco (cada um com seu download)**
53. Modelo de texto maior, 3 a 4 bilhões.
54. Transcrição de áudio no aparelho.
55. Voz da Ágata local.
56. Leitura de imagem local (OCR e descrição).
57. Busca por significado nas mensagens.
58. Indexar de madrugada, só carregando.
59. Manter o modelo na memória e soltar quando a RAM apertar.
60. Identificar quem fala em áudio longo.
61. Palavra de ativação.
62. Tradução local.
63. Resumir PDFs e documentos.
64. Memória de conversa maior.

**De cima**
65. Ler a câmera quando pedir, modo "só o que importa". SIM.
66. Criar evento na agenda. **NÃO** por enquanto.

## 5. Levas de ideias (todas SIM, salvo indicação)

Numeração local de cada leva (L1.3 = leva 1, item 3).

### L1. Ideias novas (12)
1. Perfil por app (WhatsApp, Telegram, e-mail, SMS).
2. "O que perdi?": lê os avisos filtrados com data e hora.
3. Modo reunião ou aula.
4. Importância pela relação, não só pelo nome.
5. Respostas rápidas na notificação que variam com a hora.
6. Copiloto de golpe com voz para número desconhecido.
7. Anotações por voz que viram nota organizada.
8. Backup das preferências aprendidas.
9. Quadro de saúde do app (RAM, calor, bateria, chamadas de IA por recurso).
10. Modo avião inteligente (sem internet usa só o local).
11. Teste de voz e de tom.
12. Aprender o que é urgente para você.

### L2. Acessibilidade e dia a dia (19 SIM; o 9 foi NÃO)
1. Descrição de tela sob demanda (botões sem nome, imagens, ordem).
2. Guardar nome de botões sem rótulo para sempre.
3. Leitura de cardápio, rótulo e documento pela câmera.
4. Guia de enquadramento ao fotografar.
5. Explicar aviso de erro nos apps.
6. Ajuda passo a passo em app novo, sem agir sozinha.
7. Briefing de saída.
8. Compromissos pelas conversas, com lembrete.
9. **NÃO:** modo conversa presencial (transcrever quem fala por perto).
10. Resumo do fim da noite só do que ficou aberto.
11. "Onde guardei": guardar e achar onde deixou coisas.
12. Modo emergência por frase combinada (localização e mensagem a contatos).
13. Verificador de golpe por texto compartilhado.
14. Bloqueio por contexto (certos recursos só em casa).
15. Plano de carga (indexação pesada só carregando).
16. Calor: desliga recursos pesados e religa depois.
17. Limpeza de modelos pouco usados.
18. Perfil por situação (em casa, na rua, trabalhando).
19. Histórico de mudanças nos interruptores e "voltar para ontem".
20. Modo "me explica" em cada interruptor (o que faz, custo de RAM e bateria, se precisa de modelo).

### L3. Escrita, voz, conversas, organização (19)
1. Ditado com revisão e leitura de volta.
2. Soletrar sob demanda.
3. Leitura de e-mail longo em partes.
4. Modo leitura de artigo (só o corpo).
5. Marcador de leitura (retomar de onde parou).
6. Voz diferente por tipo de aviso.
7. Sons curtos de contexto antes da fala.
8. Velocidade adaptativa.
9. Repetir só o número ou código, dígito por dígito.
10. Responder com áudio gerado do seu texto.
11. Detectar pergunta direta sem resposta.
12. Fixar contexto de uma conversa.
13. Resumo de conversa de grupo.
14. Cofre de informações rápidas (CPF, Pix, plano de saúde), com biometria.
15. Lista de compras e tarefas por voz.
16. Contas a pagar pelo que chega, com lembrete antes do vencimento.
17. Teste de interruptor (demonstração falada de 20 s).
18. Mensagem de erro falada com solução e botão para resolver.
19. Exportar e importar todas as escolhas em arquivo.

### L4. Ligações, memória, rua, casa, prazer (19 SIM; o 3 foi NÃO)
1. Atender e dizer quem é antes de tocar.
2. Triagem de ligação desconhecida (a Ágata atende e pergunta o motivo). Verificar o que o Android permite sem root.
3. **NÃO:** resumo de recado de voz.
4. Retorno guiado depois de chamada perdida importante.
5. Diário falado, com busca ("o que fiz na terça?").
6. Treino de nomes e vozes.
7. Revisão espaçada de fatos que você ensina.
8. Descrever o ambiente pela câmera. Avisar que a leitura pode errar.
9. Leitura de placas e números de ônibus.
10. Compartilhar localização com descrição falada.
11. Aviso de chegada.
12. Identificar produto por código de barras ou rótulo.
13. Cor e estado de roupa e comida (aviso de que pode errar).
14. Registro de remédios.
15. Resumo de áudio longo e podcast.
16. Sugestão do que ouvir ou ler.
17. Ajuda de escrita: ideias soltas viram estrutura ou diálogo.
18. Atalho do botão de volume (duas vezes chama a Ágata).
19. Mapa de atalhos falado.
20. Modo "Ágata dorme".

### L5. Saúde, estudo, social, segurança (20)
1. Respiração e pausa guiadas.
2. Lembretes de água, alongar e descansar a voz.
3. Diário de sintomas.
4. Resumo de consulta (com aviso de que não substitui orientação médica).
5. Ouvir um texto longo e perguntar sobre ele.
6. Rascunho de capítulo falado no estilo definido, sem inventar fatos.
7. Banco de ideias de escrita por projeto.
8. Revisão de coerência (contradição entre trechos).
9. Datas e coisas que as pessoas contaram.
10. Sugestão de saudação para datas importantes.
11. Resumo de grupos de família (só o que interessa).
12. Verificação de vazamento de e-mail ou número.
13. Gerenciar permissões dos apps.
14. Alerta de login estranho lendo e-mails de segurança.
15. Resumo de armazenamento.
16. Backup agendado de notas e escolhas.
17. Modo viagem (sem rede).
18. Histórico de uso por recurso.
19. Tutorial falado de cada recurso novo.
20. Linha do tempo de versões.

### L6. Dinheiro, trabalho, entretenimento, voz, privacidade (20)
1. Conferir valor, destinatário e banco antes de pagar. Nunca toca no botão de pagar.
2. Resumo de gastos pelas notificações do banco.
3. Comparar preço pela câmera ou texto.
4. Avisar de cobrança repetida ou diferente.
5. Acompanhar entrega.
6. Rascunho de e-mail por tópicos.
7. Preparar reunião.
8. Ata falada.
9. Modelos de resposta frequente.
10. Narrar jogos de texto e histórias interativas.
11. Perguntas e respostas sobre o que já leu ou ouviu.
12. Companhia de leitura (explicar palavra ou contexto).
13. Sugerir o próximo episódio ou capítulo.
14. Comandos encadeados numa frase.
15. Apelidos para ações ("modo cama").
16. Dicionário de pronúncia para o TalkBack.
17. Modo "fala comigo" (narra o que faz).
18. Apagar rastro depois de um prazo.
19. Aviso de quando algo sai do aparelho (nuvem), aceitar uma vez ou sempre.
20. Auditoria mensal: local versus nuvem.

### L7. Família, rotina, transporte, criatividade, confiança, app (só 3 SIM)
Todos **NÃO**, exceto os de comportamento, que ficaram SIM:
- 17. Placar de acertos da Ágata, por recurso.
- 18. Botão "isso foi errado" em qualquer ação ou sugestão.
- 19. Modo ensaio geral: recurso novo por 24 horas em modo teste.

Itens recusados (registro): modo cuidadora, lembrete de remédio de outra pessoa, resumo do que a criança ou idoso disse, mensagem de voz em lote, agenda falada do dia, avisos por hábito, pausas por tempo de tela, modo foco com exceções, anunciar parada de ônibus, aviso de atraso de linha, guardar lugares, ajuda ao chamar carro de aplicativo, banco de vozes e tons seus, áudio de trechos seus, reescrever no seu estilo, detectar vício de linguagem.
Os dois itens "Para o app" desta leva (20 instalação guiada do Motor local, 21 central de ajuda por voz) ficaram sem resposta clara. Perguntar antes de incluir. (Instalação guiada do Motor local está coberta pelo L10.4.)

### L8. Jeito de agir, de falar e de aprender (19)
1. Nível de iniciativa de 1 a 4.
2. Confirmar antes de agir, por tipo de ação.
3. Dizer o que vai fazer antes, com 2 s para mandar parar.
4. Comando "para" que interrompe tudo.
5. "Desfaz" reverte a última ação quando possível.
6. Tamanho da fala (curta, média, detalhada).
7. Quanto explica o motivo (nunca, se perguntar, sempre).
8. Sem enrolação.
9. Admitir quando não sabe.
10. Pedir esclarecimento só uma vez.
11. Corrigir de forma permanente ("não faz mais isso" vira regra).
12. Lista de regras visível, com ligar, desligar e apagar.
13. Rever regras antigas todo mês.
14. Avisar quando duas regras conflitam.
15. Ajuste de calor, de técnica a calorosa.
16. Humor com intensidade, sem piada em assunto sério.
17. Reconhecer clima ruim e encurtar a fala.
18. Perfis de comportamento salvos (Trabalho, Casa, Cansada).
19. Pré-visualizar o jeito dela com uma frase de exemplo.

### L9. Sons, documentos, internet, conversa, dados, app (21)
1. Reconhecer sons importantes (campainha, alarme, choro, água).
2. Aviso de fogão ou água esquecidos.
3. Nível de barulho do lugar.
4. Identificar música tocando.
5. Preencher formulário por voz.
6. Ler contrato em linguagem simples (prazo, multa, renovação).
7. Comparar duas versões de um texto.
8. Extrair dados de comprovante.
9. Navegar por perguntas.
10. Resumir avaliações de produto ou app.
11. Checar se uma notícia é antiga ou repetida.
12. Modo baixa conexão.
13. Traduzir ao vivo no fone (depende dos modelos de tradução e transcrição).
14. Legenda falada de vídeo curto.
15. Avisar quando uma mensagem soa seca antes de enviar.
16. Resposta com humor para contatos marcados.
17. Diário de acesso (o que leu, de quais apps).
18. "Parar tudo" (revoga permissões, serviços e downloads).
19. Cópia legível de tudo que guarda sobre você.
20. Modo desenvolvedora (tempo, RAM, erro mais recente).
21. Votação de prioridade (marcar os 5 primeiros).

### L10. Cozinha, sono, idiomas, braille, clientes, app (22)
1. Receita passo a passo por voz.
2. Temporizadores com nome.
3. Converter medidas.
4. Substituir ingrediente.
5. Reconhecer o que tem na geladeira pela câmera (aviso de que pode errar).
6. Rotina de dormir falada.
7. Acordar suave com agenda do dia.
8. Diário de sono pela fala.
9. Sons de fundo para dormir com desligamento.
10. Treino de idioma por conversa.
11. Pronúncia.
12. Vocabulário do dia.
13. Explicar texto difícil em camadas.
14. Texto limpo para a linha braille (sem emoji, link longo, símbolos).
15. Versão "só texto" de qualquer mensagem.
16. Resumo curto para braille.
17. Resumo diário do atendimento.
18. Marcar cliente como importante.
19. Modelos de orçamento e prazo.
20. Pós-atendimento (mensagem de acompanhamento).
21. Busca universal dentro da Ágata.
22. Modo simples (esconde avançados, botão para ver tudo).

### L11. Fotos, viagem, redes, criação, emoção, app (só 2 SIM)
SIM:
- 20. Modo consolidar: agrupar recursos parecidos em um interruptor com opções internas.
- 21. Estimativa de peso por recurso antes de ligar (leve, médio, pesado em bateria, RAM e dados).

Todo o resto da leva foi **NÃO** (álbum falado, legenda de fotos, avaliar foto antes de enviar, memórias do dia, documentos de viagem, checklist de mala, explicar carta de órgão, protocolos, descrever post de rede social, resumo do feed, legenda de post, detectar discussão, ditar letra, marcar ritmo e rima, banco de referências, gravar ideia solta, escuta sem conselho, registro de humor, frases de apoio).

### L12. Organização, segurança das escolhas, saber o que acontece, modelos, evolução (21)
1. Famílias de recursos, cada uma com interruptor geral.
2. Favoritos.
3. Recentes.
4. Busca por voz ou texto nos interruptores.
5. "Quero depois" (lista de espera).
6. Confirmação ao ligar recurso de risco.
7. Interruptor mestre "tudo desligado", guardando o que estava ligado.
8. Biometria nas áreas sensíveis.
9. Alerta de conflito entre dois recursos.
10. Resumo falado "o que está ligado hoje".
11. Marca de novidade, dita uma vez.
12. Aviso de recurso parado há semanas.
13. Registro de erros em linguagem clara, com copiar e compartilhar.
14. Verificação de saúde ao abrir (permissões, modelos, Motor local).
15. Fila de downloads com pausa automática (rede, bateria) e retomada.
16. Verificar integridade do modelo e rebaixar só a parte ruim.
17. Aviso de versão melhor de um modelo.
18. Escolher onde guardar os modelos (interno ou cartão).
19. Perfil de teste e perfil de uso.
20. Voltar a uma versão anterior das escolhas.
21. Notas de versão por recurso.

### L13. Motor local, TalkBack, estabilidade, pontes (20)
1. Tela de status do Motor (rodando, RAM, modelo na memória).
2. Carregar o modelo só quando precisar, soltar parado.
3. Escolher o modelo por tarefa, dizendo qual foi usado.
4. Teste de velocidade ao baixar.
5. Reiniciar o Motor por botão.
6. Aviso de RAM baixa e adiar tarefa pesada.
7. Modo economia (modelos menores com bateria baixa).
8. Fallback para a nuvem com pergunta (uma vez ou sempre).
9. Ordem de foco revisada em todas as telas novas, com teste falado.
10. Marcadores de seção (cabeçalhos) nas telas longas.
11. Estado sempre dito igual ("nome, ligado ou desligado").
12. Avisos com prioridade (erro importante interrompe).
13. Alto contraste e fonte grande.
14. Modo seguro ao abrir depois de duas quedas.
15. Teste automático curto ao ligar cada recurso.
16. Relatório semanal curto.
17. Limite de tentativas: recurso que falha sozinho se desliga e avisa.
18. Aviso antes de atualização grande.
19. Canal único com o Atendente.
20. Compartilhar modelos entre apps (depois do Motor local estável).

### L14. Fone, tela de bloqueio, compartilhar, entrega por versões (20) — **?** sem resposta
1. Gestos no botão do fone.
2. Perfil por fone.
3. Aviso ao conectar ou desconectar (nome e bateria).
4. Bateria do fone e do relógio.
5. Modo carro ao conectar Bluetooth do carro.
6. Pausar a Ágata ao tirar o fone.
7. Ler avisos com a tela bloqueada, com escolha do nível.
8. Atalho "o que está na tela?" com gesto.
9. Tile de configuração rápida.
10. Widget falado de status.
11. Receber qualquer coisa pelo compartilhar do Android.
12. Caixa de entrada da Ágata.
13. Resposta por voz a partir da notificação.
14. Pacote de lançamento por tema (um bloco por versão).
15. Nota falada de teste com 5 coisas para testar com TalkBack.
16. Recurso novo nasce desligado, com aviso uma vez.
17. Reportar problema por voz, com registro anexado.
18. Lista de problemas conhecidos dentro do app.
19. Importar contatos favoritos de uma vez.
20. Primeiro uso guiado da janela.

## 6. Pendências

- Resposta da usuária para a L14.
- Confirmar se L7.20 e L7.21 (itens "para o app" daquela leva) entram.
- Votação de prioridade (L9.21): ela marca os 5 recursos que quer primeiro.
- Propor famílias para a janela (L12.1) antes de construir.
- Quando for compilar: seguir a skill `nova-versao` (próxima versão 2.29) e só com ordem direta.
- Antes de implementar recursos locais: conferir formatos e tamanhos reais dos modelos para Android. Não foram verificados.

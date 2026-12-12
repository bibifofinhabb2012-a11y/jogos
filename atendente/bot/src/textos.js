// Todas as mensagens que o assistente envia. O painel permite editar cada uma, e o perfil traz as suas.
// Uma mensagem deixada em branco no painel não é enviada.
// Os textos abaixo são os de um atendimento qualquer; cada perfil (perfis/*.json) troca pelos dele.

const PIX = '{pix_tipo}, {pix_chave}, {pix_titular}, {pix_banco}'

export const TEXTOS = [
  // ---------- menu ----------
  {
    chave: 'menu_principal',
    rotulo: 'Menu principal',
    ajuda: '{opcoes} é a lista numerada de opções. {atendente} é o nome de quem atende, dos Ajustes.',
    padrao: 'Olá! Aqui é o atendimento automático. Responda com o número da opção:\n\n{opcoes}\n\nA qualquer momento, digite 0 para voltar a este menu.'
  },
  {
    chave: 'submenu',
    rotulo: 'Submenu',
    ajuda: '{titulo} é o texto do item no painel de serviços. {opcoes} é a lista numerada.',
    padrao: '{titulo}\n\n{opcoes}\n\n0. Voltar ao menu principal'
  },
  {
    chave: 'indisponivel',
    rotulo: 'Serviço indisponível',
    ajuda: '{servico} é o nome do serviço.',
    padrao: '{servico} está indisponível no momento. Voltando ao menu.'
  },
  {
    chave: 'nao_entendi',
    rotulo: 'Não entendi (antes de repetir as opções)',
    ajuda: 'Enviada quando o cliente manda áudio, figurinha ou um número que não existe.',
    padrao: 'Não entendi. Responda só com o número da opção.'
  },
  {
    chave: 'rodape_texto',
    rotulo: 'Depois de uma resposta pronta (informação)',
    ajuda: 'Vai logo depois do texto de um item do tipo informação. Em branco, nada é acrescentado.',
    padrao: 'Para ver outra opção, responda com o número. Para voltar ao menu, digite 0.'
  },
  // ---------- roteiro do pedido ----------
  {
    chave: 'escolheu',
    rotulo: 'Serviço escolhido (antes da primeira pergunta)',
    ajuda: '{servico} é o serviço escolhido. {valor} é o preço. Vai na mesma mensagem da primeira pergunta do roteiro.',
    padrao: 'Você escolheu: {servico}, {valor}.'
  },
  {
    chave: 'pedir_nome',
    rotulo: 'Pedir nome',
    ajuda: '',
    padrao: 'Para continuar, escreva seu nome completo.'
  },
  {
    chave: 'nome_invalido',
    rotulo: 'Nome incompleto',
    ajuda: 'Só quando o roteiro pede o nome completo.',
    padrao: 'Preciso do seu nome completo, com nome e sobrenome.'
  },
  {
    chave: 'pedir_nascimento',
    rotulo: 'Pedir data de nascimento',
    ajuda: '{primeiro_nome} é o primeiro nome do cliente, se o roteiro já pediu o nome.',
    padrao: 'Obrigado, {primeiro_nome}. Agora escreva sua data de nascimento, por exemplo 03/05/1990.'
  },
  {
    chave: 'nascimento_invalido',
    rotulo: 'Data de nascimento não entendida',
    ajuda: '',
    padrao: 'Não consegui entender a data. Escreva dia, mês e ano, por exemplo 03/05/1990.'
  },
  {
    chave: 'resposta_vazia',
    rotulo: 'Resposta não entendida (perguntas do roteiro)',
    ajuda: 'Quando o cliente manda áudio ou figurinha numa pergunta que pede texto.',
    padrao: 'Não consegui ler. Escreva a resposta em texto, por favor.'
  },
  {
    chave: 'pedir_foto',
    rotulo: 'Pedir foto (com aviso de privacidade)',
    ajuda: '{dias} é o número de dias até a foto ser apagada, definido em Ajustes.',
    padrao: 'Agora envie uma foto.\n\nSua foto e seus dados são usados só para o seu atendimento. A foto e o comprovante são apagados depois de {dias} dias.'
  },
  {
    chave: 'foto_invalida',
    rotulo: 'Foto não recebida',
    ajuda: '',
    padrao: 'Preciso de uma foto. Toque no clipe ou na câmera e envie a foto.'
  },
  {
    chave: 'resumo',
    rotulo: 'Resumo do pedido e dados do Pix',
    ajuda: '{pedido}, {servico}, {valor}, {dados} (as respostas do roteiro, uma por linha), {nome}, {nascimento}, e os dados do Pix: ' + PIX + '. Logo depois, a chave Pix é enviada sozinha numa mensagem, para o cliente copiar.',
    padrao: 'Resumo do pedido número {pedido}\nServiço: {servico}\nValor: {valor}\n{dados}\n\nPara pagar, faça um Pix:\nTipo de chave: {pix_tipo}\nChave: {pix_chave}\nTitular: {pix_titular}\nBanco: {pix_banco}\n\nDepois envie aqui o comprovante, em foto ou PDF. A chave vai na próxima mensagem, para você copiar.'
  },
  {
    chave: 'pedido_recebido',
    rotulo: 'Pedido recebido, sem pagamento antes',
    ajuda: 'Quando o serviço não tem preço ou o pagamento está como "sem Pix" nos Ajustes. {pedido}, {servico}, {valor}, {dados}, {atendente}.',
    padrao: 'Recebi seu pedido número {pedido}.\nServiço: {servico}\n{dados}\n\nJá avisei. Você recebe a resposta por aqui.'
  },
  {
    chave: 'valor_sob_consulta',
    rotulo: 'Como o valor aparece nos serviços sob consulta',
    ajuda: '{taxa} é o preço do serviço, que é a taxa para enviar o pedido.',
    padrao: '{taxa} para enviar o pedido. O valor final é informado depois'
  },
  {
    chave: 'valor_a_combinar',
    rotulo: 'Como o valor aparece nos serviços sob consulta sem taxa',
    ajuda: 'Quando o serviço é sob consulta e o preço está em zero.',
    padrao: 'valor informado depois'
  },
  {
    chave: 'opcao_primeira',
    rotulo: 'Opção do menu com preço de primeira vez',
    ajuda: '{nome} do serviço, {preco} de primeira vez e {depois}, o preço normal.',
    padrao: '{nome}: {preco} na primeira vez (depois {depois})'
  },
  {
    chave: 'aviso_primeira',
    rotulo: 'Aviso de preço de primeira vez',
    ajuda: 'Vai logo depois do valor.',
    padrao: ' (preço de primeira vez)'
  },
  {
    chave: 'comprovante_invalido',
    rotulo: 'Comprovante não recebido',
    ajuda: '',
    padrao: 'Preciso do comprovante do Pix, em foto ou PDF. Para cancelar, digite 0.'
  },
  {
    chave: 'comprovante_recebido',
    rotulo: 'Comprovante recebido',
    ajuda: '{pedido} é o número do pedido.',
    padrao: 'Comprovante recebido! O pagamento vai ser conferido e a confirmação chega por aqui. Seu pedido é o número {pedido}.'
  },
  {
    chave: 'aguardando_mago',
    rotulo: 'Cliente escreve enquanto o pedido é conferido',
    ajuda: 'Enviada uma vez só. {pedido} é o número do pedido.',
    padrao: 'Seu pedido número {pedido} já foi recebido. Assim que for conferido, você recebe a resposta aqui. Para fazer outro pedido, digite 0.'
  },
  {
    chave: 'pagamento_confirmado',
    rotulo: 'Pagamento confirmado',
    ajuda: '{pedido} é o número do pedido.',
    padrao: 'Pagamento confirmado! Seu pedido número {pedido} já está em atendimento, e a conversa continua por aqui.'
  },
  {
    chave: 'valor_trabalho',
    rotulo: 'Valor informado depois (serviços sob consulta)',
    ajuda: '{pedido}, {valor} e os dados do Pix: ' + PIX + '.',
    padrao: 'Seu pedido número {pedido} foi avaliado. O valor é {valor}.\n\nPara pagar, faça um Pix:\nTipo de chave: {pix_tipo}\nChave: {pix_chave}\nTitular: {pix_titular}\nBanco: {pix_banco}\n\nDepois envie aqui o comprovante, em foto ou PDF.'
  },
  {
    chave: 'atendimento_encerrado',
    rotulo: 'Quando você libera o cliente',
    ajuda: 'Em branco por padrão: o cliente não recebe nada. {pedido} é o número do pedido.',
    padrao: ''
  },
  {
    chave: 'mago_novo_pedido',
    rotulo: 'Para você: novo pedido',
    ajuda: '{pedido}, {servico} com preço, {dados} (as respostas, numa linha), {nome}, {nascimento} por extenso.',
    padrao: 'Novo pedido número {pedido}. Serviço: {servico}. {dados}'
  },
  {
    chave: 'mago_comprovante_trabalho',
    rotulo: 'Para você: comprovante do valor informado depois',
    ajuda: '{pedido}, {nome}, {valor}.',
    padrao: 'Comprovante do valor final, pedido número {pedido}. Nome: {nome}. Valor: {valor}. Comprovante a seguir.'
  },
  // ---------- envios (carta do dia, signos) ----------
  {
    chave: 'pedir_signo',
    rotulo: 'Envios: pedir o signo',
    ajuda: '{lista} é o nome da lista. {signos} é a lista numerada dos 12 signos.',
    padrao: 'Para receber {lista}, qual é o seu signo? Responda com o número ou com a sua data de nascimento.\n\n{signos}'
  },
  {
    chave: 'signo_invalido',
    rotulo: 'Envios: signo não entendido',
    ajuda: '',
    padrao: 'Não entendi o signo. Responda com o número de 1 a 12, ou com a sua data de nascimento, por exemplo 03/05/1990.'
  },
  {
    chave: 'inscrito',
    rotulo: 'Envios: inscrição feita',
    ajuda: '{lista}, {quando} (por exemplo "todo dia às 08:00"), {signo} e {sair} (a palavra para parar).',
    padrao: 'Pronto! Você vai receber {lista} {quando}. Para parar de receber, responda {sair} a qualquer momento.'
  },
  {
    chave: 'ja_inscrito',
    rotulo: 'Envios: já recebia',
    ajuda: '{lista}, {quando}, {sair}.',
    padrao: 'Você já recebe {lista} {quando}. Para parar, responda {sair}.'
  },
  {
    chave: 'desinscrito',
    rotulo: 'Envios: parou de receber',
    ajuda: '{listas} são os nomes das listas.',
    padrao: 'Pronto, você não vai mais receber {listas}. Se quiser voltar, é só escolher de novo no menu.'
  },
  {
    chave: 'nao_inscrito',
    rotulo: 'Envios: pediu para parar, mas não recebia nada',
    ajuda: '',
    padrao: 'Você não está recebendo nenhuma mensagem automática.'
  },
  // ---------- agenda ----------
  {
    chave: 'lembrete_consulta',
    rotulo: 'Lembrete de horário marcado',
    ajuda: '{quando} é o dia e a hora por extenso. {servico} é o serviço (pode ficar vazio). Sai sozinho antes do horário; o cliente responde 1 ou 2.',
    padrao: 'Olá! Passando para lembrar do seu horário: {quando}.\n\nResponda 1 para confirmar ou 2 para cancelar.'
  },
  {
    chave: 'consulta_confirmada',
    rotulo: 'Cliente confirmou o horário',
    ajuda: '{quando} é o dia e a hora por extenso.',
    padrao: 'Confirmado! Esperamos você: {quando}.'
  },
  {
    chave: 'consulta_cancelada',
    rotulo: 'Cliente cancelou o horário',
    ajuda: '',
    padrao: 'Tudo bem, o horário foi cancelado. Quando quiser marcar outro, é só chamar.'
  },
  {
    chave: 'vaga_oferta',
    rotulo: 'Oferta de horário da lista de espera',
    ajuda: '{quando} é o dia e a hora do horário que vagou. Só sai depois de você aprovar.',
    padrao: 'Olá! Vagou um horário: {quando}. Você tinha pedido para ficar na lista de espera.\n\nResponda 1 para ficar com ele ou 2 para deixar passar.'
  },
  {
    chave: 'vaga_aceita',
    rotulo: 'Cliente aceitou o horário que vagou',
    ajuda: '{quando} é o dia e a hora por extenso.',
    padrao: 'Combinado! Seu horário ficou marcado: {quando}.'
  },
  {
    chave: 'vaga_recusada',
    rotulo: 'Cliente deixou o horário passar',
    ajuda: '',
    padrao: 'Sem problema. Você continua na lista de espera e avisamos se vagar outro horário.'
  },
  {
    chave: 'vaga_perdida',
    rotulo: 'O horário oferecido já foi ocupado',
    ajuda: '',
    padrao: 'Poxa, esse horário acabou de ser ocupado. Você continua na lista de espera.'
  }
]

export const TEXTOS_POR_CHAVE = Object.fromEntries(TEXTOS.map(t => [t.chave, t]))

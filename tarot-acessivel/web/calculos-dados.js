// Cálculos por data ou nome, sem sorteio (Ânima, Fase 5). Textos próprios, curtos, para a pessoa revisar.
// Lógica e tela em calculos.js. Nada aqui faz previsão de número, dinheiro ou aposta.
'use strict';

// ---------------------------------------------------------------- numerologia (pitagórica)
const NUM_TEXTOS = {
  1: 'Iniciativa, independência, começar algo do zero. Cuidado com a teimosia e com ficar sozinho demais.',
  2: 'Parceria, escuta, sensibilidade, saber mediar. Cuidado com depender demais dos outros e com a indecisão.',
  3: 'Comunicação, criatividade, expressão, alegria. Cuidado com a dispersão.',
  4: 'Estrutura, método, trabalho constante, confiança. Cuidado com a rigidez.',
  5: 'Mudança, liberdade, curiosidade, movimento. Cuidado com a inconstância e com os excessos.',
  6: 'Cuidado com os outros, responsabilidade, família, harmonia. Cuidado com querer controlar e com se sobrecarregar.',
  7: 'Estudo, silêncio, busca de sentido, olhar para dentro. Cuidado com o isolamento e a desconfiança.',
  8: 'Realização, organização, ambição, poder pessoal. Cuidado com o excesso de controle e de trabalho.',
  9: 'Encerrar ciclos, compaixão, visão ampla, generosidade. Cuidado com a dificuldade de soltar.',
  11: 'Número mestre. Intuição aguçada, inspiração, sensibilidade que ilumina os outros. Cuidado com a ansiedade.',
  22: 'Número mestre. Transformar uma visão grande em obra concreta. Cuidado com o peso da própria cobrança.',
  33: 'Número mestre. Serviço, ensino e acolhimento em grande escala. Cuidado para não se esquecer de si.'
};
const NUM_MESTRE_BASE = { 11: 2, 22: 4, 33: 6 };
const NUM_ANO = {
  1: 'ano de começar: plantar o que vai crescer nos próximos anos.',
  2: 'ano de paciência e parceria: as coisas amadurecem devagar.',
  3: 'ano de expressão, criação e vida social.',
  4: 'ano de trabalho e de base: organizar, construir, cuidar da saúde e do dinheiro.',
  5: 'ano de mudança, viagem e liberdade: o que estava parado se mexe.',
  6: 'ano de casa, família e compromisso: cuidar e ser cuidado.',
  7: 'ano de pausa, estudo e olhar para dentro: menos pressa, mais escuta.',
  8: 'ano de colheita e resultado: trabalho, dinheiro e poder pessoal em foco.',
  9: 'ano de encerrar: limpar, soltar o que já acabou e preparar o recomeço.'
};

// ---------------------------------------------------------------- Tzolkin maia (contagem tradicional, correlação GMT 584283)
const TZ_SIGNOS = [
  ['Imix', 'águas primordiais, o começo, nutrição'],
  ['Ik’', 'vento, sopro, inspiração, o espírito que se move'],
  ['Ak’bal', 'noite e casa, mistério, descanso, sonhos'],
  ['K’an', 'semente, milho, amadurecimento, fartura'],
  ['Chicchan', 'serpente, energia vital, instinto'],
  ['Cimi', 'morte e transformação, soltar o que terminou'],
  ['Manik’', 'a mão, cura, ação, oferta'],
  ['Lamat', 'estrela, abundância, harmonia'],
  ['Muluc', 'água, oferenda, emoção, purificação'],
  ['Oc', 'cão, lealdade, guia, caminho'],
  ['Chuen', 'macaco tecelão, arte, criatividade, jogo'],
  ['Eb', 'estrada, escada, destino, esforço de cada passo'],
  ['Ben', 'junco, crescimento, autoridade, lar'],
  ['Ix', 'jaguar, magia, terra, força silenciosa'],
  ['Men', 'águia, visão ampla, perspectiva'],
  ['Cib', 'coruja e cera, ancestrais, sabedoria, perdão'],
  ['Caban', 'terra, movimento, pensamento, sincronia'],
  ['Etz’nab', 'pedra de corte e espelho, verdade, clareza'],
  ['Cauac', 'tempestade, chuva, limpeza, renovação'],
  ['Ahau', 'senhor, sol, luz, realização']
];
const TZ_NUMEROS = ['', 'início', 'dualidade, equilíbrio', 'movimento', 'estrutura', 'centro, força própria', 'fluxo',
  'ponto de virada', 'harmonia', 'culminação', 'manifestação', 'soltar, dissolver', 'entendimento', 'conclusão, passagem'];

// ---------------------------------------------------------------- signo chinês
const CH_ANIMAIS = [
  ['Rato', 'esperto, adaptável, observador'], ['Boi', 'persistente, paciente, confiável'],
  ['Tigre', 'corajoso, intenso, independente'], ['Coelho', 'gentil, diplomático, cuidadoso'],
  ['Dragão', 'carismático, ambicioso, enérgico'], ['Serpente', 'reservado, analítico, intuitivo'],
  ['Cavalo', 'livre, sociável, ativo'], ['Cabra', 'sensível, criativo, pacífico'],
  ['Macaco', 'engenhoso, curioso, ágil'], ['Galo', 'cuidadoso, franco, organizado'],
  ['Cão', 'leal, justo, protetor'], ['Porco', 'generoso, sincero, aprecia o prazer']
];
// índice = último dígito do ano
const CH_ELEMENTOS = [['Metal', 'precisão e firmeza'], ['Metal', 'precisão e firmeza'], ['Água', 'fluidez e intuição'], ['Água', 'fluidez e intuição'],
  ['Madeira', 'crescimento e generosidade'], ['Madeira', 'crescimento e generosidade'], ['Fogo', 'paixão e ação'], ['Fogo', 'paixão e ação'],
  ['Terra', 'estabilidade e cuidado'], ['Terra', 'estabilidade e cuidado']];

// ---------------------------------------------------------------- biorritmo
const BIO_CICLOS = [
  { nome: 'Físico', dias: 23, tema: 'energia, disposição e resistência do corpo' },
  { nome: 'Emocional', dias: 28, tema: 'humor e sensibilidade' },
  { nome: 'Intelectual', dias: 33, tema: 'raciocínio, memória e foco' }
];

// ---------------------------------------------------------------- oráculo do nome (letras viram runas do Elder Futhark)
// Aproximação feita para o app, não é uma tradição histórica. Valor = apelido da runa em RUNAS_ELDER.
// Letra por letra: Thurisaz e Ingwaz ficam de fora, porque "th" e "ng" não soam assim em português.
const NOME_RUNAS = { A: 'Ansuz', B: 'Berkano', C: 'Kenaz', D: 'Dagaz', E: 'Ehwaz', F: 'Fehu', G: 'Gebo', H: 'Hagalaz', I: 'Isa', J: 'Jera',
  K: 'Kenaz', L: 'Laguz', M: 'Mannaz', N: 'Nauthiz', O: 'Othala', P: 'Perthro', Q: 'Kenaz', R: 'Raidho', S: 'Sowilo', T: 'Tiwaz',
  U: 'Uruz', V: 'Wunjo', W: 'Wunjo', X: 'Algiz', Y: 'Eihwaz', Z: 'Algiz' };

// ---------------------------------------------------------------- dados oraculares: planeta, signo e casa
const DO_PLANETAS = [
  ['Sol', 'identidade, brilho, vontade'], ['Lua', 'emoção, necessidade, intimidade'], ['Mercúrio', 'comunicação, ideias, trocas'],
  ['Vênus', 'afeto, valor, prazer'], ['Marte', 'ação, coragem, conflito'], ['Júpiter', 'expansão, confiança, oportunidade'],
  ['Saturno', 'limite, tempo, responsabilidade'], ['Urano', 'surpresa, ruptura, liberdade'],
  ['Netuno', 'sonho, intuição, ilusão'], ['Plutão', 'transformação, profundidade, poder']
];
const DO_SIGNOS = [
  ['Áries', 'de forma direta e com pressa'], ['Touro', 'devagar e com firmeza'], ['Gêmeos', 'com curiosidade, em conversa'],
  ['Câncer', 'com cuidado, protegendo'], ['Leão', 'com generosidade e presença'], ['Virgem', 'com atenção ao detalhe'],
  ['Libra', 'com equilíbrio, pesando os lados'], ['Escorpião', 'com intensidade, indo fundo'], ['Sagitário', 'com otimismo, abrindo horizontes'],
  ['Capricórnio', 'com disciplina, pensando a longo prazo'], ['Aquário', 'de um jeito novo, fora do comum'], ['Peixes', 'com sensibilidade, sem fronteiras claras']
];
const DO_CASAS = ['a própria pessoa e o jeito de se apresentar', 'dinheiro e valores', 'comunicação, estudos e o que está por perto',
  'casa, família e raízes', 'criação, prazer, amor e diversão', 'rotina, trabalho do dia a dia e saúde', 'parcerias e relações',
  'intimidade, recursos compartilhados e crises', 'viagens, estudos longos e crenças', 'carreira e reputação',
  'amigos, grupos e projetos de futuro', 'recolhimento, o inconsciente e o que está escondido'];

// ---------------------------------------------------------------- lua
const LUA_FASES = [
  ['Lua nova', 'tempo de começar, de plantar intenções, de ficar quieto.'],
  ['Lua crescente, nos primeiros dias', 'tempo de dar os primeiros passos e de reunir o que precisa.'],
  ['Quarto crescente', 'tempo de agir e de decidir diante de obstáculos.'],
  ['Crescente gibosa', 'tempo de ajustar, de insistir e de refinar.'],
  ['Lua cheia', 'tempo de colher, de ver com clareza; as emoções costumam ficar mais altas.'],
  ['Minguante gibosa', 'tempo de agradecer, partilhar e ensinar o que aprendeu.'],
  ['Quarto minguante', 'tempo de soltar o que não serve e de revisar.'],
  ['Lua minguante, nos últimos dias', 'tempo de descansar e de se preparar para o recomeço.']
];

// ---------------------------------------------------------------- dicionário de sonhos (só interpretação simbólica)
// [termos que procuram, nome, texto]. Sonho não prevê número, dinheiro nem aposta.
const SONHOS = [
  [['agua', 'aguas'], 'Água', 'As emoções. Água limpa e calma pede paz; turva ou agitada mostra sentimento mal resolvido.'],
  [['mar', 'oceano', 'onda', 'ondas', 'maremoto'], 'Mar', 'O inconsciente e os sentimentos grandes. Ondas fortes: algo emocional que cresce e pede atenção.'],
  [['rio', 'riacho', 'correnteza'], 'Rio', 'O fluxo da vida. Seguir com a correnteza fala de aceitar; lutar contra, de resistir a uma mudança.'],
  [['chuva', 'chover'], 'Chuva', 'Limpeza e alívio, ou tristeza que precisa cair. Depende de como você se sentia no sonho.'],
  [['voar', 'voando', 'voo', 'voei', 'voou'], 'Voar', 'Sensação de liberdade e de ver de cima. Se havia medo, pode ser vontade de escapar de algo.'],
  [['cair', 'caindo', 'queda', 'caiu', 'cai'], 'Cair', 'Perda de controle ou de apoio. Costuma aparecer em fases de insegurança ou de muita cobrança.'],
  [['perseguido', 'perseguida', 'perseguicao', 'perseguindo', 'fugir', 'fugindo', 'correndo', 'correr'], 'Ser perseguido ou fugir', 'Evitar algo que incomoda: um sentimento, uma conversa, uma decisão. Pergunte quem ou o que perseguia.'],
  [['dentes', 'dente'], 'Dentes que caem ou quebram', 'Medo de perder a força, a aparência ou o controle; também mudança de fase e preocupação com o que se diz.'],
  [['morte', 'morrer', 'morto', 'morta', 'morreu', 'morrendo', 'morri'], 'Morte', 'Quase nunca é aviso literal. Costuma falar do fim de um ciclo e de transformação.'],
  [['falecido', 'falecida', 'defunto', 'cemiterio', 'enterro', 'velorio'], 'Falecido ou cemitério', 'Saudade, assunto não encerrado, ou uma lembrança que pede acolhimento. Reparar no que a pessoa dizia ou fazia.'],
  [['nascer', 'nascimento', 'bebe', 'gravida', 'gravidez', 'parto'], 'Bebê, gravidez, nascimento', 'Algo novo nascendo: projeto, fase, jeito de ser. Nem sempre fala de filho de verdade.'],
  [['casa', 'lar', 'moradia'], 'Casa', 'A própria pessoa. Cada cômodo é uma parte: porão, o escondido; sala, a vida com os outros; quarto, a intimidade.'],
  [['escola', 'prova', 'exame', 'faculdade'], 'Escola ou prova', 'Sentir-se avaliado. Aparece quando algo na vida de hoje parece um teste, mesmo muito depois da escola.'],
  [['atrasado', 'atraso', 'perder', 'perdi', 'perdendo'], 'Chegar atrasado ou perder algo', 'Medo de não dar conta, de deixar passar uma oportunidade, ou de decepcionar.'],
  [['onibus', 'trem', 'metro', 'ponto'], 'Ônibus ou trem', 'O rumo da vida e as pessoas que vão junto. Perder a condução: sentir que ficou para trás.'],
  [['carro', 'dirigir', 'direcao', 'volante', 'freio'], 'Carro', 'Como se conduz a própria vida. Sem freio ou sem direção: sensação de falta de controle.'],
  [['aviao', 'aeroporto', 'viagem', 'viajar', 'mala', 'bagagem'], 'Viagem, avião, mala', 'Mudança de fase, desejo de partir ou de recomeçar. A mala mostra o que se leva e o que pesa.'],
  [['estrada', 'caminho', 'trilha'], 'Estrada ou caminho', 'O rumo da vida. Estrada livre: clareza; bifurcação: escolha pendente.'],
  [['ponte'], 'Ponte', 'Passagem entre duas fases ou entre duas pessoas. Ponte frágil: medo da mudança.'],
  [['escada', 'degrau', 'degraus'], 'Escada', 'Subir é avançar, crescer; descer é voltar ao que ficou para trás. Ver como foi o esforço.'],
  [['porta', 'portao'], 'Porta', 'Uma oportunidade ou um limite. Porta fechada: algo ainda não liberado; aberta: convite.'],
  [['chave'], 'Chave', 'Acesso, solução. Procurar a chave: sentir que falta um meio de resolver algo.'],
  [['espelho'], 'Espelho', 'A imagem que se tem de si. Reparar no que se via e em como se sentia.'],
  [['elevador'], 'Elevador', 'Mudança de nível, de posição ou de humor. Elevador preso: sentir-se parado.'],
  [['nu', 'nua', 'nudez', 'pelado', 'pelada'], 'Nudez', 'Vulnerabilidade e medo de ser exposto. Se ninguém notava, é a própria cobrança.'],
  [['roupa', 'vestido', 'sapato', 'sapatos'], 'Roupa ou sapato', 'O papel que se veste diante dos outros. Roupa que não serve: um papel que ficou apertado.'],
  [['cabelo', 'cabelos'], 'Cabelo', 'Vitalidade, imagem, orgulho. Perder cabelo ou cortar: mudança, ou medo de perder força.'],
  [['fogo', 'incendio', 'queimar', 'chamas'], 'Fogo', 'Paixão, raiva ou transformação. Fogo que aquece é energia; fogo que destrói pede cuidado com um excesso.'],
  [['terra', 'chao', 'lama', 'barro'], 'Terra ou lama', 'Terra firme dá segurança; lama é sentir-se preso ou sujo em alguma situação.'],
  [['terremoto', 'tremor'], 'Terremoto', 'O chão da vida balançando: uma mudança forte ou uma crise de certezas.'],
  [['tempestade', 'trovao', 'raio', 'relampago'], 'Tempestade', 'Tensão acumulada que precisa sair. Costuma vir antes de uma limpeza.'],
  [['escuro', 'escuridao', 'noite'], 'Escuridão', 'O desconhecido, o que ainda não se vê. Dá medo e também guarda possibilidades.'],
  [['luz', 'claridade'], 'Luz', 'Clareza, esperança, uma resposta que chega.'],
  [['sol'], 'Sol', 'Vitalidade, ânimo, reconhecimento.'],
  [['lua'], 'Lua', 'O lado sensível e intuitivo, os ciclos, o que muda de fase.'],
  [['estrela', 'estrelas', 'ceu'], 'Estrelas e céu', 'Desejos, orientação, algo maior que a rotina.'],
  [['cobra', 'serpente'], 'Cobra', 'Algo que assusta ou fascina: instinto, desejo, cura ou traição. Depende do que ela fazia.'],
  [['cachorro', 'cao', 'cachorros'], 'Cachorro', 'Lealdade, proteção e amizade. Cachorro bravo: conflito com alguém próximo.'],
  [['gato', 'gatos'], 'Gato', 'Independência, intuição, sensibilidade. Pode falar de um lado mais livre da pessoa.'],
  [['cavalo'], 'Cavalo', 'Energia, impulso, liberdade. Cavalo domado ou selvagem mostra como se lida com a própria força.'],
  [['passaro', 'passaros', 'ave', 'aves'], 'Pássaro', 'Liberdade, recados, o que vem leve. Pássaro preso: vontade que não pode sair.'],
  [['peixe', 'peixes'], 'Peixe', 'Conteúdos do inconsciente que sobem à superfície; também fertilidade e criatividade.'],
  [['aranha', 'teia'], 'Aranha', 'Algo que prende ou que se tece com paciência. Medo de ficar enredado, ou criatividade.'],
  [['inseto', 'insetos', 'barata', 'formiga', 'mosquito'], 'Insetos', 'Pequenas preocupações que incomodam e se acumulam.'],
  [['animal selvagem', 'leao', 'lobo', 'urso', 'onca', 'tigre'], 'Animal selvagem', 'Instinto e força que ainda não foram domesticados; pode assustar e dar coragem.'],
  [['floresta', 'mato', 'selva', 'arvore', 'arvores'], 'Floresta e árvores', 'O desconhecido de si, ou raízes e crescimento. Perder-se na floresta: confusão interna.'],
  [['montanha', 'subir', 'escalar'], 'Montanha', 'Um desafio grande. Subir: esforço; chegar ao topo: realização.'],
  [['praia', 'areia'], 'Praia', 'Fronteira entre o consciente e o inconsciente. Descanso, ou beira de uma mudança.'],
  [['labirinto', 'perdido', 'perdida'], 'Labirinto ou estar perdido', 'Confusão diante de escolhas. Reparar se havia saída e como se sentia procurando.'],
  [['mae'], 'Mãe', 'Cuidado, origem, acolhimento, ou cobranças ligadas a esse lugar.'],
  [['pai'], 'Pai', 'Autoridade, proteção, regras, ou o que se herda dessa figura.'],
  [['crianca', 'criancas', 'filho', 'filha', 'filhos'], 'Criança', 'A parte espontânea e vulnerável da própria pessoa; ou a preocupação real com alguém.'],
  [['ex', 'ex-namorado', 'ex-namorada', 'ex-marido', 'ex-esposa', 'antigo amor'], 'Ex', 'Quase nunca é sobre voltar. Costuma lembrar algo que aquela relação despertava: um sentimento, um desejo, uma ferida.'],
  [['casamento', 'noivo', 'noiva', 'casar'], 'Casamento', 'União de partes de si, compromisso, ou mudança de fase. Nem sempre fala de uma relação real.'],
  [['briga', 'brigar', 'discussao', 'discutir', 'raiva'], 'Briga', 'Raiva guardada ou conflito interno. Vale pensar com quem, de fato, há algo por dizer.'],
  [['dinheiro', 'moeda', 'moedas', 'riqueza'], 'Dinheiro', 'Valor próprio, segurança, o que se considera que vale. É leitura simbólica, não palpite de aposta.'],
  [['comida', 'comer', 'fome', 'banquete'], 'Comida', 'Necessidade de nutrir-se: de afeto, de descanso, de ideias. Fome no sonho: falta de algo.'],
  [['festa', 'danca', 'dancar'], 'Festa ou dança', 'Vontade de celebrar, de pertencer, de se soltar.'],
  [['mascara', 'mascarado', 'fantasia'], 'Máscara', 'O que se mostra e o que se esconde. Quem estava por trás dela?'],
  [['telefone', 'celular', 'ligacao', 'mensagem'], 'Telefone', 'Comunicação. Não conseguir ligar ou ser atendido: sentir que a mensagem não chega.'],
  [['gritar', 'grito', 'voz', 'mudo', 'muda'], 'Não conseguir gritar ou falar', 'Sentir que não é ouvido, ou que há algo importante que não sai da garganta.'],
  [['paralisia', 'paralisado', 'paralisada', 'preso', 'presa'], 'Não conseguir se mover', 'Impotência diante de uma situação. Costuma aparecer com estresse alto ou sono ruim.'],
  [['trabalho', 'chefe', 'emprego', 'empresa'], 'Trabalho ou chefe', 'Cobrança, desempenho e como se lida com autoridade. Reparar no que se sentia.'],
  [['sangue', 'ferida', 'machucado'], 'Sangue ou ferida', 'Perda de energia, uma dor que precisa de cuidado, ou vida intensa. O contexto decide.'],
  [['banheiro', 'privada', 'vaso'], 'Banheiro', 'Limpar-se do que não serve, e também falta de privacidade. Banheiro sujo: assunto íntimo mal resolvido.'],
  [['vomitar', 'vomito'], 'Vomitar', 'Expulsar algo que não cai bem: uma situação, uma fala, uma culpa.'],
  [['sombra', 'monstro', 'demonio', 'fantasma', 'pesadelo'], 'Monstro, fantasma ou pesadelo', 'Medo ainda sem nome. Perguntar o que ele quer pode ser mais útil do que fugir dele.']
];

// Dados da sua vida: o VIDAVOX, de Airton Simille Marques (Curitiba, 1997), convertido para Pascal por José Antonio
// Borges (projeto DOSVOX, 1998). Cada linha: mês e dia em que o signo começa, e os dados do signo (Almanaque de Dirce Alves).
const VIDA_ROTULOS = ['Seu signo', 'Planeta regente', 'Seu anjo protetor', 'Sua cor mais favorável', 'Seu metal protetor', 'Sua pedra protetora',
  'Perfume que deve usar', 'Seu dia mais favorável', 'Sua maior virtude', 'Seu vício', 'Sentido mais aguçado', 'Seu tipo de inteligência',
  'Sua maneira de amar', 'Seu caráter', 'Sua planta símbolo', 'O seu número da sorte', 'Deve repetir sempre'];
const VIDA_SIGNOS = [
  [1, 21, ["Aquário", "Urano", "Uriel", "verde", "chumbo", "opala", "alfazema ou verbena", "sábado", "temperança", "inveja", "tato", "progressista", "liberto de preconceitos", "excêntrico", "orquídea", "8", "Eu sei"]],
  [2, 20, ["Peixes", "Netuno", "Asariel", "azul", "estanho", "ametista", "sândalo ou lírio", "quinta", "justiça", "gula", "supraconsciência", "arrojado", "sentimental", "sensível e melancólico", "aquática", "7", "Eu creio"]],
  [3, 21, ["Áries", "Marte", "Samuel", "vermelho", "ferro", "rubi", "hortelã ou alfazema", "terça", "fortaleza", "violência", "visão", "dinâmica", "conquistador", "colérico", "espada de São Jorge", "9", "Eu quero"]],
  [4, 21, ["Touro", "Vênus", "Anael", "anil", "cobre", "ágata", "rosa ou sândalo", "sexta", "perseverança no amor", "luxúria", "audição", "lenta", "sensual", "fleumático", "macieira", "6", "Eu tenho"]],
  [5, 21, ["Gêmeos", "Mercúrio", "Rafael", "amarelo", "mercúrio", "água marinha", "verbena ou narciso", "quarta", "temperança", "inveja", "intuição", "rápida", "inconstante", "nervoso", "acácia", "5", "Eu vou"]],
  [6, 21, ["Câncer", "Lua", "Gabriel", "violeta", "prata", "esmeralda", "lírio ou rosa", "segunda", "esperança", "avareza", "gustação", "sensitiva", "familiar", "melancólico e emotivo", "hortênsia", "2", "Eu sinto"]],
  [7, 22, ["Leão", "Sol", "Miguel", "alaranjado", "ouro", "diamante", "heliotrópio ou hortelã", "domingo", "fé", "vaidade", "olfação", "rápida plena", "demonstrativo", "apaixonado e colérico", "loureiro", "1", "Eu sou"]],
  [8, 23, ["Virgem", "Mercúrio", "Rafael", "amarelo", "mercúrio", "jaspe", "verbena ou pinho", "quarta", "temperança", "inveja", "intuição", "analítica", "inconstante", "fleumático moderado", "angélica e trevo", "5", "Eu analiso"]],
  [9, 23, ["Libra", "Vênus", "Anael", "anil", "cobre", "safira", "rosa ou sândalo", "sexta", "amor", "luxúria", "audição", "comparativo", "conjugal", "dialético", "roseira", "6", "Eu amo"]],
  [10, 23, ["Escorpião", "Plutão", "Azrael", "vermelho", "ferro", "topázio", "hortelã ou pinho", "terça", "fortaleza", "intransigência", "gustação", "profundo", "misterioso e absorvente", "reservado", "espada de São Jorge", "9", "Eu domino"]],
  [11, 22, ["Sagitário", "Júpiter", "Saquiel", "azul", "estanho", "turquesa azul", "sândalo ou lírio", "quinta", "justiça", "gula", "supraconsciência", "filosófica", "arrojado", "colérico e expansivo", "cedro", "3", "Eu vejo"]],
  [12, 22, ["Capricórnio", "Saturno", "Cassiel", "verde", "chumbo", "ônix", "alfazema ou pinho", "sábado", "prudência", "egoísmo", "tato", "racionalista", "racional", "disciplinado", "cacto", "8", "Eu posso"]],
];

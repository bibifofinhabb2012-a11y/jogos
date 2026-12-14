// Mapa astral (Ânima, Fase 7, etapa 3): textos de leitura. Rascunho próprio em pt-BR, escrito para o Ânima e para revisão
// da pessoa, sem copiar nenhum livro. Reflexão, não previsão. Sem gênero: usa "você" e substantivos.
// Ordem dos signos: Áries, Touro, Gêmeos, Câncer, Leão, Virgem, Libra, Escorpião, Sagitário, Capricórnio, Aquário, Peixes.
'use strict';

/** O que cada corpo representa. */
const MPD_FUNCAO = {
  sol: 'a identidade e a direção da vida', lua: 'o mundo emocional e as necessidades', mercurio: 'o jeito de pensar e de falar',
  venus: 'o afeto e aquilo que se valoriza', marte: 'a ação e o desejo', jupiter: 'a expansão e a confiança',
  saturno: 'o limite e a responsabilidade', urano: 'a mudança e a liberdade', netuno: 'o sonho e a sensibilidade',
  plutao: 'o poder e a transformação', no: 'a direção de crescimento'
};

/** Cada corpo em cada signo, um texto curto. */
const MPD_SIGNO = {
  sol: [
    'Identidade direta e iniciadora: você se afirma agindo primeiro e refletindo depois.',
    'Identidade que busca solidez, conforto e constância: avança devagar e não gosta de pressa.',
    'Identidade curiosa e comunicativa: você se define pelo que aprende, conta e troca.',
    'Identidade ligada a cuidado, memória e pertencimento: a segurança emocional vem primeiro.',
    'Identidade expressiva e generosa: você quer criar, brilhar e ter o próprio valor reconhecido.',
    'Identidade que procura utilidade e precisão: você se realiza melhorando o que toca.',
    'Identidade relacional e conciliadora: você se enxerga no outro e busca equilíbrio e justiça.',
    'Identidade intensa e reservada: você vai fundo, recusa a superficialidade e se transforma.',
    'Identidade que busca sentido, liberdade e horizonte: você precisa acreditar em algo maior.',
    'Identidade de responsabilidade e construção: você se mede pelo que consegue sustentar no tempo.',
    'Identidade original e independente: você faz parte de grupos, mas pensa por conta própria.',
    'Identidade sensível e porosa: você absorve o ambiente e se orienta por intuição e compaixão.'
  ],
  lua: [
    'Emoções rápidas e francas: a raiva sobe e passa depressa, e agir ajuda a acalmar.',
    'Emoções estáveis, que pedem conforto, rotina e prazeres do corpo para se acalmar.',
    'Emoções que passam pela palavra: você se acalma contando, escrevendo ou entendendo o que sente.',
    'Emoções profundas e protetoras: casa, família e memória pesam muito no seu bem-estar.',
    'Emoções calorosas e dramáticas: você precisa se sentir visto e valorizado para ficar bem.',
    'Emoções contidas e analíticas: você se acalma sendo útil e pondo a vida em ordem.',
    'Emoções que dependem de harmonia: o conflito desgasta, e a boa companhia equilibra.',
    'Emoções intensas e guardadas: você sente tudo fundo, demora a confiar e demora a esquecer.',
    'Emoções otimistas e inquietas: liberdade e movimento são necessidades emocionais.',
    'Emoções controladas e reservadas: você mostra pouco do que sente e se acalma com estrutura.',
    'Emoções distantes e racionais: você precisa de espaço e processa o que sente pela ideia.',
    'Emoções fluidas e empáticas: você absorve o clima ao redor e precisa de silêncio e descanso.'
  ],
  mercurio: [
    'Pensamento e fala rápidos e diretos, às vezes impacientes.',
    'Pensamento lento e firme: decisão tomada com calma e raramente revista.',
    'Mente ágil e curiosa, que salta de assunto e aprende com facilidade.',
    'Pensamento guiado pela memória e pelo sentimento: fala bem sobre o que cuida.',
    'Fala com convicção e presença: gosta de ensinar e de ser ouvido.',
    'Mente analítica e detalhista, boa para separar, corrigir e organizar.',
    'Pensa pesando os dois lados: fala com diplomacia e hesita em decidir.',
    'Mente investigativa e penetrante: percebe o que está por trás das palavras.',
    'Pensa em grande escala, gosta de teoria e fala com franqueza.',
    'Pensamento prático e estratégico: fala pouco e planeja a longo prazo.',
    'Mente original e inventiva, aberta a ideias fora do comum.',
    'Pensa por imagens e intuição: tem criatividade e, às vezes, dispersão.'
  ],
  venus: [
    'Afeto com impulso e franqueza: gosta da conquista e se cansa da demora.',
    'Afeto sensual, fiel e constante: valoriza conforto, toque e segurança.',
    'Afeto leve e conversador: pede troca de ideias e variedade.',
    'Afeto protetor e doméstico: demonstra amor cuidando e quer carinho em troca.',
    'Afeto generoso e caloroso: gosta de gestos grandes e de ser admirado.',
    'Afeto discreto, mostrado em atos úteis: prefere o cuidado ao discurso.',
    'Afeto elegante e cooperativo: valoriza harmonia, beleza e parceria.',
    'Afeto intenso, exclusivo e profundo: entrega total ou nenhuma.',
    'Afeto livre e aventureiro: precisa de espaço, humor e crescimento a dois.',
    'Afeto sério e leal: demora a se abrir e valoriza o compromisso.',
    'Afeto independente e amigo: valoriza a liberdade e laços fora do convencional.',
    'Afeto romântico, sensível e doador: atenção para não idealizar demais.'
  ],
  marte: [
    'Ação direta, corajosa e rápida: muita energia e pouca paciência.',
    'Ação lenta e persistente: difícil de mover e difícil de parar.',
    'Age pela palavra e em várias frentes ao mesmo tempo: energia ágil, porém dispersa.',
    'Ação indireta e protetora: defende o que ama e se recolhe quando se sente ameaçado.',
    'Ação com orgulho e coragem: conduz e não gosta de ser contrariado em público.',
    'Ação com método e atenção ao detalhe: a energia se gasta em trabalho e em crítica.',
    'Ação que evita o confronto: luta por justiça, mas hesita em começar.',
    'Ação estratégica e determinada: muita força de vontade, guardada até a hora certa.',
    'Ação por ideal e entusiasmo: franqueza, gosto por esporte e risco de exagero.',
    'Ação disciplinada e ambiciosa: trabalha com constância rumo a metas.',
    'Ação por causas e ideias: firmeza na própria visão e imprevisibilidade.',
    'Ação difusa e intuitiva: funciona melhor por inspiração do que por força.'
  ],
  jupiter: [
    'Expansão pela iniciativa e pela coragem.',
    'Expansão com paciência, recursos e prazer: atenção ao excesso material.',
    'Expansão pelo estudo, pelo contato e pela variedade de interesses.',
    'Expansão pelo cuidado, pela família e pela generosidade emocional.',
    'Expansão pela criatividade, pela generosidade e pela confiança.',
    'Expansão pelo serviço e pelo aperfeiçoamento: atenção ao perfeccionismo.',
    'Expansão pelas parcerias e pelo senso de justiça.',
    'Expansão pela profundidade e pela transformação, com recursos compartilhados.',
    'Expansão pela fé, pelas viagens e pelo conhecimento: Júpiter está em casa.',
    'Expansão lenta, por trabalho, estrutura e responsabilidade.',
    'Expansão pelas causas coletivas, pela amizade e pela originalidade.',
    'Expansão pela compaixão, pela fé e pela imaginação.'
  ],
  saturno: [
    'Lição de conter o impulso e agir com disciplina: medo de falhar ao começar.',
    'Lição de construir segurança por conta própria: medo de perda e de escassez.',
    'Lição de pensar com rigor: uma dificuldade de expressão que vira domínio.',
    'Lição de cuidar sem se sufocar: marcas de carência vindas da família.',
    'Lição de se valorizar sem aplauso: medo de não ser visto.',
    'Lição de aceitar o imperfeito: autocrítica forte.',
    'Lição de assumir compromisso: medo de errar nos vínculos.',
    'Lição de confiar e soltar o controle: medo de perda e de ferida.',
    'Lição de dar forma às crenças: dúvida e disciplina nos estudos.',
    'Lição de responsabilidade e maturidade, em casa: risco de rigidez.',
    'Lição de manter a liberdade com compromisso: estrutura para o novo.',
    'Lição de pôr limites à sensibilidade: medos difusos que pedem fé e rotina.'
  ],
  urano: [
    'Geração de ruptura rápida e de pioneirismo.',
    'Geração de mudanças nos valores, nos recursos e na relação com a terra.',
    'Geração de mudanças na comunicação e no aprendizado.',
    'Geração de mudanças nas famílias e nos lares.',
    'Geração de mudanças na criatividade e na liderança.',
    'Geração de mudanças no trabalho e na saúde.',
    'Geração de mudanças nas relações e nas leis.',
    'Geração de mudanças profundas e de crises que transformam.',
    'Geração de mudanças nas crenças e na ideia de liberdade.',
    'Geração de mudanças nas estruturas e nas instituições.',
    'Geração de ruptura tecnológica e coletiva: Urano está em casa.',
    'Geração de mudanças na espiritualidade e na imaginação.'
  ],
  netuno: [
    'Geração com ideal que inspira e também confunde a ação.',
    'Geração com sonho de beleza e de matéria.',
    'Geração com imaginação, ideias e ilusões na comunicação.',
    'Geração com ideal de família e de lar.',
    'Geração com ideal criativo e fascínio pelo brilho.',
    'Geração com ideal de serviço e dúvida sobre o trabalho.',
    'Geração com ideal de amor e de parceria.',
    'Geração com espiritualidade profunda e atração pelo mistério.',
    'Geração com busca espiritual ampla e fé.',
    'Geração em que os ideais encontram a estrutura: sonhos práticos e reinvenção.',
    'Geração com ideal coletivo e fé na tecnologia.',
    'Geração de compaixão, arte e espiritualidade: Netuno está em casa.'
  ],
  plutao: [
    'Geração de transformação por coragem e conflito.',
    'Geração de transformação nos recursos e no valor das coisas.',
    'Geração de transformação no pensamento e na fala.',
    'Geração de transformação das raízes e da família.',
    'Geração de transformação do poder pessoal e da criatividade.',
    'Geração de transformação do trabalho e da saúde.',
    'Geração de transformação das relações e da justiça.',
    'Geração de poder, crise e renascimento: Plutão está em casa.',
    'Geração de transformação das crenças e da visão de mundo.',
    'Geração de transformação das estruturas e do poder.',
    'Geração de transformação coletiva, das redes e da tecnologia.',
    'Geração de dissolução e renovação espiritual.'
  ],
  no: [
    'Crescer pela coragem, pela iniciativa e pela independência, deixando a dependência dos outros.',
    'Crescer pela calma, pela estabilidade e pelo valor próprio, deixando o excesso de crise.',
    'Crescer pela curiosidade e pela conversa, deixando a certeza de que já sabe tudo.',
    'Crescer pelo cuidado e pela vida emocional, deixando a ambição que isola.',
    'Crescer pela expressão e pelo coração, deixando o desejo de ficar na multidão.',
    'Crescer pelo método e pelo serviço, deixando a dispersão.',
    'Crescer pela cooperação e pelo equilíbrio, deixando o individualismo.',
    'Crescer pela profundidade e pela confiança, deixando o apego ao conforto.',
    'Crescer pela busca de sentido e pela visão ampla, deixando o excesso de detalhe.',
    'Crescer pela responsabilidade e pela construção, deixando a dependência emocional.',
    'Crescer pelo coletivo e pela originalidade, deixando a necessidade de aplauso.',
    'Crescer pela compaixão e pela entrega, deixando o excesso de crítica.'
  ]
};

/** Ascendente: jeito de chegar ao mundo. */
const MPD_ASC = [
  'Presença direta e enérgica: você chega agindo e se mostra pela coragem.',
  'Presença calma e firme: você chega devagar e passa segurança.',
  'Presença curiosa e comunicativa: você chega conversando, com leveza.',
  'Presença acolhedora e reservada: você chega devagar, protegendo o que sente.',
  'Presença marcante e calorosa: você chega querendo ser visto.',
  'Presença discreta e observadora: você chega analisando antes de se mostrar.',
  'Presença gentil e diplomática: você chega buscando harmonia.',
  'Presença intensa e misteriosa: você chega guardando mais do que mostra.',
  'Presença aberta e entusiasmada: você chega com humor e vontade de explorar.',
  'Presença séria e contida: você chega com cautela e transmite responsabilidade.',
  'Presença original e distante: você chega diferente, com independência.',
  'Presença sensível e sonhadora: você chega absorvendo o clima do lugar.'
];

/** Meio do Céu: direção pública e vocação. */
const MPD_MC = [
  'Vocação de iniciar, abrir caminho e liderar pela ação.',
  'Vocação de construir algo duradouro, ligada a recursos, arte ou natureza.',
  'Vocação de comunicar, ensinar, escrever ou fazer ponte entre pessoas.',
  'Vocação de cuidar, acolher e criar espaços de pertencimento.',
  'Vocação de criar, conduzir e aparecer com generosidade.',
  'Vocação de servir com técnica, precisão e melhoria constante.',
  'Vocação de mediar, de lidar com parcerias, estética ou justiça.',
  'Vocação de investigar, curar ou transformar situações difíceis.',
  'Vocação de ensinar, viajar, publicar ou orientar pelo sentido.',
  'Vocação de organizar, gerir e construir uma carreira de longo prazo.',
  'Vocação de inovar, trabalhar em grupo ou em causas coletivas.',
  'Vocação de cuidar, criar arte ou apoiar pela sensibilidade.'
];

/** Tema de cada casa. */
const MPD_CASA = [
  'o eu, o corpo e a imagem que você mostra',
  'dinheiro, bens e o que você valoriza',
  'comunicação, estudos, irmãos e o ambiente próximo',
  'casa, raízes e família',
  'criatividade, prazer, amor e filhos',
  'trabalho do dia a dia, saúde e rotina',
  'parcerias, casamento e sócios',
  'intimidade, recursos compartilhados, crises e transformação',
  'viagens, estudos superiores e crenças',
  'carreira, reputação e vocação',
  'amigos, grupos e projetos de futuro',
  'recolhimento, o inconsciente e o que fica escondido'
];

/** Aspectos, por nome. */
const MPD_ASPECTO = {
  'conjunção': 'As duas forças se fundem e agem juntas, com muita intensidade.',
  'sextil': 'As duas forças cooperam, e o resultado pede um pouco de iniciativa.',
  'quadratura': 'Há tensão entre as duas forças, que pede ação e ajuste.',
  'trígono': 'As duas forças fluem com facilidade, e há um talento natural.',
  'oposição': 'As duas forças puxam em sentidos opostos e pedem equilíbrio.'
};

const MPD_ELEMENTO = [
  ['fogo', 'Predomina o fogo: ação, entusiasmo e iniciativa.'],
  ['terra', 'Predomina a terra: praticidade, corpo e constância.'],
  ['ar', 'Predomina o ar: ideias, conversa e vínculos.'],
  ['água', 'Predomina a água: emoção, intuição e sensibilidade.']
];
const MPD_MODALIDADE = [
  ['cardinal', 'Predomina o modo cardinal: começar e dar impulso.'],
  ['fixo', 'Predomina o modo fixo: sustentar e persistir.'],
  ['mutável', 'Predomina o modo mutável: adaptar e transformar.']
];

const MPD_RETROGRADO = 'Está retrógrado: a energia se volta para dentro e pede revisão.';

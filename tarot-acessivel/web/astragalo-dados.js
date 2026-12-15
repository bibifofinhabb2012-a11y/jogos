// Astragalomancia (dados de osso): 4 ossos, faces 1, 3, 4 e 6 (as quatro faces do osso). 35 combinações, sem ordem.
// Textos próprios do Ânima (rascunho, a pessoa revisa). Chave: as faces em ordem crescente.
// Sentido de cada face: 1 começo ou solidão, 3 movimento, 4 firmeza, 6 plenitude.
'use strict';
const MAIS_OSSOS_FACES = [1, 3, 4, 6];
const MAIS_OSSOS = {
  '1111': 'Quatro uns: começo absoluto. Tudo está por fazer. Comece pequeno.',
  '1113': 'Um começo que logo ganha movimento. Siga o impulso, sem pressa.',
  '1114': 'Começo com base firme. Vale investir no que ainda é pequeno.',
  '1116': 'Um começo que já mostra o fim da jornada. Tenha fé no processo.',
  '1133': 'Dois começos e dois movimentos: muitas portas ao mesmo tempo. Escolha uma.',
  '1134': 'Algo novo se apoia no que já se move. Combine o antigo com o novo.',
  '1136': 'Um início ambicioso. Cuide para não pular etapas.',
  '1144': 'Começo calmo e estável. Construa devagar.',
  '1146': 'Início e plenitude se encontram. Reconheça o que já é bom.',
  '1166': 'Um começo cercado de abundância. Receba com gratidão e sem pressa.',
  '1333': 'O novo se espalha em movimento. Acompanhe, sem perder o rumo.',
  '1334': 'Movimento em direção a algo estável. O esforço compensa.',
  '1336': 'Muita agitação com um destino bom. Aguente o trecho.',
  '1344': 'Algo se firma depois de mudar. Aproveite a segurança que vem.',
  '1346': 'Os quatro sentidos presentes: começo, movimento, firmeza e plenitude. Um ciclo completo.',
  '1366': 'Começo, movimento e plenitude. Siga com alegria o que se abre.',
  '1444': 'Um começo sustentado por muita firmeza. Você tem apoio.',
  '1446': 'Segurança e plenitude cercam o que nasce. Tempo bom para plantar.',
  '1466': 'Um começo que já será colhido. Fique atento ao que chega.',
  '1666': 'Um começo cercado de plenitude: um bom presságio, sem exagero.',
  '3333': 'Quatro três: movimento total. Muita energia, cuidado com a dispersão.',
  '3334': 'Movimento que procura onde pousar. Escolha um destino.',
  '3336': 'Movimento intenso com chance de realização. Mantenha o ritmo.',
  '3344': 'Equilíbrio entre mexer e firmar. Metade do caminho já é sua.',
  '3346': 'Movimento, firmeza e plenitude: a jornada ganha sentido.',
  '3366': 'Movimento e alegria. Compartilhe o que conquistar.',
  '3444': 'Algo se move ao lado de muita estabilidade. Ajuste sem pressa.',
  '3446': 'Segurança com uma pitada de mudança e de fartura. Aproveite com moderação.',
  '3466': 'Movimento, firmeza e abundância dos dois lados. Tempo de colher.',
  '3666': 'Movimento cercado de plenitude: festa, encontro, boa notícia.',
  '4444': 'Quatro quatro: firmeza total. Estabilidade, mas cuide para não endurecer.',
  '4446': 'Firmeza que chega à plenitude. Sustente o que construiu.',
  '4466': 'Estabilidade e abundância juntas. Tempo de descansar e agradecer.',
  '4666': 'Firmeza cercada de plenitude: um tempo generoso. Divida.',
  '6666': 'Quatro seis: plenitude rara. Aproveite e agradeça, sem se apegar.'
};

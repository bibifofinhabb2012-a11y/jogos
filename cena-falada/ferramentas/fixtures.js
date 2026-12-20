// Projetos de exemplo para os testes da página (sem aparelho). Usado por testar-pagina.js e pelos testes de fluxo.
// rico: cenas (vídeo, foto, YouTube, com texto e efeito), faixas com trechos (um sobreposto, um com duração 0),
// álbum, marcadores. vazio: nada. antigo: música e narração da 3.x mais uma faixa da 3.6. quebrado: dados ruins.
const cena = (id, ms, extra) => Object.assign({ id, uri: 'content://v/' + id, origem: 'gravado', ini: 0, fim: ms, fonteDur: ms, textos: [], volume: 100, nome: '', desc: '' }, extra || {});

function projetos() {
  return [
    {
      id: 'rico', nome: 'Projeto rico', criado: 1, versaoFaixas: 41,
      clipes: [
        cena('c1', 5000, { textos: [{ texto: 'Olá', ini: 0, dur: 2000, posicao: 'base', tamanho: 'medio', animacao: 'nenhuma', estilo: 'caixa', cor: 'branco', letra: 'forte' }], desc: 'Uma pessoa acenando' }),
        cena('c2', 3000, { origem: 'foto', imagem: true, uri: 'content://f/1.jpg', temAudio: false }),
        cena('c3', 8000, { origem: 'youtube', volume: 60, efeitos: { velocidade: 2 } }),
        cena('c4', 4000, { origem: 'galeria' })
      ],
      fontes: [
        { id: 's1', uri: 'content://a/voz.m4a', nome: 'voz', duracao: 20000 },
        { id: 's2', uri: 'content://a/musica.mp3', nome: 'música', duracao: 60000 },
        { id: 's3', uri: 'content://a/yt.m4a', nome: 'do YouTube', duracao: 30000, origem: 'youtube' }
      ],
      faixas: [
        { id: 'f1', nome: '', volume: 100, abaixar: true, trechos: [
          { id: 't1', fonte: 's1', ini: 0, fim: 4000, entra: 1000, repetir: false },
          { id: 't2', fonte: 's1', ini: 2000, fim: 9000, entra: 3000, repetir: false },   // sobrepõe o t1
          { id: 't3', fonte: 's1', ini: 5000, fim: 5000, entra: 9000, repetir: false }    // duração 0
        ] },
        { id: 'f2', nome: 'Fundo', volume: 30, abaixar: false, trechos: [{ id: 't4', fonte: 's2', ini: 0, fim: 60000, entra: 0, repetir: true }] },
        { id: 'f3', nome: '', volume: 100, abaixar: false, trechos: [] }
      ],
      album: [{ id: 'al1', uri: 'content://f/2.jpg', nome: 'praia', desc: '' }, { id: 'al2', uri: 'content://f/3.jpg', nome: 'montanha', desc: '' }],
      marcadores: [{ id: 'm1', nome: 'Marcador 1', pos: 2500 }]
    },
    { id: 'vazio', nome: 'Projeto vazio', criado: 2, clipes: [], faixas: [], versaoFaixas: 41 },
    {
      id: 'antigo', nome: 'Projeto antigo', criado: 3,
      clipes: [cena('a1', 20000, { abaixarMusica: true })],
      musica: { uri: 'mus.mp3', nome: 'Minha música', duracao: 60000, volume: 40, ini: 5000, batidas: [5000, 5500, 6000], bpm: 120, periodo: 500 },
      narracao: { uri: 'voz.m4a', nome: 'Narração', duracao: 12000, ini: 1000, fim: 9000, volume: 0, galeria: 'g/voz.m4a' },
      faixas: [{ id: 'fa', uri: 'chuva.mp3', arquivo: 'chuva.mp3', duracao: 8000, ini: 0, fim: 8000, entra: 2000, volume: 80, repetir: false, abaixar: true }]
    },
    {
      id: 'quebrado', nome: 'Projeto com dados ruins', criado: 4,
      clipes: [cena('q1', 3000, { textos: undefined })],
      musica: null, narracao: { nome: 'sem arquivo' },
      fontes: [{ id: 'sq', uri: 'x', nome: 'x' }],
      faixas: [null, { id: 'fq1' }, { id: 'fq2', trechos: [null, { id: 'tq', fonte: 'sumiu', ini: 0, fim: 1000, entra: 0 }] }, 'texto solto']
    }
  ];
}
module.exports = { projetos, cena };

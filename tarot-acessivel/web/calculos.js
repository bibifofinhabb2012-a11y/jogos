// Cálculos por data ou nome, sem sorteio (Ânima, Fase 5): numerologia, Tzolkin, signo chinês, biorritmo,
// gematria, oráculo do nome (runas), dados oraculares, lua e dicionário de sonhos. Dados em calculos-dados.js.
// Carregado depois de app.js (usa $, A, CFG, falar, ir, aleatorio, guardar, guardado, PREPARAR).
'use strict';

const CL_CHAVE = 'tarot.calc';
const CL_MESES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro'];

// ---------------------------------------------------------------- utilidades
const clSemAcento = (s) => String(s).normalize('NFD').replace(/[̀-ͯ]/g, '');
const clLetras = (s) => clSemAcento(s).toUpperCase().replace(/[^A-Z]/g, '');
const clSomaDigitos = (n) => String(n).split('').reduce((a, d) => a + Number(d), 0);
/** Reduz a um dígito; com `mestres`, para em 11, 22 e 33. */
function clReduz(n, mestres) {
  while (n > 9 && !(mestres && (n === 11 || n === 22 || n === 33))) n = clSomaDigitos(n);
  return n;
}
const clPorCento = (n) => n + ' por cento';

/** "25/03/1990", "25-3-1990", "25 3 1990" ou "25031990". null = vazio, undefined = inválida. */
function clData(s) {
  const t = String(s || '').trim();
  if (!t) return null;
  const m = t.match(/^(\d{1,2})\D+(\d{1,2})\D+(\d{4})$/) || t.match(/^(\d{2})(\d{2})(\d{4})$/);
  if (!m) return undefined;
  const d = +m[1], mo = +m[2], y = +m[3], dt = new Date(Date.UTC(y, mo - 1, d));
  if (y < 1000 || mo < 1 || mo > 12 || dt.getUTCDate() !== d || dt.getUTCMonth() !== mo - 1) return undefined;
  return { y, m: mo, d };
}
function clHoje() { const h = new Date(); return { y: h.getFullYear(), m: h.getMonth() + 1, d: h.getDate() }; }
const clJdn = (x) => Math.round(Date.UTC(x.y, x.m - 1, x.d) / 86400000) + 2440588;
function clSomaDias(x, n) { const t = new Date(Date.UTC(x.y, x.m - 1, x.d + n)); return { y: t.getUTCFullYear(), m: t.getUTCMonth() + 1, d: t.getUTCDate() }; }
const clFala = (x) => x.d + ' de ' + CL_MESES[x.m - 1] + ' de ' + x.y;

// ---------------------------------------------------------------- numerologia
const clValorPitagorico = (letra) => ((letra.charCodeAt(0) - 65) % 9) + 1;
function clSomaLetras(letras) { return letras.split('').reduce((a, c) => a + clValorPitagorico(c), 0); }
function clNumerologia(v) {
  const letras = clLetras(v.nome || '');
  if (!letras && !v.nasc) return { erro: 'Preencha o nome, a data de nascimento, ou os dois.', campo: 'cl-nome' };
  const linha = (rotulo, n, explicacao) => rotulo + ' ' + n + ', ' + explicacao + ' ' + NUM_TEXTOS[n] + (NUM_MESTRE_BASE[n] ? ' Também se lê como ' + NUM_MESTRE_BASE[n] + '.' : '');
  const partes = [];
  if (v.nasc) {
    const n = clReduz(clReduz(v.nasc.d, true) + clReduz(v.nasc.m, true) + clReduz(v.nasc.y, true), true);
    partes.push(linha('Caminho de vida', n, 'pela data de nascimento: o rumo geral da vida.'));
  }
  if (letras) {
    partes.push(linha('Expressão', clReduz(clSomaLetras(letras), true), 'pelas letras do nome inteiro: o que você tende a fazer no mundo.'));
    const vogais = letras.replace(/[^AEIOU]/g, ''), consoantes = letras.replace(/[AEIOU]/g, '');
    if (vogais) partes.push(linha('Alma', clReduz(clSomaLetras(vogais), true), 'pelas vogais: o que move por dentro.'));
    if (consoantes) partes.push(linha('Personalidade', clReduz(clSomaLetras(consoantes), true), 'pelas consoantes: o que os outros costumam notar primeiro.'));
  }
  if (v.nasc) {
    const ref = v.ref || clHoje();
    const n = clReduz(clReduz(v.nasc.d) + clReduz(v.nasc.m) + clReduz(ref.y));
    partes.push('Ano pessoal ' + n + ', em ' + ref.y + ': ' + NUM_ANO[n]);
  }
  partes.push('Numerologia pitagórica: A=1 até I=9, e recomeça. A letra Y conta como consoante.');
  return { titulo: 'Numerologia', partes };
}

// ---------------------------------------------------------------- Tzolkin
function clTzolkin(x) {
  const j = clJdn(x) - 2456283; // 21/12/2012 = 4 Ahau
  return { num: ((((j + 3) % 13) + 13) % 13) + 1, sig: (((j + 19) % 20) + 20) % 20 };
}
function clTzolkinFala(rotulo, x) {
  const t = clTzolkin(x), s = TZ_SIGNOS[t.sig];
  return rotulo + ', ' + clFala(x) + ': ' + t.num + ' ' + s[0] + '. O número ' + t.num + ' é ' + TZ_NUMEROS[t.num] + '. ' + s[0] + ': ' + s[1] + '.';
}
function clTzolkinCalc(v) {
  const partes = [];
  if (v.nasc) partes.push(clTzolkinFala('Dia de nascimento', v.nasc));
  partes.push(clTzolkinFala(v.ref ? 'Dia de referência' : 'Hoje', v.ref || clHoje()));
  partes.push('Contagem tradicional de 260 dias (correlação GMT, 584283), não o calendário Dreamspell. Os significados são resumos populares.');
  return { titulo: 'Tzolkin, o calendário sagrado maia', partes };
}

// ---------------------------------------------------------------- signo chinês
function clChines(ano) {
  const a = CH_ANIMAIS[(((ano - 4) % 12) + 12) % 12], e = CH_ELEMENTOS[ano % 10];
  return { animal: a[0], jeito: a[1], elemento: e[0], elJeito: e[1], polo: ano % 2 === 0 ? 'yang' : 'yin' };
}
function clChinesCalc(v) {
  if (!v.nasc) return { erro: 'Falta a data de nascimento.', campo: 'cl-nasc' };
  const { y, m, d } = v.nasc, partes = [];
  // O ano chinês começa entre 21 de janeiro e 20 de fevereiro (lua nova): antes de 21/01 é sempre o ano anterior.
  const anos = (m === 1 && d < 21) ? [y - 1] : (m === 1 || (m === 2 && d <= 20)) ? [y - 1, y] : [y];
  anos.forEach((a) => {
    const c = clChines(a);
    partes.push((anos.length > 1 ? 'Se o ano chinês for o de ' + a + ': ' : 'Ano de ' + a + ': ') + c.animal + ' de ' + c.elemento + ', ' + c.polo + '. ' +
      c.animal + ': ' + c.jeito + '. ' + c.elemento + ': ' + c.elJeito + '.');
  });
  if (anos.length > 1) partes.push('O ano chinês começa na segunda lua nova depois do solstício de inverno, entre 21 de janeiro e 20 de fevereiro. Nessas datas, confira em um calendário chinês qual é o dia do seu ano novo: até ele vale o animal do ano anterior.');
  partes.push('Resumos populares, para reflexão.');
  return { titulo: 'Signo chinês e elemento', partes };
}

// ---------------------------------------------------------------- biorritmo
function clBiorritmo(v) {
  if (!v.nasc) return { erro: 'Falta a data de nascimento.', campo: 'cl-nasc' };
  const ref = v.ref || clHoje(), d = clJdn(ref) - clJdn(v.nasc);
  if (d < 0) return { erro: 'A data de referência vem antes do nascimento.', campo: 'cl-ref' };
  const partes = ['Biorritmo em ' + clFala(ref) + ', ' + d + ' dias depois do nascimento.'];
  BIO_CICLOS.forEach((c) => {
    const ang = (2 * Math.PI * d) / c.dias, val = Math.sin(ang), pct = Math.round(val * 100);
    const nivel = pct >= 50 ? 'alto' : pct <= -50 ? 'baixo' : 'médio';
    const crit = Math.abs(val) < 0.2;
    partes.push(c.nome + ', ciclo de ' + c.dias + ' dias, ' + c.tema + ': ' + clPorCento(pct) + ', ' + nivel + (Math.cos(ang) >= 0 ? ' e subindo' : ' e descendo') +
      (crit ? '. Dia crítico: o ciclo está cruzando o zero.' : '.'));
  });
  partes.push('Positivo é a fase de alta, negativo a de baixa. Biorritmo é um jogo popular e não tem comprovação científica: use como curiosidade.');
  return { titulo: 'Biorritmo', partes };
}

// ---------------------------------------------------------------- gematria (alfabeto latino, ordinal simples)
function clGematria(v) {
  const palavras = String(v.nome || '').trim().split(/\s+/).map(clLetras).filter(Boolean);
  if (!palavras.length) return { erro: 'Digite um nome, palavra ou frase.', campo: 'cl-nome' };
  const valor = (p) => p.split('').reduce((a, c) => a + (c.charCodeAt(0) - 64), 0);
  const total = palavras.reduce((a, p) => a + valor(p), 0), red = clReduz(total);
  const partes = ['Soma simples: ' + total + '. Reduzida a um dígito: ' + red + '.'];
  if (palavras.length > 1 && palavras.length <= 10) partes.push('Palavra por palavra: ' + palavras.map((p) => p + ' ' + valor(p)).join('; ') + '.');
  partes.push('O ' + red + ' lembra: ' + NUM_TEXTOS[red]);
  partes.push('Aqui vale a versão simples para o alfabeto latino, A=1 até Z=26. A gematria original usa as letras hebraicas, com outros valores.');
  return { titulo: 'Gematria', partes };
}

// ---------------------------------------------------------------- oráculo do nome (runas)
function clRunaPorApelido(ap) { return RUNAS_ELDER.find((r) => r[1] === ap); }
function clNomeRunas(v) {
  const palavras = String(v.nome || '').trim().split(/\s+/).map(clLetras).filter(Boolean);
  if (!palavras.length) return { erro: 'Digite um nome.', campo: 'cl-nome' };
  const estilo = CFG.estiloRunas === 'poetico' ? 'poetico' : 'curto';
  const seq = (p) => p.split('').map((c) => NOME_RUNAS[c]).filter(Boolean);
  const primeira = seq(palavras[0]), contagem = {};
  palavras.forEach((p) => seq(p).forEach((ap) => { contagem[ap] = (contagem[ap] || 0) + 1; }));
  const partes = ['Primeiro nome, letra por letra: ' + primeira.join(', ') + '.'];
  [...new Set(primeira)].forEach((ap) => {
    const r = clRunaPorApelido(ap);
    partes.push(ap + ', ' + r[2] + ': ' + significadoDaCarta('runas', r[0], false, estilo) + '.');
  });
  if (palavras.length > 1) {
    const resto = palavras.slice(1).map((p) => seq(p).join(', ')).join('. Próximo nome: ');
    partes.push('Os outros nomes: ' + resto + '.');
  }
  const top = Object.keys(contagem).sort((a, b) => contagem[b] - contagem[a])[0];
  partes.push('A runa que mais aparece no nome inteiro é ' + top + ', ' + contagem[top] + (contagem[top] === 1 ? ' vez.' : ' vezes.'));
  partes.push('Cada letra vira uma runa do Elder Futhark. É uma aproximação feita para o Ânima, não uma tradição antiga. Thurisaz e Ingwaz não aparecem, porque o português não tem esses sons.');
  return { titulo: 'Oráculo do nome, em runas', partes };
}

// ---------------------------------------------------------------- dados oraculares
function clDados() {
  const p = DO_PLANETAS[aleatorio(10)], s = DO_SIGNOS[aleatorio(12)], c = aleatorio(12);
  return {
    titulo: 'Dados oraculares: ' + p[0] + ', ' + s[0] + ', casa ' + (c + 1),
    partes: [
      'Planeta ' + p[0] + ': ' + p[1] + '.',
      'Signo ' + s[0] + ': isso aparece ' + s[1] + '.',
      'Casa ' + (c + 1) + ': o assunto é ' + DO_CASAS[c] + '.',
      'Junte os três e relacione com a pergunta que você fez.'
    ]
  };
}

// ---------------------------------------------------------------- lua
const LUA_P = 29.530588853, LUA_NOVA_REF = 2451550.1; // lua nova de 6/1/2000, 18h14 UTC
function clLua(v) {
  const x = v.ref || clHoje();
  const jd = Date.UTC(x.y, x.m - 1, x.d, 15) / 86400000 + 2440587.5; // meio-dia no horário de Brasília
  let idade = (jd - LUA_NOVA_REF) % LUA_P; if (idade < 0) idade += LUA_P;
  const fase = LUA_FASES[Math.floor(((idade + LUA_P / 16) % LUA_P) / (LUA_P / 8))];
  const ilum = Math.round(((1 - Math.cos((2 * Math.PI * idade) / LUA_P)) / 2) * 100);
  const ateCheia = ((LUA_P / 2 - idade) + LUA_P) % LUA_P, ateNova = (LUA_P - idade) % LUA_P;
  const quando = (dias) => (dias < 0.7 ? 'por volta de hoje' : 'por volta de ' + clFala(clSomaDias(x, Math.round(dias))));
  return {
    titulo: 'Lua em ' + clFala(x),
    partes: [
      fase[0] + ', com cerca de ' + clPorCento(ilum) + ' iluminada; ' + (idade <= LUA_P / 2 ? Math.round(idade) + ' dias depois da última lua nova.' :
        Math.round(LUA_P - idade) === 0 ? 'é o dia da lua nova.' : 'faltam ' + Math.round(LUA_P - idade) + ' dias para a próxima lua nova.'),
      'Segundo a tradição popular, ' + fase[1],
      'Próxima lua cheia ' + quando(ateCheia) + '. Próxima lua nova ' + quando(ateNova) + '.',
      'Cálculo aproximado, pode errar por um dia.'
    ]
  };
}

// ---------------------------------------------------------------- dicionário de sonhos
function clAcharSonhos(busca) {
  const q = clSemAcento(busca).toLowerCase().replace(/[^a-z\s-]/g, ' ').replace(/-/g, ' ').replace(/\s+/g, ' ').trim();
  if (!q) return [];
  const fichas = q.split(' ').filter((t) => t.length >= 2).flatMap((t) => (t.length > 3 && t.endsWith('s') ? [t, t.slice(0, -1)] : [t]));
  const casa = (f, termo) => f === termo || (f.length >= 5 && termo.startsWith(f)) || (termo.length >= 4 && f.startsWith(termo));
  return SONHOS.filter((s) => s[0].some((t0) => {
    const termo = t0.replace(/-/g, ' ');
    return fichas.some((f) => casa(f, termo)) || (termo.includes(' ') && q.includes(termo));
  }));
}
function clSonhos(v) {
  const achados = clAcharSonhos(v.busca || '');
  if (!String(v.busca || '').trim()) {
    return { titulo: 'Símbolos do dicionário de sonhos', partes: ['Digite uma palavra do sonho. Posso explicar: ' + SONHOS.map((s) => s[1].toLowerCase()).join(', ') + '.'] };
  }
  if (!achados.length) return { erro: 'Não achei esse símbolo. Tente uma palavra mais simples, como água, cair, casa ou cobra.', campo: 'cl-busca' };
  const lista = achados.slice(0, 8);
  const partes = lista.map((s) => s[1] + '. ' + s[2]);
  if (achados.length > lista.length) partes.push('Há mais ' + (achados.length - lista.length) + ' símbolos parecidos: procure por uma palavra mais específica.');
  partes.push('Leitura simbólica. Sonho não prevê número, dinheiro nem aposta. O que vale mais é o que você sentiu durante o sonho e o que está vivendo agora.');
  return { titulo: 'Sonhos: ' + lista.map((s) => s[1]).join(', '), partes };
}

// ---------------------------------------------------------------- dados da sua vida (VIDAVOX)
const CL_SEMANA = ['um domingo', 'uma segunda-feira', 'uma terça-feira', 'uma quarta-feira', 'uma quinta-feira', 'uma sexta-feira', 'um sábado'];
function clSignoVida(m, d) {
  const passados = VIDA_SIGNOS.filter((s) => m > s[0] || (m === s[0] && d >= s[1]));
  return (passados.length ? passados[passados.length - 1] : VIDA_SIGNOS[VIDA_SIGNOS.length - 1])[2];
}
function clVida(v) {
  if (!v.nasc) return { erro: 'Falta a data de nascimento.', campo: 'cl-nasc' };
  const n = v.nasc, h = clHoje(), dias = clJdn(h) - clJdn(n);
  if (dias < 0) return { erro: 'Essa data ainda não chegou. Confira o dia, o mês e o ano.', campo: 'cl-nasc' };
  const idade = h.y - n.y - (h.m < n.m || (h.m === n.m && h.d < n.d) ? 1 : 0);
  const num = (x) => x.toLocaleString('pt-BR');
  const partes = [
    'Você nasceu em ' + CL_SEMANA[new Date(Date.UTC(n.y, n.m - 1, n.d)).getUTCDay()] + ', ' + clFala(n) + '.',
    'Sua idade: ' + idade + (idade === 1 ? ' ano.' : ' anos.'),
    'Você já viveu ' + num(dias) + ' dias.',
    'Já dormiu em média ' + num(Math.floor(dias / 3)) + ' dias.',
    'Seu coração já bateu em média ' + num(dias * 80 * 24 * 60) + ' vezes.'
  ];
  clSignoVida(n.m, n.d).forEach((x, i) => partes.push(VIDA_ROTULOS[i] + ': ' + x + '.'));
  return { titulo: 'Dados da sua vida', partes };
}

// ---------------------------------------------------------------- assim falou o Profeta
/** Junta três previsões sem repetir pedaço. Depois de três encaixes, não puxa mais previsão que puxe outra. */
function clProfecias(sorteio, quantas) {
  const usados = new Set();
  const tirar = (lista, serve) => {
    const livres = lista.filter((t) => !usados.has(t) && (!serve || serve(t)));
    const t = livres[sorteio(livres.length)];
    usados.add(t);
    return t;
  };
  const abrir = (t, fundo) => t.replace(/~([EQP])/g, (_, c) => {
    if (c === 'E') return abrir(tirar(PROF_EMOCAO), fundo);
    if (c === 'Q') return abrir(tirar(PROF_QUEM), fundo);
    return abrir(tirar(PROF_PREVISAO, fundo >= 3 ? (p) => !p.includes('~P') : null), fundo + 1);
  });
  const arrumar = (t) => t.replace(/\baa(?=\s|quele)/g, 'à').replace(/\baaquele/g, 'àquele').replace(/\.{2,}/g, '.').replace(/\."/g, '"')
    .replace(/(^"?|[.!?] "?|: ")([a-zà-ú])/g, (_, antes, letra) => antes + letra.toUpperCase());
  return Array.from({ length: quantas }, () => arrumar(abrir(tirar(PROF_PREVISAO), 0)));
}
function clProfeta() { return { titulo: 'Assim falou o Profeta', partes: clProfecias(aleatorio, 3) }; }

// ---------------------------------------------------------------- a tela
const CL_MODOS = [
  { id: 'vida', nome: 'Dados da sua vida (Vidavox)', desc: 'Pela data de nascimento: dia da semana, idade, dias vividos, sono, batidas do coração e o que o almanaque diz do seu signo.',
    campos: ['nasc'], botao: 'Calcular', calc: clVida },
  { id: 'profeta', nome: 'Assim falou o Profeta', desc: 'Três profecias montadas ao acaso, para ouvir e rir ou refletir.',
    campos: [], botao: 'Ouvir o Profeta', calc: clProfeta },
  { id: 'numerologia', nome: 'Numerologia', desc: 'Caminho de vida, expressão, alma, personalidade e ano pessoal, pelo nome e pela data de nascimento. Dá para preencher só um dos dois.',
    campos: ['nome', 'nasc', 'ref'], rotulos: { nome: 'Nome completo, como no registro', ref: 'Data de referência para o ano pessoal (vazio = hoje)' }, botao: 'Calcular', calc: clNumerologia },
  { id: 'tzolkin', nome: 'Tzolkin maia', desc: 'O dia no calendário sagrado maia de 260 dias: número de 1 a 13 e um dos 20 sinais. Mostra o dia de nascimento, se preenchido, e o dia de referência.',
    campos: ['nasc', 'ref'], rotulos: { nasc: 'Data de nascimento (opcional)', ref: 'Outro dia (vazio = hoje)' }, botao: 'Calcular', calc: clTzolkinCalc },
  { id: 'chines', nome: 'Signo chinês e elemento', desc: 'O animal e o elemento do ano de nascimento.',
    campos: ['nasc'], botao: 'Calcular', calc: clChinesCalc },
  { id: 'bio', nome: 'Biorritmo', desc: 'Ciclos físico de 23 dias, emocional de 28 e intelectual de 33, contados desde o nascimento. Curiosidade popular, sem base científica.',
    campos: ['nasc', 'ref'], rotulos: { ref: 'Dia para consultar (vazio = hoje)' }, botao: 'Calcular', calc: clBiorritmo },
  { id: 'lua', nome: 'Lua do dia', desc: 'Fase da lua, quanto está iluminada e as próximas luas cheia e nova. Aproximado.',
    campos: ['ref'], rotulos: { ref: 'Dia (vazio = hoje)' }, botao: 'Ver a lua', calc: clLua },
  { id: 'gematria', nome: 'Gematria', desc: 'Valor de um nome, palavra ou frase, somando as letras de A=1 a Z=26.',
    campos: ['nome'], rotulos: { nome: 'Nome, palavra ou frase' }, botao: 'Calcular', calc: clGematria },
  { id: 'runas', nome: 'Oráculo do nome, em runas', desc: 'Cada letra do nome vira uma runa do Elder Futhark, com o significado das runas do primeiro nome.',
    campos: ['nome'], rotulos: { nome: 'Nome' }, botao: 'Ler o nome', calc: clNomeRunas },
  { id: 'dados', nome: 'Dados oraculares', desc: 'Três dados: um planeta, um signo e uma casa, para refletir sobre uma pergunta.',
    campos: [], botao: 'Jogar os dados', calc: clDados },
  { id: 'sonhos', nome: 'Dicionário de sonhos', desc: 'Significado simbólico de um elemento do sonho. Sem número da sorte e sem palpite de aposta.',
    campos: ['busca'], botao: 'Procurar', calc: clSonhos }
];
const CL_ROTULOS = {
  nome: 'Nome completo',
  nasc: 'Data de nascimento (dia, mês e ano, por exemplo 25/03/1990)',
  ref: 'Data de referência (vazio = hoje)',
  busca: 'Palavra do sonho (por exemplo: água, voar, cair)'
};
let clModo = null, clUltimo = null;

function clMostrarCampos() {
  ['nome', 'nasc', 'ref', 'busca'].forEach((c) => {
    const quer = !!clModo && clModo.campos.includes(c);
    $('cl-c-' + c).hidden = !quer;
    if (quer) $('cl-l-' + c).textContent = (clModo.rotulos && clModo.rotulos[c]) || CL_ROTULOS[c];
  });
  $('cl-painel').hidden = !clModo;
  if (clModo) { $('cl-desc').textContent = clModo.desc; $('cl-calcular').textContent = clModo.botao; }
  document.querySelectorAll('#cl-menu button').forEach((b) => b.setAttribute('aria-pressed', clModo && b.dataset.modo === clModo.id ? 'true' : 'false'));
}

function clEscolher(id) {
  clModo = CL_MODOS.find((m) => m.id === id);
  clUltimo = null; $('cl-resultado').hidden = true;
  clMostrarCampos();
  falar(clModo.nome + '. ' + clModo.desc);
  const primeiro = clModo.campos.length ? $('cl-c-' + clModo.campos[0]).querySelector('input') : $('cl-calcular');
  setTimeout(() => primeiro.focus(), 120);
}

function clCalcular() {
  if (!clModo) return;
  const v = { nome: $('cl-nome').value.trim(), busca: $('cl-busca').value.trim() };
  for (const c of ['nasc', 'ref']) {
    if (!clModo.campos.includes(c)) { v[c] = null; continue; }
    const d = clData($('cl-' + c).value);
    if (d === undefined) { falar('Não entendi a data. Escreva dia, mês e ano, por exemplo 25/03/1990.', true); $('cl-' + c).focus(); return; }
    v[c] = d;
  }
  if (!clModo.campos.includes('nome')) v.nome = '';
  if (!clModo.campos.includes('busca')) v.busca = '';
  if (clModo.campos.includes('nome') || clModo.campos.includes('nasc')) guardar(CL_CHAVE, { nome: $('cl-nome').value.trim(), nasc: $('cl-nasc').value.trim() });
  const r = clModo.calc(v);
  if (r.erro) { falar(r.erro, true); const el = $(r.campo); if (el && el.offsetParent) el.focus(); return; }
  clUltimo = r;
  $('cl-res-titulo').textContent = r.titulo;
  const box = $('cl-res-texto'); box.innerHTML = '';
  r.partes.forEach((p) => { const el = document.createElement('p'); el.textContent = p; box.appendChild(el); });
  $('cl-resultado').hidden = false;
  falar(r.partes.join(' '));
  setTimeout(() => $('cl-res-titulo').focus(), 120);
}

PREPARAR.calculos = () => {
  const menu = $('cl-menu');
  if (!menu.children.length) {
    CL_MODOS.forEach((m) => {
      const li = document.createElement('li'), b = document.createElement('button');
      b.textContent = m.nome; b.dataset.modo = m.id; b.onclick = () => clEscolher(m.id);
      li.appendChild(b); menu.appendChild(li);
    });
  }
  const g = guardado(CL_CHAVE, {});
  if (!$('cl-nome').value) $('cl-nome').value = g.nome || '';
  if (!$('cl-nasc').value) $('cl-nasc').value = g.nasc || '';
  clMostrarCampos();
};

$('b-calculos').onclick = () => ir('calculos');
$('cl-calcular').onclick = clCalcular;
['cl-nome', 'cl-nasc', 'cl-ref', 'cl-busca'].forEach((id) => $(id).addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); clCalcular(); } }));
$('cl-mandar').onclick = () => { if (clUltimo) A.mandarTexto(clUltimo.titulo + '\n' + clUltimo.partes.join('\n')); };
$('cl-esquecer').onclick = () => {
  guardar(CL_CHAVE, {}); $('cl-nome').value = ''; $('cl-nasc').value = ''; falar('Apaguei o nome e a data guardados neste aparelho.');
};

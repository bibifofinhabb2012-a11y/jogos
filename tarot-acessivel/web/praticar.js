// Ânima 1.10: adicionar baralho (3 jeitos), câmera na tela, tiragem padrão de cada baralho, modo praticar (estudo e quiz).
// Carregado por último (usa app.js e anima.js).
'use strict';

// ---------------------------------------------------------------- Tiragem padrão de cada baralho
const TIRAGEM_PADRAO_EMBUTIDOS = {}; // desde a 1.26, todos começam na tiragem livre (sem número fixo)
function tiragemPadraoDe(b) {
  if (!b) return '';
  if (b.embutido) {
    const t = (CFG.tiragemBaralho || {})[b.id];
    return t != null ? t : TIRAGEM_PADRAO_EMBUTIDOS[b.id] || '';
  }
  return b.tiragem || '';
}
function mudarTiragemPadrao(b, id) {
  if (b.embutido) { CFG.tiragemBaralho = Object.assign({}, CFG.tiragemBaralho, { [b.id]: id }); salvarCfg(); return true; }
  const ok = salvarBaralho(Object.assign({}, b, { tiragem: id }));
  if (ok) b.tiragem = id;
  return ok;
}
/** Lista de tiragens para escolher como padrão (todas menos o praticar). */
function opcoesDeTiragem(sel, valor, textoNenhuma) {
  sel.innerHTML = '';
  const o0 = document.createElement('option'); o0.value = ''; o0.textContent = textoNenhuma; sel.appendChild(o0);
  todasTiragens().filter((t) => !t.praticar).forEach((t) => { const o = document.createElement('option'); o.value = t.id; o.textContent = t.nome; sel.appendChild(o); });
  sel.value = Array.from(sel.options).some((o) => o.value === valor) ? valor : '';
}
const nomeDaTiragem = (id) => { const t = todasTiragens().find((x) => x.id === id); return t ? (t.titulo || t.nome) : ''; };

// na tela do baralho
const prepararBaralhoOriginal = PREPARAR.baralho;
PREPARAR.baralho = () => {
  prepararBaralhoOriginal();
  const b = acharBaralho(baralhoAberto);
  if (!b) return;
  opcoesDeTiragem($('bd-tiragem'), tiragemPadraoDe(b), 'Nenhuma: tiragem livre, ou a última escolhida');
  $('bd-visivel').hidden = !!b.embutido;
  $('bd-add-galeria').hidden = !!b.embutido;
};
$('bd-tiragem').onchange = () => {
  const b = acharBaralho(baralhoAberto), v = $('bd-tiragem').value;
  if (!mudarTiragemPadrao(b, v)) { falar('Não consegui guardar.', true); return; }
  falar(v ? 'Pronto: ' + b.nome + ' começa com ' + nomeDaTiragem(v) + '.' : 'Pronto: sem tiragem padrão.');
};

// na Nova tiragem, o baralho escolhido traz a tiragem dele
function aplicarTiragemPadrao() {
  const t = tiragemPadraoDe(acharBaralho($('e-baralho').value));
  if (t && Array.from($('e-tiragem').options).some((o) => o.value === t)) $('e-tiragem').value = t;
}

// ---------------------------------------------------------------- Praticar (na lista de tiragens)
TIRAGENS.splice(TIRAGENS.findIndex((t) => t.livre), 0,
  { id: 'praticar', nome: 'Praticar: tiragem de estudo ou quiz das cartas', titulo: 'Prática', praticar: true });

// desde a 1.29 o Praticar tem botão próprio no início: na Nova tiragem ele não aparece na lista
let modoPraticar = false;
$('b-praticar').onclick = () => { modoPraticar = true; ir('escolha'); };
$('b-nova').addEventListener('click', () => { modoPraticar = false; }, true);
const prepararEscolhaOriginal = PREPARAR.escolha;
PREPARAR.escolha = () => {
  prepararEscolhaOriginal();
  aplicarTiragemPadrao();
  const st = $('e-tiragem'), op = Array.from(st.options).find((o) => o.value === 'praticar');
  if (modoPraticar) st.value = 'praticar';
  else { if (op) op.remove(); if (!st.value) st.value = 'livre'; }
  st.hidden = modoPraticar; $('e-tiragem-rotulo').hidden = modoPraticar;
  $('tela-escolha').querySelector('h2').textContent = modoPraticar ? 'Praticar' : 'Nova tiragem';
  $('e-pratica-modo').value = CFG.praticaModo || 'estudo';
  $('e-quiz-qtd').value = String(CFG.quizQtd != null ? CFG.quizQtd : 10);
  atualizarEscolha();
};
$('e-baralho').addEventListener('change', () => { aplicarTiragemPadrao(); atualizarEscolha(); });

const atualizarEscolhaOriginal = atualizarEscolha;
atualizarEscolha = function () {
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value);
  const praticar = !!(t && t.praticar);
  $('e-praticar').hidden = !praticar;
  if (praticar) {
    const quiz = $('e-pratica-modo').value === 'quiz';
    $('e-estudo-caixa').hidden = quiz; $('e-quiz-caixa').hidden = !quiz;
    $('e-cliente-caixa').hidden = true;
    $('e-invertidas-caixa').hidden = quiz;
    $('e-ir').textContent = quiz ? 'Começar o quiz' : 'Embaralhar para praticar';
    // as tiragens de estudo: as que têm posições fixas
    const sel = $('e-pratica-tiragem'), antes = sel.value || CFG.praticaTiragem || 'tres';
    sel.innerHTML = '';
    todasTiragens().filter((x) => x.pos && !x.praticar).forEach((x) => { const o = document.createElement('option'); o.value = x.id; o.textContent = x.nome; sel.appendChild(o); });
    sel.value = Array.from(sel.options).some((o) => o.value === antes) ? antes : 'tres';
    if (quiz) montarTiposDeQuiz();
    // os outros quadros (montes, europeu...) não valem aqui
    ['e-livre', 'e-montes', 'e-afrodite', 'e-europeu', 'e-apagar-minha'].forEach((id) => { $(id).hidden = true; });
    const b = acharBaralho($('e-baralho').value);
    $('e-explica').textContent = quiz ? explicaQuiz(b) : 'A tiragem de estudo funciona como uma tiragem normal, mas não entra nas tiragens guardadas e não tem consulente nem link. Serve para treinar a leitura.';
    return;
  }
  $('e-cliente-caixa').hidden = false; $('e-invertidas-caixa').hidden = false;
  $('e-ir').textContent = 'Embaralhar';
  atualizarEscolhaOriginal();
};
$('e-pratica-modo').onchange = () => { CFG.praticaModo = $('e-pratica-modo').value; salvarCfg(); atualizarEscolha(); };
$('e-pratica-tiragem').onchange = () => { CFG.praticaTiragem = $('e-pratica-tiragem').value; salvarCfg(); };
$('e-quiz-tipo').onchange = () => { CFG.quizTipo = $('e-quiz-tipo').value; salvarCfg(); $('e-explica').textContent = explicaQuiz(acharBaralho($('e-baralho').value)); };
$('e-quiz-qtd').onchange = () => { CFG.quizQtd = Number($('e-quiz-qtd').value); salvarCfg(); };

const montarTiragemOriginal = montarTiragem;
montarTiragem = function () {
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value);
  if (!t || !t.praticar) return montarTiragemOriginal();
  const e = todasTiragens().find((x) => x.id === $('e-pratica-tiragem').value) || TIRAGENS[1];
  return { id: e.id, nome: 'Prática: ' + (e.titulo || e.nome), pos: e.pos.map((p) => Object.assign({}, p)), explica: e.explica || '', praticar: true };
};

const novaLeituraOriginal = novaLeitura;
novaLeitura = function (b, tiragem, cliente, invertidas) {
  novaLeituraOriginal(b, tiragem, tiragem.praticar ? '' : cliente, invertidas);
  if (tiragem.praticar) { leitura.praticar = true; guardar('tarot.leitura', leitura); }
};
// a prática não vai para as tiragens guardadas
const salvarLeituraOriginal = salvarLeitura;
salvarLeitura = function () {
  if (leitura && leitura.praticar) { guardar('tarot.leitura', leitura); return; }
  salvarLeituraOriginal();
};

$('e-ir').onclick = () => {
  const b = acharBaralho($('e-baralho').value);
  if (!b) return;
  const t = todasTiragens().find((x) => x.id === $('e-tiragem').value);
  if (t && t.praticar && $('e-pratica-modo').value === 'quiz') { comecarQuiz(b); return; }
  const m = montarTiragem();
  const erro = problemaDaTiragem(b, m);
  if (erro) { falar('Não dá: ' + erro, true); return; }
  novaLeitura(b, m, $('e-cliente').value.trim(), $('e-invertidas').checked);
  ir('embaralhar');
};

// na mesa da prática: sem link para o consulente e sem consulente
const aoAtualizarMesaAnima = window.aoAtualizarMesa;
window.aoAtualizarMesa = (l) => {
  const pratica = !!l.praticar;
  $('m-link-caixa').hidden = pratica;
  $('mesa-abas').hidden = pratica;
  if (pratica && abaMesa !== 'cartas') mostrarAba('cartas');
  const rc = $('m-cliente');
  if (rc) { rc.hidden = pratica; if (rc.previousElementSibling && rc.previousElementSibling.tagName === 'LABEL') rc.previousElementSibling.hidden = pratica; }
  if (pratica) {
    if (!$('mesa-resumo').textContent.startsWith('Prática')) $('mesa-resumo').textContent = 'Prática: não fica guardada. ' + $('mesa-resumo').textContent;
    return;
  }
  if (aoAtualizarMesaAnima) aoAtualizarMesaAnima(l);
};

// ---------------------------------------------------------------- Quiz das cartas
function numeroDaCarta(b, c) {
  if (!b || !c) return null;
  if (b.embutido) {
    if (b.id === 'lenormand') return parseInt(c.id.slice(1), 10);
    if (b.id === 'rws' && /^m\d\d$/.test(c.id)) return parseInt(c.id.slice(1), 10);
    return null;
  }
  const m = String(c.nome).match(/^\s*(\d{1,3})\b/);
  if (m) return Number(m[1]);
  const n = semAcento(c.nome);
  const listas = b.cartas.length <= 40 ? [[CIGANO_36, 1], [ARCANOS_MAIORES, 0]] : [[ARCANOS_MAIORES, 0], [CIGANO_36, 1]];
  for (const [lista, base] of listas) { const i = lista.findIndex((x) => semAcento(x) === n); if (i >= 0) return i + base; }
  return null;
}
const cartasComNumero = (b) => (b ? b.cartas.filter((c) => !ehVerso(c) && numeroDaCarta(b, c) != null) : []);
const cartasComFoto = (b) => (b ? b.cartas.filter((c) => !ehVerso(c) && temFoto(b, c)) : []);
const TIPOS_QUIZ = {
  'numero-nome': { nome: 'Pelo número: o app diz um número e você escolhe a carta', pede: 'numero' },
  'nome-numero': { nome: 'Pelo nome: o app diz uma carta e você escolhe o número dela', pede: 'numero' },
  imagem: { nome: 'Pela imagem: o app mostra a carta e você escolhe o nome (para quem enxerga)', pede: 'foto' },
  misto: { nome: 'Misturado: um pouco de cada', pede: '' }
};
function tiposPossiveis(b) {
  const num = cartasComNumero(b).length >= 4, foto = cartasComFoto(b).length >= 4;
  return Object.keys(TIPOS_QUIZ).filter((k) => {
    const p = TIPOS_QUIZ[k].pede;
    if (k === 'misto') return (num ? 1 : 0) + (foto ? 1 : 0) >= 1 && (num || foto);
    return p === 'numero' ? num : foto;
  });
}
function montarTiposDeQuiz() {
  const b = acharBaralho($('e-baralho').value), sel = $('e-quiz-tipo');
  const ks = tiposPossiveis(b);
  sel.innerHTML = '';
  ks.forEach((k) => { const o = document.createElement('option'); o.value = k; o.textContent = TIPOS_QUIZ[k].nome; sel.appendChild(o); });
  sel.value = ks.includes(CFG.quizTipo) ? CFG.quizTipo : ks[0] || '';
}
function explicaQuiz(b) {
  if (!b) return '';
  if (!tiposPossiveis(b).length) return 'Este baralho não dá para o quiz: as cartas não têm número conhecido e há menos de 4 fotos.';
  const n = cartasComNumero(b).length;
  return 'Cada pergunta tem 4 respostas; o app diz se acertou e conta os pontos.' + (n ? ' ' + n + ' cartas deste baralho têm número' + (b.id === 'rws' ? ' (os arcanos maiores, de 0 a 21)' : '') + '.' : '');
}

const QUIZ = { b: null, tipo: '', total: 0, feitas: 0, acertos: 0, atual: null, respondida: false, usadas: new Set() };
function embaralhado(lista) {
  const l = lista.slice();
  for (let i = l.length - 1; i > 0; i--) { const j = aleatorio(i + 1); [l[i], l[j]] = [l[j], l[i]]; }
  return l;
}
function comecarQuiz(b) {
  const ks = tiposPossiveis(b);
  if (!ks.length) { falar(explicaQuiz(b), true); return; }
  QUIZ.b = b; QUIZ.tipo = ks.includes($('e-quiz-tipo').value) ? $('e-quiz-tipo').value : ks[0];
  QUIZ.total = Number($('e-quiz-qtd').value) || 0; QUIZ.feitas = 0; QUIZ.acertos = 0; QUIZ.usadas = new Set();
  ir('quiz');
}
PREPARAR.quiz = () => {
  $('qz-titulo').textContent = 'Quiz das cartas: ' + QUIZ.b.nome;
  $('qz-de-novo').hidden = true;
  novaPergunta();
};
function novaPergunta() {
  const b = QUIZ.b;
  let tipo = QUIZ.tipo;
  if (tipo === 'misto') tipo = embaralhado(tiposPossiveis(b).filter((k) => k !== 'misto'))[0];
  const base = tipo === 'imagem' ? cartasComFoto(b) : cartasComNumero(b);
  // não repete carta até passar por todas
  let livres = base.filter((c) => !QUIZ.usadas.has(c.id));
  if (!livres.length) { QUIZ.usadas.clear(); livres = base; }
  const certa = livres[aleatorio(livres.length)];
  QUIZ.usadas.add(certa.id);
  const outras = embaralhado(base.filter((c) => c.id !== certa.id && (tipo !== 'nome-numero' || numeroDaCarta(b, c) !== numeroDaCarta(b, certa)))).slice(0, 3);
  const opcoes = embaralhado([certa].concat(outras));
  let pergunta;
  if (tipo === 'numero-nome') pergunta = 'Qual é a carta número ' + numeroDaCarta(b, certa) + '?';
  else if (tipo === 'nome-numero') pergunta = 'Qual é o número de ' + certa.nome + '?';
  else pergunta = 'Que carta é esta?';
  QUIZ.atual = { tipo, certa, opcoes, pergunta };
  QUIZ.respondida = false;
  const img = $('qz-imagem');
  img.hidden = tipo !== 'imagem';
  if (tipo === 'imagem') img.src = urlCarta(b, certa);
  $('qz-pergunta').textContent = (QUIZ.total ? 'Pergunta ' + (QUIZ.feitas + 1) + ' de ' + QUIZ.total + '. ' : '') + pergunta +
    (tipo === 'imagem' ? ' (A imagem da carta está na tela, para quem enxerga.)' : '');
  const caixa = $('qz-opcoes');
  caixa.innerHTML = '';
  opcoes.forEach((c, i) => {
    const bt = document.createElement('button');
    bt.textContent = (i + 1) + '. ' + (tipo === 'nome-numero' ? 'Número ' + numeroDaCarta(b, c) : c.nome);
    bt.onclick = () => responder(c, bt);
    caixa.appendChild(bt);
  });
  $('qz-resultado').textContent = '';
  $('qz-proxima').hidden = true;
  placarQuiz();
  setTimeout(() => $('qz-pergunta').focus(), 80);
}
function placarQuiz() {
  $('qz-placar').textContent = 'Acertos: ' + QUIZ.acertos + ' de ' + QUIZ.feitas + '.';
}
function somQuiz(certo) {
  if (!CFG.som) return;
  if (certo) { bipe(784, 0.09, 0, 0.3); setTimeout(() => bipe(1175, 0.14, 0, 0.3), 110); }
  else { bipe(330, 0.12, 0, 0.3); setTimeout(() => bipe(247, 0.2, 0, 0.3), 140); }
}
function responder(c, bt) {
  if (QUIZ.respondida) return;
  QUIZ.respondida = true;
  const { certa, tipo } = QUIZ.atual, b = QUIZ.b;
  const certo = c.id === certa.id || (tipo === 'nome-numero' && numeroDaCarta(b, c) === numeroDaCarta(b, certa));
  QUIZ.feitas++;
  if (certo) QUIZ.acertos++;
  const botoes = Array.from($('qz-opcoes').children);
  botoes.forEach((x, i) => { if (QUIZ.atual.opcoes[i].id === certa.id) x.classList.add('certa'); });
  if (!certo) bt.classList.add('errada');
  somQuiz(certo);
  if (CFG.vibrar && !certo) A.vibrar(120);
  const resposta = tipo === 'nome-numero' ? certa.nome + ' é a número ' + numeroDaCarta(b, certa) : tipo === 'numero-nome' ? 'a número ' + numeroDaCarta(b, certa) + ' é ' + certa.nome : 'é ' + certa.nome;
  const msg = (certo ? 'Certo! ' : 'Não. ') + resposta.charAt(0).toUpperCase() + resposta.slice(1) + '.';
  $('qz-resultado').textContent = msg;
  placarQuiz();
  const acabou = QUIZ.total && QUIZ.feitas >= QUIZ.total;
  if (acabou) {
    const nota = 'Fim do quiz: ' + QUIZ.acertos + (QUIZ.acertos === 1 ? ' acerto' : ' acertos') + ' em ' + QUIZ.total + ' perguntas.' + (QUIZ.acertos === QUIZ.total ? ' Perfeito!' : '');
    $('qz-resultado').textContent = msg + ' ' + nota;
    $('qz-de-novo').hidden = false;
    falar(msg + ' ' + nota, true);
    setTimeout(() => $('qz-de-novo').focus(), 200);
  } else {
    $('qz-proxima').hidden = false;
    falar(msg, true);
    setTimeout(() => $('qz-proxima').focus(), 200);
  }
}
$('qz-proxima').onclick = novaPergunta;
$('qz-ouvir').onclick = () => falar(QUIZ.atual ? QUIZ.atual.pergunta + ' As respostas: ' + Array.from($('qz-opcoes').children).map((x) => x.textContent).join('; ') + '.' : '', true);
$('qz-de-novo').onclick = () => { QUIZ.feitas = 0; QUIZ.acertos = 0; QUIZ.usadas.clear(); $('qz-de-novo').hidden = true; novaPergunta(); };

// ---------------------------------------------------------------- Adicionar um baralho (3 jeitos)
const prepararNovoBaralhoOriginal = PREPARAR['novo-baralho'];
PREPARAR['novo-baralho'] = () => {
  if (novoBaralhoNaChave) { novoBaralhoNaChave = false; atualizarNovoBaralho(); return; }
  prepararNovoBaralhoOriginal();
  const jeito = CFG.jeitoBaralho || 'ia';
  document.querySelectorAll('input[name=nb-jeito]').forEach((r) => { r.checked = r.value === jeito; });
  atualizarNovoBaralho();
};
const jeitoEscolhido = () => (document.querySelector('input[name=nb-jeito]:checked') || {}).value || 'ia';
function atualizarNovoBaralho() {
  const j = jeitoEscolhido();
  $('nb-modelo-caixa').hidden = j === 'vazio';
  $('nb-vazio').hidden = j === 'vazio' || $('nb-modelo').value !== 'vazio';
  $('nb-sem-chave').hidden = !(j === 'ia' && !CFG.chave);
  if (j === 'pdf') { $('nb-explica').textContent = 'Escolha o modelo das cartas na mesma ordem do PDF, para elas já virem com os nomes. Depois de criar, escolha o arquivo PDF: o app acha as cartas de cada página e põe as imagens no baralho. Sem modelo certo, use Outro e diga quantas cartas são; os nomes você muda depois.'; return; }
  $('nb-explica').textContent = {
    ia: 'Depois de criar, a câmera abre sozinha: ponha uma carta sobre um pano escuro e liso, segure o celular por cima e siga os bipes. A foto sai sozinha e a IA diz o nome; você confirma.',
    visivel: 'Depois de criar, abre a montagem do baralho: Tirar foto abre a câmera do celular; a foto volta para editar (recortar, girar, embelezar), inserir o nome e tocar em Próxima carta, até Baralho concluído.',
    vazio: 'O baralho nasce sem cartas. Na tela dele, adicione cada carta como preferir: com a câmera na tela, sem ajuda visual com a IA, com foto da galeria ou só com o nome.'
  }[j];
}
document.querySelectorAll('input[name=nb-jeito]').forEach((r) => { r.onchange = () => { CFG.jeitoBaralho = jeitoEscolhido(); salvarCfg(); atualizarNovoBaralho(); }; });
$('nb-modelo').onchange = () => {
  atualizarNovoBaralho();
};
// a chave da IA mora só em Ajustes, IA (1.29); ao voltar, o formulário continua como estava
let novoBaralhoNaChave = false;
$('nb-chave').onclick = () => { novoBaralhoNaChave = true; ir('aj-ia'); };
$('nb-criar').onclick = () => {
  const nome = $('nb-nome').value.trim();
  if (!nome) { falar('Escreva o nome do baralho.', true); $('nb-nome').focus(); return; }
  const j = jeitoEscolhido();
  let nomes = [];
  if (j !== 'vazio') {
    const m = MODELOS[$('nb-modelo').value];
    const qtd = Math.max(1, Math.min(200, Math.round(Number($('nb-qtd').value) || 1)));
    nomes = m.nomes ? m.nomes() : Array.from({ length: qtd }, (_, i) => 'Carta ' + (i + 1));
  }
  const b = { id: 'b' + Date.now().toString(36), nome, criado: Date.now(), prox: nomes.length + 1, cartas: nomes.map((n, i) => ({ id: 'k' + (i + 1), nome: n })), fotos: {}, tiragem: '' };
  if (!salvarBaralho(b)) return;
  carregarBaralhos();
  baralhoAberto = b.id;
  ir('baralho', true); // sem passar de novo pelo formulário ao voltar
  const qtos = nomes.length ? ' com ' + nomes.length + ' cartas, ainda sem fotos' : ', ainda sem cartas';
  if (j === 'pdf') {
    falar('Baralho ' + nome + ' criado' + qtos + '. Agora escolha o arquivo PDF.', true);
    setTimeout(() => abrirPdfBaralho(true), 600);
    return;
  }
  if (j === 'vazio') {
    falar('Baralho ' + nome + ' criado' + qtos + '. Para adicionar cartas, use os botões de fotografar ou adicionar carta, aqui na tela do baralho.', true);
    return;
  }
  if (j === 'visivel') {
    falar('Baralho ' + nome + ' criado' + qtos + '. Abrindo a montagem do baralho.', true);
    setTimeout(() => { MONTAGEM.comecar(); }, 600);
    return;
  }
  SOLO.modo = 'sozinha';
  falar('Baralho ' + nome + ' criado' + qtos + '.', true);
  setTimeout(() => ir('sozinha'), 600);
};

// adicionar uma carta com foto da galeria
$('bd-add-galeria').onclick = async () => {
  const b = acharBaralho(baralhoAberto);
  const nome = await perguntar('Nome da carta nova', { campo: true, rotulo: 'Nome', valor: 'Carta ' + (b.cartas.length + 1), sim: 'Escolher a foto' });
  if (!nome) return;
  b.prox = Math.max(b.prox || 1, b.cartas.length + 1);
  let id;
  do { id = 'k' + b.prox++; } while (b.cartas.some((c) => c.id === id));
  b.cartas.push({ id, nome });
  if (!salvarBaralho(b)) return;
  falar('Escolha a foto de ' + nome + ' na galeria.');
  A.escolherFotos(b.id, JSON.stringify([id]));
};

// ---------------------------------------------------------------- Câmera na tela
const INSTRUCAO_SOZINHA = 'Ponha uma carta em pé sobre um pano ou mesa lisa de cor bem diferente da borda da carta (carta com borda ou faixa preta: use um pano claro), com o alto da carta para longe de você. Segure o celular em pé, deitado por cima da carta, com a tela para cima, a uns 30 centímetros. Siga os bipes e as falas: o bipe vem do lado para onde mover o celular. Quando a carta estiver toda no quadro, segure parado: o app tira a foto sozinho.';
const INSTRUCAO_VISIVEL = 'A imagem da câmera está no alto da tela. Enquadre a carta dentro da moldura e toque em Fotografar. Tocar na imagem foca naquele ponto. A moldura fica verde quando o app acha a carta inteira.';
$('bd-sozinha').onclick = () => { SOLO.modo = 'sozinha'; ir('sozinha'); };
$('bd-visivel').onclick = () => { SOLO.modo = 'visivel'; ir('sozinha'); };

const prepararSozinhaOriginal = PREPARAR.sozinha;
PREPARAR.sozinha = () => {
  const vis = SOLO.modo === 'visivel';
  document.documentElement.classList.toggle('camera-na-tela', vis);
  document.body.classList.toggle('camera-na-tela', vis);
  $('so-visor').hidden = !vis;
  $('so-titulo').textContent = vis ? 'Fotografar com a câmera na tela' : 'Fotografar sem ajuda visual';
  $('so-instrucao').textContent = vis ? INSTRUCAO_VISIVEL : INSTRUCAO_SOZINHA;
  $('so-tirar').textContent = vis ? 'Fotografar' : 'Tirar a foto agora';
  $('so-dicas-caixa').hidden = !vis;
  $('so-dicas').checked = !!CFG.dicasCamera;
  $('so-ia-caixa').hidden = !CFG.chave;
  $('so-ia').checked = !!CFG.chave && (vis ? CFG.iaNaCamera !== false : true);
  const b = acharBaralho(baralhoAberto);
  $('so-visor').style.setProperty('--prop', String(b && b.proporcao ? b.proporcao : 0.6));
  prepararSozinhaOriginal();
  if (vis) setTimeout(mandarVisor, 60);
};
$('so-dicas').onchange = () => { CFG.dicasCamera = $('so-dicas').checked; salvarCfg(); };
$('so-ia').onchange = () => { if (SOLO.modo === 'visivel') { CFG.iaNaCamera = $('so-ia').checked; salvarCfg(); } };
/** Diz ao Android onde está o visor, para a imagem da câmera aparecer bem ali. */
function mandarVisor() {
  if (telaAtual !== 'sozinha' || SOLO.modo !== 'visivel' || !A.soloVisor) return;
  const v = $('so-visor');
  if (v.hidden) { A.soloVisor(0, 0); return; }
  const r = v.getBoundingClientRect(), H = window.innerHeight || 1;
  A.soloVisor(r.top / H, r.height / H);
}
window.addEventListener('scroll', mandarVisor, { passive: true });
window.addEventListener('resize', mandarVisor);
$('so-visor').addEventListener('pointerdown', (e) => {
  const r = $('so-visor').getBoundingClientRect();
  if (A.soloFoco) A.soloFoco((e.clientX - r.left) / r.width, (e.clientY - r.top) / r.height);
});
const soloProntaOriginal = window.soloPronta;
window.soloPronta = (erro) => {
  if (SOLO.modo !== 'visivel' || erro) { soloProntaOriginal(erro); return; }
  mandarVisor();
  falar('Câmera na tela pronta. Enquadre a carta na moldura e toque em Fotografar.');
};
// na hora de confirmar a carta, a câmera some; volta junto com o visor
const soloFotoOriginal = window.soloFoto;
window.soloFoto = (json) => {
  if (SOLO.modo === 'visivel') { $('so-visor').hidden = true; mandarVisor(); }
  soloFotoOriginal(json);
};
const voltarACameraOriginal = voltarACamera;
voltarACamera = function () {
  voltarACameraOriginal();
  if (SOLO.modo === 'visivel') { $('so-visor').hidden = false; setTimeout(mandarVisor, 60); }
};

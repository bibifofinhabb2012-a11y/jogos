'use strict';
// ---------- fotos ----------
let fotos = [];
try { fotos = JSON.parse(localStorage.getItem('cena.fotos') || '[]'); } catch (e) { fotos = []; }
function salvarFotos() { try { localStorage.setItem('cena.fotos', JSON.stringify(fotos)); } catch (e) { anunciar('Não consegui guardar a lista de fotos.'); } }
let fotosDaVez = 0, fotoAberta = null, fotoPara = 'ia', fotoTirando = false;
if (CFG.depoisFoto === undefined) CFG.depoisFoto = (A && A.leitorDeTela && A.leitorDeTela()) ? 'descrever' : 'avisar';
function desenharModo() {
  const foto = modoCamera === 'foto', wc = modoCamera === 'webcam';
  $('gr-webcam').hidden = !wc;
  for (const id of ['b-gravar', 'b-tempo-gravado', 'b-modo']) $(id).hidden = wc;
  if (wc) { $('b-pausar').hidden = true; $('r-gr-depois-foto').hidden = $('gr-depois-foto').hidden = $('b-ultima-foto').hidden = true; }
  $('t-gravar').textContent = wc ? 'Webcam do computador' : foto ? 'Fotos' : 'Gravar';
  $('b-modo').textContent = foto ? 'Mudar para vídeo' : 'Mudar para fotos';
  if (!gravando && !contagem) $('b-gravar').textContent = textoBotaoGravar();
  $('b-tempo-gravado').hidden = foto;
  $('gr-depois-foto').hidden = $('r-gr-depois-foto').hidden = !foto;
  $('gr-depois-foto').value = CFG.depoisFoto;
  $('b-ultima-foto').hidden = !foto || !fotos.length;
}
$('gr-depois-foto').onchange = () => { CFG.depoisFoto = $('gr-depois-foto').value; salvar(); };
function tirarFoto() {
  if (!cameraAberta) { anunciar('A câmera ainda não está pronta.'); return; }
  if (fotoTirando) return;
  fotoTirando = true;
  A.tirarFoto();
  // clarão na tela, como nas câmeras
  const f = $('luz-tela'); if (palcoAgora && f.hidden) { f.hidden = false; f.style.opacity = '0.8'; setTimeout(() => { f.hidden = true; f.style.opacity = ''; }, 120); }
}
window.fotoTirada = json => {
  fotoTirando = false;
  let o; try { o = JSON.parse(json); } catch (e) { o = { erro: 'resposta estranha da câmera' }; }
  if (o.erro || !o.caminho) { anunciar(o.erro || 'A foto falhou.'); return; }
  if (A) A.vibrar('0,40');
  const g = ultimoGuia && Date.now() - ultimoGuia.em < 1500 ? guiaTexto(ultimoGuia).texto : '';
  const f = { id: novoId(), caminho: o.caminho, galeria: o.galeria || '', nome: o.nome, largura: o.largura, altura: o.altura, quando: Date.now(), origem: 'camera', desc: '', edicao: o.edicao || {} };
  fotos.unshift(f); salvarFotos(); fotosDaVez++;
  $('b-ultima-foto').hidden = false;
  const t = 'Foto ' + fotos.length + ' tirada' + (o.edicao ? ' com o estilo ' + textoDe('aj-estilo').split(':')[0].toLowerCase() : '') + (o.galeria ? ', na galeria' : '') + '.' + (o.avisoGaleria ? ' Aviso: ' + o.avisoGaleria + '.' : '') + (o.avisoEstilo ? ' Aviso: ' + o.avisoEstilo + '.' : '');
  $('gr-situacao').textContent = t + (g ? ' ' + g : '');
  anunciar(t);
  if (CFG.depoisFoto === 'descrever') descreverFoto(f, false);
};
function descreverFoto(f, comEdicao) {
  if (!A) return;
  const id = 'd' + (++pedidoDescricao), modo = CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido';
  esperando[id] = { tipo: 'foto', foto: f.id, modo, comEdicao };
  A.descreverFoto(id, f.caminho, comEdicao && temEdicao(f) ? JSON.stringify(f.edicao) : '', modo, CFG.chave, CFG.modelo);
}
function fotoDescrita(e, texto) {
  const f = fotos.find(x => x.id === e.foto);
  if (f && !e.comEdicao) { f.desc = texto; salvarFotos(); }
  if (f && fotoAberta === f && telaAtual === 'foto') { $('ft-desc').hidden = false; $('ft-desc').textContent = texto; $('ft-previa').alt = texto; }
  anunciar(texto);
}
const dataCurta = ms => { const d = new Date(ms); return d.getDate() + '/' + (d.getMonth() + 1) + ' às ' + d.getHours() + 'h' + String(d.getMinutes()).padStart(2, '0'); };
function abrirFotos(foco) {
  const l = $('lista-fotos'); l.textContent = '';
  fotos.forEach((f, i) => {
    const b = document.createElement('button');
    b.id = 'foto-' + f.id;
    b.textContent = 'Foto ' + (fotos.length - i) + ', ' + (f.origem === 'galeria' ? 'da galeria, ' : '') + dataCurta(f.quando) + (temEdicao(f) ? ', editada' : '') + '.' + (f.desc ? ' ' + f.desc.replace(/\s+/g, ' ').slice(0, 140) : '');
    b.onclick = () => { if (escolhendoPara === 'montagem') fotoNaMontagem(f); else if (escolhendoPara) fotoNoProjeto(escolhendoPara, f); else abrirFoto(f); };
    l.appendChild(b);
  });
  $('sem-fotos').hidden = fotos.length > 0;
  $('t-fotos').textContent = escolhendoPara === 'montagem' ? 'Escolha a foto para a montagem' : escolhendoPara ? 'Escolha a foto para o vídeo' : 'Minhas fotos';
  for (const id of ['b-fotos-tirar', 'b-fotos-galeria']) $(id).hidden = !!escolhendoPara;
  mostrar('fotos', foco);
}
function temEdicao(f) {
  const e = f.edicao || {};
  return (e.corte && e.corte !== 'original') || (e.zoom && +e.zoom !== 100) || (e.girar % 360) || e.espelhar || (e.filtro && e.filtro !== 'nenhum') || (e.camera && e.camera !== 'nenhum') || e.dataFoto !== undefined || +e.brilho || +e.contraste || +e.nitidez || (e.textos && e.textos.length);
}
const NOMES_CORTE = { quadrado: 'quadrada', retrato: 'em retrato 4 por 5', vertical: 'vertical 9 por 16', horizontal: 'horizontal 16 por 9' };
function resumoFoto(f) {
  const e = f.edicao || {}, p = [];
  if (e.corte && e.corte !== 'original') p.push(NOMES_CORTE[e.corte]);
  if (+e.zoom > 100) p.push('aproximada');
  if (e.girar % 360) p.push('girada ' + (e.girar % 360) + ' graus');
  if (e.espelhar) p.push('espelhada');
  if (e.filtro && e.filtro !== 'nenhum') p.push('filtro ' + textoDe('ft-filtro').split(':')[0].toLowerCase());
  if (e.camera && e.camera !== 'nenhum') p.push('estilo ' + textoDe('ft-camera').split(':')[0].toLowerCase());
  if (e.dataFoto !== undefined) p.push(e.dataFoto ? 'com a data' : 'sem a data');
  if (+e.brilho) p.push('brilho ' + (e.brilho > 0 ? 'mais ' : 'menos ') + Math.abs(e.brilho));
  if (+e.contraste) p.push('contraste ' + (e.contraste > 0 ? 'mais ' : 'menos ') + Math.abs(e.contraste));
  if (+e.nitidez) p.push('mais nítida');
  if (e.textos && e.textos.length) p.push(e.textos.length === 1 ? '1 texto' : e.textos.length + ' textos');
  return p.join(', ');
}
function abrirFoto(f, foco) {
  fotoAberta = f;
  f.edicao = f.edicao || {};
  desenharFoto();
  $('ft-desc').hidden = !f.desc; $('ft-desc').textContent = f.desc || '';
  $('ft-previa').alt = f.desc || 'Prévia da foto';
  pedirPrevia(0);
  mostrar('foto', foco);
}
function desenharFoto() {
  const f = fotoAberta, e = f.edicao;
  $('t-foto').textContent = 'Foto de ' + dataCurta(f.quando);
  const r = resumoFoto(f);
  $('ft-resumo').textContent = (f.largura ? f.largura + ' por ' + f.altura + ' pontos. ' : '') + (r ? 'Edição: ' + r + '.' : 'Sem edição.') + (f.salvas ? ' Cópias editadas guardadas: ' + f.salvas + '.' : '');
  $('ft-corte').value = e.corte || 'original'; $('ft-zoom').value = String(e.zoom || 100);
  $('ft-filtro').value = e.filtro || 'nenhum'; $('ft-brilho').value = String(e.brilho || 0);
  $('ft-camera').value = e.camera || 'nenhum'; $('ft-data').value = e.dataFoto === undefined ? 'estilo' : e.dataFoto ? 'sim' : 'nao';
  $('ft-contraste').value = String(e.contraste || 0); $('ft-nitidez').value = String(e.nitidez || 0);
  const l = $('ft-textos'); l.textContent = '';
  (e.textos || []).forEach((t, k) => {
    const b = document.createElement('button');
    b.textContent = 'Texto "' + t.texto + '", ' + ({ base: 'embaixo', centro: 'no meio', topo: 'em cima' })[t.posicao] + '. Tocar para mudar de lugar.';
    b.onclick = () => { t.posicao = { base: 'centro', centro: 'topo', topo: 'base' }[t.posicao]; mudouFoto('Texto ' + ({ base: 'embaixo', centro: 'no meio', topo: 'em cima' })[t.posicao] + '.'); };
    const x = document.createElement('button');
    x.textContent = 'Apagar o texto "' + t.texto + '"'; x.className = 'vermelho';
    x.onclick = () => { e.textos.splice(k, 1); mudouFoto('Texto apagado.', 'b-ft-texto'); };
    l.appendChild(b); l.appendChild(x);
  });
}
let esperaPrevia = null, pedidoPrevia = 0;
function pedirPrevia(ms) {
  clearTimeout(esperaPrevia);
  if (!A || CFG.imagem !== 'sim') return;
  esperaPrevia = setTimeout(() => { const f = fotoAberta; if (f) A.fotoPrevia('p' + (++pedidoPrevia), f.caminho, JSON.stringify(f.edicao)); }, ms);
}
window.fotoPrevia = (id, url, w, h, erro) => {
  if (id.startsWith('c')) { if (id === 'c' + pedidoPrevia && url) $('cl-foto').src = url; return; }
  if (id !== 'p' + pedidoPrevia) return;
  if (erro) { anunciar('Não consegui mostrar a foto: ' + erro); return; }
  $('ft-previa').src = url;
};
function mudouFoto(frase, foco) {
  salvarFotos(); desenharFoto(); pedirPrevia(250);
  if (frase) anunciar(frase);
  if (foco) $(foco).focus();
}
opcoesMaisMenos($('ft-brilho')); opcoesMaisMenos($('ft-contraste'));
for (const [id, campo] of [['ft-corte', 'corte'], ['ft-zoom', 'zoom'], ['ft-filtro', 'filtro'], ['ft-brilho', 'brilho'], ['ft-contraste', 'contraste'], ['ft-nitidez', 'nitidez']]) $(id).onchange = () => {
  const v = $(id).value;
  fotoAberta.edicao[campo] = isNaN(+v) ? v : +v;
  mudouFoto(textoDe(id).split(':')[0] + '.');
};
$('ft-camera').onchange = () => { const v = $('ft-camera').value; if (v === 'nenhum') delete fotoAberta.edicao.camera; else fotoAberta.edicao.camera = v; mudouFoto('Estilo: ' + textoDe('ft-camera').split(':')[0].toLowerCase() + '.'); };
$('ft-data').onchange = () => { const v = $('ft-data').value; if (v === 'estilo') delete fotoAberta.edicao.dataFoto; else fotoAberta.edicao.dataFoto = v === 'sim'; mudouFoto(textoDe('ft-data') + '.' + (v === 'sim' && !fotoAberta.edicao.camera ? ' A data só aparece com um estilo escolhido.' : '')); };
$('b-ft-girar').onclick = () => { const e = fotoAberta.edicao; e.girar = ((e.girar || 0) + 90) % 360; mudouFoto(e.girar ? 'Girada ' + e.girar + ' graus para a direita.' : 'De volta à posição original.'); };
$('b-ft-espelhar').onclick = () => { const e = fotoAberta.edicao; e.espelhar = !e.espelhar; mudouFoto(e.espelhar ? 'Espelhada.' : 'Sem espelhar.'); };
$('b-ft-texto').onclick = async () => {
  const t = await perguntar('Texto que vai aparecer na foto', '');
  if (!t || !t.trim()) return;
  const e = fotoAberta.edicao; e.textos = e.textos || [];
  e.textos.push({ texto: t.trim().slice(0, 200), posicao: 'base', tamanho: 'medio' });
  mudouFoto('Texto colocado embaixo. Toque nele na lista para mudar de lugar.', 'b-ft-texto');
};
$('b-ft-limpar').onclick = () => { fotoAberta.edicao = {}; mudouFoto('Edições tiradas. A foto voltou ao original.'); };
$('b-ft-descrever').onclick = () => { anunciar(CFG.descricao === 'ia' && CFG.chave ? 'Descrevendo com IA…' : 'Olhando…'); descreverFoto(fotoAberta, true); };
let salvandoFoto = null;
$('b-ft-salvar').onclick = () => {
  if (!A || salvandoFoto) return;
  const f = fotoAberta;
  if (!temEdicao(f)) { anunciar('A foto não tem edição: a original já está na galeria.' + (f.origem === 'galeria' ? '' : '')); return; }
  salvandoFoto = 's' + Date.now();
  anunciar('Guardando a cópia editada…');
  A.salvarFoto(salvandoFoto, f.caminho, JSON.stringify(f.edicao), (f.nome || 'foto').replace(/\.jpe?g$/i, '') + '-editada-' + Date.now().toString(36) + '.jpg');
};
window.fotoSalva = (id, uri, erro) => {
  if (id !== salvandoFoto) return;
  salvandoFoto = null;
  if (erro) { anunciar('Não consegui guardar: ' + erro); return; }
  const f = fotoAberta;
  if (f) { f.salvas = (f.salvas || 0) + 1; f.ultimaEditada = uri; f.edicaoSalva = JSON.stringify(f.edicao); salvarFotos(); desenharFoto(); }
  anunciar('Cópia editada guardada na galeria, pasta Imagens, Linear Video.');
};
$('b-ft-mandar').onclick = () => {
  const f = fotoAberta;
  if (!A) return;
  if (temEdicao(f) && f.edicaoSalva === JSON.stringify(f.edicao) && f.ultimaEditada) { A.compartilharFoto(f.ultimaEditada); return; }
  if (temEdicao(f)) { anunciar('A edição ainda não foi guardada. Vou mandar a original; para mandar a editada, guarde a cópia antes.'); }
  const u = f.galeria || (f.origem === 'galeria' ? f.caminho : '');
  if (!u) { anunciar('Esta foto não tem cópia na galeria para mandar.'); return; }
  A.compartilharFoto(u);
};
$('b-ft-apagar').onclick = async () => {
  const r = await perguntar('Tirar esta foto da lista do app? A cópia na galeria continua lá. Escreva sim para confirmar.', '');
  if (!r || !/^s/i.test(r.trim())) { anunciar('Mantida.'); return; }
  const f = fotoAberta;
  if (A && f.origem === 'camera') A.apagarGravacao(f.caminho);
  fotos = fotos.filter(x => x !== f); salvarFotos(); fotoAberta = null;
  anunciar('Tirada da lista.'); abrirFotos();
};
$('b-voltar-foto').onclick = () => { const f = fotoAberta; abrirFotos(f && fotos.includes(f) ? 'foto-' + f.id : null); };
$('b-voltar-fotos').onclick = () => {
  if (escolhendoPara === 'montagem') { escolhendoPara = null; desenharMontagem(); mostrar('montagem', 'b-mt-fotos-app'); return; }
  if (escolhendoPara) { const p = escolhendoPara; escolhendoPara = null; abrirProjeto(p, 'b-pr-foto'); return; }
  desenharInicio(); mostrar('inicio', 'b-fotos-lista');
};
$('b-fotos-novo').onclick = () => { fotosDaVez = 0; abrirGravacao(null, 'foto'); };
$('b-fotos-tirar').onclick = () => { fotosDaVez = 0; abrirGravacao(null, 'foto'); };
$('b-fotos-lista').onclick = () => abrirFotos();
$('b-ultima-foto').onclick = () => { if (!fotos.length) return; if (gravando) return; luzTela(false); fecharCamera(); abrirFoto(fotos[0]); };
$('b-fotos-galeria').onclick = () => { fotoPara = 'editar'; if (A) A.escolherFoto(); };
function fotoDaGaleria(o) {
  if (!o || !o.imagem) { anunciar('Nenhuma foto escolhida.'); return; }
  const f = { id: novoId(), caminho: o.uri, galeria: o.uri, nome: o.nome || 'foto.jpg', largura: o.largura, altura: o.altura, quando: Date.now(), origem: 'galeria', desc: '', edicao: {} };
  fotos.unshift(f); salvarFotos();
  abrirFoto(f);
  descreverFoto(f, false);
}

// ---------- foto no meio do vídeo ----------
let escolhendoPara = null, fotoClipePedido = null;
function fotoNoProjeto(p, f) {
  if (!A || fotoClipePedido) return;
  escolhendoPara = null;
  fotoClipePedido = { id: 'fc' + Date.now(), projeto: p.id, desc: f.desc || '', nome: f.nome };
  anunciar('Preparando a foto' + (f.edicao && temEdicao(f) ? ', com a edição' : '') + '…');
  A.fotoParaClipe(fotoClipePedido.id, f.caminho, f.edicao ? JSON.stringify(f.edicao) : '');
}
window.fotoClipe = (id, json, erro) => {
  const pd = fotoClipePedido;
  if (!pd || pd.id !== id) return;
  fotoClipePedido = null;
  const p = projetos.find(x => x.id === pd.projeto);
  if (erro || !p) { anunciar('Não consegui colocar a foto: ' + (erro || 'o projeto sumiu.')); if (p) abrirProjeto(p, 'b-pr-foto'); return; }
  const o = JSON.parse(json);
  P = p; lembrar();
  const c = { id: novoId(), uri: o.caminho, nome: pd.nome || o.nome, ini: 0, fim: 3000, fonteDur: 3000, largura: o.largura, altura: o.altura, temAudio: false,
    imagem: true, movimento: 'aproximar', volume: 100, textos: [], origem: 'foto', quando: Date.now(), desc: pd.desc };
  p.clipes.push(c); salvar();
  abrirProjeto(p, 'clipe-' + c.id);
  anunciar('Foto colocada no fim do vídeo, como cena ' + p.clipes.length + ': 3 segundos, aproximando devagar. Abra a cena para mudar o tempo e o movimento, ou use Mover para antes.');
};
function previaFotoClipe() {
  const c = C();
  if (!A || !c.imagem || CFG.imagem !== 'sim') return;
  const ef = c.efeitos || {};
  A.fotoPrevia('c' + (++pedidoPrevia), c.uri, JSON.stringify({ filtro: ef.filtro, brilho: ef.brilho, contraste: ef.contraste, zoom: ef.zoom, textos: c.textos }));
}
$('cl-foto-dur').onchange = () => {
  const c = C(), v = +$('cl-foto-dur').value;
  lembrar(); c.fim = c.ini + v; c.fonteDur = c.fim; moverTextos(c, 0, v); salvar(); desenharClipe();
  anunciar('A foto fica ' + falarTempo(v) + '.');
};
$('cl-movimento').onchange = () => {
  const c = C(); lembrar(); c.movimento = $('cl-movimento').value; salvar(); desenharClipe();
  anunciar($('cl-movimento').selectedOptions[0].textContent + '.');
};
$('b-pr-foto').onclick = () => {
  if (!fotos.length) { anunciar('Ainda não há fotos no app. Use Colocar uma foto da galeria, ou tire fotos pelo início.'); return; }
  escolhendoPara = P; abrirFotos();
};
$('b-pr-foto-galeria').onclick = () => { fotoPara = 'projeto'; if (A) A.escolherFoto(); };

// ---------- clipe criado por IA (Gemini Omni Flash, pela chave da pessoa) ----------
const PRECO_IA = { '360p': 0.023, '720p': 0.07, '1080p': 0.104 }; // dólares por segundo, tabela do Google em dezembro de 2026
let iaFoto = null, iaPedindo = null, iaPedidoN = 0;
const dolar = v => 'US$ ' + v.toFixed(2).replace('.', ',');
function abrirIA(foco) {
  const sel = $('ia-comeco'); sel.textContent = '';
  const ops = [['nada', 'Só pelo texto']];
  P.clipes.forEach((c, i) => ops.push(['clipe:' + i, 'Continuando a partir do fim da cena ' + (i + 1) + (c.desc ? ': ' + c.desc.replace(/\s+/g, ' ').slice(0, 80) : '')]));
  ops.push(['foto', 'A partir de uma foto da galeria']);
  opcoes(sel, ops);
  sel.value = CFG.iaComeco && ops.some(o => o[0] === CFG.iaComeco) ? CFG.iaComeco : 'nada';
  $('ia-formato').value = CFG.iaFormato || '9:16'; $('ia-duracao').value = CFG.iaDuracao || '8'; $('ia-qualidade').value = CFG.iaQualidade || '720p';
  desenharIA();
  mostrar('ia', foco);
}
function desenharIA() {
  const q = $('ia-qualidade').value, d = +$('ia-duracao').value;
  const v = PRECO_IA[q] * d;
  $('ia-preco').textContent = 'Custo aproximado: ' + dolar(v) + ' por cena, cobrado pelo Google na sua conta.';
  $('b-ia-foto').hidden = $('ia-comeco').value !== 'foto';
  $('b-ia-foto').textContent = iaFoto ? 'Trocar a foto (agora: ' + (iaFoto.nome || 'foto') + ')' : 'Escolher a foto';
  if (!iaPedindo) $('b-ia-criar').textContent = 'Criar a cena, cerca de ' + dolar(v);
  $('b-ia-criar').hidden = !!iaPedindo; $('b-ia-cancelar').hidden = !iaPedindo;
}
for (const id of ['ia-formato', 'ia-duracao', 'ia-qualidade', 'ia-comeco']) $(id).onchange = () => {
  CFG.iaFormato = $('ia-formato').value; CFG.iaDuracao = $('ia-duracao').value; CFG.iaQualidade = $('ia-qualidade').value; CFG.iaComeco = $('ia-comeco').value;
  salvar(); desenharIA();
  if (id === 'ia-comeco' && CFG.iaComeco === 'foto' && !iaFoto && A) A.escolherFoto();
};
function fotoEscolhida(f) {
  if (!f || !f.imagem) { anunciar('Nenhuma foto escolhida.'); return; }
  iaFoto = f; desenharIA(); anunciar('Foto escolhida: ' + (f.nome || 'sem nome') + '.');
}
$('b-ia-foto').onclick = () => { fotoPara = 'ia'; if (A) A.escolherFoto(); };
$('b-ia-colar').onclick = () => { const t = A ? A.colar() : ''; if (t) { $('ia-pedido').value = t; anunciar('Colado: ' + t.slice(0, 200)); } else anunciar('A área de transferência está vazia.'); };
function situacaoIA(t, falar) { const s = $('ia-situacao'); s.hidden = false; s.textContent = t; if (falar !== false) anunciar(t); }
$('b-ia-criar').onclick = () => {
  if (!A) return;
  const pedido = $('ia-pedido').value.trim();
  if (!pedido) { anunciar('Escreva o que acontece no vídeo.'); $('ia-pedido').focus(); return; }
  if (!CFG.chave) { anunciar('Falta a chave do Gemini. Coloque em Configurações.'); return; }
  let comeco = { tipo: 'nada' }, depoisDe = P.clipes.length - 1;
  const cv = $('ia-comeco').value;
  if (cv.startsWith('clipe:')) { const i = +cv.slice(6), c = P.clipes[i]; comeco = { tipo: 'clipe', uri: c.uri, ms: c.fim }; depoisDe = i; }
  else if (cv === 'foto') { if (!iaFoto) { anunciar('Escolha a foto primeiro.'); if (A) A.escolherFoto(); return; } comeco = { tipo: 'foto', uri: iaFoto.uri }; }
  const id = 'ia' + (++iaPedidoN);
  iaPedindo = { id, projeto: P.id, pedido, depoisDe, inicio: Date.now() };
  desenharIA();
  situacaoIA('Pedindo ao Google. Pode levar alguns minutos; o app avisa quando chegar. Dá para usar o resto do app enquanto isso.');
  A.criarVideoIA(id, JSON.stringify({ pedido, proporcao: $('ia-formato').value, duracao: +$('ia-duracao').value, resolucao: $('ia-qualidade').value, modelo: CFG.modeloVideo || 'gemini-omni-1.2-flash', comeco }), CFG.chave);
};
$('b-ia-cancelar').onclick = () => {
  if (!iaPedindo) return;
  if (A) A.cancelarVideoIA();
  iaPedindo = null; desenharIA(); situacaoIA('Cancelado. Se o Google já tinha começado, ele pode cobrar o que fez.');
};
window.videoIAProgresso = (id, t) => { if (iaPedindo && iaPedindo.id === id) situacaoIA(t, telaAtual === 'ia'); };
window.videoIA = (id, json, erro) => {
  const pd = iaPedindo;
  if (!pd || pd.id !== id) return;
  iaPedindo = null;
  if (telaAtual === 'ia') desenharIA();
  if (erro) { situacaoIA('Não deu certo: ' + erro); if (telaAtual !== 'ia') anunciar('A cena com IA não deu certo: ' + erro); return; }
  const info = JSON.parse(json), p = projetos.find(x => x.id === pd.projeto);
  if (!p) { anunciar('A cena ficou pronta, mas o projeto foi apagado.'); return; }
  if (P === p) lembrar();
  const c = clipeDe(info, 'ia');
  c.prompt = pd.pedido;
  p.clipes.splice(Math.min(pd.depoisDe + 1, p.clipes.length), 0, c);
  salvar();
  const n = p.clipes.indexOf(c) + 1;
  const t = 'Cena com IA pronta: virou a cena ' + n + ' de ' + p.nome + ', com ' + falarTempo(duracaoClipe(c)) + '. Descrevendo o que apareceu…';
  situacaoIA(t);
  if (P === p && telaAtual === 'projeto') desenharProjeto();
  // descreve sozinho: é o único jeito de saber se a IA fez o que foi pedido
  const did = 'd' + (++pedidoDescricao), modo = CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido';
  esperando[did] = { tipo: 'clipe', clipe: c.id, modo };
  if (A) A.descreverClipe(did, c.uri, c.ini, c.fim, modo, CFG.chave, CFG.modelo);
};
$('b-ia-novo').onclick = () => { P = novoProjeto(); abrirIA(); };
$('b-pr-ia').onclick = () => abrirIA();
$('b-voltar-ia').onclick = () => {
  if (P && !P.clipes.length && !iaPedindo) { projetos = projetos.filter(x => x !== P); salvar(); desenharInicio(); mostrar('inicio', 'b-ia-novo'); return; }
  abrirProjeto(P, 'b-pr-ia');
};

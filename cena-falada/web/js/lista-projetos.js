// Lista de projetos com ações (4.1, protótipo): abrir, renomear, duplicar, apagar com desfazer.
// Três caminhos para as mesmas ações, sempre na mesma ordem: botão "Ações" no item, toque longo (ou tecla de menu) no
// projeto, e o próprio item abre o projeto. Na página (WebView) não existe o menu de ações do TalkBack; o toque duplo
// segurado chega como toque longo, que abre esta janela. Apagar não pede confirmação: some da lista e dá 45 segundos
// para restaurar (as gravações só são apagadas depois).
let ESPERA_RESTAURAR = 45000;   // "let" só para o teste encurtar
let lixeira = null;   // { p, pos, timer }

function resumoProjeto(p) {
  return p.nome + (p.exemplo ? ' (projeto de exemplo, mexa à vontade)' : '') + ': ' + (p.clipes.length === 1 ? '1 cena' : p.clipes.length + ' cenas') + ', ' + falarTempo(duracaoProjeto(p)) + '.';
}
function itemProjeto(p) {
  const d = document.createElement('div'); d.className = 'item-projeto';
  const b = document.createElement('button'); b.className = 'proj-abrir'; b.id = 'proj-' + p.id;
  b.textContent = resumoProjeto(p);
  b.onclick = () => abrirProjeto(p);
  b.oncontextmenu = ev => { ev.preventDefault(); abrirAcoesProjeto(p); };
  const a = document.createElement('button'); a.className = 'proj-acoes'; a.id = 'proj-acoes-' + p.id;
  a.textContent = 'Ações';
  a.setAttribute('aria-label', 'Ações do projeto ' + p.nome + ': abrir, renomear, duplicar ou apagar');
  a.onclick = () => abrirAcoesProjeto(p);
  d.append(b, a);
  return d;
}
function focarProjeto(p, ev) {
  const e = (p && $('proj-' + p.id)) || $('b-projeto-criar');
  if (e) setTimeout(() => e.focus(), ev || 80);
}
/** Janela de ações; a ordem é fixa: Abrir, Renomear, Duplicar, Apagar. */
function abrirAcoesProjeto(p) {
  janelaAcoes('Ações de ' + resumoProjeto(p), [
    ['Abrir o projeto', () => abrirProjeto(p)],
    ['Renomear', () => renomearProjeto(p)],
    ['Duplicar', () => duplicarProjeto(p)],
    ['Apagar (dá para desfazer por 45 segundos)', () => apagarProjeto(p), true]
  ].concat(p.exemplo ? [['Restaurar o exemplo: volta ao original, perde o que você mudou', () => restaurarExemplo(true)]] : []), () => focarProjeto(p));
}
async function renomearProjeto(p) {
  const n = await perguntar('Novo nome do projeto', p.nome);
  if (n === null || !n.trim()) { focarProjeto(p); return; }
  const novo = n.trim().slice(0, 80);
  if (novo === p.nome) { focarProjeto(p); anunciar('O nome continua o mesmo.'); return; }
  p.nome = novo; salvar();
  if (telaAtual === 'projeto') { desenharProjeto(); focarId('b-pr-acoes'); } else { desenharInicio(); focarProjeto(p); }
  anunciarDepois('Nome trocado para ' + novo + '.', 500);
}
function duplicarProjeto(p) {
  const c = JSON.parse(JSON.stringify(p));
  c.id = novoId(); c.criado = Date.now(); delete c.exemplo;
  c.nome = (p.nome + ' (cópia)').slice(0, 80);
  for (const x of c.clipes || []) x.id = novoId();
  projetos.splice(projetos.indexOf(p) + 1, 0, c);
  salvar(); desenharInicio();
  if (telaAtual === 'projeto') focarId('b-pr-acoes'); else focarProjeto(c);
  anunciarDepois('Projeto duplicado. A cópia se chama ' + c.nome + ' e está logo abaixo do original.', 500);
}
/** As gravações do projeto só saem do aparelho se nenhum outro projeto usa o mesmo arquivo. */
function apagarGravacoesDe(p) {
  if (!A || !A.apagarGravacao) return;
  for (const c of p.clipes) if (c.origem === 'gravado' && !projetos.some(o => o !== p && o.clipes.some(x => x.uri === c.uri))) A.apagarGravacao(c.uri);
}
function fecharLixeira() {
  if (!lixeira) return;
  clearTimeout(lixeira.timer);
  const l = lixeira; lixeira = null;
  if (!projetos.includes(l.p)) apagarGravacoesDe(l.p);
  $('b-restaurar-projeto').hidden = true;
}
function apagarProjeto(p) {
  fecharLixeira();   // um apagado antes ainda esperando vira definitivo
  const pos = projetos.indexOf(p);
  if (pos < 0) return;
  projetos.splice(pos, 1);
  if (p.exemplo) CFG.exemploOculto = true;   // apagou de propósito: não volta sozinho
  salvar();
  const r = $('b-restaurar-projeto');
  r.textContent = 'Desfazer: trazer de volta o projeto ' + p.nome;
  r.hidden = false;
  lixeira = { p, pos, timer: setTimeout(() => { fecharLixeira(); desenharInicio(); }, ESPERA_RESTAURAR) };
  desenharInicio();
  const vizinho = projetos[pos] || projetos[pos - 1] || null;
  focarProjeto(vizinho);
  anunciarDepois('Projeto ' + p.nome + ' apagado. Você tem 45 segundos para desfazer: o botão Desfazer apagar fica no começo da lista.', 500);
}
$('b-restaurar-projeto').onclick = () => {
  if (!lixeira) return;
  const { p, pos } = lixeira;
  clearTimeout(lixeira.timer); lixeira = null;
  projetos.splice(Math.min(pos, projetos.length), 0, p);
  if (p.exemplo) CFG.exemploOculto = false;
  salvar();
  $('b-restaurar-projeto').hidden = true;
  desenharInicio(); focarProjeto(p);
  anunciar('Projeto ' + p.nome + ' de volta.');
};

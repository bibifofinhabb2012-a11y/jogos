// Lista de projetos com ações (4.1, protótipo): abrir, renomear, duplicar, apagar com desfazer.
// Três caminhos para as mesmas ações, sempre na mesma ordem: botão "Ações" no item, toque longo (ou tecla de menu) no
// projeto, e o próprio item abre o projeto. Na página (WebView) não existe o menu de ações do TalkBack; o toque duplo
// segurado chega como toque longo, que abre esta janela. Apagar não pede confirmação: some da lista e dá 10 segundos
// para restaurar (as gravações só são apagadas depois).
const ESPERA_RESTAURAR = 10000;
let lixeira = null;   // { p, pos, timer }

function resumoProjeto(p) {
  return p.nome + ': ' + (p.clipes.length === 1 ? '1 clipe' : p.clipes.length + ' clipes') + ', ' + falarTempo(duracaoProjeto(p)) + '.';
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
  const d = $('acoes-projeto'), l = $('ap-lista');
  $('ap-titulo').textContent = 'Ações de ' + resumoProjeto(p);
  l.textContent = '';
  const fechar = fn => () => { d.onclose = null; if (d.open) d.close(); fn(); };
  const acoes = [
    ['Abrir o projeto', () => abrirProjeto(p)],
    ['Renomear', () => renomearProjeto(p)],
    ['Duplicar', () => duplicarProjeto(p)],
    ['Apagar (dá para desfazer por 10 segundos)', () => apagarProjeto(p)]
  ];
  for (const [t, fn] of acoes) {
    const b = document.createElement('button'); b.textContent = t; if (t.startsWith('Apagar')) b.classList.add('vermelho');
    b.onclick = fechar(fn); l.appendChild(b);
  }
  const volta = () => { d.onclose = null; if (d.open) d.close(); focarProjeto(p); };
  $('ap-cancelar').onclick = volta;
  d.onclose = volta;
  d.showModal();
  setTimeout(() => $('ap-titulo').focus(), 60);
}
async function renomearProjeto(p) {
  const n = await perguntar('Novo nome do projeto', p.nome);
  if (n === null || !n.trim()) { focarProjeto(p); return; }
  const novo = n.trim().slice(0, 80);
  if (novo === p.nome) { focarProjeto(p); anunciar('O nome continua o mesmo.'); return; }
  p.nome = novo; salvar(); desenharInicio(); focarProjeto(p);
  anunciar('Nome trocado para ' + novo + '.');
}
function duplicarProjeto(p) {
  const c = JSON.parse(JSON.stringify(p));
  c.id = novoId(); c.criado = Date.now();
  c.nome = (p.nome + ' (cópia)').slice(0, 80);
  for (const x of c.clipes || []) x.id = novoId();
  projetos.splice(projetos.indexOf(p) + 1, 0, c);
  salvar(); desenharInicio(); focarProjeto(c);
  anunciar('Projeto duplicado. A cópia se chama ' + c.nome + ' e está logo abaixo do original.');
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
  projetos.splice(pos, 1); salvar();
  const r = $('b-restaurar-projeto');
  r.textContent = 'Desfazer: trazer de volta o projeto ' + p.nome;
  r.hidden = false;
  lixeira = { p, pos, timer: setTimeout(() => { fecharLixeira(); desenharInicio(); }, ESPERA_RESTAURAR) };
  desenharInicio();
  const vizinho = projetos[pos] || projetos[pos - 1] || null;
  focarProjeto(vizinho);
  anunciar('Projeto ' + p.nome + ' apagado. Você tem 10 segundos para desfazer: o botão fica logo acima da lista.');
}
$('b-restaurar-projeto').onclick = () => {
  if (!lixeira) return;
  const { p, pos } = lixeira;
  clearTimeout(lixeira.timer); lixeira = null;
  projetos.splice(Math.min(pos, projetos.length), 0, p); salvar();
  $('b-restaurar-projeto').hidden = true;
  desenharInicio(); focarProjeto(p);
  anunciar('Projeto ' + p.nome + ' de volta.');
};

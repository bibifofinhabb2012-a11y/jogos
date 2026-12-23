// 4.1: ações em cada item, sempre pelos mesmos três caminhos: botão "Ações" ao lado, toque longo (toque duplo segurado
// no TalkBack) ou tecla de menu (NVDA). A página não tem o menu de ações do TalkBack; esta janela faz o papel dele.
// A ordem das ações de cada tipo de item é fixa, para dar para decorar.

/** Janela de ações. acoes: [[rótulo, função, perigosa?]]. aoFechar roda quando se cancela (devolve o foco). */
function janelaAcoes(titulo, acoes, aoFechar) {
  const d = $('acoes-projeto'), l = $('ap-lista');
  $('ap-titulo').textContent = titulo;
  l.textContent = '';
  const fechar = fn => () => { d.onclose = null; if (d.open) d.close(); fn(); };
  for (const [t, fn, perigosa] of acoes) {
    const b = document.createElement('button'); b.textContent = t; if (perigosa) b.classList.add('vermelho');
    b.onclick = fechar(fn); l.appendChild(b);
  }
  const volta = fechar(() => { if (aoFechar) aoFechar(); });
  $('ap-cancelar').onclick = volta;
  // o aviso de fechamento chega atrasado: se uma opção já abriu outra lista nesta janela, ele é da lista anterior
  d.onclose = () => { if (!d.open) volta(); };
  if (!d.open) d.showModal();
  setTimeout(() => $('ap-titulo').focus(), 60);
}
/** Coloca o botão do item ao lado de um botão "Ações" e liga o toque longo. quem: "a cena 3". lista: () => abre a janela. */
function itemComAcoes(botao, quem, abrir) {
  const d = document.createElement('div'); d.className = 'item-projeto';
  botao.classList.add('proj-abrir');
  botao.oncontextmenu = ev => { ev.preventDefault(); abrir(); };
  const a = document.createElement('button'); a.className = 'proj-acoes';
  if (botao.id) a.id = botao.id + '-acoes';   // id estável: a lista refeita devolve o foco a este botão (R4)
  a.textContent = 'Ações';
  a.setAttribute('aria-label', 'Ações d' + quem + ': ver o que dá para fazer');
  a.onclick = abrir;
  d.append(botao, a);
  return d;
}
const focarId = (id, ms) => setTimeout(() => { const e = $(id); if (e) e.focus(); }, ms || 80);

// ---------- cenas ----------
function acoesDaCena(id) {
  const i = P.clipes.findIndex(c => c.id === id); if (i < 0) return;
  const n = P.clipes.length, volta = () => focarId('clipe-' + id);
  janelaAcoes('Ações da cena ' + (i + 1) + ' de ' + n, [
    ['Abrir a cena para editar', () => abrirClipe(i)],
    ['Mover para antes' + (i === 0 ? ' (já é a primeira)' : ''), () => moverCena(id, -1)],
    ['Mover para depois' + (i === n - 1 ? ' (já é a última)' : ''), () => moverCena(id, 1)],
    ['Duplicar a cena', () => duplicarCena(id)],
    ['Juntar com a cena anterior', () => juntarPelaLista(id, -1)],
    ['Juntar com a próxima cena', () => juntarPelaLista(id, 1)],
    ['Selecionar várias cenas', () => navCenas.selecionar(id)],
    ['Apagar a cena (o botão Desfazer traz de volta)', () => apagarCena(id), true]
  ], volta);
}
function moverCena(id, d) {
  const i = P.clipes.findIndex(c => c.id === id), j = i + d;
  if (j < 0 || j >= P.clipes.length) { anunciar(d < 0 ? 'Já é a primeira cena.' : 'Já é a última cena.'); focarId('clipe-' + id); return; }
  lembrar('mover a cena ' + (i + 1));
  const ti = P.clipes[i].transicao, tj = P.clipes[j].transicao;   // a transição fica na posição, não anda com a cena
  [P.clipes[i], P.clipes[j]] = [P.clipes[j], P.clipes[i]];
  P.clipes[i].transicao = ti; P.clipes[j].transicao = tj;
  salvar(); desenharProjeto(); focarId('clipe-' + id);
  anunciarDepois('Cena movida: agora é a cena ' + (j + 1) + ' de ' + P.clipes.length + '.', 500);
}
function juntarPelaLista(id, d) {
  const i = P.clipes.findIndex(c => c.id === id); if (i < 0) return;
  const frase = juntarCenas(i, d);
  if (!frase) { focarId('clipe-' + id); return; }
  const ficou = P.clipes[Math.min(i, i + d)];
  navCenas.atual(ficou.id); navFotos.atual(ficou.id);
  desenharProjeto(); focarId('clipe-' + ficou.id);
  anunciarDepois(frase, 500);
}
function duplicarCena(id) {
  const i = P.clipes.findIndex(c => c.id === id); if (i < 0) return;
  lembrar('duplicar a cena ' + (i + 1));
  const c = JSON.parse(JSON.stringify(P.clipes[i])); c.id = novoId();
  for (const t of c.textos || []) if (t.id) t.id = novoId();
  P.clipes.splice(i + 1, 0, c);
  navCenas.atual(c.id); navFotos.atual(c.id);
  salvar(); desenharProjeto(); focarId('clipe-' + c.id);
  anunciarDepois('Cena duplicada. A cópia é a cena ' + (i + 2) + '.', 500);
}
function apagarCena(id) {
  const i = P.clipes.findIndex(c => c.id === id); if (i < 0) return;
  lembrar('apagar a cena ' + (i + 1));
  P.clipes.splice(i, 1); salvar(); desenharProjeto();
  const viz = P.clipes[i] || P.clipes[i - 1];
  if (viz) { navCenas.atual(viz.id); navFotos.atual(viz.id); desenharProjeto(); focarId('clipe-' + viz.id); } else focarId('t-projeto');
  anunciarDepois('Cena ' + (i + 1) + ' apagada. Para trazer de volta, use Desfazer, na barra de baixo.', 500);
}

// ---------- trechos de uma faixa ----------
function acoesDoTrecho(f, id) {
  const t = trechoDe(f, id); if (!t) return;
  const fo = fonteDe(P, t.fonte), vaos = vaosFaixa(f, duracaoProjeto(P)), v = vaos.find(x => x.t === t);
  const volta = () => focarId('trecho-' + id);
  janelaAcoes('Ações do trecho ' + (v.i + 1) + (fo ? ': ' + fo.nome : '') + ', entra ' + (t.entra ? 'aos ' + falarTempo(t.entra) : 'no começo'), [
    ['Abrir os controles do trecho', () => { if (trechoAberto !== id) abrirTrecho(id); else focarId('h-trecho'); }],
    ['Ouvir o trecho', () => { if (trechoAberto !== id) abrirTrecho(id); setTimeout(() => $('b-tr-ouvir').click(), 150); }],
    ['Copiar o trecho', () => { if (fo) { copiarTrecho(fo, t.ini || 0, t.fim || 0); desenharFaixa(); } focarId('trecho-' + id); }],
    ['Dividir o trecho em dois', () => { if (trechoAberto !== id) abrirTrecho(id); setTimeout(() => $('b-tr-dividir').click(), 150); }],
    ['Duplicar o trecho, logo depois dele', () => { if (trechoAberto !== id) abrirTrecho(id); setTimeout(() => $('b-tr-duplicar').click(), 150); }],
    ['Entrar 1 segundo antes', () => moverTrecho(f, t, -1000)],
    ['Entrar 1 segundo depois', () => moverTrecho(f, t, 1000)],
    [t.repetir ? 'Parar de repetir' : 'Repetir até o próximo trecho ou o fim do vídeo', () => {
      lembrar('repetir do trecho'); t.repetir = !t.repetir; mudouFaixa(t.repetir ? 'O trecho repete.' : 'O trecho não repete.', 'trecho-' + id);
    }],
    ['Tirar o trecho (o áudio continua no projeto)', () => tirarTrechoDaFaixa(f, t), true]
  ], volta);
}
function moverTrecho(f, t, d) {
  const antes = t.entra || 0, total = duracaoProjeto(P), novo = Math.max(0, Math.min(total, antes + d));
  if (novo === antes) { anunciar(d < 0 ? 'Já entra no começo.' : 'Já entra no fim do vídeo.'); focarId('trecho-' + t.id); return; }
  lembrar('mover o trecho');
  t.entra = Math.round(novo);
  mudouFaixa('O trecho entra aos ' + falarTempo(t.entra) + '.', 'trecho-' + t.id);
}
function tirarTrechoDaFaixa(f, t) {
  const i = f.trechos.indexOf(t);
  pararFaixa(); lembrar('tirar o trecho');
  f.trechos = f.trechos.filter(x => x !== t); if (trechoAberto === t.id) trechoAberto = null;
  const viz = f.trechos[i] || f.trechos[i - 1];
  mudouFaixa('Trecho tirado. Para trazer de volta, use Desfazer.', viz ? 'trecho-' + viz.id : 'h-faixa');
}

// ---------- faixas ----------
function acoesDaFaixa(id) {
  const k = faixasDe(P).findIndex(f => f.id === id); if (k < 0) return;
  const f = faixasDe(P)[k], volta = () => focarId('b-faixa-' + k);
  janelaAcoes('Ações da ' + nomeFaixa(f, k), [
    ['Abrir a faixa', () => selecionarAba('faixa-' + k, true)],
    ['Dar um nome à faixa', () => renomearFaixa(k, 'b-faixa-' + k)],
    ['Tirar a faixa (os áudios continuam no projeto)', () => tirarFaixa(k, false), true]
  ], volta);
}

/** Tira a faixa k (desfazível). dentro: estava aberta (volta ao Áudio) ou foi pela lista. */
function tirarFaixa(k, dentro) {
  const f = faixasDe(P)[k]; if (!f) return;
  pararFaixa(); lembrar('tirar a faixa ' + (k + 1));
  P.faixas.splice(k, 1);
  // a narração dos slides tirada não volta quando os slides forem montados de novo
  if (f.origemLegado === 'narracao' && P.slides) P.slides.narracao = null;
  salvar(); abaAtual = 'audio'; desenharAbas();
  if (dentro) selecionarAba('audio', false);
  desenharListaFaixas();
  focarId(P.faixas.length ? 'b-faixa-' + Math.min(k, P.faixas.length - 1) : 't-projeto', 120);
  anunciarDepois('Faixa ' + (k + 1) + ' tirada.' + (P.faixas.length > k ? ' As de depois subiram um número.' : '') + ' Para trazer de volta, use Desfazer.', 500);
}

// ---------- o projeto, da barra de baixo ----------
$('b-pr-acoes').onclick = () => janelaAcoes('Ações do projeto ' + P.nome, [
  ['Tocar o projeto inteiro, com música, fundo e efeitos', () => { if (projetoTocandoAgora) anunciar('Já está tocando.'); else { if (window.Visual && Visual.ativo()) Visual.ir(0); $('b-mini-tocar').click(); } }],
  ['Exportar o vídeo', () => $('b-pr-exportar').click()],
  ['Onde estou? (projeto, aba, quanto dá para desfazer)', () => ondeEstou()],
  ['Abrir o cursor do projeto, com som', () => $('b-cursor-projeto').click()],
  ['Marcar várias cenas e mexer nelas de uma vez', () => $('b-multi-cenas').click()],
  ['Ler a linha do tempo inteira', () => { selecionarAba('linha', false); setTimeout(() => $('b-lista-falada').click(), 100); }],
  ['Renomear o projeto', () => renomearProjeto(P)],
  ['Duplicar o projeto', () => duplicarProjeto(P)],
  ['Desfazer a última mudança', () => { if (desfazer()) desenharProjeto(); }],
  ['Diagnóstico: testar se o projeto toca e copiar o relatório', () => gerarRelatorio(P, true)],
  ['Apagar o projeto (dá para desfazer por 45 segundos na lista)', () => { const p = P; P = null; desenharInicio(); mostrar('projetos'); apagarProjeto(p); }, true]
], () => focarId('b-pr-acoes'));

// ---------- ferramentas escondíveis ----------
// O botão ".alternar" abre e fecha o grupo dele. Quem usa TalkBack nem precisa abrir: as mesmas ações saem em "Ações".
document.addEventListener('click', ev => {
  const b = ev.target.closest && ev.target.closest('button.alternar'); if (!b) return;
  const g = $(b.dataset.alvo), abrir = g.hidden;
  g.hidden = !abrir; b.setAttribute('aria-expanded', String(abrir));
  anunciar(abrir ? 'Ferramentas abertas.' : 'Ferramentas fechadas.');
});

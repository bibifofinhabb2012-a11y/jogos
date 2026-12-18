'use strict';
// ---------- projeto ----------
function abrirProjeto(p, foco) {
  if (P !== p) abaAtual = abasGuardadas[p.id] || 'cenas';
  P = p; desenharProjeto(); mostrar('projeto', foco);
}
function descricaoCurta(c) {
  if (!c.desc) return '';
  const s = c.desc.replace(/\s+/g, ' ');
  return ' ' + (s.length > 140 ? s.slice(0, 140) + '…' : s);
}
function desenharProjeto() {
  $('t-projeto').textContent = P.nome;
  $('pr-resumo').textContent = (P.clipes.length ? (P.clipes.length === 1 ? '1 clipe' : P.clipes.length + ' clipes') + ', ' + falarTempo(duracaoProjeto(P)) + ' no total.' : 'Ainda sem clipes. Grave ou traga da galeria.');
  const l = $('lista-clipes'); l.textContent = '';
  P.clipes.forEach((c, i) => {
    const b = document.createElement('button');
    b.id = 'clipe-' + c.id;
    const textos = c.textos.length ? ', ' + (c.textos.length === 1 ? '1 texto' : c.textos.length + ' textos') : '';
    const vol = c.volume !== 100 ? ', som em ' + c.volume + ' por cento' : '';
    const ef = resumoEfeitos(c);
    b.textContent = 'Clipe ' + (i + 1) + ': ' + falarTempo(duracaoFinal(c)) + (c.origem === 'galeria' ? ', da galeria' : c.origem === 'ia' ? ', criado por IA' : c.origem === 'foto' || (c.origem === 'montagem' && c.imagem) ? ', foto' : '') + textos + vol + (ef ? ', ' + ef : '') + '.' + descricaoCurta(c);
    b.onclick = () => abrirClipe(i);
    l.appendChild(b);
  });
  $('pr-musica').textContent = P.musica ? 'Música: ' + P.musica.nome + ', ' + falarTempo(P.musica.duracao || 0) + (P.musica.ini ? ', começando em ' + falarTempo(P.musica.ini) : '') + '.' + (P.musica.batidas ? ' ' + ritmoTexto(P.musica) : '') : 'Sem música de fundo.';
  $('b-musica-ini').hidden = !P.musica;
  $('pr-montagem').hidden = !P.montagem;
  $('pr-montagem').textContent = P.montagem ? P.montagem.resumo : '';
  $('b-pr-montagem').textContent = P.montagem ? 'Montar de novo: outro estilo, música, ordem ou frases' : 'Montagem rápida com os clipes deste projeto';
  $('b-musica').textContent = P.musica ? 'Trocar a música' : 'Escolher a música';
  $('b-tirar-musica').hidden = $('b-ouvir-musica').hidden = !P.musica;
  $('pr-vol-musica').value = String(P.musica ? P.musica.volume : 30);
  $('pr-vol-musica').disabled = !P.musica;
  $('pr-narracao').textContent = textoNarracao(P);
  $('b-pr-narracao').textContent = P.narracao ? 'Trocar ou cortar a narração' : 'Gravar a narração, ou usar um áudio';
  $('b-tirar-narracao').hidden = !P.narracao;
  $('b-pr-slides').hidden = !P.slides;
  $('pr-vol-narracao').value = String(P.narracao ? P.narracao.volume || 100 : 100);
  $('pr-vol-narracao').disabled = !P.narracao;
  $('pr-fundo').textContent = textoFundo(P.fundo);
  $('b-fundo').textContent = P.fundo ? 'Trocar o fundo' : 'Escolher um fundo';
  $('b-tirar-fundo').hidden = !P.fundo;
  $('b-desc-fundo').hidden = !(P.fundo && (P.fundo.tipo === 'imagem' || P.fundo.tipo === 'video'));
  $('b-exportar').disabled = !P.clipes.length;
  desenharAbas(); atualizarMini();
}
function opcoesVolume(sel, max) {
  sel.textContent = '';
  for (let v = max; v >= 0; v -= 5) {
    const o = document.createElement('option'); o.value = v;
    o.textContent = v === 0 ? 'Mudo' : v + ' por cento'; sel.appendChild(o);
  }
}
opcoesVolume($('pr-vol-musica'), 100);
opcoesVolume($('cl-volume'), 200);

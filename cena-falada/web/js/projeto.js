'use strict';
// ---------- projeto ----------
// 4.3: estes botões ficam escondidos (são abertos por "Adicionar" e "Ações"); quem pedia o foco neles cai no botão que os abre
const FOCO_ESCONDIDO = { 'b-musica': 'b-aud-adicionar', 'b-audio-gravar-voz': 'b-aud-adicionar', 'b-nova-faixa': 'b-aud-adicionar', 'b-som-novo': 'b-aud-ferramentas', 'b-audio-novo': 'b-aud-ferramentas',
  'b-pr-album': 'b-fo-adicionar', 'b-pr-foto': 'b-fo-adicionar', 'b-pr-foto-galeria': 'b-fo-adicionar', 'b-pr-album-todas': 'b-fo-adicionar',
  'b-pr-montagem': 'b-vd-criar', 'b-pr-ia': 'b-vd-criar', 'b-exportar': 'b-pr-exportar', 'b-ver-projeto': 'b-mini-tocar', 'b-renomear': 'b-pr-acoes', 'b-apagar-projeto': 'b-pr-acoes' };
function abrirProjeto(p, foco) {
  if (P !== p) abaAtual = abasGuardadas[p.id] || 'linha';
  P = p; if (CFG.ultimoProjeto !== p.id) { CFG.ultimoProjeto = p.id; salvar(); }
  desenharProjeto(); mostrar('projeto', foco);
}
function descricaoCurta(c) {
  if (!c.desc) return '';
  const s = c.desc.replace(/\s+/g, ' ');
  return ' ' + (s.length > 140 ? s.slice(0, 140) + '…' : s);
}
function desenharProjeto() {
  const voltaFoco = guardarFoco();
  $('t-projeto').textContent = P.nome;
  $('pr-resumo').textContent = (P.clipes.length ? (P.clipes.length === 1 ? '1 cena' : P.clipes.length + ' cenas') + ', ' + falarTempo(duracaoProjeto(P)) + ' no total.' : 'Ainda sem cenas. Grave ou traga da galeria.');
  const l = $('lista-clipes'); l.textContent = '';
  P.clipes.forEach((c, i) => {
    const b = document.createElement('button');
    b.id = 'clipe-' + c.id;
    const textos = c.textos.length ? ', ' + (c.textos.length === 1 ? '1 texto' : c.textos.length + ' textos') : '';
    const vol = c.volume !== 100 ? ', som em ' + c.volume + ' por cento' : '';
    const ef = resumoEfeitos(c);
    b.textContent = 'Cena ' + (i + 1) + ': ' + falarTempo(duracaoFinal(c)) + (c.origem === 'galeria' ? ', da galeria' : c.origem === 'youtube' ? ', do YouTube' : c.origem === 'ia' ? ', criada por IA' : c.origem === 'foto' || (c.origem === 'montagem' && c.imagem) ? ', foto' : '') + textos + vol + (ef ? ', ' + ef : '') + '.' + descricaoCurta(c);
    b.onclick = () => abrirClipe(i);
    l.appendChild(itemComAcoes(b, 'a cena ' + (i + 1), () => acoesDaCena(c.id)));
  });
  migrarProjetoFaixas(P);
  $('pr-montagem').hidden = !P.montagem;
  $('pr-montagem').textContent = P.montagem ? P.montagem.resumo : '';
  $('pr-video-resumo').textContent = resumoVideo(P);
  $('b-pr-montagem').textContent = P.montagem ? 'Montar de novo: outro estilo, música, ordem ou frases' : 'Montagem rápida com as cenas deste projeto';
  $('b-pr-slides').hidden = !P.slides;
  $('pr-fundo').textContent = textoFundo(P.fundo);
  $('b-fundo').textContent = P.fundo ? 'Trocar o fundo' : 'Escolher um fundo';
  $('b-tirar-fundo').hidden = !P.fundo;
  $('b-desc-fundo').hidden = !(P.fundo && (P.fundo.tipo === 'imagem' || P.fundo.tipo === 'video'));
  $('b-exportar').disabled = !P.clipes.length;
  desenharAbas(); atualizarMini();
  voltaFoco();
}
function opcoesVolume(sel, max) {
  sel.textContent = '';
  for (let v = max; v >= 0; v -= 5) {
    const o = document.createElement('option'); o.value = v;
    o.textContent = v === 0 ? 'Mudo' : v + ' por cento'; sel.appendChild(o);
  }
}
opcoesVolume($('cl-volume'), 200);

// ---------- 4.0: em qual projeto entra o que for gravado ou trazido ----------
/** Devolve o projeto (ou null para criar um novo na hora) ou undefined se a pessoa cancelar. */
function escolherDestino() {
  const ult = projetos.find(x => x.id === CFG.ultimoProjeto && !x.exemplo) || null;
  const modo = CFG.destino || 'perguntar';
  if (modo === 'novo' || (modo === 'ultimo' && !ult)) return Promise.resolve(null);
  if (modo === 'ultimo') return Promise.resolve(ult);
  if (!projetos.length) return Promise.resolve(null);
  return new Promise(ok => {
    const d = $('destino');
    $('ds-ultimo').hidden = !ult;
    if (ult) $('ds-ultimo').textContent = 'No projeto ' + ult.nome + ', que você abriu por último';
    $('ds-lembrar').checked = false;
    const fim = (v, escolha) => {
      if (escolha && $('ds-lembrar').checked) { CFG.destino = escolha; salvar(); anunciar('Escolha guardada. Dá para mudar em Configurações.'); }
      d.onclose = null; if (d.open) d.close(); ok(v);
    };
    $('ds-ultimo').onclick = () => fim(ult, 'ultimo');
    $('ds-novo').onclick = () => fim(null, 'novo');
    $('ds-cancelar').onclick = () => fim(undefined);
    d.onclose = () => fim(undefined);
    d.showModal();
    setTimeout(() => $('ds-titulo').focus(), 60);
  });
}

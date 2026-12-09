// Gestos à escolha, sensibilidade de 5 em 5, força da vibração e volume das cartas (versão 1.14).
// O Android (Sacudir.java) recebe a configuração por A.sacudirConfig(json) ao ligar o sensor de cada tela.

const GESTOS = {
  embaralhar: {
    lado: 'balance o celular de um lado para o outro',
    qualquer: 'sacuda o celular, em qualquer direção',
    girar: 'gire o pulso de um lado para o outro, como quem mexe uma maçaneta',
    nenhum: ''
  },
  cortar: {
    batidas2: 'deixe o celular parado e dê duas batidinhas com o dedo nas costas dele',
    batidas3: 'deixe o celular parado e dê três batidinhas com o dedo nas costas dele',
    girar: 'gire o pulso como quem vira uma chave, uns 45 graus, e volte',
    inclinar: 'incline a ponta de cima do celular para baixo e volte',
    nenhum: ''
  },
  tirar: {
    virar: 'vire o celular de tela para baixo e volte',
    batidas2: 'deixe o celular parado e dê duas batidinhas com o dedo nas costas dele',
    batidas3: 'deixe o celular parado e dê três batidinhas com o dedo nas costas dele',
    puxao: 'dê um puxão seco com o celular, como quem puxa uma carta do monte',
    inclinar: 'incline a ponta de cima do celular para baixo e volte',
    girar: 'gire o pulso como quem vira uma chave, uns 45 graus, e volte',
    nenhum: ''
  }
};
GESTOS.trocar = GESTOS.tirar;
/** O gesto de trocar de baralho não pode ser o de tirar (nem batidinhas com batidinhas): o primeiro que não bate. */
function trocarPadrao() {
  const temGiro = !!(A.temGiroscopio && A.temGiroscopio());
  const t = CFG.gestoTirar || 'virar';
  return ['girar', 'batidas2', 'inclinar', 'virar'].find((g) => g !== t && !(g === 'girar' && !temGiro) && !(g.startsWith('batidas') && String(t).startsWith('batidas'))) || 'nenhum';
}
const conflitaComTirar = (g, t) => g !== 'nenhum' && (g === t || (String(g).startsWith('batidas') && String(t).startsWith('batidas')));

(function migrar() {
  // até a 1.13 havia só "Força da sacudida" (1, 2 ou 3) para tudo
  if (CFG.sensEmbaralhar == null) {
    const antiga = { 1: 25, 2: 50, 3: 80 }[Number(CFG.sensib)] || 50;
    CFG.sensEmbaralhar = antiga; CFG.sensCortar = antiga; CFG.sensTirar = antiga;
    salvarCfg();
  }
  const temGiro = !!(A.temGiroscopio && A.temGiroscopio());
  // 1.26: todos os baralhos começam na tiragem livre sem número fixo; gesto novo para trocar de baralho na mesa
  if (!CFG.migrou126) {
    CFG.migrou126 = true; CFG.tiragem = 'livre'; CFG.livreTodas = true;
    if (CFG.gestoTrocar == null) CFG.gestoTrocar = trocarPadrao();
    if (CFG.sensTrocar == null) CFG.sensTrocar = 50;
    salvarCfg();
  }
  ['gestoEmbaralhar', 'gestoCortar', 'gestoTirar'].forEach((k) => { if (!temGiro && CFG[k] === 'girar') CFG[k] = k === 'gestoEmbaralhar' ? 'lado' : k === 'gestoCortar' ? 'batidas2' : 'virar'; });
})();

const passo5 = (v, padrao) => { const n = Math.round((Number(v) || padrao) / 5) * 5; return Math.max(5, Math.min(100, n)); };

function configGestos(modo) {
  return {
    modo,
    embaralhar: CFG.gestoEmbaralhar || 'lado', cortar: CFG.gestoCortar || 'batidas2', tirar: CFG.gestoTirar || 'virar',
    trocar: conflitaComTirar(CFG.gestoTrocar || 'nenhum', CFG.gestoTirar || 'virar') ? 'nenhum' : (CFG.gestoTrocar || 'nenhum'),
    sEmbaralhar: passo5(CFG.sensEmbaralhar, 50), sCortar: passo5(CFG.sensCortar, 50), sTirar: passo5(CFG.sensTirar, 50), sTrocar: passo5(CFG.sensTrocar, 50)
  };
}

function instrucaoEmbaralhar(oQue) {
  const g = CFG.gestos !== false;
  const emb = g ? GESTOS.embaralhar[CFG.gestoEmbaralhar || 'lado'] : '';
  const cor = g ? GESTOS.cortar[CFG.gestoCortar || 'batidas2'] : '';
  let t = emb
    ? 'Para embaralhar as ' + oQue + ', ' + emb + '. Quanto mais rápido, mais forte e mais depressa embaralha; parado, o monte para.'
    : 'Toque em Embaralhar sem mexer para embaralhar as ' + oQue + ', quantas vezes quiser.';
  if (cor) t += ' Para cortar, ' + cor + '.';
  return t + ' Quando estiver bom, toque em Travar o monte.';
}
function instrucaoTirar() {
  const g = CFG.gestos !== false && GESTOS.tirar[CFG.gestoTirar || 'virar'];
  const recomecar = CFG.gestos !== false ? ' Para recomeçar a tiragem, balance o celular sem parar por 4 segundos: o app pergunta antes.' : '';
  const tr = CFG.gestos !== false && !conflitaComTirar(CFG.gestoTrocar || 'nenhum', CFG.gestoTirar || 'virar') && GESTOS.trocar[CFG.gestoTrocar || 'nenhum'];
  return (g ? 'Para tirar a próxima carta sem tocar na tela, ' + g + '. Com a tiragem completa, o mesmo gesto tira do baralho de clarificação embaralhado.' : '')
    + (tr ? ' Para o gesto tirar de outro baralho da mesa (o principal ou um de clarificação), ' + tr + '.' : '') + recomecar;
}

// ---------------------------------------------------------------- Ajustes
const RANGES_GESTOS = { 'cf-sens-embaralhar': 'sensEmbaralhar', 'cf-sens-cortar': 'sensCortar', 'cf-sens-tirar': 'sensTirar', 'cf-sens-trocar': 'sensTrocar', 'cf-vibracao': 'vibracao', 'cf-volume-cartas': 'volumeCartas' };
const SELECTS_GESTOS = { 'cf-gesto-embaralhar': 'gestoEmbaralhar', 'cf-gesto-cortar': 'gestoCortar', 'cf-gesto-tirar': 'gestoTirar', 'cf-gesto-trocar': 'gestoTrocar' };
const PADRAO_RANGES = { sensEmbaralhar: 50, sensCortar: 50, sensTirar: 50, sensTrocar: 50, vibracao: 70, volumeCartas: 100 };

function textoRange(id) { return $(id).value + ' de 100'; }
function mostrarAjustesGestos() {
  const temGiro = !!(A.temGiroscopio && A.temGiroscopio());
  document.querySelectorAll('option[data-giro]').forEach((o) => { o.hidden = !temGiro; o.disabled = !temGiro; });
  Object.entries(SELECTS_GESTOS).forEach(([id, k]) => { $(id).value = CFG[k]; });
  Object.entries(RANGES_GESTOS).forEach(([id, k]) => {
    $(id).value = passo5(CFG[k], PADRAO_RANGES[k]);
    $(id).setAttribute('aria-valuetext', textoRange(id));
  });
  const liga = CFG.gestos !== false;
  ['cf-gesto-embaralhar', 'cf-sens-embaralhar', 'cf-gesto-cortar', 'cf-sens-cortar', 'cf-gesto-tirar', 'cf-sens-tirar', 'cf-gesto-trocar', 'cf-sens-trocar'].forEach((id) => { $(id).disabled = !liga; });
}
const prepararAjustesAntesGestos = PREPARAR.ajustes;
PREPARAR.ajustes = () => { if (prepararAjustesAntesGestos) prepararAjustesAntesGestos(); mostrarAjustesGestos(); };

Object.entries(RANGES_GESTOS).forEach(([id, k]) => {
  $(id).oninput = () => { $(id).setAttribute('aria-valuetext', textoRange(id)); };
  $(id).onchange = () => {
    CFG[k] = passo5($(id).value, PADRAO_RANGES[k]); salvarCfg();
    $(id).setAttribute('aria-valuetext', textoRange(id));
    if (k === 'vibracao') { if (A.vibracaoIntensidade) A.vibracaoIntensidade(CFG.vibracao); A.vibrar(80); }
    if (k === 'volumeCartas') somTirar();
  };
});
Object.entries(SELECTS_GESTOS).forEach(([id, k]) => {
  $(id).onchange = () => {
    const novo = $(id).value;
    // embaralhar e cortar funcionam ao mesmo tempo: não podem ser o mesmo gesto
    if (k !== 'gestoTirar' && novo !== 'nenhum') {
      const outro = k === 'gestoEmbaralhar' ? CFG.gestoCortar : CFG.gestoEmbaralhar;
      if (outro === novo) {
        $(id).value = CFG[k];
        falar('Este gesto já é o de ' + (k === 'gestoEmbaralhar' ? 'cortar' : 'embaralhar') + '. Escolha outro, ou mude o de lá antes.', true);
        return;
      }
    }
    // tirar e trocar de baralho funcionam juntos na mesa
    if ((k === 'gestoTrocar' && conflitaComTirar(novo, CFG.gestoTirar)) || (k === 'gestoTirar' && conflitaComTirar(CFG.gestoTrocar || 'nenhum', novo))) {
      $(id).value = CFG[k];
      falar(k === 'gestoTrocar' ? 'Este gesto bate com o de tirar a carta. Escolha outro.' : 'Este gesto bate com o de trocar de baralho. Mude aquele antes.', true);
      return;
    }
    CFG[k] = novo; salvarCfg();
    sensorLigado = false; // na próxima tela o sensor liga com a configuração nova
  };
});
$('cf-gestos').addEventListener('change', mostrarAjustesGestos);

// a força da vibração vai para o Android ao abrir
if (A.vibracaoIntensidade) A.vibracaoIntensidade(passo5(CFG.vibracao, 70));

// ---------------------------------------------------------------- Experimentar o gesto (versão 1.17)
// Nos Ajustes, ao lado de cada gesto: liga o sensor só para testar, avisa quando reconhece, e não mexe em monte nenhum.
// Desliga sozinho em 30 segundos, ao tocar de novo ou ao sair dos Ajustes.
const TESTE = { acao: '', relogio: 0, idas: 0, vezes: 0 };
const NOME_ACAO = { embaralhar: 'embaralhar', cortar: 'cortar', tirar: 'tirar a carta', trocar: 'trocar de baralho' };
const BOTAO_TESTE = { embaralhar: 'cf-testar-embaralhar', cortar: 'cf-testar-cortar', tirar: 'cf-testar-tirar', trocar: 'cf-testar-trocar' };
const GESTO_DA_ACAO = { embaralhar: 'gestoEmbaralhar', cortar: 'gestoCortar', tirar: 'gestoTirar', trocar: 'gestoTrocar' };

function rotularBotoesTeste() {
  Object.entries(BOTAO_TESTE).forEach(([acao, id]) => {
    const b = $(id);
    b.textContent = TESTE.acao === acao ? 'Parar o teste do gesto de ' + NOME_ACAO[acao] : 'Experimentar o gesto de ' + NOME_ACAO[acao];
    const g = CFG[GESTO_DA_ACAO[acao]];
    b.disabled = CFG.gestos === false || g === 'nenhum' || !A.temAcelerometro();
  });
}
function pararTeste(falarFim) {
  if (!TESTE.acao) return;
  const acao = TESTE.acao;
  clearTimeout(TESTE.relogio);
  TESTE.acao = '';
  pararSensor();
  rotularBotoesTeste();
  if (falarFim) falar('Teste do gesto de ' + NOME_ACAO[acao] + ' encerrado.' + (TESTE.vezes ? ' Reconheci ' + TESTE.vezes + (TESTE.vezes === 1 ? ' vez.' : ' vezes.') : ' Não reconheci nenhuma vez: se custou a pegar, aumente a sensibilidade.'));
}
function comecarTeste(acao) {
  pararTeste(false);
  TESTE.acao = acao; TESTE.idas = 0; TESTE.vezes = 0;
  sensorLigado = false;
  ligarSensor(acao === 'tirar' || acao === 'trocar' ? 'mesa' : 'embaralhar');
  rotularBotoesTeste();
  const g = GESTOS[acao][CFG[GESTO_DA_ACAO[acao]]];
  falar('Testando por 30 segundos. Para ' + NOME_ACAO[acao] + ', ' + g + '. Eu aviso cada vez que reconhecer.');
  TESTE.relogio = setTimeout(() => pararTeste(true), 30000);
}
Object.entries(BOTAO_TESTE).forEach(([acao, id]) => {
  $(id).onclick = () => { if (TESTE.acao === acao) pararTeste(true); else comecarTeste(acao); };
});
function reconheceu(texto) {
  TESTE.vezes++;
  falar(texto, true);
}

// as respostas do sensor passam primeiro pelo teste
const sacudidaAntesTeste = window.sacudida, parouAntesTeste = window.parouDeMexer, batidinhasAntesTeste = window.batidinhas;
const virouAntesTeste = window.virouCarta, paraBaixoAntesTeste = window.virouParaBaixo, trocouAntesTeste = window.trocouBaralho;
window.sacudida = (forca, intervalo) => {
  if (!TESTE.acao) return sacudidaAntesTeste(forca, intervalo);
  if (TESTE.acao !== 'embaralhar') return;
  TESTE.idas++;
  if (CFG.som) somEmbaralhar(Number(forca) || 5, intervalo);
  if (CFG.vibrar) vibrarEmbaralhar(Number(forca) || 5, intervalo);
};
window.parouDeMexer = () => {
  if (!TESTE.acao) return parouAntesTeste();
  if (TESTE.acao !== 'embaralhar' || !TESTE.idas) return;
  const n = TESTE.idas; TESTE.idas = 0;
  reconheceu('Reconheci o embaralhar: ' + n + (n === 1 ? ' ida ou volta.' : ' idas e voltas.'));
};
// batidinhas logo depois de tocar na tela (o toque duplo do TalkBack) não contam, como no jogo
window.batidinhas = () => {
  if (!TESTE.acao) return batidinhasAntesTeste();
  if (TESTE.acao !== 'cortar') return;
  const quando = performance.now();
  setTimeout(() => {
    if (!TESTE.acao || Math.abs(ultimoToqueNaTela - quando) < 900) return;
    vibrarCorte();
    if (CFG.som) somCortar();
    reconheceu('Reconheci o corte.');
  }, 260);
};
window.virouParaBaixo = () => { if (!TESTE.acao) return paraBaixoAntesTeste(); if (CFG.vibrar) vibrarFx('virou', 15); };
window.virouCarta = () => {
  if (!TESTE.acao) return virouAntesTeste();
  if (TESTE.acao !== 'tirar') return;
  const quando = performance.now();
  const ok = () => { if (CFG.vibrar) vibrarFx('carta', 55); if (CFG.som) somTirar(); reconheceu('Reconheci o tirar a carta.'); };
  if (String(CFG.gestoTirar).startsWith('batidas')) setTimeout(() => { if (TESTE.acao && Math.abs(ultimoToqueNaTela - quando) >= 900) ok(); }, 260);
  else ok();
};

window.trocouBaralho = () => {
  if (!TESTE.acao) return trocouAntesTeste();
  if (TESTE.acao !== 'trocar') return;
  const quando = performance.now();
  const ok = () => { if (CFG.vibrar) vibrarFx('virou', 20); reconheceu('Reconheci o trocar de baralho.'); };
  if (String(CFG.gestoTrocar).startsWith('batidas')) setTimeout(() => { if (TESTE.acao && Math.abs(ultimoToqueNaTela - quando) >= 900) ok(); }, 260);
  else ok();
};

// mudar o gesto ou a sensibilidade durante o teste: o sensor recebe a configuração nova na hora
function reconfigurarTeste() {
  if (!TESTE.acao) { rotularBotoesTeste(); return; }
  const acao = TESTE.acao;
  if (CFG[GESTO_DA_ACAO[acao]] === 'nenhum') { pararTeste(true); return; }
  sensorLigado = false;
  ligarSensor(acao === 'tirar' || acao === 'trocar' ? 'mesa' : 'embaralhar');
  rotularBotoesTeste();
}
[...Object.keys(SELECTS_GESTOS), 'cf-sens-embaralhar', 'cf-sens-cortar', 'cf-sens-tirar', 'cf-sens-trocar', 'cf-gestos'].forEach((id) => $(id).addEventListener('change', reconfigurarTeste));
const prepararAjustesAntesTeste = PREPARAR.ajustes;
PREPARAR.ajustes = () => { if (prepararAjustesAntesTeste) prepararAjustesAntesTeste(); rotularBotoesTeste(); };
const irAntesTeste = ir;
ir = function (...args) { pararTeste(false); return irAntesTeste.apply(this, args); };
// o app escondido: o Java já pausa o sensor; ao voltar, o teste continua até o fim dos 30 segundos

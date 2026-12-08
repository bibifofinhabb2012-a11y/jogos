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

(function migrar() {
  // até a 1.13 havia só "Força da sacudida" (1, 2 ou 3) para tudo
  if (CFG.sensEmbaralhar == null) {
    const antiga = { 1: 25, 2: 50, 3: 80 }[Number(CFG.sensib)] || 50;
    CFG.sensEmbaralhar = antiga; CFG.sensCortar = antiga; CFG.sensTirar = antiga;
    salvarCfg();
  }
  const temGiro = !!(A.temGiroscopio && A.temGiroscopio());
  ['gestoEmbaralhar', 'gestoCortar', 'gestoTirar'].forEach((k) => { if (!temGiro && CFG[k] === 'girar') CFG[k] = k === 'gestoEmbaralhar' ? 'lado' : k === 'gestoCortar' ? 'batidas2' : 'virar'; });
})();

const passo5 = (v, padrao) => { const n = Math.round((Number(v) || padrao) / 5) * 5; return Math.max(5, Math.min(100, n)); };

function configGestos(modo) {
  return {
    modo,
    embaralhar: CFG.gestoEmbaralhar || 'lado', cortar: CFG.gestoCortar || 'batidas2', tirar: CFG.gestoTirar || 'virar',
    sEmbaralhar: passo5(CFG.sensEmbaralhar, 50), sCortar: passo5(CFG.sensCortar, 50), sTirar: passo5(CFG.sensTirar, 50)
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
  return g ? 'Para tirar a próxima carta sem tocar na tela, ' + g + '.' : '';
}

// ---------------------------------------------------------------- Ajustes
const RANGES_GESTOS = { 'cf-sens-embaralhar': 'sensEmbaralhar', 'cf-sens-cortar': 'sensCortar', 'cf-sens-tirar': 'sensTirar', 'cf-vibracao': 'vibracao', 'cf-volume-cartas': 'volumeCartas' };
const SELECTS_GESTOS = { 'cf-gesto-embaralhar': 'gestoEmbaralhar', 'cf-gesto-cortar': 'gestoCortar', 'cf-gesto-tirar': 'gestoTirar' };
const PADRAO_RANGES = { sensEmbaralhar: 50, sensCortar: 50, sensTirar: 50, vibracao: 70, volumeCartas: 100 };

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
  ['cf-gesto-embaralhar', 'cf-sens-embaralhar', 'cf-gesto-cortar', 'cf-sens-cortar', 'cf-gesto-tirar', 'cf-sens-tirar'].forEach((id) => { $(id).disabled = !liga; });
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
    CFG[k] = novo; salvarCfg();
    sensorLigado = false; // na próxima tela o sensor liga com a configuração nova
  };
});
$('cf-gestos').addEventListener('change', mostrarAjustesGestos);

// a força da vibração vai para o Android ao abrir
if (A.vibracaoIntensidade) A.vibracaoIntensidade(passo5(CFG.vibracao, 70));

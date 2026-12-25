// Rádio virtual: o teclado do UV-5R na tela, falando cada passo. Mexe na mesma memória que vai para o aparelho.
(function (raiz) {
  'use strict';
  const Radio = raiz.Radio || require('./radio.js');
  const Ajustes = raiz.Ajustes || require('./ajustes.js');

  const NOMES = ['Silenciador, SQL', 'Passo, STEP', 'Potência, TXP', 'Economia de bateria, SAVE', 'VOX', 'Largura, W/N', 'Luz da tela, ABR', 'Escuta dupla, TDR', 'Bipe, BEEP', 'Tempo máximo, TOT',
    'DCS para ouvir, R-DCS', 'Tom para ouvir, R-CTCS', 'DCS ao transmitir, T-DCS', 'Tom ao transmitir, T-CTCS', 'Voz, VOICE', 'Código ANI, ANI-ID', 'Tons no alto-falante, DTMFST', 'Código de identificação, S-CODE',
    'Retomada da varredura, SC-REV', 'Enviar identificação, PTT-ID', 'Atraso da identificação, PTT-LT', 'Linha A, MDF-A', 'Linha B, MDF-B', 'Canal ocupado, BCL', 'Trava automática, AUTOLK',
    'Repetidora, SFT-D', 'Deslocamento, OFFSET', 'Gravar canal, MEM-CH', 'Apagar canal, DEL-CH', 'Cor em espera, WT-LED', 'Cor ao receber, RX-LED', 'Cor ao transmitir, TX-LED', 'Alarme, AL-MOD',
    'Faixa, BAND', 'Lado que transmite, TDR-AB', 'Corte de chiado, STE', 'Corte na repetidora, RP-STE', 'Atraso na repetidora, RPT-RL', 'Tela ao ligar, PONMSG', 'Roger beep, ROGER', 'Reset, RESET'];
  // menus que valem por lado (ou pelo canal, no modo canal)
  const POR_LADO = { 1: 'step', 2: 'txp', 5: 'wn', 10: 'rdcs', 11: 'rctcs', 12: 'tdcs', 13: 'tctcs', 17: 'scode', 25: 'sftd', 26: 'offset' };
  const NO_CANAL = { 2: 'potencia', 5: 'estreito', 10: 'tomRx', 11: 'tomRx', 12: 'tomTx', 13: 'tomTx' };
  const DESLOCAMENTOS = ['0', '0,6', '1,6', '5', '7,6'];

  // dados(): a memória que está sendo editada
  function criar(dados) {
    let tela = 'espera', menu = 0, escolhido = 0, digitado = '';

    const d = () => dados();
    const v = (id) => Ajustes.porId[id].ler(d()) || 0;
    const por = (id, x) => Ajustes.porId[id].por(d(), x);
    const lado = () => (v('displayab') ? 'b' : 'a');
    const modoCanal = () => v('workmode') === 1;
    const canalAtual = () => v('mr' + lado());

    const textoCanal = (n) => {
      const c = Radio.lerCanal(d(), n);
      if (!c) return `canal ${n}, vazio`;
      return `canal ${n}, ${c.nome || 'sem nome'}, ${Ajustes.mhz(c.rx)}`;
    };
    function visor() {
      if (tela === 'menu') return `Menu ${menu}. ${NOMES[menu]}. ${atual()}`;
      if (tela === 'valor') return `${NOMES[menu]}: ${nomeDe(escolhido)}`;
      const L = 'Lado ' + lado().toUpperCase();
      if (modoCanal()) return `${L}, ${textoCanal(canalAtual())}`;
      return `${L}, frequência ${Ajustes.porId['freq' + lado()].ler(d()) || 'não definida'} megahertz`;
    }

    const ocupados = () => [...Array(128).keys()].filter((n) => Radio.lerCanal(d(), n));

    // o que o menu atual oferece: {nomes, indice, aplicar}
    function opcoes() {
      if (menu === 27 || menu === 28) {
        const lista = menu === 28 ? ocupados() : [...Array(128).keys()];
        const livre = lista.findIndex((n) => !Radio.lerCanal(d(), n));
        return { nomes: lista.map(textoCanal), indice: menu === 27 ? Math.max(livre, 0) : Math.max(lista.indexOf(canalAtual()), 0), aplicar: (i) => (menu === 27 ? guardar(lista[i]) : apagar(lista[i])) };
      }
      if (menu === 33) return { nomes: ['VHF', 'UHF'], indice: freqAtual() >= 400 ? 1 : 0, aplicar: (i) => trocarFaixa(i) };
      if (menu === 40) return null;
      if (menu === 15) return null;
      if (modoCanal() && NO_CANAL[menu]) return opcoesCanal();
      const a = Ajustes.porId[POR_LADO[menu] ? POR_LADO[menu] + lado() : (Ajustes.lista.find((x) => x.menu === menu) || {}).id];
      if (!a) return null;
      if (a.texto) { // deslocamento: valores comuns
        const atualT = a.ler(d()), lista = DESLOCAMENTOS.includes(atualT) || !atualT ? DESLOCAMENTOS : [atualT, ...DESLOCAMENTOS];
        return { nomes: lista.map((t) => t + ' megahertz'), indice: Math.max(lista.indexOf(atualT), 0), aplicar: (i) => { a.por(d(), lista[i]); } };
      }
      return { nomes: Ajustes.opcoes(d(), a), indice: a.ler(d()) || 0, aplicar: (i) => { a.por(d(), i); } };
    }

    function opcoesCanal() {
      const n = canalAtual(), c = Radio.lerCanal(d(), n);
      if (!c) return null;
      const chave = NO_CANAL[menu];
      let valores, nomes;
      if (menu === 2) { nomes = Radio.potencias(d()); valores = nomes.map((_, i) => i); }
      else if (menu === 5) { nomes = ['Larga', 'Estreita']; valores = [false, true]; }
      else {
        const modelo = Ajustes.porId[POR_LADO[menu] + 'a'];
        nomes = modelo.opcoes;
        valores = menu === 10 || menu === 12
          ? ['nenhum', ...['N', 'I'].flatMap((p) => Radio.DTCS.map((x) => 'D' + String(x).padStart(3, '0') + p))]
          : ['nenhum', ...Radio.TONS.map((t) => t.toFixed(1))];
      }
      return { nomes, indice: Math.max(valores.indexOf(c[chave]), 0), aplicar: (i) => { Radio.porCanal(d(), n, Object.assign(c, { [chave]: valores[i] })); return `Mudei o canal ${n}.`; } };
    }

    const nomeDe = (i) => { const o = opcoes(); return o ? o.nomes[i] : ''; };
    function atual() {
      if (menu === 15) return 'Código ' + Ajustes.valor(d(), Ajustes.porId.anicode) + '. Mude na tela de ajustes.';
      if (menu === 40) return 'O reset não é simulado.';
      const o = opcoes();
      return o && o.nomes.length ? 'Agora: ' + o.nomes[o.indice] : 'Sem valor aqui.';
    }

    const freqAtual = () => Number(String(Ajustes.porId['freq' + lado()].ler(d())).replace(',', '.'));
    function trocarFaixa(i) { por('freq' + lado(), i ? '446,000' : '146,520'); }
    function guardar(n) {
      const l = lado(), sft = v('sftd' + l);
      const rx = Math.round(freqAtual() * 1e5) * 10;
      const desloc = Math.round(Number(Ajustes.porId['offset' + l].ler(d()).replace(',', '.')) * 1e6) || 0;
      const tom = (id) => Radio.lerCanal(d(), n) && modoCanal() ? Radio.lerCanal(d(), n)[id] : Radio.lerTom(d().imagem[(l === 'a' ? 0x0F10 : 0x0F30) + (id === 'tomRx' ? 14 : 16)] | (d().imagem[(l === 'a' ? 0x0F10 : 0x0F30) + (id === 'tomRx' ? 15 : 17)] << 8));
      const c = { nome: '', rx, modoTx: sft && desloc ? (sft === 1 ? 'mais' : 'menos') : 'igual', desloc, tomRx: tom('tomRx'), tomTx: tom('tomTx'), potencia: v('txp' + l), estreito: !!v('wn' + l), varrer: true };
      const erro = Radio.conferir(d(), c);
      if (erro) return erro;
      Radio.porCanal(d(), n, c);
      return `Gravei ${Ajustes.mhz(rx)} no canal ${n}.`;
    }
    function apagar(n) {
      if (n === undefined) return 'Não há canal para apagar.';
      Radio.porCanal(d(), n, null);
      return `Apaguei o canal ${n}.`;
    }

    function passar(sentido) {
      if (modoCanal()) {
        const lista = ocupados();
        if (!lista.length) return 'Nenhum canal ocupado.';
        const a = canalAtual();
        const prox = sentido > 0 ? (lista.find((n) => n > a) ?? lista[0]) : ([...lista].reverse().find((n) => n < a) ?? lista[lista.length - 1]);
        por('mr' + lado(), prox);
      } else {
        const passo = [2.5, 5, 6.25, 10, 12.5, 20, 25, 50][v('step' + lado())];
        const f = Ajustes.mhz((freqAtual() + sentido * passo / 1000) * 1e6);
        try { por('freq' + lado(), f); } catch (e) { return 'Fim da faixa. ' + visor(); }
      }
      return visor();
    }

    function numero(t) {
      digitado += t;
      if (tela === 'menu') {
        if (digitado.length < 2 && Number(digitado) <= 4) return `Menu ${digitado}, falta um número ou aperte MENU.`;
        const n = Number(digitado);
        digitado = '';
        if (n > 40) return 'Não existe menu ' + n + '. ' + visor();
        menu = n;
        return visor();
      }
      if (tela === 'valor') { digitado = ''; return 'Use cima e baixo para escolher o valor.'; }
      if (modoCanal()) {
        if (digitado.length < 3) return digitado.split('').join(' ');
        const n = Number(digitado);
        digitado = '';
        if (n > 127) return 'Canal vai de 0 a 127.';
        por('mr' + lado(), n);
        return visor();
      }
      if (digitado.length < 6) return digitado.split('').join(' ');
      const f = digitado.slice(0, 3) + ',' + digitado.slice(3);
      digitado = '';
      try { por('freq' + lado(), f); } catch (e) { return e.message; }
      return visor();
    }

    function tecla(t) {
      if (t === 'visor') return visor();
      if (t === 'trava') { por('keylock', v('keylock') ? 0 : 1); return v('keylock') ? 'Teclado travado.' : 'Teclado destravado.'; }
      if (v('keylock')) return 'Teclado travado. Use Travar ou destravar.';
      if (/^\d$/.test(t)) return numero(t);
      const pendente = digitado;
      digitado = '';
      if (t === 'menu') {
        if (tela === 'espera') { tela = 'menu'; return visor(); }
        if (tela === 'menu') {
          if (pendente) menu = Number(pendente);
          const o = opcoes();
          if (!o || !o.nomes.length) return atual();
          tela = 'valor'; escolhido = o.indice;
          return 'Escolha com cima e baixo, MENU confirma. ' + visor();
        }
        const o = opcoes();
        const aviso = o.aplicar(escolhido);
        const feito = `Confirmado. ${NOMES[menu]}: ${o.nomes[escolhido] || ''}.`;
        tela = 'menu';
        return aviso || feito;
      }
      if (t === 'exit') {
        if (tela === 'valor') { tela = 'menu'; return 'Sem mudar. ' + visor(); }
        tela = 'espera';
        return visor();
      }
      if (t === 'cima' || t === 'baixo') {
        const s = t === 'cima' ? 1 : -1;
        if (tela === 'menu') { menu = (menu + s + 41) % 41; return visor(); }
        if (tela === 'valor') { const n = opcoes().nomes.length; escolhido = (escolhido + s + n) % n; return nomeDe(escolhido); }
        return passar(s);
      }
      if (tela !== 'espera') return 'Aperte EXIT para sair do menu primeiro.';
      if (t === 'vfomr') { por('workmode', modoCanal() ? 0 : 1); return (modoCanal() ? 'Modo canal. ' : 'Modo frequência. ') + visor(); }
      if (t === 'ab') { por('displayab', v('displayab') ? 0 : 1); return visor(); }
      if (t === 'faixa') { if (modoCanal()) return 'A tecla de faixa só vale no modo frequência.'; trocarFaixa(freqAtual() >= 400 ? 0 : 1); return visor(); }
      if (t === 'potencia') {
        const nomes = Radio.potencias(d());
        if (modoCanal()) {
          const n = canalAtual(), c = Radio.lerCanal(d(), n);
          if (!c) return 'Canal vazio.';
          c.potencia = (c.potencia + 1) % nomes.length;
          Radio.porCanal(d(), n, c);
          return 'Potência ' + nomes[c.potencia];
        }
        const p = (v('txp' + lado()) + 1) % nomes.length;
        por('txp' + lado(), p);
        return 'Potência ' + nomes[p];
      }
      return 'Tecla sem função na simulação.';
    }

    return {
      tecla,
      visor,
      bipe: () => !!v('beep'),
      reiniciar() { tela = 'espera'; digitado = ''; },
    };
  }

  const Virtual = { criar, NOMES };
  if (typeof module !== 'undefined' && module.exports) module.exports = Virtual;
  else raiz.Virtual = Virtual;
})(typeof window !== 'undefined' ? window : globalThis);

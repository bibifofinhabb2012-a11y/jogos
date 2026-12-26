// Cópia de segurança (versão 1.17): um arquivo .zip com os baralhos e as fotos, os perfis, as tiragens guardadas,
// os materiais em PDF e os ajustes. O Java (Copia.java) junta as pastas; a página manda o localStorage.

// no navegador (testes), uma ponte de mentira
if (!A.copiaFazer && window.__teste) {
  Object.assign(A, {
    copiaFazer: (json, modo) => { window.__teste.copia = { json, modo }; setTimeout(() => window.copiaFeita(true, modo === 'guardar' ? 'Guardei na pasta Download.' : 'Cópia pronta.'), 30); },
    copiaEscolher: () => setTimeout(() => window.copiaRestaurada(!!window.__teste.copiaAjustes, window.__teste.copiaAjustes ? '' : 'cancelado'), 30),
    copiaAjustes: () => { const s = window.__teste.copiaAjustes || ''; window.__teste.copiaAjustes = ''; return s; }
  });
}

/** Tudo do localStorage, menos a chave do Gemini e o token do Mercado Pago (por segurança, não saem do celular). */
function ajustesParaCopia() {
  const o = {};
  for (let i = 0; i < localStorage.length; i++) {
    const k = localStorage.key(i);
    if (k === 'anima.conector') continue; // o endereço secreto do conector não sai do aparelho
    let v = localStorage.getItem(k);
    if (/^tarot\.cfg(@|$)/.test(k)) {
      try { const c = JSON.parse(v); if (c && typeof c === 'object') { delete c.chave; delete c.mpToken; v = JSON.stringify(c); } } catch (e) { /* fica como está */ }
    }
    o[k] = v;
  }
  return JSON.stringify(o);
}

function mostrarEstadoCopia() {
  const t = Number(localStorage.getItem('anima.ultimaCopia')) || 0;
  $('cs-estado').textContent = t
    ? 'Última cópia feita neste celular: ' + new Date(t).toLocaleDateString('pt-BR') + '.'
    : 'Nenhuma cópia feita ainda neste celular.';
}
const prepararAjustesAntesCopia = PREPARAR.ajustes;
PREPARAR.ajustes = () => { if (prepararAjustesAntesCopia) prepararAjustesAntesCopia(); mostrarEstadoCopia(); };

let fazendoCopia = false;
function fazerCopia(modo) {
  if (fazendoCopia) return;
  fazendoCopia = true;
  $('cs-guardar').disabled = true; $('cs-mandar').disabled = true;
  falar('Preparando a cópia de segurança. Com muitas fotos, pode levar um pouco.');
  A.copiaFazer(ajustesParaCopia(), modo);
}
$('cs-guardar').onclick = () => fazerCopia('guardar');
$('cs-mandar').onclick = () => fazerCopia('mandar');
window.copiaFeita = (ok, msg) => {
  fazendoCopia = false;
  $('cs-guardar').disabled = false; $('cs-mandar').disabled = false;
  if (ok) { localStorage.setItem('anima.ultimaCopia', String(Date.now())); mostrarEstadoCopia(); }
  falar(ok ? msg : 'Não consegui fazer a cópia: ' + msg, true);
};

$('cs-restaurar').onclick = async () => {
  const sim = await perguntar('Restaurar troca tudo o que está neste celular (baralhos, perfis, tiragens, materiais e ajustes) pelo que está na cópia. O que não estiver na cópia se perde. Continuar?', { sim: 'Escolher a cópia' });
  if (!sim) return;
  falar('Escolha o arquivo da cópia de segurança.');
  A.copiaEscolher();
};
window.copiaRestaurada = (ok, erro) => {
  if (!ok) { if (erro !== 'cancelado') falar('Não restaurei: ' + erro + '. Nada mudou.', true); return; }
  let dados;
  try { dados = JSON.parse(A.copiaAjustes() || ''); } catch (e) { dados = null; }
  if (!dados || typeof dados !== 'object') { falar('A cópia veio sem os ajustes. Os baralhos e perfis entraram; confira.', true); return; }
  // a chave do Gemini deste celular continua (ela não vai nas cópias)
  const mpToken = CFG.mpToken || '';
  const chave = CFG.chave || '', ultima = localStorage.getItem('anima.ultimaCopia');
  const conector = localStorage.getItem('anima.conector');
  localStorage.clear();
  if (conector) localStorage.setItem('anima.conector', conector);
  if (ultima) localStorage.setItem('anima.ultimaCopia', ultima);
  Object.entries(dados).forEach(([k, v]) => { if (typeof v === 'string') localStorage.setItem(k, v); });
  if (chave || mpToken) {
    for (let i = 0; i < localStorage.length; i++) {
      const k = localStorage.key(i);
      if (!/^tarot\.cfg(@|$)/.test(k)) continue;
      try { const c = JSON.parse(localStorage.getItem(k)) || {}; if (chave && !c.chave) c.chave = chave; if (mpToken && !c.mpToken) c.mpToken = mpToken; localStorage.setItem(k, JSON.stringify(c)); } catch (e) { /* segue */ }
    }
  }
  localStorage.setItem('anima.restaurada', '1');
  falar('Cópia restaurada. Abrindo o app de novo.', true);
  setTimeout(() => { if (A.recarregar) A.recarregar(); else location.reload(); }, 1500);
};
// depois de recarregar
if (localStorage.getItem('anima.restaurada') === '1') {
  localStorage.removeItem('anima.restaurada');
  setTimeout(() => falar('A cópia de segurança foi restaurada. Tudo voltou como estava nela.'), 1500);
}

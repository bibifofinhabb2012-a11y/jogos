// xHamster: os resultados vêm prontos no estado da página (window.initials); o desenho na tela só aparece ao rolar,
// então ler o estado é mais seguro que ler os blocos. Se o estado sumir, tenta os blocos.
window.__extrair = function () {
  var C = window.__comum, base = C.base();
  if (C.idade()) { base.estado = 'idade'; return JSON.stringify(base); }
  function tempo(s) { s = Math.round(s || 0); var h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), ss = s % 60; return (h ? h + ':' + (m < 10 ? '0' : '') + m : m) + ':' + (ss < 10 ? '0' : '') + ss; }
  function vis(n) { if (!n) return ''; if (n >= 1e6) return (n / 1e6).toFixed(1).replace(/\.0$/, '') + 'M'; if (n >= 1e3) return Math.round(n / 1e3) + 'K'; return String(n); }
  var itens = [], vistos = {};
  var lista = ((window.initials || {}).searchResult || {}).videoThumbProps;
  if (lista && lista.length) {
    for (var i = 0; i < lista.length; i++) {
      var v = lista[i];
      if (!v || (v.videoType && v.videoType !== 'video') || !v.pageURL || vistos[v.id]) continue;
      vistos[v.id] = 1;
      itens.push({ k: String(v.id), t: C.limpa(v.title), d: tempo(v.duration), v: vis(v.views), n: '', u: v.pageURL });
    }
  } else {
    var blocos = document.querySelectorAll('[data-video-id][data-video-type="video"], [data-role="mobile-video-thumb"]');
    for (var j = 0; j < blocos.length; j++) {
      var b = blocos[j], k = b.getAttribute('data-video-id');
      var a = b.querySelector('a[href*="/videos/"]');
      if (!k || !a || vistos[k]) continue;
      vistos[k] = 1;
      var nome = b.querySelector('.mobile-video-thumb__name, a.video-thumb-info__name');
      var tm = b.querySelector('time, .time');
      var vv = b.querySelector('.video-thumb-views');
      itens.push({ k: k, t: C.limpa(nome ? nome.innerText : (a.getAttribute('title') || '')), d: C.limpa(tm ? tm.innerText : ''), v: C.limpa(vv ? vv.innerText : '').replace(/\s*views?/i, ''), n: '', u: a.href });
    }
  }
  return C.fim(base, itens, document.querySelector('a[rel="next"]') || itens.length >= 30);
};

// XVideos: lê a página de resultados.
window.__extrair = function () {
  var C = window.__comum, base = C.base();
  if (C.idade()) { base.estado = 'idade'; return JSON.stringify(base); }
  var blocos = document.querySelectorAll('div.thumb-block[data-eid]');
  var itens = [];
  for (var i = 0; i < blocos.length; i++) {
    var b = blocos[i];
    var a = b.querySelector('.thumb-under .title a, p.title a');
    if (!a) continue;
    var dur = b.querySelector('.metadata .duration');
    var meta = C.limpa((b.querySelector('.metadata') || {}).innerText);
    var mv = /([\d.,]+\s*[KM]?)\s*Views/i.exec(meta);
    itens.push({ k: b.getAttribute('data-eid'), t: C.limpa(a.getAttribute('title') || a.innerText), d: C.limpa(dur ? dur.innerText : ''), v: mv ? C.limpa(mv[1]) : '', n: '', u: a.href });
  }
  return C.fim(base, itens, document.querySelector('a.next-page, .pagination a.next'));
};

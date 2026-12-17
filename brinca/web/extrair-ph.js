// Pornhub: lê a página de resultados. Devolve JSON: estado "idade" | "carregando" | "vazio" | "ok".
window.__extrair = function () {
  var C = window.__comum, base = C.base();
  if (C.idade()) { base.estado = 'idade'; return JSON.stringify(base); }
  var lis = document.querySelectorAll('li.pcVideoListItem, li.videoBox, li[data-video-vkey]');
  var itens = [], vistos = {};
  for (var j = 0; j < lis.length; j++) {
    var li = lis[j];
    var a = li.querySelector('a[href*="viewkey"]');
    var k = li.getAttribute('data-video-vkey') || li.getAttribute('data-video-id');
    if (!k && a) { var m = /viewkey=([A-Za-z0-9]+)/.exec(a.href); if (m) k = m[1]; }
    if (!k || vistos[k]) continue;
    vistos[k] = 1;
    var tit = (a && (a.getAttribute('title') || a.innerText)) || '';
    var tl = li.querySelector('span.title a, .title a');
    if (tl) tit = tl.getAttribute('title') || tl.innerText || tit;
    var dur = li.querySelector('.duration, var.duration');
    var vis = li.querySelector('.views var, .views, .video-thumb-views');
    var nota = li.querySelector('.rating-container .value, .percent');
    itens.push({ k: k, t: C.limpa(tit), d: C.limpa(dur ? dur.innerText : ''), v: C.limpa(vis ? vis.innerText : '').replace(/\s*(views?|visualiza\S*)/i, ''), n: C.limpa(nota ? nota.innerText : ''),
                 u: location.origin + '/view_video.php?viewkey=' + k });
  }
  return C.fim(base, itens, document.querySelector('li.page_next a, a.orangeButton[rel=next], .page_next'));
};

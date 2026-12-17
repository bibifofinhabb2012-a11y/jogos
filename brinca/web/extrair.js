// Lê a página de resultados do site e devolve um JSON. Se o site mudar o layout, só este arquivo precisa mudar.
// Estados: "idade" (clicou no aviso de 18 anos), "carregando", "vazio", "ok".
window.__extrair = function () {
  function limpa(s) { return (s || '').replace(/\s+/g, ' ').trim(); }
  var base = { url: location.href, titulo: document.title, trecho: limpa(document.body ? document.body.innerText : '').slice(0, 300) };
  // aviso de maioridade: clica no botão de entrar
  var botoes = document.querySelectorAll('button, a, input[type=button]');
  for (var i = 0; i < botoes.length; i++) {
    var t = limpa(botoes[i].innerText || botoes[i].value);
    if (/^(i am|i'm) (18|over 18|at least 18)|^enter$|^eu tenho 18|^sou maior|^entrar$/i.test(t) && botoes[i].offsetParent !== null) {
      botoes[i].click(); base.estado = 'idade'; return JSON.stringify(base);
    }
  }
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
    var vis = li.querySelector('.views var, .views');
    var nota = li.querySelector('.rating-container .value, .percent');
    itens.push({ k: k, t: limpa(tit), d: limpa(dur ? dur.innerText : ''), v: limpa(vis ? vis.innerText : '').replace(/\s*(views?|visualiza\S*)/i, ''), n: limpa(nota ? nota.innerText : '') });
  }
  base.itens = itens;
  base.proxima = !!document.querySelector('li.page_next a, a.orangeButton[rel=next], .page_next');
  if (itens.length) { base.estado = 'ok'; return JSON.stringify(base); }
  if (/no results|nenhum resultado|0 videos/i.test(base.trecho) || document.readyState === 'complete') { base.estado = document.readyState === 'complete' ? 'vazio' : 'carregando'; return JSON.stringify(base); }
  base.estado = 'carregando';
  return JSON.stringify(base);
};

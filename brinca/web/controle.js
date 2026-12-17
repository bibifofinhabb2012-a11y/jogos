// Controla o <video> da página do site e conta o estado ao app (ponte "Brinca"). Se o site mudar, só este arquivo muda.
(function () {
  if (window.__b) return;
  function limpa(s) { return (s || '').replace(/\s+/g, ' ').trim(); }
  var b = window.__b = { esperado: false, ultimoAviso: 0 };
  function video() { return document.querySelector('video'); }
  function idade() {
    var botoes = document.querySelectorAll('button, a, input[type=button]');
    for (var i = 0; i < botoes.length; i++) {
      var t = limpa(botoes[i].innerText || botoes[i].value);
      if (/^(i am|i'm) (18|over 18|at least 18)|^enter$|^eu tenho 18|^sou maior|^entrar$/i.test(t) && botoes[i].offsetParent !== null) { botoes[i].click(); return true; }
    }
    return false;
  }
  b.cmd = function (c, x) {
    var v = video(); if (!v) return 'sem video';
    try {
      if (c === 'play') { b.esperado = true; var p = v.play(); if (p && p.catch) p.catch(function (e) { Brinca.log('play recusado: ' + e); }); }
      else if (c === 'pause') { b.esperado = false; v.pause(); }
      else if (c === 'seek') { v.currentTime = Math.max(0, Math.min((v.duration || 1e9) - 1, v.currentTime + x)); }
      else if (c === 'to') { v.currentTime = x; }
      else if (c === 'rate') { v.playbackRate = x; }
      else if (c === 'mute') { v.muted = !!x; }
    } catch (e) { Brinca.log('cmd ' + c + ': ' + e); return 'erro ' + e; }
    return 'ok';
  };
  var ligado = null;
  function ligar(v) {
    if (ligado === v) return; ligado = v;
    v.addEventListener('ended', function () { b.esperado = false; Brinca.acabou(); });
    v.addEventListener('pause', function () {
      // o Android pode pausar ao apagar a tela: se ainda queremos tocar, tenta de novo uma vez
      if (b.esperado && !v.ended && document.hidden && Date.now() - b.ultimoAviso > 1500) { b.ultimoAviso = Date.now(); try { v.play(); } catch (e) {} }
    });
  }
  function aviso() {
    idade();
    var v = video();
    var tit = limpa((document.querySelector('h1 .inlineFree, h1.title, h1') || {}).innerText) || document.title;
    if (!v) { Brinca.estado(JSON.stringify({ sem: true, titulo: tit, trecho: limpa(document.body ? document.body.innerText : '').slice(0, 200) })); return; }
    ligar(v);
    if (b.esperado && v.paused && !v.ended && v.readyState >= 2 && !document.hidden) { try { v.play(); } catch (e) {} }
    Brinca.estado(JSON.stringify({ sem: false, tocando: !v.paused && !v.ended, t: v.currentTime || 0, d: isFinite(v.duration) ? v.duration : 0, titulo: tit, taxa: v.playbackRate, pronto: v.readyState }));
  }
  setInterval(aviso, 1000);
  aviso();
})();

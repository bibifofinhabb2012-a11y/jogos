// Funções que todas as páginas escondidas usam. Se o aviso de maioridade de um site mudar, ajuste aqui.
window.__comum = {
  limpa: function (s) { return (s || '').replace(/\s+/g, ' ').trim(); },
  idade: function () {
    var botoes = document.querySelectorAll('button, a, input[type=button]');
    for (var i = 0; i < botoes.length; i++) {
      var t = window.__comum.limpa(botoes[i].innerText || botoes[i].value);
      if (/(^enter\b)|(\b(i am|i'm)\b.{0,16}\b18\b)|(^eu tenho 18)|(^sou maior)/i.test(t) && botoes[i].offsetParent !== null) { botoes[i].click(); return true; }
    }
    return false;
  },
  base: function () {
    return { url: location.href, titulo: document.title, trecho: window.__comum.limpa(document.body ? document.body.innerText : '').slice(0, 300) };
  },
  // junta o resultado: "ok" com itens, ou "vazio"/"carregando"
  fim: function (base, itens, proxima) {
    base.itens = itens; base.proxima = !!proxima;
    if (itens.length) base.estado = 'ok';
    else base.estado = document.readyState === 'complete' ? 'vazio' : 'carregando';
    return JSON.stringify(base);
  }
};

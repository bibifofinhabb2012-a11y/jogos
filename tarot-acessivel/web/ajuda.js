// Como usar em tópicos que abrem e fecham (versão 1.15): cada título vira um botão dentro do título,
// com "expandido" ou "recolhido" para o leitor de tela; o texto fica escondido até abrir.
(() => {
  const tela = $('tela-como');
  const titulos = Array.from(tela.querySelectorAll(':scope > h3'));
  const botoes = [];
  titulos.forEach((h, k) => {
    const corpo = document.createElement('div');
    corpo.className = 'topico-corpo'; corpo.id = 'topico-' + k; corpo.hidden = true;
    // tudo até o próximo título, sem a versão e o voltar
    let n = h.nextElementSibling;
    while (n && n.tagName !== 'H3' && n.id !== 'como-versao' && !n.classList.contains('voltar')) { const prox = n.nextElementSibling; corpo.appendChild(n); n = prox; }
    h.after(corpo);
    const b = document.createElement('button');
    b.type = 'button'; b.className = 'topico';
    b.setAttribute('aria-expanded', 'false'); b.setAttribute('aria-controls', corpo.id);
    b.textContent = h.textContent;
    h.textContent = ''; h.appendChild(b); h.classList.add('topico-titulo');
    b.onclick = () => abrir(b, b.getAttribute('aria-expanded') !== 'true');
    botoes.push(b);
  });
  function abrir(b, sim) {
    b.setAttribute('aria-expanded', String(sim));
    $(b.getAttribute('aria-controls')).hidden = !sim;
    atualizarTodos();
  }
  // abrir ou fechar todos de uma vez
  const todos = document.createElement('button');
  todos.type = 'button'; todos.id = 'como-todos';
  tela.querySelector('h2').after(todos);
  const dica = document.createElement('p');
  dica.className = 'ajuda'; dica.textContent = 'Toque num tópico para abrir; toque de novo para fechar.';
  todos.before(dica);
  function atualizarTodos() {
    const algumFechado = botoes.some((b) => b.getAttribute('aria-expanded') !== 'true');
    todos.textContent = algumFechado ? 'Abrir todos os tópicos' : 'Fechar todos os tópicos';
  }
  todos.onclick = () => {
    const abrirTodos = botoes.some((b) => b.getAttribute('aria-expanded') !== 'true');
    botoes.forEach((b) => abrir(b, abrirTodos));
    falar(abrirTodos ? 'Todos os tópicos abertos.' : 'Todos os tópicos fechados.');
  };
  atualizarTodos();
  // ao entrar em Como usar, tudo começa fechado
  const prepararAntes = PREPARAR.como;
  PREPARAR.como = () => { if (prepararAntes) prepararAntes(); botoes.forEach((b) => abrir(b, false)); };
})();

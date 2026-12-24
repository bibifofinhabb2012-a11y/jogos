// Como abrir cada app em um navegador sem janela. `rigido: true` = falha do teste derruba o fluxo; false = só relata.
// modo 'secoes': telas são <section> que se escondem (hidden). Usa a função `nav` do app se existir; senão alterna o hidden.
// `preparo` (opcional): código que roda na página antes de abrir as telas, para criar o estado que elas pedem.
// modo 'dinamico': uma área só (`raiz`) que o app refaz com `nav(nome)`; os nomes vêm de `nomes` (expressão avaliada na página).
module.exports = {
  'cena-falada': { nome: 'Linear Video', entrada: 'cena-falada/web/index.html', modo: 'secoes', seletor: 'section.tela', prefixo: 'tela-', nav: 'mostrar', preparo: "P = novoProjeto('Projeto de teste'); desenharAbas();", rigido: true },
  'estudio-subliminal': { nome: 'Estúdio Subliminal', entrada: 'estudio-subliminal/web/index.html', modo: 'secoes', seletor: 'section.tela', prefixo: 'tela-', nav: 'mostrar', rigido: true },
  'voz-inteira': { nome: 'Voz Inteira', entrada: 'voz-inteira/web/index.html', modo: 'secoes', seletor: 'section.tela', prefixo: 'tela-', nav: 'mostrar', rigido: true },
  'meu-bebe': { nome: 'Meu Bebê', entrada: 'meu-bebe/web/meu-bebe.html', modo: 'secoes', seletor: 'section.painel:not([id^=area-]), section.tela-cheia, section#jogo', prefixo: '', nav: null, rigido: false },
  'orfeu': { nome: 'Orfeu', entrada: 'orfeu/web/index.html', modo: 'dinamico', raiz: 'tela', nav: 'ir', nomes: 'Object.keys(TELAS)', rigido: true },
  'figurinhas': { nome: 'Figurinhas Acessíveis', entrada: 'figurinhas/web/index.html', modo: 'dinamico', raiz: 'tela', nav: 'ir', nomes: 'Object.keys(TELAS)', rigido: true },
  'radio-uv5r': { nome: 'Rádio Acessível', entrada: 'radio-uv5r/web/index.html', modo: 'secoes', seletor: 'section.tela', prefixo: 'tela-', nav: 'mostrar', rigido: true }
};

// Ânima 1.40: peças comuns das imagens de roda (Sinastria, Mapa astral, Cabala): símbolos, cores, letras e fundo estrelado.
// Os símbolos usam a fonte AnimaAstro (fontes/AnimaAstro.woff2, recorte da DejaVu Sans; licença em fontes/LICENCA-dejavu.txt).
// Carregado antes de mapa-roda.js e sinastria-roda.js. As funções de desenho que usam isto são assíncronas (esperam as letras).
'use strict';

const SNR_SIGNOS = ['♈', '♉', '♊', '♋', '♌', '♍', '♎', '♏', '♐', '♑', '♒', '♓'];
const SNR_GLIFOS = { sol: '☉', lua: '☽', mercurio: '☿', venus: '♀', marte: '♂', jupiter: '♃', saturno: '♄', urano: '♅', netuno: '♆', plutao: '♇', no: '☊', asc: 'Asc', mc: 'MC' };
const SNR_NOMES = ['Áries', 'Touro', 'Gêmeos', 'Câncer', 'Leão', 'Virgem', 'Libra', 'Escorpião', 'Sagitário', 'Capricórnio', 'Aquário', 'Peixes'];
const SNR_ROMANOS = ['I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X', 'XI', 'XII'];
const SNR_OURO = '#d4af37', SNR_PRATA = '#cfd6e6';
const SNR_DEZ = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'jupiter', 'saturno', 'urano', 'netuno', 'plutao'];

let snrFontesPronto = null;
/** Espera as letras (Cinzel, Cormorant Garamond e a dos glifos) para o canvas não desenhar com letra de reserva. */
function snrFontes() {
  if (!snrFontesPronto) {
    const pedir = ['700 40px Cinzel', '30px "Cormorant Garamond"', '40px AnimaAstro'].map((f) => (document.fonts ? document.fonts.load(f, 'Aa♈☉') : Promise.resolve()));
    snrFontesPronto = Promise.all(pedir).catch(() => {});
  }
  return snrFontesPronto;
}

const snrPontos = (r) => r.planetas.filter((p) => SNR_DEZ.indexOf(p.id) >= 0).concat(r.asc ? [r.asc, r.mc] : []);
function snrTexto(c, t, x, y, fonte, cor, al) { c.font = fonte; c.fillStyle = cor; c.textAlign = al || 'center'; c.textBaseline = 'middle'; c.fillText(t, x, y); }
function snrEstrelas(c, W, H, n) {
  let s = 7; const rnd = () => (s = (s * 16807) % 2147483647) / 2147483647;
  for (let i = 0; i < n; i++) { c.globalAlpha = 0.2 + rnd() * 0.7; c.fillStyle = '#fff'; c.beginPath(); c.arc(rnd() * W, rnd() * H, rnd() * 1.4 + 0.2, 0, 7); c.fill(); }
  c.globalAlpha = 1;
}
function snrFundo(c, W, H, roxo) {
  const g = c.createRadialGradient(W / 2, H / 2, 50, W / 2, H / 2, Math.max(W, H) * 0.75);
  g.addColorStop(0, roxo ? '#3a2466' : '#141a33'); g.addColorStop(1, roxo ? '#150d2b' : '#05070f');
  c.fillStyle = g; c.fillRect(0, 0, W, H); snrEstrelas(c, W, H, 420);
}

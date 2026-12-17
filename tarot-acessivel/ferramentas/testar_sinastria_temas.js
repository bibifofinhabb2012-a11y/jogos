// Teste da leitura por temas da sinastria: node tarot-acessivel/ferramentas/testar_sinastria_temas.js
const vm = require('vm'), fs = require('fs'), path = require('path');
const w = path.join(__dirname, '..', 'web');
const rodar = (f, extra) => vm.runInThisContext(fs.readFileSync(path.join(w, f), 'utf8') + (extra || ''), { filename: f });
['vendor/astronomy.browser.min.js', 'mapa-asteroides.js'].forEach((f) => rodar(f));
rodar('mapa-motor.js', '\nglobalThis.MP={mpCalcular};'); rodar('mapa-dados.js'); rodar('sinastria-motor.js', '\nglobalThis.SN={snCalcular};'); rodar('sinastria-dados.js');
globalThis.sntSignificado = () => 'Primeira frase. Segunda frase.';
rodar('sinastria-temas.js', '\nglobalThis.ST={stmCalcular};');
const { mpCalcular } = globalThis.MP, { snCalcular } = globalThis.SN, { stmCalcular } = globalThis.ST;
let falhas = 0;
const ok = (c, m) => { if (!c) { falhas++; console.log('FALHOU: ' + m); } };
const A = mpCalcular({ ano: 1990, mes: 5, dia: 14, hora: 10, min: 30, fuso: -3, lat: -23.55, lon: -46.63 });
const B = mpCalcular({ ano: 1992, mes: 11, dia: 3, hora: 21, min: 15, fuso: -2, lat: -22.9, lon: -43.2 });
const Bsem = mpCalcular({ ano: 1992, mes: 11, dia: 3, hora: null, fuso: -3 });
const NIVEIS = ['bom', 'misto', 'tenso', 'quieto'];
[[A, B], [A, A], [A, Bsem], [Bsem, Bsem]].forEach(([x, y], i) => {
  const r = stmCalcular(snCalcular(x, y), x, y, 'Alex', 'Dani');
  ok(r.temas.length === 7, 'sete temas no caso ' + i);
  ok(/Alex e Dani/.test(r.resumo), 'resumo com os nomes');
  r.temas.forEach((t) => {
    ok(NIVEIS.indexOf(t.nivel) >= 0, 'nível válido: ' + t.id);
    ok(t.titulo && t.rotulo && t.resumo && t.ajuda && t.detalhe.length >= 1, 'campos preenchidos: ' + t.id);
    ok(!/undefined|NaN|\[object/.test(JSON.stringify(t)), 'sem lixo no texto: ' + t.id + ' ' + JSON.stringify(t).slice(0, 80));
    ok(!/\d+ ?%/.test(JSON.stringify(t)), 'sem porcentagem: ' + t.id);
  });
});
// sem hora: o compromisso avisa
const sh = stmCalcular(snCalcular(A, Bsem), A, Bsem, 'Alex', 'Dani');
ok(sh.temas.find((t) => t.id === 'compromisso').rotulo === 'Sem a hora', 'compromisso sem hora');
// com hora nos dois: casas cruzadas aparecem no detalhe
const com = stmCalcular(snCalcular(A, B), A, B, 'Alex', 'Dani');
ok(com.temas.find((t) => t.id === 'compromisso').detalhe.join(' ').indexOf('casa') >= 0, 'compromisso fala de casas');
// mapa contra ele mesmo: mesma língua
const eu = stmCalcular(snCalcular(A, A), A, A, 'Alex', 'Dani');
ok(eu.temas.find((t) => t.id === 'completam').rotulo === 'Mesma língua', 'mesmo mapa = mesma língua');
console.log(com.temas.map((t) => t.titulo + ' | ' + t.rotulo + ' | ' + t.resumo).join('\n'));
console.log(falhas ? falhas + ' falha(s)' : 'tudo certo');
process.exit(falhas ? 1 : 0);

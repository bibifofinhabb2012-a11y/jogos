// Teste da sinastria: node tarot-acessivel/ferramentas/testar_sinastria.js
const vm = require('vm'), fs = require('fs'), path = require('path');
const w = path.join(__dirname, '..', 'web');
['vendor/astronomy.browser.min.js', 'mapa-asteroides.js'].forEach((f) => vm.runInThisContext(fs.readFileSync(path.join(w, f), 'utf8')));
vm.runInThisContext(fs.readFileSync(path.join(w, 'mapa-motor.js'), 'utf8') + '\nglobalThis.MP={mpCalcular,mpDif,mpNorm};');
vm.runInThisContext(fs.readFileSync(path.join(w, 'sinastria-motor.js'), 'utf8') + '\nglobalThis.SN={snCalcular,snMedio};');
const { mpCalcular, mpDif } = globalThis.MP, { snCalcular, snMedio } = globalThis.SN;
let falhas = 0;
const ok = (c, m) => { if (!c) { falhas++; console.log('FALHOU: ' + m); } };
const A = mpCalcular({ ano: 1989, mes: 6, dia: 21, hora: 9, min: 10, fuso: -3, lat: -30.03, lon: -51.23 });
const B = mpCalcular({ ano: 1992, mes: 11, dia: 3, hora: 18, min: 40, fuso: -2, lat: -23.55, lon: -46.63 });
const Bsem = mpCalcular({ ano: 1992, mes: 11, dia: 3, hora: null, fuso: -3 });
// 1. mapa contra ele mesmo: todo corpo faz conjunção exata com o próprio corpo; composto igual ao mapa
const eu = snCalcular(A, A);
['sol', 'lua', 'venus', 'marte', 'asc', 'mc'].forEach((id) => ok(eu.aspectos.some((x) => x.a === id && x.b === id && x.nome === 'conjunção' && x.desvio < 1e-9), 'conjunção própria ' + id));
eu.composto.forEach((x) => { const o = A.planetas.concat([A.asc, A.mc]).find((y) => y.id === x.id); ok(Math.abs(mpDif(x.lon, o.lon)) < 1e-9, 'composto de si mesmo ' + x.id); });
eu.casasAemB.forEach((c) => ok(c.casa === A.planetas.find((x) => x.id === c.id).casa, 'casa cruzada de si mesmo ' + c.id));
// 2. simetria: A com B e B com A têm os mesmos contatos (trocando os lados)
const ab = snCalcular(A, B), ba = snCalcular(B, A);
ok(ab.aspectos.length === ba.aspectos.length && ab.aspectos.length > 5, 'simetria na contagem: ' + ab.aspectos.length + ' e ' + ba.aspectos.length);
ok(ab.aspectos.every((x) => ba.aspectos.some((y) => y.a === x.b && y.b === x.a && y.nome === x.nome)), 'simetria dos pares');
ok(ab.resumo.fluxo + ab.resumo.tensao + ab.resumo.conjuncao === ab.resumo.total, 'resumo soma');
// 3. ordem: do mais importante ao menos
ok(ab.aspectos.every((x, i, v) => i === 0 || v[i - 1].peso > x.peso || (v[i - 1].peso === x.peso && v[i - 1].desvio <= x.desvio)), 'ordenação');
// 4. nenhum par só de geracionais
ok(ab.aspectos.every((x) => !(['urano', 'netuno', 'plutao'].includes(x.a) && ['urano', 'netuno', 'plutao'].includes(x.b))), 'sem pares geracionais');
// 5. elementos: dez corpos por pessoa
ab.elementos.forEach((e) => { ok(e.el.reduce((a, b) => a + b) === 10 && e.mo.reduce((a, b) => a + b) === 10, 'dez corpos nos elementos'); });
// 6. ponto médio pelo arco menor: 350 e 10 dão 0, não 180
ok(Math.abs(mpDif(snMedio(350, 10), 0)) < 1e-9 && Math.abs(mpDif(snMedio(10, 350), 0)) < 1e-9, 'ponto médio pelo arco menor');
ok(Math.abs(mpDif(snMedio(100, 200), 150)) < 1e-9, 'ponto médio simples');
// 7. sem hora de uma das pessoas: sem casas cruzadas, sem Ascendente composto, sem aspectos com Ascendente
const sh = snCalcular(A, Bsem);
ok(sh.casasAemB === null && sh.casasBemA === null, 'sem casas cruzadas sem hora');
ok(!sh.composto.some((x) => x.id === 'asc') && sh.aspectos.every((x) => x.b !== 'asc' && x.b !== 'mc'), 'sem ângulos de quem não tem hora');
console.log(ab.aspectos.slice(0, 6).map((x) => `${x.a}-${x.b} ${x.nome} ${x.desvio.toFixed(1)}`).join('\n'));
console.log(falhas ? falhas + ' falha(s)' : 'tudo certo');
process.exit(falhas ? 1 : 0);

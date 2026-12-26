// Gera dados-gerados.mjs a partir dos dados do app (baralhos, tiragens e runas), para o servidor não repetir nada.
'use strict';
const fs = require('fs'), path = require('path');
const ler = (n) => fs.readFileSync(path.join(__dirname, '..', 'web', n), 'utf8').replace(/^'use strict';$/m, '');
const runas = `
EMBUTIDOS.push(
  { id: 'runas', nome: 'Runas, Elder Futhark (24)', pasta: 'runas', prop: 400 / 600, cartas: () => RUNAS_ELDER.map((r) => ({ id: r[0], nome: r[1] + ', ' + r[2] })) },
  { id: 'runas-novo', nome: 'Runas, Futhark Mais Novo (16)', pasta: 'runas-novo', prop: 400 / 600, cartas: () => RUNAS_NOVO.map((r) => ({ id: r[0], nome: r[1] + ', ' + r[2] })) }
);
export { EMBUTIDOS, TIRAGENS, RUNAS_ELDER, RUNAS_NOVO };
`;
fs.writeFileSync(path.join(__dirname, 'dados-gerados.mjs'), '// Gerado por preparar.js. Não editar.\n' + ler('dados.js') + ler('runas-dados.js') + runas);

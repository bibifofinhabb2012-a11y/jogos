// Perfis pela linha de comando (usado pelo app do celular na primeira vez, e útil no computador).
//   node scripts/perfil.js modelos                 lista os modelos prontos
//   node scripts/perfil.js usar mago               aplica um modelo pronto
//   node scripts/perfil.js importar arquivo.json   aplica um perfil de um arquivo
//   node scripts/perfil.js exportar arquivo.json [--pix]
import fs from 'node:fs'
import path from 'node:path'
import { abrirBanco, arquivoBanco } from '../src/db.js'
import { aplicarPerfil, exportarPerfil, lerPerfil, modelo, modelos } from '../src/perfil.js'

const [acao, alvo, ...resto] = process.argv.slice(2)
const pastaDados = path.resolve(process.env.PASTA_DADOS || 'dados')
fs.mkdirSync(pastaDados, { recursive: true })

if (acao === 'modelos') {
  for (const m of modelos()) console.log(`${m.id}\t${m.nome}`)
  process.exit(0)
}
const banco = abrirBanco(arquivoBanco(pastaDados))
try {
  if (acao === 'usar') {
    const p = modelo(alvo || '')
    if (!p) throw new Error(`Modelo ${alvo} não existe. Veja: node scripts/perfil.js modelos`)
    aplicarPerfil(banco, p)
    console.log(`Perfil ${p.nome} aplicado.`)
  } else if (acao === 'importar') {
    const p = lerPerfil(fs.readFileSync(alvo, 'utf8'))
    aplicarPerfil(banco, p)
    console.log(`Perfil ${p.nome} aplicado.`)
  } else if (acao === 'exportar') {
    fs.writeFileSync(alvo, JSON.stringify(exportarPerfil(banco, { incluirPix: resto.includes('--pix') }), null, 2))
    console.log(`Perfil exportado em ${alvo}.`)
  } else {
    console.error('Uso: node scripts/perfil.js modelos | usar NOME | importar ARQUIVO | exportar ARQUIVO [--pix]')
    process.exit(1)
  }
} catch (e) {
  console.error(e.message)
  process.exit(1)
}

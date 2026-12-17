import path from 'node:path'
import pino from 'pino'
import { criarLoja } from './loja.js'
import { criarPonte } from './ponte.js'
import { criarServidor } from './servidor.js'

const pasta = process.env.PASTA_DADOS || './dados'
const porta = Number(process.env.PORTA) || 38160
const log = pino({ level: process.env.LOG || 'info' })
const loja = criarLoja({ arquivo: path.join(pasta, 'loja.json') })
const ponte = criarPonte({ pastaSessao: path.join(pasta, 'whatsapp-sessao'), loja, log })
const app = criarServidor({ ponte, loja, token: process.env.DOBI_TOKEN || '' })
app.listen(porta, '127.0.0.1', () => log.info({ porta }, 'ponte do WhatsApp no ar'))
ponte.conectar().catch(e => log.error({ err: e }, 'falha ao iniciar o WhatsApp'))
for (const s of ['SIGTERM', 'SIGINT']) process.on(s, () => { loja.gravar(); process.exit(0) })
process.on('unhandledRejection', e => log.error({ err: e }, 'erro não tratado'))

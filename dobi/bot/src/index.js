// O bot do WhatsApp do Dobi: liga a conexão Baileys ao servidor HTTP local que o app conversa.
// Roda no Node do Termux dentro do celular (ServicoBot.java), na porta que vem em PORTA (só 127.0.0.1).
//
// AVISO: a conexão com o WhatsApp é NÃO OFICIAL (Baileys) e PODE FAZER O WHATSAPP BLOQUEAR O NÚMERO.
// O app avisa a pessoa antes de parear. Precisa do WhatsApp oficial instalado para conectar o aparelho.
import { EventEmitter } from 'node:events'
import path from 'node:path'
import pino from 'pino'
import { criarWhatsapp } from './whatsapp.js'
import { criarServidor } from './servidor.js'

const PORTA = Number(process.env.PORTA || 38170)
const HOST = process.env.HOST || '127.0.0.1'
const DADOS = process.env.PASTA_DADOS || path.join(process.cwd(), 'dados')

const log = pino({ level: process.env.LOG || 'info' })
const bus = new EventEmitter()
bus.setMaxListeners(50)

const cliente = criarWhatsapp({
  pastaSessao: path.join(DADOS, 'wa-sessao'),
  log,
  emitir: (tipo, dados = {}) => bus.emit('evento', { tipo, ...dados })
})

const server = criarServidor({ cliente, bus, log })
server.listen(PORTA, HOST, () => log.info({ porta: PORTA }, 'Dobi WhatsApp de pé'))

cliente.iniciar().catch((e) => log.error({ err: e }, 'falha ao iniciar o WhatsApp'))

for (const sinal of ['SIGINT', 'SIGTERM']) {
  process.on(sinal, () => { try { server.close() } catch { /* nada */ } process.exit(0) })
}

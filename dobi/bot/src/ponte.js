// A ponte com o WhatsApp pela biblioteca Baileys (conexão NÃO OFICIAL: o programa entra como um "aparelho conectado",
// igual ao WhatsApp Web). Fere os termos do WhatsApp e pode fazer o número ser bloqueado; quem usa o Dobi assumiu o risco.
// Este arquivo é o único que conhece o Baileys; o resto trabalha com a loja (loja.js) e o texto (texto.js).
import fs from 'node:fs/promises'
import {
  makeWASocket, useMultiFileAuthState, DisconnectReason, Browsers, downloadMediaMessage,
  jidNormalizedUser, isJidGroup, generateMessageIDV2, fetchLatestBaileysVersion
} from 'baileys'
import { descrever, idApagado, ignorar, desembrulhar } from './texto.js'

const soDigitos = (s) => String(s || '').replace(/\D/g, '')
const esperar = (ms) => new Promise(r => setTimeout(r, ms))

export function criarPonte ({ pastaSessao, loja, log }) {
  const brutas = new Map()
  const guardarBruta = (m) => { if (m?.key?.id && /audio|ptt/i.test(JSON.stringify(Object.keys(m.message || {})))) { brutas.set(m.key.id, m); if (brutas.size > 200) brutas.delete(brutas.keys().next().value) } }
  const estado = { situacao: 'iniciando', codigo: null, numero: null }
  let sock = null
  let reconectando = false
  let falhas = 0
  let registrada = false

  const jidDaChave = (key) => {
    let jid = key.remoteJid || ''
    if (jid.endsWith('@lid') && key.remoteJidAlt) jid = key.remoteJidAlt
    return jid ? jidNormalizedUser(jid) : ''
  }
  const interessa = (jid) => jid && jid !== 'status@broadcast' && !jid.endsWith('@newsletter') && !jid.endsWith('@broadcast')

  function nomeDe (jid, push) {
    const c = loja.conversaDe(jid)
    return (c && c.nome) || push || ''
  }

  function tratar (m, tipoEvento) {
    if (!m?.message || !m.key) return
    const jid = jidDaChave(m.key)
    if (!interessa(jid)) return
    const apagado = idApagado(m.message)
    if (apagado) { loja.apagou(jid, apagado); return }
    if (ignorar(m.message)) return
    const d = descrever(m.message)
    if (!d) return
    guardarBruta(m)
    const minha = !!m.key.fromMe
    const grupo = isJidGroup(jid)
    if (!minha && !grupo && m.pushName && !loja.conversaDe(jid)?.nome) loja.conversa(jid, { nome: m.pushName })
    else loja.conversa(jid, { grupo })
    const autor = grupo && !minha ? (m.pushName || soDigitos(m.key.participant || '')) : (minha ? '' : (m.pushName || ''))
    const quando = (Number(m.messageTimestamp?.toString?.() ?? m.messageTimestamp) || Math.floor(Date.now() / 1000)) * 1000
    loja.adicionar(jid, { chaveId: m.key.id, minha, autor, texto: d.texto, tipo: d.tipo, quando })
    log.info({ tipoEvento, tipo: d.tipo, minha }, 'mensagem anotada')
  }

  function registrarContatos (lista) {
    for (const c of lista || []) {
      const jid = c.id ? jidNormalizedUser(c.id) : ''
      const nome = c.name || c.notify || c.verifiedName
      if (interessa(jid) && nome && !jid.endsWith('@g.us')) loja.conversa(jid, { nome })
    }
  }

  async function conectar () {
    reconectando = false
    const { state, saveCreds } = await useMultiFileAuthState(pastaSessao)
    registrada = !!state.creds.registered
    let version
    try { ({ version } = await fetchLatestBaileysVersion()) } catch { /* usa a versão embutida */ }
    sock = makeWASocket({
      auth: state,
      version,
      logger: log.child({ modulo: 'baileys' }, { level: 'error' }),
      browser: Browsers.ubuntu('Chrome'),
      markOnlineOnConnect: false,
      syncFullHistory: false
    })
    sock.ev.on('creds.update', saveCreds)
    sock.ev.on('connection.update', aoMudarConexao)
    sock.ev.on('messages.upsert', ({ messages, type }) => {
      for (const m of messages) { try { tratar(m, type) } catch (e) { log.error({ err: e }, 'falha ao tratar mensagem') } }
    })
    sock.ev.on('contacts.upsert', registrarContatos)
    sock.ev.on('contacts.update', registrarContatos)
    sock.ev.on('messaging-history.set', ({ contacts, messages }) => {
      registrarContatos(contacts)
      for (const m of messages || []) { try { tratar(m, 'historico') } catch { /* uma mensagem ruim não derruba o resto */ } }
    })
    sock.ev.on('chats.upsert', (chats) => {
      for (const ch of chats || []) {
        const jid = ch.id ? jidNormalizedUser(ch.id) : ''
        if (interessa(jid) && (ch.name || ch.displayName)) loja.conversa(jid, { nome: ch.name || ch.displayName, grupo: isJidGroup(jid) })
      }
    })
    if (!registrada) estado.situacao = 'sem_conta'
  }

  async function aoMudarConexao ({ connection, lastDisconnect, qr }) {
    if (qr && !registrada) {
      // sem conta: espera a pessoa pedir o código de pareamento (por número de telefone, que não exige ver a tela)
      if (estado.situacao !== 'aguardando_pareamento') estado.situacao = 'sem_conta'
      estado.qrPronto = true
    }
    if (connection === 'open') {
      estado.situacao = 'conectado'
      estado.codigo = null
      estado.numero = soDigitos(sock.user.id.split(':')[0].split('@')[0])
      registrada = true
      falhas = 0
      log.info({ numero: estado.numero }, 'WhatsApp conectado')
    }
    if (connection === 'close' && !reconectando) {
      reconectando = true
      const codigo = lastDisconnect?.error?.output?.statusCode
      if (codigo === DisconnectReason.loggedOut) {
        log.warn('O WhatsApp desconectou este aparelho. Será preciso conectar de novo.')
        estado.situacao = 'desconectado'
        estado.numero = null
        await fs.rm(pastaSessao, { recursive: true, force: true })
        registrada = false
      } else if (estado.situacao !== 'aguardando_pareamento') {
        estado.situacao = 'reconectando'
      }
      const espera = Math.min(60000, 3000 * 2 ** falhas++)
      log.warn({ codigo, espera }, 'conexão caiu, tentando de novo')
      setTimeout(() => conectar().catch(e => log.error({ err: e }, 'falha ao reconectar')), espera)
    }
  }

  /** Pede o código de pareamento (8 letras) para o número. A pessoa digita no WhatsApp oficial, em Aparelhos conectados. */
  async function parear (telefone) {
    const numero = soDigitos(telefone)
    if (numero.length < 10) throw new Error('Digite o número com o código do país e o DDD, por exemplo 5511999999999.')
    if (registrada || estado.situacao === 'conectado') throw new Error('Este aparelho já está conectado ao WhatsApp.')
    for (let i = 0; i < 40 && !(sock && estado.qrPronto); i++) await esperar(500) // o servidor do WhatsApp só aceita depois de avisar
    if (!sock) throw new Error('A conexão com o WhatsApp ainda não abriu. Tente de novo em alguns segundos.')
    const codigo = await sock.requestPairingCode(numero)
    estado.situacao = 'aguardando_pareamento'
    estado.codigo = codigo
    return codigo
  }

  async function mandar (jid, conteudo) {
    if (!sock || estado.situacao !== 'conectado') throw new Error('O WhatsApp não está conectado.')
    const id = generateMessageIDV2(sock.user?.id)
    return await sock.sendMessage(jid, conteudo, { messageId: id })
  }

  async function enviarTexto (jid, texto) {
    const enviada = await mandar(jid, { text: texto })
    loja.adicionar(jid, { chaveId: enviada?.key?.id, minha: true, texto, tipo: 'texto', quando: Date.now() })
  }

  async function enviarAudio (jid, ogg, segundos) {
    const conteudo = { audio: ogg, ptt: true, mimetype: 'audio/ogg; codecs=opus' }
    if (segundos) conteudo.seconds = segundos
    const enviada = await mandar(jid, conteudo)
    loja.adicionar(jid, { chaveId: enviada?.key?.id, minha: true, texto: `nota de voz${segundos ? ', ' + segundos + ' segundos' : ''}`, tipo: 'audio', quando: Date.now() })
  }

  /** Baixa a mídia de uma mensagem guardada (nota de voz recebida). Precisa da mensagem inteira, que a loja guarda em memória curta. */
  async function baixarMidia (chaveId) {
    const m = brutas.get(chaveId)
    if (!m) throw new Error('Esta mídia não está mais disponível.')
    return await downloadMediaMessage(m, 'buffer', {}, { logger: log, reuploadRequest: sock.updateMediaMessage })
  }

  return {
    estado, conectar, parear, enviarTexto, enviarAudio, baixarMidia, guardarBruta, tratar,
    sair: async () => { try { await sock?.logout() } catch { /* já caiu */ } await fs.rm(pastaSessao, { recursive: true, force: true }); registrada = false; estado.situacao = 'desconectado' },
    desembrulhar
  }
}

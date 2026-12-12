// Ligação com o WhatsApp pela biblioteca Baileys (conexão NÃO OFICIAL: o Dobi entra como um
// "aparelho conectado", igual ao WhatsApp Web). ISTO FERE OS TERMOS DO WHATSAPP E PODE DERRUBAR O NÚMERO.
// O app avisa a pessoa antes de conectar. Precisa do WhatsApp oficial instalado para parear (aparelho conectado).
//
// Aqui o Dobi é um CLIENTE PESSOAL (lê e responde as SUAS conversas), diferente do Atendente (bot de atendimento).
// Por isso inclui grupos e guarda as conversas/mensagens recentes para as telas acessíveis.
import fs from 'node:fs/promises'
import {
  makeWASocket, useMultiFileAuthState, DisconnectReason, Browsers,
  normalizeMessageContent, getContentType, jidNormalizedUser, isJidGroup,
  generateMessageIDV2, fetchLatestBaileysVersion
} from 'baileys'
import { soDigitos, formatarCodigo, textoDaMensagem } from './util.js'

const MAX_CONVERSAS = 200
const MAX_MENSAGENS = 50 // por conversa, na memória

export function criarWhatsapp ({ pastaSessao, log, emitir }) {
  const estado = { situacao: 'iniciando', numero: null, codigo: null }
  let sock = null
  let numeroPendente = null
  let linkDisponivel = false   // o WhatsApp está pronto para parear (veio um qr)
  let pediuCodigo = false
  let reconectando = false
  let falhas = 0

  const chats = new Map()      // jid -> { id, nome, grupo, ultima, naoLidas, quando }
  const mensagens = new Map()  // jid -> [ { id, minha, autor, texto, quando, apagada } ]
  const contatos = new Map()   // jid -> nome
  const vistas = new Set()

  const avisarConversas = debounce(() => emitir('conversas', { conversas: listaConversas() }), 400)

  function nomeDe (jid) {
    return contatos.get(jid) || chats.get(jid)?.nome || jid.split('@')[0]
  }

  function guardarChat (jid, dados = {}) {
    if (!jid) return
    const grupo = isJidGroup(jid)
    const c = chats.get(jid) || { id: jid, grupo, naoLidas: 0, ultima: '', quando: 0 }
    if (dados.nome) c.nome = dados.nome
    if (!c.nome) c.nome = nomeDe(jid)
    if (dados.ultima != null) c.ultima = dados.ultima
    if (dados.quando) c.quando = Math.max(c.quando, dados.quando)
    if (dados.naoLidas != null) c.naoLidas = dados.naoLidas
    chats.set(jid, c)
    if (chats.size > MAX_CONVERSAS) {
      const maisAntigo = [...chats.values()].sort((a, b) => a.quando - b.quando)[0]
      if (maisAntigo) { chats.delete(maisAntigo.id); mensagens.delete(maisAntigo.id) }
    }
    avisarConversas()
  }

  function guardarMensagem (jid, msg, { avisar = true } = {}) {
    const lista = mensagens.get(jid) || []
    if (msg.id && lista.some(x => x.id === msg.id)) return
    lista.push(msg)
    while (lista.length > MAX_MENSAGENS) lista.shift()
    mensagens.set(jid, lista)
    const c = chats.get(jid)
    guardarChat(jid, { ultima: msg.texto, quando: msg.quando, naoLidas: (!msg.minha && avisar ? (c?.naoLidas || 0) + 1 : c?.naoLidas) })
    if (avisar) emitir('mensagem', { conversa: chats.get(jid), mensagem: msg })
  }

  function listaConversas () {
    return [...chats.values()]
      .sort((a, b) => b.quando - a.quando)
      .map(c => ({ id: c.id, nome: c.nome || nomeDe(c.id), grupo: !!c.grupo, ultima: c.ultima || '', naoLidas: c.naoLidas || 0 }))
  }

  function registrarContatos (lista) {
    if (!Array.isArray(lista)) return
    for (const c of lista) {
      if (!c?.id) continue
      const nome = c.name || c.notify || c.verifiedName
      if (nome) contatos.set(jidNormalizedUser(c.id), nome)
    }
    avisarConversas()
  }

  const eu = () => [sock?.user?.id, sock?.user?.lid].filter(Boolean).map(j => jidNormalizedUser(j))

  async function conectar () {
    reconectando = false
    const { state, saveCreds } = await useMultiFileAuthState(pastaSessao)
    let version
    try { ({ version } = await fetchLatestBaileysVersion()) } catch { /* usa a embutida */ }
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
    sock.ev.on('messaging-history.set', ({ chats: cs, contacts, messages }) => {
      registrarContatos(contacts)
      if (Array.isArray(cs)) for (const c of cs) guardarChat(jidNormalizedUser(c.id), { nome: c.name, quando: Number(c.conversationTimestamp || 0) * 1000, naoLidas: c.unreadCount || 0 })
      if (Array.isArray(messages)) for (const m of messages) anotar(m, 'history')
    })
    sock.ev.on('chats.upsert', (cs) => { for (const c of cs) guardarChat(jidNormalizedUser(c.id), { nome: c.name, quando: Number(c.conversationTimestamp || 0) * 1000, naoLidas: c.unreadCount || 0 }) })
    sock.ev.on('chats.update', (cs) => { for (const c of cs) if (c.id) guardarChat(jidNormalizedUser(c.id), { quando: Number(c.conversationTimestamp || 0) * 1000, naoLidas: c.unreadCount }) })
    sock.ev.on('contacts.upsert', registrarContatos)
    sock.ev.on('contacts.update', registrarContatos)
    sock.ev.on('messages.upsert', ({ messages, type }) => {
      for (const m of messages) { try { anotar(m, type) } catch (e) { log.error({ err: e }, 'falha ao anotar') } }
    })
    sock.ev.on('messages.update', (updates) => {
      for (const u of updates) {
        // apagada (revoke) pode chegar aqui como update com message nulo
        if (u.update && (u.update.message === null || u.update.messageStubType)) marcarApagada(u.key)
      }
    })
  }

  async function aoMudarConexao ({ connection, lastDisconnect, qr }) {
    if (qr) {
      linkDisponivel = true
      if (numeroPendente) { pedirCodigo().catch(e => log.warn({ err: e }, 'pedir código')) }
      else mudar('precisa_numero')
    }
    if (connection === 'connecting') { if (estado.situacao === 'iniciando') mudar('conectando') }
    if (connection === 'open') {
      linkDisponivel = false; pediuCodigo = false; falhas = 0
      estado.numero = soDigitos(sock.user?.id?.split(':')[0]?.split('@')[0] || '')
      estado.codigo = null
      mudar('conectado')
    }
    if (connection === 'close' && !reconectando) {
      reconectando = true
      const codigo = lastDisconnect?.error?.output?.statusCode
      if (codigo === DisconnectReason.loggedOut) {
        estado.numero = null; estado.codigo = null; linkDisponivel = false; pediuCodigo = false
        await fs.rm(pastaSessao, { recursive: true, force: true }).catch(() => {})
        mudar('desconectado')
      } else {
        mudar('reconectando')
      }
      const espera = Math.min(60000, 3000 * 2 ** falhas++)
      setTimeout(() => conectar().catch(e => log.error({ err: e }, 'reconectar')), espera)
    }
  }

  async function pedirCodigo () {
    if (!sock || !numeroPendente || pediuCodigo) return
    pediuCodigo = true
    const bruto = await sock.requestPairingCode(soDigitos(numeroPendente))
    estado.codigo = formatarCodigo(bruto)
    mudar('parear')
  }

  function anotar (m, tipoEvento) {
    const k = m.key
    if (!k?.remoteJid || !m.message || !k.id) return
    const conteudo = normalizeMessageContent(m.message)
    const tipo = getContentType(conteudo)
    if (!tipo) return
    // apagar (revoke): referencia a mensagem apagada
    if (tipo === 'protocolMessage') {
      const pm = conteudo.protocolMessage
      if (pm && pm.type === 0 && pm.key) marcarApagada(pm.key)
      return
    }
    if (['reactionMessage', 'senderKeyDistributionMessage', 'messageContextInfo', 'pollUpdateMessage'].includes(tipo)) return
    if (vistas.has(k.id)) return
    vistas.add(k.id); if (vistas.size > 8000) vistas.delete(vistas.values().next().value)

    const remoto = k.remoteJid
    if (remoto.endsWith('@broadcast') || remoto.endsWith('@newsletter')) return
    const jid = jidNormalizedUser(remoto.endsWith('@lid') && k.remoteJidAlt ? k.remoteJidAlt : remoto)
    const grupoJid = isJidGroup(remoto) ? remoto : jid
    const texto = textoDaMensagem(conteudo, tipo)
    const quando = Number(m.messageTimestamp || 0) * 1000 || Date.now()
    const ehHistorico = tipoEvento === 'history'
    const autor = isJidGroup(remoto) ? (m.pushName || (k.participant ? nomeDe(jidNormalizedUser(k.participant)) : '')) : (k.fromMe ? '' : (m.pushName || ''))
    if (m.pushName && !isJidGroup(remoto) && !k.fromMe) contatos.set(jid, contatos.get(jid) || m.pushName)
    const msg = { id: k.id, minha: !!k.fromMe, autor, texto, quando, apagada: false }
    guardarMensagem(grupoJid, msg, { avisar: !ehHistorico && tipoEvento === 'notify' })
  }

  function marcarApagada (key) {
    if (!key?.remoteJid || !key.id) return
    const jid = jidNormalizedUser(key.remoteJid.endsWith('@lid') && key.remoteJidAlt ? key.remoteJidAlt : key.remoteJid)
    const alvo = isJidGroup(key.remoteJid) ? key.remoteJid : jid
    const lista = mensagens.get(alvo)
    if (!lista) return
    const m = lista.find(x => x.id === key.id)
    if (m && !m.apagada) {
      m.apagada = true // anti-apagar: não tiramos da lista, marcamos (a pessoa ainda ouve o que foi apagado)
      emitir('apagada', { jid: alvo, id: key.id })
      emitir('mensagem', { conversa: chats.get(alvo), mensagem: m })
    }
  }

  function mudar (situacao) {
    estado.situacao = situacao
    emitir('estado', snapshot())
  }

  function snapshot () {
    return { estado: estado.situacao, numero: estado.numero, codigo: estado.codigo, conectado: estado.situacao === 'conectado' }
  }

  return {
    estado: snapshot,
    conversas: listaConversas,
    mensagens: (jid) => (mensagens.get(jid) || []).slice(),
    async iniciar () { await conectar() },
    async definirNumero (n) {
      numeroPendente = soDigitos(n)
      if (!sock) await conectar()
      if (linkDisponivel) await pedirCodigo()
      return snapshot()
    },
    async enviar (jid, texto) {
      if (!sock || estado.situacao !== 'conectado') throw new Error('WhatsApp desconectado')
      const id = generateMessageIDV2(sock.user?.id)
      vistas.add(id)
      await sock.sendMessage(jid, { text: texto }, { messageId: id })
      guardarMensagem(jid, { id, minha: true, autor: '', texto, quando: Date.now(), apagada: false }, { avisar: false })
      return { ok: true }
    },
    async sair () {
      try { await sock?.logout() } catch { /* nada */ }
      await fs.rm(pastaSessao, { recursive: true, force: true }).catch(() => {})
      estado.numero = null; estado.codigo = null; mudar('precisa_numero')
    }
  }
}

function debounce (fn, ms) {
  let t = null
  return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms) }
}

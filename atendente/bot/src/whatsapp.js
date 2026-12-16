// Ligação com o WhatsApp do Mago pela biblioteca Baileys (conexão não oficial,
// o programa entra como um "aparelho conectado", igual ao WhatsApp Web).
import fs from 'node:fs/promises'
import QRCode from 'qrcode'
import {
  makeWASocket, useMultiFileAuthState, DisconnectReason, Browsers, downloadMediaMessage,
  normalizeMessageContent, getContentType, jidNormalizedUser, isJidGroup, generateMessageIDV2,
  fetchLatestBaileysVersion
} from 'baileys'
import { soDigitos, avisoApp } from './util.js'

const IGNORAR_TIPOS = new Set(['protocolMessage', 'reactionMessage', 'senderKeyDistributionMessage',
  'pollUpdateMessage', 'messageContextInfo', 'editedMessage', 'keepInChatMessage', 'pinInChatMessage'])
const DEZ_MINUTOS = 10 * 60

const esperar = (ms) => new Promise(r => setTimeout(r, ms))

function lembrar (conjunto, valor, max = 5000) {
  conjunto.add(valor)
  if (conjunto.size > max) conjunto.delete(conjunto.values().next().value)
}

export function criarWhatsapp ({ pastaSessao, banco, log }) {
  const estado = { situacao: 'iniciando', qr: null, numero: null }
  let sock = null
  let assistente = null
  let situacoes = null
  const chamadas = new Map() // id da chamada -> { jid, video, atendida }
  let reconectando = false
  let falhas = 0
  let recebidas = 0 // quantas mensagens recebidas o bot viu desde que ligou (para o diagnóstico do áudio)
  const enviadasPeloAssistente = new Set()
  const jaVistas = new Set()
  const cacheJid = new Map()
  // Os contatos e a última mensagem de cada um ficam no BANCO (banco.contatos), não só na memória, para a Ágata achar
  // a conversa do áudio mesmo depois de o bot reiniciar (instalar um APK novo reinicia o bot e zeraria a memória).
  function normalizarNome (s) {
    return String(s || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '')
      .replace(/[^a-z0-9 ]/g, ' ').replace(/\s+/g, ' ').trim()
  }
  function jidBom (jid) {
    try {
      const j = jidNormalizedUser(jid)
      if (isJidGroup(j) || j.endsWith('@broadcast') || j.endsWith('@newsletter')) return null
      return j
    } catch { return null }
  }
  function lembrarContato (jid, { nomeSalvo, pushName, texto, quando } = {}) {
    const j = jidBom(jid)
    if (!j) return
    try { banco.tocarContato(j, { nomeSalvo, pushName, texto, quando }) } catch (e) { log.warn({ err: e }, 'não guardei o contato') }
  }
  function registrarContatos (lista) {
    if (!Array.isArray(lista)) return
    for (const c of lista) {
      if (!c?.id) continue
      lembrarContato(c.id, { nomeSalvo: c.name || c.verifiedName || '', pushName: c.notify || '' })
    }
  }

  function contatosConhecidos () {
    try { return banco.contatosRecentes ? banco.contatosRecentes(2000) : [] } catch { return [] }
  }

  // Acha o jid da conversa para onde mandar o áudio da Ágata. Como o Atendente está na mesma conta e recebeu a mesma
  // mensagem que gerou a notificação do Lançador, o jeito mais certeiro é casar pela MENSAGEM que chegou ('dica');
  // depois, pelo NOME (nome salvo na agenda, nome do WhatsApp e clientes do atendimento); e, por último, pela
  // conversa que recebeu algo agora há pouco (a mensagem que está sendo respondida). Devolve o jid ou null.
  function resolverPorNome (nome, dica) {
    const agora = Date.now()
    const conhecidos = contatosConhecidos() // já vêm do mais recente para o mais antigo
    // 1) pela mensagem recebida (a dica)
    const d = normalizarNome(dica)
    if (d && d.length >= 2) {
      for (const c of conhecidos) {
        const t = normalizarNome(c.ultimo_texto)
        if (!t) continue
        if (t === d || (t.length >= 4 && d.length >= 4 && (t.includes(d) || d.includes(t)))) return c.jid
      }
    }
    // 2) pelo nome
    const alvo = normalizarNome(nome)
    if (alvo) {
      const candidatos = []
      const pontuar = (texto) => {
        const n = normalizarNome(texto)
        if (!n) return 0
        if (n === alvo) return 3
        if (n.startsWith(alvo + ' ') || alvo.startsWith(n + ' ')) return 2
        if (n.includes(alvo) || alvo.includes(n)) return 1
        return 0
      }
      for (const c of conhecidos) {
        const pontos = Math.max(pontuar(c.nome_salvo), pontuar(c.push_name))
        if (pontos) candidatos.push({ jid: c.jid, pontos, visto: c.visto_em || 0 })
      }
      try {
        for (const cl of (banco.clientesRecentes ? banco.clientesRecentes(500) : [])) {
          const pontos = pontuar(cl.nome_whatsapp)
          if (pontos) candidatos.push({ jid: cl.jid, pontos, visto: cl.visto_em || 0 })
        }
      } catch { /* sem o método: tudo bem */ }
      if (candidatos.length) {
        candidatos.sort((a, b) => b.pontos - a.pontos || b.visto - a.visto)
        return candidatos[0].jid
      }
    }
    // 3) a conversa que recebeu mensagem nos últimos 10 minutos (é o que está sendo respondido agora)
    if (conhecidos.length && agora - (conhecidos[0].visto_em || 0) <= 10 * 60 * 1000) return conhecidos[0].jid
    return null
  }

  // Para a mensagem de erro do áudio dizer o que o Atendente conhece (se for tudo zero, ele não está vendo as
  // mensagens: conta de WhatsApp diferente, ou ninguém mandou mensagem ainda).
  function diagnostico () {
    const agora = Date.now()
    const conhecidos = contatosConhecidos()
    const recentes10min = conhecidos.filter(c => agora - (c.visto_em || 0) <= 10 * 60 * 1000).length
    let clientes = 0
    try { clientes = (banco.clientesRecentes ? banco.clientesRecentes(500) : []).length } catch { clientes = 0 }
    return { recentes: conhecidos.length, recentes10min, contatos: conhecidos.length, clientes, recebidas, conectado: estado.situacao === 'conectado' }
  }

  const eu = () => [sock?.user?.id, sock?.user?.lid].filter(Boolean).map(j => jidNormalizedUser(j))
  const meuJid = () => jidNormalizedUser(sock.user.id)

  async function conectar () {
    reconectando = false
    const { state, saveCreds } = await useMultiFileAuthState(pastaSessao)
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
    sock.ev.on('messages.upsert', async ({ messages, type }) => {
      // Fica no registro para diagnosticar o áudio da Ágata: mostra se o Atendente recebe mesmo as mensagens.
      log.info({ tipo: type, quantas: messages?.length || 0 }, 'chegou messages.upsert')
      for (const m of messages) {
        try { await tratar(m, type) } catch (e) { log.error({ err: e }, 'falha ao tratar mensagem') }
      }
    })
    // nomes dos contatos (para a Ágata achar a conversa pelo nome ao mandar áudio pelo Atendente)
    sock.ev.on('contacts.upsert', registrarContatos)
    sock.ev.on('contacts.update', registrarContatos)
    sock.ev.on('messaging-history.set', ({ contacts }) => registrarContatos(contacts))
    // Chamadas que chegam: se ninguém atendeu, as situações respondem e guardam o recado ("ligou e não foi atendido").
    sock.ev.on('call', async (lista) => {
      for (const c of lista || []) {
        try { await tratarChamada(c) } catch (e) { log.error({ err: e }, 'falha ao tratar chamada') }
      }
    })
  }

  async function tratarChamada (c) {
    if (!c?.id) return
    if (c.status === 'offer') {
      if (c.isGroup || c.groupJid) return
      const remoto = c.callerPn || c.chatId || c.from
      const jid = jidBom(remoto?.endsWith?.('@lid') && c.callerPn ? c.callerPn : remoto)
      if (!jid || eu().includes(jid)) return
      chamadas.set(c.id, { jid, video: !!c.isVideo, atendida: false, em: Date.now() })
      if (chamadas.size > 200) chamadas.delete(chamadas.keys().next().value)
      log.info({ jid, video: !!c.isVideo }, 'chamada recebida')
      return
    }
    const x = chamadas.get(c.id)
    if (!x) return
    if (c.status === 'accept') { x.atendida = true; return }
    if ((c.status === 'timeout' || c.status === 'reject' || c.status === 'terminate') && !x.atendida && !x.tratada) {
      x.tratada = true
      // outro aparelho seu pode ter atendido: espera um instante pelo "accept" antes de dizer que ficou sem resposta
      await esperar(2500)
      if (x.atendida || !situacoes) return
      await situacoes.aoChamadaPerdida({ jid: x.jid, video: x.video })
    }
  }

  async function aoMudarConexao ({ connection, lastDisconnect, qr }) {
    if (qr) {
      estado.situacao = 'aguardando_pareamento'
      estado.qr = qr
      falhas = 0
      log.info('WhatsApp aguardando conexão. Leia o QR abaixo ou peça o código de pareamento no painel.')
      console.log(await QRCode.toString(qr, { type: 'terminal', small: true }))
    }
    if (connection === 'open') {
      estado.situacao = 'conectado'
      estado.qr = null
      estado.numero = soDigitos(sock.user.id.split(':')[0].split('@')[0])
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
        avisoApp('WhatsApp desconectado', 'O WhatsApp desconectou o Atendente. Abra o Atendente para conectar de novo.', { tipo: 'desconectado' })
        await fs.rm(pastaSessao, { recursive: true, force: true })
      } else {
        estado.situacao = 'reconectando'
      }
      // Espera cada vez mais entre tentativas (3s, 6s, 12s... até 1 minuto) para não insistir demais.
      const espera = Math.min(60000, 3000 * 2 ** falhas++)
      if (estado.situacao === 'reconectando') log.warn({ codigo, espera }, 'conexão caiu, tentando de novo')
      setTimeout(() => conectar().catch(e => log.error({ err: e }, 'falha ao reconectar')), espera)
    }
  }

  async function jidDoTelefone (telefone) {
    const d = soDigitos(telefone)
    if (!d) return null
    if (cacheJid.has(d)) return cacheJid.get(d)
    let jid = null
    try {
      const [r] = await sock.onWhatsApp(d)
      if (r?.exists) jid = jidNormalizedUser(r.jid)
    } catch (e) { log.warn({ err: e }, 'não consegui consultar o número') }
    if (jid) cacheJid.set(d, jid)
    return jid
  }

  // Para onde vão os avisos de pedido: o número de aviso, se houver, ou a conversa do Mago consigo mesmo.
  async function destinoMago () {
    const aviso = banco.ajuste('aviso_numero')
    if (aviso) {
      const jid = await jidDoTelefone(aviso)
      if (jid) return jid
      log.warn('número de aviso não encontrado no WhatsApp; usando a conversa do Mago consigo mesmo')
    }
    return meuJid()
  }

  async function mandar (jid, conteudo) {
    if (!sock || estado.situacao !== 'conectado') throw new Error('WhatsApp desconectado')
    const id = generateMessageIDV2(sock.user?.id)
    lembrar(enviadasPeloAssistente, id)
    return await sock.sendMessage(jid, conteudo, { messageId: id })
  }

  async function digitando (jid, texto, presenca = 'composing') {
    if (eu().includes(jid)) return
    try { await sock.sendPresenceUpdate(presenca, jid) } catch { /* sem importância */ }
    await esperar(Math.min(2000, 500 + texto.length * 10))
  }

  function conteudoArquivo ({ caminho, mimetype, legenda }) {
    if (/^image\//.test(mimetype)) return { image: { url: caminho }, mimetype, caption: legenda }
    return { document: { url: caminho }, mimetype, fileName: caminho.split('/').pop(), caption: legenda }
  }

  const envio = {
    async enviarTexto (jid, texto) {
      await digitando(jid, texto)
      await mandar(jid, { text: texto })
    },
    enviarArquivo: (jid, arq) => mandar(jid, conteudoArquivo(arq)),
    enviarTextoMago: async (texto) => mandar(await destinoMago(), { text: texto }),
    enviarArquivoMago: async (arq) => mandar(await destinoMago(), conteudoArquivo(arq)),
    // Mensagem de voz (o "áudio" do WhatsApp, com a bolinha): recebe OGG/Opus pronto (a Ágata fez no Lançador).
    // Depois de enviar, confere baixando a própria mídia de volta do servidor do WhatsApp: se não baixar, o
    // problema é o envio/armazenamento (não chegou inteiro ao servidor); se baixar, a mídia está no servidor e o
    // "áudio indisponível" de quem recebe é do formato. Devolve { bytes, conferencia } para a Ágata falar.
    async enviarAudio (jid, ogg, segundos, { conferir = true } = {}) {
      const bytes = Buffer.isBuffer(ogg) ? ogg.length : (ogg?.length || 0)
      const conteudo = { audio: ogg, ptt: true, mimetype: 'audio/ogg; codecs=opus' }
      if (segundos) conteudo.seconds = segundos
      if (!conferir) await digitando(jid, 'x'.repeat(120), 'recording') // "gravando áudio" por um instante, como pessoa
      const enviada = await mandar(jid, conteudo)
      log.info({ bytes }, 'áudio ptt enviado')
      if (!conferir) return { bytes, conferencia: '' }
      let conferencia = ''
      try {
        const volta = await downloadMediaMessage(enviada, 'buffer', {}, { logger: log, reuploadRequest: sock.updateMediaMessage })
        const vb = volta?.length || 0
        log.info({ enviados: bytes, baixados: vb }, 'conferência do áudio: baixei de volta')
        conferencia = ` Conferência: ${Math.round(bytes / 1024)} kilobytes enviados e baixei de volta ${Math.round(vb / 1024)}.`
      } catch (e) {
        log.warn({ err: e }, 'conferência do áudio: NÃO consegui baixar de volta')
        conferencia = ` Conferência: ${Math.round(bytes / 1024)} kilobytes enviados, mas não consegui baixar o áudio de volta do WhatsApp.`
      }
      return { bytes, conferencia }
    }
  }

  async function tratar (m, tipoEvento) {
    const k = m.key
    if (!k?.remoteJid || !m.message || !k.id) {
      if (tipoEvento === 'notify' && !m.message) log.info({ jid: k?.remoteJid }, 'mensagem ao vivo sem conteúdo (não decifrou) — ignorada')
      return
    }
    if (jaVistas.has(k.id) || enviadasPeloAssistente.has(k.id)) return
    lembrar(jaVistas, k.id)

    const remoto = k.remoteJid
    if (isJidGroup(remoto) || remoto.endsWith('@broadcast') || remoto.endsWith('@newsletter')) return
    // Com os novos identificadores do WhatsApp (LID), o número de telefone vem em remoteJidAlt.
    const jid = jidNormalizedUser(remoto.endsWith('@lid') && k.remoteJidAlt ? k.remoteJidAlt : remoto)

    const conteudo = normalizeMessageContent(m.message)
    const tipo = getContentType(conteudo)
    if (!tipo || IGNORAR_TIPOS.has(tipo)) return
    const texto = conteudo.conversation || conteudo.extendedTextMessage?.text || ''
    const idade = Date.now() / 1000 - Number(m.messageTimestamp || 0)

    if (k.fromMe) {
      if (idade > DEZ_MINUTOS) return // mensagens antigas reenviadas depois de reconectar
      if (eu().includes(jid) || eu().includes(jidNormalizedUser(remoto))) {
        if (texto) await assistente.comandoDoMago(texto, estado.numero)
      } else {
        await assistente.magoRespondeuCliente(jid)
      }
      return
    }
    // Anota o contato e a última mensagem de QUALQUER mensagem recebida (seja 'notify' ou 'append': o WhatsApp
    // às vezes entrega mensagens novas como 'append'), com o HORÁRIO REAL da mensagem — assim o histórico antigo
    // não vira "recente", mas a mensagem nova fica, e a Ágata acha a conversa do áudio. O atendimento em si
    // (comandoDoMago, mensagemDoCliente) continua só para as mensagens ao vivo ('notify').
    const quando = Number(m.messageTimestamp || 0) * 1000 || Date.now()
    lembrarContato(jid, { pushName: m.pushName, texto: texto || undefined, quando })
    recebidas++
    log.info({ jid, tipoEvento, tipo, pushName: m.pushName }, 'mensagem recebida anotada')
    if (tipoEvento !== 'notify') return

    const aviso = banco.ajuste('aviso_numero')
    if (aviso && jid === await jidDoTelefone(aviso)) {
      if (texto) await assistente.comandoDoMago(texto, soDigitos(aviso))
      return
    }

    const msg = { jid, nomeWhatsapp: m.pushName, texto, tipo: 'outro' }
    if (tipo === 'conversation' || tipo === 'extendedTextMessage') msg.tipo = 'texto'
    else if (tipo === 'imageMessage') { msg.tipo = 'imagem'; msg.mimetype = conteudo.imageMessage.mimetype }
    else if (tipo === 'documentMessage') { msg.tipo = 'documento'; msg.mimetype = conteudo.documentMessage.mimetype }
    else if (tipo === 'audioMessage') {
      msg.tipo = 'audio'
      msg.segundos = Number(conteudo.audioMessage.seconds) || 0
      msg.mimetype = conteudo.audioMessage.mimetype || 'audio/ogg'
      msg.baixar = () => downloadMediaMessage(m, 'buffer', {}, { logger: log, reuploadRequest: sock.updateMediaMessage })
    }
    if (msg.tipo === 'imagem' || msg.tipo === 'documento') {
      msg.baixar = () => downloadMediaMessage(m, 'buffer', {}, { logger: log, reuploadRequest: sock.updateMediaMessage })
    }
    await assistente.mensagemDoCliente(msg)
  }

  return {
    envio,
    estado,
    conectar,
    usarAssistente (a) { assistente = a },
    usarSituacoes (s) { situacoes = s },
    jidDoTelefone,
    resolverPorNome,
    diagnostico,
    async pedirCodigoPareamento (telefone) {
      if (estado.situacao !== 'aguardando_pareamento') throw new Error('O WhatsApp não está esperando conexão.')
      return sock.requestPairingCode(soDigitos(telefone))
    },
    qrImagem: () => (estado.qr ? QRCode.toDataURL(estado.qr, { margin: 2, width: 320 }) : null)
  }
}

// Guarda as conversas e as mensagens do Dobi para o WhatsApp. O app só conhece números (id da conversa e da mensagem);
// os endereços do WhatsApp (jid) ficam aqui dentro. Grava num arquivo JSON para sobreviver a reinício.
import fs from 'node:fs'
import path from 'node:path'

const MAX_MENSAGENS = 300 // por conversa
const MAX_EVENTOS = 500

export function criarLoja ({ arquivo, agora = () => Date.now() } = {}) {
  let dados = { proximaConversa: 1, proximaMensagem: 1, conversas: {}, mensagens: {} }
  if (arquivo) {
    try { dados = { ...dados, ...JSON.parse(fs.readFileSync(arquivo, 'utf8')) } } catch { /* começa vazio */ }
  }
  const eventos = []
  let seq = 0
  let esperando = []
  let salvarTimer = null

  function salvar () {
    if (!arquivo) return
    clearTimeout(salvarTimer)
    salvarTimer = setTimeout(() => {
      try {
        fs.mkdirSync(path.dirname(arquivo), { recursive: true })
        fs.writeFileSync(arquivo + '.tmp', JSON.stringify(dados))
        fs.renameSync(arquivo + '.tmp', arquivo)
      } catch { /* tenta na próxima */ }
    }, 800)
    salvarTimer.unref?.()
  }

  function empurrar (evento) {
    eventos.push({ seq: ++seq, ...evento })
    while (eventos.length > MAX_EVENTOS) eventos.shift()
    const quem = esperando
    esperando = []
    for (const f of quem) f()
  }

  const conversaDe = (jid) => dados.conversas[jid]

  function conversa (jid, { nome, grupo } = {}) {
    let c = dados.conversas[jid]
    if (!c) {
      c = { id: dados.proximaConversa++, jid, nome: '', grupo: !!grupo, ultima: '', ultimoTs: 0, naoLidas: 0 }
      dados.conversas[jid] = c
      dados.mensagens[jid] = []
    }
    if (nome && nome !== c.nome) c.nome = nome
    if (grupo) c.grupo = true
    salvar()
    return c
  }

  const jidDeId = (id) => Object.keys(dados.conversas).find(j => dados.conversas[j].id === Number(id)) || null

  function visivel (c) {
    return { id: c.id, nome: c.nome || c.jid.split('@')[0], grupo: c.grupo, ultima: c.ultima, naoLidas: c.naoLidas, quando: c.ultimoTs }
  }

  function adicionar (jid, { chaveId, minha, autor, texto, tipo, quando }) {
    const c = conversa(jid)
    const lista = dados.mensagens[jid]
    if (chaveId && lista.some(m => m.chaveId === chaveId)) return null // já tinha (o WhatsApp repete)
    const msg = { id: dados.proximaMensagem++, chaveId: chaveId || '', minha: !!minha, autor: autor || '', texto, tipo: tipo || 'texto', quando: quando || agora(), apagada: false }
    lista.push(msg)
    lista.sort((a, b) => a.quando - b.quando)
    while (lista.length > MAX_MENSAGENS) lista.shift()
    if (msg.quando >= c.ultimoTs) { c.ultimoTs = msg.quando; c.ultima = (msg.minha ? 'Você: ' : '') + texto }
    if (!msg.minha) c.naoLidas++
    salvar()
    empurrar({ tipo: 'mensagem', conversa: visivel(c), mensagem: msg })
    return msg
  }

  /** O WhatsApp avisou que a mensagem foi apagada: fica guardada, marcada, para a pessoa ainda ouvir. */
  function apagou (jid, chaveId) {
    const lista = dados.mensagens[jid] || []
    const m = lista.find(x => x.chaveId === chaveId)
    if (!m || m.apagada) return null
    m.apagada = true
    salvar()
    const c = conversaDe(jid)
    empurrar({ tipo: 'apagada', conversa: c ? visivel(c) : null, mensagem: m })
    return m
  }

  return {
    conversa, adicionar, apagou, jidDeId, conversaDe,
    conversas: () => Object.values(dados.conversas).filter(c => c.ultimoTs > 0 || c.nome).sort((a, b) => b.ultimoTs - a.ultimoTs).map(visivel),
    mensagens: (id) => { const j = jidDeId(id); return j ? dados.mensagens[j] : null },
    lida: (id) => { const j = jidDeId(id); if (j) { dados.conversas[j].naoLidas = 0; salvar() } },
    achar: (chaveId) => { for (const j of Object.keys(dados.mensagens)) { const m = dados.mensagens[j].find(x => x.chaveId === chaveId); if (m) return { jid: j, mensagem: m } } return null },
    /** Espera por eventos depois de `desde` (long-poll de até `ms`). */
    async eventos (desde, ms = 25000) {
      const pegar = () => eventos.filter(e => e.seq > desde)
      let novos = pegar()
      if (novos.length || ms <= 0) return { seq, eventos: novos }
      await new Promise(resolve => {
        const t = setTimeout(() => { esperando = esperando.filter(f => f !== acordar); resolve() }, ms)
        const acordar = () => { clearTimeout(t); resolve() }
        esperando.push(acordar)
      })
      novos = pegar()
      return { seq, eventos: novos }
    },
    gravar: () => { clearTimeout(salvarTimer); if (arquivo) { try { fs.mkdirSync(path.dirname(arquivo), { recursive: true }); fs.writeFileSync(arquivo, JSON.stringify(dados)) } catch { /* nada */ } } }
  }
}

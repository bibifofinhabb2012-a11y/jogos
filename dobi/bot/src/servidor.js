// Servidor HTTP local (só 127.0.0.1) que o app Dobi (NucleoWhatsapp) conversa.
// Separado da conexão Baileys de propósito, para dar para testar com um "cliente" de mentira (npm test).
import http from 'node:http'

function corpo (req) {
  return new Promise((resolve) => {
    let b = ''
    req.on('data', (d) => { b += d; if (b.length > 1 << 20) req.destroy() })
    req.on('end', () => { try { resolve(b ? JSON.parse(b) : {}) } catch { resolve({}) } })
    req.on('error', () => resolve({}))
  })
}

const json = (res, obj, status = 200) => {
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8' })
  res.end(JSON.stringify(obj))
}

/**
 * cliente: { estado(), conversas(), mensagens(jid), definirNumero(n), enviar(jid,texto), sair() }
 * bus: EventEmitter que emite 'evento' com { tipo, ... } (estado, conversas, mensagem, apagada)
 */
export function criarServidor ({ cliente, bus, log }) {
  const server = http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url, 'http://127.0.0.1')
      const rota = url.pathname
      if (req.method === 'GET' && rota === '/saude') { res.writeHead(200); return res.end('ok') }
      if (req.method === 'GET' && rota === '/estado') return json(res, cliente.estado())
      if (req.method === 'GET' && rota === '/conversas') return json(res, { conversas: cliente.conversas() })
      if (req.method === 'GET' && rota === '/mensagens') return json(res, { mensagens: cliente.mensagens(url.searchParams.get('jid') || '') })
      if (req.method === 'POST' && rota === '/telefone') {
        const { numero } = await corpo(req)
        if (!numero) return json(res, { ok: false, erro: 'faltou o número' }, 400)
        const r = await cliente.definirNumero(numero)
        return json(res, { ok: true, ...r })
      }
      if (req.method === 'POST' && rota === '/enviar') {
        const { jid, texto } = await corpo(req)
        if (!jid || !texto) return json(res, { ok: false, erro: 'faltou jid ou texto' }, 400)
        try { return json(res, await cliente.enviar(jid, texto)) }
        catch (e) { return json(res, { ok: false, erro: String(e.message || e) }, 503) }
      }
      if (req.method === 'POST' && rota === '/sair') { await cliente.sair(); return json(res, { ok: true }) }
      if (req.method === 'GET' && rota === '/eventos') return fluxoEventos(req, res, cliente, bus)
      res.writeHead(404); res.end('não encontrado')
    } catch (e) {
      log?.error?.({ err: e }, 'erro no servidor')
      try { json(res, { ok: false, erro: String(e.message || e) }, 500) } catch { /* já respondeu */ }
    }
  })
  return server
}

function fluxoEventos (req, res, cliente, bus) {
  res.writeHead(200, {
    'content-type': 'text/event-stream; charset=utf-8',
    'cache-control': 'no-cache',
    connection: 'keep-alive'
  })
  const mandar = (tipo, dados) => { try { res.write(`data: ${JSON.stringify({ tipo, ...dados })}\n\n`) } catch { /* fechou */ } }
  // estado inicial e a lista de conversas assim que conecta
  mandar('estado', cliente.estado())
  mandar('conversas', { conversas: cliente.conversas() })
  const aoEvento = (ev) => mandar(ev.tipo, ev)
  bus.on('evento', aoEvento)
  const bati = setInterval(() => { try { res.write(': bati\n\n') } catch { /* nada */ } }, 25000)
  const fim = () => { clearInterval(bati); bus.off('evento', aoEvento) }
  req.on('close', fim)
  req.on('error', fim)
}

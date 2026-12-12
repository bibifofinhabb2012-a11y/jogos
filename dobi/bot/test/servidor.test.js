// Testa o servidor HTTP do bot com um "cliente" de mentira (sem WhatsApp de verdade).
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { EventEmitter } from 'node:events'
import { criarServidor } from '../src/servidor.js'
import { formatarCodigo, soDigitos, textoDaMensagem } from '../src/util.js'

function clienteFalso () {
  const estado = { estado: 'precisa_numero', numero: null, codigo: null, conectado: false }
  return {
    _estado: estado,
    estado: () => ({ ...estado }),
    conversas: () => [{ id: '55@s.whatsapp.net', nome: 'Maria', grupo: false, ultima: 'oi', naoLidas: 1 }],
    mensagens: (jid) => (jid ? [{ id: 'a1', minha: false, autor: 'Maria', texto: 'oi', quando: 1, apagada: false }] : []),
    async definirNumero (n) { estado.numero = soDigitos(n); estado.estado = 'parear'; estado.codigo = 'ABCD-1234'; return { ...estado } },
    async enviar (jid, texto) { if (!estado.conectado) throw new Error('WhatsApp desconectado'); return { ok: true, jid, texto } },
    async sair () { estado.estado = 'precisa_numero'; estado.numero = null }
  }
}

async function subir () {
  const bus = new EventEmitter()
  const cliente = clienteFalso()
  const server = criarServidor({ cliente, bus })
  await new Promise(r => server.listen(0, '127.0.0.1', r))
  const base = `http://127.0.0.1:${server.address().port}`
  return { base, bus, cliente, fim: () => server.close() }
}

test('saúde, estado e conversas', async () => {
  const { base, fim } = await subir()
  try {
    assert.equal(await (await fetch(base + '/saude')).text(), 'ok')
    const e = await (await fetch(base + '/estado')).json()
    assert.equal(e.estado, 'precisa_numero')
    const c = await (await fetch(base + '/conversas')).json()
    assert.equal(c.conversas[0].nome, 'Maria')
    const m = await (await fetch(base + '/mensagens?jid=55@s.whatsapp.net')).json()
    assert.equal(m.mensagens[0].texto, 'oi')
  } finally { fim() }
})

test('telefone pede o código de pareamento', async () => {
  const { base, fim } = await subir()
  try {
    const r = await (await fetch(base + '/telefone', { method: 'POST', body: JSON.stringify({ numero: '+55 11 99999-9999' }) })).json()
    assert.equal(r.ok, true)
    assert.equal(r.estado, 'parear')
    assert.equal(r.codigo, 'ABCD-1234')
    assert.equal(r.numero, '5511999999999')
  } finally { fim() }
})

test('telefone sem número dá 400', async () => {
  const { base, fim } = await subir()
  try {
    const res = await fetch(base + '/telefone', { method: 'POST', body: JSON.stringify({}) })
    assert.equal(res.status, 400)
  } finally { fim() }
})

test('enviar desconectado devolve erro 503', async () => {
  const { base, fim } = await subir()
  try {
    const res = await fetch(base + '/enviar', { method: 'POST', body: JSON.stringify({ jid: 'x@s.whatsapp.net', texto: 'oi' }) })
    assert.equal(res.status, 503)
    const j = await res.json()
    assert.equal(j.ok, false)
  } finally { fim() }
})

test('enviar conectado funciona', async () => {
  const { base, cliente, fim } = await subir()
  try {
    cliente._estado.conectado = true
    cliente._estado.estado = 'conectado'
    const j = await (await fetch(base + '/enviar', { method: 'POST', body: JSON.stringify({ jid: 'x@s.whatsapp.net', texto: 'oi' }) })).json()
    assert.equal(j.ok, true)
    assert.equal(j.texto, 'oi')
  } finally { fim() }
})

test('SSE manda estado e conversas ao abrir, e repassa eventos', async () => {
  const { base, bus, fim } = await subir()
  try {
    const ctrl = new AbortController()
    const res = await fetch(base + '/eventos', { signal: ctrl.signal })
    const leitor = res.body.getReader()
    const dec = new TextDecoder()
    let buf = ''
    const lerAlgumas = async (quantas) => {
      const eventos = []
      while (eventos.length < quantas) {
        const { value, done } = await leitor.read()
        if (done) break
        buf += dec.decode(value, { stream: true })
        let i
        while ((i = buf.indexOf('\n\n')) >= 0) {
          const bloco = buf.slice(0, i); buf = buf.slice(i + 2)
          const linha = bloco.split('\n').find(l => l.startsWith('data: '))
          if (linha) eventos.push(JSON.parse(linha.slice(6)))
        }
      }
      return eventos
    }
    const iniciais = await lerAlgumas(2)
    assert.equal(iniciais[0].tipo, 'estado')
    assert.equal(iniciais[1].tipo, 'conversas')
    // um evento novo chega pelo bus
    setTimeout(() => bus.emit('evento', { tipo: 'mensagem', conversa: { id: 'z' }, mensagem: { texto: 'nova' } }), 10)
    const [ev] = await lerAlgumas(1)
    assert.equal(ev.tipo, 'mensagem')
    assert.equal(ev.mensagem.texto, 'nova')
    ctrl.abort()
  } finally { fim() }
})

test('utilitários: formatarCodigo e textoDaMensagem', () => {
  assert.equal(formatarCodigo('ABCD1234'), 'ABCD-1234')
  assert.equal(formatarCodigo('abc'), 'abc')
  assert.equal(textoDaMensagem({ conversation: 'oi' }, 'conversation'), 'oi')
  assert.equal(textoDaMensagem({ audioMessage: { ptt: true } }, 'audioMessage'), 'nota de voz')
  assert.equal(textoDaMensagem({ imageMessage: {} }, 'imageMessage'), 'foto')
})

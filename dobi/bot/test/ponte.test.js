import test from 'node:test'
import assert from 'node:assert/strict'
import { criarLoja } from '../src/loja.js'
import { descrever, idApagado } from '../src/texto.js'
import { criarServidor } from '../src/servidor.js'

test('descrever texto e nota de voz', () => {
  assert.equal(descrever({ conversation: 'oi' }).texto, 'oi')
  const d = descrever({ audioMessage: { seconds: 7, ptt: true } })
  assert.match(d.texto, /7/)
})

test('apagada vira marca, não some', () => {
  const l = criarLoja()
  l.conversa('1@s.whatsapp.net', { nome: 'Ana' })
  l.adicionar('1@s.whatsapp.net', { chaveId: 'A', texto: 'segredo', tipo: 'texto' })
  l.apagou('1@s.whatsapp.net', 'A')
  const id = l.conversas()[0].id
  assert.equal(l.mensagens(id)[0].apagada, true)
  assert.equal(idApagado({ protocolMessage: { type: 0, key: { id: 'A' } } }), 'A')
})

test('servidor exige token e envia', async () => {
  const l = criarLoja()
  l.conversa('1@s.whatsapp.net', { nome: 'Ana' })
  l.adicionar('1@s.whatsapp.net', { chaveId: 'A', texto: 'oi', tipo: 'texto' })
  const enviados = []
  const ponte = { estado: { situacao: 'conectado' }, enviarTexto: async (j, t) => enviados.push([j, t]) }
  const srv = criarServidor({ ponte, loja: l, token: 'x' }).listen(0, '127.0.0.1')
  await new Promise(r => srv.once('listening', r))
  const base = `http://127.0.0.1:${srv.address().port}`
  assert.equal((await fetch(base + '/estado')).status, 401)
  const h = { 'x-token': 'x', 'content-type': 'application/json' }
  assert.equal((await (await fetch(base + '/estado', { headers: h })).json()).situacao, 'conectado')
  const id = l.conversas()[0].id
  await fetch(base + '/enviar', { method: 'POST', headers: h, body: JSON.stringify({ conversa: id, texto: 'olá' }) })
  assert.deepEqual(enviados, [['1@s.whatsapp.net', 'olá']])
  const ev = await (await fetch(base + '/eventos?desde=0', { headers: h })).json()
  assert.ok(ev.eventos.length >= 1)
  srv.close()
})

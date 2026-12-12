import { test } from 'node:test'
import assert from 'node:assert/strict'
import { abrirBanco } from '../src/db.js'
import { criarFichas } from '../src/fichas.js'

const DIA = 24 * 3600 * 1000
// 12/12/2026, 15:00 em Brasília
const T0 = Date.UTC(2026, 11, 12, 18, 0, 0)

function montar (agora = T0) {
  const banco = abrirBanco(':memory:')
  let t = agora
  const fichas = criarFichas({ banco, agora: () => t })
  const avancar = (ms) => { t += ms }
  const pedido = (jid, nome, situacao, extra = {}) => banco.criarPedido({ cliente_jid: jid, item_id: null, servico: 'Jogo completo', preco: 5000, nome, situacao, ...extra }, t)
  return { banco, fichas, pedido, avancar }
}

test('ficha junta pedidos, total e anotações', () => {
  const { banco, fichas, pedido } = montar()
  banco.tocarCliente('1@s.whatsapp.net', 'Ana', T0 - DIA)
  pedido('1@s.whatsapp.net', 'Ana Souza', 'concluido')
  pedido('1@s.whatsapp.net', 'Ana Souza', 'com_mago')
  assert.equal(fichas.anotar('1@s.whatsapp.net', '  prefere áudio  ').ok, true)
  const r = fichas.buscar('ana')
  assert.equal(r.ok, true)
  assert.equal(r.pedidos, 2)
  assert.equal(r.total, 10000)
  assert.match(r.texto, /Ana Souza/)
  assert.match(r.texto, /100 reais/)
  assert.match(r.texto, /prefere áudio/)
})

test('buscar pede o nome completo quando há mais de uma pessoa e avisa quando não acha', () => {
  const { banco, fichas } = montar()
  banco.tocarCliente('1@s.whatsapp.net', 'Ana Lima', T0)
  banco.tocarCliente('2@s.whatsapp.net', 'Ana Paula', T0)
  const r = fichas.buscar('ana')
  assert.equal(r.ok, false)
  assert.equal(r.varios.length, 2)
  assert.equal(fichas.buscar('zé').ok, false)
  assert.equal(fichas.anotar('1@s.whatsapp.net', '   ').ok, false)
  assert.equal(fichas.anotar('nao@existe', 'x').ok, false)
})

test('sumidos lista só quem já pediu e passou do prazo', () => {
  const { banco, fichas, pedido } = montar()
  banco.tocarCliente('1@s.whatsapp.net', 'Antiga', T0 - 60 * DIA)
  pedido('1@s.whatsapp.net', 'Antiga', 'concluido')
  banco.tocarCliente('2@s.whatsapp.net', 'Recente', T0 - 2 * DIA)
  pedido('2@s.whatsapp.net', 'Recente', 'concluido')
  banco.tocarCliente('3@s.whatsapp.net', 'Curiosa', T0 - 90 * DIA) // nunca pediu
  banco.tocarCliente('4@s.whatsapp.net', 'Pendente', T0 - 90 * DIA)
  pedido('4@s.whatsapp.net', 'Pendente', 'aguardando_pagamento')
  const r = fichas.sumidos()
  assert.deepEqual(r.pessoas.map(p => p.nome), ['Antiga'])
  assert.equal(r.pessoas[0].dias, 60)
  assert.match(r.texto, /Antiga, há 60 dias/)
  assert.equal(fichas.sumidos(1).pessoas.length, 2)
})

test('resumo do dia conta pedidos novos, pagos e pendências', () => {
  const { banco, fichas, pedido } = montar()
  banco.tocarCliente('1@s.whatsapp.net', 'Ana', T0)
  pedido('1@s.whatsapp.net', 'Ana', 'com_mago')
  pedido('1@s.whatsapp.net', 'Ana', 'aguardando_pagamento')
  pedido('1@s.whatsapp.net', 'Ana', 'conferir')
  const r = fichas.resumoDoDia()
  assert.equal(r.novos, 3)
  assert.equal(r.pagos, 1)
  assert.equal(r.recebido, 5000)
  assert.equal(r.conferir, 1)
  assert.match(r.texto, /3 pedidos novos/)
  assert.match(r.texto, /50 reais/)
  assert.match(r.texto, /1 para você conferir/)
})

test('aviso diário sai uma vez por dia, depois do horário', () => {
  const { banco, fichas, avancar } = montar() // 15:00
  assert.equal(fichas.verificarResumo(), false) // desligado
  banco.salvarAjuste('resumo_horario', '20:00')
  assert.equal(fichas.verificarResumo(), false) // ainda não chegou
  avancar(5 * 3600 * 1000) // 20:00
  assert.equal(fichas.verificarResumo(), true)
  assert.equal(fichas.verificarResumo(), false) // já saiu hoje
  avancar(DIA)
  assert.equal(fichas.verificarResumo(), true) // dia seguinte
  banco.salvarAjuste('resumo_horario', '09:00')
  avancar(8 * 3600 * 1000) // passou de 3 h do horário: não manda atrasado
  banco.salvarAjuste('resumo_ultimo_dia', '')
  assert.equal(fichas.verificarResumo(), false)
})

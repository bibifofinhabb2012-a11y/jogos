import { test } from 'node:test'
import assert from 'node:assert/strict'
import { abrirBanco } from '../src/db.js'
import { criarAgenda } from '../src/agenda.js'
import { criarAssistente } from '../src/assistente.js'
import { lerQuando, tsLocal, quandoFalado, horaLocal } from '../src/util.js'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'

const HORA = 3600 * 1000
const DIA = 24 * HORA
// sábado 12/12/2026, 10:00 em Brasília
const T0 = tsLocal(2026, 12, 12, 10, 0)

function montar () {
  const banco = abrirBanco(':memory:')
  let t = T0
  const saidas = []
  const envio = { enviarTexto: async (jid, texto) => saidas.push({ jid, texto }), enviarTextoMago: async () => {}, enviarArquivoMago: async () => {} }
  const agenda = criarAgenda({ banco, envio, agora: () => t, log: { warn () {}, error () {} } })
  const avancar = (ms) => { t += ms }
  const cliente = (jid, nome) => banco.tocarCliente(jid, nome, t)
  return { banco, agenda, saidas, avancar, cliente, agora: () => t }
}

test('lerQuando entende datas e horas escritas do jeito que se fala', () => {
  assert.equal(lerQuando('14/12 às 15:00', T0), tsLocal(2026, 12, 14, 15, 0))
  assert.equal(lerQuando('14/12/2026 15h30', T0), tsLocal(2026, 12, 14, 15, 30))
  assert.equal(lerQuando('amanhã às 9h', T0), tsLocal(2026, 12, 13, 9, 0))
  assert.equal(lerQuando('depois de amanhã 14:00', T0), tsLocal(2026, 12, 14, 14, 0))
  assert.equal(lerQuando('hoje às 16', T0), tsLocal(2026, 12, 12, 16, 0))
  assert.equal(lerQuando('segunda 14h', T0), tsLocal(2026, 12, 14, 14, 0))
  assert.equal(lerQuando('2026-12-20 08:15', T0), tsLocal(2026, 12, 20, 8, 15))
  assert.equal(lerQuando('5/1 10:00', T0), tsLocal(2027, 1, 5, 10, 0)) // sem ano, já passou: ano que vem
  assert.equal(lerQuando('às 8', T0), tsLocal(2026, 12, 13, 8, 0)) // só hora, já passou hoje: amanhã
  assert.equal(lerQuando('sem hora nenhuma', T0), null)
  assert.match(quandoFalado(tsLocal(2026, 12, 14, 15, 0)), /^segunda-feira, 14 de dezembro, às 15:00$/)
  assert.equal(horaLocal(tsLocal(2026, 12, 14, 15, 0)), '15:00')
})

test('marcar cria o horário, avisa conflito e aceita nome parcial', () => {
  const { banco, agenda, cliente } = montar()
  cliente('1@s.whatsapp.net', 'Ana Souza')
  cliente('2@s.whatsapp.net', 'Bia Lima')
  const r = agenda.marcar({ nome: 'ana', quando: '14/12 15:00', servico: 'Consulta' })
  assert.equal(r.ok, true)
  assert.match(r.texto, /Ana Souza, segunda-feira, 14 de dezembro, às 15:00/)
  assert.equal(banco.agendamento(r.id).lembrete_enviado, null)
  const c = agenda.marcar({ nome: 'bia', quando: '14/12 15:30' })
  assert.equal(c.ok, false)
  assert.match(c.texto, /Já tem Ana Souza/)
  assert.equal(agenda.marcar({ nome: 'bia', quando: '14/12 16:00' }).ok, true)
  assert.equal(agenda.marcar({ nome: 'zé', quando: '14/12 17:00' }).ok, false)
  assert.equal(agenda.marcar({ nome: 'bia', quando: 'ontem 10h' }).ok, false)
  assert.match(agenda.agendaDoDia('14/12').texto, /2 horários 14\/12: 15:00, Ana Souza, Consulta; 16:00, Bia Lima/)
})

test('lembrete sai 24 h antes, uma vez só, e 1 confirma', async () => {
  const { banco, agenda, cliente, avancar, saidas } = montar()
  cliente('1@s.whatsapp.net', 'Ana')
  const id = agenda.marcar({ nome: 'ana', quando: '14/12 15:00' }).id
  assert.equal(await agenda.verificarLembretes(), 0) // ainda falta mais de 24 h
  avancar(DIA + 2 * HORA) // domingo 12:00 -> faltam 27 h? sábado 10h + 26 h = domingo 12h; horário é segunda 15h (27 h)
  assert.equal(await agenda.verificarLembretes(), 0)
  avancar(4 * HORA) // domingo 16:00, faltam 23 h
  assert.equal(await agenda.verificarLembretes(), 1)
  assert.equal(await agenda.verificarLembretes(), 0)
  assert.match(saidas.at(-1).texto, /segunda-feira, 14 de dezembro, às 15:00/)
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'texto', texto: '1' }), true)
  assert.equal(banco.agendamento(id).situacao, 'confirmado')
  assert.match(saidas.at(-1).texto, /Confirmado/)
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'texto', texto: '1' }), false) // nada mais em aberto
})

test('2 cancela o horário e outras mensagens não são engolidas', async () => {
  const { banco, agenda, cliente, avancar, saidas } = montar()
  cliente('1@s.whatsapp.net', 'Ana')
  const id = agenda.marcar({ nome: 'ana', quando: 'hoje 20:00' }).id
  // marcado dentro da janela: sem lembrete automático
  assert.equal(banco.agendamento(id).lembrete_enviado, 0)
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'texto', texto: '2' }), false)
  const id2 = agenda.marcar({ nome: 'ana', quando: '14/12 09:00' }).id
  avancar(DIA + 10 * HORA) // domingo 20:00; horário às 9h da segunda: 13 h antes
  assert.equal(await agenda.verificarLembretes(), 1)
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'texto', texto: 'Qual o endereço?' }), false)
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'imagem' }), false)
  // se a pessoa abriu o menu depois do lembrete, o "2" é do menu
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'texto', texto: '2' }, banco.agendamento(id2).lembrete_enviado + 1000), false)
  assert.equal(await agenda.respostaDoCliente('1@s.whatsapp.net', { tipo: 'texto', texto: '2' }), true)
  assert.equal(banco.agendamento(id2).situacao, 'cancelado')
  assert.equal(banco.agendamento(id2).cancelado_por, 'cliente')
  assert.match(saidas.at(-1).texto, /cancelado/)
})

test('lembrete não sai de madrugada, a não ser que o horário esteja perto', async () => {
  const { agenda, cliente, avancar, saidas } = montar()
  cliente('1@s.whatsapp.net', 'Ana')
  agenda.marcar({ nome: 'ana', quando: '14/12 12:00' })
  avancar(DIA + 13 * HORA) // domingo 23:00, faltam 13 h
  assert.equal(await agenda.verificarLembretes(), 0)
  avancar(8 * HORA + 30 * 60 * 1000) // segunda 07:30 -> ainda antes das 8
  assert.equal(await agenda.verificarLembretes(), 0)
  avancar(30 * 60 * 1000) // 08:00
  assert.equal(await agenda.verificarLembretes(), 1)
  assert.equal(saidas.length, 1)
})

test('cancelar libera o horário e avisa quem esperava; a oferta só sai com a sua aprovação', async () => {
  const { banco, agenda, cliente, saidas } = montar()
  cliente('1@s.whatsapp.net', 'Ana')
  cliente('2@s.whatsapp.net', 'Bia')
  cliente('3@s.whatsapp.net', 'Carla')
  const ag = agenda.marcar({ nome: 'ana', quando: '14/12 15:00' }).id
  assert.equal(agenda.entrarNaEspera({ nome: 'bia', dia: '14/12' }).ok, true)
  assert.equal(agenda.entrarNaEspera({ nome: 'carla', dia: '15/12' }).ok, true) // outro dia: não serve
  assert.equal(agenda.entrarNaEspera({ nome: 'bia', dia: '14/12' }).ok, false) // repetida
  const c = await agenda.cancelar(ag, 'voce')
  assert.equal(c.vaga, ag)
  assert.match(c.texto, /Na lista de espera: Bia/)
  assert.doesNotMatch(c.texto, /Carla/)
  assert.equal(saidas.length, 0) // nada saiu sozinho
  assert.match(agenda.vagas().texto, /Vaga \d+, segunda-feira, 14 de dezembro, às 15:00. Esperando: Bia/)
  const o = await agenda.oferecer(ag)
  assert.equal(o.ok, true)
  assert.equal(saidas.at(-1).jid, '2@s.whatsapp.net')
  assert.match(saidas.at(-1).texto, /Vagou um horário/)
  // Bia aceita
  assert.equal(await agenda.respostaDoCliente('2@s.whatsapp.net', { tipo: 'texto', texto: 'sim' }), true)
  const novo = banco.agendamentosAFrente(0)[0]
  assert.equal(novo.cliente_jid, '2@s.whatsapp.net')
  assert.equal(novo.situacao, 'confirmado')
  assert.match(saidas.at(-1).texto, /Seu horário ficou marcado/)
  assert.equal(banco.esperas().filter(e => e.nome === 'Bia').length, 0)
  assert.equal((await agenda.oferecer(ag)).ok, false) // já ocupado
})

test('recusar a oferta devolve a pessoa à fila; horário ocupado antes vira "perdido"', async () => {
  const { banco, agenda, cliente, saidas } = montar()
  cliente('1@s.whatsapp.net', 'Ana')
  cliente('2@s.whatsapp.net', 'Bia')
  cliente('4@s.whatsapp.net', 'Dani')
  const ag = agenda.marcar({ nome: 'ana', quando: '14/12 15:00' }).id
  agenda.entrarNaEspera({ nome: 'bia' })
  await agenda.cancelar(ag)
  await agenda.oferecer(ag, banco.esperas()[0].id)
  assert.equal(await agenda.respostaDoCliente('2@s.whatsapp.net', { tipo: 'texto', texto: 'não' }), true)
  assert.equal(banco.esperas()[0].situacao, 'aguardando')
  assert.match(saidas.at(-1).texto, /continua na lista de espera/)
  // oferta de novo, mas você marca outra pessoa nesse horário antes
  await agenda.oferecer(ag)
  assert.equal(agenda.marcar({ nome: 'dani', quando: '14/12 15:00' }).ok, true)
  assert.equal(await agenda.respostaDoCliente('2@s.whatsapp.net', { tipo: 'texto', texto: '1' }), true)
  assert.match(saidas.at(-1).texto, /acabou de ser ocupado/)
  assert.equal(banco.esperas()[0].situacao, 'aguardando')
})

test('cancelamento pelo cliente fica registrado e a oferta expira em 12 h', async () => {
  const { banco, agenda, cliente, avancar } = montar()
  cliente('1@s.whatsapp.net', 'Ana')
  cliente('2@s.whatsapp.net', 'Bia')
  const ag = agenda.marcar({ nome: 'ana', quando: '16/12 15:00' }).id
  agenda.entrarNaEspera({ nome: 'bia' })
  await agenda.cancelar(ag, 'cliente')
  assert.equal(banco.agendamento(ag).cancelado_por, 'cliente')
  await agenda.oferecer(ag)
  avancar(13 * HORA)
  assert.equal(await agenda.respostaDoCliente('2@s.whatsapp.net', { tipo: 'texto', texto: '1' }), false)
})

test('o assistente deixa a resposta do lembrete passar antes do menu', async () => {
  const banco = abrirBanco(':memory:')
  let t = T0
  const saidas = []
  const envio = { enviarTexto: async (jid, texto) => saidas.push(texto), enviarTextoMago: async () => {}, enviarArquivoMago: async () => {} }
  const agenda = criarAgenda({ banco, envio, agora: () => t })
  const bot = criarAssistente({ banco, envio, pastaArquivos: os.tmpdir(), agenda, agora: () => t, log: { error () {}, info () {}, warn () {} } })
  banco.tocarCliente('1@s.whatsapp.net', 'Ana', t)
  agenda.marcar({ nome: 'ana', quando: '14/12 09:00' })
  t += DIA + 10 * HORA
  await agenda.verificarLembretes()
  await bot.mensagemDoCliente({ jid: '1@s.whatsapp.net', nomeWhatsapp: 'Ana', tipo: 'texto', texto: '1' })
  assert.match(saidas.at(-1), /Confirmado/)
  assert.doesNotMatch(saidas.at(-1), /menu/i)
})

test('comprovante: a leitura da IA entra no aviso, só quando ligada, e nunca confirma sozinha', async () => {
  const banco = abrirBanco(':memory:')
  const pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'comp-'))
  const t = T0
  const mago = []
  const envio = { enviarTexto: async () => {}, enviarTextoMago: async (x) => mago.push(x), enviarArquivoMago: async () => {} }
  let lidos = 0
  const ia = { lerComprovante: async () => { lidos++; return { comprovante: true, valor: 4000, data: '2026-12-12', pagador: 'Ana S', recebedor: 'Fulana' } } }
  const bot = criarAssistente({ banco, envio, pastaArquivos: pasta, ia, agora: () => t, log: { error () {}, info () {}, warn () {} } })
  banco.tocarCliente('1@s.whatsapp.net', 'Ana', t)
  const id = banco.criarPedido({ cliente_jid: '1@s.whatsapp.net', item_id: null, servico: 'Jogo', preco: 5000, nome: 'Ana', situacao: 'aguardando_pagamento' }, t)
  banco.salvarEstado('1@s.whatsapp.net', { passo: 'comprovante', pedido: id, em: t })
  const msg = () => ({ jid: '1@s.whatsapp.net', nomeWhatsapp: 'Ana', tipo: 'imagem', mimetype: 'image/jpeg', texto: '', baixar: async () => Buffer.from('x') })
  await bot.mensagemDoCliente(msg())
  assert.equal(lidos, 0) // desligado: imagem não sai daqui
  assert.doesNotMatch(mago.join(' '), /Leitura do comprovante/)
  banco.salvarAjuste('ia_ler_comprovante', '1')
  banco.atualizarPedido(id, { situacao: 'aguardando_pagamento' }, t)
  banco.salvarEstado('1@s.whatsapp.net', { passo: 'comprovante', pedido: id, em: t })
  await bot.mensagemDoCliente(msg())
  assert.equal(lidos, 1)
  assert.match(mago.join(' '), /ATENÇÃO: o valor lido é 40 reais e o pedido é de 50 reais/)
  assert.equal(banco.pedido(id).situacao, 'conferir') // quem confirma é você
})

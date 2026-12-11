// A Ágata acha a conversa pelo áudio: pela mensagem que chegou, pelo nome, ou pela conversa recente.
// Os contatos ficam no banco, então sobrevivem a um "reinício" do bot (abrir o banco de novo).
import { test } from 'node:test'
import assert from 'node:assert/strict'
import os from 'node:os'
import path from 'node:path'
import fs from 'node:fs'
import { abrirBanco } from '../src/db.js'
import { criarWhatsapp } from '../src/whatsapp.js'

const log = { info () {}, warn () {}, error () {}, child () { return log } }
const JID_IRMA = '5551988887777@s.whatsapp.net'
const JID_OUTRO = '5551977776666@s.whatsapp.net'

test('resolverPorNome: pela mensagem, pelo nome salvo, e pela conversa recente', () => {
  const pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'contatos-'))
  const banco = abrirBanco(path.join(pasta, 'atendente.db'))
  const w = criarWhatsapp({ pastaSessao: pasta, banco, log })

  const agora = Date.now()
  // o pushName da irmã ("Má 💜") não bate com o nome salvo na agenda ("Minha Irmã")
  banco.tocarContato(JID_IRMA, { pushName: 'Má 💜', nomeSalvo: 'Minha Irmã', texto: 'Você vai no almoço domingo?', quando: agora - 1000 })
  banco.tocarContato(JID_OUTRO, { pushName: 'João', texto: 'bom dia', quando: agora - 5000 })

  // 1) pela mensagem que chegou (dica), mesmo com nome que não bate
  assert.equal(w.resolverPorNome('Apelido Qualquer', 'Você vai no almoço domingo?'), JID_IRMA)
  // 2) pelo nome salvo na agenda
  assert.equal(w.resolverPorNome('Minha Irmã', ''), JID_IRMA)
  // 2b) pelo pushName
  assert.equal(w.resolverPorNome('João', ''), JID_OUTRO)
  // 3) sem nome nem dica: a conversa mais recente
  assert.equal(w.resolverPorNome('', ''), JID_IRMA)
  // nome que ninguém tem e sem dica recente que bate: nada... mas há conversa recente (cai no 3)
  assert.equal(w.resolverPorNome('Ninguém', 'texto que não existe'), JID_IRMA)

  const d = w.diagnostico()
  assert.equal(d.contatos, 2)
  assert.equal(d.recentes10min, 2)
  assert.equal(typeof d.recebidas, 'number') // contador de mensagens recebidas desde que ligou
})

test('contatos sobrevivem a reabrir o banco (reinício do bot)', () => {
  const pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'contatos2-'))
  const arquivo = path.join(pasta, 'atendente.db')
  let banco = abrirBanco(arquivo)
  banco.tocarContato(JID_IRMA, { pushName: 'Má', texto: 'oi, tá acordado?', quando: Date.now() })
  banco.db.close()

  // reabre (como se o bot tivesse reiniciado)
  banco = abrirBanco(arquivo)
  const w = criarWhatsapp({ pastaSessao: pasta, banco, log })
  assert.equal(w.resolverPorNome('', 'oi, tá acordado?'), JID_IRMA)
})

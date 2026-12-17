import { test } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { abrirBanco } from '../src/db.js'
import { criarSituacoes } from '../src/situacoes.js'
import { criarAssistente } from '../src/assistente.js'
import { aplicarPerfil, exportarPerfil, modelo } from '../src/perfil.js'

const HORA = 3600 * 1000
// sábado, 12/12/2026, 15:00 em Brasília
const T0 = Date.UTC(2026, 11, 12, 18, 0, 0)
const log = { error: () => {}, info: () => {}, warn: () => {} }
const JID = '5551977776666@s.whatsapp.net'
const OGG = Buffer.concat([Buffer.from('OggS'), Buffer.alloc(20, 1), Buffer.from('OpusHead'), Buffer.alloc(400, 1)])

function montar ({ agora = T0, ia = null } = {}) {
  const banco = abrirBanco(':memory:')
  const pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'sit-'))
  let t = agora
  const enviado = []
  const envio = {
    enviarTexto: async (jid, texto) => enviado.push({ tipo: 'texto', jid, texto }),
    enviarAudio: async (jid, ogg, seg, op) => enviado.push({ tipo: 'audio', jid, bytes: ogg.length, op })
  }
  const s = criarSituacoes({ banco, envio, ia, pastaArquivos: pasta, agora: () => t, esperar: async () => {}, log })
  const avancar = (ms) => { t += ms }
  const msg = (texto, extra = {}) => ({ jid: JID, nomeWhatsapp: 'Maria', tipo: 'texto', texto, ...extra })
  banco.tocarCliente(JID, 'Maria', t)
  return { banco, s, enviado, avancar, msg, pasta, quando: () => t }
}

test('Normal não faz nada; situação manual responde uma vez e guarda todos os recados', async () => {
  const { banco, s, enviado, avancar, msg } = montar()
  assert.equal(await s.aoReceber(msg('oi')), null)
  assert.equal(enviado.length, 0)
  assert.match(s.definir('dormindo').texto, /Situação: Dormindo/)
  assert.equal(await s.aoReceber(msg('oi, tudo bem?')), 'tratada')
  assert.equal(enviado.length, 1)
  assert.equal(enviado[0].tipo, 'texto')
  assert.match(enviado[0].texto, /^Oi! Aqui é a assistente pessoal\. No momento não é possível atender/)
  assert.doesNotMatch(enviado[0].texto, /\{/)
  await s.aoReceber(msg('me liga quando puder'))
  assert.equal(enviado.length, 1, 'segunda mensagem não repete a resposta')
  assert.equal(banco.recadosNaoLidos().length, 2)
  assert.match(banco.anotacoes(JID)[0].texto, /^Recado \(Dormindo\): /)
  avancar(7 * HORA)
  await s.aoReceber(msg('voltei'))
  assert.equal(enviado.length, 2, 'passado o intervalo, responde de novo')
})

test('o nome da assistente e o do dono entram no texto, sem supor gênero', async () => {
  const { s, enviado, msg } = montar()
  s.configurar({ dono: 'Wiliam', assistente: 'Ágata' })
  s.definir('chamada')
  await s.aoReceber(msg('oi'))
  assert.equal(enviado[0].texto, 'Oi! Aqui é Ágata, assistente pessoal de Wiliam. No momento não é possível atender, porque está em uma chamada. Deixe o seu recado que eu aviso, tá?')
  assert.doesNotMatch(enviado[0].texto, /\b(ele|ela|dele|dela|ocupado|ocupada)\b/i)
})

test('áudio guardado sai no lugar do texto; texto que mudou volta ao texto', async () => {
  const { s, enviado, msg, avancar } = montar()
  s.definir('dormindo')
  const texto = s.textoFinal('dormindo')
  assert.equal(s.guardarAudio('dormindo', OGG, 'outro texto').ok, false)
  assert.equal(s.guardarAudio('dormindo', OGG, texto).ok, true)
  assert.equal(s.audioValido('dormindo'), true)
  assert.deepEqual(s.estado().precisam_audio, ['chamada', 'reuniao', 'fora'])
  await s.aoReceber(msg('oi'))
  assert.equal(enviado[0].tipo, 'audio')
  assert.deepEqual(enviado[0].op, { conferir: false })
  avancar(7 * HORA)
  s.salvarDefinicao('dormindo', { texto: 'Estou dormindo. Deixe recado.' })
  assert.equal(s.audioValido('dormindo'), false)
  await s.aoReceber(msg('oi de novo'))
  assert.equal(enviado[1].tipo, 'texto')
  assert.equal(enviado[1].texto, 'Estou dormindo. Deixe recado.')
})

test('formato audio_e_texto manda os dois; áudio que falha cai no texto', async () => {
  const { banco, s, msg } = montar()
  const enviado = []
  let falhar = false
  const s2 = criarSituacoes({
    banco,
    envio: {
      enviarTexto: async (jid, texto) => enviado.push('texto'),
      enviarAudio: async () => { if (falhar) throw new Error('sem áudio'); enviado.push('audio') }
    },
    pastaArquivos: s.estado() && fs.mkdtempSync(path.join(os.tmpdir(), 'sit2-')),
    agora: () => T0,
    esperar: async () => {},
    log
  })
  s2.definir('fora')
  s2.guardarAudio('fora', OGG, s2.textoFinal('fora'))
  s2.configurar({ formato: 'audio_e_texto' })
  await s2.aoReceber(msg('oi'))
  assert.deepEqual(enviado, ['audio', 'texto'])
  banco.apagarRespostaDaSituacao(JID)
  falhar = true
  enviado.length = 0
  await s2.aoReceber(msg('oi'))
  assert.deepEqual(enviado, ['texto'])
})

test('envio que falha não conta como respondido: tenta de novo na próxima mensagem', async () => {
  const banco = abrirBanco(':memory:')
  let falhar = true
  const enviado = []
  const s = criarSituacoes({
    banco,
    envio: { enviarTexto: async (jid, t) => { if (falhar) throw new Error('desconectado'); enviado.push(t) }, enviarAudio: async () => {} },
    agora: () => T0, esperar: async () => {}, log
  })
  banco.tocarCliente(JID, 'Maria', T0)
  s.definir('fora')
  await s.aoReceber({ jid: JID, tipo: 'texto', texto: 'oi' })
  assert.equal(enviado.length, 0)
  falhar = false
  await s.aoReceber({ jid: JID, tipo: 'texto', texto: 'oi?' })
  assert.equal(enviado.length, 1)
})

test('urgência: palavra, insistência e chamada repetida marcam o recado como urgente', async () => {
  const { banco, s, msg, avancar } = montar()
  s.definir('reuniao')
  await s.aoReceber(msg('é URGENTE, me liga'))
  assert.equal(banco.recadosNaoLidos()[0].urgente, 1)
  const outro = '5551900001111@s.whatsapp.net'
  banco.tocarCliente(outro, 'João', T0)
  for (const t of ['oi', 'alô', 'cadê você']) {
    await s.aoReceber({ jid: outro, nomeWhatsapp: 'João', tipo: 'texto', texto: t })
    avancar(60 * 1000)
  }
  const rs = banco.recadosNaoLidos().filter(r => r.jid === outro)
  assert.deepEqual(rs.map(r => r.urgente), [0, 0, 1])
  const terceiro = '5551900002222@s.whatsapp.net'
  await s.aoChamadaPerdida({ jid: terceiro, nome: 'Ana' })
  await s.aoChamadaPerdida({ jid: terceiro, nome: 'Ana' })
  assert.deepEqual(banco.recadosNaoLidos().filter(r => r.jid === terceiro).map(r => r.urgente), [0, 1])
})

test('áudio e imagem viram recado descrito; transcrição só com a opção ligada', async () => {
  const chamadas = []
  const ia = { transcrever: async (b) => { chamadas.push(b.length); return 'preciso do orçamento' } }
  const { banco, s, msg } = montar({ ia })
  s.definir('fora')
  const audio = (extra = {}) => msg('', { tipo: 'audio', segundos: 12, baixar: async () => Buffer.from('x'), ...extra })
  await s.aoReceber(audio())
  await s.aoReceber(msg('', { tipo: 'imagem' }))
  assert.equal(chamadas.length, 0, 'sem a opção ligada, o áudio não sai do celular')
  assert.deepEqual(banco.recadosNaoLidos().map(r => r.texto), ['mandou um áudio de 12 segundos', 'mandou uma imagem'])
  s.configurar({ transcrever: true })
  banco.apagarRespostaDaSituacao(JID)
  await s.aoReceber(audio())
  assert.equal(chamadas.length, 1)
  assert.match(banco.recadosNaoLidos().at(-1).texto, /Disse: preciso do orçamento/)
})

test('"quando ele volta?" recebe a resposta da volta uma vez', async () => {
  const { s, enviado, msg } = montar()
  s.salvarDefinicao('dormindo', { volta: 'Volto às 8 da manhã.' })
  s.definir('dormindo')
  await s.aoReceber(msg('oi'))
  await s.aoReceber(msg('que horas volta?'))
  await s.aoReceber(msg('e quando volta?'))
  assert.deepEqual(enviado.map(e => e.texto).slice(1), ['Volto às 8 da manhã.'])
})

test('chamada do WhatsApp liga a situação "Em chamada" e acaba sozinha sem o aviso do Lançador', async () => {
  const { s, avancar } = montar()
  assert.equal(s.efetiva().id, 'normal')
  s.gatilho('chamada', true)
  assert.equal(s.efetiva().id, 'chamada')
  avancar(60 * 1000)
  assert.equal(s.efetiva().id, 'chamada')
  avancar(40 * 1000)
  assert.equal(s.efetiva().id, 'normal', 'o Lançador parou de avisar: a chamada acabou')
  s.gatilho('chamada', true)
  s.gatilho('chamada', false)
  assert.equal(s.efetiva().id, 'normal')
})

test('prioridade: chamada vale mais que a escolha manual, que vale mais que Não perturbe e horário', () => {
  const { s } = montar()
  s.configurar({ nao_perturbe: 'reuniao' })
  s.definirHorarios([{ situacao: 'dormindo', de: '10:00', ate: '20:00', dias: '0123456' }]) // 15h em Brasília: vale
  assert.equal(s.efetiva().origem, 'horario')
  s.gatilho('nao_perturbe', true)
  assert.deepEqual([s.efetiva().id, s.efetiva().origem], ['reuniao', 'nao_perturbe'])
  s.definir('fora')
  assert.deepEqual([s.efetiva().id, s.efetiva().origem], ['fora', 'manual'])
  s.gatilho('chamada', true)
  assert.equal(s.efetiva().id, 'chamada')
})

test('horário que vira a meia-noite, dias da semana e "volta ao normal" até o fim da janela', () => {
  // sábado 12/12/2026, 02:00 em Brasília
  const t = Date.UTC(2026, 11, 12, 5, 0, 0)
  const { s, avancar } = montar({ agora: t })
  assert.equal(s.definirHorarios([{ situacao: 'dormindo', de: '23:00', ate: '07:00', dias: '5' }]).ok, true) // noites de sexta
  assert.equal(s.efetiva().id, 'dormindo', 'sábado às 2h ainda é a noite de sexta')
  s.definir('normal')
  assert.equal(s.efetiva().id, 'normal', 'ela mandou voltar ao normal: vale até acabar a janela')
  avancar(6 * HORA) // 08:00
  assert.equal(s.efetiva().id, 'normal')
  avancar(15 * HORA) // 23:00 de sábado: não é noite de sexta
  assert.equal(s.efetiva().id, 'normal')
  avancar(24 * HORA) // 23:00 de domingo: ainda não
  avancar(5 * 24 * HORA) // 23:00 de sexta seguinte
  assert.equal(s.efetiva().id, 'dormindo', 'o horário volta a valer na noite seguinte')
})

test('situação com prazo termina sozinha', () => {
  const { s, avancar } = montar()
  const j = s.definir('reuniao', { horas: 2 })
  assert.match(j.texto, /até as 17 horas/)
  avancar(HORA)
  assert.equal(s.efetiva().id, 'reuniao')
  avancar(2 * HORA)
  assert.equal(s.efetiva().id, 'normal')
})

test('situação Automático manda o assistente seguir o perfil mesmo com o bot quieto no modo da Ágata', async () => {
  const banco = abrirBanco(':memory:')
  aplicarPerfil(banco, modelo('duvidas'))
  banco.salvarAjuste('modo_atendimento', 'agata')
  const enviadas = []
  const envio = { enviarTexto: async (jid, texto) => enviadas.push(texto), enviarArquivo: async () => {}, enviarTextoMago: async () => {}, enviarArquivoMago: async () => {}, enviarAudio: async () => {} }
  const s = criarSituacoes({ banco, envio, pastaArquivos: os.tmpdir(), agora: () => T0, esperar: async () => {}, log })
  const bot = criarAssistente({ banco, envio, pastaArquivos: os.tmpdir(), situacoes: s, agora: () => T0, log })
  await bot.mensagemDoCliente({ jid: JID, nomeWhatsapp: 'Maria', tipo: 'texto', texto: 'oi' })
  assert.equal(enviadas.length, 0, 'modo da Ágata: o bot fica quieto')
  s.definir('automatico')
  await bot.mensagemDoCliente({ jid: JID, nomeWhatsapp: 'Maria', tipo: 'texto', texto: 'oi' })
  assert.equal(enviadas.length, 1, 'Automático: o menu do perfil responde')
  assert.match(enviadas[0], /Escolha o assunto/)
  s.definir('dormindo')
  await bot.mensagemDoCliente({ jid: JID, nomeWhatsapp: 'Maria', tipo: 'texto', texto: 'oi' })
  assert.match(enviadas[1], /não é possível atender/)
  assert.equal(banco.recadosNaoLidos().length, 1)
})

test('contato pessoal nunca recebe resposta, só um aviso; quem você assumiu na conversa fica quieto', async () => {
  const banco = abrirBanco(':memory:')
  const enviadas = []
  const envio = { enviarTexto: async (jid, texto) => enviadas.push(texto), enviarArquivo: async () => {}, enviarTextoMago: async () => {}, enviarArquivoMago: async () => {}, enviarAudio: async () => {} }
  const s = criarSituacoes({ banco, envio, pastaArquivos: os.tmpdir(), agora: () => T0, esperar: async () => {}, log })
  const bot = criarAssistente({ banco, envio, pastaArquivos: os.tmpdir(), situacoes: s, agora: () => T0, log })
  banco.tocarCliente(JID, 'Mãe', T0)
  assert.equal(s.passa('mãe', true).ok, true)
  s.definir('dormindo')
  await bot.mensagemDoCliente({ jid: JID, nomeWhatsapp: 'Mãe', tipo: 'texto', texto: 'filho, me liga' })
  assert.equal(enviadas.length, 0)
  assert.equal(banco.recadosNaoLidos().length, 0)
  const outro = '5551900003333@s.whatsapp.net'
  banco.tocarCliente(outro, 'Cliente', T0)
  banco.pausar(outro, T0 + HORA) // você respondeu na mão: o assistente fica quieto
  await bot.mensagemDoCliente({ jid: outro, nomeWhatsapp: 'Cliente', tipo: 'texto', texto: 'oi' })
  assert.equal(enviadas.length, 0)
  assert.equal(s.passa('mãe', false).ok, true)
  assert.equal(banco.cliente(JID).ignorado, 0)
})

test('chamada perdida: responde em situação que responde; Normal só responde se houver texto', async () => {
  const { banco, s, enviado } = montar()
  assert.equal(await s.aoChamadaPerdida({ jid: JID, nome: 'Maria' }), null)
  assert.equal(enviado.length, 0)
  s.configurar({ texto_chamada_normal: 'Vi que você ligou. Já retorno.' })
  banco.apagarRespostaDaSituacao(JID)
  assert.equal(await s.aoChamadaPerdida({ jid: JID, nome: 'Maria' }), 'texto')
  assert.equal(enviado[0].texto, 'Vi que você ligou. Já retorno.')
  assert.equal(await s.aoChamadaPerdida({ jid: JID, nome: 'Maria' }), null, 'não repete dentro do intervalo')
  s.definir('chamada')
  banco.apagarRespostaDaSituacao(JID)
  assert.equal(await s.aoChamadaPerdida({ jid: JID, nome: 'Maria', video: true }), 'tratada')
  assert.match(banco.recadosNaoLidos().at(-1).texto, /ligou por vídeo e não foi atendido/)
  s.configurar({ chamada_perdida: false })
  banco.apagarRespostaDaSituacao(JID)
  const antes = enviado.length
  await s.aoChamadaPerdida({ jid: JID, nome: 'Maria' })
  assert.equal(enviado.length, antes, 'com a opção desligada só guarda o recado')
})

test('resumo agrupa por pessoa, põe urgente primeiro e marca como lido', async () => {
  const { banco, s, msg } = montar()
  assert.equal(s.resumo().texto, 'Nenhum recado novo.')
  s.definir('fora')
  await s.aoReceber(msg('me retorna'))
  const b = '5551900004444@s.whatsapp.net'
  banco.tocarCliente(b, 'Bia', T0)
  await s.aoReceber({ jid: b, nomeWhatsapp: 'Bia', tipo: 'texto', texto: 'socorro, o carro quebrou' })
  const r = s.resumo()
  assert.equal(r.total, 2)
  assert.match(r.texto, /^2 recados, de 2 pessoas\. Urgente, Bia: socorro, o carro quebrou\. Maria: me retorna\.$/)
  assert.equal(banco.recadosNaoLidos().length, 2, 'só ouvir não marca como lido')
  s.resumo({ marcar: true })
  assert.equal(banco.recadosNaoLidos().length, 0)
})

test('criar, editar e apagar situações; horários inválidos são recusados', () => {
  const { s } = montar()
  assert.equal(s.salvarDefinicao('', { nome: 'Academia' }).ok, false, 'sem texto não cria')
  const r = s.salvarDefinicao('', { nome: 'Academia', texto: 'Estou na academia. Deixe recado.' })
  assert.equal(r.ok, true)
  assert.equal(r.id, 'academia')
  assert.equal(s.salvarDefinicao('', { nome: 'Academia', texto: 'x' }).ok, false, 'nome repetido')
  assert.equal(s.definir('academia').ok, true)
  assert.equal(s.definirHorarios([{ situacao: 'academia', de: '06:00', ate: '07:00', dias: '135' }]).ok, true)
  assert.equal(s.definirHorarios([{ situacao: 'normal', de: '06:00', ate: '07:00' }]).ok, false)
  assert.equal(s.definirHorarios([{ situacao: 'fora', de: '6h', ate: '07:00' }]).ok, false)
  assert.equal(s.definirHorarios([{ situacao: 'fora', de: '07:00', ate: '07:00' }]).ok, false)
  assert.equal(s.remover('academia').ok, true)
  assert.equal(s.estado().horarios.length, 0, 'o horário da situação apagada some junto')
  assert.equal(s.efetiva().id, 'normal')
  assert.equal(s.remover('chamada').ok, false, 'nada para desfazer')
  s.salvarDefinicao('chamada', { texto: 'Em chamada.' })
  assert.equal(s.textoFinal('chamada'), 'Em chamada.')
  assert.equal(s.remover('chamada').ok, true)
  assert.match(s.textoFinal('chamada'), /^Oi! Aqui é/)
  assert.equal(s.definir('naoexiste').ok, false)
  assert.equal(s.configurar({ intervalo_horas: 500 }).ok, false)
})

test('verificar: ao sair de uma situação que respondia, avisa os recados; apaga recados antigos', async () => {
  const { banco, s, msg, avancar } = montar()
  const saidas = []
  const escrever = process.stdout.write.bind(process.stdout)
  process.env.AVISOS_APP = '1'
  process.stdout.write = (c, ...r) => { if (String(c).startsWith('@@aviso')) { saidas.push(JSON.parse(String(c).slice(7))); return true } return escrever(c, ...r) }
  try {
    s.verificar()
    s.definir('dormindo', { horas: 1 })
    s.verificar() // entrou: manual não anuncia
    await s.aoReceber(msg('me liga'))
    avancar(2 * HORA)
    s.verificar()
  } finally { process.stdout.write = escrever; delete process.env.AVISOS_APP }
  const rec = saidas.find(a => a.titulo === 'Recados')
  assert.ok(rec, 'avisou os recados')
  assert.match(rec.texto, /1 recado, de 1 pessoa\. Maria: me liga\./)
  banco.criarRecado({ jid: JID, tipo: 'texto', texto: 'velho' }, T0 - 200 * 24 * HORA)
  s.verificar()
  assert.equal(banco.recadosRecentes().some(r => r.texto === 'velho'), false)
})

test('perfil leva textos, horários e regras das situações; perfil sem o bloco não mexe nelas', () => {
  const a = montar()
  a.s.salvarDefinicao('dormindo', { texto: 'Dormindo. Recado, por favor.' })
  a.s.definirHorarios([{ situacao: 'dormindo', de: '23:00', ate: '07:00', dias: '0123456' }])
  a.s.configurar({ dono: 'Wiliam', intervalo_horas: 3, transcrever: true })
  const p = exportarPerfil(a.banco)
  assert.equal(p.situacoes.defs.dormindo.texto, 'Dormindo. Recado, por favor.')
  assert.equal(p.situacoes.ajustes.situacao_intervalo_horas, '3')
  assert.equal(JSON.stringify(p).includes('Wiliam'), false, 'o seu nome não vai no perfil')
  assert.equal(JSON.stringify(p).includes('situacao_transcrever'), false, 'a transcrição por IA não vai no perfil')
  const b = montar()
  aplicarPerfil(b.banco, p)
  assert.equal(b.s.textoFinal('dormindo'), 'Dormindo. Recado, por favor.')
  assert.equal(b.s.estado().horarios.length, 1)
  assert.equal(b.s.estado().config.intervalo_horas, 3)
  assert.equal(b.s.estado().config.transcrever, false)
  const velho = { ...p }
  delete velho.situacoes
  b.s.salvarDefinicao('fora', { texto: 'Fora daqui.' })
  aplicarPerfil(b.banco, velho)
  assert.equal(b.s.textoFinal('fora'), 'Fora daqui.', 'perfil antigo não apaga o que você configurou')
})

function wavDe (segundos, taxa = 24000) {
  const n = Math.round(segundos * taxa)
  const pcm = Buffer.alloc(n * 2)
  for (let i = 0; i < n; i++) pcm.writeInt16LE(Math.round(Math.sin(i / 20) * 8000), i * 2)
  const cab = Buffer.alloc(44)
  cab.write('RIFF', 0); cab.writeUInt32LE(36 + pcm.length, 4); cab.write('WAVEfmt ', 8); cab.writeUInt32LE(16, 16)
  cab.writeUInt16LE(1, 20); cab.writeUInt16LE(1, 22); cab.writeUInt32LE(taxa, 24); cab.writeUInt32LE(taxa * 2, 28)
  cab.writeUInt16LE(2, 32); cab.writeUInt16LE(16, 34); cab.write('data', 36); cab.writeUInt32LE(pcm.length, 40)
  return Buffer.concat([cab, pcm])
}

test('áudio de fora (WAV ou OGG/Opus) vale; formato que não serve é recusado; apagar volta ao texto', async () => {
  const { s, enviado, msg } = montar()
  s.definir('dormindo')
  const texto = s.textoFinal('dormindo')
  assert.equal(s.guardarAudio('dormindo', Buffer.from('ID3 isto é mp3'.padEnd(300, 'x')), texto).ok, false)
  assert.equal(s.guardarAudio('dormindo', Buffer.concat([Buffer.from('OggS'), Buffer.alloc(300, 1)]), texto).ok, false, 'OGG que não é Opus não serve')
  assert.equal(s.guardarAudio('dormindo', wavDe(3), texto).ok, true)
  assert.equal(s.audioValido('dormindo'), true)
  assert.ok(s.caminhoAudio('dormindo'))
  await s.aoReceber(msg('oi'))
  assert.equal(enviado[0].tipo, 'audio')
  assert.equal(s.apagarAudio('dormindo').ok, true)
  assert.equal(s.caminhoAudio('dormindo'), null)
  assert.equal(s.apagarAudio('dormindo').ok, false)
})

test('voz do Gemini: desligada por padrão, e só gera depois de ligar', async () => {
  let chamadas = 0
  const ia = { falar: async (texto, voz) => { chamadas++; return wavDe(2) } }
  const { s } = montar({ ia })
  assert.match((await s.gerarVoz('dormindo')).texto, /desligada/)
  assert.equal(chamadas, 0, 'nada sai do celular sem ligar')
  s.configurar({ tts: true, voz: 'Kore' })
  assert.equal((await s.gerarVoz('dormindo')).ok, true)
  assert.equal(chamadas, 1)
  assert.equal(s.audioValido('dormindo'), true)
  assert.equal((await s.gerarVoz('normal')).ok, false)
  const m2 = montar({ ia: { falar: async () => { throw new Error('sem internet') } } })
  m2.s.configurar({ tts: true })
  assert.match((await m2.s.gerarVoz('fora')).texto, /Não consegui gerar a voz: sem internet/)
})

test('sem o Lançador: tudo (situação, horário, áudio, recado) funciona só com o painel e o WhatsApp', async () => {
  // nenhuma rota /api/lancador é usada aqui: só as funções que o painel e o WhatsApp chamam
  const { banco, s, enviado, msg, avancar } = montar()
  s.configurar({ dono: 'Wiliam', assistente: 'Ágata' })
  assert.equal(s.definirHorarios([{ situacao: 'dormindo', de: '15:00', ate: '16:00', dias: '6' }]).ok, true)
  assert.equal(s.estado().situacao, 'dormindo')
  assert.equal(s.guardarAudio('dormindo', wavDe(2), s.textoFinal('dormindo')).ok, true)
  assert.equal(await s.aoReceber(msg('oi')), 'tratada')
  assert.equal(enviado[0].tipo, 'audio')
  assert.equal(banco.recadosNaoLidos().length, 1)
  assert.match(s.resumo({ marcar: true }).texto, /1 recado/)
  avancar(2 * HORA)
  s.verificar()
  assert.equal(s.estado().situacao, 'normal')
})

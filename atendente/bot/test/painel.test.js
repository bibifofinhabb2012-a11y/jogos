import { test, before, after } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { abrirBanco } from '../src/db.js'
import { criarAssistente } from '../src/assistente.js'
import { aplicarPerfil, modelo } from '../src/perfil.js'
import { criarPainel } from '../src/painel/app.js'
import { criarEnvios } from '../src/envios.js'
import { hashSenha } from '../src/painel/acesso.js'

let servidor, base, banco, bot, enviadas, audios, pastaDados
const log = { error: () => {}, info: () => {}, warn: () => {} }

before(async () => {
  const pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'painel-'))
  pastaDados = pasta
  banco = abrirBanco(':memory:')
  aplicarPerfil(banco, modelo('mago'))
  enviadas = []
  audios = []
  const envio = {
    enviarTexto: async (jid, texto) => enviadas.push({ jid, texto }),
    enviarArquivo: async () => {},
    enviarTextoMago: async (texto) => enviadas.push({ jid: 'MAGO', texto }),
    enviarArquivoMago: async () => {},
    enviarAudio: async (jid, ogg) => audios.push({ jid, bytes: ogg.length })
  }
  const whatsapp = {
    estado: { situacao: 'conectado', numero: '5551900000000' },
    envio,
    jidDoTelefone: async (t) => `${t}@s.whatsapp.net`,
    resolverPorNome: (nome, dica) => ((/ana/i.test(nome || '') || /domingo/i.test(dica || '')) ? '5551977776666@s.whatsapp.net' : null),
    diagnostico: () => ({ recentes: 2, recentes10min: 1, contatos: 3, clientes: 1, conectado: true }),
    qrImagem: async () => null,
    pedirCodigoPareamento: async () => 'ABCD1234'
  }
  bot = criarAssistente({ banco, envio, pastaArquivos: pasta, log })
  banco.criarUsuario({ nome: 'Ricardo', usuario: 'ricardo', senha: hashSenha('senha-boa-123'), telefone: '5551999990000' })
  banco.criarUsuario({ nome: 'Mago', telefone: '5551988880000' })
  const envios = criarEnvios({ banco, envio, log, pausa: () => 0 })
  const app = criarPainel({ tokenApp: 'codigo-do-app', banco, assistente: bot, whatsapp, envios, pastaArquivos: pasta, pastaDados: pasta, enderecoPublico: 'https://painel.teste', log })
  await new Promise(r => { servidor = app.listen(0, r) })
  base = `http://127.0.0.1:${servidor.address().port}`
})
after(() => servidor.close())

async function pedir (caminho, { cookie, form } = {}) {
  const r = await fetch(base + caminho, {
    method: form ? 'POST' : 'GET',
    redirect: 'manual',
    headers: { ...(cookie ? { cookie } : {}), ...(form ? { 'content-type': 'application/x-www-form-urlencoded' } : {}) },
    body: form ? new URLSearchParams(form).toString() : undefined
  })
  return { status: r.status, local: r.headers.get('location'), cookie: r.headers.get('set-cookie')?.split(';')[0], corpo: await r.text() }
}
async function seguir (r, cookie) {
  return r.local ? pedir(r.local, { cookie }) : r
}

test('sem login vai para a tela de entrar', async () => {
  const r = await pedir('/pedidos')
  assert.equal(r.status, 302)
  assert.equal(r.local, '/entrar')
  const t = await pedir('/entrar')
  assert.match(t.corpo, /<html lang="pt-BR">/)
  assert.match(t.corpo, /<label for="telefone">/)
})

test('senha errada e certa', async () => {
  const e = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'errada' } })
  assert.equal(e.status, 401)
  assert.match(e.corpo, /role="alert"/)
  const ok = await pedir('/entrar/senha', { form: { usuario: 'Ricardo', senha: 'senha-boa-123' } })
  assert.equal(ok.status, 302)
  assert.match(ok.cookie, /^sessao=/)
  const inicio = await pedir('/', { cookie: ok.cookie })
  assert.match(inicio.corpo, /Olá, Ricardo/)
})

test('código pelo WhatsApp: vem primeiro na mensagem, errado conta tentativa', async () => {
  enviadas = []
  const r = await pedir('/entrar/whatsapp', { form: { telefone: '(51) 98888-0000', forma: 'codigo' } })
  assert.match(r.corpo, /Digite o código/)
  const msg = enviadas.at(-1)
  assert.equal(msg.jid, '5551988880000@s.whatsapp.net')
  const codigo = msg.texto.match(/^(\d{6}) é o seu código/)[1]
  const errado = await pedir('/entrar/codigo', { form: { telefone: '51988880000', codigo: codigo === '000000' ? '111111' : '000000' } })
  assert.match(errado.corpo, /Código errado/)
  const ok = await pedir('/entrar/codigo', { form: { telefone: '51988880000', codigo } })
  assert.equal(ok.status, 302)
  assert.match(ok.cookie, /^sessao=/)
  const denovo = await pedir('/entrar/codigo', { form: { telefone: '51988880000', codigo } })
  assert.match(denovo.corpo, /venceu ou não existe/)
})

test('link pelo WhatsApp entra uma vez só; número não cadastrado não recebe nada', async () => {
  enviadas = []
  await pedir('/entrar/whatsapp', { form: { telefone: '51988880000', forma: 'link' } })
  const url = enviadas.at(-1).texto.match(/https:\/\/painel\.teste(\/entrar\/link\/\S+)/)[1]
  const ok = await pedir(url)
  assert.equal(ok.status, 302)
  assert.match(ok.cookie, /^sessao=/)
  assert.equal((await pedir(url)).status, 410)

  enviadas = []
  const r = await pedir('/entrar/whatsapp', { form: { telefone: '51977770000', forma: 'link' } })
  assert.match(r.corpo, /Se este número estiver cadastrado/)
  assert.equal(enviadas.length, 0)
})

test('todas as páginas abrem e mudanças no painel valem no assistente', async () => {
  const { cookie } = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })
  for (const p of ['/', '/pedidos', '/servicos', '/mensagens', '/mensagens/resumo', '/pix', '/contatos', '/ajustes', '/whatsapp', '/usuarios', '/conta', '/perfil', '/envios', '/agenda', '/espera', '/fichas', '/resumo', '/situacoes']) {
    const r = await pedir(p, { cookie })
    assert.equal(r.status, 200, p)
    assert.match(r.corpo, /<h1>/, p)
    assert.match(r.corpo, /aria-current="page"/, p)
  }

  // Preço novo
  const cartas = banco.todosItens().find(i => i.nome === 'Pergunta única')
  let r = await pedir(`/servicos/${cartas.id}`, { cookie, form: { nome: 'Pergunta única', preco: '25', disponivel: 'on' } })
  r = await seguir(r, cookie)
  assert.match(r.corpo, /role="status" tabindex="-1">Salvo\. Pergunta única: R\$ 25\./)
  assert.match(r.corpo, /<title>Salvo\. Pergunta única/)

  // Runas disponível
  const runas = banco.todosItens().find(i => i.nome === 'Runas')
  await pedir(`/servicos/${runas.id}`, { cookie, form: { nome: 'Runas', titulo: 'Runas. Escolha:', no_nome: 'on', disponivel: 'on' } })
  // Búzios desce uma posição
  const buzios = banco.todosItens().find(i => i.nome === 'Búzios')
  await pedir(`/servicos/${buzios.id}/mover`, { cookie, form: { direcao: '1' } })

  // Pix e mensagem
  await pedir('/pix', { cookie, form: { pix_tipo: 'Celular', pix_chave: '51999990000', pix_titular: 'Fulano de Tal', pix_banco: 'Inter' } })
  await pedir('/mensagens/menu_principal', { cookie, form: { corpo: 'Bem-vindo ao Mago.\n{opcoes}' } })

  enviadas = []
  const J = '5551922223333@s.whatsapp.net'
  const t = (x) => bot.mensagemDoCliente({ jid: J, tipo: 'texto', texto: x })
  await t('oi')
  assert.equal(enviadas.at(-1).texto, 'Bem-vindo ao Mago.\n1. Consultas\n2. Trabalho espiritual\n3. Falar com o Mago: R$ 10')
  await t('1')
  assert.match(enviadas.at(-1).texto, /1\. Cartas\n2\. Dados de Zé Pilintra\n3\. Búzios: R\$ 111\n4\. Runas\n/)
  await t('1')
  assert.match(enviadas.at(-1).texto, /1\. Pergunta única: R\$ 25/)
  await t('1'); await t('Ana Souza'); await t('03/05/1990')
  await bot.mensagemDoCliente({ jid: J, tipo: 'imagem', mimetype: 'image/jpeg', baixar: async () => Buffer.from('x') })
  assert.match(enviadas.at(-2).texto, /Tipo de chave: Celular\nChave: 51999990000\nTitular: Fulano de Tal\nBanco: Inter/)

  // Pedido aparece no painel e a ação de confirmar funciona
  const id = banco.pedidos().at(0).id
  r = await pedir(`/pedidos/${id}`, { cookie })
  assert.match(r.corpo, /alt="Foto do pedido \d+, de Ana Souza"/)
  r = await seguir(await pedir(`/pedidos/${id}/acao`, { cookie, form: { acao: 'confirmarPagamento' } }), cookie)
  assert.match(r.corpo, /Pedido \d+ confirmado/)
  assert.equal(banco.pedido(id).situacao, 'com_mago')

  // Arquivo exige login
  assert.equal((await pedir(`/arquivo/${id}/foto`)).status, 302)
  assert.equal((await pedir(`/arquivo/${id}/foto`, { cookie })).status, 200)

  // Comandos repetidos são recusados
  r = await seguir(await pedir('/ajustes', { cookie, form: { pausa_horas: '12', limite_horas: '24', retencao_dias: '90', aviso_numero: '', cmd_pagou: 'ok', cmd_assumir: 'ok', cmd_liberar: 'liberar', cmd_valor: 'valor', cmd_hoje: 'hoje', cmd_ajuda: 'ajuda', cmd_painel: 'painel' } }), cookie)
  assert.match(r.corpo, /role="alert"[^>]*>Dois comandos/)

  // Escape de HTML
  await pedir('/mensagens/nao_entendi', { cookie, form: { corpo: '<script>alert(1)</script>' } })
  r = await pedir('/mensagens', { cookie })
  assert.doesNotMatch(r.corpo, /<script>alert/)
})

test('perfil: exportar, ver modelo, trocar; envios: textos, teste e páginas', async () => {
  const { cookie } = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })
  const ex = await fetch(base + '/perfil/exportar?nome=Meu+Mago', { headers: { cookie } })
  assert.match(ex.headers.get('content-disposition'), /attachment; filename="perfil-meu-mago\.json"/)
  const perfil = await ex.json()
  assert.equal(perfil.nome, 'Meu Mago')
  assert.equal(perfil.ajustes.pix_chave, undefined)

  let r = await pedir('/perfil/modelo', { cookie, form: { id: 'mensagens' } })
  assert.match(r.corpo, /Trocar pelo perfil Mensagens programadas/)
  const conteudo = r.corpo.match(/<textarea name="conteudo" hidden aria-hidden="true">([\s\S]*?)<\/textarea>/)[1]
    .replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&')
  r = await seguir(await pedir('/perfil/importar', { cookie, form: { conteudo, confirmar: '1' } }), cookie)
  assert.match(r.corpo, /Pronto\. Agora o atendimento é Mensagens programadas/)
  assert.equal(banco.listas().length, 3)

  r = await seguir(await pedir('/perfil/importar', { cookie, form: { conteudo: '{"a":1}' } }), cookie)
  assert.match(r.corpo, /role="alert"[^>]*>O arquivo não é um perfil/)

  const prev = banco.listas()[1]
  r = await pedir(`/envios/${prev.id}`, { cookie })
  assert.equal(r.status, 200)
  assert.match(r.corpo, /<select id="signo" name="signo">/)
  r = await seguir(await pedir(`/envios/${prev.id}/textos`, { cookie, form: { signo: 'Leão', texto: 'Um.\n---\nDois.' } }), cookie)
  assert.match(r.corpo, /2 textos adicionados/)
  enviadas = []
  r = await seguir(await pedir(`/envios/${prev.id}/enviar`, { cookie, form: { teste: '1' } }), cookie)
  assert.match(r.corpo, /Teste de a previsão da semana do seu signo enviado/)
  assert.match(enviadas.at(-1).texto, /^Teste de .*\n\nPrevisão da semana para Leão\n\nUm\./)
  r = await seguir(await pedir(`/envios/${prev.id}`, { cookie, form: { nome: prev.nome, horario: '25:00', dia1: 'on', modo: 'fila', modelo: '{conteudo}' } }), cookie)
  assert.match(r.corpo, /Horário inválido/)
  r = await seguir(await pedir(`/envios/${prev.id}`, { cookie, form: { nome: prev.nome, ativa: 'on', horario: '09:30', dia1: 'on', dia3: 'on', modo: 'fila', por_signo: 'on', modelo: '{signo}: {conteudo}' } }), cookie)
  assert.match(r.corpo, /Salvo\. a previsão da semana do seu signo: às segundas e quartas, às 09:30/)
  for (const p of ['/envios', '/servicos', `/servicos/${banco.todosItens()[0].id}`, `/envios/${prev.id}/texto/${banco.conteudos(prev.id)[0].id}`]) {
    assert.equal((await pedir(p, { cookie })).status, 200, p)
  }
})

test('Lançador: sem código não entra; com código vê o estado e confirma pagamento', async () => {
  const api = async (caminho, { token, corpo } = {}) => {
    const r = await fetch(base + '/api/lancador' + caminho, {
      method: corpo ? 'POST' : 'GET',
      headers: { ...(token ? { authorization: 'Bearer ' + token } : {}), ...(corpo ? { 'content-type': 'application/json' } : {}) },
      body: corpo ? JSON.stringify(corpo) : undefined
    })
    return { status: r.status, j: await r.json() }
  }
  let r = await api('/saude')
  assert.deepEqual(r.j, { ok: true, conectado: true })
  r = await api('/estado')
  assert.equal(r.status, 401) // sem ligação ainda
  const token = 'a'.repeat(40)
  r = await api('/estado', { token })
  assert.equal(r.status, 401) // nenhum código guardado
  fs.writeFileSync(path.join(pastaDados, 'lancador.json'), JSON.stringify({ token }))
  r = await api('/estado', { token: 'b'.repeat(40) })
  assert.equal(r.status, 401)
  r = await api('/estado', { token })
  assert.equal(r.status, 200)
  assert.match(r.j.texto, /^WhatsApp conectado\. /)

  const item = banco.todosItens().find(i => i.tipo === 'servico') || banco.todosItens()[0]
  const id = banco.criarPedido({ cliente_jid: '5551977776666@s.whatsapp.net', item_id: item.id, servico: item.nome, nome: 'Ana Souza', preco: 5000, situacao: 'conferir' }, Date.now())
  r = await api('/pedidos', { token })
  assert.match(r.j.texto, new RegExp(`Pedido ${id}, Ana Souza`))
  r = await api(`/pedido/${id}`, { token })
  assert.match(r.j.texto, new RegExp(`^Pedido ${id}, Ana Souza, `))
  r = await api('/pedido/99999', { token })
  assert.equal(r.status, 404)
  r = await api('/pedido', { token, corpo: { acao: 'pagou', id } })
  assert.equal(r.j.ok, true)
  assert.match(r.j.texto, new RegExp(`Pedido ${id} confirmado`))
  r = await api('/pedido', { token, corpo: { acao: 'voar', id } })
  assert.equal(r.status, 400)
  r = await api('/enviar', { token, corpo: { lista: 'lista que não existe' } })
  assert.equal(r.j.ok, false)
})

test('Lançador: modo de atendimento (robô/Ágata/recado) e resumo do perfil', async () => {
  const api = async (caminho, { token, corpo } = {}) => {
    const r = await fetch(base + '/api/lancador' + caminho, {
      method: corpo ? 'POST' : 'GET',
      headers: { ...(token ? { authorization: 'Bearer ' + token } : {}), ...(corpo ? { 'content-type': 'application/json' } : {}) },
      body: corpo ? JSON.stringify(corpo) : undefined
    })
    return { status: r.status, j: await r.json() }
  }
  const token = 'a'.repeat(40)
  fs.writeFileSync(path.join(pastaDados, 'lancador.json'), JSON.stringify({ token }))
  // começa como robô
  let r = await api('/modo', { token })
  assert.equal(r.j.modo, 'robo')
  r = await api('/estado', { token })
  assert.equal(r.j.modo, 'robo')
  // troca para Ágata
  r = await api('/modo', { token, corpo: { modo: 'agata' } })
  assert.equal(r.j.ok, true)
  assert.equal(r.j.modo, 'agata')
  assert.equal(banco.ajuste('modo_atendimento'), 'agata')
  r = await api('/estado', { token })
  assert.equal(r.j.modo, 'agata')
  // modo inválido: 400
  r = await api('/modo', { token, corpo: { modo: 'voar' } })
  assert.equal(r.status, 400)
  assert.equal(banco.ajuste('modo_atendimento'), 'agata')
  // resumo do perfil para a IA
  r = await api('/perfil', { token })
  assert.equal(r.j.ok, true)
  assert.equal(typeof r.j.resumo, 'string')
  // volta para robô (para não atrapalhar outros testes)
  r = await api('/modo', { token, corpo: { modo: 'robo' } })
  assert.equal(r.j.modo, 'robo')
})

test('Ágata: no modo agata/recado o bot não roda o menu', async () => {
  banco.salvarAjuste('modo_atendimento', 'agata')
  enviadas = []
  await bot.mensagemDoCliente({ jid: '5551911112222@s.whatsapp.net', nomeWhatsapp: 'Cliente Novo', texto: 'oi', tipo: 'texto' })
  assert.equal(enviadas.length, 0) // ficou quieto, a Ágata é quem responde
  banco.salvarAjuste('modo_atendimento', 'robo')
  enviadas = []
  await bot.mensagemDoCliente({ jid: '5551911113333@s.whatsapp.net', nomeWhatsapp: 'Outro', texto: 'oi', tipo: 'texto' })
  assert.ok(enviadas.length >= 1) // no modo robô, o menu responde
})

test('Lançador: áudio da Ágata vira nota de voz para a conversa achada pelo nome', async () => {
  const token = 'a'.repeat(40)
  fs.writeFileSync(path.join(pastaDados, 'lancador.json'), JSON.stringify({ token }))
  const mandarAudio = async (nome, corpo, dica) => {
    const headers = { authorization: 'Bearer ' + token, 'content-type': 'application/ogg' }
    if (nome != null) headers['x-nome'] = Buffer.from(nome, 'utf8').toString('base64')
    if (dica != null) headers['x-dica'] = Buffer.from(dica, 'utf8').toString('base64')
    const r = await fetch(base + '/api/lancador/audio', { method: 'POST', headers, body: corpo })
    return { status: r.status, j: await r.json() }
  }
  const ogg = Buffer.concat([Buffer.from('OggS'), Buffer.alloc(496, 7)]) // começa com OggS: a rota manda como está
  audios = []
  let r = await mandarAudio('Ana Souza', ogg)
  assert.equal(r.status, 200)
  assert.equal(r.j.ok, true)
  assert.equal(audios.length, 1)
  assert.equal(audios[0].jid, '5551977776666@s.whatsapp.net')
  assert.equal(audios[0].bytes, 500)
  // acha pela mensagem recebida (dica) mesmo sem nome que bata
  r = await mandarAudio('Apelido Que Não Bate', ogg, 'Você vai no almoço domingo?')
  assert.equal(r.j.ok, true)
  assert.equal(audios.length, 2)
  // nome que o Atendente não conhece e sem dica: não manda e explica
  r = await mandarAudio('Fulano Desconhecido', ogg)
  assert.equal(r.j.ok, false)
  assert.equal(audios.length, 2)
  // sem o cabeçalho do nome: erro
  r = await fetch(base + '/api/lancador/audio', {
    method: 'POST', headers: { authorization: 'Bearer ' + token, 'content-type': 'application/ogg' }, body: ogg
  })
  assert.equal(r.status, 400)
})

test('Lançador: fichas, resumo, agenda, lista de espera e leitura de comprovante', async () => {
  const token = 'c'.repeat(40)
  fs.writeFileSync(path.join(pastaDados, 'lancador.json'), JSON.stringify({ token }))
  const api = async (caminho, corpo) => {
    const r = await fetch(base + '/api/lancador' + caminho, {
      method: corpo ? 'POST' : 'GET',
      headers: { authorization: 'Bearer ' + token, ...(corpo ? { 'content-type': 'application/json' } : {}) },
      body: corpo ? JSON.stringify(corpo) : undefined
    })
    return { status: r.status, j: await r.json() }
  }
  banco.tocarCliente('5551911112222@s.whatsapp.net', 'Helena Rocha', Date.now())
  banco.tocarCliente('5551933334444@s.whatsapp.net', 'Heloísa Dias', Date.now())

  let r = await api('/ficha?nome=helena')
  assert.equal(r.j.ok, true)
  assert.match(r.j.texto, /Helena Rocha/)
  r = await api('/ficha?nome=hel')
  assert.equal(r.j.ok, false)
  assert.equal(r.j.varios.length, 2)
  r = await api('/anotacao', { nome: 'helena', texto: 'prefere à tarde' })
  assert.equal(r.status, 200)
  r = await api('/ficha?nome=helena')
  assert.match(r.j.texto, /prefere à tarde/)
  assert.equal((await api('/sumidos')).j.ok, true)

  assert.equal((await api('/resumo', { horario: '25:00' })).status, 400)
  assert.equal((await api('/resumo', { horario: '20:00' })).j.horario, '20:00')
  assert.match((await api('/resumo')).j.texto, /^Resumo de hoje\./)

  r = await api('/agenda', { nome: 'helena', quando: 'amanhã 15:00', servico: 'Consulta' })
  assert.equal(r.j.ok, true, r.j.texto)
  const id = r.j.id
  assert.equal((await api('/agenda', { nome: 'heloisa', quando: 'amanhã 15:00' })).j.ok, false) // conflito
  assert.match((await api('/agenda?dia=amanhã')).j.texto, /1 horário amanhã: 15:00, Helena Rocha/)
  assert.match((await api('/agenda/proximos')).j.texto, /Helena Rocha/)
  assert.equal((await api('/lembrete', { horas: 500 })).status, 400)
  assert.equal((await api('/lembrete', { horas: 12 })).j.ok, true)

  assert.equal((await api('/espera', { nome: 'heloisa' })).j.ok, true)
  assert.match((await api('/espera')).j.texto, /Heloísa Dias, qualquer dia/)
  r = await api('/agenda/cancelar', { id })
  assert.match(r.j.texto, /Na lista de espera: Heloísa Dias/)
  const antes = enviadas.length
  assert.match((await api('/vagas')).j.texto, /Esperando: Heloísa Dias/)
  assert.equal(enviadas.length, antes) // consultar vagas não manda nada
  r = await api('/vagas/oferecer', { vaga: id })
  assert.equal(r.j.ok, true)
  assert.equal(enviadas.at(-1).jid, '5551933334444@s.whatsapp.net')

  assert.equal((await api('/comprovante-ia', { ligado: true })).status, 400) // sem chave do Gemini
  banco.salvarAjuste('ia_chave_gemini', 'x'.repeat(20))
  assert.equal((await api('/comprovante-ia', { ligado: true })).j.ligado, true)
  assert.equal((await api('/comprovante-ia')).j.ligado, true)
  assert.equal((await api('/comprovante-ia', { ligado: false })).j.ligado, false)
})

test('painel: agenda, lista de espera, fichas e resumo funcionam pelas telas', async () => {
  const { cookie } = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })
  const jidA = '5551955550001@s.whatsapp.net'
  const jidB = '5551955550002@s.whatsapp.net'
  banco.tocarCliente(jidA, 'Paula Teles', Date.now())
  banco.tocarCliente(jidB, 'Quitéria Alves', Date.now())
  const amanha = new Date(Date.now() + 2 * 24 * 3600 * 1000).toISOString().slice(0, 10)

  let r = await seguir(await pedir('/agenda/marcar', { cookie, form: { jid: jidA, dia: amanha, hora: '15:00', servico: 'Consulta', duracao: '60' } }), cookie)
  assert.match(r.corpo, /role="status"[^>]*>Marcado: Paula Teles/)
  assert.match(r.corpo, /Cancelar o horário de Paula Teles/)
  r = await seguir(await pedir('/agenda/marcar', { cookie, form: { jid: jidB, dia: amanha, hora: '15:30' } }), cookie)
  assert.match(r.corpo, /role="alert"[^>]*>Já tem Paula Teles/)
  r = await seguir(await pedir('/agenda/marcar', { cookie, form: { jid: jidB } }), cookie)
  assert.match(r.corpo, /Escolha o dia e a hora/)

  r = await seguir(await pedir('/espera/novo', { cookie, form: { jid: jidB, dia: amanha } }), cookie)
  assert.match(r.corpo, /Quitéria Alves entrou na lista de espera/)

  const ag = banco.agendamentosAFrente(0).find(a => a.cliente_jid === jidA)
  const antes = enviadas.length
  r = await seguir(await pedir(`/agenda/${ag.id}/cancelar`, { cookie, form: {} }), cookie)
  assert.match(r.corpo, /Na lista de espera: Quitéria Alves/)
  assert.match(r.corpo, /Oferecer a Quitéria Alves \(envia a mensagem agora\)/)
  assert.equal(enviadas.length, antes) // cancelar não manda nada ao cliente
  const espera = banco.esperas().find(e => e.cliente_jid === jidB)
  r = await seguir(await pedir('/espera/oferecer', { cookie, form: { vaga: String(ag.id), espera: String(espera.id) } }), cookie)
  assert.match(r.corpo, /Oferta enviada para Quitéria Alves/)
  assert.equal(enviadas.at(-1).jid, jidB)

  r = await seguir(await pedir('/fichas/anotar', { cookie, form: { jid: jidA, texto: 'prefere tarde' } }), cookie)
  assert.match(r.corpo, /Anotado na ficha de Paula Teles/)
  assert.match(r.corpo, /prefere tarde/)
  r = await pedir('/fichas?nome=quit', { cookie })
  assert.match(r.corpo, /Quitéria Alves/)
  const nota = banco.anotacoes(jidA)[0]
  r = await seguir(await pedir(`/fichas/anotacao/${nota.id}/excluir`, { cookie, form: { jid: jidA } }), cookie)
  assert.match(r.corpo, /Anotação apagada/)

  r = await seguir(await pedir('/resumo', { cookie, form: { resumo_horario: '25:00', lembrete_horas: '24', sumiu_dias: '30' } }), cookie)
  assert.match(r.corpo, /Horário do resumo inválido/)
  r = await seguir(await pedir('/resumo', { cookie, form: { resumo_horario: '20:30', lembrete_horas: '12', sumiu_dias: '45' } }), cookie)
  assert.match(r.corpo, /Salvo/)
  assert.equal(banco.ajuste('resumo_horario'), '20:30')
  assert.equal(banco.ajuste('lembrete_horas'), '12')
  assert.equal(banco.ajuste('ia_ler_comprovante'), '0')
  banco.salvarAjuste('ia_chave_gemini', '')
  r = await seguir(await pedir('/resumo', { cookie, form: { resumo_horario: '', lembrete_horas: '12', sumiu_dias: '45', ia_ler_comprovante: 'on' } }), cookie)
  assert.match(r.corpo, /falta a chave do Gemini/)
  banco.salvarAjuste('ia_chave_gemini', 'x'.repeat(20))
  r = await seguir(await pedir('/resumo', { cookie, form: { resumo_horario: '', lembrete_horas: '12', sumiu_dias: '45', ia_ler_comprovante: 'on' } }), cookie)
  assert.equal(banco.ajuste('ia_ler_comprovante'), '1')
})

test('Lançador: situações — escolher, mandar o áudio, ler os recados e a tela do painel', async () => {
  const token = 'c'.repeat(40)
  fs.writeFileSync(path.join(pastaDados, 'lancador.json'), JSON.stringify({ token }))
  const api = async (caminho, corpo, extra = {}) => {
    const r = await fetch(base + '/api/lancador' + caminho, {
      method: corpo ? 'POST' : 'GET',
      headers: { authorization: 'Bearer ' + token, ...(corpo && !extra.cru ? { 'content-type': 'application/json' } : {}), ...(extra.cabecalhos || {}) },
      body: corpo ? (extra.cru ? corpo : JSON.stringify(corpo)) : undefined
    })
    return { status: r.status, j: await r.json() }
  }
  let r = await fetch(base + '/api/lancador/situacao')
  assert.equal(r.status, 401)
  r = await api('/situacao')
  assert.equal(r.j.situacao, 'normal')
  assert.equal(r.j.conectado, true)
  assert.ok(r.j.situacoes.find(s => s.id === 'dormindo').precisa_audio)
  r = await api('/situacao/configurar', { assistente: 'Ágata', dono: 'Wiliam' })
  assert.equal(r.status, 200)
  r = await api('/situacao', { id: 'dormindo', horas: 8 })
  assert.equal(r.status, 200)
  assert.match(r.j.texto, /^Situação: Dormindo, até as \d+/)
  assert.match(r.j.texto, /Aqui é Ágata, assistente pessoal de Wiliam/)
  assert.match(r.j.texto, /O áudio dessa situação ainda não foi gravado/)
  // o áudio só vale com o texto certo
  const texto = r.j.situacoes.find(s => s.id === 'dormindo').texto
  const ogg = Buffer.concat([Buffer.from('OggS'), Buffer.alloc(20, 2), Buffer.from('OpusHead'), Buffer.alloc(300, 2)])
  const b64 = (t) => Buffer.from(t).toString('base64')
  r = await api('/situacao/audio', ogg, { cru: true, cabecalhos: { 'content-type': 'audio/ogg', 'x-situacao': 'dormindo', 'x-texto': b64('outro texto') } })
  assert.equal(r.status, 400)
  r = await api('/situacao/audio', ogg, { cru: true, cabecalhos: { 'content-type': 'audio/ogg', 'x-situacao': 'dormindo', 'x-texto': b64(texto) } })
  assert.equal(r.status, 200, r.j.texto)
  r = await api('/situacao')
  assert.equal(r.j.situacoes.find(s => s.id === 'dormindo').tem_audio, true)
  // alguém escreve: o bot responde com o áudio e guarda o recado
  await bot.mensagemDoCliente({ jid: '5551977776666@s.whatsapp.net', nomeWhatsapp: 'Ana', tipo: 'texto', texto: 'oi' })
  r = await api('/situacao/gatilho', { tipo: 'chamada', ativa: true })
  assert.equal(r.status, 200)
  assert.equal((await api('/situacao')).j.situacao, 'chamada')
  await api('/situacao/gatilho', { tipo: 'chamada', ativa: false })
  assert.equal((await api('/estado')).j.texto.includes('Situação: Dormindo'), true)
  const painelHtml = await (await fetch(base + '/situacoes', { redirect: 'manual' })).status
  assert.ok([200, 302, 303].includes(painelHtml))
  r = await api('/situacao/horarios', { horarios: [{ situacao: 'dormindo', de: '23:00', ate: '07:00', dias: '0123456' }] })
  assert.equal(r.status, 200)
  r = await api('/situacao/horarios', { horarios: [{ situacao: 'normal', de: '23:00', ate: '07:00' }] })
  assert.equal(r.status, 400)
  r = await api('/situacao', { id: 'normal' })
  assert.equal(r.j.situacao === 'normal' || r.j.situacao === 'dormindo', true)
  r = await api('/situacao/recados')
  assert.equal(r.j.ok, true)
})

test('painel: tela de situações muda a situação, o texto, os horários e os ajustes', async () => {
  banco.salvarAjuste('situacao_horarios', '[]')
  const { cookie } = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })
  let r = await seguir(await pedir('/situacoes/usar', { cookie, form: { id: 'reuniao', horas: '2' } }), cookie)
  assert.match(r.corpo, /Situação: Reunião, até as/)
  r = await seguir(await pedir('/situacoes/salvar', { cookie, form: { id: 'reuniao', texto: 'Em reunião. Deixe recado.', volta: 'Volto às 16h.' } }), cookie)
  assert.match(r.corpo, /Guardei a situação Reunião/)
  assert.match(r.corpo, /Em reunião\. Deixe recado\./)
  r = await seguir(await pedir('/situacoes/horario', { cookie, form: { situacao: 'dormindo', de: '23:00', ate: '07:00', dia0: 'on', dia1: 'on' } }), cookie)
  assert.match(r.corpo, /Dormindo, das 23:00 às 07:00, Domingo, Segunda/)
  r = await seguir(await pedir('/situacoes/horario', { cookie, form: { situacao: 'dormindo', de: '23:00', ate: '23:00', dia0: 'on' } }), cookie)
  assert.match(r.corpo, /precisam estar como/)
  r = await seguir(await pedir('/situacoes/horario/tirar', { cookie, form: { n: '0' } }), cookie)
  assert.match(r.corpo, /Tirei todos os horários/)
  r = await seguir(await pedir('/situacoes/ajustes', { cookie, form: { dono: 'Wiliam', assistente: 'Ágata', intervalo_horas: '4', urgentes: 'urgente', formato: 'texto', nao_perturbe: 'dormindo', chamada_perdida: 'on', texto_chamada_normal: '' } }), cookie)
  assert.equal(banco.ajuste('situacao_intervalo_horas'), '4')
  assert.equal(banco.ajuste('situacao_nao_perturbe'), 'dormindo')
  assert.equal(banco.ajuste('situacao_transcrever'), '0', 'transcrição por IA só liga se marcar')
  r = await seguir(await pedir('/situacoes/passa', { cookie, form: { nome: 'ninguem aqui', passa: '1' } }), cookie)
  assert.match(r.corpo, /Não achei ninguém/)
  r = await seguir(await pedir('/situacoes/usar', { cookie, form: { id: 'normal', horas: '0' } }), cookie)
  assert.match(r.corpo, /Situação: Normal/)
})

test('painel: subir, ouvir e apagar o áudio de uma situação, sem Lançador', async () => {
  const { cookie } = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })
  const n = 24000 * 2
  const pcm = Buffer.alloc(n * 2)
  for (let i = 0; i < n; i++) pcm.writeInt16LE(Math.round(Math.sin(i / 20) * 8000), i * 2)
  const cab = Buffer.alloc(44)
  cab.write('RIFF', 0); cab.writeUInt32LE(36 + pcm.length, 4); cab.write('WAVEfmt ', 8); cab.writeUInt32LE(16, 16)
  cab.writeUInt16LE(1, 20); cab.writeUInt16LE(1, 22); cab.writeUInt32LE(24000, 24); cab.writeUInt32LE(48000, 28)
  cab.writeUInt16LE(2, 32); cab.writeUInt16LE(16, 34); cab.write('data', 36); cab.writeUInt32LE(pcm.length, 40)
  const wav = Buffer.concat([cab, pcm])
  const subir = (id, corpo, extra = {}) => fetch(base + '/situacoes/audio/subir', { method: 'POST', headers: { cookie, 'content-type': 'audio/wav', ...(id ? { 'x-situacao': id } : {}), ...extra }, body: corpo })
  assert.equal((await fetch(base + '/situacoes/audio/subir', { method: 'POST', headers: { 'content-type': 'audio/wav', 'x-situacao': 'fora' }, body: wav, redirect: 'manual' })).status, 302, 'sem login não sobe')
  assert.equal((await subir('nao-existe', wav)).status, 400)
  assert.equal((await subir('fora', Buffer.from('isto não é áudio'.padEnd(300, 'x')))).status, 400)
  const ok = await subir('fora', wav)
  assert.equal(ok.status, 200)
  assert.match((await ok.json()).texto, /Guardei o áudio/)
  const ouvir = await fetch(base + '/situacoes/audio/fora', { headers: { cookie } })
  assert.equal(ouvir.status, 200)
  assert.equal(ouvir.headers.get('content-type'), 'audio/ogg')
  assert.equal(Buffer.from(await ouvir.arrayBuffer()).subarray(0, 4).toString(), 'OggS')
  let r = await seguir(await pedir('/situacoes', { cookie }), cookie)
  assert.match(r.corpo, /Tem áudio guardado/)
  assert.match(r.corpo, /data-subir="fora"/)
  r = await seguir(await pedir('/situacoes/audio/voz', { cookie, form: { id: 'fora' } }), cookie)
  assert.match(r.corpo, /desligada/)
  r = await seguir(await pedir('/situacoes/audio/apagar', { cookie, form: { id: 'fora' } }), cookie)
  assert.match(r.corpo, /Apaguei o áudio/)
  assert.equal((await fetch(base + '/situacoes/audio/fora', { headers: { cookie } })).status, 404)
})

test('painel: o app avisa chamada e Não perturbe só com o código dele', async () => {
  const pedirApp = (auth, corpo) => fetch(base + '/api/app/gatilho', { method: 'POST', headers: { 'content-type': 'application/json', ...(auth ? { authorization: auth } : {}) }, body: JSON.stringify(corpo) })
  assert.equal((await pedirApp(null, { tipo: 'chamada', ativa: true })).status, 401)
  assert.equal((await pedirApp('Bearer errado', { tipo: 'chamada', ativa: true })).status, 401)
  const ok = await pedirApp('Bearer codigo-do-app', { tipo: 'chamada', ativa: true })
  assert.equal(ok.status, 200)
  const { cookie } = await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })
  assert.match((await pedir('/situacoes', { cookie })).corpo, /Situação: Em chamada/)
  assert.equal((await pedirApp('Bearer codigo-do-app', { tipo: 'chamada', ativa: false })).status, 200)
  assert.match((await pedir('/situacoes', { cookie })).corpo, /Situação: Normal/)
  assert.equal((await pedirApp('Bearer codigo-do-app', { tipo: 'outra', ativa: true })).status, 400)
})

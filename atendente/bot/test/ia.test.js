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
import { criarIA } from '../src/ia.js'
import { hashSenha } from '../src/painel/acesso.js'
import { SIGNOS } from '../src/util.js'

const log = { error: () => {}, info: () => {}, warn: () => {} }

// Gemini e Groq de mentira: a resposta depende do que foi pedido.
let pedidos = []
let geminiFora = false
function responder (pedido) {
  if (/monta perfis/.test(pedido.instrucao)) {
    return '```json\n' + JSON.stringify({
      nome: 'Baralho cigano', descricao: 'Consultas de baralho cigano.',
      ajustes: { pagamento: 'pix', pix_chave: 'inventada', passos: [{ tipo: 'nome', completo: true }, { tipo: 'nascimento' }] },
      textos: { pedir_nome: 'Qual o seu nome completo?' },
      itens: [{ tipo: 'servico', nome: 'Pergunta simples', preco: 3000 }, { tipo: 'texto', nome: 'Horário', resposta: 'Atendo das 9h às 18h.' }],
      listas: [{ nome: 'Carta do dia', modo: 'sorteio', horario: '08:00', dias: '0123456', modelo: '{conteudo}', conteudos: ['O Cavaleiro: notícias.'] }]
    }) + '\n```'
  }
  if (/12 signos/.test(pedido.instrucao)) return JSON.stringify({ textos: SIGNOS.map(s => ({ signo: s, texto: `Semana boa para ${s}.` })) })
  if (/textos diferentes/.test(pedido.instrucao)) return JSON.stringify({ textos: [{ texto: 'O Louco: comece algo novo.' }, { texto: 'A Estrela: confie.' }] })
  if (/Diga: A IA está funcionando/.test(pedido.texto)) return 'A IA está funcionando.'
  if (/revisa mensagens/.test(pedido.instrucao)) return pedido.texto.includes('tira chave') ? 'Texto sem a chave.' : pedido.texto.replace('voce', 'você').replace('esta', 'está')
  return 'ok'
}
async function buscarFalso (url, op) {
  const corpo = JSON.parse(op.body)
  if (url.includes('generativelanguage')) {
    const p = { servico: 'gemini', instrucao: corpo.system_instruction.parts[0].text, texto: corpo.contents[0].parts[0].text, chave: op.headers['x-goog-api-key'] }
    pedidos.push(p)
    if (geminiFora) return new Response('{"error":{"message":"sobrecarregado"}}', { status: 503 })
    return Response.json({ candidates: [{ content: { parts: [{ text: 'pensando', thought: true }, { text: responder(p) }] } }] })
  }
  const p = { servico: 'groq', instrucao: corpo.messages[0].content, texto: corpo.messages[1].content, chave: op.headers.authorization, modelo: corpo.model }
  pedidos.push(p)
  return Response.json({ choices: [{ message: { content: responder(p) } }] })
}

let servidor, base, banco, cookie, pasta
before(async () => {
  pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'ia-'))
  banco = abrirBanco(':memory:')
  aplicarPerfil(banco, modelo('mensagens'))
  const envio = { enviarTexto: async () => {}, enviarArquivo: async () => {}, enviarTextoMago: async () => {}, enviarArquivoMago: async () => {} }
  const whatsapp = { estado: { situacao: 'conectado', numero: '5551900000000' }, envio, jidDoTelefone: async (t) => `${t}@s.whatsapp.net`, qrImagem: async () => null }
  const bot = criarAssistente({ banco, envio, pastaArquivos: pasta, log })
  banco.criarUsuario({ nome: 'Ricardo', usuario: 'ricardo', senha: hashSenha('senha-boa-123'), telefone: '5551999990000' })
  const envios = criarEnvios({ banco, envio, log, pausa: () => 0 })
  const ia = criarIA({ banco, fetch: buscarFalso, log })
  const app = criarPainel({ banco, assistente: bot, whatsapp, envios, pastaArquivos: pasta, pastaDados: pasta, enderecoPublico: 'https://painel.teste', log, ia })
  await new Promise(r => { servidor = app.listen(0, r) })
  base = `http://127.0.0.1:${servidor.address().port}`
  cookie = (await pedir('/entrar/senha', { form: { usuario: 'ricardo', senha: 'senha-boa-123' } })).cookie
})
after(() => servidor.close())

async function pedir (caminho, { form, sem } = {}) {
  const r = await fetch(base + caminho, {
    method: form ? 'POST' : 'GET',
    redirect: 'manual',
    headers: { ...(cookie && !sem ? { cookie } : {}), ...(form ? { 'content-type': 'application/x-www-form-urlencoded' } : {}) },
    body: form ? new URLSearchParams(form).toString() : undefined
  })
  return { status: r.status, local: r.headers.get('location'), cookie: r.headers.get('set-cookie')?.split(';')[0], corpo: await r.text() }
}
const seguir = async (r) => (r.local ? pedir(r.local) : r)
const desfazer = (s) => s.replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&')

test('IA desligada: páginas avisam e não mostram os botões', async () => {
  let r = await pedir('/ia')
  assert.match(r.corpo, /IA agora: <strong>desligada/)
  const l = banco.listas()[0]
  r = await pedir(`/envios/${l.id}`)
  assert.match(r.corpo, /Para a IA sugerir textos, ligue a IA/)
  assert.doesNotMatch(r.corpo, /Revisar o texto com a IA/)
})

test('ajustes da IA: chave guardada sem aparecer, testar e cair do Gemini para o Groq', async () => {
  let r = await seguir(await pedir('/ia', { form: { ia_servico: 'gemini' } }))
  assert.match(r.corpo, /falta a chave do serviço escolhido/)
  r = await seguir(await pedir('/ia', { form: { ia_servico: 'ambas', ia_chave_gemini: 'AIzaChaveGemini1234', ia_chave_groq: 'gsk_chaveGroq9876', ia_modelo_groq: 'llama-3.3-70b-versatile' } }))
  assert.match(r.corpo, /Salvo\. IA: Gemini e Groq/)
  assert.doesNotMatch(r.corpo, /AIzaChaveGemini1234/)
  assert.match(r.corpo, /termina em 1234/)
  pedidos = []
  r = await seguir(await pedir('/ia/testar', { form: {} }))
  assert.match(r.corpo, /Funcionou\. A IA respondeu: A IA está funcionando/)
  assert.equal(pedidos[0].chave, 'AIzaChaveGemini1234')
  geminiFora = true
  pedidos = []
  r = await seguir(await pedir('/ia/testar', { form: {} }))
  assert.match(r.corpo, /Funcionou/)
  assert.equal(pedidos.at(-1).servico, 'groq')
  assert.equal(pedidos.at(-1).chave, 'Bearer gsk_chaveGroq9876')
  assert.equal(pedidos.at(-1).modelo, 'llama-3.3-70b-versatile')
  geminiFora = false
  // salvar sem chave mantém a guardada
  await pedir('/ia', { form: { ia_servico: 'ambas' } })
  assert.equal(banco.ajuste('ia_chave_gemini'), 'AIzaChaveGemini1234')
})

test('revisar: o texto novo volta para aprovar e salva no mesmo lugar; chave tirada é avisada', async () => {
  let r = await pedir('/mensagens/inscrito')
  assert.match(r.corpo, /formaction="\/ia\/revisar\?campo=corpo&amp;destino=%2Fmensagens%2Finscrito/)
  r = await pedir('/ia/revisar?campo=corpo&destino=%2Fmensagens%2Finscrito&volta=%2Fmensagens%2Finscrito', { form: { corpo: 'Pronto, voce esta na lista {lista}.', ia_modo: 'corrigir' } })
  assert.equal(r.status, 200)
  assert.match(r.corpo, /<form method="post" action="\/mensagens\/inscrito">/)
  assert.match(r.corpo, />Pronto, você está na lista \{lista\}\.<\/textarea>/)
  assert.doesNotMatch(r.corpo, /role="alert"/)
  r = await seguir(await pedir('/mensagens/inscrito', { form: { corpo: 'Pronto, você está na lista {lista}.' } }))
  assert.equal(banco.texto('inscrito'), 'Pronto, você está na lista {lista}.')

  r = await pedir('/ia/revisar?campo=texto&destino=%2Fenvios%2F1%2Ftextos&volta=%2Fenvios%2F1', { form: { texto: 'tira chave {nome}', signo: 'Leão' } })
  assert.match(r.corpo, /role="alert">Atenção: a IA tirou \{nome\}/)
  assert.match(r.corpo, /<input type="hidden" name="signo" value="Leão">/)
  // destino de fora do painel não vale
  r = await pedir('/ia/revisar?campo=corpo&destino=%2F%2Fmal.site', { form: { corpo: 'oi' } })
  assert.match(r.corpo, /<form method="post" action="\/">/)
})

test('sugerir textos: um para cada signo, aprovar só os marcados', async () => {
  const prev = banco.listas().find(l => l.por_signo)
  let r = await pedir(`/envios/${prev.id}`)
  assert.match(r.corpo, /Pedir textos à IA/)
  r = await pedir(`/envios/${prev.id}/ia`, { form: { pedido: 'amor e trabalho', cada_signo: 'on', quantidade: '3' } })
  assert.equal(r.status, 200)
  assert.equal((r.corpo.match(/<textarea id="texto_/g) || []).length, 12)
  assert.match(r.corpo, /<option selected>Peixes<\/option>/)
  const antes = banco.conteudos(prev.id).length
  r = await seguir(await pedir(`/envios/${prev.id}/ia/adicionar`, { form: { quantos: '12', usar_0: 'on', texto_0: 'Semana boa para Áries.', signo_0: 'Áries', texto_1: 'não marcado', signo_1: 'Touro', usar_2: 'on', texto_2: 'Gêmeos mudado.', signo_2: 'Gêmeos' } }))
  assert.match(r.corpo, /2 textos adicionados/)
  const novos = banco.conteudos(prev.id).slice(antes)
  assert.deepEqual(novos.map(c => [c.signo, c.texto]), [['Áries', 'Semana boa para Áries.'], ['Gêmeos', 'Gêmeos mudado.']])

  const carta = banco.listas().find(l => !l.por_signo)
  r = await pedir(`/envios/${carta.id}/ia`, { form: { pedido: 'cartas', quantidade: '2' } })
  assert.match(r.corpo, /O Louco: comece algo novo\./)
  assert.match(pedidos.at(-1).texto, /Textos que já existem/)
})

test('perfil pela IA: mostra o resumo para confirmar, sem Pix inventado', async () => {
  let r = await pedir('/perfil')
  assert.match(r.corpo, /Montar o perfil com a IA/)
  r = await pedir('/perfil/ia', { form: { descricao: 'Sou cigana, baralho cigano, R$ 30 a pergunta, Pix.' } })
  assert.match(r.corpo, /Trocar pelo perfil Baralho cigano\?/)
  const conteudo = desfazer(r.corpo.match(/<textarea name="conteudo" hidden aria-hidden="true">([\s\S]*?)<\/textarea>/)[1])
  const p = JSON.parse(conteudo)
  assert.equal(p.formato, 'atendente-perfil')
  assert.equal(p.ajustes.pix_chave, undefined)
  r = await seguir(await pedir('/perfil/importar', { form: { conteudo, confirmar: '1' } }))
  assert.match(r.corpo, /Agora o atendimento é Baralho cigano/)
  assert.equal(banco.texto('pedir_nome'), 'Qual o seu nome completo?')
  assert.ok(banco.listas().some(l => l.nome === 'Carta do dia'))
})

test('o Lançador manda a chave da IA dele', async () => {
  const token = 'c'.repeat(64)
  fs.writeFileSync(path.join(pasta, 'lancador.json'), JSON.stringify({ token }))
  const r = await fetch(base + '/api/lancador/ia', {
    method: 'POST',
    headers: { authorization: 'Bearer ' + token, 'content-type': 'application/json' },
    body: JSON.stringify({ gemini: 'AIzaDoLancador0000', modeloGemini: 'gemini-3.8-flash', modeloGroq: 'modelo-que-nao-existe' })
  })
  const j = await r.json()
  assert.equal(j.ok, true)
  assert.equal(banco.ajuste('ia_chave_gemini'), 'AIzaDoLancador0000')
  assert.equal(banco.ajuste('ia_modelo_gemini'), 'gemini-3.8-flash')
  assert.equal(banco.ajuste('ia_modelo_groq'), 'llama-3.3-70b-versatile')
  assert.equal(banco.ajuste('ia_servico'), 'ambas')
})

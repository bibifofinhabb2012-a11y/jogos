import { test, beforeEach } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import { abrirBanco } from '../src/db.js'
import { criarAssistente } from '../src/assistente.js'
import { criarEnvios, quandoTexto } from '../src/envios.js'
import { aplicarPerfil, exportarPerfil, lerPerfil, modelo, modelos } from '../src/perfil.js'

const CLIENTE = '5551988887777@s.whatsapp.net'
const OUTRO = '5551977776666@s.whatsapp.net'
let banco, bot, saida, relogio, pasta

function montar (perfil) {
  pasta = fs.mkdtempSync(path.join(os.tmpdir(), 'perfil-'))
  banco = abrirBanco(':memory:')
  if (perfil) aplicarPerfil(banco, modelo(perfil))
  saida = []
  relogio = Date.parse('2026-11-02T10:30:00Z') // segunda-feira, 07:30 em Brasília
  const envio = {
    enviarTexto: async (jid, texto) => saida.push({ para: jid, texto }),
    enviarArquivo: async (jid, a) => saida.push({ para: jid, arquivo: a }),
    enviarTextoMago: async (texto) => saida.push({ para: 'EU', texto }),
    enviarArquivoMago: async (a) => saida.push({ para: 'EU', arquivo: a })
  }
  bot = criarAssistente({ banco, envio, pastaArquivos: pasta, agora: () => relogio, log: { error: (e) => { throw e.err || e } } })
  return envio
}
beforeEach(() => montar(null))

const texto = (t, jid = CLIENTE) => bot.mensagemDoCliente({ jid, tipo: 'texto', texto: t, nomeWhatsapp: 'Ana Paula' })
const ultima = () => saida.at(-1)
const limpar = () => { saida = [] }

test('todos os modelos aplicam, e exportar e importar de novo dá o mesmo perfil', () => {
  assert.ok(modelos().length >= 5)
  for (const m of modelos()) {
    montar(m.id)
    const a = exportarPerfil(banco)
    assert.equal(a.nome, m.nome)
    const outro = abrirBanco(':memory:')
    aplicarPerfil(outro, lerPerfil(JSON.stringify(a)))
    const b = exportarPerfil(outro)
    delete a.exportado_em; delete b.exportado_em
    assert.deepEqual(b, a, m.id)
  }
})

test('perfil não leva Pix, a não ser que peça; importar não apaga o Pix', () => {
  montar('mago')
  banco.salvarAjuste('pix_chave', '111')
  assert.equal(exportarPerfil(banco).ajustes.pix_chave, undefined)
  assert.equal(exportarPerfil(banco, { incluirPix: true }).ajustes.pix_chave, '111')
  aplicarPerfil(banco, modelo('loja'))
  assert.equal(banco.ajuste('pix_chave'), '111')
  assert.throws(() => lerPerfil('{"formato":"outra coisa"}'), /não é um perfil/)
  assert.throws(() => lerPerfil('não é json'), /não é um perfil/)
})

test('agendamento: nome curto, pergunta do horário, sem Pix, pedido vai direto para você', async () => {
  montar('agendamento')
  await texto('oi')
  assert.match(ultima().texto, /1\. Agendar um horário\n2\. Endereço e horário de funcionamento\n3\. Preços\n4\. Falar com uma pessoa/)
  await texto('1')
  await texto('1')
  assert.match(ultima().texto, /Você escolheu: Corte, R\$ 50\.\n\nPara agendar, qual é o seu nome\?/)
  await texto('Ana')
  assert.match(ultima().texto, /Que dia e horário/)
  limpar()
  await texto('sexta às 15h')
  assert.match(saida[0].texto, /Recebi seu pedido de horário, número 1\.\nServiço: Corte\nNome: Ana\nDia e horário: sexta às 15h/)
  assert.equal(saida[1].para, 'EU')
  assert.equal(saida[1].texto, 'Novo agendamento, número 1. Corte, 50 reais. Nome: Ana. Dia e horário: sexta às 15h.')
  const p = banco.pedido(1)
  assert.equal(p.situacao, 'novo')
  assert.deepEqual(JSON.parse(p.respostas), [{ rotulo: 'Dia e horário', valor: 'sexta às 15h' }])
  limpar()
  await bot.comandoDoMago('pagou 1')
  assert.match(saida[0].texto, /Horário confirmado/)
})

test('informação pronta responde e deixa escolher outra opção sem repetir o menu', async () => {
  montar('agendamento')
  await texto('oi')
  limpar()
  await texto('3')
  assert.match(ultima().texto, /Corte: R\$ 50[\s\S]*Para ver outra opção/)
  await texto('2')
  assert.match(ultima().texto, /Endereço:/)
})

test('falar com uma pessoa: sem perguntas, avisa você com o nome do WhatsApp', async () => {
  montar('duvidas')
  await texto('oi')
  limpar()
  await texto('5')
  assert.match(saida[0].texto, /uma pessoa responde/)
  assert.equal(saida[1].texto, 'Alguém quer falar com uma pessoa: Ana Paula, pedido 1.')
})

test('loja: pedido com valor depois, Pix e comprovante', async () => {
  montar('loja')
  banco.salvarAjuste('pix_chave', '999')
  await texto('oi')
  await texto('1')
  assert.equal(ultima().texto, 'Vamos fazer o seu pedido. Qual é o seu nome completo?')
  await texto('Ana Souza')
  await texto('2 pizzas de calabresa')
  limpar()
  await texto('Rua A, 10, Centro')
  assert.match(saida[0].texto, /Pedido: 2 pizzas de calabresa\nEndereço: Rua A, 10, Centro/)
  assert.match(saida[1].texto, /Para mandar o valor: valor 1/)
  limpar()
  await bot.comandoDoMago('valor 1 85')
  assert.match(saida[0].texto, /deu R\$ 85/)
  assert.equal(saida[1].texto, '999')
  await bot.mensagemDoCliente({ jid: CLIENTE, tipo: 'imagem', mimetype: 'image/jpeg', baixar: async () => Buffer.from('x') })
  assert.equal(banco.pedido(1).situacao, 'conferir')
})

test('inscrição na carta do dia, signo, sair, e o envio das 8h', async () => {
  const envio = montar('mensagens')
  await texto('oi')
  await texto('1')
  assert.match(ultima().texto, /Pronto! Você vai receber a carta do dia todo dia às 08:00\. Para parar de receber, responda SAIR/)
  await texto('oi', OUTRO)
  await texto('2', OUTRO)
  assert.match(ultima().texto, /qual é o seu signo\?[\s\S]*1\. Áries[\s\S]*12\. Peixes/)
  await texto('não sei', OUTRO)
  assert.match(ultima().texto, /Não entendi o signo/)
  await texto('03/05/1990', OUTRO)
  assert.match(ultima().texto, /a previsão da semana do seu signo toda segunda-feira às 08:00/)
  assert.equal(banco.inscricao(banco.listas()[1].id, OUTRO).signo, 'Touro')
  await texto('1', CLIENTE) // já inscrito? volta ao menu primeiro
  await texto('1', CLIENTE)
  assert.match(ultima().texto, /Você já recebe a carta do dia/)

  // 07:30: nada sai. 08:05: carta do dia e previsão (segunda). A previsão não tem textos: você é avisado.
  const envios = criarEnvios({ banco, envio, agora: () => relogio, log: { info () {}, warn () {}, error (e) { throw e.err || e } }, pausa: () => 0 })
  limpar()
  await envios.verificar()
  assert.equal(saida.length, 0)
  relogio += 35 * 60 * 1000
  await envios.verificar()
  const carta = saida.find(m => m.para === CLIENTE)
  assert.match(carta.texto, /^Carta do dia, 2 de novembro de 2026\n\n.+: .+\n\nPara parar de receber, responda SAIR\.$/)
  assert.ok(saida.some(m => m.para === 'EU' && /Faltou texto para Touro/.test(m.texto)))
  limpar()
  await envios.verificar()
  assert.equal(saida.filter(m => m.para === CLIENTE).length, 0, 'uma vez por dia')

  // com o texto do signo, a previsão vai para quem é de Touro
  const prev = banco.listas()[1]
  banco.criarConteudo(prev.id, 'Semana boa para o amor.', 'Touro')
  const r = await envios.enviarLista(prev.id)
  assert.equal(r.enviados, 1)
  assert.equal(ultima().texto, 'Previsão da semana para Touro\n\nSemana boa para o amor.\n\nPara parar de receber, responda SAIR.')
  assert.equal(banco.conteudos(prev.id)[0].usado_em, relogio)

  limpar()
  await texto('Sair', CLIENTE)
  assert.match(ultima().texto, /não vai mais receber a carta do dia/)
  assert.equal(banco.inscricoesDe(CLIENTE).length, 0)
})

test('quando: textos dos dias', () => {
  assert.equal(quandoTexto({ dias: '0123456', horario: '08:00' }), 'todo dia às 08:00')
  assert.equal(quandoTexto({ dias: '0', horario: '09:00' }), 'todo domingo às 09:00')
  assert.equal(quandoTexto({ dias: '12345', horario: '07:30' }), 'de segunda a sexta às 07:30')
  assert.equal(quandoTexto({ dias: '135', horario: '07:30' }), 'às segundas, quartas e sextas, às 07:30')
})

test('banco de antes dos perfis é atualizado sem perder itens', () => {
  const arq = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'velho-')), 'mago.db')
  const db = new DatabaseSync(arq)
  db.exec(`CREATE TABLE itens (id INTEGER PRIMARY KEY, pai_id INTEGER REFERENCES itens(id) ON DELETE CASCADE,
    tipo TEXT NOT NULL CHECK (tipo IN ('menu', 'servico')), nome TEXT NOT NULL, titulo TEXT, no_nome INTEGER NOT NULL DEFAULT 1,
    preco INTEGER, preco_primeira INTEGER, sob_consulta INTEGER NOT NULL DEFAULT 0, disponivel INTEGER NOT NULL DEFAULT 1,
    esconder INTEGER NOT NULL DEFAULT 0, posicao INTEGER NOT NULL DEFAULT 0);
    INSERT INTO itens (id, pai_id, tipo, nome, preco) VALUES (1, NULL, 'menu', 'Consultas', NULL), (2, 1, 'servico', 'Búzios', 11100);
    CREATE TABLE pedidos (id INTEGER PRIMARY KEY, cliente_jid TEXT NOT NULL, item_id INTEGER, servico TEXT NOT NULL, preco INTEGER NOT NULL,
    primeira INTEGER NOT NULL DEFAULT 0, sob_consulta INTEGER NOT NULL DEFAULT 0, valor_trabalho INTEGER, trabalho_pago INTEGER NOT NULL DEFAULT 0,
    nome TEXT NOT NULL, nascimento TEXT NOT NULL, foto TEXT, comprovante TEXT, comprovante_trabalho TEXT, situacao TEXT NOT NULL,
    criado_em INTEGER NOT NULL, atualizado_em INTEGER NOT NULL);`)
  db.close()
  const b = abrirBanco(arq)
  assert.deepEqual(b.todosItens().map(i => i.nome), ['Consultas', 'Búzios'])
  assert.equal(b.filhos(1)[0].nome, 'Búzios')
  const id = b.criarItem(null, 'texto', 'Endereço')
  assert.ok(b.item(id))
})

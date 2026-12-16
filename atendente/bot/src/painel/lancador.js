// Ligação com o Lançador Acessível (outro app do mesmo celular): o Lançador fala os avisos e aceita comandos de voz
// ("pedidos de hoje", "pagou 12", "manda a carta do dia agora"). Fala com o painel em 127.0.0.1 por /api/lancador.
//
// Segurança: qualquer app do celular alcança o 127.0.0.1, então cada pedido precisa do código que o app Atendente
// entregou ao Lançador quando a pessoa aceitou a ligação (tela "Ligar ao Lançador"). O app guarda esse código em
// dados/lancador.json; aqui ele é relido quando o arquivo muda. Sem o arquivo, a API fica fechada.
// Só /api/lancador/saude responde sem código, e diz apenas se o atendimento está de pé (o Lançador usa para
// deixar o Atendimento dele quieto).
import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'
import express from 'express'
import { ehWav, ehOgg, wavParaOggOpus, segundosDoWav } from '../opus.js'
import { SITUACOES } from '../db.js'
import { diaLocal } from '../util.js'
import { quandoTexto } from '../envios.js'
import { MODELOS_GEMINI, MODELOS_GROQ } from '../ia.js'

const HORA = 3600 * 1000

export function montarLancador ({ app, banco, assistente, whatsapp, envios, fichas, agenda, situacoes, pastaDados, ia, agora = () => Date.now() }) {
  const arquivo = path.join(pastaDados || 'dados', 'lancador.json')
  let cache = { mtime: -1, token: '' }
  function tokenGuardado () {
    try {
      const st = fs.statSync(arquivo)
      if (st.mtimeMs !== cache.mtime) {
        const j = JSON.parse(fs.readFileSync(arquivo, 'utf8'))
        cache = { mtime: st.mtimeMs, token: typeof j.token === 'string' && j.token.length >= 32 ? j.token : '' }
      }
      return cache.token
    } catch {
      cache = { mtime: -1, token: '' }
      return ''
    }
  }
  function autorizado (req) {
    const t = tokenGuardado()
    const m = /^Bearer (.+)$/.exec(req.get('authorization') || '')
    if (!t || !m) return false
    const a = Buffer.from(m[1])
    const b = Buffer.from(t)
    return a.length === b.length && crypto.timingSafeEqual(a, b)
  }

  const r = express.Router()
  r.use(express.json({ limit: '20kb' }))
  r.use((req, res, next) => {
    res.setHeader('Cache-Control', 'no-store')
    if (req.path === '/saude') return next()
    if (!autorizado(req)) return res.status(401).json({ ok: false, texto: 'O Lançador não está ligado ao Atendente. Ligue de novo em Configurações, Apps que complementam o Lançador.' })
    next()
  })

  const zap = () => ({ conectado: 'conectado', aguardando_pareamento: 'esperando conexão', reconectando: 'reconectando', desconectado: 'desconectado', iniciando: 'iniciando' }[whatsapp.estado.situacao] || whatsapp.estado.situacao)

  r.get('/saude', (req, res) => res.json({ ok: true, conectado: whatsapp.estado.situacao === 'conectado' }))

  // Resumo em uma frase, para falar, e os números para quem quiser montar a própria frase.
  r.get('/estado', (req, res) => {
    const n = banco.contarPorSituacao()
    const hoje = diaLocal(agora())
    const deHoje = banco.pedidosDesde(agora() - 36 * HORA).filter(p => diaLocal(p.criado_em) === hoje).length
    const listas = banco.listas().map(l => ({ id: l.id, nome: l.nome, ativa: !!l.ativa, quando: quandoTexto(l), inscritos: banco.contarInscritos(l.id) }))
    const esperando = (n.aguardando_pagamento || 0)
    const conferir = (n.conferir || 0) + (n.novo || 0)
    const partes = [`WhatsApp ${zap()}.`, `${deHoje === 1 ? '1 pedido' : `${deHoje} pedidos`} hoje.`]
    if (conferir) partes.push(`${conferir} para conferir.`)
    if (esperando) partes.push(`${esperando} esperando pagamento.`)
    if (situacoes) { const e = situacoes.estado(); if (e.situacao !== 'normal' || e.nao_lidos) partes.push(e.texto) }
    const ligadas = listas.filter(l => l.ativa)
    if (ligadas.length) partes.push(`Envios ligados: ${ligadas.map(l => `${l.nome}, ${l.quando}`).join('; ')}.`)
    res.json({
      ok: true,
      texto: partes.join(' '),
      whatsapp: whatsapp.estado.situacao,
      perfil: banco.ajuste('perfil_nome') || '',
      modo: banco.ajuste('modo_atendimento') || 'robo',
      hoje: deHoje,
      situacoes: Object.fromEntries(Object.keys(SITUACOES).map(k => [k, n[k] || 0])),
      listas
    })
  })

  r.get('/hoje', (req, res) => res.json(assistente.acoes.pedidosDeHoje()))

  // Resumo do dia para ouvir. POST { horario: "20:00" } liga o aviso diário nesse horário; { horario: "" } desliga.
  r.get('/resumo', (req, res) => res.json({ ...fichas.resumoDoDia(), horario: banco.ajuste('resumo_horario') }))
  r.post('/resumo', (req, res) => {
    const h = String(req.body?.horario ?? '').trim()
    if (h && !/^([01]?\d|2[0-3]):[0-5]\d$/.test(h)) return res.status(400).json({ ok: false, texto: 'Horário inválido. Diga, por exemplo, 20:00.' })
    banco.salvarAjuste('resumo_horario', h)
    banco.salvarAjuste('resumo_ultimo_dia', '')
    res.json({ ok: true, horario: h, texto: h ? `Pronto. Todo dia, depois das ${h}, você recebe o resumo do dia como aviso.` : 'Resumo diário desligado.' })
  })

  // Fichas de clientes. Só para você: nada daqui é mandado a cliente.
  r.get('/ficha', (req, res) => {
    const nome = String(req.query.nome || '').trim()
    if (!nome) return res.status(400).json({ ok: false, texto: 'Diga o nome do cliente.' })
    res.json(fichas.buscar(nome))
  })
  r.post('/anotacao', (req, res) => {
    const { jid, nome, texto } = req.body || {}
    let alvo = jid
    if (!alvo) {
      const b = fichas.buscar(String(nome || ''))
      if (!b.ok) return res.json(b)
      alvo = b.jid
    }
    const o = fichas.anotar(alvo, texto)
    res.status(o.ok ? 200 : 400).json(o)
  })
  r.get('/sumidos', (req, res) => res.json(fichas.sumidos(req.query.dias)))

  // Agenda. Marcar: { nome ou jid, quando: "14/12 15:00" ou "amanhã 9h", servico, duracao (minutos) }.
  // O lembrete sai sozinho antes do horário (padrão 24 h) e o cliente confirma ou cancela respondendo 1 ou 2.
  r.get('/agenda', (req, res) => res.json(agenda.agendaDoDia(String(req.query.dia || 'hoje'))))
  r.get('/agenda/proximos', (req, res) => res.json(agenda.proximos(Number(req.query.dias) || 7)))
  r.post('/agenda', (req, res) => {
    const o = agenda.marcar(req.body || {})
    res.status(o.ok || o.conflito ? 200 : 400).json(o)
  })
  r.post('/agenda/cancelar', async (req, res) => {
    const id = Number(req.body?.id)
    if (!Number.isInteger(id) || id <= 0) return res.status(400).json({ ok: false, texto: 'Faltou o número do horário.' })
    res.json(await agenda.cancelar(id, 'voce'))
  })
  // Quantas horas antes sai o lembrete; 0 desliga.
  r.post('/lembrete', (req, res) => {
    const h = Number(req.body?.horas)
    if (!Number.isInteger(h) || h < 0 || h > 168) return res.status(400).json({ ok: false, texto: 'Diga as horas, de 0 a 168.' })
    banco.salvarAjuste('lembrete_horas', h)
    res.json({ ok: true, texto: h ? `Pronto. O lembrete sai ${h} horas antes do horário.` : 'Lembretes desligados.' })
  })

  // Lista de espera. Entrar: { nome ou jid, dia (opcional), servico }.
  // Quando um horário é cancelado, você é avisado de quem esperava; o Atendente só oferece depois que você aprova
  // (POST /vagas/oferecer { vaga, espera }, sem "espera" vai para o primeiro da fila).
  r.get('/espera', (req, res) => res.json(agenda.listaDeEspera()))
  r.post('/espera', (req, res) => {
    const o = agenda.entrarNaEspera(req.body || {})
    res.status(o.ok ? 200 : 400).json(o)
  })
  r.post('/espera/sair', (req, res) => res.json(agenda.sairDaEspera(Number(req.body?.id))))
  r.get('/vagas', (req, res) => res.json(agenda.vagas()))
  r.post('/vagas/oferecer', async (req, res) => {
    if (whatsapp.estado.situacao !== 'conectado') return res.json({ ok: false, texto: 'O WhatsApp do Atendente não está conectado.' })
    try {
      res.json(await agenda.oferecer(Number(req.body?.vaga), req.body?.espera))
    } catch (e) {
      res.status(500).json({ ok: false, texto: 'Não consegui mandar a oferta: ' + (e.message || e) })
    }
  })

  // Ler comprovante de Pix com IA. A imagem do comprovante vai para o Google (Gemini), por isso começa desligado.
  // A IA só dá uma conferida no valor e na data; confirmar o pagamento continua sendo você.
  r.get('/comprovante-ia', (req, res) => res.json({ ok: true, ligado: banco.ajuste('ia_ler_comprovante') === '1' }))
  r.post('/comprovante-ia', (req, res) => {
    const ligar = req.body?.ligado === true
    if (ligar && !banco.ajuste('ia_chave_gemini')) return res.status(400).json({ ok: false, texto: 'Falta a chave do Gemini. Ligue a IA no Lançador primeiro.' })
    banco.salvarAjuste('ia_ler_comprovante', ligar ? '1' : '0')
    res.json({ ok: true, ligado: ligar, texto: ligar ? 'Pronto. Os comprovantes de Pix passam a ser lidos pela IA do Google (Gemini); a imagem do comprovante é enviada a ela.' : 'Leitura de comprovante desligada. Nenhuma imagem sai daqui.' })
  })

  // Quem responde os clientes. GET devolve o modo atual; POST { modo: robo|agata|recado } troca.
  // 'robo' = o menu do Atendente; 'agata'/'recado' = o bot fica quieto e a Ágata (no Lançador) responde.
  const MODOS = ['robo', 'agata', 'recado']
  r.get('/modo', (req, res) => res.json({ ok: true, modo: banco.ajuste('modo_atendimento') || 'robo' }))
  r.post('/modo', (req, res) => {
    const modo = String(req.body?.modo || '').trim()
    if (!MODOS.includes(modo)) return res.status(400).json({ ok: false, texto: 'Modo desconhecido.' })
    banco.salvarAjuste('modo_atendimento', modo)
    const texto = modo === 'robo' ? 'O Atendente voltou a atender sozinho pelo menu.'
      : modo === 'agata' ? 'Pronto. O Atendente ficou quieto; a assistente responde cada mensagem.'
        : 'Pronto. O Atendente ficou quieto; a assistente deixa um recado.'
    res.json({ ok: true, modo, texto })
  })

  // Um resumo curto do perfil (menu, respostas prontas e preços) para a Ágata montar a resposta com a IA.
  r.get('/perfil', (req, res) => {
    const itens = banco.todosItens()
    const brl = (c) => (c == null ? '' : 'R$ ' + (c / 100).toFixed(2).replace('.', ','))
    const linhas = []
    for (const it of itens) {
      if (it.tipo === 'servico') linhas.push(`Serviço: ${it.nome}${it.sob_consulta ? ' (valor sob consulta)' : (it.preco ? ' — ' + brl(it.preco) : '')}`)
      else if (it.tipo === 'texto' && it.resposta) linhas.push(`${it.nome}: ${String(it.resposta).replace(/\s+/g, ' ').trim()}`)
      else if (it.tipo === 'menu') linhas.push(`Menu: ${it.nome}`)
      if (linhas.join('\n').length > 2500) break
    }
    res.json({
      ok: true,
      nome: banco.ajuste('nome_atendente') || '',
      perfil: banco.ajuste('perfil_nome') || '',
      resumo: linhas.join('\n').slice(0, 2500)
    })
  })

  // Pedidos de uma situação (padrão: os que pedem algo de quem atende), do mais novo para o mais velho.
  r.get('/pedidos', (req, res) => {
    const situacoes = req.query.situacao ? [String(req.query.situacao)] : ['novo', 'conferir', 'aguardando_pagamento']
    const lista = banco.pedidosDesde(agora() - 30 * 24 * HORA).filter(p => situacoes.includes(p.situacao)).reverse().slice(0, 20)
    const texto = lista.length
      ? lista.map(p => `Pedido ${p.id}, ${p.nome}, ${p.servico}, ${SITUACOES[p.situacao].toLowerCase()}.`).join('\n')
      : 'Nenhum pedido esperando você.'
    res.json({ ok: true, texto, pedidos: lista.map(p => ({ id: p.id, nome: p.nome, servico: p.servico, situacao: p.situacao })) })
  })

  // Um pedido, numa frase (o Lançador pergunta "confirmar o pagamento do pedido 12, Ana, Jogo completo?").
  r.get('/pedido/:id', (req, res) => {
    const p = banco.pedido(Number(req.params.id))
    if (!p) return res.status(404).json({ ok: false, texto: `Não achei o pedido ${req.params.id}.` })
    res.json({ ok: true, texto: `Pedido ${p.id}, ${p.nome}, ${p.servico}, ${SITUACOES[p.situacao].toLowerCase()}.`, id: p.id, nome: p.nome, servico: p.servico, situacao: p.situacao })
  })

  // { acao: pagou | assumir | liberar | cancelar | valor, id, valor (em reais, só para "valor") }
  r.post('/pedido', async (req, res) => {
    const { acao } = req.body || {}
    const id = Number(req.body?.id)
    if (!Number.isInteger(id) || id <= 0) return res.status(400).json({ ok: false, texto: 'Faltou o número do pedido.' })
    const a = assistente.acoes
    try {
      let resposta
      if (acao === 'pagou') resposta = await a.confirmarPagamento(id)
      else if (acao === 'assumir') resposta = await a.assumir(id)
      else if (acao === 'liberar') resposta = await a.liberar(id)
      else if (acao === 'cancelar') resposta = await a.cancelar(id)
      else if (acao === 'valor') {
        const reais = Number(String(req.body?.valor ?? '').replace(',', '.'))
        if (!(reais > 0)) return res.status(400).json({ ok: false, texto: 'Faltou o valor.' })
        resposta = await a.informarValor(id, Math.round(reais * 100))
      } else return res.status(400).json({ ok: false, texto: 'Ação desconhecida.' })
      res.json(resposta)
    } catch (e) {
      res.status(500).json({ ok: false, texto: 'Não consegui: ' + (e.message || e) })
    }
  })

  // { lista: id ou nome } manda agora para todos os inscritos (como o botão do painel).
  r.post('/enviar', async (req, res) => {
    const pedido = req.body?.lista
    const listas = banco.listas()
    const sem = (s) => String(s || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').trim()
    let lista = listas.find(l => String(l.id) === String(pedido))
    if (!lista && pedido) lista = listas.find(l => sem(l.nome) === sem(pedido)) || listas.find(l => sem(l.nome).includes(sem(pedido)) || sem(pedido).includes(sem(l.nome)))
    if (!lista && listas.length === 1) lista = listas[0]
    if (!lista) {
      return res.status(404).json({ ok: false, texto: listas.length ? `Não achei essa lista. As listas são: ${listas.map(l => l.nome).join(', ')}.` : 'Não há listas de envio. Crie no painel, em Envios.' })
    }
    if (whatsapp.estado.situacao !== 'conectado') return res.json({ ok: false, texto: 'O WhatsApp do Atendente não está conectado.' })
    // pode demorar (pausa entre as pessoas): responde já e manda em segundo plano
    const inscritos = banco.contarInscritos(lista.id)
    if (!inscritos) return res.json({ ok: false, texto: `${lista.nome} ainda não tem ninguém inscrito.` })
    envios.enviarLista(lista.id).then(rr => {
      if (!rr.ok) envios.avisar(rr.texto)
    }).catch(() => {})
    res.json({ ok: true, texto: `Mandando ${lista.nome} para ${inscritos === 1 ? '1 pessoa' : `${inscritos} pessoas`}. Leva alguns segundos por pessoa.` })
  })

  // A mesma IA do Lançador no painel: { gemini, groq (chaves), modeloGemini, modeloGroq }. Só grava o que vier.
  r.post('/ia', (req, res) => {
    const b = req.body || {}
    const kg = typeof b.gemini === 'string' ? b.gemini.trim().slice(0, 300) : ''
    const kq = typeof b.groq === 'string' ? b.groq.trim().slice(0, 300) : ''
    if (!kg && !kq) return res.status(400).json({ ok: false, texto: 'O Lançador não tem chave de IA para mandar.' })
    if (kg) banco.salvarAjuste('ia_chave_gemini', kg)
    if (kq) banco.salvarAjuste('ia_chave_groq', kq)
    if (MODELOS_GEMINI.some(([m]) => m === b.modeloGemini)) banco.salvarAjuste('ia_modelo_gemini', b.modeloGemini)
    if (MODELOS_GROQ.some(([m]) => m === b.modeloGroq)) banco.salvarAjuste('ia_modelo_groq', b.modeloGroq)
    const gem = !!banco.ajuste('ia_chave_gemini')
    const grq = !!banco.ajuste('ia_chave_groq')
    banco.salvarAjuste('ia_servico', gem && grq ? 'ambas' : gem ? 'gemini' : 'groq')
    res.json({ ok: true, texto: `Pronto. O painel do Atendente agora usa ${ia ? ia.nome() : (gem && grq ? 'o Gemini e o Groq' : gem ? 'o Gemini' : 'o Groq')}.` })
  })

  // A Ágata manda um áudio (OGG/Opus pronto) para o Atendente enviar como mensagem de voz a quem tem esse nome.
  // O nome vem no cabeçalho X-Nome em base64 (pode ter acento). O corpo é o arquivo cru.
  r.post('/audio', express.raw({ type: () => true, limit: '3mb' }), async (req, res) => {
    const deBase64 = (h) => { try { return Buffer.from(req.get(h) || '', 'base64').toString('utf8').trim() } catch { return '' } }
    const nome = deBase64('x-nome')
    const dica = deBase64('x-dica')
    if (!nome && !dica) return res.status(400).json({ ok: false, texto: 'Faltou dizer de quem é a conversa.' })
    if (!Buffer.isBuffer(req.body) || req.body.length < 100) return res.status(400).json({ ok: false, texto: 'O áudio chegou vazio.' })
    if (whatsapp.estado.situacao !== 'conectado') return res.json({ ok: false, texto: 'O WhatsApp do Atendente não está conectado.' })
    const jid = whatsapp.resolverPorNome(nome, dica)
    if (!jid) {
      const d = whatsapp.diagnostico ? whatsapp.diagnostico() : null
      let texto = `Não achei a conversa de ${nome || 'quem chamou'} no Atendente.`
      if (d) {
        if (!d.recebidas) {
          texto += ` O Atendente não recebeu nenhuma mensagem desde que ligou (conheço ${d.contatos} contato(s) da agenda, mas isso não é mensagem). Confira se ele está na MESMA conta de WhatsApp onde a mensagem chegou; se estiver, desconecte e conecte o WhatsApp de novo no Atendente, e peça uma mensagem nova.`
        } else if (!d.recentes10min) {
          texto += ` Recebi ${d.recebidas} mensagem(ns) desde que liguei, mas nenhuma recente dessa pessoa. Peça a ela para mandar uma mensagem nova agora e tente de novo.`
        } else {
          texto += ` Vi ${d.recentes10min} conversa(s) de agora há pouco, mas nenhuma bateu com esse nome. Tente de novo logo depois de a mensagem chegar.`
        }
      }
      return res.json({ ok: false, texto })
    }
    try {
      // O Lançador manda WAV (PCM) e o OGG/Opus é feito aqui (formato que o WhatsApp toca); aceita OGG pronto também.
      let ogg = req.body
      let segundos
      if (ehWav(req.body)) {
        segundos = segundosDoWav(req.body)
        ogg = wavParaOggOpus(req.body)
      } else if (!ehOgg(req.body)) {
        return res.status(400).json({ ok: false, texto: 'O áudio veio num formato que não reconheço.' })
      }
      const info = await whatsapp.envio.enviarAudio(jid, ogg, segundos)
      res.json({ ok: true, texto: `Mandei o áudio para ${nome}.${info?.conferencia || ''}` })
    } catch (e) {
      res.status(500).json({ ok: false, texto: 'Não consegui mandar o áudio: ' + (e.message || e) })
    }
  })

  // ---------- Situações (em chamada, dormindo...) ----------
  // O Lançador escolhe a situação (voz, horário, chamada do WhatsApp, Não perturbe), manda o áudio que a Ágata gravou
  // para cada situação (uma vez) e lê os recados. Quem responde as pessoas é o Atendente (situacoes.js).
  if (situacoes) {
    const comZap = (j) => ({ ...j, conectado: whatsapp.estado.situacao === 'conectado' })
    const decodificar = (h) => { try { return Buffer.from(h || '', 'base64').toString('utf8').trim() } catch { return '' } }
    const falha = (res, j) => res.status(j.ok ? 200 : 400).json(j)
    r.get('/situacao', (req, res) => res.json(comZap(situacoes.estado())))
    r.post('/situacao', (req, res) => {
      const j = situacoes.definir(String(req.body?.id || '').trim(), { horas: Number(req.body?.horas) || 0 })
      if (!j.ok) return falha(res, j)
      const e = situacoes.estado()
      const aviso = whatsapp.estado.situacao === 'conectado' ? '' : ' Atenção: o WhatsApp do Atendente não está conectado, então ninguém recebe resposta por ele.'
      const audio = e.precisam_audio.includes(j.id) ? ' O áudio dessa situação ainda não foi gravado; até lá a resposta sai em texto.' : ''
      res.json(comZap({ ...e, texto: j.texto + audio + aviso }))
    })
    r.post('/situacao/gatilho', (req, res) => falha(res, situacoes.gatilho(String(req.body?.tipo || ''), !!req.body?.ativa)))
    r.get('/situacao/recados', (req, res) => res.json(situacoes.resumo({ marcar: req.query.marcar === '1' })))
    r.post('/situacao/passa', (req, res) => falha(res, situacoes.passa(String(req.body?.nome || '').trim(), req.body?.passa !== false)))
    r.post('/situacao/definicao', (req, res) => falha(res, situacoes.salvarDefinicao(req.body?.id ? String(req.body.id) : '', req.body || {})))
    r.post('/situacao/remover', (req, res) => falha(res, situacoes.remover(String(req.body?.id || ''))))
    r.post('/situacao/horarios', (req, res) => falha(res, situacoes.definirHorarios(req.body?.horarios)))
    r.post('/situacao/configurar', (req, res) => falha(res, situacoes.configurar(req.body)))
    // O áudio de uma situação, feito pela Ágata (WAV ou OGG). Cabeçalhos: X-Situacao (id) e X-Texto (o que ela falou,
    // em base64); só vale se o texto for o mesmo que a situação tem agora.
    r.post('/situacao/audio', express.raw({ type: () => true, limit: '3mb' }), (req, res) => {
      try { falha(res, situacoes.guardarAudio(String(req.get('x-situacao') || ''), req.body, decodificar(req.get('x-texto')))) } catch (e) {
        res.status(500).json({ ok: false, texto: 'Não consegui guardar o áudio: ' + (e.message || e) })
      }
    })
  }

  app.use('/api/lancador', r)
}

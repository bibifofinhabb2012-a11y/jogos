// API HTTP local (só 127.0.0.1) que o app Java usa. Toda chamada leva o cabeçalho X-Token.
import express from 'express'
import { ehWav, wavParaOggOpus, segundosDoWav } from './opus.js'

export function criarServidor ({ ponte, loja, token }) {
  const app = express()
  app.disable('x-powered-by')
  app.use((req, res, next) => {
    if (token && req.get('x-token') !== token) return res.status(401).json({ erro: 'não autorizado' })
    next()
  })
  app.use(express.json({ limit: '1mb' }))
  const bruto = express.raw({ type: '*/*', limit: '16mb' })
  const falha = (res, e, codigo = 400) => res.status(codigo).json({ erro: e?.message || String(e) })

  app.get('/estado', (req, res) => res.json({ ...ponte.estado }))
  app.post('/parear', async (req, res) => {
    try { res.json({ codigo: await ponte.parear(req.body?.telefone) }) } catch (e) { falha(res, e) }
  })
  app.post('/sair', async (req, res) => { await ponte.sair(); res.json({ ok: true }) })
  app.get('/conversas', (req, res) => res.json({ conversas: loja.conversas() }))
  app.get('/mensagens/:id', (req, res) => {
    const id = Number(req.params.id)
    const lista = loja.mensagens(id)
    if (!lista) return res.status(404).json({ erro: 'conversa não encontrada' })
    loja.lida(id)
    res.json({ mensagens: lista })
  })
  app.post('/enviar', async (req, res) => {
    const jid = loja.jidDeId(Number(req.body?.conversa))
    const texto = String(req.body?.texto || '').trim()
    if (!jid) return falha(res, new Error('conversa não encontrada'), 404)
    if (!texto) return falha(res, new Error('texto vazio'))
    try { await ponte.enviarTexto(jid, texto); res.json({ ok: true }) } catch (e) { falha(res, e, 502) }
  })
  app.post('/audio/:id', bruto, async (req, res) => {
    const jid = loja.jidDeId(Number(req.params.id))
    if (!jid) return falha(res, new Error('conversa não encontrada'), 404)
    const corpo = req.body
    if (!Buffer.isBuffer(corpo) || !ehWav(corpo)) return falha(res, new Error('mande um áudio WAV'))
    try {
      await ponte.enviarAudio(jid, wavParaOggOpus(corpo), Math.max(1, Math.round(segundosDoWav(corpo))))
      res.json({ ok: true })
    } catch (e) { falha(res, e, 502) }
  })
  app.get('/midia/:chave', async (req, res) => {
    try { res.type('application/octet-stream').send(await ponte.baixarMidia(req.params.chave)) } catch (e) { falha(res, e, 404) }
  })
  app.get('/eventos', async (req, res) => {
    const desde = Number(req.query.desde) || 0
    const ms = Math.min(30000, Math.max(0, Number(req.query.espera) || 0))
    res.json(await loja.eventos(desde, ms))
  })
  return app
}

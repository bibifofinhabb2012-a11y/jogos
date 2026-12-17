// Situações: o Atendente como robô de "não posso ou não quero atender agora".
// Uma situação diz o que fazer quando alguém escreve ou liga: em chamada, em reunião, fora, dormindo, ou o
// atendimento automático do perfil. Em cada uma o Atendente responde UMA vez por pessoa (com o áudio que a Ágata
// gravou, ou texto), guarda o que a pessoa deixou como recado, avisa na hora se for urgente e fala um resumo quando
// você volta. Quem escolhe a situação: você (voz ou painel), um horário, o Lançador (você em chamada, Não perturbe).
// Nada sai sem passar por aqui: uma resposta por pessoa a cada X horas, com pausa de gente, e nunca para grupos
// nem para quem você marcou como contato pessoal (esses só geram um aviso).
import fs from 'node:fs'
import path from 'node:path'
import { avisoApp, preencher, normalizarComando, diaSemanaLocal, horaLocal, telefoneDoJid } from './util.js'
import { ehWav, ehOgg, ehOggOpus, wavParaOggOpus, segundosDoWav, segundosDoOgg } from './opus.js'

const MINUTO = 60 * 1000
const HORA = 60 * MINUTO
const DEZ_MIN = 10 * MINUTO
const VALIDADE_CHAMADA = 90 * 1000 // o Lançador repete o aviso a cada 30 s; sem ele, a chamada "acaba" sozinha

const ABERTURA = 'Oi! {apresentacao}'
export const PADRAO = {
  normal: { nome: 'Normal', acao: 'passar', texto: '', volta: '' },
  chamada: {
    nome: 'Em chamada',
    acao: 'responder',
    texto: `${ABERTURA} No momento não é possível atender, porque está em uma chamada. Deixe o seu recado que eu aviso, tá?`,
    volta: ''
  },
  reuniao: {
    nome: 'Reunião',
    acao: 'responder',
    texto: `${ABERTURA} No momento não é possível atender, porque está em uma reunião. Deixe o seu recado que eu aviso, tá?`,
    volta: ''
  },
  fora: {
    nome: 'Fora',
    acao: 'responder',
    texto: `${ABERTURA} No momento não é possível atender, porque está fora. Deixe o seu recado que eu aviso, tá?`,
    volta: ''
  },
  dormindo: {
    nome: 'Dormindo',
    acao: 'responder',
    texto: `${ABERTURA} No momento não é possível atender, porque está descansando. Deixe o seu recado que eu aviso assim que possível, tá?`,
    volta: ''
  },
  automatico: { nome: 'Automático', acao: 'perfil', texto: '', volta: '' }
}
const ACOES = ['passar', 'responder', 'perfil']
const FORMATOS = ['audio_ou_texto', 'texto', 'audio_e_texto']
const minutos = (hhmm) => { const m = /^(\d{1,2}):(\d{2})$/.exec(String(hhmm || '').trim()); return m && +m[1] < 24 && +m[2] < 60 ? +m[1] * 60 + +m[2] : null }
const json = (s, vazio) => { try { const j = JSON.parse(s); return j ?? vazio } catch { return vazio } }
const slug = (t) => normalizarComando(t).replace(/\s+/g, '_').slice(0, 24)

export function criarSituacoes ({ banco, envio, ia = null, pastaArquivos = '', agora = () => Date.now(), esperar = (ms) => new Promise(r => setTimeout(r, ms)), pausa = () => 2000 + Math.random() * 3000, log = console }) {
  const aj = (k) => banco.ajuste(k)
  let chamadaAte = 0
  let npAtivo = false
  let npEm = 0
  const avisouPassa = new Map() // jid -> quando avisei que um contato pessoal escreveu

  // ---------- definições ----------
  const defs = () => json(aj('situacao_defs'), {})
  function ids () { return [...Object.keys(PADRAO), ...Object.keys(defs()).filter(k => !(k in PADRAO))] }
  function existe (id) { return ids().includes(id) }
  function definicao (id) {
    const base = PADRAO[id] || { nome: id, acao: 'responder', texto: '', volta: '' }
    const o = defs()[id] || {}
    return {
      id,
      nome: o.nome || base.nome,
      acao: ACOES.includes(o.acao) ? o.acao : base.acao,
      texto: typeof o.texto === 'string' ? o.texto : base.texto,
      volta: typeof o.volta === 'string' ? o.volta : base.volta,
      padrao: id in PADRAO
    }
  }
  function variaveis () {
    const dono = aj('situacao_dono').trim()
    const assistente = aj('situacao_assistente').trim()
    return {
      apresentacao: assistente ? `Aqui é ${assistente}, assistente pessoal${dono ? ' de ' + dono : ''}.` : `Aqui é a assistente pessoal${dono ? ' de ' + dono : ''}.`,
      assistente: assistente || 'a assistente',
      dono: dono || 'a pessoa que você procura',
      de_dono: dono ? ' de ' + dono : ''
    }
  }
  const textoFinal = (id) => preencher(definicao(id).texto, variaveis()).replace(/\s+/g, ' ').trim()
  const textoVolta = (id) => preencher(definicao(id).volta, variaveis()).replace(/\s+/g, ' ').trim()

  // ---------- áudio guardado ----------
  const audios = () => json(aj('situacao_audios'), {})
  function arquivoAudio (id) {
    const a = audios()[id]
    if (!a?.arquivo || !pastaArquivos) return null
    return { ...a, caminho: path.join(pastaArquivos, path.basename(a.arquivo)) }
  }
  function audioValido (id) {
    const a = arquivoAudio(id)
    return !!(a && a.texto === textoFinal(id) && fs.existsSync(a.caminho))
  }
  function guardarAudio (id, corpo, textoDito) {
    if (!existe(id) || definicao(id).acao !== 'responder') return { ok: false, texto: 'Essa situação não responde com áudio.' }
    if (!Buffer.isBuffer(corpo) || corpo.length < 100) return { ok: false, texto: 'O áudio chegou vazio.' }
    if (String(textoDito || '').trim() !== textoFinal(id)) return { ok: false, texto: 'O texto da situação mudou depois que o áudio foi feito. Peça o áudio de novo.' }
    let ogg = corpo
    let segundos = 0
    if (ehWav(corpo)) { segundos = segundosDoWav(corpo); ogg = wavParaOggOpus(corpo) } else if (ehOggOpus(corpo)) segundos = segundosDoOgg(corpo) || 0
    else return { ok: false, texto: 'O áudio veio num formato que não serve. Use WAV ou OGG com Opus (o painel converte qualquer áudio sozinho).' }
    const arquivo = `situacao-${id}.ogg`
    fs.mkdirSync(pastaArquivos, { recursive: true })
    fs.writeFileSync(path.join(pastaArquivos, arquivo), ogg)
    const todos = audios()
    todos[id] = { arquivo, texto: textoFinal(id), segundos, em: agora() }
    banco.salvarAjuste('situacao_audios', JSON.stringify(todos))
    return { ok: true, texto: `Guardei o áudio da situação ${definicao(id).nome}.` }
  }

  // ---------- horários ----------
  const horarios = () => json(aj('situacao_horarios'), []).filter(h => h && existe(h.situacao))
  function noHorario (h, t) {
    const de = minutos(h.de)
    const ate = minutos(h.ate)
    if (de == null || ate == null || de === ate) return false
    const dias = String(h.dias || '0123456')
    const dia = diaSemanaLocal(t)
    const [hh, mm] = horaLocal(t).split(':').map(Number)
    const m = hh * 60 + mm
    if (de < ate) return dias.includes(String(dia)) && m >= de && m < ate
    return (m >= de && dias.includes(String(dia))) || (m < ate && dias.includes(String((dia + 6) % 7)))
  }
  const horarioAgora = (t) => horarios().find(h => noHorario(h, t)) || null
  function fimDaJanela (t) {
    for (let i = 1; i <= 1500; i++) if (!horarioAgora(t + i * MINUTO)) return t + i * MINUTO
    return t + 12 * HORA
  }
  function definirHorarios (lista) {
    if (!Array.isArray(lista)) return { ok: false, texto: 'A lista de horários veio errada.' }
    const limpa = []
    for (const h of lista.slice(0, 20)) {
      if (!existe(h?.situacao) || definicao(h.situacao).acao === 'passar') return { ok: false, texto: 'Escolha uma situação que responda ou atenda, não a Normal.' }
      if (minutos(h.de) == null || minutos(h.ate) == null || minutos(h.de) === minutos(h.ate)) return { ok: false, texto: 'Os horários precisam estar como 23:00 e 07:00, e ser diferentes.' }
      const dias = String(h.dias ?? '0123456').replace(/[^0-6]/g, '')
      if (!dias) return { ok: false, texto: 'Escolha pelo menos um dia da semana.' }
      limpa.push({ situacao: h.situacao, de: h.de.trim(), ate: h.ate.trim(), dias: [...new Set(dias)].sort().join('') })
    }
    banco.salvarAjuste('situacao_horarios', JSON.stringify(limpa))
    return { ok: true, texto: limpa.length ? `Guardei ${limpa.length === 1 ? '1 horário' : limpa.length + ' horários'}.` : 'Tirei todos os horários.' }
  }

  // ---------- qual situação vale agora ----------
  const manual = () => json(aj('situacao_manual'), null)
  function efetiva (t = agora()) {
    if (chamadaAte > t && existe('chamada')) return { id: 'chamada', origem: 'chamada', ate: null }
    const m = manual()
    if (m && existe(m.id) && (!m.ate || m.ate > t)) return { id: m.id, origem: 'manual', ate: m.ate || null }
    const np = aj('situacao_nao_perturbe')
    if (np && existe(np) && npAtivo && t - npEm < 12 * HORA) return { id: np, origem: 'nao_perturbe', ate: null }
    const h = horarioAgora(t)
    if (h) return { id: h.situacao, origem: 'horario', ate: fimDaJanela(t) }
    return { id: 'normal', origem: 'normal', ate: null }
  }
  const horaFalada = (ts) => { const [h, m] = horaLocal(ts).split(':'); return m === '00' ? `${+h} horas` : `${+h} e ${m}` }

  function definir (id, { horas = 0 } = {}) {
    if (!existe(id)) return { ok: false, texto: 'Não conheço essa situação.' }
    const t = agora()
    if (id === 'normal') {
      // "volta ao normal" vale até acabar o horário ou o Não perturbe de agora; depois o horário volta a valer.
      const e = efetiva(t)
      const preso = e.origem === 'horario' || e.origem === 'nao_perturbe'
      banco.salvarAjuste('situacao_manual', preso ? JSON.stringify({ id: 'normal', ate: e.origem === 'horario' ? e.ate : t + 12 * HORA }) : '')
      chamadaAte = 0
      return { ok: true, id, texto: 'Situação: Normal. Ninguém recebe resposta automática por causa de situação.' }
    }
    const ate = Number(horas) > 0 ? t + Number(horas) * HORA : null
    banco.salvarAjuste('situacao_manual', JSON.stringify({ id, ate }))
    const d = definicao(id)
    const quando = ate ? `, até as ${horaFalada(ate)}` : ', até você voltar ao normal'
    const oque = d.acao === 'responder' ? ` Quem escrever recebe: ${textoFinal(id)}` : d.acao === 'perfil' ? ' O Atendente atende pelo perfil.' : ''
    return { ok: true, id, ate, texto: `Situação: ${d.nome}${quando}.${oque}` }
  }

  function gatilho (tipo, ativa) {
    const t = agora()
    if (tipo === 'chamada') {
      chamadaAte = ativa ? t + VALIDADE_CHAMADA : 0
      return { ok: true, texto: ativa ? 'Chamada anotada.' : 'Chamada terminou.' }
    }
    if (tipo === 'nao_perturbe') {
      npAtivo = !!ativa
      npEm = t
      return { ok: true, texto: ativa ? 'Não perturbe anotado.' : 'Não perturbe desligado.' }
    }
    return { ok: false, texto: 'Gatilho desconhecido.' }
  }

  // ---------- editar situações e ajustes ----------
  function salvarDefinicao (id, campos) {
    const todos = defs()
    let novoId = id
    if (!novoId) {
      novoId = slug(campos.nome)
      if (!novoId || existe(novoId)) return { ok: false, texto: novoId ? 'Já existe uma situação com esse nome.' : 'Faltou o nome da situação.' }
      if (ids().length >= 30) return { ok: false, texto: 'São situações demais.' }
    } else if (!existe(novoId)) return { ok: false, texto: 'Não conheço essa situação.' }
    const o = { ...(todos[novoId] || {}) }
    if (typeof campos.nome === 'string' && campos.nome.trim()) o.nome = campos.nome.trim().slice(0, 40)
    if (typeof campos.texto === 'string') o.texto = campos.texto.trim().slice(0, 900)
    if (typeof campos.volta === 'string') o.volta = campos.volta.trim().slice(0, 400)
    if (campos.acao != null) {
      if (!ACOES.includes(campos.acao) || novoId === 'normal') return { ok: false, texto: 'Ação inválida para essa situação.' }
      o.acao = campos.acao
    }
    if (!(novoId in PADRAO)) o.acao ??= 'responder'
    todos[novoId] = o
    const d = { ...definicao(novoId), ...o }
    if (d.acao === 'responder' && !String(d.texto || '').trim()) return { ok: false, texto: 'Escreva o que a assistente responde nessa situação.' }
    banco.salvarAjuste('situacao_defs', JSON.stringify(todos))
    return { ok: true, id: novoId, texto: `Guardei a situação ${definicao(novoId).nome}.` }
  }
  function remover (id) {
    const todos = defs()
    if (!(id in todos)) return { ok: false, texto: 'Não há o que desfazer nessa situação.' }
    const nome = definicao(id).nome
    delete todos[id]
    banco.salvarAjuste('situacao_defs', JSON.stringify(todos))
    if (!(id in PADRAO)) {
      banco.salvarAjuste('situacao_horarios', JSON.stringify(horarios().filter(h => h.situacao !== id)))
      if (manual()?.id === id) banco.salvarAjuste('situacao_manual', '')
      if (aj('situacao_nao_perturbe') === id) banco.salvarAjuste('situacao_nao_perturbe', '')
      return { ok: true, texto: `Apaguei a situação ${nome}.` }
    }
    return { ok: true, texto: `A situação ${nome} voltou ao texto de fábrica.` }
  }
  const CONFIG = {
    intervalo_horas: (v) => { const n = Number(v); return Number.isFinite(n) && n >= 0 && n <= 72 ? ['situacao_intervalo_horas', String(n)] : null },
    urgentes: (v) => (typeof v === 'string' && v.length <= 300 ? ['situacao_urgentes', v.trim()] : null),
    formato: (v) => (FORMATOS.includes(v) ? ['situacao_formato', v] : null),
    dono: (v) => (typeof v === 'string' && v.length <= 40 ? ['situacao_dono', v.trim()] : null),
    assistente: (v) => (typeof v === 'string' && v.length <= 40 ? ['situacao_assistente', v.trim()] : null),
    chamada_perdida: (v) => ['situacao_chamada_perdida', v === true || v === '1' || v === 'on' ? '1' : '0'],
    texto_chamada_normal: (v) => (typeof v === 'string' && v.length <= 500 ? ['situacao_texto_chamada_normal', v.trim()] : null),
    tts: (v) => ['situacao_tts', v === true || v === '1' || v === 'on' ? '1' : '0'],
    voz: (v) => (typeof v === 'string' && /^[A-Za-z]{2,20}$/.test(v) ? ['situacao_voz', v] : null),
    transcrever: (v) => ['situacao_transcrever', v === true || v === '1' || v === 'on' ? '1' : '0'],
    nao_perturbe: (v) => (v === '' || (existe(v) && definicao(v).acao !== 'passar') ? ['situacao_nao_perturbe', v] : null)
  }
  function configurar (campos) {
    const feitos = []
    for (const [k, v] of Object.entries(campos || {})) {
      if (!(k in CONFIG)) continue
      const r = CONFIG[k](v)
      if (!r) return { ok: false, texto: `O valor de ${k} não serve.` }
      banco.salvarAjuste(r[0], r[1])
      feitos.push(k)
    }
    return feitos.length ? { ok: true, texto: 'Guardei.' } : { ok: false, texto: 'Nada para guardar.' }
  }

  function apagarAudio (id) {
    const a = arquivoAudio(id)
    if (!a) return { ok: false, texto: 'Essa situação não tem áudio.' }
    try { fs.unlinkSync(a.caminho) } catch { /* já não existia */ }
    const todos = audios()
    delete todos[id]
    banco.salvarAjuste('situacao_audios', JSON.stringify(todos))
    return { ok: true, texto: `Apaguei o áudio da situação ${definicao(id).nome}. Ela responde em texto até haver outro.` }
  }

  // Voz do Gemini, só se a pessoa ligou (o texto da situação vai ao Google).
  async function gerarVoz (id) {
    if (!existe(id) || definicao(id).acao !== 'responder') return { ok: false, texto: 'Essa situação não responde com áudio.' }
    if (aj('situacao_tts') !== '1') return { ok: false, texto: 'A voz do Gemini está desligada. Ligue em Ajustes, sabendo que o texto da situação vai ao Google.' }
    if (!ia?.falar) return { ok: false, texto: 'Este Atendente não tem a voz do Gemini.' }
    const texto = textoFinal(id)
    if (!texto) return { ok: false, texto: 'A situação está sem texto.' }
    try {
      const wav = await ia.falar(texto, aj('situacao_voz') || 'Kore')
      return guardarAudio(id, wav, texto)
    } catch (e) { return { ok: false, texto: 'Não consegui gerar a voz: ' + (e.message || e) } }
  }

  // ---------- o que a pessoa mandou ----------
  async function descrever (msg) {
    const texto = String(msg.texto || '').replace(/\s+/g, ' ').trim().slice(0, 400)
    if (msg.tipo === 'texto') return { tipo: 'texto', texto }
    if (msg.tipo === 'imagem') return { tipo: 'imagem', texto: texto ? `mandou uma imagem: ${texto}` : 'mandou uma imagem' }
    if (msg.tipo === 'documento') return { tipo: 'outro', texto: 'mandou um documento' }
    if (msg.tipo === 'audio') {
      const s = msg.segundos ? ` de ${msg.segundos} segundos` : ''
      if (aj('situacao_transcrever') === '1' && ia && msg.baixar) {
        try {
          const t = await ia.transcrever(await msg.baixar(), msg.mimetype || 'audio/ogg')
          if (t) return { tipo: 'audio', texto: `mandou um áudio${s}. Disse: ${t.slice(0, 350)}` }
        } catch (e) { log.warn?.({ err: e }, 'não consegui transcrever o recado') }
      }
      return { tipo: 'audio', texto: `mandou um áudio${s}` }
    }
    return { tipo: 'outro', texto: 'mandou uma mensagem que não é texto' }
  }
  function ehUrgente (texto) {
    const t = ` ${normalizarComando(texto)} `
    return aj('situacao_urgentes').split(',').map(p => normalizarComando(p)).filter(Boolean).some(p => t.includes(` ${p} `))
  }
  const nomeDe = (jid, nome) => nome || banco.cliente(jid)?.nome_whatsapp || telefoneDoJid(jid) || 'Alguém'

  function guardarRecado (jid, nome, d, id, t) {
    const antes = banco.recadosDesde(jid, t - DEZ_MIN).length
    const urgente = d.tipo !== 'chamada' && ehUrgente(d.texto) ? true : antes >= (d.tipo === 'chamada' ? 1 : 2)
    banco.criarRecado({ jid, nome, tipo: d.tipo, texto: d.texto, situacao: id, urgente }, t)
    if (banco.cliente(jid)) banco.criarAnotacao(jid, `Recado (${definicao(id).nome}): ${d.texto}`.slice(0, 500), t)
    if (urgente) avisoApp(`Urgente: ${nome}`, `${nome} ${d.texto}. Pode ser urgente: ${antes >= 1 ? 'insistiu' : 'usou palavra de urgência'}.`, { tipo: 'urgente' })
    return urgente
  }

  // ---------- responder ----------
  async function enviarResposta (jid, id) {
    const texto = textoFinal(id)
    const formato = aj('situacao_formato')
    await esperar(pausa())
    if (formato !== 'texto' && audioValido(id)) {
      try {
        const a = arquivoAudio(id)
        await envio.enviarAudio(jid, fs.readFileSync(a.caminho), a.segundos || undefined, { conferir: false })
        if (formato === 'audio_e_texto') await envio.enviarTexto(jid, texto)
        return 'audio'
      } catch (e) { log.warn?.({ err: e }, 'o áudio da situação falhou; mando texto') }
    }
    await envio.enviarTexto(jid, texto)
    return 'texto'
  }
  const perguntaVolta = (texto) => / (quando|que horas|ate quando|volta|retorna|demora|responde) /.test(` ${normalizarComando(texto)} `)

  async function responder (jid, id, texto, t) {
    const intervalo = (Number(aj('situacao_intervalo_horas')) || 0) * HORA
    const r = banco.respostaDaSituacao(jid)
    if (r && t - r.em < intervalo) {
      // já respondi: só diz "quando volta" se a pessoa perguntou, e uma vez
      const v = textoVolta(id)
      if (v && perguntaVolta(texto) && !(r.volta_em && t - r.volta_em < intervalo)) {
        banco.gravarVoltaDaSituacao(jid, t)
        await esperar(pausa())
        await envio.enviarTexto(jid, v)
        return 'volta'
      }
      return null
    }
    banco.gravarRespostaDaSituacao(jid, t)
    try { return await enviarResposta(jid, id) } catch (e) {
      banco.apagarRespostaDaSituacao(jid) // não conseguiu: na próxima mensagem tenta de novo
      log.warn?.({ err: e }, 'não consegui responder pela situação')
      return null
    }
  }

  // ---------- entradas ----------
  // Mensagem de alguém. Devolve 'tratada' (a situação cuidou), 'perfil' (siga o atendimento do perfil mesmo com o
  // modo quieto) ou null (como sempre).
  async function aoReceber (msg) {
    const t = agora()
    const e = efetiva(t)
    const d = definicao(e.id)
    if (d.acao === 'perfil') return 'perfil'
    if (d.acao !== 'responder') return null
    const nome = nomeDe(msg.jid, msg.nomeWhatsapp)
    const conteudo = await descrever(msg)
    guardarRecado(msg.jid, nome, conteudo, e.id, t)
    await responder(msg.jid, e.id, conteudo.texto, t)
    return 'tratada'
  }

  // Quem você marcou como contato pessoal nunca recebe resposta, mas numa situação que responde você fica sabendo.
  function contatoQuePassa (msg) {
    const t = agora()
    if (definicao(efetiva(t).id).acao !== 'responder') return
    const antes = avisouPassa.get(msg.jid)
    if (antes && t - antes < DEZ_MIN) return
    avisouPassa.set(msg.jid, t)
    const nome = nomeDe(msg.jid, msg.nomeWhatsapp)
    const o = msg.tipo === 'texto' && msg.texto ? `: ${String(msg.texto).slice(0, 200)}` : ''
    avisoApp(`${nome} escreveu`, `${nome} escreveu${o}`, { tipo: 'passa' })
  }

  // Alguém ligou e você não atendeu (nem estava em condições). { jid, nome, video }
  async function aoChamadaPerdida ({ jid, nome, video = false }) {
    const t = agora()
    const c = banco.tocarCliente(jid, nome || null, t)
    const quem = nomeDe(jid, nome)
    const e = efetiva(t)
    const d = definicao(e.id)
    const tipoChamada = video ? 'ligou por vídeo e não foi atendido' : 'ligou e não foi atendido'
    if (c.ignorado) {
      if (d.acao === 'responder') avisoApp(`${quem} ligou`, `${quem} ligou e você não atendeu.`, { tipo: 'passa' })
      return null
    }
    if (c.com_mago || (c.pausado_ate && c.pausado_ate > t)) return null
    if (d.acao === 'responder') {
      guardarRecado(jid, quem, { tipo: 'chamada', texto: tipoChamada }, e.id, t)
      if (aj('situacao_chamada_perdida') === '1') await responder(jid, e.id, '', t)
      return 'tratada'
    }
    const normal = aj('situacao_texto_chamada_normal').trim()
    if (d.acao === 'passar' && normal) {
      const intervalo = (Number(aj('situacao_intervalo_horas')) || 0) * HORA
      const r = banco.respostaDaSituacao(jid)
      if (r && t - r.em < intervalo) return null
      banco.gravarRespostaDaSituacao(jid, t)
      try { await esperar(pausa()); await envio.enviarTexto(jid, preencher(normal, variaveis())) } catch (err) { banco.apagarRespostaDaSituacao(jid); log.warn?.({ err }, 'não consegui responder a chamada perdida') }
      return 'texto'
    }
    return null
  }

  // ---------- recados ----------
  function resumo ({ marcar = false } = {}) {
    const lista = banco.recadosNaoLidos()
    if (!lista.length) return { ok: true, total: 0, pessoas: [], texto: 'Nenhum recado novo.' }
    const por = new Map()
    for (const r of lista) {
      if (!por.has(r.jid)) por.set(r.jid, { jid: r.jid, nome: nomeDe(r.jid, r.nome), recados: [], urgente: false })
      const p = por.get(r.jid)
      p.recados.push(r.texto)
      if (r.urgente) p.urgente = true
    }
    const pessoas = [...por.values()].sort((a, b) => Number(b.urgente) - Number(a.urgente))
    const frase = (p) => {
      const itens = [...new Set(p.recados)].slice(0, 3).map(x => x.slice(0, 140)).join('; ')
      return `${p.urgente ? 'Urgente, ' : ''}${p.nome}${p.recados.length > 1 ? `, ${p.recados.length} recados` : ''}: ${itens}.`
    }
    const cab = `${lista.length === 1 ? '1 recado' : lista.length + ' recados'}, de ${pessoas.length === 1 ? '1 pessoa' : pessoas.length + ' pessoas'}.`
    if (marcar) banco.marcarRecadosLidos(agora())
    return { ok: true, total: lista.length, pessoas: pessoas.map(p => ({ nome: p.nome, jid: p.jid, urgente: p.urgente, recados: p.recados })), texto: `${cab} ${pessoas.map(frase).join(' ')}` }
  }

  // ---------- passa / não passa ----------
  function passa (nome, sim) {
    const achados = banco.clientePorNome(nome)
    const jaIgnorados = banco.contatos().filter(c => c.ignorado && [c.nome_whatsapp].some(n => normalizarComando(n || '').includes(normalizarComando(nome))))
    const todos = sim ? achados : jaIgnorados
    if (!todos.length) return { ok: false, texto: `Não achei ninguém com o nome ${nome} entre quem já escreveu para o Atendente.` }
    if (todos.length > 1) return { ok: false, texto: `Achei ${todos.length} pessoas com esse nome: ${todos.slice(0, 5).map(c => c.nome_whatsapp || c.nome_pedido || telefoneDoJid(c.jid)).join(', ')}. Diga o nome completo.` }
    banco.marcarIgnorado(todos[0].jid, sim)
    const n = todos[0].nome_whatsapp || todos[0].nome_pedido || nome
    return { ok: true, texto: sim ? `${n} agora é contato pessoal: o Atendente nunca responde, e numa situação que responde você recebe só um aviso.` : `${n} voltou a receber as respostas do Atendente.` }
  }

  // ---------- estado e relógio ----------
  function estado () {
    const e = efetiva()
    const d = definicao(e.id)
    const lista = ids().map(id => {
      const x = definicao(id)
      return { id, nome: x.nome, acao: x.acao, padrao: x.padrao, texto: textoFinal(id), volta: textoVolta(id), tem_audio: audioValido(id), precisa_audio: x.acao === 'responder' && !!textoFinal(id) && !audioValido(id) }
    })
    const naoLidos = banco.recadosNaoLidos().length
    const origem = { manual: 'escolhida por você', chamada: 'você está em chamada', horario: 'pelo horário', nao_perturbe: 'pelo Não perturbe', normal: '' }[e.origem]
    const texto = e.id === 'normal'
      ? `Situação: Normal.${naoLidos ? ` ${naoLidos === 1 ? '1 recado novo' : naoLidos + ' recados novos'}.` : ''}`
      : `Situação: ${d.nome}${origem ? `, ${origem}` : ''}${e.ate && e.origem !== 'chamada' ? `, até as ${horaFalada(e.ate)}` : ''}.${naoLidos ? ` ${naoLidos === 1 ? '1 recado novo' : naoLidos + ' recados novos'}.` : ''}`
    return {
      ok: true,
      situacao: e.id,
      nome: d.nome,
      acao: d.acao,
      origem: e.origem,
      ate: e.ate,
      texto,
      nao_lidos: naoLidos,
      situacoes: lista,
      precisam_audio: lista.filter(s => s.precisa_audio).map(s => s.id),
      horarios: horarios(),
      config: {
        intervalo_horas: Number(aj('situacao_intervalo_horas')) || 0,
        urgentes: aj('situacao_urgentes'),
        formato: aj('situacao_formato'),
        dono: aj('situacao_dono'),
        assistente: aj('situacao_assistente'),
        chamada_perdida: aj('situacao_chamada_perdida') === '1',
        texto_chamada_normal: aj('situacao_texto_chamada_normal'),
        transcrever: aj('situacao_transcrever') === '1',
        tts: aj('situacao_tts') === '1',
        voz: aj('situacao_voz') || 'Kore',
        nao_perturbe: aj('situacao_nao_perturbe')
      }
    }
  }

  // Todo minuto: avisa quando você sai de uma situação que respondia e deixaram recado, e quando um horário liga
  // uma situação. Também limpa recados velhos.
  function verificar () {
    const t = agora()
    const e = efetiva(t)
    const antes = aj('situacao_ultima') || 'normal'
    if (e.id !== antes) {
      banco.salvarAjuste('situacao_ultima', e.id)
      const dAntes = existe(antes) ? definicao(antes) : null
      const dAgora = definicao(e.id)
      if (dAntes?.acao === 'responder' && dAgora.acao !== 'responder' && banco.recadosNaoLidos().length) {
        avisoApp('Recados', resumo().texto, { tipo: 'recados' })
      } else if (dAgora.acao === 'responder' && e.origem === 'horario') {
        avisoApp('Situação', `Entrei na situação ${dAgora.nome}, pelo horário. Quem escrever recebe a resposta e o recado fica guardado.`, { tipo: 'situacao' })
      }
    }
    banco.apagarRecadosAntes(t - (Number(aj('retencao_dias')) || 90) * 24 * HORA)
  }

  return {
    estado, efetiva, definir, gatilho, aoReceber, aoChamadaPerdida, contatoQuePassa, resumo, passa, verificar,
    salvarDefinicao, remover, configurar, definirHorarios, guardarAudio, apagarAudio, gerarVoz, caminhoAudio: (id) => (audioValido(id) ? arquivoAudio(id).caminho : null), definicao, textoFinal, audioValido, ids
  }
}

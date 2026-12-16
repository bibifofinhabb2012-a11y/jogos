// IA no painel (Gemini e Groq, com a chave da pessoa, guardada só no banco do celular):
//   revisar um texto (corrigir, deixar mais claro, mais curto, mais formal ou mais acolhedor),
//   sugerir textos para as listas de envio (carta do dia, previsão por signo) e
//   montar um perfil inteiro a partir de uma descrição do atendimento.
// Nada sai para os clientes sem passar pela pessoa: tudo volta como rascunho para ouvir, mudar e aprovar.
// Para a IA vai só o texto que está sendo escrito (e o nome da lista); dados de clientes não vão.
import { SIGNOS } from './util.js'

export const MODELOS_GEMINI = [
  ['gemini-4-hydrogen', 'Gemini 4 Hydrogen (padrão, grátis)'],
  ['gemini-3.5-flash-lite', 'Gemini 3.5 Flash-Lite (grátis, mais simples)'],
  ['gemini-3.8-flash', 'Gemini 3.8 Flash']
]
export const MODELOS_GROQ = [
  ['openai/gpt-oss-120b', 'GPT-OSS 120B (padrão)'],
  ['llama-3.3-70b-versatile', 'Llama 3.3 70B'],
  ['openai/gpt-oss-20b', 'GPT-OSS 20B (mais rápido)'],
  ['llama-3.1-8b-instant', 'Llama 3.1 8B (o mais rápido, mais simples)']
]
export const SERVICOS = [
  ['nenhum', 'Nenhuma: sem IA no painel'],
  ['gemini', 'Gemini, do Google'],
  ['groq', 'Groq'],
  ['ambas', 'Gemini, e o Groq quando o Gemini falhar']
]

export const MODOS_REVISAO = [
  ['corrigir', 'Só corrigir ortografia e pontuação', 'Corrija só ortografia, acentos, pontuação, concordância e letras maiúsculas. Não mude o sentido, o tom, a ordem nem o tamanho.'],
  ['claro', 'Deixar mais claro', 'Corrija os erros e deixe o texto mais claro e fácil de entender por quem vai ler no WhatsApp, sem mudar o que ele diz nem aumentar muito.'],
  ['curto', 'Deixar mais curto', 'Corrija os erros e deixe o texto mais curto e direto, mantendo todas as informações importantes.'],
  ['formal', 'Deixar mais formal', 'Corrija os erros e deixe o tom mais formal e profissional, sem ficar frio.'],
  ['acolhedor', 'Deixar mais acolhedor', 'Corrija os erros e deixe o tom mais acolhedor e caloroso, sem exagero e sem prometer nada que o texto não promete.']
]

const REGRAS_TEXTO = 'Escreva em português do Brasil. Mantenha exatamente como estão as palavras entre chaves, como {pedido} ou {nome}: ' +
  'são trocadas pelo valor certo na hora do envio. Mantenha emojis, quebras de linha e a formatação do WhatsApp (*negrito*, _itálico_). ' +
  'Não suponha o gênero de quem lê: prefira formas neutras.'

export const chaves = (texto) => [...new Set(String(texto || '').match(/\{[a-z_]+\}/g) || [])]

export function criarIA ({ banco, fetch: buscar = globalThis.fetch, log = console }) {
  const a = (k) => String(banco.ajuste(k) || '').trim()
  const servico = () => {
    const s = a('ia_servico')
    return SERVICOS.some(([id]) => id === s) ? s : 'nenhum'
  }
  const chaveGemini = () => a('ia_chave_gemini')
  const chaveGroq = () => a('ia_chave_groq')

  function configurada () {
    const s = servico()
    if (s === 'gemini') return !!chaveGemini()
    if (s === 'groq') return !!chaveGroq()
    if (s === 'ambas') return !!(chaveGemini() || chaveGroq())
    return false
  }

  function nome () {
    const s = servico()
    if (s === 'ambas') return chaveGemini() && chaveGroq() ? 'Gemini e Groq' : chaveGemini() ? 'Gemini' : 'Groq'
    return s === 'gemini' ? 'Gemini' : s === 'groq' ? 'Groq' : 'nenhuma'
  }

  async function pedirJson (url, corpo, cabecalhos, tempo = 120000) {
    const ctl = new AbortController()
    const t = setTimeout(() => ctl.abort(), tempo)
    try {
      const r = await buscar(url, { method: 'POST', headers: { 'content-type': 'application/json', ...cabecalhos }, body: JSON.stringify(corpo), signal: ctl.signal })
      const txt = await r.text()
      let j = null
      try { j = JSON.parse(txt) } catch { /* não é json */ }
      return { status: r.status, j, txt }
    } catch (e) {
      if (e.name === 'AbortError') throw passageiro(0, 'a IA demorou demais para responder')
      throw passageiro(0, 'sem internet ou o serviço não respondeu')
    } finally {
      clearTimeout(t)
    }
  }
  function passageiro (cod, msg) { const e = new Error(msg); e.cod = cod; e.passageiro = true; return e }
  const msgDe = (r) => r.j?.error?.message || String(r.txt || '').slice(0, 200)

  async function gemini (instrucao, texto, json) {
    const chave = chaveGemini()
    if (!chave) throw new Error('Falta a chave do Gemini. Ponha em IA, no painel.')
    const fila = [a('ia_modelo_gemini') || MODELOS_GEMINI[0][0], ...MODELOS_GEMINI.map(([m]) => m)].filter((m, i, l) => l.indexOf(m) === i)
    const corpo = {
      system_instruction: { parts: [{ text: instrucao }] },
      contents: [{ role: 'user', parts: [{ text: texto }] }],
      ...(json ? { generationConfig: { responseMimeType: 'application/json' } } : {})
    }
    let ultimo = null
    for (const [k, modelo] of fila.entries()) {
      for (let t = 0; t < (k === 0 ? 2 : 1); t++) {
        const r = await pedirJson(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(modelo)}:generateContent`, corpo, { 'x-goog-api-key': chave })
        if (r.status === 200) {
          const partes = r.j?.candidates?.[0]?.content?.parts || []
          const saida = partes.filter(p => !p.thought && typeof p.text === 'string').map(p => p.text).join('').trim()
          if (saida) return saida
          ultimo = passageiro(200, 'o Gemini respondeu vazio')
          continue
        }
        if (r.status === 400 && /API_KEY_INVALID/.test(r.txt)) throw new Error('A chave do Gemini não é válida. Confira se colou a chave inteira.')
        if (r.status === 403) throw new Error('O Gemini recusou a chave: ' + msgDe(r))
        if ([404, 429, 500, 502, 503, 504].includes(r.status)) {
          ultimo = passageiro(r.status, r.status === 429 ? 'o Gemini pediu para esperar (limite do plano grátis)' : r.status === 404 ? 'modelo do Gemini não encontrado' : 'o Gemini está sobrecarregado')
          if (r.status === 404 || r.status === 429) break
          await new Promise(res => setTimeout(res, 1500))
          continue
        }
        throw new Error(`O Gemini respondeu com erro ${r.status}: ${msgDe(r)}`)
      }
    }
    throw ultimo || new Error('O Gemini não respondeu.')
  }

  async function groq (instrucao, texto, json) {
    const chave = chaveGroq()
    if (!chave) throw new Error('Falta a chave do Groq. Ponha em IA, no painel.')
    const fila = [a('ia_modelo_groq') || MODELOS_GROQ[0][0], ...MODELOS_GROQ.map(([m]) => m)].filter((m, i, l) => l.indexOf(m) === i)
    let ultimo = null
    for (const modelo of fila) {
      const corpo = {
        model: modelo,
        messages: [{ role: 'system', content: instrucao }, { role: 'user', content: texto }],
        temperature: json ? 0.6 : 0.4,
        ...(json ? { response_format: { type: 'json_object' } } : {})
      }
      const r = await pedirJson('https://api.groq.com/openai/v1/chat/completions', corpo, { authorization: `Bearer ${chave}` })
      if (r.status === 200) {
        const saida = String(r.j?.choices?.[0]?.message?.content || '').trim()
        if (saida) return saida
        ultimo = passageiro(200, 'o Groq respondeu vazio')
        continue
      }
      if (r.status === 401) throw new Error('A chave do Groq não é válida. Confira se colou a chave inteira.')
      if ([400, 404, 413, 429, 500, 502, 503, 504].includes(r.status)) {
        ultimo = passageiro(r.status, r.status === 429 ? 'o Groq pediu para esperar (limite por minuto)' : `o Groq respondeu ${r.status}: ${msgDe(r)}`)
        continue
      }
      throw new Error(`O Groq respondeu com erro ${r.status}: ${msgDe(r)}`)
    }
    throw ultimo || new Error('O Groq não respondeu.')
  }

  /** Pergunta à IA escolhida. Com "ambas", tenta o Gemini e, se falhar, o Groq. */
  async function perguntar (instrucao, texto, { json = false } = {}) {
    const s = servico()
    if (!configurada()) throw new Error('A IA ainda não está ligada. Escolha o serviço e ponha a chave em IA, no painel.')
    if (s === 'gemini') return gemini(instrucao, texto, json)
    if (s === 'groq') return groq(instrucao, texto, json)
    // as duas
    if (!chaveGemini()) return groq(instrucao, texto, json)
    try {
      return await gemini(instrucao, texto, json)
    } catch (e) {
      if (!chaveGroq()) throw e
      log.warn?.({ err: e.message }, 'Gemini falhou; tentando o Groq')
      return groq(instrucao, texto, json)
    }
  }

  function lerJson (txt) {
    const s = String(txt || '').replace(/^```(?:json)?\s*/i, '').replace(/```\s*$/, '').trim()
    try { return JSON.parse(s) } catch { /* segue */ }
    const i = s.indexOf('{')
    const f = s.lastIndexOf('}')
    if (i >= 0 && f > i) { try { return JSON.parse(s.slice(i, f + 1)) } catch { /* segue */ } }
    throw new Error('A IA respondeu num formato que não entendi. Tente de novo.')
  }

  // ---------- revisar um texto ----------
  async function revisar (texto, modo = 'corrigir') {
    const m = MODOS_REVISAO.find(([id]) => id === modo) || MODOS_REVISAO[0]
    const instrucao = `Você revisa mensagens de um atendimento pelo WhatsApp. ${m[2]} ${REGRAS_TEXTO} ` +
      'Responda só com o texto revisado, sem comentários, sem explicar o que mudou e sem aspas em volta.'
    let r = await perguntar(instrucao, String(texto))
    r = r.replace(/^["“](.*)["”]$/s, '$1').trim()
    const faltam = chaves(texto).filter(k => !r.includes(k))
    return { texto: r, faltam }
  }

  // ---------- sugerir textos para uma lista de envio ----------
  async function sugerir (lista, { pedido = '', quantidade = 5, porSigno = false, exemplos = [] } = {}) {
    const n = porSigno ? SIGNOS.length : Math.max(1, Math.min(30, Number(quantidade) || 5))
    const instrucao = 'Você escreve mensagens curtas que um atendimento manda pelo WhatsApp para quem se inscreveu numa lista ' +
      '(carta do dia, previsão por signo, mensagem do dia). Cada texto é independente e vai sozinho para a pessoa. ' +
      `${REGRAS_TEXTO} Não use as palavras entre chaves, a não ser que o pedido diga. Não prometa resultados nem dê conselhos de saúde, dinheiro ou justiça como certos. ` +
      'O texto entra no lugar de {conteudo} no modelo da lista: não repita o que o modelo já diz (como a saudação, o título ou como sair da lista). ' +
      (porSigno
        ? `Escreva exatamente um texto para cada um dos 12 signos (${SIGNOS.join(', ')}). Responda SÓ com JSON: {"textos":[{"signo":"Áries","texto":"..."}, ...]}.`
        : `Escreva exatamente ${n} textos diferentes entre si e diferentes dos que já existem. Responda SÓ com JSON: {"textos":[{"texto":"..."}, ...]}.`)
    const contexto = [
      `Lista: ${lista.nome}.`,
      `Modelo da mensagem: ${lista.modelo || '{conteudo}'}`,
      `Quem atende: ${banco.ajuste('nome_atendente') || 'não informado'}. Atendimento: ${banco.ajuste('perfil_nome') || 'não informado'}.`,
      `Pedido: ${pedido.trim() || (porSigno ? 'uma previsão curta para cada signo' : 'textos no mesmo estilo dos que já existem')}.`,
      exemplos.length ? 'Textos que já existem (para seguir o estilo e não repetir):\n' + exemplos.map(t => '- ' + t.replace(/\s+/g, ' ').slice(0, 300)).join('\n') : ''
    ].filter(Boolean).join('\n')
    const j = lerJson(await perguntar(instrucao, contexto, { json: true }))
    let textos = (Array.isArray(j) ? j : j.textos || [])
      .map(t => (typeof t === 'string' ? { texto: t } : { texto: String(t?.texto || '').trim(), signo: t?.signo }))
      .filter(t => t.texto)
    if (porSigno) {
      textos = textos.map(t => ({ ...t, signo: SIGNOS.find(s => s.toLowerCase() === String(t.signo || '').trim().toLowerCase()) || null }))
    } else {
      textos = textos.map(t => ({ texto: t.texto, signo: null })).slice(0, n)
    }
    if (!textos.length) throw new Error('A IA não mandou nenhum texto. Tente de novo, talvez explicando melhor o que quer.')
    return textos
  }

  // ---------- montar um perfil a partir de uma descrição ----------
  async function criarPerfil (descricao, { exemplo, textos }) {
    const instrucao = 'Você monta perfis para o Atendente, um robô que atende clientes pelo WhatsApp com um menu de números. ' +
      'Responda SÓ com JSON, um perfil no mesmo formato do exemplo. Regras:\n' +
      '- "formato": "atendente-perfil", "versao": 1, "nome" curto e "descricao" de uma frase.\n' +
      '- "ajustes.pagamento": "pix" quando o cliente paga antes pelo Pix, "nenhum" quando não paga pelo robô. Não invente chave Pix: deixe os campos de Pix de fora.\n' +
      '- "ajustes.passos": o que o robô pergunta depois que o cliente escolhe um serviço. Tipos: {"tipo":"nome","completo":true|false}, {"tipo":"nascimento"}, {"tipo":"pergunta","rotulo":"...","pergunta":"..."}, {"tipo":"foto"}. Um serviço pode ter os próprios "passos".\n' +
      '- "itens" é o menu. Tipos: "menu" (com "titulo" e "itens"), "servico" (com "preco" em centavos: R$ 30 = 3000; 0 = a combinar; "sob_consulta": true quando o valor final depende do caso), ' +
      '"texto" (com "resposta": o robô só responde e volta ao menu; para dúvidas, horários, endereço) e "inscricao" (com "lista": nome de uma lista de envio, para a pessoa se inscrever).\n' +
      '- "listas" (opcional): envios programados, com "nome", "modo" ("fila", "sorteio" ou "sorteio_pessoa"), "horario" "HH:MM", "dias" (0 = domingo a 6 = sábado, ex. "0123456"), "por_signo", "modelo" (com {conteudo}) e "conteudos" (alguns textos de exemplo).\n' +
      '- "textos": as mensagens do robô, pelas chaves da lista abaixo. Escreva só as que precisam mudar para este atendimento; as outras ficam com o texto original. Mantenha as palavras entre chaves que cada uma usa.\n' +
      `- Use só o que a pessoa contou; o que faltar, deixe simples e fácil de mudar depois. ${REGRAS_TEXTO}\n` +
      'Chaves das mensagens (chave: para que serve):\n' + textos.map(t => `${t.chave}: ${t.rotulo}${t.ajuda ? ` (${t.ajuda})` : ''}`).join('\n') +
      '\n\nExemplo de perfil:\n' + JSON.stringify(exemplo)
    const p = lerJson(await perguntar(instrucao, `O atendimento:\n${descricao}`, { json: true }))
    p.formato = 'atendente-perfil'
    p.versao = 1
    if (p.ajustes) for (const k of ['pix_tipo', 'pix_chave', 'pix_titular', 'pix_banco']) delete p.ajustes[k]
    return p
  }

  // ---------- ler um comprovante de Pix (imagem ou PDF) ----------
  // Só o Gemini lê imagem. A imagem vai para o Google: por isso só roda se você ligar "ler comprovante com IA".
  // Devolve { comprovante, valor (centavos), data (AAAA-MM-DD), pagador, recebedor } ou lança erro.
  async function lerComprovante (conteudo, mimetype) {
    const chave = chaveGemini()
    if (!chave || servico() === 'groq' || servico() === 'nenhum') throw new Error('Ler comprovante precisa do Gemini ligado.')
    const permitidos = ['image/jpeg', 'image/png', 'image/webp', 'image/heic', 'application/pdf']
    if (!permitidos.includes(mimetype)) throw new Error('Formato de comprovante que a IA não lê.')
    const instrucao = 'Você lê comprovantes de transferência ou pagamento Pix brasileiros. Responda SÓ com JSON: ' +
      '{"comprovante": true|false (é mesmo um comprovante de pagamento?), "valor": número em reais ou null, "data": "AAAA-MM-DD" ou null, ' +
      '"pagador": nome de quem pagou ou null, "recebedor": nome de quem recebeu ou null}. Não invente: o que não estiver legível vai como null.'
    const corpo = {
      system_instruction: { parts: [{ text: instrucao }] },
      contents: [{ role: 'user', parts: [{ inline_data: { mime_type: mimetype, data: Buffer.from(conteudo).toString('base64') } }, { text: 'Leia este comprovante.' }] }],
      generationConfig: { responseMimeType: 'application/json' }
    }
    const fila = [a('ia_modelo_gemini') || MODELOS_GEMINI[0][0], ...MODELOS_GEMINI.map(([m]) => m)].filter((m, i, l) => l.indexOf(m) === i).slice(0, 2)
    let ultimo = null
    for (const modelo of fila) {
      const r = await pedirJson(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(modelo)}:generateContent`, corpo, { 'x-goog-api-key': chave }, 30000)
      if (r.status === 200) {
        const saida = (r.j?.candidates?.[0]?.content?.parts || []).filter(p => !p.thought && typeof p.text === 'string').map(p => p.text).join('')
        const j = lerJson(saida)
        const valor = Number(String(j.valor ?? '').replace(',', '.'))
        return {
          comprovante: j.comprovante !== false,
          valor: Number.isFinite(valor) && valor > 0 ? Math.round(valor * 100) : null,
          data: /^\d{4}-\d{2}-\d{2}$/.test(j.data || '') ? j.data : null,
          pagador: typeof j.pagador === 'string' ? j.pagador.slice(0, 80) : null,
          recebedor: typeof j.recebedor === 'string' ? j.recebedor.slice(0, 80) : null
        }
      }
      ultimo = passageiro(r.status, `o Gemini respondeu ${r.status}`)
    }
    throw ultimo || new Error('O Gemini não respondeu.')
  }

  // Transcreve um áudio recebido (nota de voz do WhatsApp). Usa o Groq (Whisper) se houver chave; senão o Gemini.
  // O áudio SAI do celular para o serviço escolhido: quem chama isso (situacoes.js) só chama com a opção ligada.
  async function transcrever (audio, mimetype = 'audio/ogg') {
    const bytes = Buffer.from(audio)
    if (!bytes.length || bytes.length > 4 * 1024 * 1024) throw new Error('O áudio é grande demais para transcrever.')
    const chaveG = chaveGroq()
    if (chaveG && servico() !== 'gemini' && servico() !== 'nenhum') {
      const form = new FormData()
      form.append('model', 'whisper-large-v3-turbo')
      form.append('language', 'pt')
      form.append('response_format', 'json')
      form.append('file', new Blob([bytes], { type: mimetype }), 'recado.ogg')
      const ctl = new AbortController()
      const t = setTimeout(() => ctl.abort(), 40000)
      try {
        const r = await buscar('https://api.groq.com/openai/v1/audio/transcriptions', { method: 'POST', headers: { authorization: `Bearer ${chaveG}` }, body: form, signal: ctl.signal })
        const j = await r.json().catch(() => ({}))
        if (r.ok && typeof j.text === 'string' && j.text.trim()) return j.text.trim()
        if (!chaveGemini() || servico() === 'groq') throw new Error(`o Groq não transcreveu (${r.status})`)
      } finally { clearTimeout(t) }
    }
    const chave = chaveGemini()
    if (!chave || servico() === 'nenhum') throw new Error('Falta a chave do Gemini ou do Groq para transcrever.')
    const corpo = {
      system_instruction: { parts: [{ text: 'Você transcreve áudios de WhatsApp em português do Brasil. Responda SÓ com o que foi dito, sem comentários. Se não entender nada, responda vazio.' }] },
      contents: [{ role: 'user', parts: [{ inline_data: { mime_type: mimetype.split(';')[0], data: bytes.toString('base64') } }, { text: 'Transcreva.' }] }]
    }
    const modelo = a('ia_modelo_gemini') || MODELOS_GEMINI[0][0]
    const r = await pedirJson(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(modelo)}:generateContent`, corpo, { 'x-goog-api-key': chave }, 40000)
    if (r.status !== 200) throw passageiro(r.status, `o Gemini respondeu ${r.status}`)
    const saida = (r.j?.candidates?.[0]?.content?.parts || []).filter(p => !p.thought && typeof p.text === 'string').map(p => p.text).join('').trim()
    if (!saida) throw new Error('não entendi o áudio')
    return saida
  }

  // Voz do Gemini (TTS): devolve um WAV 24 kHz mono. O texto vai ao Google; quem chama só usa se a pessoa ligou isso.
  async function falar (texto, voz = 'Kore') {
    const chave = chaveGemini()
    if (!chave || servico() === 'groq' || servico() === 'nenhum') throw new Error('A voz do Gemini precisa do Gemini ligado, com a chave, em IA.')
    const corpo = {
      contents: [{ parts: [{ text: String(texto) }] }],
      generationConfig: { responseModalities: ['AUDIO'], speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: String(voz || 'Kore') } } } }
    }
    const r = await pedirJson('https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent', corpo, { 'x-goog-api-key': chave }, 60000)
    if (r.status === 429) throw passageiro(429, 'o Gemini pediu para esperar (limite do plano grátis)')
    if (r.status !== 200) throw passageiro(r.status, `o Gemini não gerou a voz (${r.status}): ${msgDe(r)}`)
    const b64 = (r.j?.candidates?.[0]?.content?.parts || []).find(p => p.inlineData?.data || p.inline_data?.data)
    const dados = b64?.inlineData?.data || b64?.inline_data?.data
    if (!dados) throw new Error('o Gemini respondeu sem áudio')
    const pcm = Buffer.from(dados, 'base64')
    const cab = Buffer.alloc(44)
    cab.write('RIFF', 0); cab.writeUInt32LE(36 + pcm.length, 4); cab.write('WAVEfmt ', 8); cab.writeUInt32LE(16, 16)
    cab.writeUInt16LE(1, 20); cab.writeUInt16LE(1, 22); cab.writeUInt32LE(24000, 24); cab.writeUInt32LE(48000, 28)
    cab.writeUInt16LE(2, 32); cab.writeUInt16LE(16, 34); cab.write('data', 36); cab.writeUInt32LE(pcm.length, 40)
    return Buffer.concat([cab, pcm])
  }

  async function testar () {
    const r = await perguntar('Responda só com a frase pedida, sem mais nada.', 'Diga: A IA está funcionando.')
    return r.trim()
  }

  return { configurada, nome, servico, perguntar, lerComprovante, transcrever, falar, revisar, sugerir, criarPerfil, testar, lerJson }
}

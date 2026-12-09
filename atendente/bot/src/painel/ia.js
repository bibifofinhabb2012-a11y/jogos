// Páginas da IA no painel: escolher o serviço e as chaves, revisar um texto, sugerir textos para os envios
// e montar um perfil a partir de uma descrição. Tudo sem JavaScript: o que a IA escreve volta numa página
// para ouvir, mudar e aprovar.
import { html, cru, campo, caixaMarcar } from './html.js'
import { MODELOS_GEMINI, MODELOS_GROQ, SERVICOS, MODOS_REVISAO } from '../ia.js'
import { SIGNOS } from '../util.js'
import { TEXTOS } from '../textos.js'
import { modelo, lerPerfil } from '../perfil.js'

// só caminhos do próprio painel (nada de "//outro.site")
const caminhoSeguro = (u) => (typeof u === 'string' && /^\/(?!\/)[\w\-/.%]*$/.test(u) ? u : '/')

/**
 * Pedaço que entra dentro de um formulário que tem um campo de texto: escolher o que fazer e o botão que manda
 * o formulário para a IA (formaction). A página seguinte mostra o texto novo e salva no mesmo lugar do original.
 */
export function revisarComIA (ia, { campo: nomeCampo, destino, volta }) {
  if (!ia?.configurada()) return ''
  const id = `ia_modo_${nomeCampo}`
  const acao = `/ia/revisar?campo=${encodeURIComponent(nomeCampo)}&destino=${encodeURIComponent(destino)}&volta=${encodeURIComponent(volta || destino)}`
  return html`<fieldset><legend>Revisar com a IA</legend>
    <label for="${id}">O que fazer com o texto</label>
    <select id="${id}" name="ia_modo">${MODOS_REVISAO.map(([v, r]) => html`<option value="${v}">${r}</option>`)}</select>
    <button type="submit" class="secundario" formaction="${acao}">Revisar o texto com a IA</button>
    <p class="ajuda">Você ouve o texto novo antes, e só salva se quiser.</p>
  </fieldset>`
}

const finalChave = (k) => (k ? `guardada, termina em ${k.slice(-4)}` : 'nenhuma guardada')

export function montarIA ({ app, banco, ia, mostrar, voltar, log }) {
  // ---------- ajustes da IA ----------
  app.get('/ia', (req, res) => {
    const s = ia.servico()
    const kg = banco.ajuste('ia_chave_gemini')
    const kq = banco.ajuste('ia_chave_groq')
    mostrar(req, res, 'IA', html`
      <p>A IA ajuda a escrever: revisa os textos das mensagens e dos envios, sugere textos para as listas (como a carta do dia e a previsão por signo) e monta um perfil a partir de uma descrição do seu atendimento. Ela nunca manda nada aos clientes: tudo volta para você ouvir, mudar e aprovar.</p>
      <p>Para a IA vai só o texto que você está escrevendo. Dados de clientes não vão. A chave fica só neste celular e não vai no perfil exportado.</p>
      <p>IA agora: <strong>${ia.configurada() ? ia.nome() : 'desligada'}</strong>.</p>
      <form method="post" action="/ia">
        <fieldset><legend>Serviço</legend>
          ${SERVICOS.map(([v, r]) => html`<div class="marcar"><input type="radio" id="servico_${v}" name="ia_servico" value="${v}"${cru(v === s ? ' checked' : '')}>
            <label for="servico_${v}" style="margin:0">${r}</label></div>`)}
        </fieldset>
        ${campo({ nome: 'ia_chave_gemini', rotulo: 'Chave do Gemini', tipo: 'password', ajuda: `${finalChave(kg)}. Deixe em branco para manter. Pegue de graça no Google AI Studio (aistudio.google.com), em Get API key.`, extra: 'autocomplete="off"' })}
        ${caixaMarcar({ nome: 'apagar_gemini', rotulo: 'Apagar a chave do Gemini guardada', marcado: false })}
        <label for="ia_modelo_gemini">Modelo do Gemini</label>
        <select id="ia_modelo_gemini" name="ia_modelo_gemini">${MODELOS_GEMINI.map(([v, r]) => html`<option value="${v}"${cru(v === (banco.ajuste('ia_modelo_gemini') || MODELOS_GEMINI[0][0]) ? ' selected' : '')}>${r}</option>`)}</select>
        ${campo({ nome: 'ia_chave_groq', rotulo: 'Chave do Groq', tipo: 'password', ajuda: `${finalChave(kq)}. Deixe em branco para manter. Pegue de graça em console.groq.com, em API Keys.`, extra: 'autocomplete="off"' })}
        ${caixaMarcar({ nome: 'apagar_groq', rotulo: 'Apagar a chave do Groq guardada', marcado: false })}
        <label for="ia_modelo_groq">Modelo do Groq</label>
        <select id="ia_modelo_groq" name="ia_modelo_groq">${MODELOS_GROQ.map(([v, r]) => html`<option value="${v}"${cru(v === (banco.ajuste('ia_modelo_groq') || MODELOS_GROQ[0][0]) ? ' selected' : '')}>${r}</option>`)}</select>
        <button type="submit">Salvar</button>
      </form>
      <p>Se você usa o Lançador Acessível ligado ao Atendente, ele pode mandar para cá a mesma IA dele: no Lançador, Configurações, Apps que complementam o Lançador, Atendente.</p>
      ${ia.configurada() ? html`<form method="post" action="/ia/testar"><button type="submit" class="secundario">Testar a IA</button></form>` : ''}`, '/ia')
  })

  app.post('/ia', (req, res) => {
    const b = req.body
    if (SERVICOS.some(([v]) => v === b.ia_servico)) banco.salvarAjuste('ia_servico', b.ia_servico)
    for (const [k, apagar] of [['ia_chave_gemini', 'apagar_gemini'], ['ia_chave_groq', 'apagar_groq']]) {
      const v = String(b[k] || '').trim()
      if (b[apagar] === 'on') banco.salvarAjuste(k, '')
      else if (v) banco.salvarAjuste(k, v.slice(0, 300))
    }
    if (MODELOS_GEMINI.some(([v]) => v === b.ia_modelo_gemini)) banco.salvarAjuste('ia_modelo_gemini', b.ia_modelo_gemini)
    if (MODELOS_GROQ.some(([v]) => v === b.ia_modelo_groq)) banco.salvarAjuste('ia_modelo_groq', b.ia_modelo_groq)
    const falta = ia.servico() !== 'nenhum' && !ia.configurada()
    voltar(res, '/ia', falta ? 'Salvo, mas falta a chave do serviço escolhido.' : `Salvo. IA: ${ia.configurada() ? ia.nome() : 'desligada'}.`, falta ? 'erro' : 'ok')
  })

  app.post('/ia/testar', async (req, res) => {
    try {
      const r = await ia.testar()
      voltar(res, '/ia', `Funcionou. A IA respondeu: ${r}`)
    } catch (e) {
      voltar(res, '/ia', `Não funcionou: ${e.message}`, 'erro')
    }
  })

  // ---------- revisar um texto (qualquer formulário, pelo botão de revisarComIA) ----------
  app.post('/ia/revisar', async (req, res) => {
    const nomeCampo = String(req.query.campo || '')
    const destino = caminhoSeguro(String(req.query.destino || ''))
    const volta = caminhoSeguro(String(req.query.volta || destino))
    const original = String(req.body[nomeCampo] ?? '').replace(/\r\n/g, '\n')
    if (!nomeCampo || !original.trim()) return voltar(res, volta, 'Escreva o texto antes de pedir a revisão.', 'erro')
    let r
    try {
      r = await ia.revisar(original, String(req.body.ia_modo || 'corrigir'))
    } catch (e) {
      return voltar(res, volta, `A IA não revisou: ${e.message}`, 'erro')
    }
    const outros = Object.entries(req.body).filter(([k, v]) => k !== nomeCampo && !k.startsWith('ia_') && typeof v === 'string')
    const igual = r.texto.trim() === original.trim()
    mostrar(req, res, 'Texto revisado pela IA', html`
      <p>${igual ? 'A IA não mudou nada no texto.' : 'Ouça o texto novo. Pode mudar antes de salvar.'}</p>
      ${r.faltam.length ? html`<p class="aviso erro" role="alert">Atenção: a IA tirou ${r.faltam.join(', ')}. ${r.faltam.length === 1 ? 'Essa palavra entre chaves é trocada' : 'Essas palavras entre chaves são trocadas'} pelo valor certo na hora do envio. Ponha de volta antes de salvar, ou fique com o seu texto.</p>` : ''}
      <form method="post" action="${destino}">
        ${outros.map(([k, v]) => html`<input type="hidden" name="${k}" value="${v}">`)}
        <label for="revisado">Texto novo</label>
        <textarea id="revisado" name="${nomeCampo}">${r.texto}</textarea>
        <button type="submit">Salvar o texto novo</button>
      </form>
      <h2>O seu texto</h2>
      <pre class="previa">${original}</pre>
      <p><a href="${volta}">Voltar sem mudar nada</a></p>`)
  })

  // ---------- sugerir textos para uma lista ----------
  app.post('/envios/:id/ia', async (req, res) => {
    const l = banco.lista(Number(req.params.id))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    const porSigno = !!l.por_signo && req.body.cada_signo === 'on'
    const existentes = banco.conteudos(l.id)
    let textos
    try {
      textos = await ia.sugerir(l, {
        pedido: String(req.body.pedido || '').slice(0, 2000),
        quantidade: Number(req.body.quantidade) || 5,
        porSigno,
        exemplos: existentes.slice(-12).map(c => (c.signo ? `${c.signo}: ` : '') + c.texto)
      })
    } catch (e) {
      return voltar(res, `/envios/${l.id}#ia`, `A IA não sugeriu: ${e.message}`, 'erro')
    }
    mostrar(req, res, `Sugestões da IA para ${l.nome}`, html`
      <p>${textos.length === 1 ? '1 texto' : `${textos.length} textos`}. Ouça cada um, mude o que quiser e desmarque os que não quer. Só entram na lista os marcados.</p>
      <form method="post" action="/envios/${l.id}/ia/adicionar">
        <input type="hidden" name="quantos" value="${textos.length}">
        ${textos.map((t, i) => html`<fieldset><legend>${t.signo ? t.signo : `Texto ${i + 1}`}</legend>
          ${caixaMarcar({ nome: `usar_${i}`, rotulo: `Usar ${t.signo ? `o texto de ${t.signo}` : `o texto ${i + 1}`}`, marcado: true })}
          ${l.por_signo ? html`<label for="signo_${i}">Signo</label><select id="signo_${i}" name="signo_${i}">${SIGNOS.map(n => html`<option${cru(n === t.signo ? ' selected' : '')}>${n}</option>`)}</select>` : ''}
          <label for="texto_${i}">Texto ${i + 1}</label>
          <textarea id="texto_${i}" name="texto_${i}" style="min-height:8em">${t.texto}</textarea>
        </fieldset>`)}
        <button type="submit">Adicionar os marcados à lista</button>
      </form>
      <p><a href="/envios/${l.id}">Voltar sem adicionar</a></p>`, '/envios')
  })

  app.post('/envios/:id/ia/adicionar', (req, res) => {
    const l = banco.lista(Number(req.params.id))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    const n = Math.min(40, Number(req.body.quantos) || 0)
    let k = 0
    for (let i = 0; i < n; i++) {
      if (req.body[`usar_${i}`] !== 'on') continue
      const t = String(req.body[`texto_${i}`] || '').replace(/\r\n/g, '\n').trim()
      if (!t) continue
      const signo = l.por_signo && SIGNOS.includes(req.body[`signo_${i}`]) ? req.body[`signo_${i}`] : null
      banco.criarConteudo(l.id, t, signo)
      k++
    }
    voltar(res, `/envios/${l.id}`, k ? (k === 1 ? '1 texto adicionado.' : `${k} textos adicionados.`) : 'Nenhum texto marcado. Nada mudou.', k ? 'ok' : 'erro')
  })

  // ---------- perfil a partir de uma descrição ----------
  app.post('/perfil/ia', async (req, res) => {
    const descricao = String(req.body.descricao || '').trim().slice(0, 4000)
    if (!descricao) return voltar(res, '/perfil#ia', 'Descreva o seu atendimento.', 'erro')
    let p
    try {
      p = await ia.criarPerfil(descricao, { exemplo: modelo('agendamento'), textos: TEXTOS })
      p = lerPerfil(JSON.stringify(p)) // confere como um arquivo importado
    } catch (e) {
      log?.warn?.({ err: e.message }, 'perfil pela IA falhou')
      return voltar(res, '/perfil#ia', `A IA não montou o perfil: ${e.message}`, 'erro')
    }
    app.locals.confirmarPerfil(req, res, p, JSON.stringify(p))
  })
}

/** Formulário de pedir textos à IA, para a página da lista. */
export function formSugerir (ia, l) {
  if (!ia?.configurada()) return html`<h2 id="ia">Textos com a IA</h2><p>Para a IA sugerir textos, ligue a IA em <a href="/ia">IA</a>.</p>`
  return html`<h2 id="ia">Textos com a IA</h2>
    <form method="post" action="/envios/${l.id}/ia">
      <label for="pedido">O que você quer</label>
      <p class="ajuda" id="pedido-ajuda">Por exemplo: cartas do Tarô de Marselha, tom acolhedor, curtas. Ou: previsão da semana com foco em amor e trabalho. A IA também olha os textos que já existem, para seguir o estilo.</p>
      <textarea id="pedido" name="pedido" aria-describedby="pedido-ajuda" style="min-height:5em"></textarea>
      ${l.por_signo ? caixaMarcar({ nome: 'cada_signo', rotulo: 'Um texto para cada signo', marcado: true }) : ''}
      ${campo({ nome: 'quantidade', rotulo: l.por_signo ? 'Quantos textos, se não for um para cada signo' : 'Quantos textos', tipo: 'number', valor: '5', extra: 'min="1" max="30"' })}
      <button type="submit">Pedir textos à IA</button>
      <p class="ajuda">Pode levar até um minuto. Os textos voltam para você ouvir e aprovar antes de entrar na lista.</p>
    </form>`
}

/** Formulário de montar um perfil pela IA, para a página Perfil. */
export function formPerfilIA (ia) {
  if (!ia?.configurada()) return html`<h2 id="ia">Montar um perfil com a IA</h2><p>Para a IA montar um perfil a partir de uma descrição, ligue a IA em <a href="/ia">IA</a>.</p>`
  return html`<h2 id="ia">Montar um perfil com a IA</h2>
    <form method="post" action="/perfil/ia">
      <label for="descricao">Conte como é o seu atendimento</label>
      <p class="ajuda" id="descricao-ajuda">Por exemplo: sou cigana, atendo baralho cigano. Pergunta simples R$ 30, jogo completo R$ 80. Cobro antes pelo Pix. Preciso do nome completo e da data de nascimento. Quero mandar uma carta do dia às 8h.</p>
      <textarea id="descricao" name="descricao" aria-describedby="descricao-ajuda" style="min-height:8em"></textarea>
      <button type="submit">Montar o perfil com a IA</button>
      <p class="ajuda">Pode levar até dois minutos. Você ouve o resumo antes de trocar, e o Pix continua o seu.</p>
    </form>`
}


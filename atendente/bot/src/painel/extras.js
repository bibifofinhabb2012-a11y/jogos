// Páginas do painel para perfis (trocar, exportar, importar) e envios programados, e os campos do roteiro.
import { revisarComIA, formSugerir, formPerfilIA } from './ia.js'
import { html, cru, campo, caixaMarcar } from './html.js'
import { SIGNOS, dataHoraCurta, telefoneDoJid, preencher } from '../util.js'
import { diasDe, quandoTexto } from '../envios.js'
import { exportarPerfil, aplicarPerfil, lerPerfil, modelos, modelo } from '../perfil.js'

// ---------- roteiro ----------

export function lerRoteiro (texto) {
  try {
    const l = typeof texto === 'string' ? JSON.parse(texto) : texto
    return Array.isArray(l) ? l : []
  } catch { return [] }
}

export function resumoRoteiro (passos) {
  if (!passos.length) return 'não pergunta nada, o pedido vai direto'
  return passos.map(p => ({
    nome: p.completo === false ? 'nome' : 'nome completo',
    nascimento: 'data de nascimento',
    foto: 'foto'
  }[p.tipo] || (p.rotulo || 'pergunta').toLowerCase())).join(', ')
}

// Campos do formulário. prefixo separa o roteiro padrão (Ajustes) do de um serviço.
export function camposRoteiro (passos, prefixo) {
  const tem = (t) => passos.find(p => p.tipo === t)
  const nome = tem('nome')
  const perguntas = passos.filter(p => p.tipo === 'pergunta').map(p => `${p.rotulo}: ${p.pergunta}`).join('\n')
  const id = (k) => `${prefixo}_${k}`
  return html`
    ${caixaMarcar({ nome: id('nome'), rotulo: 'Pedir o nome', marcado: !!nome })}
    ${caixaMarcar({ nome: id('nome_completo'), rotulo: 'Exigir nome completo, com sobrenome', marcado: !nome || nome.completo !== false })}
    ${caixaMarcar({ nome: id('nascimento'), rotulo: 'Pedir a data de nascimento', marcado: !!tem('nascimento') })}
    <label for="${id('perguntas')}">Outras perguntas</label>
    <p class="ajuda" id="${id('perguntas')}-ajuda">Uma por linha: o nome curto, dois-pontos e a pergunta. Exemplo: Endereço: Qual o endereço de entrega? Saem nesta ordem, depois do nome e do nascimento.</p>
    <textarea id="${id('perguntas')}" name="${id('perguntas')}" aria-describedby="${id('perguntas')}-ajuda" style="min-height:6em">${perguntas}</textarea>
    ${caixaMarcar({ nome: id('foto'), rotulo: 'Pedir uma foto, no fim', marcado: !!tem('foto') })}`
}

export function lerRoteiroDoForm (b, prefixo) {
  const sim = (k) => b[`${prefixo}_${k}`] === 'on'
  const passos = []
  if (sim('nome')) passos.push({ tipo: 'nome', completo: sim('nome_completo') })
  if (sim('nascimento')) passos.push({ tipo: 'nascimento' })
  const linhas = String(b[`${prefixo}_perguntas`] || '').split(/\r?\n/).map(l => l.trim()).filter(Boolean)
  for (const l of linhas) {
    const i = l.indexOf(':')
    if (i < 1 || !l.slice(i + 1).trim()) return { erro: `Na pergunta "${l}", falta o nome curto e os dois-pontos. Exemplo: Endereço: Qual o endereço?` }
    passos.push({ tipo: 'pergunta', rotulo: l.slice(0, i).trim(), pergunta: l.slice(i + 1).trim() })
  }
  if (passos.length > 20) return { erro: 'Perguntas demais: no máximo 20.' }
  if (sim('foto')) passos.push({ tipo: 'foto' })
  return { passos }
}

// ---------- perfil ----------

function resumoPerfil (p) {
  let itens = 0
  const contar = (l) => { for (const it of l || []) { itens++; contar(it.itens) } }
  contar(p.itens)
  const listas = (p.listas || []).length
  return `${itens} ${itens === 1 ? 'item' : 'itens'} no menu, ${listas} ${listas === 1 ? 'lista' : 'listas'} de envio`
}

const AVISO_TROCA = 'Mensagens, menu e serviços, listas de envio e ajustes do atendimento serão trocados pelos do perfil. Pedidos, clientes, Pix, usuários e a conexão do WhatsApp continuam. Quem estava inscrito numa lista com o mesmo nome continua inscrito. Se quiser guardar o atendimento de agora, exporte antes.'

export function montarPerfil ({ app, banco, mostrar, voltar, ia }) {
  app.get('/perfil', (req, res) => {
    mostrar(req, res, 'Perfil do atendimento', html`
      <p>Perfil atual: <strong>${banco.ajuste('perfil_nome') || 'nenhum'}</strong>.</p>
      <p>Um perfil guarda tudo o que faz este atendimento ser o que é: mensagens, menu, serviços e preços, roteiro de perguntas, listas de envio e ajustes. Dá para exportar para um arquivo, guardar, mandar para outro celular e importar de novo. Ele não leva clientes, pedidos nem fotos.</p>
      <h2>Exportar o atendimento de agora</h2>
      <form method="get" action="/perfil/exportar">
        ${campo({ nome: 'nome', rotulo: 'Nome do perfil', valor: banco.ajuste('perfil_nome') || '' })}
        ${caixaMarcar({ nome: 'pix', rotulo: 'Levar também os dados do Pix', marcado: false, ajuda: 'Deixe desmarcado se for mandar o arquivo para outra pessoa.' })}
        <button type="submit">Exportar arquivo do perfil</button>
      </form>
      <h2>Importar um perfil de um arquivo</h2>
      <form method="post" action="/perfil/importar">
        <label for="arquivo">Arquivo do perfil</label>
        <input type="file" id="arquivo" accept=".json,application/json,text/plain">
        <label for="conteudo">Ou cole aqui o conteúdo do arquivo</label>
        <textarea id="conteudo" name="conteudo" style="min-height:6em"></textarea>
        <button type="submit">Ver o perfil antes de trocar</button>
      </form>
      <script>
        document.getElementById('arquivo').addEventListener('change', function () {
          var f = this.files && this.files[0]; if (!f) return
          var r = new FileReader()
          r.onload = function () { document.getElementById('conteudo').value = r.result; document.getElementById('conteudo').form.submit() }
          r.readAsText(f)
        })
      </script>
      ${formPerfilIA(ia)}
      <h2>Modelos prontos</h2>
      <ul class="lista">
        ${modelos().map(m => html`<li><strong>${m.nome}</strong><br>${m.descricao}
          <form method="post" action="/perfil/modelo"><input type="hidden" name="id" value="${m.id}">
          <button type="submit" class="secundario">Ver o modelo ${m.nome}</button></form></li>`)}
      </ul>`, '/perfil')
  })

  app.get('/perfil/exportar', (req, res) => {
    const nome = String(req.query.nome || '').trim()
    const p = exportarPerfil(banco, { incluirPix: req.query.pix === 'on', nome: nome || undefined })
    const arquivo = 'perfil-' + (p.nome.normalize('NFD').replace(/[^\w\s-]/g, '').trim().replace(/\s+/g, '-').toLowerCase().slice(0, 40) || 'atendimento') + '.json'
    res.setHeader('Content-Type', 'application/json; charset=utf-8')
    res.setHeader('Content-Disposition', `attachment; filename="${arquivo}"`)
    res.send(JSON.stringify(p, null, 2))
  })

  function confirmar (req, res, p, conteudo) {
    mostrar(req, res, `Trocar pelo perfil ${p.nome}?`, html`
      ${p.descricao ? html`<p>${p.descricao}</p>` : ''}
      <p>${resumoPerfil(p)}.</p>
      <p>${AVISO_TROCA}</p>
      <form method="post" action="/perfil/importar">
        <textarea name="conteudo" hidden aria-hidden="true">${conteudo}</textarea>
        <input type="hidden" name="confirmar" value="1">
        <button type="submit">Sim, usar o perfil ${p.nome}</button>
      </form>
      <p><a href="/perfil">Não, voltar</a></p>`, '/perfil')
  }

  app.locals.confirmarPerfil = confirmar // a IA (painel/ia.js) mostra o perfil que montou pela mesma página

  app.post('/perfil/modelo', (req, res) => {
    const p = modelo(String(req.body.id || ''))
    if (!p) return voltar(res, '/perfil', 'Modelo não encontrado.', 'erro')
    confirmar(req, res, p, JSON.stringify(p))
  })

  app.post('/perfil/importar', (req, res) => {
    const conteudo = String(req.body.conteudo || '')
    if (!conteudo.trim()) return voltar(res, '/perfil', 'Escolha o arquivo ou cole o conteúdo do perfil.', 'erro')
    let p
    try { p = lerPerfil(conteudo) } catch (e) { return voltar(res, '/perfil', e.message, 'erro') }
    if (req.body.confirmar !== '1') return confirmar(req, res, p, conteudo)
    try {
      aplicarPerfil(banco, p)
    } catch (e) {
      req.log?.error?.({ err: e }, 'falha ao aplicar perfil')
      return voltar(res, '/perfil', `Não consegui trocar: ${e.message}. Nada mudou.`, 'erro')
    }
    const semPix = banco.ajuste('pagamento') !== 'nenhum' && banco.ajuste('pix_chave').startsWith('PREENCHER')
    voltar(res, '/perfil', `Pronto. Agora o atendimento é ${p.nome}.${semPix ? ' Falta preencher o Pix.' : ''}`)
  })
}

// ---------- envios ----------

const MODOS = [
  ['fila', 'Fila: os textos saem na ordem, cada um uma vez', 'Bom para previsões e mensagens que você escreve antes. Quando a fila acaba, você é avisado.'],
  ['sorteio', 'Sorteio: um texto sorteado por dia, o mesmo para todos', 'Bom para a carta do dia. Os textos se repetem, evitando os que saíram há pouco.'],
  ['sorteio_pessoa', 'Sorteio por pessoa: cada um recebe um texto diferente', '']
]
const NOMES_DIAS = ['Domingo', 'Segunda', 'Terça', 'Quarta', 'Quinta', 'Sexta', 'Sábado']

export function montarEnvios ({ app, banco, envios, mostrar, voltar, log, ia }) {
  const idDe = (req) => Number(req.params.id)
  const resumo = (l) => {
    const n = banco.contarInscritos(l.id)
    const textos = banco.conteudos(l.id)
    const livres = textos.filter(c => !c.usado_em).length
    return `${l.ativa ? quandoTexto(l) : 'desligada'}. ${n} ${n === 1 ? 'inscrito' : 'inscritos'}. ` +
      (l.modo === 'fila' ? `${livres} ${livres === 1 ? 'texto' : 'textos'} na fila.` : `${textos.length} ${textos.length === 1 ? 'texto' : 'textos'} para sortear.`) +
      (l.por_signo ? ' Por signo.' : '')
  }

  app.get('/envios', (req, res) => {
    const listas = banco.listas()
    mostrar(req, res, 'Envios programados', html`
      <p>Mensagens que saem sozinhas, no horário marcado, para quem se inscreveu pelo menu: carta do dia, previsão da semana por signo, mensagem do dia. Só recebe quem pediu, e quem responde ${banco.ajuste('palavra_sair').toUpperCase()} para de receber. Para alguém se inscrever, o menu precisa de uma opção do tipo inscrição, em <a href="/servicos">Serviços</a>.</p>
      <p class="ajuda">Mandar a mesma mensagem para muita gente pode fazer o WhatsApp bloquear o número. O assistente espera alguns segundos entre uma pessoa e outra, mas evite listas muito grandes num número novo.</p>
      ${listas.length ? '' : html`<p>Nenhuma lista ainda.</p>`}
      <ul class="lista">
        ${listas.map(l => html`<li><a href="/envios/${l.id}"><strong>${l.nome}</strong></a><br>${resumo(l)}</li>`)}
      </ul>
      <h2>Nova lista</h2>
      <form method="post" action="/envios/nova">
        ${campo({ nome: 'nome', rotulo: 'Nome da lista', ajuda: 'Do jeito que aparece nas mensagens, por exemplo: a carta do dia.', obrigatorio: true })}
        <button type="submit">Criar lista</button>
      </form>`, '/envios')
  })

  app.post('/envios/nova', (req, res) => {
    const nome = String(req.body.nome || '').trim()
    if (!nome) return voltar(res, '/envios', 'Escreva o nome da lista.', 'erro')
    const id = banco.criarLista(nome)
    banco.salvarLista(id, { nome, por_signo: 0, modo: 'fila', horario: '08:00', dias: '0123456', modelo: '{conteudo}\n\nPara parar de receber, responda {sair}.', ativa: 0 })
    voltar(res, `/envios/${id}`, `Lista ${nome} criada, desligada. Escreva os textos, escolha o horário e ligue.`)
  })

  app.get('/envios/:id', (req, res) => {
    const l = banco.lista(idDe(req))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    const dias = diasDe(l)
    const textos = banco.conteudos(l.id)
    const inscritos = banco.inscritos(l.id)
    const temOpcao = banco.todosItens().some(it => it.tipo === 'inscricao' && it.lista_id === l.id)
    mostrar(req, res, l.nome, html`
      <p>${resumo(l)}</p>
      ${temOpcao ? '' : html`<p class="aviso erro">Nenhuma opção do menu inscreve nesta lista ainda. Crie uma do tipo inscrição em <a href="/servicos">Serviços</a>.</p>`}
      <h2>Enviar</h2>
      <form method="post" action="/envios/${l.id}/enviar">
        <button name="teste" value="1" class="secundario">Mandar um teste só para mim</button>
        <button name="teste" value="0" class="secundario">Enviar agora para todos os inscritos</button>
      </form>
      <h2>Ajustes da lista</h2>
      <form method="post" action="/envios/${l.id}">
        ${campo({ nome: 'nome', rotulo: 'Nome da lista', valor: l.nome, obrigatorio: true })}
        ${caixaMarcar({ nome: 'ativa', rotulo: 'Ligada: envia sozinha no horário', marcado: l.ativa })}
        <label for="horario">Horário</label>
        <input type="time" id="horario" name="horario" value="${l.horario}" required>
        <fieldset><legend>Dias da semana</legend>
          ${NOMES_DIAS.map((d, i) => html`<div class="marcar"><input type="checkbox" id="dia${i}" name="dia${i}"${cru(dias.includes(i) ? ' checked' : '')}><label for="dia${i}" style="margin:0">${d}</label></div>`)}
        </fieldset>
        <fieldset><legend>De onde vêm os textos</legend>
          ${MODOS.map(([v, r, a]) => html`<div class="marcar"><input type="radio" id="modo-${v}" name="modo" value="${v}"${cru(l.modo === v ? ' checked' : '')}><label for="modo-${v}" style="margin:0">${r}</label></div>${a ? html`<p class="ajuda">${a}</p>` : ''}`)}
        </fieldset>
        ${caixaMarcar({ nome: 'por_signo', rotulo: 'Por signo: cada pessoa recebe o texto do seu signo', marcado: l.por_signo, ajuda: 'Ao se inscrever, o cliente diz o signo ou a data de nascimento. Cada texto fica marcado com um signo.' })}
        <label for="modelo">Como a mensagem sai</label>
        <p class="ajuda" id="modelo-ajuda">{conteudo} é o texto do dia. Também valem {data} (hoje, por extenso), {signo}, {nome} (primeiro nome no WhatsApp), {lista} e {sair}.</p>
        <textarea id="modelo" name="modelo" aria-describedby="modelo-ajuda" style="min-height:6em">${l.modelo}</textarea>
        <button type="submit">Salvar</button>
      </form>

      <h2>Textos (${textos.length})</h2>
      <form method="post" action="/envios/${l.id}/textos">
        ${l.por_signo ? html`<label for="signo">Signo</label><select id="signo" name="signo">${SIGNOS.map(n => html`<option>${n}</option>`)}</select>` : ''}
        <label for="texto">Novo texto</label>
        <p class="ajuda" id="texto-ajuda">Para colocar vários de uma vez, separe com uma linha só com três traços: ---</p>
        <textarea id="texto" name="texto" aria-describedby="texto-ajuda" style="min-height:8em"></textarea>
        <button type="submit">Adicionar</button>
        ${revisarComIA(ia, { campo: 'texto', destino: `/envios/${l.id}/textos`, volta: `/envios/${l.id}` })}
      </form>
      ${formSugerir(ia, l)}
      ${l.modo === 'fila' && textos.some(c => c.usado_em) ? html`<form method="post" action="/envios/${l.id}/reusar"><button type="submit" class="secundario">Pôr de novo na fila os textos já enviados</button></form>` : ''}
      <ul class="lista">
        ${textos.map((c, i) => html`<li><a href="/envios/${l.id}/texto/${c.id}"><strong>${c.signo ? `${c.signo}: ` : ''}Texto ${i + 1}</strong></a>${c.usado_em ? html`, enviado em ${dataHoraCurta(c.usado_em)}` : ''}
          <pre class="previa">${c.texto.slice(0, 160)}${c.texto.length > 160 ? '…' : ''}</pre></li>`)}
      </ul>

      <h2>Inscritos (${inscritos.length})</h2>
      ${inscritos.length ? '' : html`<p>Ninguém ainda.</p>`}
      <ul class="lista">
        ${inscritos.map(i => html`<li>${i.nome_whatsapp || 'Sem nome'}, ${telefoneDoJid(i.jid) || i.jid}${i.signo ? html`, ${i.signo}` : ''}. Desde ${dataHoraCurta(i.criado_em)}.
          <form method="post" action="/envios/${l.id}/remover"><input type="hidden" name="jid" value="${i.jid}">
          <button type="submit" class="secundario">Tirar da lista</button></form></li>`)}
      </ul>

      <h2>Excluir</h2>
      <form method="get" action="/envios/${l.id}/excluir"><button type="submit" class="secundario">Excluir a lista ${l.nome}</button></form>
      <p><a href="/envios">Voltar aos envios</a></p>`, '/envios')
  })

  app.post('/envios/:id', (req, res) => {
    const l = banco.lista(idDe(req))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    const b = req.body
    const nome = String(b.nome || '').trim()
    const horario = String(b.horario || '').trim().replace(/^(\d):/, '0$1:')
    const dias = NOMES_DIAS.map((_, i) => (b[`dia${i}`] === 'on' ? String(i) : '')).join('')
    if (!nome) return voltar(res, `/envios/${l.id}`, 'O nome não pode ficar vazio.', 'erro')
    if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(horario)) return voltar(res, `/envios/${l.id}`, 'Horário inválido. Escreva assim: 08:00.', 'erro')
    if (!dias) return voltar(res, `/envios/${l.id}`, 'Marque pelo menos um dia da semana.', 'erro')
    const modelo = String(b.modelo || '').replace(/\r\n/g, '\n').trim() || '{conteudo}'
    if (!modelo.includes('{conteudo}')) return voltar(res, `/envios/${l.id}`, 'O modelo precisa ter {conteudo}, senão o texto do dia não aparece.', 'erro')
    const modo = MODOS.some(([v]) => v === b.modo) ? b.modo : 'fila'
    const nova = { nome, ativa: b.ativa === 'on', horario, dias, modo, por_signo: b.por_signo === 'on', modelo }
    banco.salvarLista(l.id, nova)
    // mudou o horário para mais tarde hoje? deixa enviar hoje de novo
    if (horario !== l.horario) banco.marcarListaEnviada(l.id, null)
    voltar(res, `/envios/${l.id}`, `Salvo. ${nome}: ${nova.ativa ? quandoTexto(nova) : 'desligada'}.`)
  })

  app.post('/envios/:id/enviar', async (req, res) => {
    const l = banco.lista(idDe(req))
    if (!l || !envios) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    if (req.body.teste === '1') {
      try {
        const r = await envios.enviarLista(l.id, { teste: true })
        return voltar(res, `/envios/${l.id}`, r.texto, r.ok ? 'ok' : 'erro')
      } catch (e) {
        return voltar(res, `/envios/${l.id}`, 'Não consegui enviar. Confira se o WhatsApp está conectado.', 'erro')
      }
    }
    const n = banco.contarInscritos(l.id)
    if (!n) return voltar(res, `/envios/${l.id}`, 'Ninguém inscrito ainda.', 'erro')
    // pode demorar (alguns segundos entre uma pessoa e outra): segue em segundo plano e avisa no fim
    envios.enviarLista(l.id).then(r => envios.avisar?.(r.texto)).catch(e => log.error({ err: e }, 'falha ao enviar lista'))
    voltar(res, `/envios/${l.id}`, `Enviando para ${n} ${n === 1 ? 'pessoa' : 'pessoas'}. Leva uns segundos por pessoa. Você recebe um resumo no WhatsApp quando acabar.`)
  })

  app.post('/envios/:id/textos', (req, res) => {
    const l = banco.lista(idDe(req))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    const partes = String(req.body.texto || '').replace(/\r\n/g, '\n').split(/\n\s*---+\s*\n/).map(t => t.trim()).filter(Boolean)
    if (!partes.length) return voltar(res, `/envios/${l.id}`, 'Escreva o texto.', 'erro')
    const signo = l.por_signo && SIGNOS.includes(req.body.signo) ? req.body.signo : null
    for (const t of partes) banco.criarConteudo(l.id, t, signo)
    voltar(res, `/envios/${l.id}`, partes.length === 1 ? 'Texto adicionado.' : `${partes.length} textos adicionados.`)
  })

  app.post('/envios/:id/reusar', (req, res) => {
    banco.reusarConteudos(idDe(req))
    voltar(res, `/envios/${idDe(req)}`, 'Todos os textos voltaram para a fila.')
  })

  app.post('/envios/:id/remover', (req, res) => {
    banco.desinscrever(idDe(req), String(req.body.jid || ''))
    voltar(res, `/envios/${idDe(req)}`, 'Tirado da lista.')
  })

  app.get('/envios/:id/texto/:tid', (req, res) => {
    const l = banco.lista(idDe(req))
    const c = banco.conteudo(Number(req.params.tid))
    if (!l || !c || c.lista_id !== l.id) return voltar(res, '/envios', 'Texto não encontrado.', 'erro')
    const exemplo = preencher(l.modelo, { conteudo: c.texto, lista: l.nome, signo: c.signo || '', data: 'hoje', nome: 'Ana', sair: banco.ajuste('palavra_sair').toUpperCase() })
    mostrar(req, res, `Texto de ${l.nome}`, html`
      <form method="post" action="/envios/${l.id}/texto/${c.id}">
        ${l.por_signo ? html`<label for="signo">Signo</label><select id="signo" name="signo">${SIGNOS.map(n => html`<option${cru(n === c.signo ? ' selected' : '')}>${n}</option>`)}</select>` : ''}
        <label for="texto">Texto</label>
        <textarea id="texto" name="texto">${c.texto}</textarea>
        <button type="submit">Salvar</button>
        <button type="submit" name="excluir" value="1" class="secundario">Excluir este texto</button>
        ${revisarComIA(ia, { campo: 'texto', destino: `/envios/${l.id}/texto/${c.id}` })}
      </form>
      <h2>Como sai</h2>
      <pre class="previa">${exemplo}</pre>
      <p><a href="/envios/${l.id}">Voltar à lista</a></p>`, '/envios')
  })

  app.post('/envios/:id/texto/:tid', (req, res) => {
    const l = banco.lista(idDe(req))
    const c = banco.conteudo(Number(req.params.tid))
    if (!l || !c || c.lista_id !== l.id) return voltar(res, '/envios', 'Texto não encontrado.', 'erro')
    if (req.body.excluir === '1') {
      banco.excluirConteudo(c.id)
      return voltar(res, `/envios/${l.id}`, 'Texto excluído.')
    }
    const t = String(req.body.texto || '').replace(/\r\n/g, '\n').trim()
    if (!t) return voltar(res, `/envios/${l.id}/texto/${c.id}`, 'O texto não pode ficar vazio.', 'erro')
    banco.salvarConteudo(c.id, t, l.por_signo && SIGNOS.includes(req.body.signo) ? req.body.signo : c.signo)
    voltar(res, `/envios/${l.id}`, 'Texto salvo.')
  })

  app.get('/envios/:id/excluir', (req, res) => {
    const l = banco.lista(idDe(req))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    mostrar(req, res, `Excluir ${l.nome}?`, html`
      <p>Os textos e os ${banco.contarInscritos(l.id)} inscritos desta lista serão apagados. Isto não pode ser desfeito. Se for só por um tempo, prefira desligar a lista.</p>
      <form method="post" action="/envios/${l.id}/excluir"><button type="submit">Sim, excluir ${l.nome}</button></form>
      <p><a href="/envios/${l.id}">Não, voltar</a></p>`, '/envios')
  })

  app.post('/envios/:id/excluir', (req, res) => {
    const l = banco.lista(idDe(req))
    if (!l) return voltar(res, '/envios', 'Lista não encontrada.', 'erro')
    banco.excluirLista(l.id)
    voltar(res, '/envios', `${l.nome} excluída.`)
  })
}

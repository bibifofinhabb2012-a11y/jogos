// O motor da conversa. Não sabe nada de WhatsApp: recebe mensagens já traduzidas
// e usa o "envio" (fornecido por quem o cria) para responder.
import fs from 'node:fs/promises'
import path from 'node:path'
import {
  preencher, brl, reaisFalado, lerNascimento, nascimentoExtenso, nascimentoCurto,
  normalizarComando, lerValor, diaLocal, SIGNOS, lerSigno, avisoApp
} from './util.js'
import { SITUACOES, PASSOS_PADRAO } from './db.js'
import { quandoTexto } from './envios.js'

const HORA = 3600 * 1000
const NUMEROS_ESCRITOS = { um: 1, uma: 1, dois: 2, duas: 2, tres: 3, quatro: 4, cinco: 5, seis: 6, sete: 7, oito: 8, nove: 9, zero: 0 }

const EXTENSOES = {
  'image/jpeg': '.jpg', 'image/png': '.png', 'image/webp': '.webp', 'image/heic': '.heic', 'application/pdf': '.pdf'
}

/**
 * @param {object} o
 * @param {ReturnType<import('./db.js').abrirBanco>} o.banco
 * @param {{enviarTexto, enviarArquivo, enviarTextoMago, enviarArquivoMago}} o.envio
 * @param {string} o.pastaArquivos  onde guardar fotos e comprovantes
 */
export function criarAssistente ({ banco, envio, pastaArquivos, linkPainel, agenda = null, situacoes = null, ia = null, agora = () => Date.now(), log = console }) {
  // Uma mensagem de cada vez, na ordem em que chegam. O volume é baixo e isso evita corridas.
  let fila = Promise.resolve()
  const emFila = (fn) => {
    const p = fila.then(fn)
    fila = p.catch((e) => log.error({ err: e }, 'erro no assistente'))
    return p
  }

  // ---------- textos ----------
  function varsBase () {
    return {
      pix_tipo: banco.ajuste('pix_tipo'),
      pix_chave: banco.ajuste('pix_chave'),
      pix_titular: banco.ajuste('pix_titular'),
      pix_banco: banco.ajuste('pix_banco'),
      atendente: banco.ajuste('nome_atendente'),
      sair: banco.ajuste('palavra_sair').toUpperCase()
    }
  }
  const montar = (chave, vars = {}) => preencher(banco.texto(chave), { ...varsBase(), ...vars })
  const juntar = (...partes) => partes.map(p => (p || '').trim()).filter(Boolean).join('\n\n')
  async function dizer (jid, chave, vars) {
    const t = montar(chave, vars)
    if (t.trim()) await envio.enviarTexto(jid, t)
  }
  const avisarMago = (texto) => envio.enviarTextoMago(texto)

  // ---------- serviços ----------
  function caminho (item) {
    const lista = []
    for (let it = item; it; it = it.pai_id == null ? null : banco.item(it.pai_id)) lista.unshift(it)
    return lista
  }
  function nomeServico (item) {
    const partes = caminho(item).filter(it => it.id === item.id || it.no_nome).map(it => it.nome)
    return partes.map((p, i) => (i === 0 ? p : p.charAt(0).toLowerCase() + p.slice(1))).join(', ')
  }
  function precoPara (item, jid) {
    const primeira = item.preco_primeira != null && !item.sob_consulta && !banco.jaPagou(jid)
    return { preco: primeira ? item.preco_primeira : (item.preco ?? 0), primeira }
  }
  function valorParaCliente (item, preco, primeira) {
    if (item.sob_consulta) return preco ? montar('valor_sob_consulta', { taxa: brl(preco) }) : montar('valor_a_combinar')
    return brl(preco) + (primeira ? montar('aviso_primeira') : '')
  }
  function linhaOpcao (item, jid) {
    if (!item.disponivel) return `${item.nome} (indisponível no momento)`
    if (item.tipo !== 'servico') return item.nome
    if (item.sob_consulta) return `${item.nome}: valor sob consulta`
    const { preco, primeira } = precoPara(item, jid)
    if (!preco) return item.nome
    if (primeira) return montar('opcao_primeira', { nome: item.nome, preco: brl(preco), depois: brl(item.preco ?? 0) })
    return `${item.nome}: ${brl(preco)}`
  }

  // ---------- estados do cliente ----------
  const salvar = (jid, estado) => banco.salvarEstado(jid, estado ? { ...estado, em: agora() } : null)

  async function mostrarMenu (jid, paiId = null) {
    const visiveis = banco.filhos(paiId).filter(it => it.disponivel || !it.esconder)
    const opcoes = visiveis.map((it, i) => `${i + 1}. ${linhaOpcao(it, jid)}`).join('\n')
    if (paiId == null) {
      await dizer(jid, 'menu_principal', { opcoes })
    } else {
      const pai = banco.item(paiId)
      await dizer(jid, 'submenu', { titulo: pai.titulo || `${pai.nome}. Escolha uma opção:`, opcoes })
    }
    salvar(jid, { passo: 'menu', pai: paiId, opcoes: visiveis.map(it => it.id) })
  }

  // Desiste do que estava em andamento. Pedido sem comprovante é cancelado; foto de rascunho é apagada.
  function abandonar (jid, estado) {
    if (estado?.pedido && estado.passo === 'comprovante' && !estado.trabalho) {
      const p = banco.pedido(estado.pedido)
      if (p?.situacao === 'aguardando_pagamento') banco.atualizarPedido(p.id, { situacao: 'cancelado' }, agora())
    }
    if (estado?.rascunho?.foto) fs.rm(path.join(pastaArquivos, path.basename(estado.rascunho.foto)), { force: true }).catch(() => {})
    salvar(jid, null)
  }

  function lerOpcao (msg) {
    if (msg.tipo !== 'texto') return null
    const s = normalizarComando(msg.texto).replace(/^(opcao|numero|n) /, '')
    if (/^\d{1,2}$/.test(s)) return Number(s)
    return NUMEROS_ESCRITOS[s] ?? null
  }

  async function noMenu (jid, estado, msg) {
    const n = lerOpcao(msg)
    const id = n ? estado.opcoes[n - 1] : null
    const item = id ? banco.item(id) : null
    if (!item) {
      await dizer(jid, 'nao_entendi')
      return mostrarMenu(jid, estado.pai)
    }
    if (!item.disponivel) {
      await dizer(jid, 'indisponivel', { servico: item.nome })
      return mostrarMenu(jid, null)
    }
    if (item.tipo === 'menu') return mostrarMenu(jid, item.id)
    if (item.tipo === 'texto') {
      // informação pronta: responde e continua no mesmo menu (o cliente pode escolher outro número)
      const t = juntar(preencher(item.resposta || '', varsBase()), montar('rodape_texto'))
      if (t) await envio.enviarTexto(jid, t)
      return salvar(jid, estado)
    }
    if (item.tipo === 'inscricao') return iniciarInscricao(jid, item)
    return iniciarPedido(jid, item)
  }

  // ---------- roteiro do pedido ----------
  function passosDe (item) {
    for (const fonte of [item.passos, banco.ajuste('passos')]) {
      if (fonte == null || fonte === '') continue
      try {
        const l = JSON.parse(fonte)
        if (Array.isArray(l)) return l.filter(p => ['nome', 'nascimento', 'foto', 'pergunta'].includes(p?.tipo))
      } catch { /* roteiro estragado: usa o próximo */ }
    }
    return PASSOS_PADRAO
  }

  async function iniciarPedido (jid, item) {
    const { preco, primeira } = precoPara(item, jid)
    const rascunho = {
      item: item.id,
      servico: nomeServico(item),
      preco,
      primeira,
      sob_consulta: !!item.sob_consulta,
      respostas: []
    }
    const intro = montar('escolheu', { servico: rascunho.servico, valor: valorParaCliente(item, preco, primeira) })
    return perguntar(jid, { passo: 'roteiro', rascunho, passos: passosDe(item), i: 0 }, intro)
  }

  function primeiroNome (r) {
    return (r.nome || '').split(' ')[0] || ''
  }

  // Faz a pergunta do passo atual (com um texto antes, se houver) ou, sem mais passos, fecha o pedido.
  async function perguntar (jid, estado, antes = '') {
    const passo = estado.passos[estado.i]
    if (!passo) {
      if (antes.trim()) await envio.enviarTexto(jid, antes.trim())
      return finalizar(jid, estado.rascunho)
    }
    let t = ''
    if (passo.tipo === 'nome') t = montar('pedir_nome')
    else if (passo.tipo === 'nascimento') t = montar('pedir_nascimento', { primeiro_nome: primeiroNome(estado.rascunho) })
    else if (passo.tipo === 'foto') t = montar('pedir_foto', { dias: banco.ajuste('retencao_dias') })
    else t = preencher(passo.pergunta || passo.rotulo || '', { ...varsBase(), primeiro_nome: primeiroNome(estado.rascunho) })
    const msg = juntar(antes, t)
    if (msg) await envio.enviarTexto(jid, msg)
    salvar(jid, estado)
  }

  async function noRoteiro (jid, estado, msg) {
    const passo = estado.passos[estado.i]
    const r = estado.rascunho
    if (!passo) return finalizar(jid, r)
    const textoLimpo = msg.tipo === 'texto' ? msg.texto.replace(/[ \t]+/g, ' ').trim() : ''
    if (passo.tipo === 'nome') {
      const nome = textoLimpo.replace(/\s+/g, ' ')
      const palavras = nome.split(' ').filter(p => /\p{L}/u.test(p))
      const minimo = passo.completo === false ? 1 : 2
      if (palavras.length < minimo || nome.length > 120 || /\d/.test(nome)) {
        return passo.completo === false ? dizer(jid, 'resposta_vazia') : dizer(jid, 'nome_invalido')
      }
      r.nome = nome
    } else if (passo.tipo === 'nascimento') {
      const iso = textoLimpo ? lerNascimento(textoLimpo, agora()) : null
      if (!iso) return dizer(jid, 'nascimento_invalido')
      r.nascimento = iso
    } else if (passo.tipo === 'foto') {
      if (!ehImagem(msg)) return dizer(jid, 'foto_invalida')
      if (r.foto) await fs.rm(path.join(pastaArquivos, path.basename(r.foto)), { force: true })
      r.foto = await guardarArquivo(msg, `rascunho-${agora()}-${Math.random().toString(36).slice(2, 8)}-foto`)
    } else {
      if (!textoLimpo) return dizer(jid, 'resposta_vazia')
      r.respostas.push({ rotulo: passo.rotulo || 'Resposta', valor: textoLimpo.slice(0, 2000) })
    }
    return perguntar(jid, { ...estado, rascunho: r, i: estado.i + 1 })
  }

  // As respostas do pedido, para o cliente (uma por linha) ou para você (numa linha, nascimento por extenso).
  function dados (p, paraAtendente = false) {
    const l = []
    if (p.nome && p.nome !== p._nomeWhatsapp) l.push(['Nome', p.nome])
    if (p.nascimento) l.push(['Nascimento', paraAtendente ? nascimentoExtenso(p.nascimento) : nascimentoCurto(p.nascimento)])
    let respostas = p.respostas
    if (typeof respostas === 'string') { try { respostas = JSON.parse(respostas) } catch { respostas = [] } }
    for (const x of respostas || []) l.push([x.rotulo, x.valor])
    if (paraAtendente) return l.map(([k, v]) => `${k}: ${v}`.replace(/[.\s]+$/, '') + '.').join(' ')
    return l.map(([k, v]) => `${k}: ${v}`).join('\n')
  }

  const precisaPagar = (r) => banco.ajuste('pagamento') !== 'nenhum' && (r.preco > 0)

  async function finalizar (jid, r) {
    const cliente = banco.cliente(jid)
    const nome = r.nome || cliente?.nome_whatsapp || 'Cliente'
    const pagar = precisaPagar(r)
    const id = banco.criarPedido({
      cliente_jid: jid, item_id: r.item, servico: r.servico, preco: r.preco, primeira: r.primeira, sob_consulta: r.sob_consulta,
      nome, nascimento: r.nascimento, respostas: r.respostas, situacao: pagar ? 'aguardando_pagamento' : 'novo'
    }, agora())
    if (r.foto) {
      const final = `${id}-foto${path.extname(r.foto)}`
      try { await fs.rename(path.join(pastaArquivos, path.basename(r.foto)), path.join(pastaArquivos, final)) } catch { /* sumiu */ }
      banco.atualizarPedido(id, { foto: final }, agora())
    }
    const p = { ...banco.pedido(id), nome: r.nome || '', _nomeWhatsapp: null }
    const item = banco.item(r.item)
    const valor = item ? valorParaCliente(item, r.preco, r.primeira) : brl(r.preco)
    const vars = {
      pedido: id, servico: r.servico, valor, nome, nascimento: r.nascimento ? nascimentoCurto(r.nascimento) : '', dados: dados(p)
    }
    if (pagar) {
      await dizer(jid, 'resumo', vars)
      await envio.enviarTexto(jid, banco.ajuste('pix_chave'))
      return salvar(jid, { passo: 'comprovante', pedido: id })
    }
    await dizer(jid, 'pedido_recebido', vars)
    salvar(jid, { passo: 'esperando', pedido: id })
    await entregarAoMago(banco.pedido(id), false)
  }

  const ehImagem = (msg) => msg.tipo === 'imagem' || (msg.tipo === 'documento' && /^image\//.test(msg.mimetype || ''))
  const ehComprovante = (msg) => ehImagem(msg) || (msg.tipo === 'documento' && msg.mimetype === 'application/pdf')

  async function guardarArquivo (msg, nomeBase) {
    const conteudo = await msg.baixar()
    const ext = EXTENSOES[msg.mimetype] || (msg.tipo === 'imagem' ? '.jpg' : '.bin')
    const arquivo = nomeBase + ext
    await fs.mkdir(pastaArquivos, { recursive: true })
    await fs.writeFile(path.join(pastaArquivos, arquivo), conteudo)
    return arquivo
  }

  async function noComprovante (jid, estado, msg) {
    if (!ehComprovante(msg)) return dizer(jid, 'comprovante_invalido')
    const p = banco.pedido(estado.pedido)
    if (!p || p.situacao === 'cancelado') {
      salvar(jid, null)
      return mostrarMenu(jid)
    }
    const trabalho = !!estado.trabalho
    const arquivo = await guardarArquivo(msg, `${p.id}-${trabalho ? 'comprovante-trabalho' : 'comprovante'}`)
    banco.atualizarPedido(p.id, { [trabalho ? 'comprovante_trabalho' : 'comprovante']: arquivo, situacao: 'conferir' }, agora())
    await dizer(jid, 'comprovante_recebido', { pedido: p.id })
    salvar(jid, { passo: 'esperando', pedido: p.id })
    await entregarAoMago(banco.pedido(p.id), trabalho)
  }

  function servicoParaMago (p) {
    if (p.sob_consulta && !p.preco) return `${p.servico}, valor a informar`
    if (p.sob_consulta) return `${p.servico}, taxa de ${reaisFalado(p.preco)}, valor final sob consulta`
    if (!p.preco) return p.servico
    return `${p.servico}, ${reaisFalado(p.preco)}${p.primeira ? ', primeira vez' : ''}`
  }

  const caminhoArquivo = (nome) => path.join(pastaArquivos, nome)
  const mimeDe = (nome) => Object.entries(EXTENSOES).find(([, e]) => nome.endsWith(e))?.[0] || 'application/octet-stream'

  // Se você ligou "ler comprovante com IA", confere o valor e a data do comprovante com o pedido. Só informa:
  // quem confirma o pagamento é sempre você. Qualquer falha vira silêncio (o aviso sai sem a leitura).
  async function leituraDoComprovante (p, trabalho) {
    if (!ia || banco.ajuste('ia_ler_comprovante') !== '1') return ''
    const arquivo = trabalho ? p.comprovante_trabalho : p.comprovante
    if (!arquivo) return ''
    try {
      const conteudo = await fs.readFile(caminhoArquivo(arquivo))
      if (conteudo.length > 6 * 1024 * 1024) return ''
      const r = await ia.lerComprovante(conteudo, mimeDe(arquivo))
      if (!r.comprovante) return ' Atenção: a IA acha que a imagem não é um comprovante de pagamento.'
      const esperado = trabalho ? p.valor_trabalho : (p.sob_consulta ? p.preco : p.preco)
      const partes = []
      if (r.valor == null) partes.push('não consegui ler o valor')
      else if (esperado && r.valor === esperado) partes.push(`valor ${reaisFalado(r.valor)}, igual ao do pedido`)
      else if (esperado) partes.push(`ATENÇÃO: o valor lido é ${reaisFalado(r.valor)} e o pedido é de ${reaisFalado(esperado)}`)
      else partes.push(`valor ${reaisFalado(r.valor)}`)
      if (r.data) {
        const dias = Math.round((Date.parse(diaLocal(agora())) - Date.parse(r.data)) / (24 * HORA))
        if (dias > 1 || dias < 0) partes.push(`ATENÇÃO: a data do comprovante é ${r.data.split('-').reverse().join('/')}`)
      }
      if (r.recebedor) partes.push(`para ${r.recebedor}`)
      if (r.pagador) partes.push(`de ${r.pagador}`)
      return ` Leitura do comprovante pela IA, confira sempre: ${partes.join(', ')}.`
    } catch (e) {
      log.warn?.({ err: e.message }, 'não consegui ler o comprovante com a IA')
      return ''
    }
  }

  async function entregarAoMago (p, trabalho) {
    const leitura = await leituraDoComprovante(p, trabalho)
    if (trabalho) {
      avisoApp(`Comprovante do pedido ${p.id}`, `${p.nome} mandou o comprovante do valor final, ${reaisFalado(p.valor_trabalho)}. Pedido ${p.id}.${leitura}`, { tipo: 'comprovante', pedido: p.id })
      await avisarMago(montar('mago_comprovante_trabalho', { pedido: p.id, nome: p.nome, valor: reaisFalado(p.valor_trabalho) }) + leitura)
      await envio.enviarArquivoMago({ caminho: caminhoArquivo(p.comprovante_trabalho), mimetype: mimeDe(p.comprovante_trabalho), legenda: `Comprovante do valor final, pedido ${p.id}.` })
      return
    }
    avisoApp(`Pedido novo, ${p.id}`, `Pedido ${p.id}, ${p.nome}, ${servicoParaMago(p)}.` + (p.comprovante ? ' Com comprovante.' : '') + leitura, { tipo: 'pedido', pedido: p.id })
    await avisarMago(montar('mago_novo_pedido', {
      pedido: p.id, nome: p.nome, nascimento: p.nascimento ? nascimentoExtenso(p.nascimento) : '', servico: servicoParaMago(p),
      dados: dados({ ...p, nome: p.nome }, true)
    }).trim() + leitura)
    if (p.comprovante) await envio.enviarArquivoMago({ caminho: caminhoArquivo(p.comprovante), mimetype: mimeDe(p.comprovante), legenda: `Comprovante, pedido ${p.id}.` })
    if (p.foto) await envio.enviarArquivoMago({ caminho: caminhoArquivo(p.foto), mimetype: mimeDe(p.foto), legenda: `Foto de ${p.nome}, pedido ${p.id}.` })
  }

  async function esperando (jid, estado) {
    if (estado.avisado) return // já avisou uma vez; quem atende lê a conversa no próprio celular
    await dizer(jid, 'aguardando_mago', { pedido: estado.pedido })
    salvar(jid, { ...estado, avisado: true })
  }

  // ---------- envios: inscrição e saída ----------
  async function iniciarInscricao (jid, item) {
    if (!item.lista_id) return pararDeReceber(jid, true)
    const lista = banco.lista(item.lista_id)
    if (!lista) {
      await dizer(jid, 'indisponivel', { servico: item.nome })
      return mostrarMenu(jid, null)
    }
    const vars = { lista: lista.nome, quando: quandoTexto(lista) }
    if (banco.inscricao(lista.id, jid)) {
      await dizer(jid, 'ja_inscrito', vars)
      return salvar(jid, null)
    }
    if (lista.por_signo) {
      const signos = SIGNOS.map((n, i) => `${i + 1}. ${n}`).join('\n')
      await dizer(jid, 'pedir_signo', { ...vars, signos })
      return salvar(jid, { passo: 'signo', lista: lista.id })
    }
    banco.inscrever(lista.id, jid, null, agora())
    await dizer(jid, 'inscrito', { ...vars, signo: '' })
    salvar(jid, null)
  }

  async function noSigno (jid, estado, msg) {
    const signo = msg.tipo === 'texto' ? lerSigno(msg.texto, agora()) : null
    if (!signo) return dizer(jid, 'signo_invalido')
    const lista = banco.lista(estado.lista)
    salvar(jid, null)
    if (!lista) return mostrarMenu(jid)
    banco.inscrever(lista.id, jid, signo, agora())
    await dizer(jid, 'inscrito', { lista: lista.nome, quando: quandoTexto(lista), signo })
  }

  async function pararDeReceber (jid, peloMenu) {
    const listas = banco.inscricoesDe(jid).map(i => i.nome)
    if (!listas.length) {
      if (peloMenu) await dizer(jid, 'nao_inscrito')
      if (peloMenu) salvar(jid, null)
      return !!peloMenu
    }
    banco.desinscreverTudo(jid)
    const nomes = listas.length === 1 ? listas[0] : listas.slice(0, -1).join(', ') + ' e ' + listas.at(-1)
    await dizer(jid, 'desinscrito', { listas: nomes })
    salvar(jid, null)
    return true
  }

  // ---------- entrada: mensagem de cliente ----------
  /**
   * msg: { jid, nomeWhatsapp, tipo: 'texto'|'imagem'|'documento'|'audio'|'outro', texto, mimetype, baixar: () => Promise<Buffer> }
   */
  function mensagemDoCliente (msg) {
    return emFila(async () => {
      const jid = msg.jid
      const c = banco.tocarCliente(jid, msg.nomeWhatsapp, agora())
      if (c.ignorado) { situacoes?.contatoQuePassa(msg); return }

      // "sair" para de receber os envios, mesmo com o atendimento parado
      if (msg.tipo === 'texto') {
        const s = normalizarComando(msg.texto)
        const palavra = normalizarComando(banco.ajuste('palavra_sair') || 'sair')
        if ((s === palavra || s === 'parar' || s === 'parar de receber') && await pararDeReceber(jid, false)) return
      }
      if (c.com_mago) return
      if (c.pausado_ate && c.pausado_ate > agora()) return
      // Resposta (1 ou 2) a um lembrete de horário ou a uma oferta da lista de espera.
      if (agenda) {
        const estadoAtual = c.estado ? JSON.parse(c.estado) : null
        if (await agenda.respostaDoCliente(jid, msg, estadoAtual?.em || 0)) return
      }
      // Modo da Ágata: o bot não roda o menu; quem responde é a Ágata (no Lançador), que viu a mesma mensagem
      // pela notificação do WhatsApp. O contato já ficou anotado (whatsapp.tratar), então ela acha a conversa.
      // Situação (em chamada, dormindo...): se ela responde, o recado fica guardado e o menu não roda; se for o
      // "Automático", o perfil atende mesmo com o bot quieto no modo da Ágata.
      let forcarRobo = false
      if (situacoes) {
        const s = await situacoes.aoReceber(msg)
        if (s === 'tratada') return
        forcarRobo = s === 'perfil'
      }
      if (!forcarRobo && (banco.ajuste('modo_atendimento') || 'robo') !== 'robo') return

      let estado = c.estado ? JSON.parse(c.estado) : null
      const limite = Number(banco.ajuste('limite_horas')) * HORA
      if (estado && ['menu', 'roteiro', 'signo'].includes(estado.passo) && agora() - estado.em > limite) {
        abandonar(jid, estado)
        estado = null
      }

      if (msg.tipo === 'texto' && msg.texto.trim() === '0') {
        abandonar(jid, estado)
        return mostrarMenu(jid)
      }
      switch (estado?.passo) {
        case 'menu': return noMenu(jid, estado, msg)
        case 'roteiro': return noRoteiro(jid, estado, msg)
        case 'signo': return noSigno(jid, estado, msg)
        case 'comprovante': return noComprovante(jid, estado, msg)
        case 'esperando': return esperando(jid, estado)
        default: return mostrarMenu(jid)
      }
    })
  }

  // ---------- entrada: o Mago escreveu na conversa de um cliente ----------
  function magoRespondeuCliente (jid) {
    return emFila(async () => {
      const c = banco.tocarCliente(jid, null, agora())
      if (c.com_mago) return
      const horas = Number(banco.ajuste('pausa_horas'))
      if (horas > 0) banco.pausar(jid, agora() + horas * HORA)
    })
  }

  // ---------- ações sobre pedidos (usadas pelos comandos e pelo painel) ----------
  // Cada uma retorna { ok, texto } com uma frase curta para o Mago ouvir.
  const acoes = {
    async confirmarPagamento (id) {
      const p = banco.pedido(id)
      if (!p) return { ok: false, texto: `Não achei o pedido ${id}.` }
      if (!['aguardando_pagamento', 'conferir', 'novo'].includes(p.situacao)) {
        return { ok: false, texto: `O pedido ${id} está como ${SITUACOES[p.situacao].toLowerCase()}. Nada mudou.` }
      }
      const campos = { situacao: 'com_mago' }
      if (p.valor_trabalho) campos.trabalho_pago = 1
      banco.atualizarPedido(id, campos, agora())
      banco.marcarComMago(p.cliente_jid, true)
      salvar(p.cliente_jid, { passo: 'mago', pedido: id })
      await dizer(p.cliente_jid, 'pagamento_confirmado', { pedido: id })
      return { ok: true, texto: `Pedido ${id} confirmado. ${p.nome} recebeu o aviso. O assistente parou de responder esse contato. Para devolver, diga ${banco.ajuste('cmd_liberar')} ${id}.` }
    },

    async assumir (id) {
      const p = banco.pedido(id)
      if (!p) return { ok: false, texto: `Não achei o pedido ${id}.` }
      banco.marcarComMago(p.cliente_jid, true)
      salvar(p.cliente_jid, { passo: 'mago', pedido: id })
      return { ok: true, texto: `Pedido ${id}, ${p.nome}: o assistente parou de responder. Pode conversar direto.` }
    },

    async liberar (id) {
      const p = banco.pedido(id)
      if (!p) return { ok: false, texto: `Não achei o pedido ${id}.` }
      banco.marcarComMago(p.cliente_jid, false)
      salvar(p.cliente_jid, null)
      if (p.situacao === 'com_mago') banco.atualizarPedido(id, { situacao: 'concluido' }, agora())
      await dizer(p.cliente_jid, 'atendimento_encerrado', { pedido: id })
      return { ok: true, texto: `Pedido ${id}, ${p.nome}: o assistente voltou a atender esse contato.` }
    },

    async informarValor (id, centavos) {
      const p = banco.pedido(id)
      if (!p) return { ok: false, texto: `Não achei o pedido ${id}.` }
      if (!p.sob_consulta) return { ok: false, texto: `O pedido ${id} não é de valor sob consulta. Nada foi enviado.` }
      if (!centavos) return { ok: false, texto: `Faltou o valor. Exemplo: ${banco.ajuste('cmd_valor')} ${id} 200.` }
      banco.atualizarPedido(id, { valor_trabalho: centavos, trabalho_pago: 0, situacao: 'aguardando_pagamento' }, agora())
      banco.marcarComMago(p.cliente_jid, false)
      await dizer(p.cliente_jid, 'valor_trabalho', { pedido: id, valor: brl(centavos) })
      await envio.enviarTexto(p.cliente_jid, banco.ajuste('pix_chave'))
      salvar(p.cliente_jid, { passo: 'comprovante', pedido: id, trabalho: true })
      return { ok: true, texto: `Valor de ${reaisFalado(centavos)} enviado para ${p.nome}, pedido ${id}. O assistente vai pedir o comprovante.` }
    },

    async cancelar (id) {
      const p = banco.pedido(id)
      if (!p) return { ok: false, texto: `Não achei o pedido ${id}.` }
      banco.atualizarPedido(id, { situacao: 'cancelado' }, agora())
      const c = banco.cliente(p.cliente_jid)
      const est = c?.estado ? JSON.parse(c.estado) : null
      if (est?.pedido === id) {
        salvar(p.cliente_jid, null)
        banco.marcarComMago(p.cliente_jid, false)
      }
      return { ok: true, texto: `Pedido ${id} cancelado.` }
    },

    pedidosDeHoje () {
      const hoje = diaLocal(agora())
      const lista = banco.pedidosDesde(agora() - 36 * HORA).filter(p => diaLocal(p.criado_em) === hoje)
      if (!lista.length) return { ok: true, texto: 'Nenhum pedido hoje.' }
      const linhas = lista.map(p => `Pedido ${p.id}, ${p.nome}, ${p.servico}, ${SITUACOES[p.situacao].toLowerCase()}.`)
      return { ok: true, texto: `${lista.length} ${lista.length === 1 ? 'pedido' : 'pedidos'} hoje.\n` + linhas.join('\n') }
    }
  }

  // ---------- entrada: comando do Mago (conversa "Mensagem para mim" ou número de aviso) ----------
  function ajuda () {
    const a = banco.ajustes()
    return [
      'Comandos:',
      `${a.cmd_pagou} 12: confirma o pagamento do pedido 12 e avisa o cliente.`,
      `${a.cmd_assumir} 12: o assistente para de responder o cliente do pedido 12.`,
      `${a.cmd_liberar} 12: devolve o cliente ao assistente e conclui o pedido.`,
      `${a.cmd_valor} 12 200: envia ao cliente o valor final de 200 reais, nos serviços sob consulta.`,
      `${a.cmd_hoje}: lista os pedidos do dia.`,
      `${a.cmd_painel}: manda um link para entrar no painel.`
    ].join('\n')
  }

  // Retorna true se reconheceu um comando. Texto que não é comando é ignorado
  // (o Mago pode usar a conversa consigo mesmo para anotações).
  // telefone: de onde veio o comando (o número do próprio Mago ou o número de aviso).
  function comandoDoMago (texto, telefone) {
    return emFila(async () => {
      const s = normalizarComando(texto)
      const a = banco.ajustes()
      const comandos = [
        ['pagou', a.cmd_pagou], ['assumir', a.cmd_assumir], ['liberar', a.cmd_liberar],
        ['valor', a.cmd_valor], ['hoje', a.cmd_hoje], ['ajuda', a.cmd_ajuda], ['painel', a.cmd_painel]
      ].map(([acao, palavra]) => [acao, normalizarComando(palavra)])
        .filter(([, p]) => p)
        .sort((x, y) => y[1].length - x[1].length)

      const achado = comandos.find(([, p]) => s === p || s.startsWith(p + ' '))
      if (!achado) return false
      const [acao, palavra] = achado
      const resto = s.slice(palavra.length).replace(/\b(pedido|numero|n|do|o|de|reais|real)\b/g, ' ').trim()
      const numeros = resto.match(/\d+(?:,\d{1,2})?/g) || []
      const id = numeros[0] && /^\d+$/.test(numeros[0]) ? Number(numeros[0]) : null

      let r
      if (acao === 'ajuda') r = { texto: ajuda() }
      else if (acao === 'hoje') r = acoes.pedidosDeHoje()
      else if (acao === 'painel') {
        const url = linkPainel && telefone ? await linkPainel(telefone) : null
        r = { texto: url ? `Link para entrar no painel. Vale por 10 minutos:\n${url}` : 'Este número não está cadastrado no painel.' }
      }
      else if (!id) r = { texto: `Faltou o número do pedido. Exemplo: ${palavra} 12.` }
      else if (acao === 'pagou') r = await acoes.confirmarPagamento(id)
      else if (acao === 'assumir') r = await acoes.assumir(id)
      else if (acao === 'liberar') r = await acoes.liberar(id)
      else if (acao === 'valor') r = await acoes.informarValor(id, numeros[1] ? lerValor(numeros[1]) : null)
      await avisarMago(r.texto)
      return true
    })
  }

  return {
    mensagemDoCliente,
    magoRespondeuCliente,
    comandoDoMago,
    // ações do painel passam pela mesma fila
    acoes: Object.fromEntries(Object.entries(acoes).map(([k, fn]) => [k, (...args) => emFila(() => fn(...args))])),
    servicoParaMago,
    nomeServico
  }
}

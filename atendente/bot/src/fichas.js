// Fichas de clientes e resumo do dia. Tudo só para você ouvir: nada daqui é mandado a cliente nenhum.
import { avisoApp, brl, reaisFalado, diaLocal, horaLocal, dataHoraCurta } from './util.js'
import { SITUACOES } from './db.js'

const DIA = 24 * 3600 * 1000
const plural = (n, um, varios) => `${n} ${n === 1 ? um : varios}`

function valorDoPedido (p) {
  return p.sob_consulta ? (p.valor_trabalho || 0) : (p.preco || 0)
}

export function criarFichas ({ banco, agenda = null, agora = () => Date.now() }) {
  function nomeDe (c) {
    return banco.pedidosDoCliente(c.jid)[0]?.nome || c.nome_whatsapp || 'sem nome'
  }

  function ficha (jid) {
    const c = banco.cliente(jid)
    if (!c) return null
    const pedidos = banco.pedidosDoCliente(jid)
    const feitos = pedidos.filter(p => ['com_mago', 'concluido'].includes(p.situacao))
    const total = feitos.reduce((s, p) => s + valorDoPedido(p), 0)
    const notas = banco.anotacoes(jid)
    const partes = [`${nomeDe(c)}.`]
    partes.push(feitos.length ? `${plural(feitos.length, 'pedido feito', 'pedidos feitos')}, ${reaisFalado(total)} no total.` : 'Ainda sem pedido feito.')
    if (feitos[0]) partes.push(`O último foi ${feitos[0].servico}, em ${dataHoraCurta(feitos[0].criado_em)}.`)
    const abertos = pedidos.filter(p => ['novo', 'conferir', 'aguardando_pagamento'].includes(p.situacao))
    if (abertos.length) partes.push(`${plural(abertos.length, 'pedido esperando', 'pedidos esperando')} você: ${abertos.map(p => `${p.servico}, ${SITUACOES[p.situacao].toLowerCase()}`).join('; ')}.`)
    if (c.visto_em) partes.push(`Última mensagem em ${dataHoraCurta(c.visto_em)}.`)
    partes.push(notas.length ? `Anotações: ${notas.map(n => n.texto).join('. ')}.` : 'Nenhuma anotação.')
    return {
      jid, nome: nomeDe(c), texto: partes.join(' '),
      pedidos: feitos.length, total,
      anotacoes: notas.map(n => ({ id: n.id, texto: n.texto, em: n.criado_em }))
    }
  }

  // Procura por parte do nome. Devolve { fichas } com uma ficha, ou as opções quando há mais de uma.
  function buscar (nome) {
    const achados = banco.clientePorNome(nome)
    if (!achados.length) return { ok: false, texto: `Não achei ninguém com o nome ${nome}.` }
    if (achados.length > 1) {
      const nomes = achados.slice(0, 5).map(c => nomeDe(c))
      return { ok: false, varios: achados.slice(0, 5).map(c => ({ jid: c.jid, nome: nomeDe(c) })), texto: `Achei ${achados.length} pessoas: ${nomes.join(', ')}. Diga o nome completo.` }
    }
    return { ok: true, ...ficha(achados[0].jid) }
  }

  function anotar (jid, texto) {
    const t = String(texto || '').replace(/\s+/g, ' ').trim().slice(0, 500)
    if (!t) return { ok: false, texto: 'Faltou o texto da anotação.' }
    if (!banco.cliente(jid)) return { ok: false, texto: 'Não achei essa pessoa.' }
    banco.criarAnotacao(jid, t, agora())
    return { ok: true, texto: `Anotado na ficha de ${nomeDe(banco.cliente(jid))}.` }
  }

  // Quem já fez pedido e não escreve há tempo. Só uma lista para você decidir: o Atendente não manda nada sozinho.
  function sumidos (dias) {
    const d = Number(dias) > 0 ? Number(dias) : (Number(banco.ajuste('sumiu_dias')) || 30)
    const lista = banco.clientesSumidos(agora() - d * DIA)
    const pessoas = lista.map(c => ({
      jid: c.jid, nome: nomeDe(c), pedidos: c.pedidos, ultimo_servico: c.ultimo_servico,
      dias: Math.floor((agora() - (c.visto_em || 0)) / DIA)
    }))
    const texto = pessoas.length
      ? `${plural(pessoas.length, 'pessoa que já pediu e não escreve', 'pessoas que já pediram e não escrevem')} há mais de ${d} dias: ` +
        pessoas.slice(0, 10).map(p => `${p.nome}, há ${p.dias} dias${p.ultimo_servico ? `, fez ${p.ultimo_servico}` : ''}`).join('; ') + '.'
      : `Ninguém sumiu: todo mundo que já pediu escreveu nos últimos ${d} dias.`
    return { ok: true, texto, pessoas, dias: d }
  }

  // O dia em poucas frases, para ouvir.
  function resumoDoDia () {
    const t = agora()
    const hoje = diaLocal(t)
    const doDia = banco.pedidosAtualizadosDesde(t - 36 * 3600 * 1000).filter(p => diaLocal(p.atualizado_em) === hoje)
    const novos = banco.pedidosDesde(t - 36 * 3600 * 1000).filter(p => diaLocal(p.criado_em) === hoje && p.situacao !== 'cancelado')
    const pagos = doDia.filter(p => ['com_mago', 'concluido'].includes(p.situacao))
    const recebido = pagos.reduce((s, p) => s + valorDoPedido(p), 0)
    const n = banco.contarPorSituacao()
    const conferir = (n.conferir || 0) + (n.novo || 0)
    const esperando = n.aguardando_pagamento || 0
    const partes = [`Resumo de hoje.`]
    if (agenda) {
      const h = agenda.agendaDoDia('hoje')
      if (h.agendamentos?.length) partes.push(h.texto)
      const am = agenda.agendaDoDia('amanhã')
      if (am.agendamentos?.length) {
        const semConfirmar = am.agendamentos.filter(a => a.situacao === 'marcado').length
        partes.push(`${plural(am.agendamentos.length, 'horário amanhã', 'horários amanhã')}${semConfirmar ? `, ${semConfirmar} sem confirmar` : ', todos confirmados'}.`)
      }
    }
    partes.push(novos.length ? `${plural(novos.length, 'pedido novo', 'pedidos novos')}.` : 'Nenhum pedido novo.')
    if (pagos.length) partes.push(`${plural(pagos.length, 'pagamento confirmado', 'pagamentos confirmados')}, ${reaisFalado(recebido)}.`)
    if (conferir) partes.push(`${conferir} para você conferir.`)
    if (esperando) partes.push(`${plural(esperando, 'pedido esperando', 'pedidos esperando')} pagamento.`)
    if (!conferir && !esperando) partes.push('Nada pendente.')
    const sumiram = banco.clientesSumidos(t - (Number(banco.ajuste('sumiu_dias')) || 30) * DIA).length
    if (sumiram) partes.push(`${plural(sumiram, 'cliente sumiu', 'clientes sumiram')}: peça a lista de quem sumiu se quiser ver.`)
    return { ok: true, texto: partes.join(' '), novos: novos.length, pagos: pagos.length, recebido, conferir, esperando, sumiram }
  }

  // Chamado de minuto em minuto: no horário escolhido, o resumo vira aviso no celular (o TalkBack lê).
  function verificarResumo () {
    const h = banco.ajuste('resumo_horario')
    if (!/^\d{1,2}:\d{2}$/.test(h)) return false
    const t = agora()
    const hoje = diaLocal(t)
    if (banco.ajuste('resumo_ultimo_dia') === hoje) return false
    const [hh, mm] = h.split(':').map(Number)
    const [ah, am] = horaLocal(t).split(':').map(Number)
    const passou = (ah * 60 + am) - (hh * 60 + mm)
    if (passou < 0 || passou > 180) return false
    banco.salvarAjuste('resumo_ultimo_dia', hoje)
    avisoApp('Resumo do dia', resumoDoDia().texto, { tipo: 'resumo' })
    return true
  }

  return { ficha, buscar, anotar, sumidos, resumoDoDia, verificarResumo }
}

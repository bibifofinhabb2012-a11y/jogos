// Agenda, lembretes e lista de espera.
//   - Você marca o horário de um cliente (pelo Lançador ou painel). Antes do horário o Atendente manda um lembrete
//     e o cliente responde 1 (confirmar) ou 2 (cancelar). Você é avisado das duas respostas.
//   - Quando um horário é cancelado, quem está na lista de espera pode ficar com ele. O Atendente NÃO oferece
//     sozinho: avisa você de quem esperava e só manda a oferta depois que você aprova.
import { avisoApp, preencher, normalizarComando, diaLocal, horaLocal, lerQuando, quandoFalado, tsLocal } from './util.js'

const MIN = 60 * 1000
const HORA = 60 * MIN
const OFERTA_VALE = 12 * HORA

const CONFIRMA = new Set(['1', 'sim', 'confirmo', 'confirmar', 'confirmado', 'ok', 'pode ser', 'vou', 'quero', 'eu quero', 'fico'])
const CANCELA = new Set(['2', 'nao', 'cancelar', 'cancelo', 'cancela', 'nao vou', 'nao posso', 'nao quero', 'deixa passar', 'passo'])

export function criarAgenda ({ banco, envio, agora = () => Date.now(), log = console }) {
  const dizer = async (jid, chave, vars = {}) => {
    const t = preencher(banco.texto(chave), { atendente: banco.ajuste('nome_atendente'), ...vars }).trim()
    if (t) await envio.enviarTexto(jid, t)
  }
  const nomeCliente = (jid) => banco.cliente(jid)?.nome_whatsapp || 'cliente'

  // Acha o cliente por jid, ou por parte do nome.
  function achar ({ jid, nome }) {
    if (jid) {
      const c = banco.cliente(jid)
      return c ? { ok: true, jid, nome: banco.pedidosDoCliente(jid)[0]?.nome || c.nome_whatsapp || 'cliente' } : { ok: false, texto: 'Não achei essa pessoa.' }
    }
    const achados = banco.clientePorNome(nome)
    if (!achados.length) return { ok: false, texto: `Não achei ninguém com o nome ${nome}. A pessoa precisa já ter escrito para o Atendente.` }
    if (achados.length > 1) {
      return { ok: false, texto: `Achei ${achados.length} pessoas: ${achados.slice(0, 5).map(c => c.nome_pedido || c.nome_whatsapp).join(', ')}. Diga o nome completo.` }
    }
    const c = achados[0]
    return { ok: true, jid: c.jid, nome: c.nome_pedido || c.nome_whatsapp || 'cliente' }
  }

  const conflito = (inicio, duracao, ignorar = null) =>
    banco.agendamentosEntre(inicio - 24 * HORA, inicio + 24 * HORA)
      .find(a => a.id !== ignorar && a.inicio < inicio + duracao * MIN && inicio < a.inicio + a.duracao * MIN)

  // ---------- marcar e cancelar ----------
  function marcar ({ jid, nome, quando, inicio, servico, duracao = 60, forcar = false, situacao = 'marcado', semLembrete = false }) {
    const pessoa = achar({ jid, nome })
    if (!pessoa.ok) return pessoa
    const t = inicio || lerQuando(quando, agora())
    if (!t) return { ok: false, texto: `Não entendi o dia e a hora${quando ? ` de "${quando}"` : ''}. Diga, por exemplo, "14/12 às 15:00" ou "amanhã às 9h".` }
    if (t < agora()) return { ok: false, texto: 'Esse horário já passou.' }
    const dur = Math.max(5, Math.min(480, Number(duracao) || 60))
    const outro = !forcar && conflito(t, dur)
    if (outro) return { ok: false, texto: `Já tem ${outro.nome} nesse horário, ${quandoFalado(outro.inicio)}.`, conflito: outro.id }
    const horas = Number(banco.ajuste('lembrete_horas')) || 0
    // Sem lembrete quando está desligado ou quando o horário foi marcado já dentro da janela (a pessoa acabou de combinar).
    const pulaLembrete = semLembrete || !horas || agora() >= t - horas * HORA
    const id = banco.criarAgendamento({
      cliente_jid: pessoa.jid, nome: pessoa.nome, servico, inicio: t, duracao: dur, situacao,
      lembrete_enviado: pulaLembrete ? 0 : null
    }, agora())
    // quem estava esperando e agora marcou: sai da lista
    for (const e of banco.esperas().filter(x => x.cliente_jid === pessoa.jid)) banco.atualizarEspera(e.id, { situacao: 'atendido' })
    return { ok: true, id, texto: `Marcado: ${pessoa.nome}, ${quandoFalado(t)}${servico ? `, ${servico}` : ''}.${pulaLembrete ? '' : ` O lembrete sai ${horas} horas antes.`}` }
  }

  async function cancelar (id, por = 'voce') {
    const a = banco.agendamento(id)
    if (!a) return { ok: false, texto: `Não achei o horário ${id}.` }
    if (a.situacao === 'cancelado') return { ok: false, texto: `O horário ${id} já estava cancelado.` }
    banco.atualizarAgendamento(id, { situacao: 'cancelado', cancelado_por: por }, agora())
    const candidatos = a.inicio > agora() ? candidatosDaVaga(a) : []
    const sobre = candidatos.length
      ? ` Na lista de espera: ${candidatos.map(e => `${e.nome} (número ${e.id})`).join(', ')}. Se quiser oferecer o horário, aprove; nada sai sem você.`
      : ''
    if (por === 'cliente') {
      avisoApp('Horário cancelado', `${a.nome} cancelou o horário de ${quandoFalado(a.inicio)}.${sobre}`, { tipo: 'agenda', agendamento: a.id })
    }
    return { ok: true, vaga: candidatos.length ? a.id : null, texto: `Horário de ${a.nome}, ${quandoFalado(a.inicio)}, cancelado.${sobre}` }
  }

  // ---------- consultas ----------
  function linha (a) {
    const marca = a.situacao === 'confirmado' ? ', confirmado' : ''
    return `${horaLocal(a.inicio)}, ${a.nome}${a.servico ? `, ${a.servico}` : ''}${marca}`
  }
  function doDia (diaIso) {
    const [y, m, d] = diaIso.split('-').map(Number)
    const lista = banco.agendamentosEntre(tsLocal(y, m, d, 0, 0), tsLocal(y, m, d + 1, 0, 0))
    return { ok: true, agendamentos: lista.map(a => ({ id: a.id, nome: a.nome, servico: a.servico, inicio: a.inicio, situacao: a.situacao })), lista }
  }
  function quandoDia (texto) {
    // "hoje", "amanhã", "14/12": usa o leitor de data com uma hora qualquer
    const t = lerQuando(`${texto} 12:00`, agora())
    return t ? diaLocal(t) : null
  }
  function agendaDoDia (texto = 'hoje') {
    const dia = quandoDia(texto)
    if (!dia) return { ok: false, texto: `Não entendi o dia "${texto}".` }
    const { lista, agendamentos } = doDia(dia)
    const nomeDia = dia === diaLocal(agora()) ? 'hoje' : texto
    const frase = lista.length
      ? `${lista.length === 1 ? '1 horário' : `${lista.length} horários`} ${nomeDia}: ${lista.map(linha).join('; ')}.`
      : `Nenhum horário ${nomeDia}.`
    return { ok: true, texto: frase, dia, agendamentos }
  }
  function proximos (dias = 7) {
    const lista = banco.agendamentosEntre(agora(), agora() + dias * 24 * HORA)
    const texto = lista.length
      ? `${lista.length === 1 ? '1 horário' : `${lista.length} horários`} nos próximos ${dias} dias: ` + lista.map(a => `${quandoFalado(a.inicio)}, ${a.nome}${a.situacao === 'confirmado' ? ', confirmado' : ''}`).join('; ') + '.'
      : `Nenhum horário nos próximos ${dias} dias.`
    return { ok: true, texto, agendamentos: lista.map(a => ({ id: a.id, nome: a.nome, servico: a.servico, inicio: a.inicio, situacao: a.situacao })) }
  }

  // ---------- lembretes ----------
  async function verificarLembretes () {
    const horas = Number(banco.ajuste('lembrete_horas')) || 0
    if (!horas) return 0
    const t = agora()
    const h = Number(horaLocal(t).slice(0, 2))
    let enviados = 0
    for (const a of banco.agendamentosParaLembrar(t, t + horas * HORA)) {
      // de madrugada espera amanhecer, a não ser que o horário esteja perto
      if ((h < 8 || h >= 21) && a.inicio - t > 4 * HORA) continue
      banco.atualizarAgendamento(a.id, { lembrete_enviado: t }, t)
      try {
        await dizer(a.cliente_jid, 'lembrete_consulta', { quando: quandoFalado(a.inicio), servico: a.servico || '' })
        enviados++
      } catch (e) {
        banco.atualizarAgendamento(a.id, { lembrete_enviado: null }, t)
        log.warn?.({ err: e, agendamento: a.id }, 'lembrete não saiu')
      }
    }
    return enviados
  }

  // ---------- lista de espera ----------
  function entrarNaEspera ({ jid, nome, dia, servico }) {
    const pessoa = achar({ jid, nome })
    if (!pessoa.ok) return pessoa
    let d = null
    if (dia) {
      d = quandoDia(dia)
      if (!d) return { ok: false, texto: `Não entendi o dia "${dia}".` }
    }
    const jaTem = banco.esperas().find(e => e.cliente_jid === pessoa.jid && (e.dia || '') === (d || ''))
    if (jaTem) return { ok: false, texto: `${pessoa.nome} já está na lista de espera${d ? ' para esse dia' : ''}.` }
    const id = banco.criarEspera({ cliente_jid: pessoa.jid, nome: pessoa.nome, dia: d, servico }, agora())
    return { ok: true, id, texto: `${pessoa.nome} entrou na lista de espera${d ? ` para ${d.split('-').reverse().join('/')}` : ', para qualquer dia'}.` }
  }
  function sairDaEspera (id) {
    const e = banco.espera(id)
    if (!e || ['atendido', 'desistiu'].includes(e.situacao)) return { ok: false, texto: `Não achei esse item na lista de espera.` }
    banco.atualizarEspera(id, { situacao: 'desistiu' })
    return { ok: true, texto: `${e.nome} saiu da lista de espera.` }
  }
  function listaDeEspera () {
    const l = banco.esperas()
    return {
      ok: true,
      texto: l.length ? `${l.length === 1 ? '1 pessoa' : `${l.length} pessoas`} na lista de espera: ${l.map(e => `${e.nome}${e.dia ? `, dia ${e.dia.split('-').reverse().join('/')}` : ', qualquer dia'}${e.situacao === 'oferecido' ? ', com oferta enviada' : ''}`).join('; ')}.` : 'Ninguém na lista de espera.',
      espera: l.map(e => ({ id: e.id, nome: e.nome, dia: e.dia, situacao: e.situacao }))
    }
  }

  function candidatosDaVaga (vaga) {
    const dia = diaLocal(vaga.inicio)
    return banco.esperas(['aguardando']).filter(e => e.cliente_jid !== vaga.cliente_jid && (!e.dia || e.dia === dia))
  }
  // Horários cancelados que ainda estão livres e têm gente esperando.
  function vagas () {
    const lista = banco.canceladosAFrente(agora())
      .filter(v => !conflito(v.inicio, v.duracao))
      .map(v => ({ v, c: candidatosDaVaga(v) }))
      .filter(x => x.c.length)
    return {
      ok: true,
      texto: lista.length ? lista.map(({ v, c }) => `Vaga ${v.id}, ${quandoFalado(v.inicio)}. Esperando: ${c.map(e => `${e.nome} (número ${e.id})`).join(', ')}.`).join(' ') : 'Nenhum horário livre com gente esperando.',
      vagas: lista.map(({ v, c }) => ({ id: v.id, inicio: v.inicio, candidatos: c.map(e => ({ id: e.id, nome: e.nome })) }))
    }
  }

  // Você aprovou: manda a oferta. Sem `esperaId`, vai para o primeiro da fila.
  async function oferecer (vagaId, esperaId) {
    const v = banco.agendamento(vagaId)
    if (!v || v.situacao !== 'cancelado') return { ok: false, texto: `O horário ${vagaId} não está vago.` }
    if (v.inicio <= agora()) return { ok: false, texto: 'Esse horário já passou.' }
    if (conflito(v.inicio, v.duracao)) return { ok: false, texto: 'Esse horário já foi ocupado.' }
    const cand = candidatosDaVaga(v)
    const e = esperaId ? cand.find(x => x.id === Number(esperaId)) : cand[0]
    if (!e) return { ok: false, texto: esperaId ? 'Essa pessoa não está esperando por esse horário.' : 'Ninguém na lista de espera serve para esse horário.' }
    banco.atualizarEspera(e.id, { situacao: 'oferecido', vaga_id: v.id, oferecido_em: agora() })
    await dizer(e.cliente_jid, 'vaga_oferta', { quando: quandoFalado(v.inicio), servico: v.servico || '' })
    return { ok: true, texto: `Oferta enviada para ${e.nome}: ${quandoFalado(v.inicio)}. Vale por 12 horas.` }
  }

  // ---------- respostas dos clientes (1 ou 2) ----------
  // Devolve true se a mensagem era resposta a um lembrete ou a uma oferta (e já foi tratada).
  async function respostaDoCliente (jid, msg, estadoEm = 0) {
    if (msg.tipo !== 'texto') return false
    const s = normalizarComando(msg.texto)
    const sim = CONFIRMA.has(s)
    const nao = CANCELA.has(s)
    if (!sim && !nao) return false
    const t = agora()
    const oferta = banco.ofertaAberta(jid)
    const lembrete = banco.lembreteAberto(jid, t)
    const ofertaViva = oferta && t - oferta.oferecido_em < OFERTA_VALE && banco.agendamento(oferta.vaga_id)?.inicio > t
    const lembreteVivo = lembrete && lembrete.lembrete_enviado > 0
    if (!ofertaViva && !lembreteVivo) return false
    // as duas coisas abertas: vale a que foi enviada por último
    const usarOferta = ofertaViva && (!lembreteVivo || oferta.oferecido_em > lembrete.lembrete_enviado)
    // Se a pessoa começou o menu depois do aviso, o "1" ou "2" é resposta ao menu, não ao aviso.
    if (estadoEm > (usarOferta ? oferta.oferecido_em : lembrete.lembrete_enviado)) return false

    if (usarOferta) {
      const v = banco.agendamento(oferta.vaga_id)
      if (sim) {
        if (v.situacao !== 'cancelado' || conflito(v.inicio, v.duracao)) {
          banco.atualizarEspera(oferta.id, { situacao: 'aguardando', vaga_id: null })
          await dizer(jid, 'vaga_perdida')
          return true
        }
        const id = banco.criarAgendamento({ cliente_jid: jid, nome: oferta.nome, servico: oferta.servico || v.servico, inicio: v.inicio, duracao: v.duracao, situacao: 'confirmado', lembrete_enviado: 0 }, t)
        banco.atualizarEspera(oferta.id, { situacao: 'atendido' })
        await dizer(jid, 'vaga_aceita', { quando: quandoFalado(v.inicio) })
        avisoApp('Horário preenchido', `${oferta.nome} ficou com o horário de ${quandoFalado(v.inicio)}. Já está confirmado na agenda.`, { tipo: 'agenda', agendamento: id })
      } else {
        banco.atualizarEspera(oferta.id, { situacao: 'aguardando', vaga_id: null })
        await dizer(jid, 'vaga_recusada')
        const outros = candidatosDaVaga(v).filter(e => e.id !== oferta.id)
        avisoApp('Oferta recusada', `${oferta.nome} deixou passar o horário de ${quandoFalado(v.inicio)}.${outros.length ? ` Ainda esperam: ${outros.map(e => e.nome).join(', ')}.` : ''}`, { tipo: 'agenda', agendamento: v.id })
      }
      return true
    }

    if (sim) {
      banco.atualizarAgendamento(lembrete.id, { situacao: 'confirmado' }, t)
      await dizer(jid, 'consulta_confirmada', { quando: quandoFalado(lembrete.inicio) })
      avisoApp('Horário confirmado', `${lembrete.nome} confirmou ${quandoFalado(lembrete.inicio)}.`, { tipo: 'agenda', agendamento: lembrete.id })
    } else {
      await cancelar(lembrete.id, 'cliente')
      await dizer(jid, 'consulta_cancelada')
    }
    return true
  }

  return {
    marcar, cancelar, agendaDoDia, proximos, verificarLembretes, respostaDoCliente,
    entrarNaEspera, sairDaEspera, listaDeEspera, vagas, oferecer
  }
}

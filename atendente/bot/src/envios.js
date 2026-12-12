// Envios programados: mensagens que saem sozinhas para quem se inscreveu (carta do dia, previsão da semana
// por signo, mensagem do dia). Cada lista tem horário, dias da semana e uma fonte de textos:
//   fila            os textos saem na ordem, cada um uma vez (bom para previsões escritas com antecedência)
//   sorteio         um texto sorteado por dia, o mesmo para todos (carta do dia)
//   sorteio_pessoa  cada pessoa recebe um texto sorteado só para ela
// Listas por signo: cada pessoa recebe o texto do seu signo (os textos têm o signo marcado).
// Só recebe quem pediu (pelo menu) e quem responde "sair" para de receber.
import { avisoApp, preencher, diaLocal, diaSemanaLocal, horaLocal, dataExtensa } from './util.js'

const MINUTO = 60 * 1000
const DIAS = ['domingo', 'segunda-feira', 'terça-feira', 'quarta-feira', 'quinta-feira', 'sexta-feira', 'sábado']
const DIAS_PLURAL = ['domingos', 'segundas', 'terças', 'quartas', 'quintas', 'sextas', 'sábados']
// Quanto tempo depois do horário ainda vale enviar (o celular pode ter ficado desligado).
const ATRASO_MAXIMO = 3 * 60 * MINUTO

export function diasDe (lista) {
  return [...new Set(String(lista.dias || '').split('').map(Number).filter(n => n >= 0 && n <= 6))].sort()
}

// "todo dia às 08:00", "toda segunda-feira às 09:00", "às segundas, quartas e sextas, às 07:30"
export function quandoTexto (lista) {
  const d = diasDe(lista)
  const hora = `às ${lista.horario}`
  if (d.length === 7 || d.length === 0) return `todo dia ${hora}`
  if (d.length === 1) return `${d[0] === 0 || d[0] === 6 ? 'todo' : 'toda'} ${DIAS[d[0]]} ${hora}`
  if (d.join('') === '12345') return `de segunda a sexta ${hora}`
  const nomes = d.map(n => DIAS_PLURAL[n])
  return `às ${nomes.slice(0, -1).join(', ')} e ${nomes.at(-1)}, ${hora}`
}

function minutos (hhmm) {
  const m = /^(\d{1,2}):(\d{2})$/.exec(hhmm || '')
  return m ? Number(m[1]) * 60 + Number(m[2]) : null
}

/**
 * @param {object} o
 * @param {ReturnType<import('./db.js').abrirBanco>} o.banco
 * @param {{enviarTexto, enviarTextoMago}} o.envio
 */
export function criarEnvios ({ banco, envio, aoVerificar = () => {}, agora = () => Date.now(), log = console, pausa = () => 3000 + Math.random() * 5000 }) {
  let rodando = false
  const esperar = (ms) => new Promise(r => setTimeout(r, ms))

  // Escolhe os textos de um envio. Devolve { porSigno: Map(signo|'' -> conteudo) } ou um sorteador por pessoa.
  function escolher (lista, signo) {
    const todos = banco.conteudos(lista.id).filter(c => !lista.por_signo || c.signo === signo)
    if (!todos.length) return null
    if (lista.modo === 'fila') return todos.find(c => !c.usado_em) || null
    // sorteio: evita os que saíram há pouco (a metade mais recente)
    const ordenados = [...todos].sort((a, b) => (a.usado_em || 0) - (b.usado_em || 0))
    const candidatos = ordenados.slice(0, Math.max(1, Math.ceil(ordenados.length / 2)))
    return candidatos[Math.floor(Math.random() * candidatos.length)]
  }

  function montarMensagem (lista, conteudo, inscricao) {
    return preencher(lista.modelo || '{conteudo}', {
      conteudo: conteudo.texto,
      lista: lista.nome,
      signo: inscricao?.signo || conteudo.signo || '',
      data: dataExtensa(agora()),
      nome: (inscricao?.nome_whatsapp || '').split(' ')[0] || '',
      sair: (banco.ajuste('palavra_sair') || 'sair').toUpperCase(),
      atendente: banco.ajuste('nome_atendente')
    }).trim()
  }

  /**
   * Envia uma lista agora. teste: manda só para você (a conversa consigo mesmo ou o número de aviso),
   * sem marcar os textos como usados.
   * Devolve { enviados, falhas, semTexto: [signos ou ''], restantes } e uma frase.
   */
  async function enviarLista (id, { teste = false } = {}) {
    const lista = banco.lista(id)
    if (!lista) return { ok: false, texto: 'Lista não encontrada.' }
    const inscritos = teste ? [{ jid: null, signo: lista.por_signo ? (banco.conteudos(id).find(c => c.signo)?.signo || 'Áries') : null }] : banco.inscritos(id)
    const grupos = new Map()
    for (const i of inscritos) {
      const chave = lista.por_signo ? (i.signo || '') : ''
      if (!grupos.has(chave)) grupos.set(chave, [])
      grupos.get(chave).push(i)
    }
    let enviados = 0
    let falhas = 0
    const semTexto = []
    for (const [signo, pessoas] of grupos) {
      const individual = lista.modo === 'sorteio_pessoa'
      const comum = individual ? null : escolher(lista, signo)
      if (!individual && !comum) { semTexto.push(signo); continue }
      for (const pessoa of pessoas) {
        const c = individual ? escolher(lista, signo) : comum
        if (!c) { semTexto.push(signo); break }
        const texto = montarMensagem(lista, c, pessoa)
        try {
          if (teste) await envio.enviarTextoMago(`Teste de ${lista.nome}:\n\n${texto}`)
          else await envio.enviarTexto(pessoa.jid, texto)
          enviados++
          if (individual && !teste) banco.usarConteudo(c.id, agora())
        } catch (e) {
          falhas++
          log.warn({ err: e, lista: lista.id }, 'envio falhou')
        }
        if (!teste && pessoas.length > 1) await esperar(pausa())
      }
      if (!teste && comum) banco.usarConteudo(comum.id, agora())
    }
    const restantes = lista.modo === 'fila' ? banco.conteudos(id).filter(c => !c.usado_em).length : null
    const partes = [teste ? `Teste de ${lista.nome} enviado para você.` : `${lista.nome}: ${enviados} ${enviados === 1 ? 'mensagem enviada' : 'mensagens enviadas'}.`]
    if (falhas) partes.push(`${falhas} não ${falhas === 1 ? 'foi' : 'foram'} por falha na conexão.`)
    if (semTexto.length) {
      const quais = semTexto.filter(Boolean)
      partes.push(quais.length ? `Faltou texto para ${quais.join(', ')}.` : 'Faltou texto: a lista está sem mensagens para enviar.')
    }
    if (!teste && !inscritos.length) partes.push('Ninguém inscrito ainda.')
    return { ok: !falhas && !semTexto.length, enviados, falhas, semTexto, restantes, texto: partes.join(' ') }
  }

  // De minuto em minuto: envia as listas cujo horário chegou hoje.
  async function verificar () {
    if (rodando) return
    rodando = true
    try {
      try { await aoVerificar() } catch (e) { log.error({ err: e }, 'falha no resumo do dia ou nos lembretes') }
      const t = agora()
      const hoje = diaLocal(t)
      const dia = diaSemanaLocal(t)
      const agoraMin = minutos(horaLocal(t))
      for (const lista of banco.listas()) {
        if (!lista.ativa || lista.ultimo_dia === hoje || !diasDe(lista).includes(dia)) continue
        const alvo = minutos(lista.horario)
        if (alvo == null || agoraMin < alvo || (agoraMin - alvo) * MINUTO > ATRASO_MAXIMO) continue
        banco.marcarListaEnviada(lista.id, hoje)
        const r = await enviarLista(lista.id)
        log.info({ lista: lista.nome, enviados: r.enviados, falhas: r.falhas }, 'envio programado')
        // Você só ouve quando precisa fazer algo: faltou texto, falhou, ou a fila está acabando.
        const avisos = []
        if (!r.ok && (r.semTexto.length || r.falhas)) avisos.push(r.texto)
        else if (r.restantes != null && r.restantes <= 2 && r.enviados) {
          avisos.push(`${lista.nome}: ${r.restantes === 0 ? 'acabaram os textos da fila' : `só ${r.restantes === 1 ? 'resta 1 texto' : `restam ${r.restantes} textos`} na fila`}. Escreva mais no painel, em Envios.`)
        }
        if (avisos.length) {
          avisoApp('Envios programados', avisos.join(' '), { tipo: 'envios' })
          try { await envio.enviarTextoMago(avisos.join(' ')) } catch { /* sem conexão: fica no registro */ }
        }
      }
    } catch (e) {
      log.error({ err: e }, 'falha nos envios programados')
    } finally {
      rodando = false
    }
  }

  let relogio = null
  return {
    enviarLista,
    verificar,
    avisar: (texto) => envio.enviarTextoMago(texto).catch(() => {}),
    ligar () { if (!relogio) relogio = setInterval(verificar, MINUTO) },
    desligar () { clearInterval(relogio); relogio = null }
  }
}

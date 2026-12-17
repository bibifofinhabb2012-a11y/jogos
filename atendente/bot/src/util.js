// Funções pequenas usadas em várias partes: texto, dinheiro e datas.

// O fuso vem de FUSO (o app do celular passa o do aparelho); sem ele, o de Brasília.
export const TIMEZONE = process.env.FUSO || 'America/Sao_Paulo'

const MESES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho',
  'agosto', 'setembro', 'outubro', 'novembro', 'dezembro']
const MESES_CURTOS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']

export function semAcento (s) {
  return String(s).normalize('NFD').replace(/[̀-ͯ]/g, '')
}

// Troca {chave} pelo valor. Chaves desconhecidas ficam como estão, para o erro aparecer no teste.
export function preencher (modelo, vars) {
  return String(modelo).replace(/\{(\w+)\}/g, (m, k) => (k in vars && vars[k] != null ? String(vars[k]) : m))
}

// Para o cliente: "R$ 130" ou "R$ 130,50".
export function brl (centavos) {
  const reais = Math.floor(centavos / 100)
  const cent = centavos % 100
  const milhar = reais.toLocaleString('pt-BR')
  return cent ? `R$ ${milhar},${String(cent).padStart(2, '0')}` : `R$ ${milhar}`
}

// Para o Mago ouvir no TalkBack: "130 reais", "130 reais e 50 centavos", "1 real".
export function reaisFalado (centavos) {
  const reais = Math.floor(centavos / 100)
  const cent = centavos % 100
  let s = reais === 1 ? '1 real' : `${reais} reais`
  if (cent) s += ` e ${cent} ${cent === 1 ? 'centavo' : 'centavos'}`
  if (reais === 0 && cent) s = `${cent} centavos`
  return s
}

// "130", "130,50", "R$ 1.300,00", "200 reais" -> centavos. Retorna null se não entender.
export function lerValor (texto) {
  const s = String(texto).replace(/r\$|reais|real/gi, '').trim()
  const m = s.match(/^(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?$/)
  if (!m) return null
  const reais = parseInt(m[1].replace(/\./g, ''), 10)
  const cent = m[2] ? parseInt(m[2].padEnd(2, '0'), 10) : 0
  const total = reais * 100 + cent
  return total > 0 ? total : null
}

function partesData (ts) {
  const p = new Intl.DateTimeFormat('en-CA', {
    timeZone: TIMEZONE, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
  }).formatToParts(new Date(ts))
  const o = {}
  for (const x of p) o[x.type] = x.value
  return o
}

// "2026-10-31" no fuso de São Paulo, para saber se um pedido é "de hoje".
export function diaLocal (ts) {
  const o = partesData(ts)
  return `${o.year}-${o.month}-${o.day}`
}

// Hora local (dia e hora no fuso do atendimento) -> instante em milissegundos.
export function tsLocal (a, m, d, hh = 0, mm = 0) {
  const alvo = Date.UTC(a, m - 1, d, hh, mm)
  let t = alvo
  for (let i = 0; i < 2; i++) {
    const o = partesData(t)
    t += alvo - Date.UTC(+o.year, +o.month - 1, +o.day, +o.hour, +o.minute)
  }
  return t
}

const DIAS_SEMANA = ['domingo', 'segunda-feira', 'terça-feira', 'quarta-feira', 'quinta-feira', 'sexta-feira', 'sábado']
// "segunda-feira, 14 de dezembro, às 15:00" (para falar).
export function quandoFalado (ts) {
  const o = partesData(ts)
  const dia = diaSemanaLocal(ts)
  return `${DIAS_SEMANA[dia]}, ${Number(o.day)} de ${MESES[Number(o.month) - 1]}, às ${o.hour}:${o.minute}`
}

// Entende "14/12 15:00", "14/12/2026 às 15h30", "amanhã 9h", "hoje às 16:00", "segunda 14h", "2026-12-14 15:00".
// Devolve o instante ou null. Sem data só com hora, vale hoje se ainda não passou, senão amanhã.
export function lerQuando (texto, agora = Date.now()) {
  const bruto = String(texto || '').replace(/(\d)h(\d)/g, '$1:$2')
  let s = ' ' + normalizarComando(bruto) + ' '
  const hoje = diaLocal(agora).split('-').map(Number)
  const somar = (n) => { const d = new Date(Date.UTC(hoje[0], hoje[1] - 1, hoje[2] + n)); return [d.getUTCFullYear(), d.getUTCMonth() + 1, d.getUTCDate()] }
  let data = null
  let m
  if ((m = /(\d{4})-(\d{1,2})-(\d{1,2})/.exec(bruto))) { data = [+m[1], +m[2], +m[3]]; s = ' ' + normalizarComando(bruto.replace(m[0], ' ')) + ' ' }
  else if ((m = /(\d{1,2})\/(\d{1,2})(?:\/(\d{2,4}))?/.exec(bruto))) {
    let ano = m[3] ? +m[3] : hoje[0]
    if (ano < 100) ano += 2000
    data = [ano, +m[2], +m[1]]
    s = ' ' + normalizarComando(bruto.replace(m[0], ' ')) + ' '
    if (!m[3] && tsLocal(data[0], data[1], data[2], 23, 59) < agora) data[0]++
  } else if (/ depois de amanha /.test(s)) { data = somar(2); s = s.replace(' depois de amanha ', ' ') }
  else if (/ amanha /.test(s)) { data = somar(1); s = s.replace(' amanha ', ' ') }
  else if (/ hoje /.test(s)) { data = somar(0); s = s.replace(' hoje ', ' ') }
  else {
    const nomes = ['domingo', 'segunda', 'terca', 'quarta', 'quinta', 'sexta', 'sabado']
    const k = nomes.findIndex(n => s.includes(' ' + n))
    if (k >= 0) {
      const hojeDow = new Date(Date.UTC(hoje[0], hoje[1] - 1, hoje[2])).getUTCDay()
      data = somar(((k - hojeDow + 6) % 7) + 1)
      s = s.replace(new RegExp(' ' + nomes[k] + '( feira)? '), ' ')
    }
  }
  const h = /(\d{1,2})(?: (\d{2}))?(?= |$)/.exec(s.replace(/(\d{1,2}) ?(?:h|horas?)(?= |$)/g, '$1 '))
  if (!h) return null
  const hh = +h[1]
  const mm = h[2] ? +h[2] : 0
  if (hh > 23 || mm > 59) return null
  if (!data) {
    // só hora: palavras como "ontem" ou "semana que vem" não são entendidas, melhor recusar do que marcar errado
    const sobra = s.replace(/(\d{1,2})(?: (\d{2}))?(?= |$)/, ' ').replace(/ (as|a|ao|para|de|da|no|na|dia|hora|horas|h|em|ate) /g, ' ').trim()
    if (/[a-z]/.test(sobra)) return null
    const t = tsLocal(hoje[0], hoje[1], hoje[2], hh, mm)
    data = t > agora ? hoje : somar(1)
  }
  if (data[1] < 1 || data[1] > 12 || data[2] < 1 || data[2] > 31) return null
  return tsLocal(data[0], data[1], data[2], hh, mm)
}

export function dataHoraCurta (ts) {
  const o = partesData(ts)
  return `${o.day}/${o.month}/${o.year} às ${o.hour}:${o.minute}`
}

// Data de nascimento escrita pelo cliente -> "1990-05-03", ou null.
// Aceita 03/05/1990, 3-5-90, 03051990, "3 de maio de 1990", "3 mai 1990".
export function lerNascimento (texto, agora = Date.now()) {
  const s = semAcento(String(texto).toLowerCase()).replace(/[º°ª]/g, '').replace(/\s+/g, ' ').trim()
  let d, m, a, r
  if ((r = s.match(/^(\d{1,2}) ?[/\-. ] ?(\d{1,2}) ?[/\-. ] ?(\d{2}|\d{4})$/))) {
    [d, m, a] = [r[1], r[2], r[3]].map(Number)
    if (r[3].length === 2) a = doisDigitos(a, agora)
  } else if ((r = s.match(/^(\d{2})(\d{2})(\d{4})$/))) {
    [d, m, a] = [r[1], r[2], r[3]].map(Number)
  } else if ((r = s.match(/^(\d{1,2}) (?:de )?([a-z]+)\.? (?:de )?(\d{2}|\d{4})$/))) {
    d = Number(r[1])
    m = MESES_CURTOS.indexOf(r[2].slice(0, 3)) + 1
    a = Number(r[3])
    if (r[3].length === 2) a = doisDigitos(a, agora)
    if (!m) return null
  } else {
    return null
  }
  const dt = new Date(Date.UTC(a, m - 1, d))
  if (dt.getUTCFullYear() !== a || dt.getUTCMonth() !== m - 1 || dt.getUTCDate() !== d) return null
  if (a < 1900 || dt.getTime() > agora) return null
  return `${a}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`
}

function doisDigitos (a, agora) {
  const atual = Number(diaLocal(agora).slice(2, 4))
  return a <= atual ? 2000 + a : 1900 + a
}

export function nascimentoExtenso (iso) {
  const [a, m, d] = iso.split('-').map(Number)
  return `${d} de ${MESES[m - 1]} de ${a}`
}

export function nascimentoCurto (iso) {
  const [a, m, d] = iso.split('-')
  return `${d}/${m}/${a}`
}

// Normaliza o que o Mago escreve ou dita: minúsculas, sem acento, sem pontuação (mantém vírgula entre números).
export function normalizarComando (texto) {
  return semAcento(String(texto).toLowerCase())
    .replace(/(\d)\.(?=\d{3}\b)/g, '$1')
    .replace(/(\d),(\d)/g, '$1§$2')
    .replace(/r\$/g, ' ')
    .replace(/[^a-z0-9§ ]+/g, ' ')
    .replace(/§/g, ',')
    .replace(/\s+/g, ' ')
    .trim()
}

export function soDigitos (s) {
  return String(s || '').replace(/\D/g, '')
}

// Número digitado no painel -> só dígitos com DDI. "51 99999-0000" -> "5551999990000".
export function normalizarTelefone (s) {
  let d = soDigitos(s)
  if (d.length === 10 || d.length === 11) d = '55' + d
  return d
}

// Números brasileiros de celular aparecem com e sem o 9 depois do DDD. Retorna as duas formas.
export function variantesTelefone (d) {
  d = soDigitos(d)
  const v = [d]
  if (d.startsWith('55') && d.length === 13 && d[4] === '9') v.push(d.slice(0, 4) + d.slice(5))
  if (d.startsWith('55') && d.length === 12) v.push(d.slice(0, 4) + '9' + d.slice(4))
  return v
}

export function telefoneDoJid (jid) {
  if (!jid || !jid.endsWith('@s.whatsapp.net')) return ''
  return jid.split('@')[0].split(':')[0]
}

// Dia da semana (0 = domingo) e hora "HH:MM" no fuso do atendimento.
export function diaSemanaLocal (ts) {
  const [a, m, d] = diaLocal(ts).split('-').map(Number)
  return new Date(Date.UTC(a, m - 1, d)).getUTCDay()
}
export function horaLocal (ts) {
  const o = partesData(ts)
  return `${o.hour}:${o.minute}`
}
export function dataExtensa (ts) {
  const [a, m, d] = diaLocal(ts).split('-').map(Number)
  return `${d} de ${MESES[m - 1]} de ${a}`
}

export const SIGNOS = ['Áries', 'Touro', 'Gêmeos', 'Câncer', 'Leão', 'Virgem', 'Libra', 'Escorpião', 'Sagitário', 'Capricórnio', 'Aquário', 'Peixes']
// Começo de cada signo (mês, dia), na ordem de SIGNOS.
const INICIO_SIGNO = [[3, 21], [4, 20], [5, 21], [6, 21], [7, 23], [8, 23], [9, 23], [10, 23], [11, 22], [12, 22], [1, 20], [2, 19]]

// "1990-05-03" -> "Touro"
export function signoDe (iso) {
  const [, m, d] = iso.split('-').map(Number)
  const v = m * 100 + d
  let achado = 'Capricórnio'
  INICIO_SIGNO.forEach(([mm, dd], i) => { if (i < 10 && v >= mm * 100 + dd) achado = SIGNOS[i] })
  if (v >= 120 && v < 219) achado = 'Aquário'
  if (v >= 219 && v < 321) achado = 'Peixes'
  return achado
}

// O que o cliente escreveu -> nome do signo: número da lista, nome (com ou sem acento) ou data de nascimento.
export function lerSigno (texto, agora = Date.now()) {
  const s = semAcento(String(texto).toLowerCase()).replace(/[^a-z0-9/ .-]/g, ' ').replace(/\s+/g, ' ').trim()
  if (/^\d{1,2}$/.test(s)) return SIGNOS[Number(s) - 1] || null
  const nome = SIGNOS.find(n => s === semAcento(n.toLowerCase()) || s.split(' ').includes(semAcento(n.toLowerCase())))
  if (nome) return nome
  const iso = lerNascimento(texto, agora)
  return iso ? signoDe(iso) : null
}

// Aviso para o app do Android (pedido novo, comprovante, WhatsApp desconectado). O app lê a saída do programa
// e transforma as linhas "@@aviso {json}" em notificação; o Lançador pode falar essas notificações.
// Fora do app (computador, testes) não faz nada.
export function avisoApp (titulo, texto, extra = {}) {
  if (process.env.AVISOS_APP !== '1') return
  try {
    process.stdout.write('@@aviso ' + JSON.stringify({ titulo, texto: String(texto || '').slice(0, 1500), ...extra }) + '\n')
  } catch { /* sem saída: nada */ }
}

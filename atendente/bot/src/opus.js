// Transforma o WAV (PCM 16 bits, que a Ágata manda do Lançador) numa nota de voz OGG/Opus 48 kHz mono — o formato
// que o WhatsApp toca. Feito aqui, no Node, com opusscript (Opus puro em JS), porque o codificador do Android variava
// por aparelho e gerava um OGG que o WhatsApp mostrava mas não tocava. Validado fora do celular com ffprobe/ffmpeg.
import OpusScript from 'opusscript'

// CRC32 do Ogg (polinômio 0x04c11db7, sem reflexão, init 0).
const TAB = (() => {
  const t = new Uint32Array(256)
  for (let i = 0; i < 256; i++) {
    let r = i << 24
    for (let j = 0; j < 8; j++) r = (r & 0x80000000) ? ((r << 1) ^ 0x04c11db7) : (r << 1)
    t[i] = r >>> 0
  }
  return t
})()
function crc32 (buf) {
  let c = 0
  for (let i = 0; i < buf.length; i++) c = ((c << 8) ^ TAB[((c >>> 24) ^ buf[i]) & 0xff]) >>> 0
  return c >>> 0
}

const u32 = (n) => { const b = Buffer.alloc(4); b.writeUInt32LE(n >>> 0, 0); return b }

export function ehWav (buf) {
  return Buffer.isBuffer(buf) && buf.length > 12 &&
    buf.toString('ascii', 0, 4) === 'RIFF' && buf.toString('ascii', 8, 12) === 'WAVE'
}
export function ehOgg (buf) {
  return Buffer.isBuffer(buf) && buf.length > 4 && buf.toString('ascii', 0, 4) === 'OggS'
}

// Reamostragem linear simples para 48 kHz.
function reamostrar (pcm, de, para) {
  if (de === para) return pcm
  const n = pcm.length / 2
  const m = Math.max(1, Math.round(n * para / de))
  const out = Buffer.alloc(m * 2)
  for (let i = 0; i < m; i++) {
    const pos = i * de / para
    const i0 = Math.floor(pos)
    const fr = pos - i0
    const a = i0 < n ? pcm.readInt16LE(i0 * 2) : 0
    const b = (i0 + 1) < n ? pcm.readInt16LE((i0 + 1) * 2) : a
    out.writeInt16LE(Math.max(-32768, Math.min(32767, Math.round(a + (b - a) * fr))), i * 2)
  }
  return out
}

// Lê o WAV (PCM 16 bits mono/estéreo) e devolve { pcm (mono), taxa }.
function lerWav (wav) {
  if (!ehWav(wav)) throw new Error('não é WAV')
  let pos = 12, taxa = 48000, canais = 1, bits = 16, dataOff = -1, dataLen = 0
  while (pos + 8 <= wav.length) {
    const id = wav.toString('ascii', pos, pos + 4)
    const tam = wav.readUInt32LE(pos + 4)
    if (id === 'fmt ') { canais = wav.readUInt16LE(pos + 10); taxa = wav.readUInt32LE(pos + 12); bits = wav.readUInt16LE(pos + 22) }
    else if (id === 'data') { dataOff = pos + 8; dataLen = Math.min(tam, wav.length - dataOff); break }
    pos += 8 + tam + (tam & 1)
  }
  if (dataOff < 0) throw new Error('WAV sem data')
  if (bits !== 16) throw new Error('WAV precisa ser PCM de 16 bits')
  let pcm = wav.subarray(dataOff, dataOff + dataLen)
  if (canais === 2) {
    const n = pcm.length >> 2; const mono = Buffer.alloc(n * 2)
    for (let i = 0; i < n; i++) mono.writeInt16LE((pcm.readInt16LE(i * 4) + pcm.readInt16LE(i * 4 + 2)) >> 1, i * 2)
    pcm = mono
  }
  return { pcm, taxa }
}

// Monta as páginas OGG (uma função para numerar e calcular o CRC de cada página).
function fabricaDePaginas (serial) {
  let seq = 0
  const saidas = []
  function pagina (tipo, granulo, pacotes) {
    const lacing = []
    for (const p of pacotes) {
      let n = p.length
      while (n >= 255) { lacing.push(255); n -= 255 }
      lacing.push(n)
    }
    const dados = Buffer.concat(pacotes)
    const cab = Buffer.alloc(27 + lacing.length)
    cab.write('OggS', 0, 'ascii')
    cab.writeUInt8(0, 4)
    cab.writeUInt8(tipo, 5) // 0x02 BOS, 0x04 EOS, 0 no meio
    cab.writeUInt32LE(granulo >>> 0, 6)
    cab.writeUInt32LE(Math.floor(granulo / 0x100000000) >>> 0, 10)
    cab.writeUInt32LE(serial >>> 0, 14)
    cab.writeUInt32LE(seq >>> 0, 18)
    cab.writeUInt32LE(0, 22) // CRC (preenchido abaixo)
    cab.writeUInt8(lacing.length, 26)
    for (let i = 0; i < lacing.length; i++) cab.writeUInt8(lacing[i], 27 + i)
    const pg = Buffer.concat([cab, dados])
    pg.writeUInt32LE(crc32(pg), 22)
    seq++
    saidas.push(pg)
  }
  return { pagina, saidas }
}

const QUADRO = 960 // 20 ms a 48 kHz
const PRESKIP = 3840 // 80 ms de silêncio no começo; o decodificador descarta exatamente isto (sem perder voz)

export function wavParaOggOpus (wav, { bitrate = 24000 } = {}) {
  let { pcm, taxa } = lerWav(wav)
  pcm = reamostrar(pcm, taxa, 48000)
  pcm = Buffer.concat([Buffer.alloc(PRESKIP * 2), pcm]) // silêncio do pré-skip
  const resto = pcm.length % (QUADRO * 2)
  if (resto) pcm = Buffer.concat([pcm, Buffer.alloc(QUADRO * 2 - resto)]) // completa o último quadro

  const enc = new OpusScript(48000, 1, OpusScript.Application.AUDIO)
  try { enc.setBitrate(bitrate) } catch { /* mantém o padrão */ }
  const pacotes = []
  try {
    for (let off = 0; off + QUADRO * 2 <= pcm.length; off += QUADRO * 2) {
      pacotes.push(Buffer.from(enc.encode(pcm.subarray(off, off + QUADRO * 2), QUADRO)))
    }
  } finally {
    try { enc.delete() } catch { /* ok */ }
  }
  if (!pacotes.length) throw new Error('não gerei nenhum quadro de áudio')

  const serial = (Math.random() * 0xffffffff) >>> 0
  const { pagina, saidas } = fabricaDePaginas(serial)

  const head = Buffer.alloc(19)
  head.write('OpusHead', 0, 'ascii')
  head.writeUInt8(1, 8) // versão
  head.writeUInt8(1, 9) // canais
  head.writeUInt16LE(PRESKIP, 10)
  head.writeUInt32LE(48000, 12)
  head.writeUInt16LE(0, 16)
  head.writeUInt8(0, 18)
  pagina(0x02, 0, [head])

  const vendor = Buffer.from('atendente', 'utf8')
  pagina(0x00, 0, [Buffer.concat([Buffer.from('OpusTags', 'ascii'), u32(vendor.length), vendor, u32(0)])])

  let amostras = 0
  let grupo = []
  for (let i = 0; i < pacotes.length; i++) {
    grupo.push(pacotes[i])
    amostras += QUADRO
    const ultimo = i === pacotes.length - 1
    if (grupo.length >= 50 || ultimo) { pagina(ultimo ? 0x04 : 0x00, PRESKIP + amostras, grupo); grupo = [] }
  }
  return Buffer.concat(saidas)
}

// Quantos segundos de voz (sem o pré-skip) tem o OGG/Opus que acabamos de montar, para o WhatsApp mostrar a duração.
export function segundosDoWav (wav) {
  try {
    const { pcm, taxa } = lerWav(wav)
    return Math.max(1, Math.round((pcm.length / 2) / taxa))
  } catch { return undefined }
}

// OGG/Opus pronto (subido de fora): é mesmo Opus? e quantos segundos tem (pela última página; 48 kHz, menos o pré-skip)?
export function ehOggOpus (buf) {
  return ehOgg(buf) && buf.subarray(0, 120).includes('OpusHead')
}
export function segundosDoOgg (ogg) {
  try {
    const i = ogg.lastIndexOf('OggS')
    if (i < 0 || i + 14 > ogg.length) return undefined
    const granulo = Number(ogg.readBigUInt64LE(i + 6))
    const pre = ogg.readUInt16LE(ogg.indexOf('OpusHead') + 10)
    return Math.max(1, Math.round((granulo - pre) / 48000))
  } catch { return undefined }
}

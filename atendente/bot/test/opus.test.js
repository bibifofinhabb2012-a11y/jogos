// O WAV da Ágata vira um OGG/Opus 48 kHz mono bem formado (o que o WhatsApp toca).
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { ehWav, ehOgg, wavParaOggOpus, segundosDoWav } from '../src/opus.js'

// WAV PCM 16 bits mono de um tom senoidal, na taxa dada e com 'seg' segundos.
function wavTom (taxa, seg, freq = 440) {
  const n = Math.round(taxa * seg)
  const dados = Buffer.alloc(n * 2)
  for (let i = 0; i < n; i++) dados.writeInt16LE(Math.round(Math.sin(2 * Math.PI * freq * i / taxa) * 12000), i * 2)
  const cab = Buffer.alloc(44)
  cab.write('RIFF', 0); cab.writeUInt32LE(36 + dados.length, 4); cab.write('WAVE', 8)
  cab.write('fmt ', 12); cab.writeUInt32LE(16, 16); cab.writeUInt16LE(1, 20); cab.writeUInt16LE(1, 22)
  cab.writeUInt32LE(taxa, 24); cab.writeUInt32LE(taxa * 2, 28); cab.writeUInt16LE(2, 32); cab.writeUInt16LE(16, 34)
  cab.write('data', 36); cab.writeUInt32LE(dados.length, 40)
  return Buffer.concat([cab, dados])
}

test('reconhece WAV e OGG pelos primeiros bytes', () => {
  assert.equal(ehWav(wavTom(24000, 0.1)), true)
  assert.equal(ehWav(Buffer.from('OggS....')), false)
  assert.equal(ehOgg(Buffer.from('OggS....')), true)
  assert.equal(ehOgg(wavTom(24000, 0.1)), false)
})

test('wavParaOggOpus gera OGG/Opus bem formado (OggS + OpusHead 48k mono)', () => {
  for (const taxa of [16000, 22050, 24000, 48000]) {
    const ogg = wavParaOggOpus(wavTom(taxa, 0.5))
    assert.ok(ogg.length > 100, 'tem conteúdo em ' + taxa)
    assert.equal(ogg.toString('ascii', 0, 4), 'OggS', 'começa com OggS em ' + taxa)
    const s = ogg.toString('latin1')
    assert.ok(s.includes('OpusHead'), 'tem OpusHead em ' + taxa)
    assert.ok(s.includes('OpusTags'), 'tem OpusTags em ' + taxa)
    // OpusHead: canais e taxa de entrada
    const i = ogg.indexOf('OpusHead')
    assert.equal(ogg.readUInt8(i + 9), 1, 'mono em ' + taxa)
    assert.equal(ogg.readUInt32LE(i + 12), 48000, 'taxa 48k no cabeçalho em ' + taxa)
  }
})

test('segundosDoWav calcula a duração', () => {
  assert.equal(segundosDoWav(wavTom(24000, 3)), 3)
  assert.equal(segundosDoWav(wavTom(48000, 2)), 2)
})

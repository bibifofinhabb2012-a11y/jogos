// Motor de voz numa thread à parte (worker), para a janela não travar: carrega um motor por vez
// (sherpa-onnx ou Phonon), fala frase por frase e aplica os ajustes em cada pedaço.
'use strict';
const { parentPort, workerData } = require('worker_threads');
const fs = require('fs');
const path = require('path');
const readline = require('readline');
const { spawn } = require('child_process');
const efeitos = require('./efeitos');

const parar = new Int32Array(workerData.parar); // [0] = 1 para parar
const FIOS = workerData.fios || 4;

let carregado = '', sherpa = null, phonon = null;

// ---------------------------------------------------------------- fonemas (piper-phonemize)
const fonemizadores = {};
function fonemizador(lingua) {
  if (fonemizadores[lingua]) return fonemizadores[lingua];
  const exe = path.join(workerData.fonemas, 'bin', 'piper_phonemize_exe.exe');
  if (!fs.existsSync(exe)) throw new Error('faltam os fonemas nesta instalação (piper-phonemize)');
  const p = spawn(exe, ['-l', lingua, '--espeak_data', path.join(workerData.fonemas, 'share', 'espeak-ng-data'), '--allow_missing_phonemes'], { windowsHide: true });
  const fila = [];
  readline.createInterface({ input: p.stdout }).on('line', (l) => { const f = fila.shift(); if (f) f(l); });
  p.on('exit', () => { delete fonemizadores[lingua]; while (fila.length) fila.shift()(null); });
  p.stderr.on('data', () => {});
  const f = {
    linha(t) {
      return new Promise((ok) => { fila.push(ok); p.stdin.write(t.replace(/[\r\n]+/g, ' ') + '\n'); });
    },
  };
  fonemizadores[lingua] = f;
  return f;
}
async function fonemas(texto, lingua) {
  const l = await fonemizador(lingua).linha(texto);
  if (!l) throw new Error('os fonemas pararam');
  const j = JSON.parse(l);
  return (j.phonemes || []).map((s) => s.codePointAt(0));
}

// ---------------------------------------------------------------- Phonon (ptts_ffi.dll pelo koffi)
let P = null;
function phononLib() {
  if (P) return P;
  if (!fs.existsSync(workerData.phonon)) throw new Error('o Phonon não veio nesta versão do Orfeu');
  const koffi = require('koffi');
  const lib = koffi.load(workerData.phonon);
  koffi.struct('PttsResult', { frames: 'uint32', samples: 'size_t', ttfa_ms: 'double', total_ms: 'double' });
  const Quadro = koffi.proto('bool PttsFrameFn(const float *pcm, size_t n, void *user)');
  P = {
    koffi, Quadro,
    novo: lib.func('void *ptts_new(const char *dir, uint32_t unit, const char *lang)'),
    falar: lib.func('bool ptts_speak(void *h, const char *text, PttsFrameFn *cb, void *user, _Out_ PttsResult *out)'),
    voz: lib.func('bool ptts_set_voice(void *h, const char *name)'),
    erro: lib.func('const char *ptts_last_error(void *h)'),
    soltar: lib.func('void ptts_free(void *h)'),
  };
  return P;
}

function soltar() {
  sherpa = null; // o coletor de lixo do Node solta o motor
  if (phonon) { try { phononLib().soltar(phonon); } catch (e) { /* nada */ } phonon = null; }
  carregado = '';
}

function carregar(m, d) {
  if (carregado === m.id && (sherpa || phonon)) return;
  soltar();
  if (m.motor === 'phonon') {
    // vozes clonadas valem para todo Phonon: copia para voices/ do modelo
    const vz = path.join(d, 'voices');
    fs.mkdirSync(vz, { recursive: true });
    if (fs.existsSync(workerData.vozesPhonon)) for (const f of fs.readdirSync(workerData.vozesPhonon)) {
      const a = path.join(workerData.vozesPhonon, f), b = path.join(vz, f);
      if (!fs.existsSync(b) || fs.statSync(b).size !== fs.statSync(a).size) fs.copyFileSync(a, b);
    }
    const L = phononLib();
    phonon = L.novo(d, 0, m.lingua.startsWith('pt') ? 'pt' : 'en');
    if (!phonon) throw new Error('Phonon: ' + L.erro(null));
    carregado = m.id;
    return;
  }
  const s = require('sherpa-onnx-node');
  const mc = { numThreads: FIOS, provider: 'cpu' };
  const j = (f) => path.join(d, f);
  if (m.motor === 'supertonic') mc.supertonic = { durationPredictor: j('duration_predictor.int8.onnx'), textEncoder: j('text_encoder.int8.onnx'), vectorEstimator: j('vector_estimator.int8.onnx'), vocoder: j('vocoder.int8.onnx'), ttsJson: j('tts.json'), unicodeIndexer: j('unicode_indexer.bin'), voiceStyle: j('voice.bin') };
  else if (m.motor === 'vits') mc.vits = { model: j(m.pasta.slice('vits-piper-'.length) + '.onnx'), tokens: j('tokens.txt') };
  else if (m.motor === 'kokoro') mc.kokoro = { model: j('model.int8.onnx'), voices: j('voices.bin'), tokens: j('tokens.txt'), lang: 'pt-br' };
  else if (m.motor === 'pocket') mc.pocket = { lmFlow: j('lm_flow.int8.onnx'), lmMain: j('lm_main.int8.onnx'), encoder: j('encoder.onnx'), decoder: j('decoder.int8.onnx'), textConditioner: j('text_conditioner.onnx'), vocabJson: j('vocab.json'), tokenScoresJson: j('token_scores.json') };
  else if (m.motor === 'zipvoice') mc.zipvoice = { tokens: j('tokens.txt'), encoder: j('encoder.int8.onnx'), decoder: j('decoder.int8.onnx'), vocoder: j('vocos_24khz.onnx') };
  else throw new Error('motor sem suporte: ' + m.motor);
  sherpa = new s.OfflineTts({ model: mc, maxNumSentences: 1 });
  carregado = m.id;
}

// ---------------------------------------------------------------- amostras para clonar
let amostraCache = { caminho: '', som: null };
function lerWav(f) {
  const b = fs.readFileSync(f);
  let o = 12, taxa = 24000, bits = 16, canais = 1, fmt = 1, dados = null;
  while (o + 8 <= b.length) {
    const id = b.toString('ascii', o, o + 4), n = b.readUInt32LE(o + 4);
    if (id === 'fmt ') { fmt = b.readUInt16LE(o + 8); canais = b.readUInt16LE(o + 10); taxa = b.readUInt32LE(o + 12); bits = b.readUInt16LE(o + 22); }
    else if (id === 'data') { dados = b.subarray(o + 8, Math.min(b.length, o + 8 + n)); break; }
    o += 8 + n + (n & 1);
  }
  if (!dados) throw new Error('WAV sem dados');
  const passo = (bits / 8) * canais, n = Math.floor(dados.length / passo), x = new Float32Array(n);
  for (let i = 0; i < n; i++) x[i] = fmt === 3 ? dados.readFloatLE(i * passo) : dados.readInt16LE(i * passo) / 32768;
  return { amostras: x, taxa };
}
function amostra(c) {
  if (amostraCache.caminho !== c) amostraCache = { caminho: c, som: lerWav(c) };
  return amostraCache.som;
}

// ---------------------------------------------------------------- falar
function frases(t) {
  const partes = t.replace(/\s+/g, ' ').split(/(?<=[.!?…;:])\s+/);
  const r = [];
  for (const p of partes) {
    if (!p.trim()) continue;
    if (r.length && r[r.length - 1].length < 40) r[r.length - 1] += ' ' + p; else r.push(p);
  }
  return r;
}

async function falar(id, voz, m, d, texto) {
  Atomics.store(parar, 0, 0);
  carregar(m, d);
  const aj = efeitos.ajustes(voz);
  aj.velocidade = Math.max(0.3, Math.min(6, aj.velocidade));
  const mandar = (pcm, taxa) => parentPort.postMessage({ tipo: 'pedaco', id, pcm, taxa }, [pcm.buffer]);
  const parado = () => Atomics.load(parar, 0) === 1;

  if (phonon) {
    const L = phononLib(), taxa = 24000;
    try { L.voz(phonon, voz.falante || 'default'); } catch (e) { /* fica a padrão */ }
    let junto = [], n = 0;
    const limite = efeitos.neutro(aj) ? taxa / 4 : taxa;
    const solta = () => { const y = new Float32Array(n); let o = 0; for (const p of junto) { y.set(p, o); o += p.length; } junto = []; n = 0; mandar(efeitos.aplicar(y, taxa, aj), taxa); };
    const cb = (pcm, k) => {
      if (parado()) return false;
      const p = L.koffi.decode(pcm, L.koffi.array('float', Number(k), 'Typed'));
      junto.push(Float32Array.from(p)); n += p.length;
      if (n >= limite) solta();
      return true;
    };
    const res = {};
    const ok = L.falar(phonon, texto, cb, null, res);
    if (n > 0 && !parado()) solta();
    if (!ok && !parado()) throw new Error('Phonon: ' + L.erro(phonon));
    return taxa;
  }

  const taxa = sherpa.sampleRate;
  const velMotor = aj.velocidade;
  aj.velocidade = 1; // a velocidade do próprio motor soa melhor; o resto dos ajustes vai depois
  const base = { sid: parseInt(String(voz.falante || '0').replace(/[^0-9]/g, '') || '0', 10), speed: velMotor, silenceScale: 0.2 * aj.pausas / 100 };
  if (m.motor === 'supertonic') base.extra = { lang: 'pt' };
  if (m.clona) {
    if (!voz.amostra) throw new Error('esta voz precisa de uma amostra para clonar');
    const s = amostra(voz.amostra);
    base.referenceAudio = s.amostras;
    base.referenceSampleRate = s.taxa;
  }
  const pausa = new Float32Array(Math.round(taxa * 0.12 * aj.pausas / 100));
  for (const f of frases(texto)) {
    if (parado()) break;
    const g = Object.assign({}, base);
    let txt = f;
    if (m.motor === 'zipvoice') {
      if (!voz.textoAmostra) throw new Error('o ZipVoice precisa do texto do que foi falado na amostra');
      g.referenceText = voz.textoAmostra;
      const a = await fonemas(voz.textoAmostra, 'en-us'), b = await fonemas(f, 'pt-br');
      g.tokens = [a.map((c) => String.fromCodePoint(c)), b.map((c) => String.fromCodePoint(c))];
      g.numSteps = 4;
      txt = '';
    } else if (m.fonemas) {
      g.phonemeCodepoints = [await fonemas(f, 'pt-br')];
      txt = '';
    }
    const r = sherpa.generate({ text: txt, sid: g.sid, speed: g.speed, enableExternalBuffer: false, generationConfig: g });
    if (parado()) break;
    const y = efeitos.aplicar(Float32Array.from(r.samples), taxa, aj);
    mandar(y, taxa);
    if (pausa.length) mandar(new Float32Array(pausa), taxa);
  }
  return taxa;
}

parentPort.on('message', async (q) => {
  try {
    if (q.tipo === 'soltar') { soltar(); parentPort.postMessage({ tipo: 'fim', id: q.id }); return; }
    if (q.tipo === 'falar') {
      const taxa = await falar(q.id, q.voz, q.modelo, q.pasta, q.texto);
      parentPort.postMessage({ tipo: 'fim', id: q.id, taxa });
    }
  } catch (e) {
    parentPort.postMessage({ tipo: 'erro', id: q.id, erro: (e && e.message) || String(e) });
  }
});

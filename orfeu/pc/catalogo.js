// Os motores de voz que o Orfeu sabe baixar (o mesmo Catalogo.java do Android).
'use strict';

const SHERPA = 'https://github.com/k2-fsa/sherpa-onnx/releases/download/';
const TODOS = [];

function modelo(id, nome, motor, descricao, extra) {
  const m = Object.assign({ id, nome, motor, descricao, vozes: [], lingua: 'pt-br', mb: 0, clona: false, precisaToken: false, precisaTexto: false, fonemas: false }, extra);
  TODOS.push(m);
  return m;
}

{
  const pasta = 'sherpa-onnx-supertonic-3-tts-int8-2026-05-11';
  const m = modelo('supertonic3', 'Supertonic 3', 'supertonic', '10 vozes, 31 línguas, português direto do texto. Rápido e natural. Bom para começar.',
    { pasta, pacote: SHERPA + 'tts-models/' + pasta + '.tar.bz2', mb: 140, lingua: 'pt' });
  ['Feminina 1', 'Feminina 2', 'Feminina 3', 'Feminina 4', 'Feminina 5', 'Masculina 1', 'Masculina 2', 'Masculina 3', 'Masculina 4', 'Masculina 5']
    .forEach((n, k) => m.vozes.push({ nome: 'Supertonic ' + n, falante: String(k) }));
}
for (const [nome, q, desc] of [['faber', 'medium', 'Faber, masculina'], ['cadu', 'medium', 'Cadu, masculina'], ['jeff', 'medium', 'Jeff, masculina'], ['edresson', 'low', 'Edresson, masculina, leve']]) {
  const pasta = `vits-piper-pt_BR-${nome}-${q}`;
  const m = modelo('piper-' + nome, 'Piper ' + desc, 'vits', 'Voz Piper do Brasil. Leve e rápida. É o tipo de voz que dá para treinar com a sua voz.',
    { pasta, pacote: SHERPA + 'tts-models/' + pasta + '.tar.bz2', mb: 65, fonemas: true });
  m.vozes.push({ nome: 'Piper ' + desc.split(',')[0], falante: '0' });
}
{
  const pasta = 'kokoro-int8-multi-lang-v1_0';
  const m = modelo('kokoro', 'Kokoro 1.0', 'kokoro', 'Voz muito natural. Tem Dora (feminina), Alex e Santa (masculinas) em português, e dá para misturar vozes.',
    { pasta, pacote: SHERPA + 'tts-models/' + pasta + '.tar.bz2', mb: 180, fonemas: true });
  m.vozes.push({ nome: 'Kokoro Dora', falante: '42' }, { nome: 'Kokoro Alex', falante: '43' }, { nome: 'Kokoro Santa', falante: '44' });
}
{
  const pasta = 'sherpa-onnx-pocket-tts-int8-2026-01-26';
  modelo('pocket', 'Pocket TTS (clona sem internet)', 'pocket', 'Clona uma voz com poucos segundos de áudio, sem internet. Foi treinado em inglês: em português sai com sotaque.',
    { pasta, pacote: SHERPA + 'tts-models/' + pasta + '.tar.bz2', mb: 195, clona: true, lingua: 'en' });
}
{
  const pasta = 'sherpa-onnx-zipvoice-distill-int8-zh-en-emilia';
  modelo('zipvoice', 'ZipVoice (clona sem internet)', 'zipvoice', 'Clona com poucos segundos de áudio e o texto do que foi falado. Treinado em chinês e inglês.',
    { pasta, pacote: SHERPA + 'tts-models/' + pasta + '.tar.bz2', extra: SHERPA + 'vocoder-models/vocos_24khz.onnx', mb: 130, clona: true, precisaTexto: true, fonemas: true, lingua: 'en' });
}
{
  const arquivosHf = ['config.json', 'tokenizer.json', 'model.q8.gguf', 'default-voice.safetensors'];
  modelo('phonon31', 'Phonon 31m (inglês)', 'phonon', 'O modelo do app Phonon do iPhone. Pequeno e muito rápido. Este é só em inglês e não pede conta.',
    { repoHf: 'gradium/phonon-31m-en', arquivosHf, mb: 40, lingua: 'en', clona: true }).vozes.push({ nome: 'Phonon padrão (inglês)', falante: 'default' });
  modelo('phonon40pt', 'Phonon 40m português', 'phonon', 'Phonon em português, com clonagem pela Gradium (10 segundos de áudio). Pede o código de acesso do Hugging Face, de graça.',
    { repoHf: 'gradium/phonon-40m-pt', arquivosHf, mb: 50, precisaToken: true, lingua: 'pt', clona: true }).vozes.push({ nome: 'Phonon português', falante: 'default' });
  modelo('phonon40multi', 'Phonon 40m multilíngue', 'phonon', 'Phonon com português, inglês, espanhol, francês e alemão num modelo só. Pede o código do Hugging Face.',
    { repoHf: 'gradium/phonon-40m-multilingual', arquivosHf, mb: 55, precisaToken: true, lingua: 'pt', clona: true }).vozes.push({ nome: 'Phonon multilíngue', falante: 'default' });
}

const achar = (id) => TODOS.find((m) => m.id === id) || null;

module.exports = { TODOS, achar };

// Versão 1.17: anotação em cada tiragem e lembrete da cópia de segurança.

// ---------------------------------------------------------------- Anotação da tiragem
// Só para quem atende: fica na tiragem guardada (leitura.notas), não vai na imagem, no link nem no material.
let notasRelogio = 0;
function guardarNotas() {
  clearTimeout(notasRelogio);
  const l = leituraNaMesa;
  if (!l) return;
  l.notas = $('m-notas').value;
  if (mesaSoLeitura || !(leitura && leitura.id === l.id)) {
    const i = historico.findIndex((h) => h.id === l.id);
    if (i >= 0) { historico[i].notas = l.notas; guardar('tarot.historico', historico); }
  } else salvarLeitura();
}
$('m-notas').addEventListener('input', () => { clearTimeout(notasRelogio); notasRelogio = setTimeout(guardarNotas, 800); });
$('m-notas').addEventListener('change', guardarNotas);
$('m-notas').addEventListener('blur', guardarNotas);
const prepararMesaAntesNotas = PREPARAR.mesa;
PREPARAR.mesa = () => {
  if (prepararMesaAntesNotas) prepararMesaAntesNotas();
  $('m-notas').value = (leituraNaMesa && leituraNaMesa.notas) || '';
};
// no histórico, diz quais têm anotação
const prepararHistoricoAntesNotas = PREPARAR.historico;
PREPARAR.historico = () => {
  if (prepararHistoricoAntesNotas) prepararHistoricoAntesNotas();
  const bts = document.querySelectorAll('#hist-lista button');
  historico.forEach((h, i) => { if (bts[i] && h.notas && h.notas.trim()) bts[i].textContent += ', com anotação'; });
};
// sair da mesa com a anotação ainda no relógio: guarda antes
const irAntesNotas = ir;
ir = function (...args) {
  if (telaAtual === 'mesa' && notasRelogio) guardarNotas();
  return irAntesNotas.apply(this, args);
};

// ---------------------------------------------------------------- Lembrete da cópia de segurança
// Ao abrir o app, no máximo uma vez a cada 30 dias, se a última cópia tiver mais de 30 dias (ou nunca foi feita)
// e houver algo para guardar (tiragens ou baralhos próprios). Desliga nos Ajustes.
const DIAS_COPIA = 30 * 864e5;
const lembrarCopiaLigado = () => localStorage.getItem('anima.lembrarCopia') !== '0';
function precisaLembrarCopia(agora) {
  if (!lembrarCopiaLigado()) return false;
  const ultima = Number(localStorage.getItem('anima.ultimaCopia')) || 0;
  const lembrado = Number(localStorage.getItem('anima.lembreteCopia')) || 0;
  if (agora - ultima < DIAS_COPIA || agora - lembrado < DIAS_COPIA) return false;
  return historico.length > 0 || BARALHOS.some((b) => !b.embutido);
}
function lembrarCopia() {
  const agora = Date.now();
  if (!precisaLembrarCopia(agora)) return;
  localStorage.setItem('anima.lembreteCopia', String(agora));
  const ultima = Number(localStorage.getItem('anima.ultimaCopia')) || 0;
  const dias = ultima ? Math.floor((agora - ultima) / 864e5) : 0;
  falar((ultima ? 'Lembrete: a última cópia de segurança foi há ' + dias + ' dias.' : 'Lembrete: você ainda não fez uma cópia de segurança.') +
    ' Para não perder baralhos e tiragens, vá em Ajustes, Cópia de segurança.');
}
// depois da abertura e das boas-vindas
setTimeout(lembrarCopia, 9000);

const prepararAjustesAntesLembrete = PREPARAR.ajustes;
PREPARAR.ajustes = () => { if (prepararAjustesAntesLembrete) prepararAjustesAntesLembrete(); $('cs-lembrar').checked = lembrarCopiaLigado(); };
$('cs-lembrar').onchange = () => localStorage.setItem('anima.lembrarCopia', $('cs-lembrar').checked ? '1' : '0');

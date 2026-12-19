'use strict';
// ---------- slides com narração (2.5) ----------
// S: o rascunho aberto. narracao {uri, nome, duracao, ini, fim, volume, galeria}; fotos [{id, uri, origem, nome, largura, altura, inicio (ms da narração cortada), desc}]
var S = null, slSel = -1, slPedido = 0, slEsperando = null;
var gravandoVoz = false, vozPausada = false, slMarcando = false, slMarcaIdx = 0, slConferindo = false, slRelogio = null, slOuvindo = false, slParaEm = null;
function slNovo(projeto) {
  return { projeto: projeto ? projeto.id : null, so: false, narracao: null, fotos: [], formato: 'vertical', movimento: 'nenhum', transicao: 'corte', adiantar: 150 };
}
function slGuardar() { try { localStorage.setItem('cena.slides', JSON.stringify(S)); } catch (e) { /* cheio */ } }
const narrDur = n => n ? Math.max(0, (n.fim || n.duracao || 0) - (n.ini || 0)) : 0;
/** Fotos sem marca dividem o tempo que sobra depois da última marcada. */
function slArrumarTempos() {
  const F = S.fotos, T = narrDur(S.narracao);
  if (!F.length) return;
  F[0].inicio = 0;
  let k = 1;
  while (k < F.length) {
    if (F[k].inicio != null && F[k].inicio > F[k - 1].inicio) { k++; continue; }
    let j = k; while (j < F.length && !(F[j].inicio != null && F[j].inicio > F[k - 1].inicio)) j++;
    const a = F[k - 1].inicio, b = j < F.length ? F[j].inicio : Math.max(T, a + (j - k + 1) * 3000);
    const passo = (b - a) / (j - k + 1);
    for (let q = k; q < j; q++) F[q].inicio = Math.round(a + passo * (q - k + 1));
    k = j;
  }
}
function slDuracaoFoto(i) {
  const F = S.fotos, T = narrDur(S.narracao);
  const fim = i + 1 < F.length ? F[i + 1].inicio : Math.max(T, F[i].inicio + 3000);
  return Math.max(300, fim - F[i].inicio);
}
function abrirSlides(projeto, so) {
  vozParaFaixa = null;
  if (projeto && projeto.slides) S = JSON.parse(JSON.stringify(projeto.slides));
  else if (projeto) { S = slNovo(projeto); S.narracao = projeto.narracao ? Object.assign({}, projeto.narracao) : null; S.formato = projeto.formato && projeto.formato !== 'original' ? projeto.formato : 'vertical'; }
  else { let r = null; try { r = JSON.parse(localStorage.getItem('cena.slides') || 'null'); } catch (e) { r = null; } S = r && !r.projeto ? r : slNovo(null); }
  S.projeto = projeto ? projeto.id : null;
  S.so = !!so;
  slSel = -1;
  desenharSlides();
  mostrar('slides');
}
function desenharSlides() {
  const n = S.narracao, T = narrDur(n);
  $('t-slides').textContent = S.so ? 'Narração do vídeo' : 'Slides com a sua voz';
  $('sl-bloco-fotos').hidden = S.so;
  $('sl-narracao').textContent = gravandoVoz ? 'Gravando' + (vozPausada ? ', em pausa.' : '…')
    : n ? 'Narração: ' + (n.nome || 'gravada') + ', ' + falarTempo(T) + (n.ini ? ', sem os primeiros ' + falarTempo(n.ini) : '') + (n.fim && n.duracao && n.fim < n.duracao - 50 ? ', sem os últimos ' + falarTempo(n.duracao - n.fim) : '') + '.' : 'Ainda sem narração.';
  $('b-sl-gravar').textContent = gravandoVoz ? 'Terminar a gravação' : n ? 'Gravar outra narração no lugar desta' : 'Gravar a narração agora';
  $('b-sl-pausar-voz').hidden = $('b-sl-tempo-voz').hidden = !gravandoVoz;
  $('b-sl-pausar-voz').textContent = vozPausada ? 'Continuar a gravação' : 'Pausar a gravação';
  for (const id of ['b-sl-ouvir', 'b-sl-cortar-ini', 'b-sl-cortar-fim']) $(id).hidden = !n || gravandoVoz;
  $('b-sl-mandar-audio').hidden = !n || !n.galeria || gravandoVoz;
  $('b-sl-ouvir').textContent = slOuvindo ? 'Parar de ouvir' : 'Ouvir a narração';
  const F = S.fotos;
  $('sl-fotos-info').textContent = F.length ? (F.length === 1 ? '1 foto' : F.length + ' fotos') + (F.some(f => f.preparando) ? ', preparando…' : '.') : 'Nenhuma foto ainda.';
  const l = $('sl-lista'); l.textContent = '';
  F.forEach((f, i) => {
    const b = document.createElement('button');
    b.id = 'sl-foto-' + f.id;
    b.textContent = 'Foto ' + (i + 1) + (T ? ': entra em ' + falarTempo(f.inicio || 0) + ', fica ' + falarTempo(slDuracaoFoto(i)) : '') + (f.preparando ? ', preparando' : '') + '. ' + (f.desc ? f.desc.replace(/\s+/g, ' ').slice(0, 120) : f.nome || '');
    b.onclick = () => slAbrirFoto(i);
    l.appendChild(b);
  });
  $('sl-foto-acoes').hidden = slSel < 0 || slSel >= F.length;
  if (slSel >= 0 && slSel < F.length) $('sl-foto-qual').textContent = 'Foto ' + (slSel + 1) + ' de ' + F.length + ', entra em ' + falarTempo(F[slSel].inicio || 0) + '.';
  $('b-sl-antes').disabled = $('b-sl-depois').disabled = $('b-sl-momento').disabled = slSel <= 0;
  const de = $('sl-marcar-de'), antes = de.value; de.textContent = '';
  for (let i = 1; i < F.length; i++) { const o = document.createElement('option'); o.value = i; o.textContent = i === 1 ? 'Do começo: a narração toca do início e o primeiro toque põe a foto 2' : 'Da foto ' + (i + 1) + ' em diante (toca do começo da foto ' + i + ')'; de.appendChild(o); }
  if (antes && +antes < F.length) de.value = antes;
  $('b-sl-marcar').textContent = slMarcando ? 'Parar de marcar' : 'Começar a marcar';
  $('b-sl-marcar').disabled = !n || F.length < 2 || gravandoVoz;
  $('b-sl-proxima').hidden = !slMarcando;
  $('b-sl-conferir').textContent = slConferindo ? 'Parar de conferir' : 'Conferir: tocar a narração com um bipe em cada troca de foto';
  $('b-sl-conferir').disabled = !n || F.length < 2 || gravandoVoz;
  $('sl-adiantar').value = String(S.adiantar);
  $('sl-formato').value = S.formato; $('sl-movimento').value = S.movimento; $('sl-transicao').value = S.transicao;
  $('b-sl-montar').textContent = S.so ? 'Usar esta narração no projeto' : S.projeto ? 'Montar de novo o vídeo do projeto' : 'Montar o vídeo';
  $('b-sl-montar').disabled = S.so ? !n : (!F.length || F.some(f => f.preparando) || gravandoVoz);
  $('sl-resumo').textContent = S.so ? (n ? 'A narração começa junto com o vídeo, por cima do som dele. A música, se tiver, abaixa enquanto você fala.' : 'Grave a narração ou use um áudio.')
    : !n ? 'Comece pela narração: grave a sua voz, ou use um áudio ou o som de um vídeo. Depois escolha as fotos e marque quando cada uma entra.'
    : !F.length ? 'Narração pronta. Agora escolha as fotos.'
    : 'Vídeo de ' + falarTempo(Math.max(T, (F[F.length - 1].inicio || 0) + slDuracaoFoto(F.length - 1))) + ' com ' + F.length + (F.length === 1 ? ' foto.' : ' fotos.');
}
function slAbrirFoto(i) { slSel = i; desenharSlides(); $('sl-foto-qual').focus(); }
$('b-slides-novo').onclick = () => abrirSlides(null, false);
$('b-voltar-slides').onclick = () => {
  slPararTudo();
  if (gravandoVoz) { anunciar('Termine a gravação antes de sair.'); return; }
  const p = S && S.projeto ? projetos.find(x => x.id === S.projeto) : null;
  if (!S.projeto) slGuardar();
  const paraFaixa = S.so && vozParaFaixa; vozParaFaixa = null;
  if (p) abrirProjeto(p, paraFaixa ? 'b-fx-gravar-voz' : S.so ? 'b-pr-narracao' : 'b-pr-slides'); else { desenharInicio(); mostrar('inicio', 'b-slides-novo'); }
};

// ---- gravar a voz ----
let vozEspera = null;
$('b-sl-gravar').onclick = () => {
  if (!A) return;
  if (gravandoVoz) {
    gravandoVoz = false; vozPausada = false;
    A.pararVoz(true);
    desenharSlides();
    anunciar('Guardando a gravação…');
    return;
  }
  if (vozEspera) return;
  slPararTudo();
  anunciar('Gravando depois do bipe.');
  vozEspera = setTimeout(() => {
    tom(880, 140);
    vozEspera = setTimeout(() => {
      vozEspera = null;
      const erro = A.gravarVoz();
      if (erro) { anunciar(erro); return; }
      gravandoVoz = true; vozPausada = false; vozPico = 0;
      desenharSlides();
    }, 260);
  }, 1500);
};
let vozPico = 0;
window.nivelVoz = pct => { vozPico = Math.max(vozPico, pct); };
$('b-sl-pausar-voz').onclick = () => {
  if (!gravandoVoz) return;
  if (vozPausada) { if (A.continuarVoz()) { vozPausada = false; anunciar('Continuando.'); } }
  else if (A.pausarVoz()) { vozPausada = true; anunciar('Em pausa. O que já foi gravado está guardado.'); }
  else anunciar('Este celular não deixa pausar a gravação.');
  desenharSlides();
};
$('b-sl-tempo-voz').onclick = () => anunciar(falarTempo(A ? A.tempoVoz() : 0) + ' gravados' + (vozPausada ? ', em pausa.' : '.'));
window.vozGravada = json => {
  let o; try { o = JSON.parse(json); } catch (e) { o = { erro: 'resposta estranha' }; }
  gravandoVoz = false; vozPausada = false;
  if (o.erro) { if (telaAtual === 'slides') desenharSlides(); anunciar(o.erro); return; }
  // o toque para parar e o leitor de tela ficam no fim: sai cortado
  const fim = Math.max(500, (o.duracao || 0) - 350);
  slUsarAudio({ uri: o.caminho, nome: 'voz gravada em ' + dataCurta(Date.now()), duracao: o.duracao, ini: 0, fim, volume: 100, galeria: o.galeria || '' });
  let aviso = '';
  if (o.pico < 12) aviso = ' A voz ficou baixa: fale mais perto do microfone.';
  else if (o.pico > 97) aviso = ' Em algum momento o som estourou: fale um pouco mais longe do microfone.';
  anunciar('Gravei ' + falarTempo(fim) + '. Também está em Música, Linear Video.' + aviso);
};
function slUsarAudio(n) {
  if (!S) S = slNovo(null);
  S.narracao = n;
  for (const f of S.fotos) if (f.inicio > narrDur(n)) f.inicio = null;
  slArrumarTempos();
  if (!S.projeto) slGuardar();
  if (telaAtual === 'slides') desenharSlides();
}
$('b-sl-audio').onclick = () => { if (A) A.escolherAudio(); };
$('b-sl-som-video').onclick = () => { somPara = 'slides'; if (A) A.escolherVideoParaSom(); };
$('b-sl-mandar-audio').onclick = () => { if (A && S.narracao && S.narracao.galeria) A.mandarAudio(S.narracao.galeria); };
async function slCortar(qual) {
  const n = S.narracao; if (!n) return;
  const atual = qual === 'ini' ? (n.ini || 0) : Math.max(0, (n.duracao || 0) - (n.fim || n.duracao || 0));
  const v = await perguntar(qual === 'ini' ? 'Quantos segundos tirar do começo' : 'Quantos segundos tirar do fim', String(atual / 1000).replace('.', ','), 'decimal');
  if (v === null) return;
  const ms = Math.round(parseFloat(String(v).replace(',', '.')) * 1000);
  if (!(ms >= 0) || ms >= (n.duracao || 0) - 500) { anunciar('Número fora do tamanho da narração.'); return; }
  if (qual === 'ini') n.ini = ms; else n.fim = (n.duracao || 0) - ms;
  for (const f of S.fotos) if (f.inicio > narrDur(n)) f.inicio = null;
  slArrumarTempos(); if (!S.projeto) slGuardar(); desenharSlides();
  anunciar('A narração agora tem ' + falarTempo(narrDur(n)) + '.');
}
$('b-sl-cortar-ini').onclick = () => slCortar('ini');
$('b-sl-cortar-fim').onclick = () => slCortar('fim');

// ---- ouvir, marcar e conferir ----
function slTocar(desde, ate) {
  const n = S.narracao;
  if (!A || !n) return false;
  const erro = A.tocarAudio(n.uri, (n.ini || 0) + Math.max(0, desde), (n.volume || 100) / 100);
  if (erro) { anunciar(erro); return false; }
  slParaEm = ate != null ? (n.ini || 0) + ate : (n.fim || null);
  clearInterval(slRelogio);
  slRelogio = setInterval(slAcompanhar, 40);
  return true;
}
let slUltimaPos = -1;
function slAcompanhar() {
  if (!A) return;
  const p = A.posicaoAudio();
  if (p < 0) return;
  const n = S.narracao, t = p - (n.ini || 0);
  if (slConferindo) {
    // bipe na hora em que cada foto entra
    S.fotos.forEach((f, i) => { if (i > 0 && f.inicio > slUltimaPos && f.inicio <= t) tom(i % 2 ? 1046 : 784, 70); });
  }
  slUltimaPos = t;
  if (slParaEm != null && p >= slParaEm) { slPararTudo(); window.audioAcabou(); }
}
function slPararTudo() {
  clearInterval(slRelogio); slRelogio = null;
  if (A && (slOuvindo || slMarcando || slConferindo)) A.pararAudio();
  const marcava = slMarcando;
  slOuvindo = slMarcando = slConferindo = false; slUltimaPos = -1;
  if (marcava) slFimDaMarcacao();
  atualizarControle();
}
window.audioAcabou = () => {
  if (telaAtual === 'som') { $('b-som-ouvir').textContent = 'Ouvir'; somOuvindo = false; return; }
  if (!S) return;
  const marcava = slMarcando, conferia = slConferindo;
  clearInterval(slRelogio); slRelogio = null;
  slOuvindo = slMarcando = slConferindo = false; slUltimaPos = -1;
  atualizarControle();
  if (marcava) slFimDaMarcacao();
  else { desenharSlides(); anunciar(conferia ? 'Fim da conferência.' : 'Fim.'); }
};
function slFimDaMarcacao() {
  const F = S.fotos, faltam = F.length - slMarcaIdx;
  for (let k = slMarcaIdx; k < F.length; k++) F[k].inicio = null;
  slArrumarTempos();
  if (S.projeto) slProjetoMudou(); else slGuardar();
  desenharSlides();
  anunciar('Marcação feita até a foto ' + slMarcaIdx + '.' + (faltam === 1 ? ' A última foto ficou sem marca: entrou no meio do tempo que sobrou.' : faltam > 1 ? ' As ' + faltam + ' últimas fotos ficaram sem marca: dividi entre elas o tempo que sobrou.' : ' Todas as fotos marcadas.') + ' Use Conferir para ouvir com os bipes.');
  setTimeout(() => $('b-sl-conferir').focus(), 120);
}
$('b-sl-ouvir').onclick = () => {
  if (slOuvindo) { slPararTudo(); desenharSlides(); anunciar('Parado.'); return; }
  slPararTudo();
  if (slTocar(0)) { slOuvindo = true; desenharSlides(); }
};
$('sl-adiantar').onchange = () => { S.adiantar = +$('sl-adiantar').value; if (!S.projeto) slGuardar(); anunciar('Guardado.'); };
$('b-sl-marcar').onclick = () => {
  if (slMarcando) { slPararTudo(); return; }
  if (S.fotos.length < 2) { anunciar('Escolha pelo menos duas fotos.'); return; }
  slPararTudo();
  const de = Math.max(1, +$('sl-marcar-de').value || 1);
  slMarcaIdx = de;
  if (!slTocar(de > 1 ? S.fotos[de - 1].inicio : 0)) return;
  slMarcando = true;
  atualizarControle();
  desenharSlides();
  // nada de fala durante a marcação: ela atrapalharia a narração
  setTimeout(() => $('b-sl-proxima').focus(), 60);
};
function slMarcar() {
  if (!slMarcando || !A) return;
  const F = S.fotos;
  if (slMarcaIdx >= F.length) { tom(330, 120); return; }
  const n = S.narracao, t = A.posicaoAudio() - (n.ini || 0) - (S.adiantar || 0);
  F[slMarcaIdx].inicio = Math.max((F[slMarcaIdx - 1].inicio || 0) + 300, Math.round(t));
  slMarcaIdx++;
  tom(slMarcaIdx >= F.length ? 1318 : 988, 60);
  if (A.vibrar) A.vibrar('0,25');
}
$('b-sl-proxima').onclick = slMarcar;
$('b-sl-conferir').onclick = () => {
  if (slConferindo) { slPararTudo(); desenharSlides(); anunciar('Parado.'); return; }
  slPararTudo();
  slUltimaPos = -1;
  if (slTocar(0)) { slConferindo = true; desenharSlides(); }
};

// ---- fotos ----
$('b-sl-fotos').onclick = () => { if (A) A.escolherSlides(); };
function slFotosEscolhidas(lista) {
  const novas = lista.filter(f => f.imagem);
  if (!novas.length) { anunciar('Nenhuma foto escolhida.'); return; }
  const env = [];
  for (const f of novas) { const it = { id: novoId(), uri: f.uri, origem: f.uri, nome: f.nome || '', largura: f.largura, altura: f.altura, inicio: null, preparando: true, desc: '' }; S.fotos.push(it); env.push({ uri: f.uri }); }
  slArrumarTempos();
  slEsperando = 'sl' + (++slPedido);
  if (A) A.prepararFotos(slEsperando, JSON.stringify(env));
  desenharSlides();
  anunciar((novas.length === 1 ? '1 foto' : novas.length + ' fotos') + ' na lista, que agora tem ' + S.fotos.length + '. Preparando…');
}
function slFotosPreparadas(json, erro) {
  slEsperando = null;
  let lista = []; try { lista = JSON.parse(json); } catch (e) { /* nada */ }
  let ruins = 0;
  for (const o of lista) {
    const f = S.fotos.find(x => x.preparando && x.origem === o.uri);
    if (!f) continue;
    f.preparando = false;
    if (o.erro || !o.caminho) { f.erro = true; ruins++; continue; }
    f.uri = o.caminho; f.largura = o.largura; f.altura = o.altura;
  }
  S.fotos = S.fotos.filter(f => !f.erro);
  slArrumarTempos();
  if (S.projeto) slProjetoMudou(); else slGuardar();
  if (telaAtual === 'slides') desenharSlides();
  anunciar(erro ? 'Não consegui preparar as fotos: ' + erro : 'Fotos prontas.' + (ruins ? ' ' + ruins + ' não abriram e saíram da lista.' : '') + (S.narracao && S.fotos.length > 1 ? ' Agora marque quando cada uma entra.' : ''));
}
function slMudarInicio(ms, frase) {
  const F = S.fotos, i = slSel;
  if (i <= 0) return;
  const min = F[i - 1].inicio + 300, max = i + 1 < F.length ? F[i + 1].inicio - 300 : Math.max(narrDur(S.narracao) - 300, min);
  F[i].inicio = Math.max(min, Math.min(max, ms));
  if (S.projeto) slProjetoMudou(); else slGuardar();
  desenharSlides();
  anunciar((frase || '') + 'A foto ' + (i + 1) + ' entra em ' + falarTempo(F[i].inicio) + '.');
}
$('b-sl-antes').onclick = () => slMudarInicio(S.fotos[slSel].inicio - 500);
$('b-sl-depois').onclick = () => slMudarInicio(S.fotos[slSel].inicio + 500);
$('b-sl-momento').onclick = async () => {
  const f = S.fotos[slSel];
  const v = await perguntar('Em que segundo da narração a foto ' + (slSel + 1) + ' entra (por exemplo 12,5)', String(Math.round(f.inicio / 100) / 10).replace('.', ','), 'decimal');
  if (v === null) return;
  const s = parseFloat(String(v).replace(',', '.'));
  if (!(s >= 0)) { anunciar('Não entendi o número.'); return; }
  slMudarInicio(Math.round(s * 1000));
};
$('b-sl-ouvir-foto').onclick = () => {
  const i = slSel; if (i < 0) return;
  slPararTudo();
  // um pouco antes da troca, até a próxima foto entrar
  const de = Math.max(0, S.fotos[i].inicio - (i > 0 ? 1500 : 0));
  if (slTocar(de, S.fotos[i].inicio + slDuracaoFoto(i))) { slOuvindo = true; slConferindo = true; slUltimaPos = de - 1; desenharSlides(); }
};
$('b-sl-descrever').onclick = () => {
  const f = S.fotos[slSel]; if (!f || !A) return;
  if (f.desc) { anunciar(f.desc); return; }
  const id = 'sd' + (++pedidoDescricao), modo = CFG.descricao === 'ia' && CFG.chave ? 'ia' : 'rapido';
  esperando[id] = { tipo: 'slide', foto: f.id, modo };
  anunciar(modo === 'ia' ? 'Descrevendo com IA…' : 'Olhando…');
  A.descreverImagem(id, f.uri, modo, CFG.chave, CFG.modelo);
};
function slMover(d) {
  const F = S.fotos, i = slSel, j = i + d;
  if (j < 0 || j >= F.length) return;
  const ti = F[i].inicio, tj = F[j].inicio;
  [F[i], F[j]] = [F[j], F[i]];
  F[i].inicio = ti; F[j].inicio = tj; // os tempos ficam no lugar; trocam as fotos
  slSel = j;
  if (S.projeto) slProjetoMudou(); else slGuardar();
  desenharSlides();
  anunciar('Agora é a foto ' + (j + 1) + '.');
}
$('b-sl-subir').onclick = () => slMover(-1);
$('b-sl-descer').onclick = () => slMover(1);
$('b-sl-tirar').onclick = () => {
  const F = S.fotos, i = slSel; if (i < 0) return;
  F.splice(i, 1);
  if (F.length) F[0].inicio = 0;
  slSel = -1; slArrumarTempos();
  if (S.projeto) slProjetoMudou(); else slGuardar();
  desenharSlides();
  anunciar('Foto tirada. Ficaram ' + F.length + '.');
  $('b-sl-fotos').focus();
};
$('b-sl-fechar-foto').onclick = () => { const i = slSel; slSel = -1; desenharSlides(); const b = S.fotos[i] && $('sl-foto-' + S.fotos[i].id); if (b) b.focus(); };
$('sl-formato').onchange = () => { S.formato = $('sl-formato').value; if (!S.projeto) slGuardar(); anunciar(textoDe('sl-formato').split(':')[0] + '.'); };
$('sl-movimento').onchange = () => { S.movimento = $('sl-movimento').value; if (!S.projeto) slGuardar(); anunciar(textoDe('sl-movimento') + '.'); };
$('sl-transicao').onchange = () => { S.transicao = $('sl-transicao').value; if (!S.projeto) slGuardar(); anunciar(textoDe('sl-transicao') + '.'); };
/** Com o projeto aberto pelos slides, as mudanças de tempo já valem no projeto. */
function slProjetoMudou() { /* os clipes só mudam ao montar: fica guardado no rascunho do projeto */
  const p = projetos.find(x => x.id === S.projeto);
  if (p) { p.slidesRascunho = JSON.parse(JSON.stringify(S)); salvar(); }
}

// ---- montar ----
const MOV_ALTERNAR = ['aproximar', 'afastar', 'direita', 'esquerda'];
$('b-sl-montar').onclick = () => {
  slPararTudo();
  let p = S.projeto ? projetos.find(x => x.id === S.projeto) : null;
  if (S.so) {
    if (!p || !S.narracao) return;
    // 4.0: "Gravar a sua voz aqui" numa faixa: a voz vira um trecho da faixa
    if (vozParaFaixa && vozNaFaixa(p, S.narracao)) return;
    P = p; lembrar();
    p.narracao = Object.assign({}, S.narracao);
    salvar(); abrirProjeto(p, 'pr-narracao');
    anunciar('Narração posta no projeto: ' + falarTempo(narrDur(p.narracao)) + '.' + (narrDur(p.narracao) > duracaoProjeto(p) + 300 ? ' Ela é maior que o vídeo: o fim dela fica de fora.' : ''));
    return;
  }
  if (!S.fotos.length) return;
  slArrumarTempos();
  if (!p) p = novoProjeto('Slides de ' + dataCurta(Date.now()));
  P = p; lembrar();
  p.clipes = S.fotos.map((f, i) => {
    const d = Math.round(slDuracaoFoto(i));
    return { id: novoId(), uri: f.uri, nome: f.nome, ini: 0, fim: d, fonteDur: d, largura: f.largura, altura: f.altura, temAudio: false,
      imagem: true, movimento: S.movimento === 'alternar' ? MOV_ALTERNAR[i % 4] : S.movimento, volume: 100, textos: [], origem: 'foto', quando: Date.now(), desc: f.desc || '',
      transicao: i > 0 && S.transicao === 'misturar' ? { tipo: 'misturar', dur: 500 } : undefined };
  });
  p.narracao = S.narracao ? Object.assign({}, S.narracao) : null;
  p.formato = S.formato;
  p.slides = JSON.parse(JSON.stringify(Object.assign({}, S, { projeto: p.id, so: false })));
  delete p.slidesRascunho;
  salvar();
  if (!S.projeto) localStorage.removeItem('cena.slides');
  S.projeto = p.id;
  abrirProjeto(p, 'b-ver-projeto');
  anunciar('Vídeo montado: ' + p.clipes.length + (p.clipes.length === 1 ? ' foto' : ' fotos') + ', ' + falarTempo(duracaoProjeto(p)) + (p.narracao ? ', com a sua narração' : '') + '. Toque em Tocar o projeto inteiro para ouvir, ou em Exportar.');
};

// ---- narração no projeto ----
function textoNarracao(p) {
  const n = p.narracao;
  if (!n) return 'Sem narração.';
  return 'Narração: ' + (n.nome || 'gravada') + ', ' + falarTempo(narrDur(n)) + ', volume ' + (n.volume || 100) + ' por cento.' + (narrDur(n) > duracaoProjeto(p) + 300 ? ' Ela é maior que o vídeo: o fim fica de fora.' : '');
}
$('b-pr-narracao').onclick = () => abrirSlides(P, true);
$('b-pr-slides').onclick = () => { const r = P.slidesRascunho || P.slides; abrirSlides(Object.assign({}, P, { slides: r }), false); };
$('b-tirar-narracao').onclick = () => { lembrar(); P.narracao = null; if (P.slides) P.slides.narracao = null; salvar(); desenharProjeto(); anunciar('Narração tirada.'); };
opcoesVolume($('pr-vol-narracao'), 200);
$('pr-vol-narracao').onchange = () => { if (!P.narracao) return; lembrar(); P.narracao.volume = +$('pr-vol-narracao').value; salvar(); anunciar('Narração em ' + P.narracao.volume + ' por cento.'); };
function narracaoParaMontar(p) {
  const n = p.narracao;
  if (!n || !n.uri) return null;
  const ini = n.ini || 0, fim = Math.min(n.fim || n.duracao || 0, ini + Math.round(duracaoProjeto(p)));
  return { uri: n.uri, ini, fim, volume: n.volume || 100 };
}

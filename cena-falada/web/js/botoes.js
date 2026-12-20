'use strict';
// ---------- botões ----------
$('b-gravar-novo').onclick = async () => { const p = await escolherDestino(); if (p !== undefined) abrirGravacao(p); };
$('b-importar-novo').onclick = async () => { const p = await escolherDestino(); if (p === undefined) return; destinoArquivos = p; if (A) A.escolherVideos(); };
$('b-config').onclick = () => { desenharConfig(); mostrar('config'); };
$('b-live-abrir').onclick = abrirLive;
$('b-live').onclick = () => { if (liveNoAr || liveComecando) encerrarLive(); else entrarAoVivo(); };
$('b-live-como').onclick = comoEstaLive;
$('b-live-enquadramento').onclick = () => {
  if (!ultimoGuia) { anunciar('Ainda sem imagem da câmera.' + diagnosticoCamera()); return; }
  const t = guiaTexto(ultimoGuia).texto; ultimaFalaGuia = t; anunciar(t);
};
$('b-live-descrever').onclick = () => descrever('camera');
$('b-live-mudo').onclick = () => { liveMudo = !liveMudo; if (A) A.microfoneMudo(liveMudo); desenharLive(); anunciar(liveMudo ? 'Microfone silenciado: a live segue sem som.' : 'Microfone ligado.'); };
$('b-live-camera').onclick = () => {
  CFG.frente = !CFG.frente; salvar(); desenharLive();
  if (!A) return;
  if (liveNoAr) { A.trocarCameraLive(); anunciar(CFG.frente ? 'Câmera da frente.' : 'Câmera de trás.'); setTimeout(montarAjustes, 2500); }
  else if (!liveComecando) abrirCam(CFG.frente, '720');
};
$('b-live-ultimo').onclick = () => anunciar(comentariosLive.length ? textoComentario(comentariosLive[comentariosLive.length - 1]) : 'Nenhum comentário ainda.');
for (const r of REDES) $('lv-d-' + r.id).onchange = () => {
  const lista = new Set(CFG.liveDestinos);
  if ($('lv-d-' + r.id).checked) lista.add(r.id); else lista.delete(r.id);
  CFG.liveDestinos = [...lista]; salvar();
};
for (const [id, chave] of [['lv-formato', 'liveFormato'], ['lv-qualidade', 'liveQualidade'], ['lv-guia', 'liveGuia'], ['lv-copia', 'liveCopia'], ['lv-comentarios-modo', 'liveComentarios'], ['lv-vel-voz', 'liveVelVoz']])
  $(id).onchange = () => { CFG[chave] = $(id).value; salvar(); if (id === 'lv-comentarios-modo' && CFG[chave] !== 'voz' && A) A.calar(); };
$('lv-alvo').onchange = () => { CFG.alvo = $('lv-alvo').value; salvar(); };
$('lv-filtro').onchange = () => { CFG.liveFiltro = $('lv-filtro').value; salvar(); if (A && liveNoAr) A.filtroLive(CFG.liveFiltro); anunciar(liveNoAr ? 'Filtro trocado na live.' : 'Filtro guardado.'); };
$('b-voltar-live').onclick = () => {
  if (liveNoAr || liveComecando) { anunciar('Encerre a live antes de sair desta tela.'); return; }
  luzTela(false); fecharCamera(); desenharInicio(); mostrar('inicio', 'b-live-abrir');
};
$('b-ajuda').onclick = () => mostrar('ajuda');
$('b-bipes-ajuda').onclick = () => abrirBipes('ajuda');
$('b-voltar-ajuda').onclick = () => mostrar('inicio', 'b-ajuda');
$('b-voltar-config').onclick = () => mostrar('inicio', 'b-config');
$('cf-descricao').onchange = () => { CFG.descricao = $('cf-descricao').value; salvar(); if (CFG.descricao === 'ia' && !CFG.chave) anunciar('Falta pôr a chave do Gemini, logo abaixo.'); };
$('cf-chave').onchange = () => { CFG.chave = $('cf-chave').value.trim(); if (CFG.chave) CFG.descricao = 'ia'; salvar(); desenharConfig(); anunciar(CFG.chave ? 'Chave guardada. A descrição passa a usar IA.' : 'Chave apagada.'); };
$('b-colar-chave').onclick = () => {
  const t = A ? A.colar().trim() : '';
  if (!t) { anunciar('A área de transferência está vazia.'); return; }
  CFG.chave = t; CFG.descricao = 'ia'; salvar(); desenharConfig(); anunciar('Chave colada e guardada. A descrição passa a usar IA.');
};
function abrirSite(url, nome) {
  anunciar('Abrindo ' + nome + ' no navegador. Depois de copiar a chave, volte ao Linear Video e toque em Colar.');
  setTimeout(() => { location.href = url; }, 900);
}
$('b-obter-chave').onclick = () => abrirSite('https://aistudio.google.com/apikey', 'o site do Google AI Studio');
$('b-obter-pixabay').onclick = () => abrirSite('https://pixabay.com/api/docs/', 'o site do Pixabay');
$('b-obter-pexels').onclick = () => abrirSite('https://www.pexels.com/api/', 'o site do Pexels');
$('cf-modelo').onchange = () => { CFG.modelo = $('cf-modelo').value; salvar(); };
$('cf-modelo-imagem').onchange = () => { CFG.modeloImagem = $('cf-modelo-imagem').value; salvar(); };
for (const [campo, nome] of [['pixabay', 'Pixabay'], ['pexels', 'Pexels']]) {
  $('cf-' + campo).onchange = () => { CFG[campo] = $('cf-' + campo).value.trim(); salvar(); anunciar(CFG[campo] ? 'Chave do ' + nome + ' guardada.' : 'Chave do ' + nome + ' apagada.'); };
  $('b-colar-' + campo).onclick = () => {
    const t = A ? A.colar().trim() : '';
    if (!t) { anunciar('A área de transferência está vazia.'); return; }
    CFG[campo] = t; salvar(); desenharConfig(); anunciar('Chave do ' + nome + ' colada e guardada.');
  };
}
$('cf-qualidade').onchange = () => { CFG.qualidade = $('cf-qualidade').value; salvar(); };
$('cf-revisar').onchange = () => { CFG.revisar = $('cf-revisar').value; salvar(); anunciar(CFG.revisar === 'nao' ? 'Sem revisão automática.' : 'O vídeo será revisado sozinho depois de exportar.'); };
$('cf-guia-antes').onchange = () => { CFG.guiaAntes = $('cf-guia-antes').value; salvar(); };

$('b-gravar').onclick = botaoGravar;
$('b-pausar').onclick = botaoPausar;
$('b-enquadramento').onclick = () => {
  if (!ultimoGuia) { anunciar(cameraAberta ? 'Ainda sem imagem da câmera.' + diagnosticoCamera() : 'A câmera não está aberta.'); return; }
  const t = guiaTexto(ultimoGuia).texto; ultimaFalaGuia = t; $('gr-situacao').textContent = t; anunciar(t);
};
$('b-descrever-camera').onclick = () => descrever('camera');
$('b-tempo-gravado').onclick = () => anunciar(gravando && A ? falarTempo(A.tempoGravado()) + (pausado ? ', pausado' : '') + '.' : 'Não está gravando.');
$('b-trocar-camera').onclick = () => {
  if (gravando) return;
  CFG.frente = !CFG.frente; salvar();
  $('b-trocar-camera').textContent = CFG.frente ? 'Usar a câmera de trás' : 'Usar a câmera da frente';
  if (A) abrirCam(CFG.frente, CFG.qualidade);
};
$('gr-alvo').onchange = () => { CFG.alvo = $('gr-alvo').value; salvar(); };
$('gr-guia').onchange = () => { CFG.guiaGravando = $('gr-guia').value; CFG.guiaEscolhido = true; salvar(); };
$('b-voltar-gravar').onclick = sairDaGravacao;
$('b-modo').onclick = () => {
  if (gravando || contagem) { anunciar('Pare antes de trocar.'); return; }
  modoCamera = modoCamera === 'foto' ? 'video' : 'foto';
  desenharModo();
  anunciar(modoCamera === 'foto' ? 'Modo foto.' : 'Modo vídeo.');
  if (A && cameraAberta) { calarCamera = true; abrirCam(CFG.frente, CFG.qualidade); }
};

$('b-pr-gravar').onclick = () => abrirGravacao(P);
$('b-pr-importar').onclick = () => { destinoArquivos = P; if (A) A.escolherVideos(); };
$('b-musica').onclick = () => { if (A) A.escolherMusica(); };
$('b-tirar-musica').onclick = () => { lembrar(); P.musica = null; salvar(); desenharProjeto(); anunciar('Música tirada.'); };
let ouvindoMusica = false;
$('b-ouvir-musica').onclick = () => {
  if (!A || !P.musica) return;
  if (!ouvindoMusica) { A.abrirTocador(P.musica.uri, P.musica.ini || 0, 0, P.musica.volume / 100); A.tocar(); ouvindoMusica = true; $('b-ouvir-musica').textContent = 'Parar a música'; }
  else { A.fecharTocador(); ouvindoMusica = false; $('b-ouvir-musica').textContent = 'Ouvir a música'; }
};
$('pr-vol-musica').onchange = () => {
  if (!P.musica) return;
  lembrar(); P.musica.volume = +$('pr-vol-musica').value; salvar();
  if (ouvindoMusica && A) A.volumeTocador(P.musica.volume / 100);
};
$('b-exportar').onclick = () => { pararMusica(); abrirExportar(); };
$('b-fundo').onclick = () => { pararMusica(); abrirFundo(); };
$('b-desc-fundo').onclick = descreverFundo;
$('b-tirar-fundo').onclick = () => { lembrar(); P.fundo = null; salvar(); desenharProjeto(); anunciar('Fundo tirado. Os clipes voltam ao fundo real.'); };
$('b-fu-desfocar').onclick = () => usarFundo({ tipo: 'desfocar' });
$('b-fu-cor').onclick = () => { const s = $('fu-cor'); usarFundo({ tipo: 'cor', cor: s.value, nomeCor: s.options[s.selectedIndex].text.toLowerCase() }); };
$('b-fu-galeria').onclick = () => { if (A) A.escolherFundo(); };
$('fu-fonte').onchange = () => { CFG.fonteFundo = $('fu-fonte').value; salvar(); };
$('b-fu-buscar').onclick = buscarFundos;
$('fu-termo').onkeydown = ev => { if (ev.key === 'Enter') buscarFundos(); };
$('b-fu-gerar').onclick = gerarFundo;
$('b-voltar-fundo').onclick = () => abrirProjeto(P, 'b-fundo');
$('b-desfazer').onclick = () => { if (desfazer()) desenharProjeto(); };
$('b-renomear').onclick = async () => {
  const n = await perguntar('Novo nome do projeto', P.nome);
  $('b-renomear').focus();
  if (n === null || !n.trim()) return;
  lembrar(); P.nome = n.trim().slice(0, 80); salvar(); desenharProjeto(); anunciar('Nome trocado.');
};
let confirmaApagar = 0;
$('b-apagar-projeto').onclick = () => {
  if (Date.now() - confirmaApagar > 6000) { confirmaApagar = Date.now(); $('b-apagar-projeto').textContent = 'Confirmar: apagar o projeto ' + P.nome; anunciar('Toque de novo para confirmar. As gravações deste projeto também serão apagadas; os vídeos da galeria não.'); return; }
  confirmaApagar = 0;
  for (const c of P.clipes) if (c.origem === 'gravado' && A && !projetos.some(p => p !== P && p.clipes.some(x => x.uri === c.uri))) A.apagarGravacao(c.uri);
  const n = P.nome;
  projetos = projetos.filter(p => p !== P); P = null; salvar();
  $('b-apagar-projeto').textContent = 'Apagar o projeto';
  desenharInicio(); mostrar('projetos'); anunciar('Projeto ' + n + ' apagado.');
};
function pararMusica() { if (ouvindoMusica && A) { A.fecharTocador(); ouvindoMusica = false; $('b-ouvir-musica').textContent = 'Ouvir a música'; } }
$('b-voltar-projeto').onclick = () => { const id = P && P.id; pararMusica(); desenharInicio(); mostrar('projetos', id && $('proj-' + id) ? 'proj-' + id : 'b-projeto-criar'); };
$('b-porta-gravar').onclick = () => mostrar('gravarmenu');
$('b-voltar-gravarmenu').onclick = () => mostrar('inicio', 'b-porta-gravar');
$('b-porta-projetos').onclick = () => { desenharInicio(); mostrar('projetos'); };
$('b-voltar-projetos').onclick = () => mostrar('inicio', 'b-porta-projetos');
$('b-projeto-criar').onclick = async () => {
  const n = await perguntar('Nome do projeto', '');
  if (n === null) return;
  const p = novoProjeto(n.trim() || undefined);
  abrirProjeto(p);
  anunciar('Projeto ' + p.nome + ' criado. Ele está vazio: grave, traga clipes ou use a montagem.');
};

$('b-tocar').onclick = () => {
  if (!A) return;
  if (A.tocando()) { A.pausar(); $('b-tocar').textContent = 'Tocar'; anunciar('Parado em ' + falarTempo(pos()) + '.'); }
  else { A.tocar(); $('b-tocar').textContent = 'Parar'; }
};
window.clipeAcabou = () => { $('b-tocar').textContent = 'Tocar'; if (telaAtual === 'clipe') anunciar('Fim do clipe.'); };
window.trechoAcabou = () => { $('b-tocar').textContent = 'Tocar'; anunciar('Fim do trecho.'); };
window.tocadorErro = m => anunciar('Não consegui tocar: ' + m);
$('b-v5').onclick = () => andar(-5000);
$('b-a5').onclick = () => andar(5000);
$('b-v1').onclick = () => andar(-1000);
$('b-a1').onclick = () => andar(1000);
$('b-onde').onclick = () => anunciar(falarTempo(pos()) + ' de ' + falarTempo(duracaoClipe(C())) + '.' + (marcaA !== null ? ' Trecho marcado desde ' + falarTempo(marcaA) + (marcaB !== null ? ' até ' + falarTempo(marcaB) : '') + '.' : ''));
$('b-ir').onclick = async () => {
  const r = await perguntar('Ir para qual tempo? Escreva minutos e segundos, como 1:30, ou só os segundos, como 45.', '', 'decimal');
  $('b-ir').focus();
  if (r === null) return;
  const m = /^\s*(?:(\d+)\s*[:.,h ]\s*)?(\d+(?:[.,]\d+)?)\s*$/.exec(r);
  if (!m) { anunciar('Não entendi o tempo.'); return; }
  const ms = ((+m[1] || 0) * 60 + parseFloat(m[2].replace(',', '.'))) * 1000;
  const alvo = Math.min(ms, duracaoClipe(C()));
  if (A) A.irPara(alvo);
  anunciar(falarTempo(alvo) + '.');
};
$('b-inicio-clipe').onclick = () => { if (A) A.irPara(0); anunciar('Começo do clipe.'); };
$('b-desc-momento').onclick = () => descrever('momento');
$('b-desc-clipe').onclick = () => descrever('clipe');
// Sem argumento de propósito: o clique entregaria o evento no lugar da posição (o cursor nativo passa a posição dele).
$('b-comecar-aqui').onclick = () => comecarAqui();
$('b-terminar-aqui').onclick = () => terminarAqui();
$('b-dividir').onclick = () => dividir();
function marcarA(p = pos()) {
  marcaA = p; desenharClipe();
  anunciar('Começo do trecho em ' + falarTempo(marcaA) + '.' + (marcaB === null ? ' Agora ande até o fim do trecho e marque o fim.' : ''));
}
function marcarB(p = pos()) {
  marcaB = p; desenharClipe();
  anunciar('Fim do trecho em ' + falarTempo(marcaB) + '.' + (marcaA === null ? ' Falta marcar o começo.' : ' Trecho de ' + falarTempo(Math.abs(marcaB - marcaA)) + '. Ouça para conferir, ou tire.'));
}
$('b-marca-a').onclick = () => marcarA();
$('b-marca-b').onclick = () => marcarB();
$('b-ouvir-trecho').onclick = () => { if (A && marcaA !== null && marcaB !== null) A.trecho(Math.min(marcaA, marcaB), Math.max(marcaA, marcaB)); };
$('b-tirar-trecho').onclick = tirarTrecho;

$('cf-yt-wifi').onchange = () => { CFG.ytSoWifi = $('cf-yt-wifi').checked; salvar(); anunciar($('cf-yt-wifi').checked ? 'Só no Wi-Fi.' : 'Baixa também nos dados móveis.'); };
$('cf-destino').onchange = () => { CFG.destino = $('cf-destino').value; salvar(); anunciar('Guardado.'); };

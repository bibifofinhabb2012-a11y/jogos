'use strict';
// ---------- cursor de precisão (tela nativa, 3.5) ----------
// A tela nativa dá a posição exata e o som; quem aplica cada corte é o código acima, com desfazer e textos acompanhando.
function estadoCursor(posNova) {
  const c = C();
  return {
    uri: c.uri, ini: c.ini, fim: c.fim, volume: c.volume, vel: vel(c),
    clipe: iClipe + 1, total: P.clipes.length,
    marcaA: marcaA === null ? -1 : marcaA, marcaB: marcaB === null ? -1 : marcaB,
    pos: Math.max(0, Math.min(posNova, duracaoClipe(c)))
  };
}
$('b-cursor-clipe').onclick = () => {
  if (!A || !A.abrirCursorClipe) { anunciar('O cursor de precisão só existe no app instalado.'); return; }
  const c = C();
  if (!c || c.imagem) { anunciar('O cursor de precisão é só para clipes de vídeo.'); return; }
  A.abrirCursorClipe(JSON.stringify(estadoCursor(pos())));
};
window.cursorAcao = (acao, p) => {
  if (!A) return;
  if (!P || iClipe < 0 || !C() || C().imagem) { A.cursorAtualizar('', 'O clipe não está aberto no app. Feche o cursor e abra de novo pelo clipe.'); return; }
  p = Math.round(+p || 0);
  const mudanca = () => JSON.stringify([C().ini, C().fim, P.clipes.length]);
  const antes = mudanca();
  capturaFala = [];
  let posNova = p, fechar = false;
  try {
    if (acao === 'comecar') { comecarAqui(p); if (mudanca() !== antes) posNova = 0; }
    else if (acao === 'terminar') terminarAqui(p);
    else if (acao === 'dividir') dividir(p);
    else if (acao === 'marcarA') marcarA(p);
    else if (acao === 'marcarB') marcarB(p);
    else if (acao === 'tirarTrecho') {
      if (marcaA === null || marcaB === null) anunciar('Marque o começo e o fim do trecho primeiro.');
      else { const a = Math.min(marcaA, marcaB); tirarTrecho(); if (mudanca() !== antes) posNova = a; }
    } else if (acao === 'desfazer') {
      const id = C().id;
      if (desfazer()) {
        const i = P.clipes.findIndex(c => c.id === id);
        if (i < 0) { if (A) A.fecharTocador(); abrirProjeto(P); anunciar('Esse clipe deixou de existir. Voltando ao projeto.'); fechar = true; }
        else { iClipe = i; recarregarTocador(0); desenharClipe(); }
      }
    } else anunciar('Ação desconhecida: ' + acao + '.');
  } catch (e) { anunciar('Erro ao aplicar ' + acao + ': ' + e.message); }
  const fala = capturaFala.join(' ');
  capturaFala = null;
  A.cursorAtualizar(JSON.stringify(fechar ? { fechar: true } : estadoCursor(posNova)), fala);
};
window.cursorFechou = () => {
  if (telaAtual !== 'clipe' || !P || iClipe < 0 || !C()) return;
  anunciar('De volta ao clipe ' + (iClipe + 1) + '.');
  setTimeout(() => { const b = $('b-cursor-clipe'); if (b && !b.hidden) b.focus(); }, 350);
};
$('cl-volume').onchange = () => {
  lembrar(); C().volume = +$('cl-volume').value; salvar();
  if (A) A.volumeTocador(Math.min(1, C().volume / 100));
  anunciar(C().volume > 100 ? 'O som vai sair mais alto no vídeo final. Aqui no editor, toca no máximo do celular.' : 'Volume trocado.');
};
$('cl-filtro').onchange = () => { const s = $('cl-filtro'); mudarEfeito('filtro', s.value, s.value === 'nenhum' ? 'Sem filtro.' : 'Filtro ' + s.options[s.selectedIndex].text.split(':')[0].toLowerCase() + '. Aparece no vídeo exportado.'); };
$('cl-mascara').onchange = () => { const v = $('cl-mascara').value; mudarEfeito('mascara', v, v === 'nenhuma' ? 'Sem máscara.' : 'Máscara de ' + v + '. Aparece no vídeo exportado, em cada rosto que a câmera pegar de frente. Confira com "Descrever" no vídeo pronto.'); };
$('cl-acessorio').onchange = () => { const v = $('cl-acessorio').value; mudarEfeito('acessorio', v, v === 'nenhum' ? 'Sem acessório.' : NOMES_ACESSORIO[v][0].toUpperCase() + NOMES_ACESSORIO[v].slice(1) + '. Aparece no vídeo exportado. Dá para juntar com uma máscara de bicho.'); };
$('cl-brilho').onchange = () => mudarEfeito('brilho', +$('cl-brilho').value, 'Brilho ' + $('cl-brilho').options[$('cl-brilho').selectedIndex].text.toLowerCase() + '.');
$('cl-contraste').onchange = () => mudarEfeito('contraste', +$('cl-contraste').value, 'Contraste ' + $('cl-contraste').options[$('cl-contraste').selectedIndex].text.toLowerCase() + '.');
$('cl-zoom').onchange = () => mudarEfeito('zoom', +$('cl-zoom').value, $('cl-zoom').options[$('cl-zoom').selectedIndex].text + '. Confira com "Descrever" no vídeo exportado se ninguém ficou cortado.');
$('cl-velocidade').onchange = () => { const v = +$('cl-velocidade').value; mudarEfeito('velocidade', v, $('cl-velocidade').options[$('cl-velocidade').selectedIndex].text + '. O clipe fica com ' + falarTempo(duracaoClipe(C()) / v) + '.'); };
$('cl-entrada').onchange = () => mudarEfeito('entrada', +$('cl-entrada').value, 'Entrada: ' + $('cl-entrada').options[$('cl-entrada').selectedIndex].text.toLowerCase() + '.');
$('cl-saida').onchange = () => mudarEfeito('saida', +$('cl-saida').value, 'Saída: ' + $('cl-saida').options[$('cl-saida').selectedIndex].text.toLowerCase() + '.');
$('cl-usa-fundo').onchange = () => { lembrar(); C().fundo = $('cl-usa-fundo').value === 'sim'; salvar(); desenharClipe(); anunciar(C().fundo ? 'Este clipe usa o fundo do projeto.' : 'Este clipe mantém o fundo real.'); };
$('cl-pulso').onchange = () => mudarEfeito('pulsoLigado', $('cl-pulso').value === 'sim', $('cl-pulso').value === 'sim' ? 'Zoom no ritmo ligado. Aparece no vídeo exportado e em Tocar o projeto inteiro.' : 'Zoom no ritmo desligado.');
$('cl-abaixar').onchange = () => {
  lembrar(); C().abaixarMusica = $('cl-abaixar').value === 'sim'; salvar(); desenharClipe();
  anunciar(C().abaixarMusica ? 'A música fica mais baixa durante este clipe.' : 'Música normal neste clipe.');
};
function mudarTransicao() {
  const c = C(), tipo = $('cl-transicao').value;
  lembrar();
  if (tipo === 'nenhuma') delete c.transicao;
  else c.transicao = { tipo, dur: Math.min(+$('cl-trans-dur').value || 500, Math.max(250, Math.round(duracaoClipe(c) / 2))) };
  salvar(); desenharClipe();
  anunciar(tipo === 'nenhuma' ? 'Corte seco.' : 'Transição ' + NOMES_TRANSICAO[tipo] + ', ' + falarTempo(c.transicao.dur) + '. Aparece no vídeo exportado e em Tocar o projeto inteiro.');
}
$('cl-transicao').onchange = mudarTransicao;
$('cl-trans-dur').onchange = mudarTransicao;
$('b-tirar-efeitos').onclick = () => {
  lembrar(); const c = C(); c.efeitos = {}; delete c.transicao; salvar();
  if (A) A.velocidadeTocador(1);
  desenharClipe(); anunciar('Efeitos tirados deste clipe.');
};
$('b-novo-texto').onclick = () => abrirTexto(-1);
$('b-salvar-texto').onclick = guardarTexto;
$('b-apagar-texto').onclick = () => {
  lembrar(); C().textos.splice(iTexto, 1); salvar(); desenharClipe(); mostrar('clipe', 'b-novo-texto'); anunciar('Texto apagado.');
};
$('b-voltar-texto').onclick = () => mostrar('clipe', 'b-novo-texto');
function trocarDeLugar(d) {
  const j = iClipe + d;
  if (j < 0 || j >= P.clipes.length) { anunciar(d < 0 ? 'Já é a primeira cena.' : 'Já é a última cena.'); return; }
  lembrar('mover a cena ' + (iClipe + 1));
  [P.clipes[iClipe], P.clipes[j]] = [P.clipes[j], P.clipes[iClipe]];
  iClipe = j; salvar(); desenharClipe();
  anunciar('Agora é o clipe ' + (iClipe + 1) + ' de ' + P.clipes.length + '.');
}
$('b-mover-antes').onclick = () => trocarDeLugar(-1);
$('b-mover-depois').onclick = () => trocarDeLugar(1);
let confirmaClipe = 0;
$('b-apagar-clipe').onclick = () => {
  if (Date.now() - confirmaClipe > 6000) { confirmaClipe = Date.now(); $('b-apagar-clipe').textContent = 'Confirmar: apagar este clipe'; anunciar('Toque de novo para confirmar. Dá para desfazer depois.'); return; }
  confirmaClipe = 0; $('b-apagar-clipe').textContent = 'Apagar este clipe';
  lembrar(); P.clipes.splice(iClipe, 1); salvar();
  if (A) A.fecharTocador();
  abrirProjeto(P); anunciar('Clipe apagado.');
};
$('b-desfazer-clipe').onclick = () => {
  const id = C().id;
  if (!desfazer()) return;
  const i = P.clipes.findIndex(c => c.id === id);
  if (i < 0) { if (A) A.fecharTocador(); abrirProjeto(P); return; }
  iClipe = i; recarregarTocador(0); desenharClipe();
};
$('b-voltar-clipe').onclick = () => {
  if (A) A.fecharTocador();
  $('b-tocar').textContent = 'Tocar';
  const c = C(); abrirProjeto(P, c ? 'clipe-' + c.id : null);
};

$('b-comecar-export').onclick = comecarExport;
$('b-cancelar-export').onclick = () => { if (A) A.cancelarExportacao(); exportandoAgora = false; $('b-cancelar-export').hidden = true; $('b-comecar-export').hidden = false; $('ex-progresso').textContent = 'Exportação cancelada.'; anunciar('Exportação cancelada.'); };
$('b-compartilhar').onclick = () => { if (A && exportado) A.compartilhar(exportado.uri); };
let ouvindoPronto = false;
$('b-ouvir-pronto').onclick = () => {
  if (!A || !exportado) return;
  if (!ouvindoPronto) { A.abrirTocador(exportado.uri, 0, 0, 1); A.tocar(); ouvindoPronto = true; $('b-ouvir-pronto').textContent = 'Parar'; }
  else { A.fecharTocador(); ouvindoPronto = false; $('b-ouvir-pronto').textContent = 'Ouvir o vídeo pronto'; }
};
$('b-voltar-exportar').onclick = () => {
  if (exportandoAgora) { anunciar('A exportação continua. Para parar, use Cancelar.'); return; }
  if (ouvindoPronto && A) { A.fecharTocador(); ouvindoPronto = false; $('b-ouvir-pronto').textContent = 'Ouvir o vídeo pronto'; }
  abrirProjeto(P, 'b-exportar');
};

// voltar do Android
window.voltarAndroid = () => {
  if ($('pergunta').open) { $('pg-cancelar').click(); return true; }
  const mapa = { ajustes: 'b-voltar-ajustes', bipes: 'b-voltar-bipes', live: 'b-voltar-live', fundo: 'b-voltar-fundo', gravar: 'b-voltar-gravar', projeto: 'b-voltar-projeto', gravarmenu: 'b-voltar-gravarmenu', youtube: 'b-voltar-youtube', projetos: 'b-voltar-projetos', clipe: 'b-voltar-clipe', texto: 'b-voltar-texto', exportar: 'b-voltar-exportar', config: 'b-voltar-config', ajuda: 'b-voltar-ajuda', ia: 'b-voltar-ia', fotos: 'b-voltar-fotos', foto: 'b-voltar-foto', montagem: 'b-voltar-montagem', slides: 'b-voltar-slides', som: 'b-voltar-som', audio: 'b-voltar-audio' };
  // 4.1: com uma faixa aberta, o Voltar leva de volta ao Áudio e não para fora do projeto
  if (telaAtual === 'projeto' && typeof idxFaixa === 'function' && idxFaixa(abaAtual) >= 0 && $('b-fx-voltar')) { $('b-fx-voltar').click(); return true; }
  if (!mapa[telaAtual]) return false;
  $(mapa[telaAtual]).click();
  return true;
};
window.aoSair = () => { $('b-tocar').textContent = 'Tocar'; };
// tela bloqueada ou app em segundo plano: fora da live, a câmera desliga (e a gravação para, guardando o clipe)
let reabrirEm = null;
window.telaApagou = () => {
  if (liveNoAr || liveComecando) return;
  const onde = telaAtual === 'bipes' ? origemAjustes : cam();
  if ((onde !== 'gravar' && onde !== 'live') || !cameraAberta) return;
  if (contagem) { clearInterval(contagem); contagem = null; $('b-gravar').textContent = 'Começar a gravar'; }
  luzTela(false);
  cameraAberta = false; ultimoGuia = null; reabrirEm = onde;
};
window.telaVoltou = () => {
  const onde = reabrirEm; reabrirEm = null;
  if (!onde || liveNoAr || liveComecando) return;
  if (telaAtual !== onde && telaAtual !== 'ajustes' && telaAtual !== 'bipes') return;
  setTimeout(() => { if (!cameraAberta && !gravando) abrirCam(CFG.frente, onde === 'live' ? '720' : CFG.qualidade); }, 400);
};

'use strict';
// ---------- começo ----------
aplicarAparencia();
garantirExemplo();
desenharInicio();
atualizarPortaContinuar();
mostrar('inicio');
if (A) {
  const r = A.videoRecebido();
  if (r) window.videoRecebido(r);
}

// ---------- Atualização automática (2.7) ----------
// Atualizar.java lê downloads/cena-falada.json do repositório público, baixa, confere a assinatura e instala.
(() => {
  const temAt = !!(A && A.atualizacaoVerificar);
  if (!CFG.atualizar) CFG.atualizar = 'sozinho';
  let procurandoAt = 0, nova = null, baixada = false, baixandoAt = false, falarResultado = false, tentouInstalar = false, esperaInstalar = 0;
  const nomeVersao = () => (A && A.versao ? A.versao() : '');
  const mb = j => j && j.tamanho ? ' (' + Math.round(j.tamanho / 1e6) + ' megabytes)' : '';
  const ocupado = () => !['inicio', 'gravarmenu', 'projetos'].includes(telaAtual) || gravando || liveNoAr || liveComecando || wcConectada || exportandoAgora || (document.querySelector('dialog[open]') !== null);

  function desenhar() {
    $('cf-atualizar').value = CFG.atualizar;
    const v = nomeVersao();
    if (!temAt) { $('at-estado').textContent = 'Atualização só no app instalado.'; $('at-procurar').hidden = true; }
    else if (baixandoAt) { /* o progresso escreve */ }
    else if (nova && baixada) $('at-estado').textContent = 'Versão instalada: ' + v + '. A versão ' + nova.versionName + ' já foi baixada e está pronta para instalar.';
    else if (nova) $('at-estado').textContent = 'Versão instalada: ' + v + '. Há uma versão nova: ' + nova.versionName + mb(nova) + '.';
    else if (!$('at-estado').textContent) $('at-estado').textContent = 'Versão instalada: ' + v + '.';
    $('at-baixar').hidden = !nova || baixandoAt;
    if (nova) $('at-baixar').textContent = (baixada ? 'Instalar a versão ' : 'Baixar e instalar a versão ') + nova.versionName + (baixada ? '' : mb(nova));
    // no início, o botão aparece quando precisa de um toque (só avisar, sem Wi-Fi ou falta permissão)
    const precisaToque = nova && (CFG.atualizar !== 'sozinho' || !nova.podeInstalar || (!baixada && !nova.redeLivre) || tentouInstalar);
    $('b-atualizar').hidden = !precisaToque || baixandoAt;
    if (nova) $('b-atualizar').textContent = 'Atualizar o Linear Video para a versão ' + nova.versionName;
  }
  const desenharConfigAntes = desenharConfig;
  desenharConfig = function () { desenharConfigAntes(); desenhar(); };

  function procurar(falando) {
    if (!temAt) return;
    // 4.1: o botão não fica desabilitado enquanto procura (o TalkBack perdia o foco); um segundo toque só avisa
    if (procurandoAt && Date.now() - procurandoAt < 30000) { if (falando) { falarResultado = true; anunciar('Ainda procurando a atualização.'); } return; }
    falarResultado = falando;
    procurandoAt = Date.now();
    if (falando) { $('at-estado').textContent = 'Procurando…'; anunciar('Procurando atualização.'); }
    A.atualizacaoVerificar();
  }
  function baixar() { if (baixandoAt) return; baixandoAt = true; desenhar(); A.atualizacaoBaixar(); }
  function instalar(porToque) {
    if (!nova || !baixada) return;
    if (!A.atualizacaoPodeInstalar()) {
      A.atualizacaoPermitir();
      anunciar('Antes, o Android precisa deixar o Linear Video instalar atualizações. Abri o ajuste: ative Permitir desta fonte, volte ao app e toque de novo em Atualizar.');
      return;
    }
    tentouInstalar = true;
    anunciar('Atualizando o Linear Video para a versão ' + nova.versionName + '. O app fecha sozinho por um instante e avisa por notificação quando terminar.' +
      (nova.semPerguntar ? '' : ' O Android vai perguntar se quer atualizar: toque em Atualizar.'));
    setTimeout(() => A.atualizacaoInstalar(), porToque ? 2500 : 6000);
  }
  // instala sozinho quando o app está parado no início (confere a cada 15 segundos)
  function talvezInstalar() {
    clearTimeout(esperaInstalar);
    if (CFG.atualizar !== 'sozinho' || !nova || !baixada || tentouInstalar || !nova.podeInstalar) { desenhar(); return; }
    if (ocupado() || Date.now() - ultimoAnuncio < 8000) { esperaInstalar = setTimeout(talvezInstalar, 15000); return; }
    instalar(false);
  }

  window.atualizacaoVerificada = (json, erro) => {
    procurandoAt = 0;
    const falando = falarResultado; falarResultado = false;
    if (!json) { if (falando) { $('at-estado').textContent = 'Não consegui procurar: ' + erro; anunciar('Não consegui procurar a atualização: ' + erro); } return; }
    let j = {}; try { j = JSON.parse(json); } catch (e) { j = {}; }
    CFG.atualizacaoVista = Date.now(); salvar();
    if (Number(j.versionCode) > Number(j.instalada || A.versaoNumero())) {
      nova = j; baixada = !!j.baixada;
      const nov = j.novidades ? ' Novidades: ' + j.novidades : '';
      if (falando) {
        anunciar('Há uma versão nova: ' + j.versionName + '.' + nov + ' Toque em ' + (baixada ? 'Instalar.' : 'Baixar e instalar.'));
        desenhar(); setTimeout(() => $('at-baixar').focus(), 150);
      } else if (CFG.atualizar === 'sozinho') {
        if (baixada) talvezInstalar();
        else if (j.redeLivre) baixar();
        else { desenhar(); if (!CFG.avisouSemWifi || CFG.avisouSemWifi !== j.versionCode) { CFG.avisouSemWifi = j.versionCode; salvar(); setTimeout(() => anunciar('Há uma versão nova do Linear Video, a ' + j.versionName + mb(j) + '. Para não gastar seus dados, eu baixo quando estiver no Wi-Fi. Se quiser agora, toque em Atualizar, no início.'), 2500); } }
      } else {
        desenhar();
        setTimeout(() => anunciar('Há uma versão nova do Linear Video, a ' + j.versionName + '. Para atualizar, toque em Atualizar, no início.'), 2500);
      }
    } else {
      nova = null; baixada = false;
      $('at-estado').textContent = 'Versão instalada: ' + nomeVersao() + '. É a mais nova.';
      desenhar();
      if (falando) anunciar('O Linear Video já está na versão mais nova, a ' + nomeVersao() + '.');
    }
  };
  window.atualizacaoProgresso = p => {
    $('at-estado').textContent = 'Baixando a versão nova: ' + p + '%.';
    if (telaAtual === 'config' && p > 0 && p < 100 && p % 30 < 10) anunciar('Baixando, ' + p + ' por cento.');
  };
  window.atualizacaoBaixada = (ok, erro) => {
    baixandoAt = false;
    if (ok) {
      baixada = true;
      $('at-estado').textContent = 'A versão ' + (nova ? nova.versionName : 'nova') + ' foi baixada e conferida.';
      if (falarResultado || CFG.atualizar !== 'sozinho' || tentouInstalar) { desenhar(); instalar(true); }
      else { if (nova && !nova.podeInstalar) setTimeout(() => anunciar('A versão ' + nova.versionName + ' do Linear Video está pronta. Para o app se atualizar sozinho daqui em diante, toque em Atualizar, no início: o Android vai pedir uma permissão, só desta vez.'), 2500); talvezInstalar(); }
    } else {
      $('at-estado').textContent = 'Não consegui baixar: ' + erro;
      desenhar();
      if (telaAtual === 'config' || CFG.atualizar !== 'sozinho') anunciar('Não consegui baixar a atualização: ' + erro);
    }
  };
  window.atualizacaoResultado = (tipo, erro) => {
    if (tipo === 'perguntar') return; // o Android mostrou a pergunta
    tentouInstalar = true; // não insiste sozinho; fica o botão no início
    if (tipo === 'permissao') { if (nova) nova.podeInstalar = false; anunciar('Falta permitir que o Linear Video instale atualizações. Abri o ajuste: ative Permitir desta fonte, volte e toque em Atualizar, no início.'); }
    else if (tipo === 'cancelada') anunciar('Atualização cancelada. Quando quiser, toque em Atualizar, no início.');
    else anunciar('Não consegui instalar a atualização' + (erro ? ': ' + erro : '.') + ' Tente pelo botão Atualizar, no início.');
    desenhar();
  };

  $('cf-atualizar').onchange = () => {
    CFG.atualizar = $('cf-atualizar').value; salvar(); desenhar();
    anunciar({ sozinho: 'O app vai se atualizar sozinho.', avisar: 'O app só vai avisar das versões novas.', nao: 'O app não vai procurar sozinho.' }[CFG.atualizar]);
  };
  $('at-procurar').onclick = () => procurar(true);
  $('at-baixar').onclick = () => { falarResultado = true; tentouInstalar = false; if (baixada) instalar(true); else { anunciar('Baixando a versão ' + nova.versionName + '. Pode levar um minuto.'); baixar(); } };
  $('b-atualizar').onclick = () => {
    if (!nova) return;
    tentouInstalar = false; falarResultado = true;
    if (baixada) instalar(true); else { anunciar('Baixando a versão ' + nova.versionName + '. Eu aviso quando estiver pronta.'); baixar(); }
  };

  // procura uma vez por dia: ao abrir e ao voltar ao app
  function procurarSeFaz() {
    if (temAt && CFG.atualizar !== 'nao' && Date.now() - (Number(CFG.atualizacaoVista) || 0) > 20 * 3600e3) setTimeout(() => procurar(false), 8000);
    else if (nova && baixada) talvezInstalar();
  }
  const telaVoltouAntes = window.telaVoltou;
  window.telaVoltou = (...a) => { if (telaVoltouAntes) telaVoltouAntes(...a); procurarSeFaz(); };

  // acabou de atualizar?
  if (temAt) {
    let fim = '';
    try { fim = A.atualizacaoAcabou(); } catch (e) { fim = ''; }
    if (fim) {
      let f = {}; try { f = JSON.parse(fim); } catch (e) { f = {}; }
      setTimeout(() => anunciar('O Linear Video foi atualizado para a versão ' + (f.versao || nomeVersao()) + '.' + (f.novidades ? ' Novidades: ' + f.novidades : '')), 2500);
    }
  }
  procurarSeFaz();
  desenhar();
})();

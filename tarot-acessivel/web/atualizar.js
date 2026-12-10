// Atualizar o app pelo próprio app (versão 1.13). O Android (Atualizar.java) lê downloads/tarot-acessivel.json
// do repositório público, baixa o APK, confere e abre o instalador; aqui ficam os botões e as falas.
(() => {
  const temAtualizar = !!A.atualizacaoVerificar;
  if (!A.atualizacaoVerificar) {
    // no navegador (testes): finge um site com a versão 99
    Object.assign(A, {
      versaoNumero: () => 13,
      atualizacaoVerificar: () => setTimeout(() => window.atualizacaoVerificada(window.__teste && window.__teste.semInternet ? '' : JSON.stringify({ versionCode: 99, versionName: '9.9', tamanho: 17000000, instalada: 13 }), window.__teste && window.__teste.semInternet ? 'sem internet.' : ''), 30),
      atualizacaoBaixar: () => {
        if (window.__teste) window.__teste.baixou = true;
        [0, 50, 100].forEach((p, i) => setTimeout(() => window.atualizacaoProgresso(p), 20 + i * 20));
        setTimeout(() => window.atualizacaoBaixada(true, ''), 100);
      }
    });
  }
  if (CFG.avisarAtualizacao === undefined) CFG.avisarAtualizacao = true;
  let nova = null, procurandoSemFalar = false;

  function mostrar() {
    const v = A.versao();
    $('at-avisar').checked = CFG.avisarAtualizacao !== false;
    if (nova) {
      $('at-estado').textContent = 'Versão instalada: ' + v + '. Há uma versão nova: ' + nova.versionName + '.';
      $('at-baixar').textContent = 'Baixar e instalar a versão ' + nova.versionName + (nova.tamanho ? ' (' + Math.round(nova.tamanho / 1e6) + ' MB)' : '');
    } else if (!$('at-estado').textContent) $('at-estado').textContent = 'Versão instalada: ' + v + '.';
    $('at-baixar').hidden = !nova;
    $('b-atualizar').hidden = !nova;
    if (nova) $('b-atualizar').textContent = 'Atualizar o Ânima para a versão ' + nova.versionName;
  }
  const prepararAntes = PREPARAR.ajustes;
  PREPARAR.ajustes = () => { if (prepararAntes) prepararAntes(); mostrar(); };

  window.atualizacaoVerificada = (json, erro) => {
    const calado = procurandoSemFalar;
    procurandoSemFalar = false;
    $('at-procurar').disabled = false;
    if (!json) {
      if (!calado) { $('at-estado').textContent = 'Não consegui procurar: ' + erro; falar('Não consegui procurar a atualização: ' + erro, true); }
      return;
    }
    let j = {};
    try { j = JSON.parse(json); } catch (e) { j = {}; }
    CFG.atualizacaoVista = Date.now(); salvarCfg();
    if (Number(j.versionCode) > Number(j.instalada || A.versaoNumero())) {
      nova = j;
      mostrar();
      if (calado) setTimeout(() => falar('Há uma versão nova do Ânima, a ' + j.versionName + '. Para atualizar, toque em Atualizar o Ânima, aqui no início.'), 1500);
      else { falar('Há uma versão nova: ' + j.versionName + '. Toque em Baixar e instalar.', true); setTimeout(() => $('at-baixar').focus(), 150); }
    } else {
      nova = null;
      $('at-estado').textContent = 'Versão instalada: ' + A.versao() + '. É a mais nova.';
      mostrar();
      if (!calado) falar('O Ânima já está na versão mais nova, a ' + A.versao() + '.', true);
    }
  };
  window.atualizacaoProgresso = (p) => {
    $('at-estado').textContent = 'Baixando: ' + p + '%.';
    if (p > 0 && p < 100 && p % 30 < 10) falar('Baixando, ' + p + ' por cento.');
  };
  window.atualizacaoBaixada = (ok, erro) => {
    $('at-baixar').disabled = false; $('b-atualizar').disabled = false;
    if (ok) {
      $('at-estado').textContent = 'Baixado. O Android vai perguntar se quer atualizar.';
      falar('Baixado. O Android vai perguntar se quer atualizar o Ânima: toque em Atualizar. Os baralhos, as tiragens e os ajustes continuam.', true);
    } else if (erro === 'permissao') {
      $('at-estado').textContent = 'Falta permitir que o Ânima instale atualizações.';
      falar('Antes, o Android precisa deixar o Ânima instalar atualizações. Abri o ajuste: ative Permitir desta fonte, volte e toque de novo em Baixar e instalar.', true);
    } else {
      $('at-estado').textContent = 'Não consegui atualizar: ' + erro;
      falar('Não consegui atualizar: ' + erro, true);
    }
  };

  function baixar() {
    $('at-baixar').disabled = true; $('b-atualizar').disabled = true;
    $('at-estado').textContent = 'Baixando…';
    falar('Baixando a versão ' + (nova ? nova.versionName : 'nova') + '. Pode levar um minuto.', true);
    A.atualizacaoBaixar();
  }
  $('at-procurar').onclick = () => {
    $('at-procurar').disabled = true;
    $('at-estado').textContent = 'Procurando…';
    falar('Procurando atualização.');
    A.atualizacaoVerificar();
  };
  $('at-baixar').onclick = baixar;
  $('b-atualizar').onclick = () => { if (!nova) return; ir('aj-sistema'); setTimeout(() => $('at-baixar').focus(), 200); };
  $('at-avisar').onchange = () => { CFG.avisarAtualizacao = $('at-avisar').checked; salvarCfg(); };

  // ao abrir: procura calado uma vez por dia (só no app de verdade, não no navegador)
  if (temAtualizar && CFG.avisarAtualizacao !== false && Date.now() - (Number(CFG.atualizacaoVista) || 0) > 20 * 3600e3) {
    procurandoSemFalar = true;
    setTimeout(() => A.atualizacaoVerificar(), 6000);
  }
  mostrar();
})();

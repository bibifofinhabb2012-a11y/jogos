// Ânima 1.50: bloqueio do diário (fase 9a) e cópia só do diário (fase 9c). Plano em PLANO.md, "Diário de consultas, detalhado".
// Carregado perto do fim (depois de copia.js, anima.js, consulentes.js e consulta-mesa.js).
// Usa: $, A, CFG, salvarCfg, falar, ir, pilha, telaAtual, perguntar, guardar, guardado, PREPARAR, perfilId, perfilAtual,
//      historico, consulentes, consultas, csSalvarC, csSalvarQ, csDefinirAtiva (e diario-juntar.js).
// O que é "o diário": tarot.historico, tarot.consulentes e tarot.consultas do perfil que está aberto.
// O bloqueio (Cofre.java) guarda só o hash da senha. Tela de diário fechada: Tiragens guardadas, Consulentes, um consulente e o
// arquivo. Não trava sorteio nem oráculos. O texto do diário continua sem cifra; o bloqueio é de acesso dentro do app.
'use strict';

const TEMPO_FORA_MS = 120000;                 // volta a fechar depois de 2 minutos com o app em segundo plano
const TELAS_DIARIO = new Set(['historico', 'consulentes', 'consulente', 'arquivo']);
const dbl = { abertoDe: '', saiuEm: 0 };       // abertoDe: id do perfil cujo diário está aberto agora

// no navegador (testes), uma ponte de mentira para o cofre e para a cópia do diário
if (!A.cofreEstado && window.__teste) {
  const lerC = () => { try { return JSON.parse(localStorage.getItem('teste.cofre') || '{}'); } catch (e) { return {}; } };
  const gravarC = (o) => localStorage.setItem('teste.cofre', JSON.stringify(o));
  const espera = (c) => Math.max(0, Math.ceil(((c && c.ate) || 0) - Date.now() / 1000));
  Object.assign(A, {
    cofreEstado: (p) => { const c = lerC()[p]; return JSON.stringify({ tem: !!c, modo: c ? c.modo : 'senha', erros: c ? c.erros : 0, espera: c ? espera(c) : 0, biometria: window.__teste.biometria !== false }); },
    cofreDefinir: (p, senha, modo) => { if (!/^[0-9]{4,8}$/.test(senha)) return false; const o = lerC(); o[p] = { senha, modo: modo === 'digital' ? 'digital' : 'senha', erros: 0, ate: 0 }; gravarC(o); return true; },
    cofreModo: (p, modo) => { const o = lerC(); if (!o[p]) return false; o[p].modo = modo === 'digital' ? 'digital' : 'senha'; gravarC(o); return true; },
    cofreVerificar: (p, senha) => {
      const o = lerC(), c = o[p];
      if (!c) return JSON.stringify({ ok: true, erros: 0, restam: 5, espera: 0 });
      if (espera(c) > 0) return JSON.stringify({ ok: false, erros: c.erros, restam: 0, espera: espera(c) });
      if (senha === c.senha) { c.erros = 0; c.ate = 0; gravarC(o); return JSON.stringify({ ok: true, erros: 0, restam: 5, espera: 0 }); }
      c.erros++;
      let nova = 0;
      if (c.erros % 5 === 0) { nova = 30 * Math.pow(2, Math.min(c.erros / 5 - 1, 7)); c.ate = Date.now() / 1000 + nova; }
      gravarC(o);
      return JSON.stringify({ ok: false, erros: c.erros, restam: nova ? 0 : 5 - (c.erros % 5), espera: nova });
    },
    cofreLimpar: (p) => { const o = lerC(); delete o[p]; gravarC(o); },
    autenticar: () => { window.__teste.autenticou = (window.__teste.autenticou || 0) + 1; setTimeout(() => window.autenticou(window.__teste.digitalOk !== false, window.__teste.digitalOk === false ? 'cancelado' : ''), 30); },
    diarioFazer: (json, modo) => { window.__teste.diario = { json, modo }; setTimeout(() => window.diarioCopiaFeita(true, modo === 'guardar' ? 'Guardei na pasta Download.' : 'Cópia do diário pronta.'), 30); },
    diarioEscolher: () => setTimeout(() => window.diarioEscolhido(window.__teste.diarioArquivo != null, window.__teste.diarioArquivo != null ? '' : 'cancelado'), 30),
    diarioConteudo: () => { const s = window.__teste.diarioArquivo || ''; window.__teste.diarioArquivo = null; return s; }
  });
}
const temCofre = typeof A.cofreEstado === 'function';
const temCopiaDiario = typeof A.diarioFazer === 'function';

function cofreInfo() {
  try { return Object.assign({ tem: false, modo: 'senha', erros: 0, espera: 0, biometria: false }, JSON.parse(A.cofreEstado(perfilId))); }
  catch (e) { return { tem: false, modo: 'senha', erros: 0, espera: 0, biometria: false }; }
}
const temBloqueio = () => temCofre && cofreInfo().tem;
const diarioAberto = () => !temBloqueio() || dbl.abertoDe === perfilId;
const abrirDiario = () => { dbl.abertoDe = perfilId; dbl.saiuEm = 0; };

function tempoFalado(s) {
  if (s < 60) return s + (s === 1 ? ' segundo' : ' segundos');
  const m = Math.ceil(s / 60);
  return m + (m === 1 ? ' minuto' : ' minutos');
}

/** Pede números em um campo de senha (o campo do diálogo comum vira tipo senha só enquanto aberto e depois é limpo). */
async function pedirSenha(texto, rotulo, sim) {
  const c = $('dlg-campo');
  c.type = 'password'; c.inputMode = 'numeric'; c.maxLength = 8;
  try { return await perguntar(texto, { campo: true, rotulo, sim, nao: 'Cancelar' }); }
  finally { c.type = 'text'; c.value = ''; c.removeAttribute('inputmode'); c.removeAttribute('maxlength'); }
}

// ---- digital, rosto ou PIN do aparelho
let esperaDigital = null;
window.autenticou = (ok, motivo) => { const r = esperaDigital; esperaDigital = null; if (r) r({ ok: !!ok, motivo: motivo || '' }); };
function autenticarDigital() {
  return new Promise((resolver) => { esperaDigital = resolver; A.autenticar(); });
}

// ---- abrir o diário
async function pedirSenhaDoDiario() {
  let aviso = '';
  for (;;) {
    const info = cofreInfo();
    if (info.espera > 0) { falar('Muitas tentativas erradas. Espere ' + tempoFalado(info.espera) + ' e tente de novo.', true); return false; }
    const senha = await pedirSenha((aviso ? aviso + ' ' : '') + 'Digite a senha do diário.', 'Senha do diário', 'Abrir');
    if (senha === null) return false;
    if (!senha) { aviso = 'Digite a senha.'; falar(aviso, true); continue; }
    let r;
    try { r = JSON.parse(A.cofreVerificar(perfilId, senha)); } catch (e) { r = { ok: false, restam: 0, espera: 0, falha: true }; }
    if (r.ok) { abrirDiario(); return true; }
    if (r.falha) { falar('Não consegui conferir a senha agora.', true); return false; }
    if (r.espera > 0) { falar('Senha errada. Foram 5 erros seguidos: espere ' + tempoFalado(r.espera) + ' e tente de novo.', true); return false; }
    aviso = 'Senha errada, tentativa ' + (5 - r.restam) + ' de 5.';
    falar(aviso, true);
  }
}

let liberando = null;
/** Promessa: true se o diário está aberto (já estava, ou a pessoa abriu agora). */
function liberar() {
  if (diarioAberto()) return Promise.resolve(true);
  if (liberando) return liberando;
  liberando = (async () => {
    try {
      const info = cofreInfo();
      if (info.modo === 'digital' && info.biometria && typeof A.autenticar === 'function') {
        const r = await autenticarDigital();
        if (r.ok) { abrirDiario(); return true; }
        falar('Não deu com a digital. Use a senha.', true);
      }
      return await pedirSenhaDoDiario();
    } finally { liberando = null; }
  })();
  return liberando;
}

/** Chamado por ir() (app.js) antes de trocar de tela. Devolve true se segurou a troca. */
window.diarioGate = (nome, semPilha) => {
  if (!temCofre || !TELAS_DIARIO.has(nome) || diarioAberto()) return false;
  liberar().then((ok) => {
    if (ok) { ir(nome, semPilha); return; }
    if (semPilha) pilha.push(nome); // veio do Voltar: a tela de onde saiu continua na pilha
    falar('O diário continua fechado.');
  });
  return true;
};

/** Fecha o diário; se a pessoa estava numa tela dele, volta para o início. */
function fecharDiario(avisar) {
  if (!dbl.abertoDe) return;
  dbl.abertoDe = '';
  if (TELAS_DIARIO.has(telaAtual) && temBloqueio()) { pilha.length = 0; ir('inicio', true); }
  if (avisar) falar('O diário fechou. Para abrir de novo, use a senha.', true);
}
document.addEventListener('visibilitychange', () => {
  if (document.hidden) { dbl.saiuEm = Date.now(); return; }
  const fora = dbl.saiuEm ? Date.now() - dbl.saiuEm : 0;
  dbl.saiuEm = 0;
  if (fora > TEMPO_FORA_MS && !CFG.diarioManter && temBloqueio()) fecharDiario(true);
});

// copiar o perfil ou o app inteiro leva o diário: com o diário fechado, pede a senha antes
['pf-mandar', 'pf-guardar', 'cs-guardar', 'cs-mandar'].forEach((id) => {
  const b = $(id), antes = b && b.onclick;
  if (!b || !antes) return;
  b.onclick = async function (e) {
    if (temCofre && !(await liberar())) { falar('O diário está fechado, então não fiz a cópia.', true); return; }
    return antes.call(this, e);
  };
});

// ---------------------------------------------------------------- Tela: bloqueio
function atualizarTelaDiario() {
  $('dbl-bloco').hidden = !temCofre; $('dbl-indisponivel').hidden = temCofre;
  $('dcp-bloco').hidden = !temCopiaDiario; $('dcp-indisponivel').hidden = temCopiaDiario;
  if (temCofre) {
    const i = cofreInfo();
    let t = !i.tem ? 'Bloqueio desligado.' : i.modo === 'digital' ? 'Bloqueio ligado. Abre com digital, rosto ou PIN do aparelho, e a senha é a reserva.' : 'Bloqueio ligado. Abre com a senha.';
    if (i.tem && i.espera > 0) t += ' Travado por tentativas erradas: espere ' + tempoFalado(i.espera) + '.';
    $('dbl-estado').textContent = t;
    $('dbl-ligar').hidden = i.tem; $('dbl-trocar').hidden = !i.tem; $('dbl-desligar').hidden = !i.tem; $('dbl-apagar').hidden = !i.tem;
    $('dbl-digital-caixa').hidden = !i.tem || !i.biometria; $('dbl-digital').checked = i.modo === 'digital';
    $('dbl-manter-caixa').hidden = !i.tem; $('dbl-manter').checked = !!CFG.diarioManter;
  }
  if (temCopiaDiario) {
    const c = contagemDoDiario();
    $('dcp-estado').textContent = 'Neste perfil: ' + diarioFraseContagem(c) + '.' + (guardadoAntes() ? ' Há uma substituição que dá para desfazer.' : '');
    $('dcp-desfazer').hidden = !guardadoAntes();
  }
}
PREPARAR['aj-diario'] = atualizarTelaDiario;

async function escolherNovaSenha(modo) {
  let aviso = '';
  for (;;) {
    const a = await pedirSenha((aviso ? aviso + ' ' : '') + 'Escolha uma senha de 4 a 8 números.', 'Nova senha', 'Continuar');
    if (a === null) return false;
    if (!/^[0-9]{4,8}$/.test(a)) { aviso = 'A senha precisa ter de 4 a 8 números, só dígitos.'; falar(aviso, true); continue; }
    const b = await pedirSenha('Digite a mesma senha de novo.', 'Repita a senha', 'Confirmar');
    if (b === null) return false;
    if (a !== b) { aviso = 'As duas senhas não são iguais.'; falar(aviso, true); continue; }
    if (!A.cofreDefinir(perfilId, a, modo)) { falar(window.labMotivo ? window.labMotivo('Não consegui guardar a senha.', 'Motivo provável: o cofre do Android não abriu, ou falta espaço. Tente de novo; se repetir, reinicie o app.') : 'Não consegui guardar a senha.', true); return false; }
    return true;
  }
}

$('dbl-ligar').onclick = async () => {
  const sim = await perguntar('Se você esquecer a senha, não há como recuperar: só dá para apagar o diário e começar de novo. A senha tem de 4 a 8 números. Continuar?', { sim: 'Escolher a senha' });
  if (!sim) return;
  if (!(await escolherNovaSenha('senha'))) { falar('Não liguei o bloqueio.'); return; }
  abrirDiario();
  atualizarTelaDiario();
  falar('Bloqueio ligado. O diário fica aberto até você sair do app ou ficar dois minutos fora.', true);
};
$('dbl-trocar').onclick = async () => {
  if (!(await pedirSenhaDoDiario())) return;
  if (!(await escolherNovaSenha(cofreInfo().modo))) { falar('A senha não mudou.'); return; }
  atualizarTelaDiario(); falar('Senha mudada.', true);
};
$('dbl-desligar').onclick = async () => {
  if (!(await pedirSenhaDoDiario())) return;
  A.cofreLimpar(perfilId); dbl.abertoDe = '';
  atualizarTelaDiario(); falar('Bloqueio desligado.', true);
};
$('dbl-digital').onchange = async () => {
  const quer = $('dbl-digital').checked;
  if (quer) {
    falar('Vou pedir a digital, o rosto ou o PIN agora, para conferir.');
    const r = await autenticarDigital();
    if (!r.ok) { $('dbl-digital').checked = false; falar('Não liguei: a conferência não deu certo' + (r.motivo ? ', ' + r.motivo : '') + '.', true); return; }
  }
  A.cofreModo(perfilId, quer ? 'digital' : 'senha');
  atualizarTelaDiario();
  falar(quer ? 'Agora o diário abre com digital, rosto ou PIN. A senha continua como reserva.' : 'Agora o diário abre só com a senha.', true);
};
$('dbl-manter').onchange = () => {
  CFG.diarioManter = $('dbl-manter').checked; salvarCfg();
  falar(CFG.diarioManter ? 'Modo atendimento ligado. O diário fica aberto até você fechar o app.' : 'Modo atendimento desligado. O diário fecha depois de dois minutos fora do app.', true);
};
$('dbl-apagar').onclick = async () => {
  const txt = await perguntar('Isto apaga todas as tiragens, consulentes e consultas deste perfil e tira o bloqueio. Não dá para desfazer. Para confirmar, escreva APAGAR.', { campo: true, rotulo: 'Escreva APAGAR', sim: 'Apagar o diário' });
  if (txt === null) return;
  if (String(txt).trim().toUpperCase() !== 'APAGAR') { falar('Não apaguei: faltou escrever APAGAR.', true); return; }
  apagarDiarioDoPerfil();
  A.cofreLimpar(perfilId); dbl.abertoDe = '';
  atualizarTelaDiario(); falar('Diário apagado e bloqueio tirado.', true);
};

function apagarDiarioDoPerfil() {
  historico = []; guardar('tarot.historico', historico);
  consulentes = []; csSalvarC();
  consultas = []; csSalvarQ();
  csDefinirAtiva(null);
  localStorage.removeItem(chaveDoAntes());
}

// ---------------------------------------------------------------- Tela: cópia só do diário
const chaveDoAntes = () => 'anima.diarioAntes@' + perfilId;
const guardadoAntes = () => !!localStorage.getItem(chaveDoAntes());
const contagemDoDiario = () => ({ historico: historico.length, consulentes: consulentes.length, consultas: consultas.length });
const montarDoAgora = () => diarioMontar(perfilAtual(), historico, consulentes, consultas, A.versao ? A.versao() : '');

let fazendoDiario = false;
async function copiarDiario(modo) {
  if (fazendoDiario) return;
  const c = contagemDoDiario();
  if (!c.historico && !c.consulentes && !c.consultas) { falar('O diário está vazio. Não há o que copiar.', true); return; }
  if (!(await liberar())) { falar('O diário está fechado, então não fiz a cópia.', true); return; }
  fazendoDiario = true; $('dcp-guardar').disabled = true; $('dcp-mandar').disabled = true;
  falar('Preparando a cópia do diário.');
  A.diarioFazer(JSON.stringify(montarDoAgora()), modo);
}
$('dcp-guardar').onclick = () => copiarDiario('guardar');
$('dcp-mandar').onclick = () => copiarDiario('mandar');
window.diarioCopiaFeita = (ok, msg) => {
  fazendoDiario = false; $('dcp-guardar').disabled = false; $('dcp-mandar').disabled = false;
  falar(ok ? msg : 'Não consegui fazer a cópia do diário: ' + msg, true);
};

function aplicarDiario(l) {
  historico = l.historico; guardar('tarot.historico', historico);
  consulentes = l.consulentes; csSalvarC();
  consultas = l.consultas; csSalvarQ();
  if (consultaAtivaId && !consultas.some((q) => q.id === consultaAtivaId)) csDefinirAtiva(null);
}

$('dcp-importar').onclick = async () => {
  if (!(await liberar())) { falar('O diário está fechado, então não importei.', true); return; }
  falar('Escolha o arquivo da cópia do diário.');
  A.diarioEscolher();
};
window.diarioEscolhido = async (ok, erro) => {
  if (!ok) { if (erro !== 'cancelado') falar('Não importei: ' + erro + '. Nada mudou.', true); return; }
  let texto = '';
  try { texto = A.diarioConteudo() || ''; } catch (e) { texto = ''; }
  const conf = diarioConferir(texto);
  if (!conf.ok) { falar('Não importei: ' + conf.erro + '. Nada mudou.', true); return; }
  const agora = { historico, consulentes, consultas };
  const j = diarioJuntar(agora, conf.diario);
  const novos = j.entraram.historico + j.entraram.consulentes + j.entraram.consultas + j.itensNovos;
  const resumo = 'O arquivo tem ' + diarioFraseContagem(conf.contagem) + '. Já existem aqui ' + (j.jaTinha.historico + j.jaTinha.consulentes + j.jaTinha.consultas) + ' deles, e entram ' + novos + ' novos. ';
  const juntar = await perguntar(resumo + 'Juntar não apaga nada nem repete o que já existe.', { sim: 'Juntar', nao: 'Outras opções' });
  if (juntar) {
    aplicarDiario(j.resultado);
    atualizarTelaDiario();
    falar(novos ? 'Juntei. Entraram ' + novos + ' itens novos.' : 'Não entrou nada novo: o diário já tinha tudo o que estava no arquivo.', true);
    return;
  }
  const subst = await perguntar('Substituir troca todo o diário deste perfil pelo do arquivo. Antes eu guardo uma cópia do diário de agora dentro do app, e você pode desfazer em Desfazer a última substituição. Substituir?', { sim: 'Substituir', nao: 'Cancelar' });
  if (!subst) { falar('Nada mudou.'); return; }
  try { localStorage.setItem(chaveDoAntes(), JSON.stringify(montarDoAgora())); }
  catch (e) { falar('Não consegui guardar a cópia de segurança do diário atual, então não substituí. Nada mudou.', true); return; }
  aplicarDiario({ historico: conf.diario.historico, consulentes: conf.diario.consulentes, consultas: conf.diario.consultas });
  atualizarTelaDiario();
  falar('Substituí. A cópia do diário de antes ficou guardada no app: use Desfazer a última substituição se precisar.', true);
};
$('dcp-desfazer').onclick = async () => {
  if (!(await liberar())) return;
  const conf = diarioConferir(localStorage.getItem(chaveDoAntes()) || '');
  if (!conf.ok) { falar('Não achei a cópia de antes.', true); return; }
  const sim = await perguntar('Voltar o diário como estava antes da última substituição? O diário de agora será trocado.', { sim: 'Desfazer' });
  if (!sim) return;
  aplicarDiario({ historico: conf.diario.historico, consulentes: conf.diario.consulentes, consultas: conf.diario.consultas });
  localStorage.removeItem(chaveDoAntes());
  atualizarTelaDiario();
  falar('Voltei o diário como estava antes.', true);
};

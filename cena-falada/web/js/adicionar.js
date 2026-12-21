'use strict';
// ---------- 4.3: projeto em quatro abas, janelas "Adicionar", erro de tocar explicado e relatório de diagnóstico ----------
// Os botões de adicionar (música, voz, fotos, montagem...) continuam existindo, escondidos em "origem-*". As janelas só
// repassam o toque para eles: nada da lógica antiga muda. Um botão escondido só aparece na janela se o código antigo não o escondeu.

/** Abre uma janela com os botões de origem que estão valendo agora. itens: [[id, rótulo (opcional)]]. */
function janelaOrigem(titulo, itens, foco, vazio) {
  const acoes = [];
  for (const [id, rotulo] of itens) {
    const b = $(id);
    if (!b || b.hidden || b.disabled) continue;
    acoes.push([rotulo || b.textContent, () => b.click()]);
  }
  if (!acoes.length) { anunciar(vazio || 'Nada para adicionar agora.'); return; }
  janelaAcoes(titulo, acoes, () => focarId(foco));
}
$('b-aud-adicionar').onclick = () => janelaOrigem('Adicionar áudio', [
  ['b-musica', 'Colocar uma música (vira uma faixa nova)'], ['b-audio-gravar-voz', 'Gravar a sua voz (vira uma faixa nova)'], ['b-nova-faixa']
], 'b-aud-adicionar', 'As ' + MAX_FAIXAS + ' faixas já estão em uso. Tire uma faixa pelo botão Ações dela para colocar outra.');
$('b-aud-ferramentas').onclick = () => janelaOrigem('Ferramentas de áudio', [
  ['b-som-novo', 'Tirar o som de um vídeo (vira um áudio na pasta Música)'], ['b-audio-novo', 'Estúdio de áudio: cortar, limpar e normalizar um áudio']
], 'b-aud-ferramentas');
$('b-fo-adicionar').onclick = () => janelaOrigem('Adicionar fotos', [
  ['b-ef-abrir', 'Escolher fotos da galeria ouvindo a descrição de cada uma (recomendado)'], ['b-pr-album', 'Trazer fotos da galeria para o álbum, pelo seletor do Android'], ['b-pr-foto-galeria', 'Colocar uma foto da galeria direto no vídeo'],
  ['b-pr-foto', 'Colocar uma foto do app (Minhas fotos) no vídeo'], ['b-pr-album-todas']
], 'b-fo-adicionar');
$('b-vd-criar').onclick = () => janelaOrigem('Criar com ajuda', [
  ['b-pr-montagem'], ['b-pr-ia', 'Criar uma cena com IA']
], 'b-vd-criar');

/** Uma frase sobre a aba Vídeo. */
function resumoVideo(p) {
  const v = p.clipes.filter(c => !ehFotoClipe(c));
  if (!v.length) return 'Nenhuma cena de vídeo. Grave ou traga da galeria.';
  const dur = v.reduce((s, c) => s + duracaoFinal(c), 0);
  return (v.length === 1 ? '1 cena de vídeo' : v.length + ' cenas de vídeo') + ', ' + falarTempo(dur) + '.' + (p.fundo ? ' Com fundo trocado.' : '');
}

// ---------- ações de cada foto ----------
/** Devolve o foco ao botão da foto atual da lista, depois que a lista foi refeita. */
const focarFotoAtual = () => setTimeout(() => { const id = navFotos.idAtual(); if (id) focarId(id, 0); }, 250);
function acoesDaFoto(id, quem, itemId) {
  const i = P.clipes.findIndex(c => c.id === id); if (i < 0) return;
  const n = P.clipes.length;
  janelaAcoes('Ações da foto, cena ' + (i + 1) + ' de ' + n, [
    ['Abrir a cena para editar: texto, efeito, zoom e recorte', () => abrirClipe(i)],
    ['Mover para antes' + (i === 0 ? ' (já é a primeira)' : ''), () => { moverCena(id, -1); focarFotoAtual(); }],
    ['Mover para depois' + (i === n - 1 ? ' (já é a última)' : ''), () => { moverCena(id, 1); focarFotoAtual(); }],
    ['Duplicar a foto, para colocar em outro momento', () => { duplicarCena(id); focarFotoAtual(); }],
    ['Selecionar várias fotos', () => navFotos.selecionar(itemId || id)],
    ['Tirar do vídeo (o botão Desfazer traz de volta)', () => { apagarCena(id); focarId('h-fotos', 200); }, true]
  ], focarFotoAtual);
}
function acoesDaFotoDoAlbum(f, itemId) {
  janelaAcoes('Ações da foto ' + f.nome + ', fora do vídeo', [
    ['Colocar no fim do vídeo', () => fotoDoAlbumNoVideo(f)],
    ['Selecionar várias fotos', () => navFotos.selecionar(itemId || 'alb-' + f.id)],
    ['Tirar do álbum (o arquivo continua na galeria)', () => tirarDoAlbum(f), true]
  ], focarFotoAtual);
}
function tirarDoAlbum(f) {
  lembrar(); P.album = P.album.filter(x => x !== f); salvar(); desenharAbas(); desenharFotosProjeto();
  anunciar(f.nome + ' saiu do álbum. O arquivo continua na galeria. Para trazer de volta, use Desfazer.');
  setTimeout(() => $('h-fotos').focus(), 60);
}

// ---------- erro ao tocar o projeto: em palavras, com saída e detalhe copiável ----------
let errosRecentes = [];
try { errosRecentes = JSON.parse(localStorage.getItem('cena.erros') || '[]'); if (!Array.isArray(errosRecentes)) errosRecentes = []; } catch (e) { errosRecentes = []; }
function registrarErro(onde, m) {
  errosRecentes.push({ t: Date.now(), onde, m: String(m == null ? '' : m).slice(0, 700) });
  if (errosRecentes.length > 15) errosRecentes.shift();
  try { localStorage.setItem('cena.erros', JSON.stringify(errosRecentes)); } catch (e) { /* tanto faz */ }
}
/** Traduz a mensagem técnica do player numa frase para quem ouve. A mensagem crua fica no botão "Copiar os detalhes". */
function explicarErroTocar(m) {
  m = String(m || '');
  if (/OutOfMemory|memória|memory/i.test(m)) return 'Faltou memória para montar o vídeo inteiro. Feche outros apps e tente de novo. Se continuar, exporte o vídeo e ouça o arquivo.';
  if (/FileNotFound|ENOENT|No such file|ERROR_CODE_IO_FILE_NOT_FOUND|IO_NO_PERMISSION|EACCES|Permission|permiss/i.test(m)) return 'Um arquivo do projeto sumiu ou o app perdeu o acesso a ele. Pode ter sido apagado ou movido na galeria. Abra as cenas e veja qual não abre.';
  if (/DECODER|DECODING|MediaCodec|codec|Unsupported|FORMAT_EXCEEDS|ERROR_CODE_DECOD/i.test(m)) return 'O celular não conseguiu abrir uma das imagens ou sons da montagem, por formato ou tamanho que ele não aceita. Tente tocar com menos cenas ou faixas.';
  if (/TIMEOUT|timed out|Timeout/i.test(m)) return 'A montagem demorou demais e foi parada. Tente de novo.';
  if (/IO_|NETWORK|Connection|Unable to connect/i.test(m)) return 'Um arquivo do projeto não pôde ser lido. Se ele vem da internet, confira a conexão.';
  if (/Exceeds|HEIGHT|WIDTH|dimension/i.test(m)) return 'Uma cena tem um tamanho que o celular não consegue tocar junto com as outras.';
  return 'Não deu para tocar o projeto inteiro, e o app não reconheceu o motivo.';
}
let ultimoErroTocar = '';
function mostrarErroTocar(m) {
  ultimoErroTocar = String(m == null ? '' : m);
  registrarErro('tocar', ultimoErroTocar);
  $('pr-ver-aviso').textContent = explicarErroTocar(ultimoErroTocar) + ' A exportação não depende disso. Toque em Copiar os detalhes para me mandar o motivo exato.';
  $('pr-erro-tocar').hidden = false;
  anunciar($('pr-ver-aviso').textContent);
}
function limparErroTocar() { $('pr-erro-tocar').hidden = true; }
$('b-erro-fechar').onclick = () => { limparErroTocar(); focarId('b-mini-tocar', 60); };
$('b-erro-de-novo').onclick = () => { limparErroTocar(); $('b-mini-tocar').click(); };
$('b-erro-copiar').onclick = () => {
  const t = 'Erro ao tocar o projeto: ' + ultimoErroTocar;
  if (A && A.copiar) { A.copiar(t); anunciar('Detalhes copiados. Cole na conversa.'); } else anunciar(t);
};

// ---------- relatório de diagnóstico ----------
const dataHora = t => { const d = new Date(t); const z = n => String(n).padStart(2, '0'); return z(d.getDate()) + '/' + z(d.getMonth() + 1) + ' ' + z(d.getHours()) + ':' + z(d.getMinutes()) + ':' + z(d.getSeconds()); };
/** Espera o player do projeto dizer se tocou: devolve {ok, ms, erro}. Limite de 12 s. */
function testarTocar() {
  return new Promise(res => {
    if (!A || !A.tocarProjeto || !P || !P.clipes.length) { res({ pulado: true }); return; }
    const t0 = Date.now(); let feito = false;
    const fim = r => { if (feito) return; feito = true; clearInterval(vig); window.projetoTocando = antes.t; window.projetoErro = antes.e; if (projetoTocandoAgora) pararProjetoInteiro(); r.ms = Date.now() - t0; res(r); };
    const antes = { t: window.projetoTocando, e: window.projetoErro };
    window.projetoTocando = v => { if (v) fim({ ok: true }); };
    window.projetoErro = m => { registrarErro('teste de tocar', m); pararProjetoInteiro(); fim({ ok: false, erro: String(m) }); };
    const vig = setInterval(() => { if (Date.now() - t0 > 12000) fim({ ok: false, erro: 'o player não respondeu em 12 segundos' }); }, 500);
    if (projetoTocandoAgora) pararProjetoInteiro();
    $('b-ver-projeto').onclick();
  });
}
/** Monta o texto do relatório (um projeto, ou o resumo de todos). tocar: resultado de testarTocar(), se rodou. */
function montarRelatorio(p, tocar) {
  const r = [];
  r.push('RELATÓRIO DO LINEAR VIDEO, ' + dataHora(Date.now()));
  let v = '?', vn = '?'; try { if (A) { v = A.versao() || '?'; vn = A.versaoNumero(); } } catch (e) { /* sem ponte */ }
  r.push('Versão: ' + v + ' (código ' + vn + ')');
  try { if (A && A.relatorioAparelho) r.push(A.relatorioAparelho().trim()); else r.push('Aparelho: página aberta fora do app'); } catch (e) { r.push('Aparelho: erro ' + e.message); }
  r.push('Navegador interno: ' + navigator.userAgent);
  r.push('Tela: ' + innerWidth + 'x' + innerHeight + ', escala ' + (window.devicePixelRatio || 1) + ', tema ' + CFG.tema + ', imagem ' + (CFG.imagem === 'sim' ? 'ligada' : 'desligada'));
  r.push('Projetos: ' + projetos.length + (projetos.some(ehExemplo) ? ' (com o exemplo)' : ''));
  if (p) {
    r.push('');
    r.push('PROJETO ' + p.nome + (ehExemplo(p) ? ' (exemplo)' : '') + ': ' + p.clipes.length + ' cenas, ' + falarTempo(duracaoProjeto(p)) + ', formato ' + (p.formato || 'original') + (p.fundo ? ', com fundo ' + p.fundo.tipo : ''));
    p.clipes.slice(0, 30).forEach((c, i) => {
      r.push('Cena ' + (i + 1) + ': ' + (ehFotoClipe(c) ? 'foto' : 'vídeo') + ', origem ' + (c.origem || '?') + ', ' + falarTempo(duracaoFinal(c)) + ', corte ' + (c.ini || 0) + ' a ' + (c.fim || 0) + ' ms'
        + (c.transicao && c.transicao.tipo !== 'nenhuma' ? ', transição ' + c.transicao.tipo : '') + (c.textos && c.textos.length ? ', ' + c.textos.length + ' textos' : '') + '. Arquivo: ' + sondar(c.uri || c.imagem));
    });
    const fx = faixasDe(p);
    r.push('Faixas: ' + fx.length + ' de ' + MAX_FAIXAS);
    fx.forEach((f, k) => {
      r.push('  ' + nomeFaixa(f, k) + ': volume ' + (f.volume === undefined ? 100 : f.volume) + ', ' + f.trechos.length + ' trechos');
      for (const t of f.trechos) { const fo = fonteDe(p, t.fonte); r.push('    ' + (fo ? fo.nome : 'áudio que sumiu') + ', entra ' + (t.entra || 0) + ' ms, de ' + (t.ini || 0) + ' a ' + (t.fim || 0) + ' ms' + (t.repetir ? ', repete' : '') + '. Arquivo: ' + (fo ? sondar(fo.uri) : 'sem fonte')); }
    });
    const aviso = [];
    for (const f of fx) for (const vv of vaosFaixa(f, duracaoProjeto(p))) if (vv.ocupa <= 20 && duracaoProjeto(p) > 0) aviso.push('trecho ' + (vv.i + 1) + ' da ' + nomeFaixa(f, fx.indexOf(f)) + ' não toca');
    if (aviso.length) r.push('Atenção: ' + aviso.join('; '));
    if (tocar) r.push('Teste de tocar o projeto: ' + (tocar.pulado ? 'não rodou (' + (A ? 'projeto sem cenas' : 'fora do app') + ')' : tocar.ok ? 'tocou, começou em ' + tocar.ms + ' ms' : 'FALHOU após ' + tocar.ms + ' ms: ' + tocar.erro));
    else r.push('Teste de tocar o projeto: não rodou (use Diagnóstico nas Ações do projeto para rodar).');
  } else r.push('Nenhum projeto aberto: abra um projeto e use Ações, Diagnóstico, para testar o tocar.');
  r.push('');
  r.push('ERROS RECENTES (' + errosRecentes.length + ')');
  if (!errosRecentes.length) r.push('nenhum');
  for (const e of errosRecentes.slice(-10)) r.push(dataHora(e.t) + ' [' + e.onde + '] ' + e.m);
  return r.join('\n');
}
function sondar(uri) {
  if (!uri) return 'sem endereço';
  if (!A || !A.sondarArquivo) return 'não conferido (fora do app)';
  try { return A.sondarArquivo(uri); } catch (e) { return 'erro ao conferir: ' + e.message; }
}
let relatorioRodando = false;
/** Roda o teste de tocar (se pedido), monta o relatório, copia e mostra na tela de Configurações ou no aviso. */
async function gerarRelatorio(p, comTeste) {
  if (relatorioRodando) { anunciar('Já estou gerando o relatório.'); return; }
  relatorioRodando = true;
  try {
    anunciar(comTeste ? 'Testando tocar o projeto e conferindo os arquivos. Leva uns segundos.' : 'Montando o relatório.');
    const tocar = comTeste ? await testarTocar() : null;
    const t = montarRelatorio(p, tocar);
    const caixa = $(telaAtual === 'projeto' ? 'pr-relatorio' : 'cf-relatorio');
    caixa.hidden = false; caixa.textContent = t;
    if (A && A.copiar) A.copiar(t);
    const linhas = t.split('\n').length;
    anunciar('Relatório pronto e copiado, ' + linhas + ' linhas.' + (tocar && !tocar.pulado ? (tocar.ok ? ' O projeto tocou.' : ' O projeto não tocou.') : '') + ' Cole na conversa. Ele também está na tela, logo acima da barra de baixo.');
  } finally { relatorioRodando = false; }
}
$('b-relatorio').onclick = () => gerarRelatorio(null, false);

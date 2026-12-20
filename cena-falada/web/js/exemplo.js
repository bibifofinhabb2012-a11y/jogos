// 4.2: projeto de exemplo. Três fotos e uma música, para mostrar a estrutura de um projeto pronto (cenas, textos,
// transições, movimento, marcadores e uma faixa de música). Entra sozinho na primeira vez, e "Restaurar o exemplo"
// (ação do próprio projeto) copia tudo de novo. Os arquivos ficam em web/exemplo/ e viram cópias na memória do app.
const EXEMPLO_VERSAO = 1;
const EXEMPLO_ARQUIVOS = ['foto1.jpg', 'foto2.jpg', 'foto3.jpg', 'musica.m4a'];
/** Quem escolheu a música e as fotos: ver os créditos em ANOTACOES.md. */
const EXEMPLO_CREDITOS = 'Música: "Hasta Siempre, Comandante" (arquivo trazido por quem desenvolve o app). Imagens do exemplo: desenhos feitos para o app.';

function ehExemplo(p) { return !!(p && p.exemplo); }
function copiasDoExemplo(refazer) {
  const r = {};
  for (const n of EXEMPLO_ARQUIVOS) { const c = A && A.copiarExemplo ? A.copiarExemplo(n, !!refazer) : ''; if (!c) return null; r[n] = c; }
  return r;
}
/** Monta o projeto de exemplo (não salva na lista; quem chama coloca). Devolve null se não deu para copiar os arquivos. */
function montarExemplo(refazer) {
  const arq = copiasDoExemplo(refazer); if (!arq) return null;
  let dur = 27000;
  try { const i = JSON.parse(A.info(arq['musica.m4a'])); if (i && i.duracao > 1000) dur = i.duracao; } catch (e) { /* usa 27 s */ }
  const cena = (foto, ms, mov, texto, extra) => Object.assign({
    id: novoId(), uri: arq[foto], nome: foto.replace('.jpg', ''), ini: 0, fim: ms, fonteDur: ms, largura: 1280, altura: 720, temAudio: false,
    imagem: true, movimento: mov, volume: 100, textos: texto ? [texto] : [], origem: 'foto', quando: Date.now(), desc: '', efeitos: {}
  }, extra || {});
  const tx = (t, extra) => Object.assign({ texto: t, posicao: 'base', tamanho: 'medio', ini: 300, dur: 3200 }, extra);
  const cs = [
    cena('foto1.jpg', 6000, 'aproximar', tx('Malecón de Havana', { posicao: 'centro', tamanho: 'grande' }), { efeitos: { entrada: 800 } }),
    cena('foto2.jpg', 5000, 'direita', tx('A cidade acorda'), { transicao: { tipo: 'misturar', dur: 1000 } }),
    cena('foto3.jpg', 6000, 'afastar', tx('O mar não tem pressa'), { transicao: { tipo: 'misturar', dur: 1000 } }),
    cena('foto2.jpg', 5000, 'esquerda', null, { transicao: { tipo: 'zoom', dur: 600 } }),
    cena('foto1.jpg', 5000, 'aproximar', tx('Fim do exemplo. Mexa à vontade.', { posicao: 'centro', tamanho: 'grande', dur: 0 }), { transicao: { tipo: 'misturar', dur: 1000 }, efeitos: { saida: 1500 } })
  ];
  const fonte = { id: novoId(), uri: arq['musica.m4a'], nome: 'Hasta Siempre, Comandante', duracao: dur };
  const total = cs.reduce((s, c) => s + c.fim, 0);
  return {
    id: novoId(), nome: 'Exemplo: Malecón de Havana', criado: Date.now(), clipes: cs, musica: null, exemplo: EXEMPLO_VERSAO,
    fontes: [fonte],
    faixas: [{ id: novoId(), nome: 'Música', volume: 70, abaixar: false, trechos: [{ id: novoId(), fonte: fonte.id, ini: 0, fim: Math.min(dur, total), entra: 0, repetir: false }] }],
    marcadores: [{ nome: 'Entra o mar', pos: 11000 }],
    creditos: EXEMPLO_CREDITOS
  };
}
/** O exemplo fica sempre por último na lista. */
function ordenarExemplo() {
  const ex = projetos.filter(ehExemplo), resto = projetos.filter(p => !ehExemplo(p));
  projetos.splice(0, projetos.length, ...resto, ...ex);
}
/** Primeira vez (ou versão nova do exemplo): cria. Respeita quem apagou de propósito (CFG.exemploOculto). */
function garantirExemplo() {
  if (!A || !A.copiarExemplo || CFG.exemploOculto) return;
  const ja = projetos.find(ehExemplo);
  if (ja || CFG.exemploVersao === EXEMPLO_VERSAO) return;
  const p = montarExemplo(false); if (!p) return;
  projetos.push(p); CFG.exemploVersao = EXEMPLO_VERSAO; salvar(); ordenarExemplo();
}
/** Restaura (ou traz de volta) o exemplo: troca o projeto de exemplo por uma cópia nova. */
function restaurarExemplo(foco) {
  const p = montarExemplo(true);
  if (!p) { anunciar('Não consegui copiar os arquivos do exemplo.'); return null; }
  if (typeof lixeira !== 'undefined' && lixeira && lixeira.p.exemplo) fecharLixeira();   // o apagado não volta depois
  const antigo = projetos.findIndex(ehExemplo);
  if (antigo >= 0) projetos.splice(antigo, 1);
  projetos.push(p); CFG.exemploOculto = false; CFG.exemploVersao = EXEMPLO_VERSAO; salvar(); ordenarExemplo();
  if (typeof desenharInicio === 'function') desenharInicio();
  anunciar('Projeto de exemplo de volta. Ele é um projeto comum: mexa à vontade.');
  if (foco) setTimeout(() => { const e = $('proj-' + p.id); if (e) e.focus(); }, 120);
  return p;
}

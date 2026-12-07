// Servidor de nomes do Voz Inteira (Cloudflare Worker com um Durable Object que guarda tudo em SQLite).
// Um objeto só ("todos") atende todos os pedidos, um de cada vez: não há corrida entre dois registros.
// Guarda só: nome de usuário → {nome que aparece, canal no ntfy, chave da conversa, chave de assinatura}.
// Não guarda senha nem e-mail: quem prova que é dono do nome é a assinatura feita com a chave
// que fica no aparelho (e vai na cópia de segurança do app).
//
//   GET  /nome/<nome>   procura (aceita com ou sem ponto, maiúsculas e acentos)
//   POST /registrar     {nome, exibir, id, pk, sk, quando, assinatura}  registra ou troca
//   POST /apagar        {nome, quando, assinatura}                      larga o nome
//   POST /guardar       {nome, copia, quando, assinatura}               guarda a cópia de segurança trancada (vazia = apaga)
//   GET  /copia/<nome>  devolve a cópia trancada (só abre com a senha da pessoa, que o servidor nunca vê)
//   GET  /turn          senha temporária (48 h) para o TURN da Cloudflare, o caminho de reserva das ligações
//   POST /vivo          {nome, quando, assinatura}                      "ainda uso este nome"
//   POST /caixa         {para, msg, env}   deixa uma mensagem do chat (já trancada pelo app) na caixa de alguém
//   GET  /caixa/<canal>?desde=N            mensagens da caixa depois do número N (no máximo 200 por vez)
// A caixa postal guarda mensagens trancadas de ponta a ponta (o servidor não lê) por 30 dias, para quem
// ficou com o aparelho desligado mais de 12 horas (o tempo que o ntfy guarda). O endereço da caixa é o
// canal da pessoa, que só os contatos conhecem. Não apaga ao entregar: a mesma caixa serve ao celular e ao
// computador da pessoa, e cada aparelho lembra até onde já leu.
// Nome sem sinal de vida por 180 dias pode ser registrado por outra pessoa (a cópia dele some junto).

import { DurableObject } from 'cloudflare:workers';

const VERSAO = 'voz-nomes-1';
const RESERVA_DIAS = 30;          // nome largado fica guardado para o dono por esse tempo
const RELOGIO = 10 * 60 * 1000;   // diferença de relógio aceita na assinatura
const ABANDONO_DIAS = 180;        // nome sem sinal de vida por esse tempo fica livre para outra pessoa
const COPIA_MAX = 150000;         // tamanho máximo da cópia trancada
const CAIXA_DIAS = 30, CAIXA_MAX = 2000, CAIXA_ENV = 8000;
const LIMITES = { caixa: [300, 3600], lercaixa: [300, 3600], turn: [30, 3600], busca: [40, 600], escrita: [10, 3600], guardar: [30, 3600], copia: [10, 3600] }; // [pedidos, janela em segundos] por endereço
const PROIBIDOS = ['admin', 'administrador', 'adm', 'suporte', 'oficial', 'moderador', 'moderacao', 'sistema', 'root', 'ajuda', 'teste', 'voz', 'vozinteira', 'contato', 'seguranca', 'claude', 'anthropic'];

export function normalizar(t) {
  return String(t || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim()
    .replace(/^@+/, '').replace(/\s+/g, '.');
}
export function esqueleto(n) {
  return n.replace(/[._-]/g, '').replace(/rn/g, 'm').replace(/vv/g, 'w')
    .replace(/0/g, 'o').replace(/[1i]/g, 'l').replace(/3/g, 'e').replace(/4/g, 'a').replace(/5/g, 's').replace(/7/g, 't').replace(/8/g, 'b');
}
export function problemaNoNome(n) {
  if (n.length < 3) return 'O nome de usuário precisa ter pelo menos 3 letras.';
  if (n.length > 24) return 'O nome de usuário pode ter no máximo 24 letras.';
  if (!/^[a-z]/.test(n)) return 'O nome de usuário começa com uma letra.';
  if (!/^[a-z][a-z0-9]*([._-][a-z0-9]+)*$/.test(n)) return 'Use só letras sem acento, números, ponto, traço ou sublinhado, sem dois sinais seguidos e sem sinal no fim.';
  const e = esqueleto(n);
  if (PROIBIDOS.some(x => esqueleto(x) === e) || e.startsWith(esqueleto('vozinteira'))) return 'Esse nome é reservado. Escolha outro.';
  return '';
}

const CORS = { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, POST, OPTIONS', 'Access-Control-Allow-Headers': 'Content-Type', 'Access-Control-Max-Age': '86400' };
const resposta = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...CORS } });
const erro = (texto, status = 400) => resposta({ erro: texto }, status);

function b64para(s) {
  s = String(s).replace(/-/g, '+').replace(/_/g, '/'); while (s.length % 4) s += '=';
  const b = atob(s), u = new Uint8Array(b.length); for (let i = 0; i < b.length; i++) u[i] = b.charCodeAt(i); return u;
}
async function assinaturaBoa(sk, texto, assinatura) {
  try {
    const chave = await crypto.subtle.importKey('raw', b64para(sk), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
    return await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, chave, b64para(assinatura), new TextEncoder().encode(texto));
  } catch (e) { return false; }
}

async function passouDoLimite(env, req, tipo) {
  const [max, janela] = LIMITES[tipo];
  const ip = req.headers.get('CF-Connecting-IP') || 'local';
  const agora = Math.floor(Date.now() / 1000), bloco = Math.floor(agora / janela);
  const r = await env.BD.prepare('INSERT INTO limites (chave, n, ate) VALUES (?1, 1, ?2) ON CONFLICT(chave) DO UPDATE SET n = n + 1 RETURNING n')
    .bind(tipo + ':' + ip + ':' + bloco, (bloco + 1) * janela).first();
  if (Math.random() < 0.02) await env.BD.prepare('DELETE FROM limites WHERE ate < ?1').bind(agora).run();
  return r.n > max;
}

function publico(l) { return { nome: l.nome, exibir: l.exibir, id: l.id, pk: l.pk, sk: l.sk, desde: l.criado }; }

async function buscar(env, nomeBruto) {
  const n = normalizar(nomeBruto);
  if (!n || n.length > 40) return erro('Nome de usuário vazio ou comprido demais.');
  const l = await env.BD.prepare('SELECT * FROM nomes WHERE esqueleto = ?1 AND apagado IS NULL').bind(esqueleto(n)).first();
  if (!l) return erro('Ninguém usa o nome ' + n + '.', 404);
  return resposta(publico(l));
}

async function registrar(env, p) {
  const nome = normalizar(p.nome), exibir = String(p.exibir || '').trim().slice(0, 60);
  const problema = problemaNoNome(nome); if (problema) return erro(problema);
  if (!exibir) return erro('Falta o nome que aparece para as pessoas.');
  if (!/^vi[a-z2-7]{24}$/.test(p.id || '')) return erro('Canal inválido.');
  if (!/^[A-Za-z0-9_-]{80,100}$/.test(p.pk || '') || !/^[A-Za-z0-9_-]{80,100}$/.test(p.sk || '')) return erro('Chave inválida.');
  const quando = +p.quando;
  if (!(Math.abs(Date.now() - quando) < RELOGIO)) return erro('O relógio do aparelho está muito diferente da hora certa. Acerte a hora e tente de novo.');
  const texto = [VERSAO, 'registrar', nome, exibir, p.id, p.pk, p.sk, quando].join('\n');
  if (!(await assinaturaBoa(p.sk, texto, p.assinatura))) return erro('Assinatura não confere.', 403);

  const esq = esqueleto(nome), agora = Date.now();
  const ocupante = await env.BD.prepare('SELECT * FROM nomes WHERE esqueleto = ?1').bind(esq).first();
  if (ocupante && ocupante.sk !== p.sk) {
    const livre = ocupante.apagado ? agora - ocupante.apagado > RESERVA_DIAS * 86400000 : abandonado(ocupante, agora, env);
    if (!livre) return erro(ocupante.nome === nome ? 'O nome ' + nome + ' já é de outra pessoa.' : 'O nome ' + nome + ' é parecido demais com ' + ocupante.nome + ', que já é de outra pessoa.', 409);
  }
  const passos = [];
  // a mesma chave só tem um nome: o anterior fica largado (reservado para ela por 30 dias)
  // a cópia guardada vai junto para o nome novo
  const antigo = await env.BD.prepare('SELECT copia FROM nomes WHERE sk = ?1 AND apagado IS NULL AND copia IS NOT NULL').bind(p.sk).first();
  const copia = (ocupante && ocupante.sk === p.sk && ocupante.copia) || (antigo && antigo.copia) || null;
  passos.push(env.BD.prepare('UPDATE nomes SET apagado = ?1, copia = NULL WHERE sk = ?2 AND esqueleto <> ?3 AND apagado IS NULL').bind(agora, p.sk, esq));
  if (ocupante) passos.push(env.BD.prepare('DELETE FROM nomes WHERE esqueleto = ?1').bind(esq));
  passos.push(env.BD.prepare('INSERT INTO nomes (nome, esqueleto, exibir, id, pk, sk, criado, atualizado, apagado, visto, copia) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, NULL, ?9, ?10)')
    .bind(nome, esq, exibir, p.id, p.pk, p.sk, ocupante && ocupante.sk === p.sk ? ocupante.criado : agora, agora, agora, copia));
  await env.BD.batch(passos);
  return resposta({ ok: true, nome, novo: !ocupante || ocupante.sk !== p.sk || !!ocupante.apagado });
}

async function apagar(env, p) {
  const nome = normalizar(p.nome), quando = +p.quando;
  if (!(Math.abs(Date.now() - quando) < RELOGIO)) return erro('O relógio do aparelho está muito diferente da hora certa.');
  const l = await env.BD.prepare('SELECT * FROM nomes WHERE nome = ?1 AND apagado IS NULL').bind(nome).first();
  if (!l) return erro('Esse nome não está registrado.', 404);
  if (!(await assinaturaBoa(l.sk, [VERSAO, 'apagar', nome, quando].join('\n'), p.assinatura))) return erro('Assinatura não confere.', 403);
  await env.BD.prepare('UPDATE nomes SET apagado = ?1, copia = NULL WHERE nome = ?2').bind(Date.now(), nome).run();
  return resposta({ ok: true });
}

// A chave do TURN fica só aqui (segredos TURN_KEY_ID e TURN_KEY_API_TOKEN do Worker).
// Uma senha serve para todos por 1 hora; cada senha vale 48 horas (o máximo da Cloudflare).
const TURN_VALIDADE = 48 * 3600;
async function senhaTurn(env) {
  if (!env.turnId || !env.turnSegredo) return erro('O TURN ainda não está ligado neste servidor.', 404);
  const agora = Date.now();
  if (!env.turnGuardado || agora - env.turnGuardado.em > 3600000) {
    const r = await fetch(env.turnBase + '/v1/turn/keys/' + env.turnId + '/credentials/generate-ice-servers', {
      method: 'POST', headers: { Authorization: 'Bearer ' + env.turnSegredo, 'Content-Type': 'application/json' }, body: JSON.stringify({ ttl: TURN_VALIDADE })
    });
    if (!r.ok) return erro('O TURN da Cloudflare respondeu com erro ' + r.status + '.', 502);
    const o = await r.json();
    const lista = (Array.isArray(o.iceServers) ? o.iceServers : [o.iceServers]).filter(x => x && x.username);
    if (!lista.length) return erro('O TURN da Cloudflare não mandou senha.', 502);
    env.turnGuardado = { em: agora, ate: agora + TURN_VALIDADE * 1000, iceServers: lista };
  }
  return resposta({ iceServers: env.turnGuardado.iceServers, ate: env.turnGuardado.ate });
}

const abandonado = (l, agora, env) => agora - (l.visto || l.atualizado) > (env.abandonoMs || ABANDONO_DIAS * 86400000);
async function resumo(texto) {
  const h = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(texto)));
  return [...h].map(x => x.toString(16).padStart(2, '0')).join('');
}
// nome ativo cujo dono assinou este texto
async function donoAssinou(env, p, partes) {
  const nome = normalizar(p.nome), quando = +p.quando;
  if (!(Math.abs(Date.now() - quando) < RELOGIO)) return { falha: erro('O relógio do aparelho está muito diferente da hora certa. Acerte a hora e tente de novo.') };
  const l = await env.BD.prepare('SELECT * FROM nomes WHERE nome = ?1 AND apagado IS NULL').bind(nome).first();
  if (!l) return { falha: erro('Esse nome não está registrado.', 404) };
  if (!(await assinaturaBoa(l.sk, [VERSAO, ...(await partes(nome)), quando].join('\n'), p.assinatura))) return { falha: erro('Assinatura não confere.', 403) };
  return { nome };
}
async function guardar(env, p) {
  const copia = typeof p.copia === 'string' ? p.copia : '';
  if (copia.length > COPIA_MAX) return erro('Cópia grande demais.');
  if (copia && !/^VOZCOPIA1\.[A-Za-z0-9_-]+$/.test(copia)) return erro('Cópia em formato desconhecido.');
  const r = await donoAssinou(env, p, async n => ['guardar', n, await resumo(copia)]);
  if (r.falha) return r.falha;
  await env.BD.prepare('UPDATE nomes SET copia = ?1, visto = ?2 WHERE nome = ?3').bind(copia || null, Date.now(), r.nome).run();
  return resposta({ ok: true });
}
async function vivo(env, p) {
  const r = await donoAssinou(env, p, async n => ['vivo', n]);
  if (r.falha) return r.falha;
  await env.BD.prepare('UPDATE nomes SET visto = ?1 WHERE nome = ?2').bind(Date.now(), r.nome).run();
  return resposta({ ok: true });
}
async function pegarCopia(env, nomeBruto) {
  const n = normalizar(nomeBruto);
  const l = await env.BD.prepare('SELECT nome, copia FROM nomes WHERE esqueleto = ?1 AND apagado IS NULL').bind(esqueleto(n)).first();
  if (!l || !l.copia) return erro(l ? 'O nome ' + l.nome + ' não tem cópia guardada no servidor.' : 'Ninguém usa o nome ' + n + '.', 404);
  return resposta({ nome: l.nome, copia: l.copia });
}

const CANAL = /^vi[a-z2-7]{24}$/;
async function deixarNaCaixa(env, p) {
  if (!CANAL.test(p.para || '') || !/^[A-Za-z0-9_-]{8,40}$/.test(p.msg || '') || typeof p.env !== 'string' || !p.env || p.env.length > CAIXA_ENV) return erro('Mensagem malformada.');
  const agora = Date.now();
  await env.BD.prepare('INSERT OR IGNORE INTO caixa (para, msg, env, quando) VALUES (?1, ?2, ?3, ?4)').bind(p.para, p.msg, p.env, agora).run();
  // caixa cheia: some a mais velha
  const corte = await env.BD.prepare('SELECT seq FROM caixa WHERE para = ?1 ORDER BY seq DESC LIMIT 1 OFFSET ?2').bind(p.para, CAIXA_MAX).first();
  if (corte) await env.BD.prepare('DELETE FROM caixa WHERE para = ?1 AND seq <= ?2').bind(p.para, corte.seq).run();
  if (Math.random() < 0.02) await env.BD.prepare('DELETE FROM caixa WHERE quando < ?1').bind(agora - CAIXA_DIAS * 86400000).run();
  return resposta({ ok: true });
}
async function lerCaixa(env, para, desde) {
  if (!CANAL.test(para)) return erro('Caixa desconhecida.', 404);
  const linhas = await env.BD.prepare('SELECT seq, env FROM caixa WHERE para = ?1 AND seq > ?2 AND quando > ?3 ORDER BY seq LIMIT 201')
    .bind(para, Math.max(0, Math.floor(+desde || 0)), Date.now() - CAIXA_DIAS * 86400000).all();
  const itens = linhas.slice(0, 200);
  return resposta({ itens, mais: linhas.length > 200 });
}

async function atender(req, env) {
  {
    const url = new URL(req.url), caminho = url.pathname;
    try {
      if (req.method === 'GET' && caminho === '/') return resposta({ servico: 'Voz Inteira: nomes de usuário', versao: VERSAO });
      if (req.method === 'GET' && caminho.startsWith('/nome/')) {
        if (await passouDoLimite(env, req, 'busca')) return erro('Muitas buscas seguidas. Espere uns minutos.', 429);
        return await buscar(env, decodeURIComponent(caminho.slice(6)));
      }
      if (req.method === 'GET' && caminho === '/turn') {
        if (await passouDoLimite(env, req, 'turn')) return erro('Muitos pedidos seguidos. Espere uma hora.', 429);
        return await senhaTurn(env);
      }
      if (req.method === 'GET' && caminho.startsWith('/copia/')) {
        if (await passouDoLimite(env, req, 'copia')) return erro('Muitos pedidos de cópia seguidos. Espere uma hora.', 429);
        return await pegarCopia(env, decodeURIComponent(caminho.slice(7)));
      }
      if (req.method === 'GET' && caminho.startsWith('/caixa/')) {
        if (await passouDoLimite(env, req, 'lercaixa')) return erro('Muitos pedidos seguidos. Espere uns minutos.', 429);
        return await lerCaixa(env, caminho.slice(7), url.searchParams.get('desde'));
      }
      const acoes = { '/caixa': [deixarNaCaixa, 'caixa', CAIXA_ENV + 500], '/registrar': [registrar, 'escrita', 4000], '/apagar': [apagar, 'escrita', 4000], '/guardar': [guardar, 'guardar', COPIA_MAX + 2000], '/vivo': [vivo, 'guardar', 4000] };
      if (req.method === 'POST' && acoes[caminho]) {
        const [fazer, limite, tamanho] = acoes[caminho];
        if (await passouDoLimite(env, req, limite)) return erro('Muitas mudanças seguidas. Espere uma hora.', 429);
        const corpo = await req.text();
        if (corpo.length > tamanho) return erro('Pedido grande demais.');
        let p; try { p = JSON.parse(corpo); } catch (e) { return erro('Pedido malformado.'); }
        return await fazer(env, p);
      }
      return erro('Endereço desconhecido.', 404);
    } catch (e) {
      return erro('Erro no servidor de nomes: ' + (e && e.message || e), 500);
    }
  }
}

const TABELAS = [
  `CREATE TABLE IF NOT EXISTS nomes (
    nome TEXT PRIMARY KEY,          -- como a pessoa escolheu, já normalizado
    esqueleto TEXT NOT NULL UNIQUE, -- sem pontos e com 0→o, 1 e i→l...: impede nomes que imitam outros
    exibir TEXT NOT NULL,           -- o nome que aparece
    id TEXT NOT NULL,               -- canal no ntfy
    pk TEXT NOT NULL,               -- chave pública da conversa (ECDH P-256)
    sk TEXT NOT NULL,               -- chave pública de assinatura (ECDSA P-256): quem é dono do nome
    criado INTEGER NOT NULL, atualizado INTEGER NOT NULL,
    apagado INTEGER,                -- quando foi largado; fica reservado ao dono por 30 dias
    visto INTEGER,                  -- último sinal de vida do dono
    copia TEXT                      -- cópia de segurança trancada com a senha da pessoa (opcional)
  )`,
  'CREATE INDEX IF NOT EXISTS nomes_sk ON nomes(sk)',
  `CREATE TABLE IF NOT EXISTS caixa (
    seq INTEGER PRIMARY KEY AUTOINCREMENT,
    para TEXT NOT NULL,             -- canal de quem recebe
    msg TEXT NOT NULL,              -- número da mensagem (o mesmo do recado no ntfy: o app não repete)
    env TEXT NOT NULL,              -- o recado inteiro, trancado de ponta a ponta
    quando INTEGER NOT NULL,
    UNIQUE (para, msg)
  )`,
  'CREATE INDEX IF NOT EXISTS caixa_para ON caixa(para, seq)',
  'CREATE TABLE IF NOT EXISTS limites (chave TEXT PRIMARY KEY, n INTEGER NOT NULL, ate INTEGER NOT NULL)'
];

// o mesmo jeito de falar com o banco que o D1 tem (prepare/bind/first/run/batch), em cima do SQLite do objeto
function banco(ctx) {
  const sql = ctx.storage.sql, q = t => t.replace(/\?\d+/g, '?');
  return {
    prepare: t => ({ bind: (...a) => ({ t, a,
      first: async () => sql.exec(q(t), ...a).toArray()[0] || null,
      all: async () => sql.exec(q(t), ...a).toArray(),
      run: async () => { sql.exec(q(t), ...a).toArray(); } }) }),
    batch: async passos => ctx.storage.transactionSync(() => { for (const p of passos) sql.exec(q(p.t), ...p.a).toArray(); })
  };
}

export class Nomes extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    for (const t of TABELAS) ctx.storage.sql.exec(t);
    // tabelas criadas antes da cópia no servidor
    for (const c of ['visto INTEGER', 'copia TEXT']) { try { ctx.storage.sql.exec('ALTER TABLE nomes ADD COLUMN ' + c); } catch (e) { /* já existe */ } }
    // ABANDONO_TESTE_MS só existe nos testes locais (wrangler dev --var), para não esperar 180 dias
    this.amb = { BD: banco(ctx), abandonoMs: +env.ABANDONO_TESTE_MS || 0,
      turnId: env.TURN_KEY_ID || '', turnSegredo: env.TURN_KEY_API_TOKEN || '', turnBase: env.TURN_API_TESTE || 'https://rtc.live.cloudflare.com' };
  }
  async fetch(req) { return atender(req, this.amb); }
}

export default {
  async fetch(req, env) {
    if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS });
    return env.NOMES.get(env.NOMES.idFromName('todos')).fetch(req);
  }
};

// Banco de dados (SQLite, um arquivo só) e todas as consultas.
import fs from 'node:fs'
import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import { TEXTOS } from './textos.js'
import { variantesTelefone } from './util.js'

const ESQUEMA = `
CREATE TABLE IF NOT EXISTS ajustes (chave TEXT PRIMARY KEY, valor TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS textos (chave TEXT PRIMARY KEY, corpo TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS itens (
  id INTEGER PRIMARY KEY,
  pai_id INTEGER REFERENCES itens(id) ON DELETE CASCADE,
  tipo TEXT NOT NULL CHECK (tipo IN ('menu', 'servico', 'texto', 'inscricao')),
  nome TEXT NOT NULL,
  titulo TEXT,                         -- menus: texto mostrado acima das opções
  no_nome INTEGER NOT NULL DEFAULT 1,  -- menus: entra no nome do serviço ("Cartas, jogo completo")
  preco INTEGER,                       -- centavos
  preco_primeira INTEGER,              -- centavos, preço para quem nunca fez pedido pago
  sob_consulta INTEGER NOT NULL DEFAULT 0,  -- 1 = preço é a taxa de envio; o Mago passa o valor depois
  disponivel INTEGER NOT NULL DEFAULT 1,
  esconder INTEGER NOT NULL DEFAULT 0,      -- 1 = some do menu quando indisponível
  posicao INTEGER NOT NULL DEFAULT 0,
  resposta TEXT,                       -- texto: o que o assistente responde
  passos TEXT,                         -- serviço: roteiro próprio (JSON); vazio = o roteiro padrão
  lista_id INTEGER                     -- inscrição: a lista de envios; vazio = parar de receber todas
);
CREATE TABLE IF NOT EXISTS clientes (
  jid TEXT PRIMARY KEY,
  nome_whatsapp TEXT,
  ignorado INTEGER NOT NULL DEFAULT 0,      -- contato pessoal do Mago: o assistente nunca responde
  com_mago INTEGER NOT NULL DEFAULT 0,      -- o Mago assumiu: o assistente fica quieto
  pausado_ate INTEGER,                      -- o Mago escreveu na conversa: quieto até essa hora
  estado TEXT,
  visto_em INTEGER,
  criado_em INTEGER
);
CREATE TABLE IF NOT EXISTS pedidos (
  id INTEGER PRIMARY KEY,
  cliente_jid TEXT NOT NULL,
  item_id INTEGER,
  servico TEXT NOT NULL,          -- "Cartas, jogo completo"
  preco INTEGER NOT NULL,
  primeira INTEGER NOT NULL DEFAULT 0,
  sob_consulta INTEGER NOT NULL DEFAULT 0,
  valor_trabalho INTEGER,
  trabalho_pago INTEGER NOT NULL DEFAULT 0,
  nome TEXT NOT NULL,
  nascimento TEXT NOT NULL,       -- '' quando o roteiro não pede
  respostas TEXT,                 -- JSON [{rotulo, valor}] das perguntas do roteiro
  foto TEXT,
  comprovante TEXT,
  comprovante_trabalho TEXT,
  situacao TEXT NOT NULL,
  criado_em INTEGER NOT NULL,
  atualizado_em INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS pedidos_cliente ON pedidos (cliente_jid);
CREATE INDEX IF NOT EXISTS pedidos_criado ON pedidos (criado_em);
CREATE TABLE IF NOT EXISTS listas (
  id INTEGER PRIMARY KEY,
  nome TEXT NOT NULL,
  por_signo INTEGER NOT NULL DEFAULT 0,  -- 1 = cada pessoa recebe o texto do seu signo
  modo TEXT NOT NULL DEFAULT 'fila',     -- fila (na ordem, cada texto uma vez), sorteio (um para todos), sorteio_pessoa
  horario TEXT NOT NULL DEFAULT '08:00',
  dias TEXT NOT NULL DEFAULT '0123456',  -- dias da semana, 0 = domingo
  modelo TEXT NOT NULL DEFAULT '{conteudo}',
  ativa INTEGER NOT NULL DEFAULT 1,
  ultimo_dia TEXT,                       -- último dia em que enviou
  posicao INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS conteudos (
  id INTEGER PRIMARY KEY,
  lista_id INTEGER NOT NULL REFERENCES listas(id) ON DELETE CASCADE,
  signo TEXT,
  texto TEXT NOT NULL,
  usado_em INTEGER,
  posicao INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS conteudos_lista ON conteudos (lista_id);
CREATE TABLE IF NOT EXISTS inscricoes (
  lista_id INTEGER NOT NULL REFERENCES listas(id) ON DELETE CASCADE,
  jid TEXT NOT NULL,
  signo TEXT,
  criado_em INTEGER NOT NULL,
  PRIMARY KEY (lista_id, jid)
);
CREATE TABLE IF NOT EXISTS usuarios (
  id INTEGER PRIMARY KEY,
  nome TEXT NOT NULL,
  telefone TEXT UNIQUE,
  usuario TEXT UNIQUE,
  senha TEXT
);
CREATE TABLE IF NOT EXISTS acessos (
  hash TEXT PRIMARY KEY,
  usuario_id INTEGER NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
  tipo TEXT NOT NULL,             -- link, codigo, sessao
  expira INTEGER NOT NULL,
  tentativas INTEGER NOT NULL DEFAULT 0
);
-- Para a Ágata achar a conversa ao mandar áudio: guarda cada conversa vista (sobrevive a reinícios do bot).
CREATE TABLE IF NOT EXISTS contatos (
  jid TEXT PRIMARY KEY,
  nome_salvo TEXT,       -- nome na agenda (sincronizado pelo WhatsApp)
  push_name TEXT,        -- nome que a pessoa usa no WhatsApp dela
  ultimo_texto TEXT,     -- texto da última mensagem recebida (para casar pela mensagem que chegou)
  visto_em INTEGER
);
-- Anotações da ficha de cada cliente (só você vê; nada disso vai para o cliente).
CREATE TABLE IF NOT EXISTS anotacoes (
  id INTEGER PRIMARY KEY,
  cliente_jid TEXT NOT NULL,
  texto TEXT NOT NULL,
  criado_em INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS anotacoes_cliente ON anotacoes (cliente_jid);
-- Agenda: horários marcados com clientes.
CREATE TABLE IF NOT EXISTS agendamentos (
  id INTEGER PRIMARY KEY,
  cliente_jid TEXT NOT NULL,
  nome TEXT NOT NULL,
  servico TEXT,
  inicio INTEGER NOT NULL,          -- instante do horário
  duracao INTEGER NOT NULL DEFAULT 60,  -- minutos
  situacao TEXT NOT NULL DEFAULT 'marcado',  -- marcado, confirmado, cancelado
  lembrete_enviado INTEGER,         -- quando o lembrete saiu (vazio = ainda não)
  cancelado_por TEXT,               -- cliente ou voce
  criado_em INTEGER NOT NULL,
  atualizado_em INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS agendamentos_inicio ON agendamentos (inicio);
-- Lista de espera: quem quer um horário caso vague um.
CREATE TABLE IF NOT EXISTS espera (
  id INTEGER PRIMARY KEY,
  cliente_jid TEXT NOT NULL,
  nome TEXT NOT NULL,
  dia TEXT,                          -- "2026-12-14" (só esse dia) ou vazio (qualquer dia)
  servico TEXT,
  situacao TEXT NOT NULL DEFAULT 'aguardando',  -- aguardando, oferecido, atendido, desistiu
  vaga_id INTEGER,                   -- o agendamento cancelado cujo horário foi oferecido
  oferecido_em INTEGER,
  criado_em INTEGER NOT NULL
);
-- Situações (em chamada, dormindo...): o que as pessoas deixaram dito enquanto você não podia atender.
CREATE TABLE IF NOT EXISTS recados (
  id INTEGER PRIMARY KEY,
  jid TEXT NOT NULL,
  nome TEXT,
  tipo TEXT NOT NULL,              -- texto, audio, imagem, chamada, outro
  texto TEXT NOT NULL,
  situacao TEXT,
  urgente INTEGER NOT NULL DEFAULT 0,
  criado_em INTEGER NOT NULL,
  lido_em INTEGER
);
CREATE INDEX IF NOT EXISTS recados_jid ON recados (jid, criado_em);
-- Quando a situação respondeu a cada pessoa pela última vez (para não repetir).
CREATE TABLE IF NOT EXISTS situacao_resp (
  jid TEXT PRIMARY KEY,
  em INTEGER NOT NULL,
  volta_em INTEGER
);
`

export const SITUACOES = {
  novo: 'Novo, para atender',
  aguardando_pagamento: 'Aguardando pagamento',
  conferir: 'Pagamento para conferir',
  com_mago: 'Em atendimento',
  concluido: 'Concluído',
  cancelado: 'Cancelado'
}

// O roteiro padrão: o que perguntar ao cliente depois que ele escolhe um serviço, na ordem.
// Passos: { tipo: 'nome', completo }, { tipo: 'nascimento' }, { tipo: 'foto' }, { tipo: 'pergunta', rotulo, pergunta }
export const PASSOS_PADRAO = [{ tipo: 'nome', completo: true }]

export const AJUSTES_PADRAO = {
  perfil_nome: '',
  nome_atendente: '',
  // Quem responde os clientes: 'robo' (o menu do Atendente, como sempre), 'agata' (o bot fica quieto e a Ágata,
  // no Lançador, responde cada mensagem) ou 'recado' (o bot fica quieto e a Ágata deixa um recado). Troca-se pelo
  // Lançador (POST /api/lancador/modo).
  modo_atendimento: 'robo',
  pagamento: 'pix',               // pix: serviço com preço pede Pix e comprovante; nenhum: o pedido vai direto para você
  passos: JSON.stringify(PASSOS_PADRAO),
  palavra_sair: 'sair',
  pix_tipo: 'CPF',
  pix_chave: 'PREENCHER NO PAINEL',
  pix_titular: 'PREENCHER NO PAINEL',
  pix_banco: '',
  pausa_horas: '12',
  limite_horas: '24',
  retencao_dias: '90',
  aviso_numero: '',
  cmd_pagou: 'pagou',
  cmd_assumir: 'assumir',
  cmd_liberar: 'liberar',
  cmd_valor: 'valor',
  cmd_hoje: 'pedidos de hoje',
  cmd_ajuda: 'ajuda',
  cmd_painel: 'painel',
  // Resumo do dia falado: horário (HH:MM) em que o resumo vira aviso no celular; vazio = desligado.
  resumo_horario: '',
  resumo_ultimo_dia: '',
  // Fichas: depois de quantos dias sem mensagem o cliente entra na lista de quem sumiu.
  sumiu_dias: '30',
  // Agenda: quantas horas antes o lembrete sai (0 = sem lembrete); ler comprovante com IA (manda a imagem ao Gemini).
  lembrete_horas: '24',
  ia_ler_comprovante: '0',
  // Situações (em chamada, dormindo...): ver situacoes.js. Os JSON começam vazios e usam os padrões do programa.
  situacao_manual: '',          // { id, ate } escolhida à mão (por voz ou painel)
  situacao_defs: '{}',          // textos e nomes que você mudou, por situação
  situacao_horarios: '[]',      // [{ situacao, de, ate, dias }]
  situacao_audios: '{}',        // áudio guardado por situação { id: { arquivo, texto } }
  situacao_nao_perturbe: '',    // situação que o modo Não perturbe do celular liga (vazio = nenhuma)
  situacao_ultima: 'normal',
  situacao_intervalo_horas: '6',
  situacao_urgentes: 'urgente, urgência, emergência, socorro, é grave',
  situacao_formato: 'audio_ou_texto',  // audio_ou_texto, texto, audio_e_texto
  situacao_dono: '',            // como a assistente chama quem ela atende ("Wiliam"); vazio = não diz o nome
  situacao_assistente: '',      // nome da assistente ("Ágata"); o Lançador manda
  situacao_chamada_perdida: '1',  // numa situação que responde, quem ligou e você não atendeu recebe a resposta
  situacao_texto_chamada_normal: '',  // vazio = não responde chamada perdida quando você está normal
  situacao_tts: '0',            // gerar o áudio das situações com a voz do Gemini (o texto vai ao Google)
  situacao_voz: 'Kore',         // voz do Gemini para isso
  situacao_transcrever: '0'     // transcrever áudios do recado com IA (o áudio vai ao Google ou ao Groq)
}

function semear (db) {
  const ins = db.prepare('INSERT OR IGNORE INTO ajustes (chave, valor) VALUES (?, ?)')
  for (const [k, v] of Object.entries(AJUSTES_PADRAO)) ins.run(k, v)
  const insT = db.prepare('INSERT OR IGNORE INTO textos (chave, corpo) VALUES (?, ?)')
  for (const t of TEXTOS) insT.run(t.chave, t.padrao)
}

// Bancos de antes dos perfis: acrescenta o que falta sem perder nada.
function migrar (db) {
  const colunas = (t) => db.prepare(`PRAGMA table_info(${t})`).all().map(c => c.name)
  const itens = db.prepare("SELECT sql FROM sqlite_master WHERE name = 'itens'").get()?.sql || ''
  if (!itens.includes("'inscricao'")) {
    db.exec('PRAGMA foreign_keys = OFF')
    db.exec('BEGIN')
    db.exec('ALTER TABLE itens RENAME TO itens_antigo')
    db.exec(ESQUEMA)
    const antigas = colunas('itens_antigo').filter(c => colunas('itens').includes(c)).join(', ')
    db.exec(`INSERT INTO itens (${antigas}) SELECT ${antigas} FROM itens_antigo`)
    db.exec('DROP TABLE itens_antigo')
    db.exec('COMMIT')
    db.exec('PRAGMA foreign_keys = ON')
  }
  if (!colunas('pedidos').includes('respostas')) db.exec('ALTER TABLE pedidos ADD COLUMN respostas TEXT')
}

// O arquivo do banco na pasta de dados: atendente.db, ou o mago.db de antes, se só ele existir.
export function arquivoBanco (pasta) {
  const novo = path.join(pasta, 'atendente.db')
  const antigo = path.join(pasta, 'mago.db')
  return !fs.existsSync(novo) && fs.existsSync(antigo) ? antigo : novo
}

export function abrirBanco (arquivo) {
  const db = new DatabaseSync(arquivo)
  db.exec('PRAGMA journal_mode = WAL; PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 5000;')
  db.exec(ESQUEMA)
  migrar(db)
  semear(db)
  return criarConsultas(db)
}

function criarConsultas (db) {
  const q = (sql) => db.prepare(sql)
  return {
    db,

    // Ajustes e textos
    ajuste: (k) => q('SELECT valor FROM ajustes WHERE chave = ?').get(k)?.valor ?? AJUSTES_PADRAO[k] ?? '',
    ajustes: () => Object.fromEntries(q('SELECT chave, valor FROM ajustes').all().map(r => [r.chave, r.valor])),
    salvarAjuste: (k, v) => q('INSERT INTO ajustes (chave, valor) VALUES (?, ?) ON CONFLICT(chave) DO UPDATE SET valor = excluded.valor').run(k, String(v)),
    texto: (k) => q('SELECT corpo FROM textos WHERE chave = ?').get(k)?.corpo ?? '',
    salvarTexto: (k, v) => q('INSERT INTO textos (chave, corpo) VALUES (?, ?) ON CONFLICT(chave) DO UPDATE SET corpo = excluded.corpo').run(k, v),

    // Serviços
    item: (id) => q('SELECT * FROM itens WHERE id = ?').get(id),
    filhos: (paiId) => paiId == null
      ? q('SELECT * FROM itens WHERE pai_id IS NULL ORDER BY posicao, id').all()
      : q('SELECT * FROM itens WHERE pai_id = ? ORDER BY posicao, id').all(paiId),
    todosItens: () => q('SELECT * FROM itens ORDER BY posicao, id').all(),
    criarItem (paiId, tipo, nome) {
      const pos = (paiId == null
        ? q('SELECT MAX(posicao) AS p FROM itens WHERE pai_id IS NULL').get()
        : q('SELECT MAX(posicao) AS p FROM itens WHERE pai_id = ?').get(paiId)).p ?? 0
      return Number(q('INSERT INTO itens (pai_id, tipo, nome, posicao) VALUES (?, ?, ?, ?)').run(paiId, tipo, nome, pos + 1).lastInsertRowid)
    },
    salvarItem: (id, c) => q(`UPDATE itens SET nome = ?, titulo = ?, no_nome = ?, preco = ?, preco_primeira = ?,
        sob_consulta = ?, disponivel = ?, esconder = ?, resposta = ?, passos = ?, lista_id = ? WHERE id = ?`)
      .run(c.nome, c.titulo ?? null, c.no_nome ?? 1, c.preco ?? null, c.preco_primeira ?? null, c.sob_consulta ?? 0,
        c.disponivel ?? 1, c.esconder ?? 0, c.resposta ?? null, c.passos ?? null, c.lista_id ?? null, id),
    excluirItem: (id) => q('DELETE FROM itens WHERE id = ?').run(id),
    // Troca de lugar com o vizinho de cima (-1) ou de baixo (+1). Retorna false se já está na ponta.
    moverItem (id, direcao) {
      const it = q('SELECT * FROM itens WHERE id = ?').get(id)
      if (!it) return false
      const irmaos = this.filhos(it.pai_id)
      const i = irmaos.findIndex(x => x.id === id)
      const j = i + direcao
      if (j < 0 || j >= irmaos.length) return false
      ;[irmaos[i], irmaos[j]] = [irmaos[j], irmaos[i]]
      const up = q('UPDATE itens SET posicao = ? WHERE id = ?')
      irmaos.forEach((x, k) => up.run(k + 1, x.id))
      return true
    },

    // Clientes
    cliente: (jid) => q('SELECT * FROM clientes WHERE jid = ?').get(jid),
    // Para o Lançador achar uma conversa pelo nome quando a Ágata manda áudio pelo Atendente.
    clientesRecentes: (limite = 500) => q('SELECT jid, nome_whatsapp, visto_em FROM clientes WHERE ignorado = 0 ORDER BY visto_em DESC LIMIT ?').all(limite),
    // Contatos vistos (guardados no banco para a Ágata achar a conversa do áudio mesmo depois de o bot reiniciar).
    tocarContato (jid, { nomeSalvo, pushName, texto, quando } = {}) {
      q(`INSERT INTO contatos (jid, nome_salvo, push_name, ultimo_texto, visto_em) VALUES (?, ?, ?, ?, ?)
         ON CONFLICT(jid) DO UPDATE SET
           nome_salvo = COALESCE(excluded.nome_salvo, contatos.nome_salvo),
           push_name = COALESCE(excluded.push_name, contatos.push_name),
           ultimo_texto = COALESCE(excluded.ultimo_texto, contatos.ultimo_texto),
           visto_em = MAX(COALESCE(excluded.visto_em, 0), COALESCE(contatos.visto_em, 0))`)
        .run(jid, nomeSalvo ?? null, pushName ?? null, texto ?? null, quando ?? null)
    },
    contatosRecentes: (limite = 1000) => q('SELECT jid, nome_salvo, push_name, ultimo_texto, visto_em FROM contatos ORDER BY visto_em DESC LIMIT ?').all(limite),
    contarContatos: () => q('SELECT COUNT(*) n FROM contatos').get().n,
    tocarCliente (jid, nomeWhatsapp, agora) {
      q(`INSERT INTO clientes (jid, nome_whatsapp, visto_em, criado_em) VALUES (?, ?, ?, ?)
         ON CONFLICT(jid) DO UPDATE SET visto_em = excluded.visto_em,
           nome_whatsapp = COALESCE(excluded.nome_whatsapp, clientes.nome_whatsapp)`)
        .run(jid, nomeWhatsapp || null, agora, agora)
      return q('SELECT * FROM clientes WHERE jid = ?').get(jid)
    },
    salvarEstado: (jid, estado) => q('UPDATE clientes SET estado = ? WHERE jid = ?').run(estado ? JSON.stringify(estado) : null, jid),
    marcarComMago: (jid, sim) => q('UPDATE clientes SET com_mago = ?, pausado_ate = NULL WHERE jid = ?').run(sim ? 1 : 0, jid),
    pausar: (jid, ate) => q('UPDATE clientes SET pausado_ate = ? WHERE jid = ?').run(ate, jid),
    marcarIgnorado: (jid, sim) => q('UPDATE clientes SET ignorado = ? WHERE jid = ?').run(sim ? 1 : 0, jid),
    contatos: () => q(`SELECT c.*, (SELECT COUNT(*) FROM pedidos p WHERE p.cliente_jid = c.jid) AS pedidos
                       FROM clientes c ORDER BY c.ignorado DESC, c.visto_em DESC LIMIT 300`).all(),
    clientePorNome (nome) {
      const sem = (t) => String(t || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').trim()
      const alvo = sem(nome)
      if (!alvo) return []
      const todos = q(`SELECT c.jid, c.nome_whatsapp, c.visto_em,
          (SELECT p.nome FROM pedidos p WHERE p.cliente_jid = c.jid ORDER BY p.id DESC LIMIT 1) AS nome_pedido
        FROM clientes c WHERE c.ignorado = 0`).all()
      const bate = (c) => [c.nome_whatsapp, c.nome_pedido].some(n => sem(n).includes(alvo))
      return todos.filter(bate).sort((a, b) => (b.visto_em || 0) - (a.visto_em || 0))
    },
    pedidosDoCliente: (jid) => q('SELECT * FROM pedidos WHERE cliente_jid = ? ORDER BY id DESC LIMIT 50').all(jid),
    anotacoes: (jid) => q('SELECT * FROM anotacoes WHERE cliente_jid = ? ORDER BY id DESC').all(jid),

    // Recados das situações
    criarRecado: (r, agora) => Number(q('INSERT INTO recados (jid, nome, tipo, texto, situacao, urgente, criado_em) VALUES (?, ?, ?, ?, ?, ?, ?)')
      .run(r.jid, r.nome || null, r.tipo, r.texto, r.situacao || null, r.urgente ? 1 : 0, agora).lastInsertRowid),
    recadosNaoLidos: () => q('SELECT * FROM recados WHERE lido_em IS NULL ORDER BY id').all(),
    recadosRecentes: (limite = 30) => q('SELECT * FROM recados ORDER BY id DESC LIMIT ?').all(limite),
    recadosDesde: (jid, desde) => q('SELECT * FROM recados WHERE jid = ? AND criado_em >= ? ORDER BY id').all(jid, desde),
    marcarRecadosLidos: (agora) => Number(q('UPDATE recados SET lido_em = ? WHERE lido_em IS NULL').run(agora).changes),
    apagarRecadosAntes: (antes) => q('DELETE FROM recados WHERE criado_em < ?').run(antes),
    respostaDaSituacao: (jid) => q('SELECT * FROM situacao_resp WHERE jid = ?').get(jid),
    gravarRespostaDaSituacao: (jid, em, voltaEm = null) => q(`INSERT INTO situacao_resp (jid, em, volta_em) VALUES (?, ?, ?)
      ON CONFLICT(jid) DO UPDATE SET em = excluded.em, volta_em = excluded.volta_em`).run(jid, em, voltaEm),
    gravarVoltaDaSituacao: (jid, em) => q('UPDATE situacao_resp SET volta_em = ? WHERE jid = ?').run(em, jid),
    apagarRespostaDaSituacao: (jid) => q('DELETE FROM situacao_resp WHERE jid = ?').run(jid),
    criarAnotacao: (jid, texto, agora) => Number(q('INSERT INTO anotacoes (cliente_jid, texto, criado_em) VALUES (?, ?, ?)').run(jid, texto, agora).lastInsertRowid),
    excluirAnotacao: (id) => q('DELETE FROM anotacoes WHERE id = ?').run(id).changes,
    // Clientes que já pediram e não escrevem desde antes de `ate`.
    clientesSumidos: (ate) => q(`SELECT c.jid, c.nome_whatsapp, c.visto_em,
        (SELECT COUNT(*) FROM pedidos p WHERE p.cliente_jid = c.jid AND p.situacao IN ('com_mago', 'concluido')) AS pedidos,
        (SELECT p.servico FROM pedidos p WHERE p.cliente_jid = c.jid AND p.situacao IN ('com_mago', 'concluido') ORDER BY p.id DESC LIMIT 1) AS ultimo_servico
      FROM clientes c WHERE c.ignorado = 0 AND c.visto_em < ?
        AND EXISTS (SELECT 1 FROM pedidos p WHERE p.cliente_jid = c.jid AND p.situacao IN ('com_mago', 'concluido'))
      ORDER BY c.visto_em DESC LIMIT 50`).all(ate),
    pedidosAtualizadosDesde: (ts) => q('SELECT * FROM pedidos WHERE atualizado_em >= ? ORDER BY id').all(ts),
    // Agenda
    agendamento: (id) => q('SELECT * FROM agendamentos WHERE id = ?').get(id),
    criarAgendamento: (a, agora) => Number(q(`INSERT INTO agendamentos (cliente_jid, nome, servico, inicio, duracao, situacao, lembrete_enviado, criado_em, atualizado_em)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`).run(a.cliente_jid, a.nome, a.servico || null, a.inicio, a.duracao || 60, a.situacao || 'marcado', a.lembrete_enviado ?? null, agora, agora).lastInsertRowid),
    atualizarAgendamento (id, campos, agora) {
      const ks = Object.keys(campos)
      q(`UPDATE agendamentos SET ${ks.map(k => `${k} = ?`).join(', ')}, atualizado_em = ? WHERE id = ?`).run(...ks.map(k => campos[k]), agora, id)
    },
    agendamentosEntre: (de, ate, comCancelados = false) => q(`SELECT * FROM agendamentos WHERE inicio >= ? AND inicio < ?
      ${comCancelados ? '' : "AND situacao != 'cancelado'"} ORDER BY inicio`).all(de, ate),
    agendamentosAFrente: (de) => q("SELECT * FROM agendamentos WHERE inicio >= ? AND situacao != 'cancelado' ORDER BY inicio LIMIT 100").all(de),
    agendamentosDoCliente: (jid, de) => q("SELECT * FROM agendamentos WHERE cliente_jid = ? AND inicio >= ? AND situacao != 'cancelado' ORDER BY inicio").all(jid, de),
    canceladosAFrente: (de) => q("SELECT * FROM agendamentos WHERE inicio >= ? AND situacao = 'cancelado' ORDER BY inicio LIMIT 50").all(de),
    // Marcados que ainda não receberam lembrete e começam entre agora e `ate`.
    agendamentosParaLembrar: (agora, ate) => q("SELECT * FROM agendamentos WHERE situacao = 'marcado' AND lembrete_enviado IS NULL AND inicio > ? AND inicio <= ? ORDER BY inicio").all(agora, ate),
    lembreteAberto: (jid, agora) => q("SELECT * FROM agendamentos WHERE cliente_jid = ? AND situacao = 'marcado' AND lembrete_enviado IS NOT NULL AND inicio > ? ORDER BY lembrete_enviado DESC LIMIT 1").get(jid, agora),
    // Lista de espera
    espera: (id) => q('SELECT * FROM espera WHERE id = ?').get(id),
    esperas: (situacoes = ['aguardando', 'oferecido']) => q(`SELECT * FROM espera WHERE situacao IN (${situacoes.map(() => '?').join(',')}) ORDER BY id`).all(...situacoes),
    criarEspera: (e, agora) => Number(q('INSERT INTO espera (cliente_jid, nome, dia, servico, criado_em) VALUES (?, ?, ?, ?, ?)').run(e.cliente_jid, e.nome, e.dia || null, e.servico || null, agora).lastInsertRowid),
    atualizarEspera (id, campos) {
      const ks = Object.keys(campos)
      q(`UPDATE espera SET ${ks.map(k => `${k} = ?`).join(', ')} WHERE id = ?`).run(...ks.map(k => campos[k]), id)
    },
    ofertaAberta: (jid) => q("SELECT * FROM espera WHERE cliente_jid = ? AND situacao = 'oferecido' ORDER BY oferecido_em DESC LIMIT 1").get(jid),
    jaPagou: (jid) => q(`SELECT COUNT(*) AS n FROM pedidos WHERE cliente_jid = ? AND situacao IN ('com_mago', 'concluido')`).get(jid).n > 0,

    // Pedidos
    pedido: (id) => q('SELECT * FROM pedidos WHERE id = ?').get(id),
    criarPedido (p, agora) {
      return Number(q(`INSERT INTO pedidos (cliente_jid, item_id, servico, preco, primeira, sob_consulta, nome, nascimento, respostas, foto, situacao, criado_em, atualizado_em)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`)
        .run(p.cliente_jid, p.item_id, p.servico, p.preco, p.primeira ? 1 : 0, p.sob_consulta ? 1 : 0, p.nome, p.nascimento || '',
          p.respostas?.length ? JSON.stringify(p.respostas) : null, p.foto || null, p.situacao || 'aguardando_pagamento', agora, agora).lastInsertRowid)
    },
    atualizarPedido (id, campos, agora) {
      const ks = Object.keys(campos)
      q(`UPDATE pedidos SET ${ks.map(k => `${k} = ?`).join(', ')}, atualizado_em = ? WHERE id = ?`)
        .run(...ks.map(k => campos[k]), agora, id)
    },
    pedidos (situacao) {
      return situacao
        ? q('SELECT * FROM pedidos WHERE situacao = ? ORDER BY id DESC LIMIT 200').all(situacao)
        : q('SELECT * FROM pedidos ORDER BY id DESC LIMIT 200').all()
    },
    pedidosDesde: (ts) => q('SELECT * FROM pedidos WHERE criado_em >= ? ORDER BY id').all(ts),
    contarPorSituacao: () => Object.fromEntries(q('SELECT situacao, COUNT(*) AS n FROM pedidos GROUP BY situacao').all().map(r => [r.situacao, r.n])),
    pedidosComArquivosAntes: (ts) => q(`SELECT * FROM pedidos WHERE criado_em < ?
      AND (foto IS NOT NULL OR comprovante IS NOT NULL OR comprovante_trabalho IS NOT NULL)`).all(ts),

    // Listas de envio (carta do dia, signos...)
    lista: (id) => q('SELECT * FROM listas WHERE id = ?').get(id),
    listas: () => q('SELECT * FROM listas ORDER BY posicao, id').all(),
    criarLista (nome) {
      const pos = q('SELECT MAX(posicao) AS p FROM listas').get().p ?? 0
      return Number(q('INSERT INTO listas (nome, posicao) VALUES (?, ?)').run(nome, pos + 1).lastInsertRowid)
    },
    salvarLista: (id, l) => q(`UPDATE listas SET nome = ?, por_signo = ?, modo = ?, horario = ?, dias = ?, modelo = ?, ativa = ? WHERE id = ?`)
      .run(l.nome, l.por_signo ? 1 : 0, l.modo, l.horario, l.dias, l.modelo, l.ativa ? 1 : 0, id),
    marcarListaEnviada: (id, dia) => q('UPDATE listas SET ultimo_dia = ? WHERE id = ?').run(dia, id),
    excluirLista: (id) => q('DELETE FROM listas WHERE id = ?').run(id),
    conteudo: (id) => q('SELECT * FROM conteudos WHERE id = ?').get(id),
    conteudos: (listaId) => q('SELECT * FROM conteudos WHERE lista_id = ? ORDER BY usado_em IS NOT NULL, posicao, id').all(listaId),
    criarConteudo (listaId, texto, signo = null) {
      const pos = q('SELECT MAX(posicao) AS p FROM conteudos WHERE lista_id = ?').get(listaId).p ?? 0
      return Number(q('INSERT INTO conteudos (lista_id, signo, texto, posicao) VALUES (?, ?, ?, ?)').run(listaId, signo || null, texto, pos + 1).lastInsertRowid)
    },
    salvarConteudo: (id, texto, signo) => q('UPDATE conteudos SET texto = ?, signo = ? WHERE id = ?').run(texto, signo || null, id),
    usarConteudo: (id, agora) => q('UPDATE conteudos SET usado_em = ? WHERE id = ?').run(agora, id),
    reusarConteudos: (listaId) => q('UPDATE conteudos SET usado_em = NULL WHERE lista_id = ?').run(listaId),
    excluirConteudo: (id) => q('DELETE FROM conteudos WHERE id = ?').run(id),
    inscrever: (listaId, jid, signo, agora) => q(`INSERT INTO inscricoes (lista_id, jid, signo, criado_em) VALUES (?, ?, ?, ?)
        ON CONFLICT(lista_id, jid) DO UPDATE SET signo = excluded.signo`).run(listaId, jid, signo || null, agora),
    desinscrever: (listaId, jid) => q('DELETE FROM inscricoes WHERE lista_id = ? AND jid = ?').run(listaId, jid),
    desinscreverTudo: (jid) => q('DELETE FROM inscricoes WHERE jid = ?').run(jid).changes,
    inscricao: (listaId, jid) => q('SELECT * FROM inscricoes WHERE lista_id = ? AND jid = ?').get(listaId, jid),
    inscricoesDe: (jid) => q('SELECT i.*, l.nome FROM inscricoes i JOIN listas l ON l.id = i.lista_id WHERE i.jid = ?').all(jid),
    inscritos: (listaId) => q(`SELECT i.*, c.nome_whatsapp FROM inscricoes i LEFT JOIN clientes c ON c.jid = i.jid
        WHERE i.lista_id = ? ORDER BY i.criado_em`).all(listaId),
    contarInscritos: (listaId) => q('SELECT COUNT(*) AS n FROM inscricoes WHERE lista_id = ?').get(listaId).n,

    // Usuários do painel e acessos
    usuario: (id) => q('SELECT * FROM usuarios WHERE id = ?').get(id),
    usuarioPorTelefone (tel) {
      for (const v of variantesTelefone(tel)) {
        const u = q('SELECT * FROM usuarios WHERE telefone = ?').get(v)
        if (u) return u
      }
    },
    usuarioPorLogin: (u) => q('SELECT * FROM usuarios WHERE usuario = ?').get(u),
    usuarios: () => q('SELECT * FROM usuarios ORDER BY nome').all(),
    criarUsuario: (u) => Number(q('INSERT INTO usuarios (nome, telefone, usuario, senha) VALUES (?, ?, ?, ?)')
      .run(u.nome, u.telefone || null, u.usuario || null, u.senha || null).lastInsertRowid),
    salvarUsuario: (id, u) => q('UPDATE usuarios SET nome = ?, telefone = ?, usuario = ? WHERE id = ?').run(u.nome, u.telefone || null, u.usuario || null, id),
    salvarSenha: (id, hash) => q('UPDATE usuarios SET senha = ? WHERE id = ?').run(hash, id),
    excluirUsuario: (id) => q('DELETE FROM usuarios WHERE id = ?').run(id),
    criarAcesso: (hash, usuarioId, tipo, expira) => q('INSERT INTO acessos (hash, usuario_id, tipo, expira) VALUES (?, ?, ?, ?)').run(hash, usuarioId, tipo, expira),
    acesso: (hash) => q('SELECT * FROM acessos WHERE hash = ?').get(hash),
    codigoAtivo: (usuarioId, agora) => q(`SELECT * FROM acessos WHERE usuario_id = ? AND tipo = 'codigo' AND expira > ? ORDER BY expira DESC LIMIT 1`).get(usuarioId, agora),
    somarTentativa: (hash) => q('UPDATE acessos SET tentativas = tentativas + 1 WHERE hash = ?').run(hash),
    apagarAcesso: (hash) => q('DELETE FROM acessos WHERE hash = ?').run(hash),
    apagarCodigos: (usuarioId) => q(`DELETE FROM acessos WHERE usuario_id = ? AND tipo IN ('codigo', 'link')`).run(usuarioId),
    limparAcessos: (agora) => q('DELETE FROM acessos WHERE expira < ?').run(agora)
  }
}

// Perfis: tudo o que faz um atendimento ser "o do Mago", "o do salão" ou "o da loja", num arquivo só.
// Um perfil traz: nome de quem atende, roteiro (o que perguntar), pagamento, mensagens, menu com serviços
// e preços, palavras de comando, prazos e as listas de envio com seus textos.
// Nunca traz: clientes, pedidos, fotos, comprovantes, inscritos, usuários ou a conexão do WhatsApp.
// A chave Pix só vai se você escolher.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { AJUSTES_PADRAO } from './db.js'
import { TEXTOS_POR_CHAVE } from './textos.js'

export const FORMATO = 'atendente-perfil'
export const PASTA_MODELOS = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'perfis')

const AJUSTES_DO_PERFIL = ['nome_atendente', 'pagamento', 'passos', 'palavra_sair', 'pausa_horas', 'limite_horas', 'retencao_dias',
  'modo_atendimento', 'cmd_pagou', 'cmd_assumir', 'cmd_liberar', 'cmd_valor', 'cmd_hoje', 'cmd_ajuda', 'cmd_painel']
const AJUSTES_PIX = ['pix_tipo', 'pix_chave', 'pix_titular', 'pix_banco']
// Situações (em chamada, dormindo...): vão no perfil só os textos, horários e regras. Nunca o áudio, o seu nome, o nome
// da assistente, a situação de agora, os recados nem o interruptor de transcrição por IA. Perfil sem este bloco não
// mexe nas situações de quem importa.
const AJUSTES_SITUACOES = ['situacao_intervalo_horas', 'situacao_urgentes', 'situacao_formato', 'situacao_chamada_perdida', 'situacao_texto_chamada_normal', 'situacao_nao_perturbe']
const CAMPOS_ITEM = ['tipo', 'nome', 'titulo', 'no_nome', 'preco', 'preco_primeira', 'sob_consulta', 'disponivel', 'esconder', 'resposta']
const CAMPOS_LISTA = ['nome', 'por_signo', 'modo', 'horario', 'dias', 'modelo', 'ativa']

export function exportarPerfil (banco, { incluirPix = false, nome, descricao } = {}) {
  const a = banco.ajustes()
  const ajustes = {}
  for (const k of AJUSTES_DO_PERFIL) if (k in a) ajustes[k] = a[k]
  if (incluirPix) for (const k of AJUSTES_PIX) ajustes[k] = a[k] ?? ''
  if (ajustes.passos) { try { ajustes.passos = JSON.parse(ajustes.passos) } catch { /* fica como texto */ } }

  const listas = banco.listas()
  const indiceLista = new Map(listas.map((l, i) => [l.id, i]))
  const arvore = (paiId) => banco.filhos(paiId).map(it => {
    const o = {}
    for (const k of CAMPOS_ITEM) if (it[k] != null) o[k] = it[k]
    if (it.passos) { try { o.passos = JSON.parse(it.passos) } catch { /* nada */ } }
    if (it.tipo === 'inscricao') o.lista = it.lista_id != null && indiceLista.has(it.lista_id) ? indiceLista.get(it.lista_id) : null
    if (it.tipo === 'menu') o.itens = arvore(it.id)
    return o
  })

  const textos = {}
  for (const k of Object.keys(TEXTOS_POR_CHAVE)) textos[k] = banco.texto(k)

  const situacoes = {
    defs: JSON.parse(a.situacao_defs || '{}'),
    horarios: JSON.parse(a.situacao_horarios || '[]'),
    ajustes: Object.fromEntries(AJUSTES_SITUACOES.map(k => [k, a[k] ?? AJUSTES_PADRAO[k]]))
  }

  return {
    formato: FORMATO,
    versao: 1,
    nome: nome || a.perfil_nome || 'Meu atendimento',
    descricao: descricao || '',
    exportado_em: new Date().toISOString(),
    ajustes,
    textos,
    situacoes,
    itens: arvore(null),
    listas: listas.map(l => {
      const o = {}
      for (const k of CAMPOS_LISTA) o[k] = l[k]
      o.conteudos = banco.conteudos(l.id).map(c => (c.signo ? { signo: c.signo, texto: c.texto } : { texto: c.texto }))
      return o
    })
  }
}

// Confere o arquivo antes de mexer em qualquer coisa. Devolve a lista de problemas (vazia = pode aplicar).
export function conferirPerfil (p) {
  const erros = []
  if (!p || typeof p !== 'object' || Array.isArray(p)) return ['O arquivo não é um perfil.']
  if (p.formato !== FORMATO) erros.push('O arquivo não é um perfil do Atendente.')
  if (p.ajustes != null && typeof p.ajustes !== 'object') erros.push('Ajustes inválidos.')
  if (p.textos != null && typeof p.textos !== 'object') erros.push('Mensagens inválidas.')
  if (p.itens != null && !Array.isArray(p.itens)) erros.push('Menu inválido.')
  if (p.listas != null && !Array.isArray(p.listas)) erros.push('Listas de envio inválidas.')
  if (p.situacoes != null && (typeof p.situacoes !== 'object' || Array.isArray(p.situacoes))) erros.push('Situações inválidas.')
  let n = 0
  const ver = (itens, fundo) => {
    for (const it of itens || []) {
      if (++n > 2000) { erros.push('Itens demais no menu.'); return }
      if (!it || typeof it.nome !== 'string' || !it.nome.trim()) erros.push('Há um item do menu sem nome.')
      if (!['menu', 'servico', 'texto', 'inscricao'].includes(it?.tipo)) erros.push(`Tipo desconhecido no item ${it?.nome || ''}.`)
      if (fundo > 8) erros.push('O menu tem níveis demais.')
      if (it?.tipo === 'menu') ver(it.itens, fundo + 1)
    }
  }
  ver(p.itens, 0)
  return [...new Set(erros)]
}

const num = (v) => (v == null || v === '' ? null : Math.round(Number(v)) || 0)

/**
 * Troca o atendimento atual pelo do perfil: mensagens, menu, listas e ajustes do perfil.
 * Inscritos das listas com o mesmo nome continuam inscritos. Pedidos e clientes não mudam.
 * A chave Pix só muda se o perfil trouxer uma.
 */
export function aplicarPerfil (banco, p) {
  const erros = conferirPerfil(p)
  if (erros.length) throw new Error(erros.join(' '))
  const db = banco.db
  db.exec('BEGIN')
  try {
    // ajustes: os do perfil; os que ele não traz voltam ao padrão (menos Pix, que fica como está)
    for (const k of AJUSTES_DO_PERFIL) {
      let v = p.ajustes?.[k] ?? AJUSTES_PADRAO[k]
      if (k === 'passos' && typeof v !== 'string') v = JSON.stringify(v)
      banco.salvarAjuste(k, v)
    }
    for (const k of AJUSTES_PIX) if (p.ajustes?.[k]) banco.salvarAjuste(k, String(p.ajustes[k]))
    if (p.situacoes) {
      const sit = p.situacoes
      const defs = {}
      for (const [id, d] of Object.entries(sit.defs && typeof sit.defs === 'object' ? sit.defs : {}).slice(0, 30)) {
        if (!/^[a-z0-9_]{1,24}$/.test(id) || !d || typeof d !== 'object') continue
        defs[id] = {}
        for (const c of ['nome', 'texto', 'volta']) if (typeof d[c] === 'string') defs[id][c] = d[c].slice(0, 900)
        if (['responder', 'perfil', 'passar'].includes(d.acao) && id !== 'normal') defs[id].acao = d.acao
      }
      banco.salvarAjuste('situacao_defs', JSON.stringify(defs))
      banco.salvarAjuste('situacao_horarios', JSON.stringify((Array.isArray(sit.horarios) ? sit.horarios : []).slice(0, 20).filter(h => h && typeof h.situacao === 'string' && /^\d{1,2}:\d{2}$/.test(h.de) && /^\d{1,2}:\d{2}$/.test(h.ate))))
      for (const k of AJUSTES_SITUACOES) if (sit.ajustes && typeof sit.ajustes[k] === 'string') banco.salvarAjuste(k, sit.ajustes[k].slice(0, 500))
    }
    banco.salvarAjuste('perfil_nome', String(p.nome || 'Perfil sem nome'))

    // mensagens: as do perfil; as que faltam voltam ao texto original
    for (const [k, t] of Object.entries(TEXTOS_POR_CHAVE)) {
      const v = p.textos?.[k]
      banco.salvarTexto(k, typeof v === 'string' ? v.replace(/\r\n/g, '\n') : t.padrao)
    }

    // listas: as de mesmo nome são reaproveitadas (os inscritos ficam); as outras são apagadas
    const antigas = new Map(banco.listas().map(l => [l.nome.trim().toLowerCase(), l]))
    const novasIds = []
    for (const [i, l] of (p.listas || []).entries()) {
      const nome = String(l.nome || `Lista ${i + 1}`).trim()
      const existente = antigas.get(nome.toLowerCase())
      const id = existente ? existente.id : banco.criarLista(nome)
      if (existente) antigas.delete(nome.toLowerCase())
      banco.salvarLista(id, {
        nome,
        por_signo: !!l.por_signo,
        modo: ['fila', 'sorteio', 'sorteio_pessoa'].includes(l.modo) ? l.modo : 'fila',
        horario: /^\d{2}:\d{2}$/.test(l.horario || '') ? l.horario : '08:00',
        dias: String(l.dias ?? '0123456').replace(/[^0-6]/g, '') || '0123456',
        modelo: typeof l.modelo === 'string' && l.modelo.trim() ? l.modelo : '{conteudo}',
        ativa: l.ativa !== false && l.ativa !== 0
      })
      db.prepare('DELETE FROM conteudos WHERE lista_id = ?').run(id)
      for (const c of l.conteudos || []) {
        const texto = typeof c === 'string' ? c : c?.texto
        if (texto && String(texto).trim()) banco.criarConteudo(id, String(texto).replace(/\r\n/g, '\n'), typeof c === 'object' ? c.signo : null)
      }
      novasIds.push(id)
    }
    for (const l of antigas.values()) banco.excluirLista(l.id)

    // menu: apaga e monta de novo
    db.exec('DELETE FROM itens')
    const montar = (itens, paiId) => {
      for (const it of itens || []) {
        const id = banco.criarItem(paiId, it.tipo, String(it.nome).trim())
        banco.salvarItem(id, {
          nome: String(it.nome).trim(),
          titulo: it.titulo || null,
          no_nome: it.no_nome === 0 || it.no_nome === false ? 0 : 1,
          preco: num(it.preco),
          preco_primeira: num(it.preco_primeira),
          sob_consulta: it.sob_consulta ? 1 : 0,
          disponivel: it.disponivel === 0 || it.disponivel === false ? 0 : 1,
          esconder: it.esconder ? 1 : 0,
          resposta: it.tipo === 'texto' ? String(it.resposta || '') : null,
          passos: it.tipo === 'servico' && it.passos != null ? (typeof it.passos === 'string' ? it.passos : JSON.stringify(it.passos)) : null,
          lista_id: it.tipo === 'inscricao' && Number.isInteger(it.lista) ? novasIds[it.lista] ?? null : null
        })
        if (it.tipo === 'menu') montar(it.itens, id)
      }
    }
    montar(p.itens, null)

    // conversas no meio de um roteiro apontam para itens que não existem mais: recomeçam do menu
    db.exec("UPDATE clientes SET estado = NULL WHERE estado LIKE '%\"passo\":\"menu\"%' OR estado LIKE '%\"passo\":\"roteiro\"%' OR estado LIKE '%\"passo\":\"signo\"%'")
    db.exec('COMMIT')
  } catch (e) {
    db.exec('ROLLBACK')
    throw e
  }
}

export function lerPerfil (texto) {
  let p
  try { p = JSON.parse(String(texto).replace(/^﻿/, '')) } catch { throw new Error('O arquivo não é um perfil (não consegui ler).') }
  const erros = conferirPerfil(p)
  if (erros.length) throw new Error(erros.join(' '))
  return p
}

// Os modelos que vêm com o programa (pasta perfis/).
export function modelos () {
  let arquivos = []
  try { arquivos = fs.readdirSync(PASTA_MODELOS).filter(f => f.endsWith('.json')).sort() } catch { return [] }
  return arquivos.map(f => {
    try {
      const p = JSON.parse(fs.readFileSync(path.join(PASTA_MODELOS, f), 'utf8'))
      return { id: f.replace(/\.json$/, ''), nome: p.nome, descricao: p.descricao || '', perfil: p }
    } catch { return null }
  }).filter(Boolean).sort((a, b) => (a.perfil.ordem ?? 99) - (b.perfil.ordem ?? 99))
}

export function modelo (id) {
  return modelos().find(m => m.id === id)?.perfil || null
}

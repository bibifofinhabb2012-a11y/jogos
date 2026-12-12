// Páginas do painel para agenda, lista de espera, fichas de clientes, resumo do dia e lembretes.
// Mesmo padrão das outras telas: HTML do servidor, sem JavaScript, para o TalkBack ler como está.
import { html, cru, campo, caixaMarcar } from './html.js'
import { quandoFalado, telefoneDoJid, dataHoraCurta, diaLocal, tsLocal, brl } from '../util.js'
import { SITUACOES } from '../db.js'

const DIA = 24 * 3600 * 1000

export function montarAgenda ({ app, banco, agenda, fichas, whatsapp, mostrar, voltar, agora = () => Date.now() }) {
  const nomeDe = (c) => c.nome_pedido || c.nome_whatsapp || telefoneDoJid(c.jid) || 'Sem nome'
  function opcoesClientes () {
    return banco.contatos().filter(c => !c.ignorado).map(c => {
      const nome = banco.pedidosDoCliente(c.jid)[0]?.nome || c.nome_whatsapp || 'Sem nome'
      return { jid: c.jid, rotulo: `${nome}, ${telefoneDoJid(c.jid) || c.jid}` }
    })
  }
  const seletor = (clientes, nome = 'jid') => html`
    <label for="${nome}">Cliente</label>
    <p class="ajuda" id="${nome}-ajuda">Só aparece quem já escreveu para o Atendente.</p>
    <select id="${nome}" name="${nome}" required aria-describedby="${nome}-ajuda">
      <option value="">Escolha</option>
      ${clientes.map(c => html`<option value="${c.jid}">${c.rotulo}</option>`)}
    </select>`
  const situacaoTexto = (a) => ({ marcado: 'sem confirmar', confirmado: 'confirmado', cancelado: 'cancelado' }[a.situacao] || a.situacao)

  // ---------- agenda ----------
  app.get('/agenda', (req, res) => {
    const de = tsLocal(...diaLocal(agora()).split('-').map(Number), 0, 0)
    const lista = banco.agendamentosEntre(de, de + 15 * DIA)
    const clientes = opcoesClientes()
    mostrar(req, res, 'Agenda', html`
      <p>Os horários dos próximos 15 dias. Antes de cada um, o Atendente manda um lembrete e o cliente responde 1 para confirmar ou 2 para cancelar. Ajuste o lembrete em <a href="/resumo">Resumo e lembretes</a>. Quem espera um horário vago está em <a href="/espera">Lista de espera</a>.</p>
      <h2>Marcar um horário</h2>
      ${clientes.length ? html`<form method="post" action="/agenda/marcar">
        ${seletor(clientes)}
        ${campo({ nome: 'dia', rotulo: 'Dia', tipo: 'date', obrigatorio: true })}
        ${campo({ nome: 'hora', rotulo: 'Hora', tipo: 'time', obrigatorio: true })}
        ${campo({ nome: 'servico', rotulo: 'Serviço (opcional)' })}
        ${campo({ nome: 'duracao', rotulo: 'Duração, em minutos', valor: '60', tipo: 'number', extra: 'min="5" max="480" inputmode="numeric"' })}
        <button type="submit">Marcar horário</button>
      </form>` : html`<p>Ninguém escreveu para o Atendente ainda, então não há quem marcar.</p>`}
      <h2>Próximos horários</h2>
      ${lista.length ? '' : html`<p>Nenhum horário marcado.</p>`}
      <ul class="lista">
        ${lista.map(a => html`<li><strong>${quandoFalado(a.inicio)}</strong>, ${a.nome}${a.servico ? html`, ${a.servico}` : ''}. ${situacaoTexto(a)[0].toUpperCase() + situacaoTexto(a).slice(1)}.
          <form method="post" action="/agenda/${a.id}/cancelar"><button class="secundario">Cancelar o horário de ${a.nome}</button></form></li>`)}
      </ul>`, '/agenda')
  })
  app.post('/agenda/marcar', (req, res) => {
    const { jid, dia, hora, servico, duracao } = req.body
    if (!/^\d{4}-\d{2}-\d{2}$/.test(dia || '') || !/^\d{1,2}:\d{2}$/.test(hora || '')) return voltar(res, '/agenda', 'Escolha o dia e a hora.', 'erro')
    const [a, m, d] = dia.split('-').map(Number)
    const [hh, mm] = hora.split(':').map(Number)
    const o = agenda.marcar({ jid, inicio: tsLocal(a, m, d, hh, mm), servico: String(servico || '').trim().slice(0, 100) || null, duracao: Number(duracao) || 60 })
    voltar(res, '/agenda', o.texto, o.ok ? 'ok' : 'erro')
  })
  app.post('/agenda/:id/cancelar', async (req, res) => {
    const o = await agenda.cancelar(Number(req.params.id), 'voce')
    voltar(res, o.vaga ? '/espera' : '/agenda', o.texto, o.ok ? 'ok' : 'erro')
  })

  // ---------- lista de espera e vagas ----------
  app.get('/espera', (req, res) => {
    const espera = banco.esperas()
    const vagas = agenda.vagas().vagas
    const clientes = opcoesClientes()
    mostrar(req, res, 'Lista de espera', html`
      <p>Quando um horário é cancelado, quem espera aparece em "Horários vagos". O Atendente só manda a oferta depois que você aprovar aqui.</p>
      <h2>Horários vagos com gente esperando</h2>
      ${vagas.length ? '' : html`<p>Nenhum horário vago com gente esperando.</p>`}
      <ul class="lista">
        ${vagas.map(v => html`<li><strong>${quandoFalado(v.inicio)}</strong>. Esperando: ${v.candidatos.map(c => c.nome).join(', ')}.
          <form method="post" action="/espera/oferecer">
            <input type="hidden" name="vaga" value="${v.id}">
            ${v.candidatos.map(c => html`<button name="espera" value="${c.id}" class="secundario">Oferecer a ${c.nome} (envia a mensagem agora)</button>`)}
          </form></li>`)}
      </ul>
      <h2>Quem está esperando</h2>
      ${espera.length ? '' : html`<p>Ninguém na lista de espera.</p>`}
      <ul class="lista">
        ${espera.map(e => html`<li><strong>${e.nome}</strong>, ${e.dia ? `só no dia ${e.dia.split('-').reverse().join('/')}` : 'qualquer dia'}${e.servico ? html`, ${e.servico}` : ''}.${e.situacao === 'oferecido' ? ' Oferta enviada, esperando a resposta.' : ''}
          <form method="post" action="/espera/${e.id}/sair"><button class="secundario">Tirar ${e.nome} da lista</button></form></li>`)}
      </ul>
      <h2>Colocar alguém na lista</h2>
      ${clientes.length ? html`<form method="post" action="/espera/novo">
        ${seletor(clientes)}
        ${campo({ nome: 'dia', rotulo: 'Só neste dia (opcional)', tipo: 'date', ajuda: 'Em branco, serve qualquer dia.' })}
        ${campo({ nome: 'servico', rotulo: 'Serviço (opcional)' })}
        <button type="submit">Colocar na lista de espera</button>
      </form>` : html`<p>Ninguém escreveu para o Atendente ainda.</p>`}`, '/espera')
  })
  app.post('/espera/novo', (req, res) => {
    const o = agenda.entrarNaEspera({ jid: req.body.jid, dia: req.body.dia || null, servico: String(req.body.servico || '').trim().slice(0, 100) || null })
    voltar(res, '/espera', o.texto, o.ok ? 'ok' : 'erro')
  })
  app.post('/espera/:id/sair', (req, res) => {
    const o = agenda.sairDaEspera(Number(req.params.id))
    voltar(res, '/espera', o.texto, o.ok ? 'ok' : 'erro')
  })
  app.post('/espera/oferecer', async (req, res) => {
    if (whatsapp.estado.situacao !== 'conectado') return voltar(res, '/espera', 'O WhatsApp do Atendente não está conectado.', 'erro')
    try {
      const o = await agenda.oferecer(Number(req.body.vaga), req.body.espera)
      voltar(res, '/espera', o.texto, o.ok ? 'ok' : 'erro')
    } catch (e) {
      voltar(res, '/espera', 'Não consegui mandar a oferta: ' + (e.message || e), 'erro')
    }
  })

  // ---------- fichas ----------
  app.get('/fichas', (req, res) => {
    const busca = String(req.query.nome || '').trim()
    const achados = busca ? banco.clientePorNome(busca) : []
    const dias = Number(banco.ajuste('sumiu_dias')) || 30
    const s = fichas.sumidos()
    mostrar(req, res, 'Fichas de clientes', html`
      <form method="get" action="/fichas" role="search">
        ${campo({ nome: 'nome', rotulo: 'Buscar cliente pelo nome', valor: busca })}
        <button type="submit">Buscar</button>
      </form>
      ${busca ? html`<h2>Resultado da busca</h2>
        ${achados.length ? '' : html`<p>Não achei ninguém com "${busca}".</p>`}
        <ul class="lista">${achados.map(c => html`<li><a href="/fichas/ver?jid=${encodeURIComponent(c.jid)}">${nomeDe(c)}</a></li>`)}</ul>` : ''}
      <h2>Quem sumiu</h2>
      <p class="ajuda">Quem já pediu e não escreve há mais de ${dias} dias. É só uma lista para você decidir: o Atendente não manda nada para essas pessoas. Mude o prazo em <a href="/resumo">Resumo e lembretes</a>.</p>
      ${s.pessoas.length ? '' : html`<p>Ninguém sumiu.</p>`}
      <ul class="lista">${s.pessoas.map(p => html`<li><a href="/fichas/ver?jid=${encodeURIComponent(p.jid)}">${p.nome}</a>, há ${p.dias} dias${p.ultimo_servico ? html`, fez ${p.ultimo_servico}` : ''}.</li>`)}</ul>`, '/fichas')
  })
  app.get('/fichas/ver', (req, res) => {
    const jid = String(req.query.jid || '')
    const f = fichas.ficha(jid)
    if (!f) return voltar(res, '/fichas', 'Cliente não encontrado.', 'erro')
    const pedidos = banco.pedidosDoCliente(jid)
    const tel = telefoneDoJid(jid)
    mostrar(req, res, `Ficha de ${f.nome}`, html`
      <p>${f.texto}</p>
      ${tel ? html`<p>WhatsApp: <a href="https://wa.me/${tel}">${tel}</a></p>` : ''}
      <h2>Anotações</h2>
      ${f.anotacoes.length ? '' : html`<p>Nenhuma anotação.</p>`}
      <ul class="lista">
        ${f.anotacoes.map(n => html`<li>${n.texto} <span class="ajuda">(${dataHoraCurta(n.em)})</span>
          <form method="post" action="/fichas/anotacao/${n.id}/excluir"><input type="hidden" name="jid" value="${jid}"><button class="secundario">Apagar esta anotação</button></form></li>`)}
      </ul>
      <form method="post" action="/fichas/anotar">
        <input type="hidden" name="jid" value="${jid}">
        <label for="texto">Nova anotação</label>
        <p class="ajuda" id="texto-ajuda">Só você vê. Nada daqui vai para o cliente.</p>
        <textarea id="texto" name="texto" required maxlength="500" aria-describedby="texto-ajuda" style="min-height:6em"></textarea>
        <button type="submit">Salvar anotação</button>
      </form>
      <h2>Pedidos</h2>
      ${pedidos.length ? '' : html`<p>Nenhum pedido.</p>`}
      <ul class="lista">
        ${pedidos.map(p => html`<li><a href="/pedidos/${p.id}">Pedido ${p.id}</a>, ${p.servico}${p.preco ? html`, ${brl(p.preco)}` : ''}. ${SITUACOES[p.situacao]}. ${dataHoraCurta(p.criado_em)}.</li>`)}
      </ul>
      <p><a href="/fichas">Voltar às fichas</a></p>`, '/fichas')
  })
  app.post('/fichas/anotar', (req, res) => {
    const jid = String(req.body.jid || '')
    const o = fichas.anotar(jid, req.body.texto)
    voltar(res, `/fichas/ver?jid=${encodeURIComponent(jid)}`, o.texto, o.ok ? 'ok' : 'erro')
  })
  app.post('/fichas/anotacao/:id/excluir', (req, res) => {
    const jid = String(req.body.jid || '')
    const n = banco.anotacoes(jid).find(x => x.id === Number(req.params.id))
    if (n) banco.excluirAnotacao(n.id)
    voltar(res, `/fichas/ver?jid=${encodeURIComponent(jid)}`, n ? 'Anotação apagada.' : 'Anotação não encontrada.', n ? 'ok' : 'erro')
  })

  // ---------- resumo do dia e lembretes ----------
  app.get('/resumo', (req, res) => {
    const r = fichas.resumoDoDia()
    mostrar(req, res, 'Resumo e lembretes', html`
      <h2>Resumo de hoje</h2>
      <p>${r.texto}</p>
      <form method="post" action="/resumo">
        <h2>Avisos e lembretes</h2>
        ${campo({ nome: 'resumo_horario', rotulo: 'Horário do resumo do dia', valor: banco.ajuste('resumo_horario'), tipo: 'time', ajuda: 'Todo dia, depois deste horário, o Atendente avisa o resumo no celular. Em branco, desligado.' })}
        ${campo({ nome: 'lembrete_horas', rotulo: 'Lembrete de horário: quantas horas antes', valor: banco.ajuste('lembrete_horas'), tipo: 'number', ajuda: 'O cliente recebe o lembrete e responde 1 ou 2. Zero desliga os lembretes.', extra: 'min="0" max="168" inputmode="numeric"', obrigatorio: true })}
        ${campo({ nome: 'sumiu_dias', rotulo: 'Dias sem escrever para entrar em "Quem sumiu"', valor: banco.ajuste('sumiu_dias'), tipo: 'number', extra: 'min="1" max="3650" inputmode="numeric"', obrigatorio: true })}
        ${caixaMarcar({ nome: 'ia_ler_comprovante', rotulo: 'Ler comprovante de Pix com IA', marcado: banco.ajuste('ia_ler_comprovante') === '1', ajuda: 'A imagem do comprovante é enviada ao Google (Gemini) para conferir valor e data. Precisa da chave do Gemini, em IA. A IA só informa: quem confirma o pagamento é você.' })}
        <button type="submit">Salvar</button>
      </form>`, '/resumo')
  })
  app.post('/resumo', (req, res) => {
    const h = String(req.body.resumo_horario || '').trim()
    if (h && !/^([01]?\d|2[0-3]):[0-5]\d$/.test(h)) return voltar(res, '/resumo', 'Horário do resumo inválido.', 'erro')
    const l = String(req.body.lembrete_horas ?? '').trim()
    if (!/^\d+$/.test(l) || Number(l) > 168) return voltar(res, '/resumo', 'Lembrete: escreva as horas, de 0 a 168.', 'erro')
    const s = String(req.body.sumiu_dias ?? '').trim()
    if (!/^\d+$/.test(s) || Number(s) < 1) return voltar(res, '/resumo', 'Dias para sumir: escreva um número de 1 em diante.', 'erro')
    const ler = req.body.ia_ler_comprovante === 'on'
    if (ler && !banco.ajuste('ia_chave_gemini')) return voltar(res, '/resumo', 'Para ler comprovantes falta a chave do Gemini. Ponha em IA primeiro.', 'erro')
    if (h !== banco.ajuste('resumo_horario')) banco.salvarAjuste('resumo_ultimo_dia', '')
    banco.salvarAjuste('resumo_horario', h)
    banco.salvarAjuste('lembrete_horas', Number(l))
    banco.salvarAjuste('sumiu_dias', Number(s))
    banco.salvarAjuste('ia_ler_comprovante', ler ? '1' : '0')
    voltar(res, '/resumo', 'Salvo.')
  })
}

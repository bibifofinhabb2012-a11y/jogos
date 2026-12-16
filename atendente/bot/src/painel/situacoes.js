// Página do painel para as situações (em chamada, reunião, fora, dormindo, automático): escolher a situação,
// editar o que a assistente responde, ver e marcar os recados, horários e ajustes.
// Mesmo padrão das outras telas: HTML do servidor, sem JavaScript, para o TalkBack ler como está.
import { html, cru, campo, caixaMarcar } from './html.js'

const DIAS = [['0', 'Domingo'], ['1', 'Segunda'], ['2', 'Terça'], ['3', 'Quarta'], ['4', 'Quinta'], ['5', 'Sexta'], ['6', 'Sábado']]
const ACAO = { responder: 'responde e guarda recado', perfil: 'atende pelo perfil', passar: 'não faz nada (como sempre)' }

export function montarSituacoes ({ app, banco, situacoes, mostrar, voltar }) {
  const volta = (res, j) => voltar(res, '/situacoes', j.texto, j.ok ? 'ok' : 'erro')

  app.get('/situacoes', (req, res) => {
    const e = situacoes.estado()
    const resumo = situacoes.resumo()
    const recentes = banco.recadosRecentes(15)
    const contatosPassam = banco.contatos().filter(c => c.ignorado)
    mostrar(req, res, 'Situações', html`
      <p id="estado" role="status">${e.texto}</p>
      <p class="ajuda">Uma situação diz o que o Atendente faz quando alguém escreve ou liga e você não pode ou não quer atender. Quem escreve recebe a resposta uma vez só, o recado fica guardado e você ouve o resumo quando voltar. A Ágata, no Lançador, também liga e desliga as situações por voz e grava o áudio de cada uma.</p>

      <h2>Mudar agora</h2>
      <form method="post" action="/situacoes/usar" class="cartao">
        <label for="sit">Situação</label>
        <select id="sit" name="id">${e.situacoes.map(s => html`<option value="${s.id}"${cru(s.id === e.situacao ? ' selected' : '')}>${s.nome}</option>`)}</select>
        <label for="horas">Por quanto tempo</label>
        <select id="horas" name="horas">
          <option value="0">Até eu voltar ao normal</option>
          <option value="1">1 hora</option><option value="2">2 horas</option><option value="4">4 horas</option><option value="8">8 horas</option>
        </select>
        <button type="submit">Usar esta situação</button>
      </form>

      <h2>Recados</h2>
      <p>${resumo.texto}</p>
      ${resumo.total ? html`<form method="post" action="/situacoes/lidos"><button type="submit">Marcar todos como lidos</button></form>` : ''}
      ${recentes.length ? html`<h3>Últimos recados</h3><ul class="lista">${recentes.map(r => html`<li>${r.urgente ? 'Urgente. ' : ''}${r.nome || 'Alguém'}: ${r.texto}${r.lido_em ? '' : ' (novo)'}</li>`)}</ul>` : ''}

      <h2>O que cada situação responde</h2>
      ${e.situacoes.map(s => html`<form method="post" action="/situacoes/salvar" class="cartao">
        <h3>${s.nome}</h3>
        <p class="ajuda">${ACAO[s.acao]}${s.acao === 'responder' ? (s.tem_audio ? '. O áudio está gravado.' : '. O áudio ainda não foi gravado; até lá sai em texto.') : ''}</p>
        <input type="hidden" name="id" value="${s.id}">
        ${s.id === 'normal' || s.acao !== 'responder' ? '' : html`
          <label for="texto-${s.id}">O que a assistente responde</label>
          <p class="ajuda" id="ajuda-${s.id}">Pode usar {apresentacao} (a apresentação com o nome da assistente e o seu), {assistente}, {dono} e {de_dono}. Se mudar o texto, o áudio precisa ser gravado de novo.</p>
          <textarea id="texto-${s.id}" name="texto" aria-describedby="ajuda-${s.id}" style="min-height:6em">${(situacoes.definicao(s.id).texto)}</textarea>
          <label for="volta-${s.id}">Quando perguntarem a hora da volta (opcional)</label>
          <textarea id="volta-${s.id}" name="volta" style="min-height:3em">${situacoes.definicao(s.id).volta}</textarea>
          <button type="submit">Salvar ${s.nome}</button>`}
      </form>
      ${s.padrao && s.id !== 'normal' && s.acao === 'responder' ? html`<form method="post" action="/situacoes/remover"><input type="hidden" name="id" value="${s.id}"><button type="submit" class="secundario">Voltar ${s.nome} ao texto de fábrica</button></form>` : ''}
      ${s.padrao ? '' : html`<form method="post" action="/situacoes/remover"><input type="hidden" name="id" value="${s.id}"><button type="submit" class="secundario">Apagar ${s.nome}</button></form>`}`)}

      <h2>Nova situação</h2>
      <form method="post" action="/situacoes/salvar" class="cartao">
        ${campo({ nome: 'nome', rotulo: 'Nome', obrigatorio: true })}
        <label for="texto-nova">O que a assistente responde</label>
        <textarea id="texto-nova" name="texto" required style="min-height:6em"></textarea>
        <button type="submit">Criar situação</button>
      </form>

      <h2>Horários</h2>
      <p class="ajuda">Quando o horário chega, a situação liga sozinha. Vale a que você escolher à mão, e depois a de chamada.</p>
      ${e.horarios.length ? '' : html`<p>Nenhum horário.</p>`}
      <ul class="lista">${e.horarios.map((h, i) => html`<li>${e.situacoes.find(s => s.id === h.situacao)?.nome}, das ${h.de} às ${h.ate}, ${h.dias === '0123456' ? 'todos os dias' : h.dias.split('').map(d => DIAS[d][1]).join(', ')}.
        <form method="post" action="/situacoes/horario/tirar" style="display:inline"><input type="hidden" name="n" value="${i}"><button type="submit" class="secundario">Tirar este horário</button></form></li>`)}</ul>
      <form method="post" action="/situacoes/horario" class="cartao">
        <label for="h-sit">Situação</label>
        <select id="h-sit" name="situacao">${e.situacoes.filter(s => s.acao !== 'passar').map(s => html`<option value="${s.id}">${s.nome}</option>`)}</select>
        ${campo({ nome: 'de', rotulo: 'Das', tipo: 'time', valor: '23:00', obrigatorio: true })}
        ${campo({ nome: 'ate', rotulo: 'Até as', tipo: 'time', valor: '07:00', obrigatorio: true })}
        <fieldset><legend>Dias</legend>${DIAS.map(([n, nome]) => caixaMarcar({ nome: 'dia' + n, rotulo: nome, marcado: true }))}</fieldset>
        <button type="submit">Adicionar horário</button>
      </form>

      <h2>Quem sempre passa</h2>
      <p class="ajuda">Contatos pessoais (família, por exemplo) nunca recebem resposta do Atendente. Numa situação que responde, você só recebe um aviso quando eles escrevem. Só entra quem já escreveu para o Atendente.</p>
      ${contatosPassam.length ? html`<ul class="lista">${contatosPassam.map(c => html`<li>${c.nome_whatsapp || c.jid}</li>`)}</ul>` : html`<p>Ninguém marcado ainda.</p>`}
      <form method="post" action="/situacoes/passa" class="cartao">
        ${campo({ nome: 'nome', rotulo: 'Nome da pessoa', obrigatorio: true })}
        <button type="submit" name="passa" value="1">Marcar como contato pessoal</button>
        <button type="submit" name="passa" value="0" class="secundario">Voltar a responder essa pessoa</button>
      </form>

      <h2>Ajustes</h2>
      <form method="post" action="/situacoes/ajustes" class="cartao">
        ${campo({ nome: 'dono', rotulo: 'Seu nome, para a assistente dizer', valor: e.config.dono, ajuda: 'Vazio = ela não diz o seu nome. Isso entra na apresentação.' })}
        ${campo({ nome: 'assistente', rotulo: 'Nome da assistente', valor: e.config.assistente, ajuda: 'O Lançador preenche com o nome da Ágata.' })}
        ${campo({ nome: 'intervalo_horas', rotulo: 'Horas até responder a mesma pessoa de novo', valor: String(e.config.intervalo_horas), tipo: 'number', extra: 'min="0" max="72" inputmode="numeric"', ajuda: 'Enquanto isso, a pessoa só deixa recado, sem receber a mesma resposta de novo.' })}
        ${campo({ nome: 'urgentes', rotulo: 'Palavras de urgência, separadas por vírgula', valor: e.config.urgentes, ajuda: 'Se a mensagem tiver uma delas, ou se a pessoa insistir três vezes ou ligar duas, você recebe um aviso na hora.' })}
        <label for="formato">Como responder</label>
        <select id="formato" name="formato">
          <option value="audio_ou_texto"${cru(e.config.formato === 'audio_ou_texto' ? ' selected' : '')}>Áudio, e texto se não houver áudio</option>
          <option value="texto"${cru(e.config.formato === 'texto' ? ' selected' : '')}>Só texto</option>
          <option value="audio_e_texto"${cru(e.config.formato === 'audio_e_texto' ? ' selected' : '')}>Áudio e texto</option>
        </select>
        <label for="nao_perturbe">Quando o Não perturbe do celular ligar</label>
        <select id="nao_perturbe" name="nao_perturbe">
          <option value="">Não fazer nada</option>
          ${e.situacoes.filter(s => s.acao === 'responder').map(s => html`<option value="${s.id}"${cru(e.config.nao_perturbe === s.id ? ' selected' : '')}>Entrar em ${s.nome}</option>`)}
        </select>
        ${caixaMarcar({ nome: 'chamada_perdida', rotulo: 'Responder quem ligou e eu não atendi, numa situação que responde', marcado: e.config.chamada_perdida })}
        ${campo({ nome: 'texto_chamada_normal', rotulo: 'Resposta para chamada perdida quando estou na situação Normal (opcional)', valor: e.config.texto_chamada_normal, ajuda: 'Vazio = não responde. Exemplo: "Vi que você ligou. Já te retorno."' })}
        ${caixaMarcar({ nome: 'transcrever', rotulo: 'Transcrever áudios deixados como recado com IA', marcado: e.config.transcrever, ajuda: 'Desligado por padrão: o áudio da pessoa sai do celular e vai ao Google (Gemini) ou ao Groq, conforme a IA em IA. Ligue só se aceitar isso.' })}
        <button type="submit">Salvar ajustes</button>
      </form>`, '/situacoes')
  })

  app.post('/situacoes/usar', (req, res) => volta(res, situacoes.definir(String(req.body.id || ''), { horas: Number(req.body.horas) || 0 })))
  app.post('/situacoes/lidos', (req, res) => { situacoes.resumo({ marcar: true }); voltar(res, '/situacoes', 'Recados marcados como lidos.') })
  app.post('/situacoes/salvar', (req, res) => volta(res, situacoes.salvarDefinicao(req.body.id ? String(req.body.id) : '', { nome: req.body.nome, texto: req.body.texto, volta: req.body.volta })))
  app.post('/situacoes/remover', (req, res) => volta(res, situacoes.remover(String(req.body.id || ''))))
  app.post('/situacoes/passa', (req, res) => volta(res, situacoes.passa(String(req.body.nome || '').trim(), req.body.passa !== '0')))
  app.post('/situacoes/horario', (req, res) => {
    const dias = DIAS.map(([n]) => n).filter(n => req.body['dia' + n] === 'on').join('')
    const atuais = situacoes.estado().horarios
    volta(res, situacoes.definirHorarios([...atuais, { situacao: String(req.body.situacao || ''), de: String(req.body.de || ''), ate: String(req.body.ate || ''), dias }]))
  })
  app.post('/situacoes/horario/tirar', (req, res) => {
    const n = Number(req.body.n)
    volta(res, situacoes.definirHorarios(situacoes.estado().horarios.filter((_, i) => i !== n)))
  })
  app.post('/situacoes/ajustes', (req, res) => {
    const b = req.body
    volta(res, situacoes.configurar({
      dono: b.dono ?? '', assistente: b.assistente ?? '', intervalo_horas: b.intervalo_horas, urgentes: b.urgentes ?? '', formato: b.formato,
      nao_perturbe: b.nao_perturbe ?? '', chamada_perdida: b.chamada_perdida === 'on', texto_chamada_normal: b.texto_chamada_normal ?? '', transcrever: b.transcrever === 'on'
    }))
  })
}

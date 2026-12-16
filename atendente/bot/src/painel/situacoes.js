// Página do painel para as situações (em chamada, reunião, fora, dormindo, automático): escolher a situação,
// editar o que a assistente responde, ver e marcar os recados, horários e ajustes.
// Mesmo padrão das outras telas: HTML do servidor, sem JavaScript, para o TalkBack ler como está.
import fs from 'node:fs'
import express from 'express'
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
      <p class="ajuda">Uma situação diz o que o Atendente faz quando alguém escreve ou liga e você não pode ou não quer atender. Quem escreve recebe a resposta uma vez só, o recado fica guardado e você ouve o resumo quando voltar. Tudo aqui funciona sem o Lançador. Se você usa a Ágata, ela também liga e desliga as situações por voz e pode gravar o áudio de cada uma.</p>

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
      ${s.acao !== 'responder' ? '' : html`<div class="cartao" data-audio="${s.id}">
        <h4>Áudio de ${s.nome}</h4>
        <p class="ajuda">O áudio precisa dizer o mesmo que o texto acima. Pode ser qualquer voz: de outra pessoa, de outro app de voz ou a sua. Se mudar o texto, suba o áudio de novo; até lá a resposta sai em texto.</p>
        ${s.tem_audio ? html`<p>Tem áudio guardado. <audio controls preload="none" src="/situacoes/audio/${s.id}" aria-label="Ouvir o áudio de ${s.nome}"></audio></p>
          <form method="post" action="/situacoes/audio/apagar"><input type="hidden" name="id" value="${s.id}"><button type="submit" class="secundario">Apagar o áudio de ${s.nome}</button></form>` : html`<p>Sem áudio. Sai em texto.</p>`}
        <label for="arq-${s.id}">Subir um arquivo de áudio (qualquer formato que o celular toque, até 30 segundos)</label>
        <input type="file" id="arq-${s.id}" accept="audio/*" data-subir="${s.id}">
        <button type="button" data-gravar="${s.id}">Gravar agora</button>
        <p role="status" data-estado="${s.id}"></p>
        ${e.config.tts ? html`<form method="post" action="/situacoes/audio/voz"><input type="hidden" name="id" value="${s.id}"><button type="submit" class="secundario">Gerar com a voz do Gemini</button></form>` : ''}
      </div>`}
      ${s.padrao && s.id !== 'normal' && s.acao === 'responder' ? html`<form method="post" action="/situacoes/remover"><input type="hidden" name="id" value="${s.id}"><button type="submit" class="secundario">Voltar ${s.nome} ao texto de fábrica</button></form>` : ''}
      ${s.padrao ? '' : html`<form method="post" action="/situacoes/remover"><input type="hidden" name="id" value="${s.id}"><button type="submit" class="secundario">Apagar ${s.nome}</button></form>`}`)}

      <h2>Nova situação</h2>
      <form method="post" action="/situacoes/salvar" class="cartao">
        ${campo({ nome: 'nome', rotulo: 'Nome', obrigatorio: true })}
        <label for="texto-nova">O que a assistente responde</label>
        <textarea id="texto-nova" name="texto" required style="min-height:6em"></textarea>
        <button type="submit">Criar situação</button>
      </form>

      <script>
      (function () {
        var MAX = 30, TAXA = 24000
        function dizer (id, t) { var e = document.querySelector('[data-estado="' + id + '"]'); if (e) e.textContent = t }
        function wav (amostras) {
          var n = amostras.length, b = new ArrayBuffer(44 + n * 2), v = new DataView(b)
          function t (o, x) { for (var i = 0; i < x.length; i++) v.setUint8(o + i, x.charCodeAt(i)) }
          t(0, 'RIFF'); v.setUint32(4, 36 + n * 2, true); t(8, 'WAVEfmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true)
          v.setUint32(24, TAXA, true); v.setUint32(28, TAXA * 2, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true); t(36, 'data'); v.setUint32(40, n * 2, true)
          for (var i = 0; i < n; i++) { var x = Math.max(-1, Math.min(1, amostras[i])); v.setInt16(44 + i * 2, x < 0 ? x * 0x8000 : x * 0x7fff, true) }
          return b
        }
        function converter (dados) {
          var Ctx = window.AudioContext || window.webkitAudioContext
          return new Promise(function (ok, erro) {
            var c = new Ctx()
            c.decodeAudioData(dados, function (buf) {
              try { c.close() } catch (e) {}
              if (buf.duration > MAX + 0.5) return erro(new Error('O áudio tem ' + Math.round(buf.duration) + ' segundos. O máximo é ' + MAX + '.'))
              var off = new (window.OfflineAudioContext || window.webkitOfflineAudioContext)(1, Math.max(1, Math.ceil(buf.duration * TAXA)), TAXA)
              var f = off.createBufferSource(); f.buffer = buf; f.connect(off.destination); f.start()
              off.startRendering().then(function (r) { ok(wav(r.getChannelData(0))) }, erro)
            }, function () { erro(new Error('O navegador não entendeu esse arquivo de áudio.')) })
          })
        }
        function mandar (id, dados) {
          dizer(id, 'Convertendo e guardando...')
          converter(dados).then(function (w) {
            return fetch('/situacoes/audio/subir', { method: 'POST', headers: { 'Content-Type': 'audio/wav', 'X-Situacao': id }, body: w, credentials: 'same-origin' })
          }).then(function (r) { return r.json() }).then(function (j) {
            dizer(id, j.texto + (j.ok ? ' Atualizando a tela.' : ''))
            if (j.ok) setTimeout(function () { location.reload() }, 1800)
          }).catch(function (e) { dizer(id, 'Não deu: ' + (e && e.message ? e.message : e)) })
        }
        Array.prototype.forEach.call(document.querySelectorAll('[data-subir]'), function (inp) {
          inp.addEventListener('change', function () {
            var f = inp.files && inp.files[0]; if (!f) return
            var r = new FileReader()
            r.onload = function () { mandar(inp.getAttribute('data-subir'), r.result) }
            r.onerror = function () { dizer(inp.getAttribute('data-subir'), 'Não consegui ler o arquivo.') }
            r.readAsArrayBuffer(f)
          })
        })
        Array.prototype.forEach.call(document.querySelectorAll('[data-gravar]'), function (bt) {
          var id = bt.getAttribute('data-gravar'), rec = null, pedacos = []
          bt.addEventListener('click', function () {
            if (rec) { rec.stop(); return }
            if (!navigator.mediaDevices || !window.MediaRecorder) return dizer(id, 'Este navegador ou este endereço não deixa gravar aqui. Grave em outro app e suba o arquivo.')
            navigator.mediaDevices.getUserMedia({ audio: true }).then(function (fluxo) {
              pedacos = []; rec = new MediaRecorder(fluxo)
              rec.ondataavailable = function (e) { if (e.data && e.data.size) pedacos.push(e.data) }
              rec.onstop = function () {
                fluxo.getTracks().forEach(function (t) { t.stop() }); rec = null; bt.textContent = 'Gravar agora'
                new Blob(pedacos).arrayBuffer().then(function (d) { mandar(id, d) })
              }
              rec.start(); bt.textContent = 'Parar e guardar'; dizer(id, 'Gravando. Toque de novo para parar. Máximo ' + MAX + ' segundos.')
              setTimeout(function () { if (rec) rec.stop() }, MAX * 1000)
            }).catch(function () { dizer(id, 'Sem permissão para o microfone, ou o navegador não deixa neste endereço. Grave em outro app e suba o arquivo.') })
          })
        })
      })()
      </script>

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
        ${caixaMarcar({ nome: 'tts', rotulo: 'Permitir gerar o áudio com a voz do Gemini', marcado: e.config.tts, ajuda: 'Desligado por padrão: o texto da situação vai ao Google para virar voz. Precisa da chave do Gemini em IA. Subir ou gravar um áudio não manda nada para fora.' })}
        ${campo({ nome: 'voz', rotulo: 'Voz do Gemini', valor: e.config.voz, ajuda: 'Nome da voz. Feminina: Kore, Zephyr, Aoede ou Leda. Masculina: Puck ou Charon.' })}
        <button type="submit">Salvar ajustes</button>
      </form>`, '/situacoes')
  })

  // áudio de qualquer origem: o navegador converte para WAV e manda cru (cabeçalho próprio: outro site não consegue enviar)
  app.post('/situacoes/audio/subir', express.raw({ type: () => true, limit: '3mb' }), (req, res) => {
    const id = String(req.get('x-situacao') || '')
    if (!situacoes.estado().situacoes.some(x => x.id === id)) return res.status(400).json({ ok: false, texto: 'Não achei essa situação.' })
    try {
      const j = situacoes.guardarAudio(id, req.body, id ? situacoes.textoFinal(id) : '')
      res.status(j.ok ? 200 : 400).json(j)
    } catch (e) { res.status(500).json({ ok: false, texto: 'Não consegui guardar o áudio: ' + (e.message || e) }) }
  })
  app.get('/situacoes/audio/:id', (req, res) => {
    const caminho = situacoes.caminhoAudio(String(req.params.id))
    if (!caminho || !fs.existsSync(caminho)) return res.status(404).type('text').send('Sem áudio.')
    res.type('audio/ogg').send(fs.readFileSync(caminho))
  })
  app.post('/situacoes/audio/apagar', (req, res) => volta(res, situacoes.apagarAudio(String(req.body.id || ''))))
  app.post('/situacoes/audio/voz', async (req, res) => volta(res, await situacoes.gerarVoz(String(req.body.id || ''))))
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
      nao_perturbe: b.nao_perturbe ?? '', chamada_perdida: b.chamada_perdida === 'on', texto_chamada_normal: b.texto_chamada_normal ?? '', transcrever: b.transcrever === 'on', tts: b.tts === 'on', voz: b.voz || 'Kore'
    }))
  })
}

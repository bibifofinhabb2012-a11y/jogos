// Pedaços de HTML do painel. Tudo gerado no servidor, sem JavaScript de tela,
// para o TalkBack ler a página como ela é.

export function esc (s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]))
}

// html`...` escapa as interpolações; use cru() para HTML já montado.
class Cru { constructor (s) { this.s = s } toString () { return this.s } }
export const cru = (s) => new Cru(s)
export function html (partes, ...vals) {
  let out = partes[0]
  vals.forEach((v, i) => {
    const s = Array.isArray(v) ? v.map(x => (x instanceof Cru ? x.s : esc(x))).join('') : (v instanceof Cru ? v.s : esc(v))
    out += s + partes[i + 1]
  })
  return cru(out)
}

const CSS = `
:root { color-scheme: light dark;
  --fundo:#eef3f8; --fundo2:#e4ecf7; --cartao:#ffffff; --texto:#13202e; --suave:#4b5868; --borda:#c9d3df; --borda-forte:#6b7787;
  --destaque:#0a7a5c; --destaque-texto:#ffffff; --destaque-suave:#dff3ec; --topo:#0b3d4f; --topo-texto:#ffffff;
  --ok-fundo:#e3f5ea; --ok:#127a3a; --erro-fundo:#fdeceb; --erro:#b3261e; --atencao:#8a5a00; --campo:#ffffff;
  --sombra: 0 1px 2px rgba(16,32,48,.06), 0 4px 14px rgba(16,32,48,.08); --raio:14px; }
@media (prefers-color-scheme: dark) { :root {
  --fundo:#0e1420; --fundo2:#141d2e; --cartao:#182235; --texto:#eef2f7; --suave:#b7c2d0; --borda:#2c3a50; --borda-forte:#8d9bb0;
  --destaque:#4fd1a5; --destaque-texto:#06261b; --destaque-suave:#123a2e; --topo:#0a1626; --topo-texto:#eef2f7;
  --ok-fundo:#123222; --ok:#7ee2a0; --erro-fundo:#3d1a18; --erro:#ffb4ab; --atencao:#ffcf70; --campo:#111a29;
  --sombra: 0 1px 2px rgba(0,0,0,.3), 0 6px 18px rgba(0,0,0,.35); } }
* { box-sizing: border-box; }
body { margin:0; color:var(--texto); font: 18px/1.55 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
  background: linear-gradient(180deg, var(--fundo2), var(--fundo) 320px) fixed; min-height:100vh; }
.pular { position:absolute; left:-9999px; } .pular:focus { left:16px; top:8px; background:var(--cartao); padding:8px; z-index:3; }
header { position:sticky; top:0; z-index:2; background:var(--topo); color:var(--topo-texto); box-shadow:var(--sombra); }
.marca { display:flex; align-items:center; gap:10px; padding:10px 16px 4px; font-weight:700; font-size:1.05rem; }
.marca .logo { width:30px; height:30px; border-radius:9px; display:grid; place-items:center; background:var(--destaque); color:var(--destaque-texto); font-size:1rem; }
nav ul { list-style:none; margin:0; padding:6px 12px 10px; display:flex; gap:8px; overflow-x:auto; scrollbar-width:thin; }
nav li { flex:none; }
header nav a { display:inline-flex; align-items:center; gap:6px; min-height:44px; padding:8px 14px; border-radius:999px;
  color:var(--topo-texto); text-decoration:none; background:rgba(255,255,255,.08); border:1px solid rgba(255,255,255,.14); }
header nav a:hover { background:rgba(255,255,255,.16); }
header nav a[aria-current="page"] { background:var(--destaque); color:var(--destaque-texto); border-color:transparent; font-weight:700; }
header nav button.secundario { color:var(--topo-texto); border-color:rgba(255,255,255,.5); min-height:44px; border-radius:999px; }
.ic { font-size:1.05em; line-height:1; }
nav form { display:inline; }
main { max-width:820px; margin:0 auto; padding:20px 16px 48px; animation: entra .25s ease-out; }
a { color:var(--destaque); text-underline-offset:3px; }
@media (prefers-color-scheme: light) { a { color:#08664d; } }
h1 { font-size:1.7rem; margin:8px 0 18px; letter-spacing:-.01em; } h2 { font-size:1.3rem; margin:28px 0 10px; }
label { display:block; font-weight:600; margin:16px 0 4px; }
.ajuda { color:var(--suave); margin:2px 0 6px; font-size:.95rem; }
input[type=text], input[type=tel], input[type=password], input[type=number], input[type=time], input[type=date], input[type=email], textarea, select {
  width:100%; font:inherit; padding:12px 14px; border:2px solid var(--borda-forte); border-radius:10px; background:var(--campo); color:var(--texto);
  transition: border-color .15s, box-shadow .15s; }
input:focus, textarea:focus, select:focus { border-color:var(--destaque); box-shadow:0 0 0 4px var(--destaque-suave); outline:none; }
textarea { min-height:12em; }
.marcar { display:flex; gap:12px; align-items:center; font-weight:600; margin:16px 0; }
.marcar input { width:28px; height:28px; flex:none; accent-color:var(--destaque); }
fieldset, dl, form.cartao, .cartao { background:var(--cartao); border:1px solid var(--borda); border-radius:var(--raio); box-shadow:var(--sombra); }
fieldset { margin:16px 0; padding:10px 18px 18px; }
legend { font-weight:700; padding:4px 10px; background:var(--destaque-suave); border-radius:999px; }
.cartao { padding:14px 18px; margin:12px 0; }
button, .botao { display:inline-flex; align-items:center; gap:8px; min-height:48px; font:inherit; font-weight:600; padding:10px 20px; margin:12px 8px 0 0;
  border:2px solid var(--destaque); border-radius:12px; background:var(--destaque); color:var(--destaque-texto); cursor:pointer; text-decoration:none;
  box-shadow:0 2px 6px rgba(10,122,92,.25); transition: transform .12s, filter .12s; }
button:hover, .botao:hover { filter:brightness(1.07); }
button:active, .botao:active { transform:translateY(1px) scale(.99); }
button.secundario { background:transparent; color:var(--destaque); box-shadow:none; }
:focus-visible { outline:3px solid var(--destaque); outline-offset:3px; }
.aviso { padding:14px 18px; border:1px solid var(--borda); border-left:6px solid var(--borda-forte); border-radius:var(--raio); margin:0 0 16px;
  background:var(--cartao); box-shadow:var(--sombra); animation: entra .3s ease-out; }
.aviso.ok { background:var(--ok-fundo); border-left-color:var(--ok); } .aviso.erro { background:var(--erro-fundo); border-left-color:var(--erro); }
ul.lista { list-style:none; padding:0; margin:0; display:grid; gap:10px; }
ul.lista > li { background:var(--cartao); border:1px solid var(--borda); border-radius:var(--raio); padding:14px 18px; box-shadow:var(--sombra); }
ul.arvore ul { padding-left:20px; border-left:2px solid var(--borda); }
ul.arvore li { margin:8px 0; }
dl { margin:0; padding:6px 18px 16px; } dt { font-weight:700; margin-top:12px; color:var(--suave); font-size:.92rem; text-transform:uppercase; letter-spacing:.03em; } dd { margin:2px 0 0; }
img.anexo { max-width:100%; height:auto; border-radius:10px; border:1px solid var(--borda); margin-top:8px; }
pre.previa { white-space:pre-wrap; font:inherit; color:var(--suave); margin:4px 0 0; }
.painel { display:grid; grid-template-columns:repeat(auto-fit, minmax(170px, 1fr)); gap:12px; margin:0 0 8px; padding:0; list-style:none; }
.painel > li { background:var(--cartao); border:1px solid var(--borda); border-radius:var(--raio); box-shadow:var(--sombra); padding:14px 16px; border-top:5px solid var(--borda-forte); }
.painel > li.bom { border-top-color:var(--ok); } .painel > li.ruim { border-top-color:var(--erro); } .painel > li.meio { border-top-color:var(--atencao); }
.painel .rotulo { display:block; color:var(--suave); font-size:.92rem; }
.painel .valor { display:block; font-size:1.35rem; font-weight:700; margin-top:2px; }
.painel a { text-decoration:none; color:inherit; display:block; }
.painel a:hover .valor { text-decoration:underline; }
@keyframes entra { from { opacity:0; transform:translateY(6px); } to { opacity:1; transform:none; } }
@media (prefers-reduced-motion: reduce) { *, *::before, *::after { animation:none !important; transition:none !important; } }
`

const MENU = [
  ['/', 'Início', '🏠'], ['/situacoes', 'Situações', '🌙'], ['/pedidos', 'Pedidos', '🧾'], ['/agenda', 'Agenda', '📅'], ['/espera', 'Lista de espera', '⏳'], ['/fichas', 'Fichas', '🗂️'], ['/resumo', 'Resumo e lembretes', '🔔'], ['/servicos', 'Serviços e menu', '📋'], ['/mensagens', 'Mensagens', '💬'],
  ['/envios', 'Envios', '📨'], ['/perfil', 'Perfil', '🪪'], ['/pix', 'Pix', '💠'], ['/contatos', 'Contatos', '👥'], ['/ajustes', 'Ajustes', '⚙️'], ['/ia', 'IA', '✨'], ['/whatsapp', 'WhatsApp', '📱'],
  ['/usuarios', 'Usuários', '🔑'], ['/conta', 'Minha conta', '🙂']
]

/**
 * aviso: { texto, tipo: 'ok'|'erro' } — lido em voz alta ao abrir a página.
 */
export function pagina ({ titulo, corpo, usuario, aviso, caminho = '' }) {
  const prefixo = aviso ? (aviso.tipo === 'erro' ? 'Erro. ' : '') + aviso.texto.split('.')[0] + '. ' : ''
  const nav = usuario
    ? html`<header><div class="marca" aria-hidden="true"><span class="logo">💬</span>Atendente</div><nav aria-label="Menu do painel"><ul>
        ${MENU.map(([href, nome, ic]) => html`<li><a href="${href}"${cru(caminho === href ? ' aria-current="page"' : '')}><span class="ic" aria-hidden="true">${ic}</span>${nome}</a></li>`)}
        <li><form method="post" action="/sair"><button type="submit" class="secundario" style="margin:0">Sair</button></form></li>
      </ul></nav></header>`
    : ''
  const caixa = aviso
    ? html`<p id="aviso" class="aviso ${aviso.tipo}" role="${aviso.tipo === 'erro' ? 'alert' : 'status'}" tabindex="-1">${aviso.texto}</p>`
    : ''
  return `<!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#0b3d4f">
<title>${esc(prefixo + titulo)} · Atendente</title>
<style>${CSS}</style>
</head>
<body>
<a class="pular" href="#conteudo">Pular para o conteúdo</a>
${nav}
<main id="conteudo">
<h1>${esc(titulo)}</h1>
${caixa}
${corpo}
</main>
${aviso ? '<script>document.getElementById("aviso").focus()</script>' : ''}
</body>
</html>`
}

export function campo ({ nome, rotulo, valor = '', tipo = 'text', ajuda, obrigatorio, extra = '' }) {
  const idAjuda = ajuda ? `${nome}-ajuda` : ''
  return html`<label for="${nome}">${rotulo}</label>
    ${ajuda ? html`<p class="ajuda" id="${idAjuda}">${ajuda}</p>` : ''}
    <input type="${tipo}" id="${nome}" name="${nome}" value="${valor}"${cru(obrigatorio ? ' required' : '')}${cru(idAjuda ? ` aria-describedby="${idAjuda}"` : '')}${cru(extra ? ' ' + extra : '')}>`
}

export function caixaMarcar ({ nome, rotulo, marcado, ajuda }) {
  const idAjuda = ajuda ? `${nome}-ajuda` : ''
  return html`<div class="marcar"><input type="checkbox" id="${nome}" name="${nome}"${cru(marcado ? ' checked' : '')}${cru(idAjuda ? ` aria-describedby="${idAjuda}"` : '')}>
    <label for="${nome}" style="margin:0">${rotulo}</label></div>
    ${ajuda ? html`<p class="ajuda" id="${idAjuda}">${ajuda}</p>` : ''}`
}

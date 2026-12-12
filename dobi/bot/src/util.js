// Ajudinhas do bot do WhatsApp do Dobi.

export const soDigitos = (s) => String(s || '').replace(/\D/g, '')

/** Formata o código de pareamento "ABCD1234" como "ABCD-1234" (mais fácil de ditar/ouvir). */
export function formatarCodigo (c) {
  const s = String(c || '').replace(/[^A-Za-z0-9]/g, '')
  return s.length === 8 ? s.slice(0, 4) + '-' + s.slice(4) : s
}

/** Texto para ler de uma mensagem: o texto, ou uma descrição curta do tipo (nota de voz, foto…). */
export function textoDaMensagem (conteudo, tipo) {
  if (!conteudo) return 'mensagem'
  const t = conteudo.conversation || conteudo.extendedTextMessage?.text
  if (t) return t
  switch (tipo) {
    case 'imageMessage': return conteudo.imageMessage?.caption || 'foto'
    case 'videoMessage': return conteudo.videoMessage?.caption || 'vídeo'
    case 'audioMessage': return conteudo.audioMessage?.ptt ? 'nota de voz' : 'áudio'
    case 'documentMessage': return conteudo.documentMessage?.fileName || 'arquivo'
    case 'stickerMessage': return 'figurinha'
    case 'contactMessage': return 'contato'
    case 'locationMessage': return 'localização'
    default: return 'mensagem'
  }
}

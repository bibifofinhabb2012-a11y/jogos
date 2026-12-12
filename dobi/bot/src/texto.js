// Transforma uma mensagem do WhatsApp (formato Baileys) no texto que o Dobi mostra e o leitor de tela fala.
// Só lê campos; não depende da biblioteca, então dá para testar sem o WhatsApp.

const ENVELOPES = ['ephemeralMessage', 'viewOnceMessage', 'viewOnceMessageV2', 'viewOnceMessageV2Extension',
  'documentWithCaptionMessage', 'editedMessage']

/** Tira os "envelopes" (mensagem temporária, ver uma vez...) até chegar no conteúdo. */
export function desembrulhar (message) {
  let m = message
  for (let i = 0; i < 6 && m; i++) {
    const chave = ENVELOPES.find(k => m[k])
    if (!chave) break
    m = m[chave].message || m[chave]
  }
  return m || {}
}

const segundos = (n) => {
  const s = Math.round(Number(n) || 0)
  return s > 0 ? `, ${s} segundo${s === 1 ? '' : 's'}` : ''
}

/** { texto, tipo } — tipo: texto, audio, foto, video, documento, figurinha, localizacao, contato, outro. */
export function descrever (message) {
  const m = desembrulhar(message)
  if (m.conversation) return { texto: m.conversation, tipo: 'texto' }
  if (m.extendedTextMessage?.text) return { texto: m.extendedTextMessage.text, tipo: 'texto' }
  if (m.imageMessage) return { texto: `foto${m.imageMessage.caption ? ': ' + m.imageMessage.caption : ''}`, tipo: 'foto' }
  if (m.videoMessage) return { texto: `vídeo${segundos(m.videoMessage.seconds)}${m.videoMessage.caption ? ': ' + m.videoMessage.caption : ''}`, tipo: 'video' }
  if (m.audioMessage) return { texto: `${m.audioMessage.ptt ? 'nota de voz' : 'áudio'}${segundos(m.audioMessage.seconds)}`, tipo: 'audio' }
  if (m.documentMessage) return { texto: `documento${m.documentMessage.fileName ? ': ' + m.documentMessage.fileName : ''}`, tipo: 'documento' }
  if (m.stickerMessage) return { texto: 'figurinha', tipo: 'figurinha' }
  if (m.locationMessage || m.liveLocationMessage) return { texto: 'localização', tipo: 'localizacao' }
  if (m.contactMessage || m.contactsArrayMessage) return { texto: 'contato compartilhado', tipo: 'contato' }
  if (m.pollCreationMessage || m.pollCreationMessageV3) return { texto: `enquete: ${(m.pollCreationMessage || m.pollCreationMessageV3).name || ''}`, tipo: 'outro' }
  return null
}

/** Mensagem de "apagar para todos": devolve o id da mensagem apagada, ou null. */
export function idApagado (message) {
  const p = message?.protocolMessage
  if (!p) return null
  // 0 = REVOKE (o Baileys entrega o número ou o nome)
  if (p.type === 0 || p.type === 'REVOKE') return p.key?.id || null
  return null
}

/** Mensagem de reação, edição de sistema etc.: não vira linha na conversa. */
export function ignorar (message) {
  const m = desembrulhar(message)
  return !!(m.reactionMessage || m.senderKeyDistributionMessage || m.pollUpdateMessage || m.keepInChatMessage || m.pinInChatMessage)
}

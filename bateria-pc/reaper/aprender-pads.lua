-- Bateria: aprender pads.
-- O script fala o nome de cada peça, você bate no pad e ele grava qual nota MIDI chegou.
-- Espaço pula a peça (se o seu módulo não tem), Esc cancela sem salvar.
-- Resultado: arquivo bateria-mapa.txt na pasta de recursos do Reaper (linhas "peça=nota").

local R = reaper

local pads = {
  { "bumbo", "bumbo" },
  { "caixa", "caixa" },
  { "caixa_aro", "aro da caixa" },
  { "tom1", "tom 1, o mais agudo" },
  { "tom2", "tom 2" },
  { "tom3", "tom 3, o mais grave" },
  { "hh_fechado", "chimbal fechado" },
  { "hh_aberto", "chimbal aberto" },
  { "hh_pedal", "pedal do chimbal" },
  { "crash", "prato de ataque" },
  { "ride", "prato de condução" },
  { "ride_sino", "sino do prato de condução" },
}

local function fala(t)
  if R.osara_outputMessage then R.osara_outputMessage(t) end
end

local arquivo = R.GetResourcePath() .. "/bateria-mapa.txt"
local mapa = {}      -- chave -> nota
local dono = {}      -- nota -> nome falado
local idx = 1
local ultimoSeq = (R.MIDI_GetRecentInputEvent(0)) or 0
local recebeuAlgo = false
local inicio = R.time_precise()
local ultimoAviso = inicio
local ultimoAceite = 0
local pedido = false
local texto = "Preparando..."

gfx.init("Aprender pads da bateria", 640, 220)

local function fim(salvar)
  if salvar and next(mapa) then
    local f = io.open(arquivo, "w")
    if f then
      for _, p in ipairs(pads) do
        if mapa[p[1]] then f:write(p[1], "=", mapa[p[1]], "\n") end
      end
      f:close()
      local n = 0
      for _ in pairs(mapa) do n = n + 1 end
      fala("Pronto. " .. n .. " peças gravadas. O mapa foi salvo em " .. arquivo)
    else
      fala("Não consegui salvar o arquivo em " .. arquivo .. ". Nada foi gravado.")
    end
  elseif salvar then
    fala("Nenhuma peça foi gravada, então não salvei nada. O mapa antigo, se existia, continua.")
  else
    fala("Cancelado. Nada foi salvo.")
  end
  gfx.quit()
end

local function novasNotas()
  local achados = {}
  local i = 0
  while true do
    local seq, buf = R.MIDI_GetRecentInputEvent(i)
    if not seq or seq == 0 or seq <= ultimoSeq then break end
    achados[#achados + 1] = { seq, buf }
    i = i + 1
  end
  if #achados > 0 then
    ultimoSeq = achados[1][1]
    recebeuAlgo = true
  end
  local notas = {}
  for k = #achados, 1, -1 do
    local b = achados[k][2]
    if b and #b >= 3 then
      local st, nota, vel = b:byte(1), b:byte(2), b:byte(3)
      if (st - st % 16) == 0x90 and vel > 0 then notas[#notas + 1] = nota end
    end
  end
  return notas
end

local function desenha()
  gfx.set(0.09, 0.09, 0.12, 1)
  gfx.rect(0, 0, gfx.w, gfx.h, 1)
  gfx.set(1, 0.78, 0.25, 1)
  gfx.setfont(1, "Arial", 34)
  gfx.x, gfx.y = 24, 40
  gfx.drawstr(texto)
  gfx.set(0.75, 0.75, 0.8, 1)
  gfx.setfont(2, "Arial", 20)
  gfx.x, gfx.y = 24, 150
  gfx.drawstr("Espaço pula esta peça. Esc cancela.")
  gfx.update()
end

local function loop()
  local ch = gfx.getchar()
  if ch == -1 then fim(false) return end
  if ch == 27 then fim(false) return end

  local agora = R.time_precise()
  local atual = pads[idx]
  if not atual then fim(true) return end

  if not pedido then
    texto = "Bata em: " .. atual[2]
    fala("Bata em: " .. atual[2] .. ". Espaço pula, Esc cancela.")
    pedido = true
  end

  if ch == 32 then
    idx = idx + 1
    pedido = false
    ultimoAceite = agora
    novasNotas()
  else
    local notas = novasNotas()
    if agora - ultimoAceite > 0.5 then
      for _, n in ipairs(notas) do
        if dono[n] then
          fala("Essa nota já é de " .. dono[n] .. ". Bata no pad de " .. atual[2] .. ".")
        else
          mapa[atual[1]] = n
          dono[n] = atual[2]
          fala("Nota " .. n)
          idx = idx + 1
          pedido = false
          ultimoAceite = agora
        end
        break
      end
    end
  end

  if not recebeuAlgo and agora - ultimoAviso > 12 then
    ultimoAviso = agora
    fala("Não estou recebendo MIDI. Confira se o cabo MIDI está no MIDI IN da Fast Track, e em Opções, Preferências, Dispositivos MIDI, se a entrada dela está ativada.")
  end

  desenha()
  R.defer(loop)
end

loop()

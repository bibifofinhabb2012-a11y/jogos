-- Faz de conta que é o VBA-ReRecording no Windows, para os scripts do Pokemon Access rodarem sem mudança.
local pasta = PONTE_PASTA
package.path = pasta .. "/?.lua;" .. package.path

local function barra(p)
	return (p:gsub("\\", "/"):gsub("//+", "/"))
end

local abrir, carregar, renomear = io.open, loadfile, os.rename
io.open = function(p, m) return abrir(barra(p), m) end
loadfile = function(p) return carregar(barra(p)) end
os.rename = function(a, b) return renomear(barra(a), barra(b)) end
-- listagem de pastas só é usada na tela de hack ROM, que não existe aqui
io.popen = function() return { lines = function() return function() end end, close = function() end } end

package.preload["tolk"] = function()
	return { output = ponte_falar, silence = function() end }
end
package.preload["win-controls"] = function()
	return { inputbox = function() return nil end, combobox = function() return nil end }
end
package.preload["crc32"] = function()
	local bit = require "bit"
	local t = {}
	for i = 0, 255 do
		local c = i
		for _ = 1, 8 do
			if bit.band(c, 1) == 1 then c = bit.bxor(bit.rshift(c, 1), 0xEDB88320)
			else c = bit.rshift(c, 1) end
		end
		t[i] = c
	end
	return { crc32 = function(src, ini)
		local c = bit.bnot(ini or 0)
		for i = 1, #src do
			local b = type(src) == "string" and src:byte(i) or src[i]
			c = bit.bxor(bit.rshift(c, 8), t[bit.band(bit.bxor(c, b), 255)])
		end
		c = bit.bnot(c)
		if c < 0 then c = c + 4294967296 end
		return c
	end }
end

-- audio.dll
package.loadlib = function()
	return function()
		audio = {
			play = function(arquivo, _, pan, vol) ponte_som(barra(arquivo), pan, vol) end,
			stop = function() end,
			pitch = function() end,
		}
	end
end

emu = {
	platform = function() return PONTE_PLATAFORMA end,
	frameadvance = function() coroutine.yield() end,
}

-- o script só age quando as teclas mudam: cada comando aparece uma vez e some
local fila = {}
local vazio = true
function tecla_do_leitor(s)
	fila[#fila + 1] = s
end
input = {
	read = function()
		local k = {}
		if vazio and fila[1] then
			for nome in table.remove(fila, 1):gmatch("%S+") do k[nome] = true end
			vazio = false
		else
			vazio = true
		end
		return k
	end,
}

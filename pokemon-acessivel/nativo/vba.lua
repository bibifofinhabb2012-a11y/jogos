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

-- o leitor fala sempre em português, seja qual for o idioma do jogo
local AQUI = debug.getinfo(1, "S").source:sub(2):match("(.*/)") or ""
local frases = dofile(AQUI .. "mensagens-pt.lua")
package.preload["message"] = function()
	return {
		set_strings = function() end,
		translate = function(id, ...)
			local m = frases[id] or id
			for i = 1, select("#", ...) do m = m:gsub("%%" .. i, (select(i, ...))) end
			return m
		end,
	}
end

-- marca (§) a fala que é do leitor, para a voz do app não ler com sotaque espanhol
local SINAIS = { "Cima", "Baixo", "Esquerda", "Direita", "Entrada", "Objeto", "Placa", "Não ", "Sem caminho",
	"Lista vazia", "Pronto", "Saída", "Olhando para", "Fora de batalha", "Todos", "Entradas", "Placas", "Objetos" }
local function marcar(s)
	for _, p in ipairs(SINAIS) do
		if s:find(p, 1, true) then return "§" .. s end
	end
	return s
end

local falou = false -- o script disse algo (diálogo, menu): quem está andando para
package.preload["tolk"] = function()
	return { output = function(s) falou = true; ponte_falar(marcar(s)) end, silence = function() end }
end
local nome_novo -- o app pergunta o nome antes e o script "lê" da caixa de texto
package.preload["win-controls"] = function()
	return {
		inputbox = function() local n = nome_novo; nome_novo = nil; return n end,
		combobox = function() return nil end,
	}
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

local ao_quadro -- definido abaixo
emu = {
	platform = function() return PONTE_PLATAFORMA end,
	frameadvance = function()
		coroutine.yield()
		ao_quadro()
	end,
}

-- o script só age quando as teclas mudam: cada comando aparece uma vez e some
local fila = {}
local vazio = true
local andar -- pedido em andamento
-- avisos do app (em português) vão marcados, para a voz do app não ler com sotaque espanhol
local function avisar(s) ponte_falar("§" .. s) end
local avisar_batalha = false

local TECLA = { cima = 64, baixo = 128, esquerda = 32, direita = 16 }

local function parar(aviso)
	andar = nil
	ponte_teclas(0)
	if aviso then avisar(aviso) end
end

function tecla_do_leitor(s)
	local nome = s:match("^nome (.*)$")
	if nome then
		nome_novo = nome
		return
	end
	if s == "batalha sim" or s == "batalha nao" then
		avisar_batalha = s == "batalha sim"
		return
	end
	if s == "parar" then
		if andar then parar("Parei.") end
		return
	end
	if s == "ir" then
		if andar then parar("Parei.") else andar = { item = true, passos = 0, espera = 0, travas = 0 } end
		return
	end
	local dir, n = s:match("^andar (%a+) (%d+)$")
	if dir then
		andar = { tecla = TECLA[dir], faltam = tonumber(n), passos = 0, espera = 0, travas = 0 }
		return
	end
	fila[#fila + 1] = s
end

local function no_mapa()
	return data ~= nil and on_map ~= nil and on_map()
end

local function tecla_de(dx, dy)
	if dy < 0 then return TECLA.cima elseif dy > 0 then return TECLA.baixo
	elseif dx < 0 then return TECLA.esquerda elseif dx > 0 then return TECLA.direita end
	return 0
end

-- caminho dos scripts até o item, sem falar: devolve a lista de casas
local function caminho(obj)
	local limpar, dizer, falar_tolk = clean_path, speak_path, falou
	local casas
	clean_path = function(p) casas = p; return {} end
	speak_path = function() end
	dir = nil
	local ok, e = pcall(find_path_to, obj)
	clean_path, speak_path = limpar, dizer
	falou = falar_tolk
	if not ok then io.stderr:write("caminho: " .. tostring(e) .. "\n") end
	return casas, dir
end

local function item_atual()
	local info = get_map_info()
	reset_current_item_if_needed(info)
	return info.objects[current_item]
end

-- decide a próxima tecla quando o personagem está parado numa casa
local function proximo_passo()
	local a = andar
	local x, y = get_player_xy()
	if not a.item then
		if a.faltam <= 0 then return parar() end
		a.alvo_x, a.alvo_y = x, y
		return a.tecla
	end
	if not a.obj then
		a.obj = item_atual()
		a.mapa = get_map_id()
		if not a.obj then return parar("Escolha um item antes.") end
		avisar("Indo até " .. get_name(a.mapa, a.obj) .. ".")
		falou = false
	end
	local casas, borda = caminho(a.obj)
	if andar ~= a then return end -- cancelado enquanto procurava
	a.alvo_x, a.alvo_y = get_player_xy()
	if casas and #casas >= 2 then
		return tecla_de(casas[2].x - casas[1].x, casas[2].y - casas[1].y)
	end
	if borda and not a.borda then -- saída pela beirada do mapa: falta um passo para fora
		a.borda = true
		local dx, dy = decode_direction(borda)
		return tecla_de(dx, dy)
	end
	local dx, dy = (a.obj.x or x) - x, (a.obj.y or y) - y
	if math.abs(dx) + math.abs(dy) == 1 then
		a.virar = tecla_de(dx, dy) -- vira para o que está ao lado
		return a.virar
	end
	if casas or math.abs(dx) + math.abs(dy) == 0 then return parar("Cheguei.") end
	return parar("Não achei caminho.")
end

local function passo_de_andar()
	local a = andar
	if not no_mapa() then
		-- menu ou tela sem mapa: um toque comum
		if not a.item and not a.tecla_solta and a.passos == 0 then
			a.tecla_solta = 10
			ponte_teclas(a.tecla)
		end
		if a.tecla_solta then
			a.tecla_solta = a.tecla_solta - 1
			if a.tecla_solta <= 0 then parar() end
			return
		end
		return parar()
	end
	if a.tecla_solta then return parar() end
	if falou and (a.passos > 0 or not a.item) then return parar() end
	if a.mapa and get_map_id() ~= a.mapa then return parar("Cheguei a outro lugar.") end
	if a.virar then
		a.espera = a.espera + 1
		if a.espera > 6 then return parar("Cheguei.") end
		return
	end
	local x, y = get_player_xy()
	if a.atual then
		a.espera = a.espera + 1
		if x ~= a.alvo_x or y ~= a.alvo_y then
			a.passos = a.passos + 1
			if a.faltam then a.faltam = a.faltam - 1 end
			a.atual, a.travas = nil, 0
			ponte_teclas(0)
		elseif a.espera > 40 then
			if not a.item then return parar("Não dá para ir.") end
			a.travas = a.travas + 1
			a.atual = nil
			ponte_teclas(0)
			-- placa, pessoa ou objeto bem à frente: já chegou e está virado para ele
			local o = a.obj
			if o and o.x and math.abs(o.x - x) + math.abs(o.y - y) == 1 then return parar("Cheguei.") end
			if a.travas >= 3 then return parar("Algo está no caminho.") end
		end
		return
	end
	falou = false
	a.ocupado = true
	local t = proximo_passo()
	a.ocupado = false
	if andar == a and t then
		a.atual, a.espera = t, 0
		ponte_teclas(t)
	end
end

local contador, batalha_vista, batalha_dita = 0, nil, nil
local function vigiar_batalha()
	contador = contador + 1
	if contador % 45 ~= 0 then return end
	if data == nil or not in_battle or not in_battle() then
		batalha_vista, batalha_dita = nil, nil
		return
	end
	local ok1, deles = pcall(get_enemy_health)
	local ok2, minha = pcall(get_player_health)
	local partes = {}
	if ok1 and deles and tostring(deles):match("%d") then partes[#partes + 1] = "Inimigo " .. deles end
	if ok2 and minha and tostring(minha):match("%d+%s*/%s*%d+") then partes[#partes + 1] = "Você " .. minha end
	local s = table.concat(partes, ". ")
	-- só fala quando a barra parou de descer (mesmo valor duas vezes)
	if s ~= "" and s == batalha_vista and s ~= batalha_dita then
		batalha_dita = s
		avisar(s)
	end
	batalha_vista = s
end

local dentro = false
ao_quadro = function()
	if dentro then return end
	dentro = true
	if andar then
		local ok, e = pcall(passo_de_andar)
		if not ok then
			io.stderr:write("andar: " .. tostring(e) .. "\n")
			parar("Não consegui andar.")
		end
	end
	if avisar_batalha then pcall(vigiar_batalha) end
	dentro = false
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

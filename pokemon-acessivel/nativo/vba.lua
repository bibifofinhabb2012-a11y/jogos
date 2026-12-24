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

-- base de dados escolhida no app (ROM traduzida ou modificada, o Shift+0 do computador): base.txt tem "jogo pasta".
-- O script define get_game e load_game como globais; cada uma é embrulhada quando aparece.
local function base_escolhida()
	local f = io.open("base.txt", "r")
	if not f then return nil end
	local jogo, dados = f:read("*a"):match("^(%S+) (%S+)")
	f:close()
	return jogo, dados
end
local function usar_base(jogo, dados)
	game, data, language, expansion_files = jogo, dados, dados, nil
end
local embrulhar = {
	load_game = function(orig)
		return function()
			local jogo, dados = base_escolhida()
			if jogo then usar_base(jogo, dados) end
			return orig()
		end
	end,
	get_game = function(orig)
		return function()
			local jogo, dados = base_escolhida()
			local fala = tolk.output
			if jogo then tolk.output = function() end end -- sem o "jogo não compatível" antes da base
			local ok = orig()
			tolk.output = fala
			if not ok and jogo then -- jogo que o script não reconhece
				usar_base(jogo, dados)
				ok = load_game()
			end
			return ok
		end
	end,
}
setmetatable(_G, { __newindex = function(t, k, v)
	if embrulhar[k] and type(v) == "function" then v = embrulhar[k](v) end
	rawset(t, k, v)
end })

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

local function no_mapa()
	return data ~= nil and on_map ~= nil and on_map()
end

-- ---- o que a tela do app mostra: momento do jogo, destinos e mapas já visitados

local SEP, CAMPO = "\t", "\31"

local function chave(o) return o.type .. "|" .. tostring(o.id or o.name) end

-- todos os destinos do mapa, sem o filtro do leitor
local function destinos()
	local lista = {}
	for _, f in ipairs({ get_warps, get_connections, get_signposts, get_objects }) do
		local ok, parte = pcall(f)
		if ok and parte then
			for _, o in ipairs(parte) do lista[#lista + 1] = o end
		end
	end
	return lista
end

local function nome_de(mapa, o)
	local ok, n = pcall(get_name, mapa, o)
	return ok and n or o.name or "?"
end

local function nome_do_mapa(mapa)
	local ok, n = pcall(get_map_name, mapa)
	return ok and n or ""
end

local function em_batalha()
	local ok, b = pcall(function() return in_battle() end)
	return ok and b
end

local function com_texto()
	local ok, t = pcall(function() return get_textbox() end)
	if not ok or not t then return false end
	for _, l in ipairs(t) do
		if l:match("%S") then return true end
	end
	return false
end

local function momento()
	if data == nil then return "livre" end
	if em_batalha() then return "batalha" end
	if com_texto() then return "conversa" end
	local ok, m = pcall(function() return on_map() end)
	if not ok or not m then return "menu" end
	if device == "gb" and screen and screen.menu_position then return "menu" end
	return "mapa"
end

local function direcao_ate(x, y, o)
	if not o.x then return 999, "" end
	local ok, d = pcall(direction, x, y, o.x, o.y)
	return math.abs(o.x - x) + math.abs(o.y - y), ok and d:gsub("^%s+", "") or ""
end

local function dizer_tela()
	local modo = momento()
	local partes = { "¤T", modo }
	if modo ~= "livre" and modo ~= "batalha" then
		local ok, mapa = pcall(get_map_id)
		local ok2, x, y = pcall(get_player_xy)
		if ok and ok2 then
			partes[#partes + 1] = tostring(mapa)
			partes[#partes + 1] = nome_do_mapa(mapa)
			partes[#partes + 1] = x .. "," .. y
			if modo == "mapa" then
				for _, o in ipairs(destinos()) do
					local dist, d = direcao_ate(x, y, o)
					partes[#partes + 1] = table.concat({ o.type, chave(o), nome_de(mapa, o), dist, d }, CAMPO)
				end
			end
		end
	end
	ponte_falar(table.concat(partes, SEP))
end

local function escolher(k)
	current_item_filter = FILTER_ALL
	local info = get_map_info()
	for i, o in ipairs(info.objects) do
		if chave(o) == k then
			current_map, current_item = info.mapid, i
			return true
		end
	end
	return false
end

-- caminhos entre mapas, aprendidos andando: grafo[mapa][saida] = mapa de chegada
local grafo, grafo_jogo
local function arquivo_do_grafo() return "mapas_" .. tostring(game) .. "_" .. tostring(data) .. ".lua" end

local function carregar_grafo()
	if grafo and grafo_jogo == arquivo_do_grafo() then return end
	grafo_jogo = arquivo_do_grafo()
	local ok, _, t = pcall(load_table, grafo_jogo)
	grafo = ok and type(t) == "table" and t or {}
end

local function gravar_grafo()
	local f = io.open(grafo_jogo, "wb")
	if f then
		f:write(serpent.block(grafo, { comment = false }))
		f:close()
	end
end

local visto = {} -- mapa atual, última casa e saídas dele
local function anotar(de, saida, para)
	carregar_grafo()
	grafo[de] = grafo[de] or {}
	if grafo[de][saida] ~= para then
		grafo[de][saida] = para
		gravar_grafo()
	end
end

-- a saída mais perto de (x, y): porta só se encostada, passagem de mapa fica na beirada
local function saida_perto(saidas, x, y)
	local melhor, menor
	for _, o in ipairs(saidas) do
		if o.x then
			local d = math.abs(o.x - x) + math.abs(o.y - y)
			if o.type == "connection" then d = d + 2 end
			if (o.type == "connection" or d <= 2) and (not menor or d < menor) then melhor, menor = o, d end
		end
	end
	return melhor
end

local function aprender()
	if not no_mapa() then return end
	local mapa = get_map_id()
	local x, y = get_player_xy()
	if mapa == visto.mapa and visto.saidas then
		visto.x, visto.y, visto.novo = x, y, nil
		return
	end
	-- o número do mapa pisca durante textos e trocas: só vale depois de parado nele
	if mapa ~= visto.novo then visto.novo, visto.vezes = mapa, 0 end
	visto.vezes = visto.vezes + 1
	if visto.vezes < 30 then return end
	local saidas = {}
	for _, o in ipairs(destinos()) do
		if o.type == "warp" or o.type == "connection" then saidas[#saidas + 1] = o end
	end
	if visto.mapa and visto.mapa ~= mapa then
		local ida = saida_perto(visto.saidas, visto.x, visto.y)
		if ida then
			anotar(visto.mapa, chave(ida), mapa)
			local volta = saida_perto(saidas, x, y)
			if volta then anotar(mapa, chave(volta), visto.mapa) end
		end
	end
	visto.mapa, visto.saidas, visto.x, visto.y, visto.novo = mapa, saidas, x, y, nil
end

-- menor rota conhecida: devolve, para cada mapa do caminho, a saída a tomar
local function rotas(de)
	carregar_grafo()
	local rota = { [de] = {} }
	local fila_bfs, i = { de }, 1
	while fila_bfs[i] do
		local m = fila_bfs[i]
		for saida, para in pairs(grafo[m] or {}) do
			if not rota[para] then
				local r = {}
				for k, v in pairs(rota[m]) do r[k] = v end
				r[m] = saida
				rota[para] = r
				fila_bfs[#fila_bfs + 1] = para
			end
		end
		i = i + 1
	end
	return rota, fila_bfs
end

local function dizer_mapas()
	local partes = { "¤M" }
	if no_mapa() then
		local _, ordem = rotas(get_map_id())
		for i = 2, #ordem do
			partes[#partes + 1] = tostring(ordem[i]) .. CAMPO .. nome_do_mapa(ordem[i])
		end
	end
	ponte_falar(table.concat(partes, SEP))
end

-- o menu na tela do Game Boy como lista: as linhas com texto na coluna do cursor (equipe, mochila, golpes...)
local function dizer_itens()
	local partes = { "¤I" }
	local tela_gb = device == "gb" and get_screen and get_screen()
	local pos = tela_gb and tela_gb.menu_position
	if pos then
		local linha, coluna = math.floor(pos[1]), pos[2]
		local function texto(i)
			local t = tela_gb.tile_lines[i]
			if not t then return nil end
			local marca = t:byte(coluna)
			if marca ~= 0xed and marca ~= 0xeb and marca ~= 0xec and marca ~= 0x7f then return nil end
			local s = {}
			for c = coluna + 1, #t do
				local b = t:byte(c)
				if b >= 0x79 and b <= 0x7e then break end -- borda da caixa
				s[#s + 1] = translate(b)
			end
			local limpo = table.concat(s):gsub("%s+", " "):gsub("^ ", ""):gsub(" $", "")
			return limpo ~= "" and limpo or nil
		end
		-- menus largos têm um item a cada duas linhas (às vezes com a quantidade no meio); os apertados, um por linha
		local passo = (texto(linha - 2) or texto(linha + 2)) and 2 or 1
		local meio = texto(linha - 1) or texto(linha + 1)
		if passo == 2 and meio and not meio:match("^[x×%d:]") then passo = 1 end
		local primeiro = linha
		while texto(primeiro - passo) do primeiro = primeiro - passo end
		partes[2] = tostring((linha - primeiro) / passo) -- posição do cursor, antes dos itens
		local i = primeiro
		while texto(i) do
			partes[#partes + 1] = texto(i)
			i = i + passo
		end
	end
	ponte_falar(table.concat(partes, SEP))
end

function tecla_do_leitor(s)
	if s == "itens" then
		local ok, e = pcall(dizer_itens)
		if not ok then
			io.stderr:write("itens: " .. tostring(e) .. "\n")
			ponte_falar("¤I")
		end
		return
	end
	if s == "tela" then
		local ok, e = pcall(dizer_tela)
		if not ok then io.stderr:write("tela: " .. tostring(e) .. "\n") end
		return
	end
	if s == "mapas" then
		pcall(dizer_mapas)
		return
	end
	local k = s:match("^destino (.*)$")
	if k then
		local ok, achou = pcall(escolher, k)
		if not ok or not achou then avisar("Esse destino não está mais aqui.") end
		return
	end
	local para = tonumber(s:match("^irmapa (%d+)$"))
	if para then
		if not no_mapa() then return avisar("Só no mapa.") end
		if get_map_id() == para then return avisar("Você já está lá.") end
		local r = rotas(get_map_id())[para]
		if not r then return avisar("Ainda não conheço o caminho até lá.") end
		avisar("Indo para " .. nome_do_mapa(para) .. ".")
		andar = { item = true, rota = r, para = para, passos = 0, espera = 0, travas = 0 }
		return
	end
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
	if a.rota and not a.obj then
		local saida = a.rota[get_map_id()]
		for _, o in ipairs(destinos()) do
			if chave(o) == saida then a.obj = o end
		end
		if not a.obj then return parar("Perdi o caminho.") end
		a.mapa = get_map_id()
		falou = false
	end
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
	if a.rota and not no_mapa() then
		-- porta abrindo ou troca de mapa: espera; batalha ou conversa param
		a.fora = (a.fora or 0) + 1
		if em_batalha() or com_texto() or a.fora > 600 then return parar("Parei no caminho.") end
		ponte_teclas(0)
		return
	end
	a.fora = 0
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
	if a.mapa and get_map_id() ~= a.mapa then
		if not a.rota then return parar("Cheguei a outro lugar.") end
		if get_map_id() == a.para then return parar("Cheguei em " .. nome_do_mapa(a.para) .. ".") end
		if not a.rota[get_map_id()] then return parar("Saí da rota.") end
		ponte_teclas(0)
		a.obj, a.mapa, a.atual, a.virar, a.borda = nil, nil, nil, nil, nil
		a.travas, a.espera, a.pausa = 0, 0, 40 -- o mapa novo termina de carregar
		return
	end
	if a.pausa then
		a.pausa = a.pausa - 1
		if a.pausa <= 0 then a.pausa = nil end
		return
	end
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
	pcall(aprender)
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

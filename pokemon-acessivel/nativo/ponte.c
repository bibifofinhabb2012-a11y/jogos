#include "ponte.h"

#include <mgba/core/core.h>
#include <mgba/core/serialize.h>
#include <mgba/core/blip_buf.h>
#include <mgba/internal/arm/arm.h>
#include <mgba/internal/gb/gb.h>
#include <mgba/internal/gba/gba.h>
#include <mgba/internal/sm83/sm83.h>
#include <mgba-util/vfs.h>

#include <lua.h>
#include <lauxlib.h>
#include <lualib.h>

#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define LARGURA_MAX 256
#define MAX_GANCHOS 512

static struct mCore* core;
static bool gba;
static lua_State* L;
static int rotina = LUA_NOREF;
static lua_State* co;
static uint32_t tela[LARGURA_MAX * 224];

struct Texto { char* p; size_t n, cap; char* saida; };
static struct Texto falas, sons;
static char erro[1024];

static struct Gancho { uint32_t endereco; int ref; bool escrita; } ganchos[MAX_GANCHOS];
static int n_ganchos;
static uint8_t mapa[8192]; /* filtro rápido: 65536 bits */
static uint32_t auto_teclas;
static int extra_pc;       /* ajuste do r15 durante um gancho de execução (o VBA mostra instrução + 4) */

static void juntar(struct Texto* t, const char* s) {
	size_t l = strlen(s);
	if (t->n + l + 2 > 65536) return;
	if (t->n + l + 2 > t->cap) {
		t->cap = (t->n + l + 2) * 2;
		t->p = realloc(t->p, t->cap);
	}
	for (size_t i = 0; i < l; ++i) t->p[t->n++] = s[i] == '\n' ? ' ' : s[i];
	t->p[t->n++] = '\n';
	t->p[t->n] = 0;
}

static const char* esvaziar(struct Texto* t) {
	free(t->saida);
	t->saida = strdup(t->n ? t->p : "");
	t->n = 0;
	return t->saida;
}

const char* ponte_falas(void) { return esvaziar(&falas); }
const char* ponte_sons(void) { return esvaziar(&sons); }
const char* ponte_erro(void) { return erro; }

static void anotar_erro(const char* onde, const char* msg) {
	snprintf(erro, sizeof(erro), "%s: %s", onde, msg ? msg : "?");
	fprintf(stderr, "%s\n", erro);
}

/* ---- memória ---- */

static uint32_t ler8(uint32_t a) {
	if (gba && (a >> 24) == 4) {
		/* registradores de E/S: DMA e afins são só de escrita no hardware; o VBA deixa ler */
		struct GBA* g = core->board;
		uint32_t o = a & 0xFFFFFF;
		if (o < sizeof(g->memory.io)) return ((uint8_t*) g->memory.io)[o];
		return 0;
	}
	return core->rawRead8(core, a, -1) & 0xFF;
}
static uint32_t ler16(uint32_t a) { return ler8(a) | ler8(a + 1) << 8; }
static uint32_t ler32(uint32_t a) { return ler16(a) | ler16(a + 2) << 16; }

static uint32_t endereco(lua_State* S) { return (uint32_t) (int64_t) luaL_checknumber(S, 1); }

static int l_readbyte(lua_State* S) { lua_pushnumber(S, ler8(endereco(S))); return 1; }
static int l_readbytesigned(lua_State* S) { lua_pushnumber(S, (int8_t) ler8(endereco(S))); return 1; }
static int l_readword(lua_State* S) { lua_pushnumber(S, ler16(endereco(S))); return 1; }
static int l_readdword(lua_State* S) { lua_pushnumber(S, ler32(endereco(S))); return 1; }
static int l_readdwordsigned(lua_State* S) { lua_pushnumber(S, (int32_t) ler32(endereco(S))); return 1; }

static int l_readbyterange(lua_State* S) {
	uint32_t a = endereco(S);
	int n = luaL_checkinteger(S, 2);
	if (n < 0 || n > 0x20000) n = 0;
	lua_createtable(S, n, 0);
	for (int i = 0; i < n; ++i) {
		lua_pushinteger(S, ler8(a + i));
		lua_rawseti(S, -2, i + 1);
	}
	return 1;
}

static uint32_t rom8(uint32_t a) {
	const uint8_t* rom;
	size_t tam;
	if (gba) {
		struct GBA* g = core->board;
		rom = (const uint8_t*) g->memory.rom;
		tam = g->memory.romSize;
		a &= 0x1FFFFFF;
	} else {
		struct GB* g = core->board;
		rom = g->memory.rom;
		tam = g->memory.romSize;
	}
	return a < tam ? rom[a] : 0xFF;
}
static int l_gbromreadbyte(lua_State* S) { lua_pushnumber(S, rom8(endereco(S))); return 1; }
static int l_gbromreadword(lua_State* S) { uint32_t a = endereco(S); lua_pushnumber(S, rom8(a) | rom8(a + 1) << 8); return 1; }

static int l_getregister(lua_State* S) {
	const char* nome = luaL_checkstring(S, 1);
	uint32_t v = 0;
	if (gba) {
		struct ARMCore* cpu = core->cpu;
		if (nome[0] == 'r') {
			int r = atoi(nome + 1) & 15;
			v = cpu->gprs[r];
			if (r == 15) v += extra_pc;
		}
	}
	lua_pushnumber(S, v);
	return 1;
}

/* ---- ganchos ---- */

static void marcar(void) {
	memset(mapa, 0, sizeof(mapa));
	for (int i = 0; i < n_ganchos; ++i) {
		if (ganchos[i].escrita) continue;
		uint32_t k = (ganchos[i].endereco >> (gba ? 1 : 0)) & 0xFFFF;
		mapa[k >> 3] |= 1 << (k & 7);
	}
}

static int registrar(lua_State* S, bool escrita) {
	uint32_t a = endereco(S);
	if (gba && !escrita) a &= ~1u;
	for (int i = 0; i < n_ganchos; ++i) {
		if (ganchos[i].endereco == a && ganchos[i].escrita == escrita) {
			luaL_unref(S, LUA_REGISTRYINDEX, ganchos[i].ref);
			ganchos[i] = ganchos[--n_ganchos];
			break;
		}
	}
	if (lua_isfunction(S, 2) && n_ganchos < MAX_GANCHOS) {
		lua_pushvalue(S, 2);
		ganchos[n_ganchos].ref = luaL_ref(S, LUA_REGISTRYINDEX);
		ganchos[n_ganchos].endereco = a;
		ganchos[n_ganchos].escrita = escrita;
		++n_ganchos;
	}
	marcar();
	return 0;
}
static int l_registerexec(lua_State* S) { return registrar(S, false); }
static int l_registerwrite(lua_State* S) { return registrar(S, true); }

static void disparar(uint32_t a, bool escrita) {
	for (int i = 0; i < n_ganchos; ++i) {
		if (ganchos[i].endereco != a || ganchos[i].escrita != escrita) continue;
		lua_rawgeti(L, LUA_REGISTRYINDEX, ganchos[i].ref);
		if (lua_pcall(L, 0, 0, 0)) {
			anotar_erro("gancho", lua_tostring(L, -1));
			lua_pop(L, 1);
		}
		return;
	}
}

/* gancho de escrita: troca as funções de escrita da CPU do GBA por outras que avisam */
static struct ARMMemory original;

static void avisar_escrita(uint32_t a, uint32_t tam) {
	for (int i = 0; i < n_ganchos; ++i) {
		if (ganchos[i].escrita && ganchos[i].endereco >= a && ganchos[i].endereco < a + tam) {
			disparar(ganchos[i].endereco, true);
			return;
		}
	}
}
static void escreve32(struct ARMCore* cpu, uint32_t a, int32_t v, int* c) {
	original.store32(cpu, a, v, c);
	if ((a >> 24) == 4) avisar_escrita(a, 4);
}
static void escreve16(struct ARMCore* cpu, uint32_t a, int16_t v, int* c) {
	original.store16(cpu, a, v, c);
	if ((a >> 24) == 4) avisar_escrita(a, 2);
}
static uint32_t escreve_varios(struct ARMCore* cpu, uint32_t base, int mask, enum LSMDirection d, int* c) {
	uint32_t r = original.storeMultiple(cpu, base, mask, d, c);
	if ((base >> 24) == 4) {
		uint32_t tam = 4 * __builtin_popcount(mask & 0xFFFF);
		avisar_escrita((d & LSM_D) ? base - tam : base, tam);
	}
	return r;
}

/* ---- saída ---- */

static int l_falar(lua_State* S) {
	const char* s = luaL_checkstring(S, 1);
	if (*s) juntar(&falas, s);
	return 0;
}
static int l_som(lua_State* S) {
	char linha[600];
	snprintf(linha, sizeof(linha), "%s\t%d\t%d", luaL_checkstring(S, 1),
	         (int) luaL_optnumber(S, 2, 0), (int) luaL_optnumber(S, 3, 100));
	juntar(&sons, linha);
	return 0;
}

static int l_teclas(lua_State* S) {
	auto_teclas = luaL_checkinteger(S, 1);
	return 0;
}

static const luaL_Reg memoria[] = {
	{ "readbyte", l_readbyte }, { "readbyteunsigned", l_readbyte }, { "readbytesigned", l_readbytesigned },
	{ "readword", l_readword }, { "readdword", l_readdword }, { "readdwordsigned", l_readdwordsigned },
	{ "readbyterange", l_readbyterange }, { "gbromreadbyte", l_gbromreadbyte },
	{ "gbromreadword", l_gbromreadword }, { "getregister", l_getregister },
	{ "registerexec", l_registerexec }, { "registerwrite", l_registerwrite }, { NULL, NULL }
};

static void retomar(int nargs) {
	int r = lua_resume(co, nargs);
	if (r != LUA_YIELD && r != 0) {
		anotar_erro("script", lua_tostring(co, -1));
		co = NULL;
	} else if (r == 0) {
		co = NULL;
	} else {
		lua_settop(co, 0);
	}
}

/* ---- ciclo ---- */

static void um_quadro(void) {
	uint32_t inicio = core->frameCounter(core);
	if (!n_ganchos) {
		core->runFrame(core);
		return;
	}
	unsigned limite = 2000000;
	while (core->frameCounter(core) == inicio && --limite) {
		uint32_t pc;
		if (gba) {
			struct ARMCore* cpu = core->cpu;
			int tam = cpu->executionMode == MODE_THUMB ? 2 : 4;
			pc = cpu->gprs[ARM_PC] - tam;
			uint32_t k = (pc >> 1) & 0xFFFF;
			if (!cpu->halted && (mapa[k >> 3] & (1 << (k & 7)))) {
				extra_pc = tam;
				disparar(pc, false);
				extra_pc = 0;
			}
		} else {
			struct SM83Core* cpu = core->cpu;
			pc = cpu->pc;
			if (!cpu->halted && (mapa[(pc & 0xFFFF) >> 3] & (1 << (pc & 7)))) disparar(pc, false);
		}
		core->step(core);
	}
}

void ponte_quadro(uint32_t teclas) {
	if (!core) return;
	core->setKeys(core, teclas | auto_teclas);
	um_quadro();
	if (co) retomar(0);
}

void ponte_comando(const char* teclas) {
	if (!L) return;
	lua_getglobal(L, "tecla_do_leitor");
	lua_pushstring(L, teclas);
	if (lua_pcall(L, 1, 0, 0)) {
		anotar_erro("comando", lua_tostring(L, -1));
		lua_pop(L, 1);
	}
}

static void sem_log(struct mLogger* l, int c, enum mLogLevel n, const char* f, va_list a) {
	UNUSED(l); UNUSED(c); UNUSED(n); UNUSED(f); UNUSED(a);
}
static struct mLogger silencio = { .log = sem_log };

bool ponte_abrir(const char* rom, const char* save, const char* dir, const char* shim, const char* dados) {
	ponte_fechar();
	erro[0] = 0;
	mLogSetDefaultLogger(&silencio);
	core = mCoreFind(rom);
	if (!core || !core->init(core)) { anotar_erro("jogo", "não reconheci a ROM"); core = NULL; return false; }
	mCoreInitConfig(core, NULL);
	gba = core->platform(core) == mPLATFORM_GBA;
	core->setVideoBuffer(core, tela, LARGURA_MAX);
	if (!mCoreLoadFile(core, rom)) { anotar_erro("jogo", "não consegui ler a ROM"); ponte_fechar(); return false; }
	struct VFile* sav = VFileOpen(save, O_CREAT | O_RDWR);
	if (sav) core->loadSave(core, sav);
	core->setAudioBufferSize(core, 2048);
	core->reset(core);
	if (gba) {
		struct ARMCore* cpu = core->cpu;
		original = cpu->memory;
		cpu->memory.store32 = escreve32;
		cpu->memory.store16 = escreve16;
		cpu->memory.storeMultiple = escreve_varios;
	}

	if (chdir(dados)) { anotar_erro("pasta", dados); }
	L = luaL_newstate();
	luaL_openlibs(L);
	luaL_register(L, "memory", memoria);
	lua_pushcfunction(L, l_falar); lua_setglobal(L, "ponte_falar");
	lua_pushcfunction(L, l_som); lua_setglobal(L, "ponte_som");
	lua_pushcfunction(L, l_teclas); lua_setglobal(L, "ponte_teclas");
	lua_pushinteger(L, gba ? 0 : 1); lua_setglobal(L, "PONTE_PLATAFORMA");
	lua_pushstring(L, dir); lua_setglobal(L, "PONTE_PASTA");
	if (luaL_dofile(L, shim)) { anotar_erro("vba.lua", lua_tostring(L, -1)); return false; }
	co = lua_newthread(L);
	rotina = luaL_ref(L, LUA_REGISTRYINDEX);
	char principal[1024];
	snprintf(principal, sizeof(principal), "%s/pokemon.lua", dir);
	if (luaL_loadfile(co, principal)) { anotar_erro("script", lua_tostring(co, -1)); co = NULL; return false; }
	retomar(0);
	return co != NULL;
}

void ponte_fechar(void) {
	if (L) { lua_close(L); L = NULL; co = NULL; }
	n_ganchos = 0;
	auto_teclas = 0;
	marcar();
	if (core) {
		mCoreConfigDeinit(&core->config);
		core->deinit(core);
		core = NULL;
	}
}

const uint32_t* ponte_tela(unsigned* largura, unsigned* altura, unsigned* passo) {
	if (core) core->desiredVideoDimensions(core, largura, altura);
	*passo = LARGURA_MAX;
	return tela;
}

int ponte_audio(int16_t* destino, int maximo, int taxa) {
	if (!core) return 0;
	struct blip_t* e = core->getAudioChannel(core, 0);
	struct blip_t* d = core->getAudioChannel(core, 1);
	blip_set_rates(e, core->frequency(core), taxa);
	blip_set_rates(d, core->frequency(core), taxa);
	int n = blip_samples_avail(e);
	if (n > maximo) n = maximo;
	blip_read_samples(e, destino, n, true);
	blip_read_samples(d, destino + 1, n, true);
	return n;
}

bool ponte_estado(const char* caminho, bool gravar) {
	if (!core) return false;
	struct VFile* f = VFileOpen(caminho, gravar ? (O_CREAT | O_TRUNC | O_RDWR) : O_RDONLY);
	if (!f) return false;
	bool ok = gravar ? mCoreSaveStateNamed(core, f, SAVESTATE_ALL) : mCoreLoadStateNamed(core, f, SAVESTATE_ALL);
	f->close(f);
	return ok;
}

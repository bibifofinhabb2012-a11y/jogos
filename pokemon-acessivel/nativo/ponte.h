/* Ponte entre o núcleo do mGBA e os scripts Lua do Pokemon Access (feitos para o VBA-ReRecording). */
#ifndef PONTE_H
#define PONTE_H
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

/* dir: pasta com pokemon.lua; shim: caminho do vba.lua; dados: pasta gravável (nomes, etc.) */
bool ponte_abrir(const char* rom, const char* save, const char* dir, const char* shim, const char* dados);
void ponte_fechar(void);
void ponte_quadro(uint32_t teclas);
void ponte_comando(const char* teclas);          /* ex.: "J shift" */
const char* ponte_falas(void);                   /* falas acumuladas, uma por linha; esvazia */
const char* ponte_sons(void);                    /* "arquivo\tpan\tvolume" por linha; esvazia */
const uint32_t* ponte_tela(unsigned* largura, unsigned* altura, unsigned* passo);
int ponte_audio(int16_t* destino, int maximo_quadros, int taxa);
bool ponte_estado(const char* caminho, bool gravar);
const char* ponte_erro(void);
#endif

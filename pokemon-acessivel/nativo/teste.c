/* Roda um jogo no computador, apertando botões e mostrando o que o script falaria. */
#include "ponte.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

int main(int argc, char** argv) {
	if (argc < 6) return 2;
	if (!ponte_abrir(argv[1], argv[2], argv[3], argv[4], argv[5])) { printf("ERRO %s\n", ponte_erro()); return 1; }
	char linha[256];
	long q = 0, total = 0;
	uint32_t teclas = 0;
	/* comandos pela entrada: "r N" roda N quadros; "k MASCARA"; "c J shift"; "s arq" salva a tela */
	while (fgets(linha, sizeof(linha), stdin)) {
		linha[strcspn(linha, "\n")] = 0;
		if (linha[0] == 'r') {
			int n = atoi(linha + 2);
			for (int i = 0; i < n; ++i, ++q) {
				ponte_quadro(teclas);
				int16_t a[8192];
				total += ponte_audio(a, 4096, 44100);
				const char* f = ponte_falas();
				if (*f) printf("[%ld] FALA %s", q, f);
				const char* s = ponte_sons();
				if (*s && argc > 6) printf("[%ld] SOM %s", q, s);
			}
		} else if (linha[0] == 'k') {
			teclas = strtoul(linha + 2, NULL, 0);
		} else if (linha[0] == 'c') {
			ponte_comando(linha + 2);
		} else if (linha[0] == 'e' || linha[0] == 'l') {
			printf("estado %c %d\n", linha[0], ponte_estado(linha + 2, linha[0] == 'e'));
		} else if (linha[0] == 'a') {
			printf("amostras por quadro %.1f\n", (double) total / q);
		} else if (linha[0] == 's') {
			unsigned w, h, p;
			const uint32_t* t = ponte_tela(&w, &h, &p);
			FILE* f = fopen(linha + 2, "wb");
			fprintf(f, "P6 %u %u 255\n", w, h);
			for (unsigned y = 0; y < h; ++y)
				for (unsigned x = 0; x < w; ++x) fwrite(&t[y * p + x], 1, 3, f);
			fclose(f);
		}
	}
	if (*ponte_erro()) printf("ERRO %s\n", ponte_erro());
	ponte_fechar();
	return 0;
}

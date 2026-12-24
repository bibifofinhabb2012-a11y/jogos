# Rádio Acessível — anotações

## Resumo
Duas famílias: clássica (9600, 128 canais de 16 bytes, grava só blocos mudados de canais, nomes e limites) e nova (115200, embaralhada, grava a memória inteira como o CHIRP; do app só entram os canais, o resto vai como está no rádio).

## Armadilhas
- Na memória o tom de ouvir (rx) vem ANTES do tom de transmitir.
- Bit de largura: no clássico ligado = larga; nos novos ligado = estreita.
- Canal clássico conta a partir de 0; nos novos, a partir de 1.
- UV-5RM Plus usa outra chave: no modo automático o app recusa e pede para escolher o modelo.
- Modo automático demora uns 15 segundos a mais em modelo novo (tenta o clássico primeiro).
- Desbloqueio só mexe nos limites do clássico; modelos novos não têm isso no app.

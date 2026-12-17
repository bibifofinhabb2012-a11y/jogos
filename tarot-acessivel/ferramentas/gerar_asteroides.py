#!/usr/bin/env python3
"""Gera web/mapa-asteroides.js: longitude eclíptica aparente (da data) de Quíron, Ceres, Palas, Juno e Vesta,
de 1899-12-01 a 2100-12-xx, a cada 15 dias, vista da Terra (JPL Horizons, quantidade 31).
Uso: python3 ferramentas/gerar_asteroides.py   (precisa de rede para ssd.jpl.nasa.gov)."""
import re, subprocess, urllib.parse, os
CORPOS = [('quiron', 2060), ('ceres', 1), ('palas', 2), ('juno', 3), ('vesta', 4)]
def baixar(n):
    q = {'format': 'text', 'COMMAND': f"'{n};'", 'OBJ_DATA': "'NO'", 'MAKE_EPHEM': "'YES'", 'EPHEM_TYPE': "'OBSERVER'",
         'CENTER': "'500@399'", 'START_TIME': "'1899-12-01'", 'STOP_TIME': "'2101-01-02'", 'STEP_SIZE': "'15d'",
         'QUANTITIES': "'31'", 'CSV_FORMAT': "'YES'"}
    url = 'https://ssd.jpl.nasa.gov/api/horizons.api?' + urllib.parse.urlencode(q)
    t = subprocess.run(['curl', '-s', '-m', '180', url], capture_output=True, text=True, check=True).stdout
    corpo = t.split('$$SOE')[1].split('$$EOE')[0]
    return [float(l.split(',')[3]) for l in corpo.strip().splitlines()]
b36 = lambda v: ''.join('0123456789abcdefghijklmnopqrstuvwxyz'[(v // 36 ** k) % 36] for k in (2, 1, 0))
saida = ['// Gerado por ferramentas/gerar_asteroides.py (JPL Horizons). Não edite à mão.',
         '// Longitude eclíptica aparente (graus) a cada 15 dias, de 01/12/1899 a 2101, em centésimos de grau (3 caracteres base 36 cada).',
         "'use strict';", 'const MPA_INI = Date.UTC(1899, 11, 1);', 'const MPA_PASSO = 15 * 86400000;', 'const MPA_DADOS = {']
for nome, n in CORPOS:
    v = baixar(n)
    saida.append(f"  {nome}: '" + ''.join(b36(int(round(x * 100)) % 36000) for x in v) + "',")
    print(nome, len(v))
saida.append('};')
open(os.path.join(os.path.dirname(__file__), '..', 'web', 'mapa-asteroides.js'), 'w').write('\n'.join(saida) + '\n')

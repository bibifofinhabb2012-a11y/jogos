"""Junta web/ num arquivo só, para abrir no Edge ou no Chrome do computador. Uso: python3 gerar_pc.py"""
import pathlib, re

raiz = pathlib.Path(__file__).resolve().parent.parent
web = raiz / 'web'
h = (web / 'index.html').read_text(encoding='utf-8')
h = h.replace('<link rel="stylesheet" href="estilo.css">', '<style>\n' + (web / 'estilo.css').read_text(encoding='utf-8') + '</style>')
h = re.sub(r'<script src="([^"]+)"></script>', lambda m: '<script>\n' + (web / m.group(1)).read_text(encoding='utf-8') + '</script>', h)
h = h.replace('<head>', '<head>\n<!-- Gerado por ferramentas/gerar_pc.py. Licença GPL v3; protocolo portado do CHIRP. -->', 1)
(raiz / 'radio-acessivel-pc.html').write_text(h, encoding='utf-8')
print('radio-acessivel-pc.html')

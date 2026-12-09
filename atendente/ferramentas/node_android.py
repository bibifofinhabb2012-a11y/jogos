"""Monta o Node.js para Android (arm64) dentro do app, a partir dos pacotes do Termux.

O Termux compila o Node.js para o Android (biblioteca C do Android, a bionic). Aqui baixamos o pacote nodejs-lts
e as dependências dele, e copiamos para app/src/main/jniLibs/arm64-v8a:
  - o programa node vira libnode.so (o Android só extrai e deixa executar arquivos lib*.so da pasta de bibliotecas);
  - cada biblioteca vai com o nome que o node procura; se o nome não terminar em .so (libicuuc.so.76),
    ganha .so no fim (libicuuc.so.76.so). No celular, o app cria um atalho com o nome certo (Node.java).
Também copia os certificados de raiz (cacert.pem) para os assets, para o HTTPS do WhatsApp.

Uso: python3 node_android.py app/src/main
Roda no GitHub Actions (a rede da sessão do Claude não alcança o packages.termux.dev).
"""
import gzip, io, os, re, shutil, subprocess, sys, tarfile, urllib.request

ESPELHOS = [
    'https://packages.termux.dev/apt/termux-main',
    'https://packages-cf.termux.dev/apt/termux-main',
    'https://grimler.se/termux/termux-main',
]
ARQ = 'aarch64'
PACOTE = os.environ.get('NODE_PACOTE', 'nodejs-lts')
PREFIXO = 'data/data/com.termux/files/usr/'
# bibliotecas que o próprio Android tem (as públicas do NDK)
SISTEMA = {'libc.so', 'libm.so', 'libdl.so', 'liblog.so', 'libandroid.so', 'libz.so', 'libstdc++.so',
           'libjnigraphics.so', 'libEGL.so', 'libGLESv2.so', 'libGLESv3.so', 'libOpenSLES.so', 'libmediandk.so',
           'libvulkan.so', 'libnativewindow.so', 'libsync.so', 'libaaudio.so', 'libamidi.so', 'libbinder_ndk.so'}


def baixar(url):
    for tentativa in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'curl/8'}), timeout=120) as r:
                return r.read()
        except Exception as e:  # noqa: BLE001
            print(f'  falhou ({e}); tentando de novo', flush=True)
    raise SystemExit(f'Não consegui baixar {url}')


def indice():
    for base in ESPELHOS:
        try:
            dados = baixar(f'{base}/dists/stable/main/binary-{ARQ}/Packages.gz')
            return base, gzip.decompress(dados).decode('utf-8', 'replace')
        except SystemExit:
            continue
    raise SystemExit('Nenhum espelho do Termux respondeu.')


def ler_indice(texto):
    pacotes = {}
    for bloco in texto.split('\n\n'):
        campos = {}
        chave = None
        for linha in bloco.splitlines():
            if linha.startswith(' ') and chave:
                campos[chave] += '\n' + linha.strip()
            elif ':' in linha:
                chave, valor = linha.split(':', 1)
                campos[chave] = valor.strip()
        if 'Package' in campos:
            pacotes[campos['Package']] = campos
        for p in campos.get('Provides', '').split(','):
            p = re.sub(r'\(.*?\)', '', p).strip()
            if p and p not in pacotes:
                pacotes[p] = campos
    return pacotes


def dependencias(pacotes, nome):
    vistos, fila = [], [nome]
    while fila:
        n = fila.pop(0)
        if n in vistos or n not in pacotes:
            continue
        vistos.append(n)
        for d in pacotes[n].get('Depends', '').split(','):
            d = re.sub(r'\(.*?\)', '', d.split('|')[0]).strip()
            if d:
                fila.append(d)
    return vistos


def membros_do_deb(conteudo):
    """O .deb é um arquivo ar com data.tar.xz (ou .gz, .zst) dentro."""
    if not conteudo.startswith(b'!<arch>\n'):
        raise SystemExit('Pacote .deb estranho.')
    pos = 8
    while pos < len(conteudo):
        cab = conteudo[pos:pos + 60]
        nome = cab[:16].decode().strip().rstrip('/')
        tam = int(cab[48:58].decode().strip())
        dados = conteudo[pos + 60:pos + 60 + tam]
        pos += 60 + tam + (tam % 2)
        if nome.startswith('data.tar'):
            if nome.endswith('.zst'):
                dados = subprocess.run(['zstd', '-dc'], input=dados, capture_output=True, check=True).stdout
                return tarfile.open(fileobj=io.BytesIO(dados), mode='r:')
            return tarfile.open(fileobj=io.BytesIO(dados), mode='r:*')
    raise SystemExit('O .deb não tem data.tar.')


def needed(caminho):
    saida = subprocess.run(['readelf', '-d', caminho], capture_output=True, text=True, check=True).stdout
    return re.findall(r'\(NEEDED\).*?\[(.+?)\]', saida)


def main():
    destino = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main'
    libs = os.path.join(destino, 'jniLibs', 'arm64-v8a')
    assets = os.path.join(destino, 'assets')
    tmp = os.path.join(os.environ.get('RUNNER_TEMP', '/tmp'), 'termux-usr')
    shutil.rmtree(libs, ignore_errors=True)
    shutil.rmtree(tmp, ignore_errors=True)
    os.makedirs(libs)
    os.makedirs(assets, exist_ok=True)

    base, texto = indice()
    pacotes = ler_indice(texto)
    if PACOTE not in pacotes:
        raise SystemExit(f'O pacote {PACOTE} não está no Termux.')
    lista = dependencias(pacotes, PACOTE) + dependencias(pacotes, 'ca-certificates')
    lista = list(dict.fromkeys(lista))
    print('Pacotes:', ', '.join(f"{p} {pacotes[p].get('Version', '')}" for p in lista), flush=True)

    # extrai tudo (com os atalhos) numa pasta, como se fosse o $PREFIX do Termux
    for p in lista:
        tar = membros_do_deb(baixar(f"{base}/{pacotes[p]['Filename']}"))
        for m in tar.getmembers():
            nome = m.name[2:] if m.name.startswith('./') else m.name
            if not nome.startswith(PREFIXO):
                continue
            m.name = nome[len(PREFIXO):]
            if not m.name or m.name.startswith('/') or '..' in m.name.split('/'):
                continue
            if m.issym() and (m.linkname.startswith('/') or '..' in m.linkname.split('/')):
                continue
            tar.extract(m, tmp, filter='data') if sys.version_info >= (3, 12) else tar.extract(m, tmp)

    node = os.path.join(tmp, 'bin', 'node')
    if not os.path.isfile(node):
        raise SystemExit('O pacote não trouxe o bin/node.')
    shutil.copyfile(os.path.realpath(node), os.path.join(libs, 'libnode.so'))
    with open(os.path.join(assets, 'node.txt'), 'w') as f:
        f.write(pacotes[PACOTE].get('Version', '?'))

    # as bibliotecas que o node precisa, e as que elas precisam
    feitas, fila, faltam = set(), list(needed(node)), []
    while fila:
        n = fila.pop(0)
        if n in feitas or n in SISTEMA:
            continue
        feitas.add(n)
        origem = os.path.join(tmp, 'lib', n)
        if not os.path.exists(origem):
            faltam.append(n)
            continue
        real = os.path.realpath(origem)
        nome_apk = n if n.endswith('.so') else n + '.so'
        shutil.copyfile(real, os.path.join(libs, nome_apk))
        fila.extend(needed(real))
    if faltam:
        raise SystemExit('Bibliotecas que não achei nos pacotes: ' + ', '.join(faltam))

    cert = None
    for c in ('etc/tls/cert.pem', 'etc/tls/certs/ca-certificates.crt'):
        if os.path.isfile(os.path.join(tmp, c)):
            cert = os.path.join(tmp, c)
            break
    if not cert:
        raise SystemExit('Não achei os certificados de raiz.')
    shutil.copyfile(os.path.realpath(cert), os.path.join(assets, 'cacert.pem'))

    print('Node:', pacotes[PACOTE].get('Version'))
    for f in sorted(os.listdir(libs)):
        print(f'  {f}: {os.path.getsize(os.path.join(libs, f)) // 1024} KB')


if __name__ == '__main__':
    main()

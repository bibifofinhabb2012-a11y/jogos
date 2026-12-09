"""Cria a chave de assinatura do APK a partir de uma frase secreta.

A mesma frase gera sempre a mesma chave, então cada versão nova instala por cima da anterior
sem apagar nada. A frase fica só no segredo VOZ_FRASE (o mesmo do Voz Inteira) do GitHub; a chave nunca entra no repositório.

Uso: VOZ_FRASE='...' python3 chave_assinatura.py saida.p12 senha
O sorteio dos primos é feito aqui mesmo (não depende de como uma biblioteca sorteia),
para a chave não mudar se as bibliotecas mudarem.
"""
import datetime, hashlib, hmac, os, sys

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from cryptography.hazmat.primitives.serialization import pkcs12
from cryptography.x509.oid import NameOID


class Sorteio:
    """Sequência de bytes determinística (HMAC-SHA256 em modo contador)."""
    def __init__(self, semente):
        self.semente, self.n = semente, 0

    def bytes(self, k):
        saida = b''
        while len(saida) < k:
            self.n += 1
            saida += hmac.new(self.semente, self.n.to_bytes(8, 'big'), hashlib.sha256).digest()
        return saida[:k]

    def inteiro(self, bits):
        return int.from_bytes(self.bytes(bits // 8), 'big')


PEQUENOS = [p for p in range(3, 2000) if all(p % d for d in range(2, int(p ** 0.5) + 1))]


def primo_provavel(n, s):
    if any(n % p == 0 for p in PEQUENOS):
        return False
    d, r = n - 1, 0
    while d % 2 == 0:
        d //= 2; r += 1
    for _ in range(40):
        a = 2 + s.inteiro(1024) % (n - 3)
        x = pow(a, d, n)
        if x in (1, n - 1):
            continue
        for _ in range(r - 1):
            x = pow(x, 2, n)
            if x == n - 1:
                break
        else:
            return False
    return True


def primo(s, e):
    while True:
        n = s.inteiro(1024) | (3 << 1022) | 1  # 1024 bits, os dois de cima ligados
        if n % e != 1 and primo_provavel(n, s):
            return n


def chave(frase):
    semente = hashlib.scrypt(frase.encode('utf-8'), salt=b'estudio-subliminal-assinatura-1', n=2 ** 15, r=8, p=1, maxmem=64 * 1024 * 1024, dklen=32)
    s, e = Sorteio(semente), 65537
    p = primo(s, e)
    q = primo(s, e)
    while q == p:
        q = primo(s, e)
    if p < q:
        p, q = q, p
    n, phi = p * q, (p - 1) * (q - 1)
    d = pow(e, -1, phi)
    numeros = rsa.RSAPrivateNumbers(p, q, d, d % (p - 1), d % (q - 1), pow(q, -1, p), rsa.RSAPublicNumbers(e, n))
    return numeros.private_key()


def certificado(k):
    nome = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, 'Estudio Subliminal')])
    return (x509.CertificateBuilder()
            .subject_name(nome).issuer_name(nome).public_key(k.public_key())
            .serial_number(1)
            .not_valid_before(datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc))
            .not_valid_after(datetime.datetime(2125, 12, 31, tzinfo=datetime.timezone.utc))
            .sign(k, hashes.SHA256()))


def main():
    frase = os.environ.get('VOZ_FRASE', '')
    if len(frase) < 20:
        sys.exit('A frase (segredo VOZ_FRASE (o mesmo do Voz Inteira)) precisa ter pelo menos 20 caracteres.')
    saida, senha = sys.argv[1], sys.argv[2].encode()
    k = chave(frase)
    c = certificado(k)
    # confere que a assinatura do certificado vale (a chave montada está certa)
    k.public_key().verify(c.signature, c.tbs_certificate_bytes, padding.PKCS1v15(), hashes.SHA256())
    with open(saida, 'wb') as f:
        f.write(pkcs12.serialize_key_and_certificates(b'estudio', k, c, None, serialization.BestAvailableEncryption(senha)))
    print('Chave pronta. Impressão digital SHA-256 do certificado:', c.fingerprint(hashes.SHA256()).hex())


if __name__ == '__main__':
    main()

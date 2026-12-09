"""Assina o programa do bot (programa.zip) para o app aceitar a atualização sem APK novo.

A chave sai da frase secreta VOZ_FRASE (a mesma frase sempre dá a mesma chave) e nunca entra no repositório.
O app leva só a parte pública (assets/programa-chave.pem); um programa que não foi assinado com a frase é recusado.

Uso:
  VOZ_FRASE='...' python3 chave_programa.py publica saida.pem
  VOZ_FRASE='...' python3 chave_programa.py assinar programa.zip   (escreve a assinatura em base64 na saída)
"""
import base64, hashlib, os, sys

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

# ordem da curva P-256
N = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551


def chave():
    frase = os.environ.get('VOZ_FRASE', '')
    if not frase:
        sys.exit('Falta a variável VOZ_FRASE.')
    semente = hashlib.scrypt(frase.encode('utf-8'), salt=b'atendente-programa-1', n=2 ** 15, r=8, p=1, maxmem=64 * 1024 * 1024, dklen=48)
    return ec.derive_private_key(int.from_bytes(semente, 'big') % (N - 1) + 1, ec.SECP256R1())


if __name__ == '__main__':
    if len(sys.argv) != 3 or sys.argv[1] not in ('publica', 'assinar'):
        sys.exit(__doc__)
    k = chave()
    if sys.argv[1] == 'publica':
        pem = k.public_key().public_bytes(serialization.Encoding.PEM, serialization.PublicFormat.SubjectPublicKeyInfo)
        open(sys.argv[2], 'wb').write(pem)
        der = k.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
        print('Impressão digital SHA-256 da chave do programa:', hashlib.sha256(der).hexdigest())
    else:
        dados = open(sys.argv[2], 'rb').read()
        print(base64.b64encode(k.sign(dados, ec.ECDSA(hashes.SHA256()))).decode())

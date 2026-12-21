# Vozes Coisas de Cego 1.2 (referência)

Cópia para estudo, com autorização do dono do projeto. Código original em Kotlin de Michel Henrique da Silva (repositório MHS-Softwares/Vozes-Coisas-de-Cego, versão 1.2), licença MIT (`fonte-original/LICENSE`).

- `fonte-original/`: o código do autor.
- `apk/`: o APK 1.2 dividido em duas partes de 52 MB (o GitHub recusa arquivo acima de 100 MB). `bash apk/juntar.sh`, ou `juntar.ps1` no Windows, junta e confere o hash.

Atenção ao que vai dentro do APK: o modelo de voz (Phonon 40M, da Gradium) é CC BY-NC 4.0, só para uso não comercial; as cinco vozes são clones de pessoas reais, feitos com a gravação delas, e não podem ser usadas para se passar por elas nem para enganar alguém; as libs nativas vieram de outro app, sem licença própria publicada. Detalhes em `fonte-original/THIRD_PARTY.md`. Não compilar nem publicar como app do repositório.

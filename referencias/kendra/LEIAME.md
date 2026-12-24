# Kendra 1.3

Ajustes por voz (timbre, temperatura, semente) e as vozes Roco e Jasmine. Aqui fica só o código das mudanças.

Ordem para montar: `../vozes-coisas-de-cego/fonte-original`, depois `sabrina.patch` e `kendra.patch` (repositório privado `elliphas/apps`, `referencias/vozes-coisas-de-cego-sabrina/mudancas/`), depois `kendra-1.3.patch`.

Fora do git: chave de assinatura (com o Wil), `assets/model` (do Kendra 1.1 publicado, mais os cartões novos), `assets/model-pt` (`phonon40pt` do `orfeu-phonon.apk`) e as `libptts_ffi*.so` (do Kendra 1.1). Compilar com `LC_ALL=C.UTF-8`, por causa do nome com acento.

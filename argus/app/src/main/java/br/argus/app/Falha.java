package br.argus.app;

/** Motivo em português, pronto para mostrar ou mandar ao PC. */
final class Falha extends Exception {
    Falha(String motivo) { super(motivo); }
}

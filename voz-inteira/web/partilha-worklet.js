// Toca o som compartilhado (vindo do Android em pedaços de 40 ms) dentro da mistura que vai para a ligação.
// Guarda uns pedaços antes de começar, para engolir as pequenas demoras de entrega.
class Partilha extends AudioWorkletProcessor {
  constructor() {
    super();
    this.fila = []; this.atual = null; this.pos = 0; this.enchendo = true;
    this.port.onmessage = e => {
      this.fila.push(e.data);
      // atraso máximo de uns 400 ms: se acumular, joga fora o mais velho
      if (this.fila.length > 10) this.fila.splice(0, this.fila.length - 4);
    };
  }
  process(_, saidas) {
    const esq = saidas[0][0], dir = saidas[0][1] || saidas[0][0];
    if (this.enchendo) {
      if (this.fila.length < 3) { esq.fill(0); dir.fill(0); return true; }
      this.enchendo = false;
    }
    for (let i = 0; i < esq.length; i++) {
      if (!this.atual || this.pos >= this.atual.length / 2) {
        this.atual = this.fila.shift(); this.pos = 0;
        if (!this.atual) { this.enchendo = true; esq.fill(0, i); dir.fill(0, i); return true; }
      }
      esq[i] = this.atual[this.pos * 2]; dir[i] = this.atual[this.pos * 2 + 1];
      this.pos++;
    }
    return true;
  }
}
registerProcessor('partilha', Partilha);

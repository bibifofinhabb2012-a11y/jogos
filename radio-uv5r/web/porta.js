// Quem fala com o cabo: no Android, a ponte "Cabo" do app; no computador, o Web Serial do Edge ou do Chrome.
(function () {
  'use strict';

  const b64 = (u) => btoa(String.fromCharCode.apply(null, u));
  const deB64 = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));

  // ---- Android: cada pedido volta por window.caboVolta(id, ok, dado)
  const pendentes = new Map();
  let seq = 0;
  window.caboVolta = (id, ok, dado) => {
    const p = pendentes.get(id);
    if (!p) return;
    pendentes.delete(id);
    if (ok) p.certo(dado); else p.errado(new Radio.ErroRadio(dado));
  };
  const pedir = (acao, args) => new Promise((certo, errado) => {
    const id = 'c' + (++seq);
    pendentes.set(id, { certo, errado });
    window.Cabo.pedir(id, acao, JSON.stringify(args || {}));
  });
  const android = {
    escolher: async () => {},
    abrir: (baud) => pedir('abrir', { baud }),
    escrever: (u) => pedir('escrever', { d: b64(u) }),
    ler: async (n, ms) => deB64(await pedir('ler', { n, ms })),
    limpar: () => pedir('limpar'),
    fechar: () => pedir('fechar'),
  };

  // ---- computador
  let porta = null, leitor = null, escritor = null, fila = [], avisar = null, laco = null;
  // porta de Bluetooth ou da placa-mãe não tem fabricante USB: o rádio nunca responderia por ela
  const ehUsb = (p) => !p.getInfo || p.getInfo().usbVendorId !== undefined;
  const CHIPS = { 0x1a86: 'CH340', 0x067b: 'Prolific', 0x0403: 'FTDI', 0x10c4: 'CP210x' };
  const esquecer = async () => {
    const p = porta;
    porta = null;
    if (p && p.forget) { try { await p.forget(); } catch (e) { /* navegador antigo */ } }
  };
  const serial = {
    nome: () => {
      const id = porta && porta.getInfo && porta.getInfo().usbVendorId;
      return id === undefined || id === null ? '' : 'cabo USB' + (CHIPS[id] ? ' ' + CHIPS[id] : '');
    },
    trocar: async () => { await esquecer(); await serial.escolher(); },
    // precisa ser chamado dentro de um clique: o navegador mostra a lista de portas
    escolher: async () => {
      if (!navigator.serial) throw new Radio.ErroRadio('Este navegador não fala com o cabo. Abra esta página no Edge ou no Chrome do computador.');
      if (porta) return;
      const salvas = (await navigator.serial.getPorts()).filter(ehUsb);
      if (salvas.length === 1) { porta = salvas[0]; return; }
      try { porta = await navigator.serial.requestPort(); }
      catch (e) { throw new Radio.ErroRadio('Nenhuma porta escolhida. Se a lista veio vazia, falta o driver do cabo no Windows.'); }
      if (!ehUsb(porta)) {
        await esquecer();
        throw new Radio.ErroRadio('Essa porta não é um cabo USB, então o rádio não está nela. Ligue o cabo no computador, leia de novo e escolha a porta que tem USB no nome. Se não houver nenhuma, falta o driver do cabo no Windows.');
      }
    },
    abrir: async (baud) => {
      try { await porta.open({ baudRate: baud, bufferSize: 4096 }); }
      catch (e) { porta = null; throw new Radio.ErroRadio('Não consegui abrir a porta. Motivo provável: outro programa (o CHIRP, por exemplo) está usando o cabo. ' + e.message); }
      await porta.setSignals({ dataTerminalReady: true, requestToSend: true });
      fila = [];
      escritor = porta.writable.getWriter();
      leitor = porta.readable.getReader();
      laco = (async () => {
        try {
          for (;;) {
            const { value, done } = await leitor.read();
            if (done) break;
            for (const b of value) fila.push(b);
            if (avisar) avisar();
          }
        } catch (e) { /* cabo saiu: o próximo ler devolve vazio */ }
      })();
    },
    escrever: (u) => escritor.write(u),
    ler: async (n, ms) => {
      const fim = Date.now() + ms;
      while (fila.length < n && Date.now() < fim) {
        await new Promise((r) => { const t = setTimeout(r, Math.max(1, fim - Date.now())); avisar = () => { clearTimeout(t); r(); }; });
        avisar = null;
      }
      return Uint8Array.from(fila.splice(0, n));
    },
    limpar: async () => { fila = []; },
    fechar: async () => {
      if (!leitor) return;
      try { await leitor.cancel(); await laco; leitor.releaseLock(); escritor.releaseLock(); await porta.close(); }
      catch (e) { porta = null; }
      leitor = escritor = null;
    },
  };

  window.Porta = window.Cabo ? android : serial;
})();

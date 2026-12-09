// O celular como baralho pelo Wi-Fi, igual ao main.js do Electron: o celular acha o computador pela porta 47831
// (UDP, "ANIMA-BUSCA 1" → "ANIMA-AQUI 1 porta nome") e conecta na 47830 (TCP, uma linha por mensagem).
// Primeira linha do celular: "ANIMA 1 <hash do código> nome" → "ANIMA-OK 1 nome" ou "ANIMA-NAO codigo".

use std::io::{BufRead, BufReader, Read, Write};
use std::net::{Shutdown, TcpListener, TcpStream, UdpSocket};
use std::sync::atomic::{AtomicU16, AtomicU64, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::thread;
use std::time::Duration;

pub type Evento = Arc<dyn Fn(&str, &str) + Send + Sync>;

struct Estado {
    hash: Mutex<String>,
    celular: Mutex<Option<(u64, TcpStream)>>,
    porta: AtomicU16,
    proximo: AtomicU64,
    nome: String,
    evento: Evento,
}
static E: OnceLock<Estado> = OnceLock::new();

pub fn nome_do_computador() -> String {
    std::env::var("COMPUTERNAME").or_else(|_| std::env::var("HOSTNAME")).unwrap_or_else(|_| "computador".into())
}

pub fn ligar(evento: Evento) {
    let _ = E.set(Estado {
        hash: Mutex::new(String::new()),
        celular: Mutex::new(None),
        porta: AtomicU16::new(47830),
        proximo: AtomicU64::new(1),
        nome: nome_do_computador(),
        evento,
    });
    let mut ouvinte = None;
    for k in 0..6u16 {
        if let Ok(l) = TcpListener::bind(("0.0.0.0", 47830 + k)) {
            E.get().unwrap().porta.store(47830 + k, Ordering::SeqCst);
            ouvinte = Some(l);
            break;
        }
    }
    if let Some(l) = ouvinte {
        thread::spawn(move || {
            for s in l.incoming().flatten() {
                thread::spawn(move || atender(s));
            }
        });
    }
    thread::spawn(|| {
        let sock = match UdpSocket::bind(("0.0.0.0", 47831)) {
            Ok(s) => s,
            Err(_) => return,
        };
        let mut buf = [0u8; 512];
        loop {
            let (n, de) = match sock.recv_from(&mut buf) {
                Ok(x) => x,
                Err(_) => {
                    thread::sleep(Duration::from_millis(200));
                    continue;
                }
            };
            let e = E.get().unwrap();
            if !buf[..n].starts_with(b"ANIMA-BUSCA 1") || e.hash.lock().unwrap().is_empty() {
                continue;
            }
            let r = format!("ANIMA-AQUI 1 {} {}", e.porta.load(Ordering::SeqCst), e.nome);
            let _ = sock.send_to(r.as_bytes(), de);
        }
    });
}

fn atender(s: TcpStream) {
    let e = E.get().unwrap();
    let _ = s.set_nodelay(true);
    let _ = s.set_read_timeout(Some(Duration::from_secs(60)));
    let _ = s.set_write_timeout(Some(Duration::from_secs(10)));
    let mut escrever = match s.try_clone() {
        Ok(x) => x,
        Err(_) => return,
    };
    let mut ler = BufReader::new(s);
    let mut meu: Option<u64> = None;
    loop {
        let mut b = Vec::new();
        match (&mut ler).take((8 << 20) + 1).read_until(b'\n', &mut b) {
            Ok(0) | Err(_) => break,
            Ok(_) => {}
        }
        if b.len() > 8 << 20 {
            break;
        }
        let linha = String::from_utf8_lossy(&b).trim_end_matches(['\n', '\r']).to_string();
        if meu.is_none() {
            let t = linha.trim();
            let resto = match t.strip_prefix("ANIMA 1 ") {
                Some(r) => r,
                None => break,
            };
            let (hash, _nome) = resto.split_once(' ').unwrap_or((resto, ""));
            if hash.is_empty() || !hash.bytes().all(|c| c.is_ascii_hexdigit()) {
                break;
            }
            let certo = e.hash.lock().unwrap().clone();
            if certo.is_empty() || certo != hash {
                let _ = escrever.write_all(b"ANIMA-NAO codigo\n");
                let _ = escrever.shutdown(Shutdown::Write);
                break;
            }
            let id = e.proximo.fetch_add(1, Ordering::SeqCst);
            {
                let mut c = e.celular.lock().unwrap();
                if let Some((_, velho)) = c.take() {
                    let _ = velho.shutdown(Shutdown::Both);
                }
                *c = escrever.try_clone().ok().map(|x| (id, x));
            }
            meu = Some(id);
            let _ = escrever.write_all(format!("ANIMA-OK 1 {}\n", e.nome).as_bytes());
            continue;
        }
        let atual = e.celular.lock().unwrap().as_ref().map(|(i, _)| *i);
        if atual == meu && !linha.is_empty() {
            (e.evento)("remoto:linha", &linha);
        }
    }
    let _ = escrever.shutdown(Shutdown::Both);
    if let Some(id) = meu {
        let mut c = e.celular.lock().unwrap();
        if c.as_ref().map(|(i, _)| *i) == Some(id) {
            *c = None;
            drop(c);
            (e.evento)("remoto:caiu", "A conexão pelo Wi-Fi caiu.");
        }
    }
}

pub fn codigo(h: &str) {
    if let Some(e) = E.get() {
        *e.hash.lock().unwrap() = h.to_string();
    }
}
pub fn mandar(linha: &str) {
    if let Some(e) = E.get() {
        let mut c = e.celular.lock().unwrap();
        if let Some((_, s)) = c.as_mut() {
            let l = linha.replace('\n', " ") + "\n";
            if s.write_all(l.as_bytes()).is_err() {
                let _ = s.shutdown(Shutdown::Both);
            }
        }
    }
}
pub fn desligar() {
    if let Some(e) = E.get() {
        if let Some((_, s)) = e.celular.lock().unwrap().take() {
            let _ = s.shutdown(Shutdown::Both);
        }
    }
}

#[path = "../../src-tauri/src/ops.rs"]
mod ops;
#[path = "../../src-tauri/src/wifi.rs"]
mod wifi;

use serde_json::{json, Value};
use std::path::PathBuf;
use std::sync::{Arc, Mutex};

static EVENTOS: Mutex<Vec<String>> = Mutex::new(Vec::new());
static ESCOLHA: Mutex<Vec<String>> = Mutex::new(Vec::new());
static IPC: Mutex<Vec<String>> = Mutex::new(Vec::new());

struct Lado {
    base: PathBuf,
}
impl ops::Lado for Lado {
    fn ipc(&self, c: &str, a: &[Value]) -> Result<Value, String> {
        IPC.lock().unwrap().push(json!([c, a]).to_string());
        let s = |i: usize| a.get(i).and_then(|v| v.as_str()).unwrap_or("").to_string();
        let b = |n: &str| ops::barras(&self.base.join(n));
        Ok(match c {
            "pc:inicio" => json!({"dados": b("dados"), "temp": b("temp"), "saida": b("saida"), "imagens": b("imagens"), "versao": "1.27.7", "empacotado": false, "plataforma": "linux", "nome": "teste", "json": "anima-pc-tauri.json", "tauri": true}),
            "pc:leitor" => json!(true),
            "pc:falar" => json!(false),
            "pc:escolher" => json!(ESCOLHA.lock().unwrap().clone()),
            "remoto:codigo" => { wifi::codigo(&s(0)); Value::Null }
            "remoto:mandar" => { wifi::mandar(&s(0)); Value::Null }
            "remoto:desligar" => { wifi::desligar(); Value::Null }
            _ => Value::Null,
        })
    }
    fn rodar(&self, js: &str) {
        EVENTOS.lock().unwrap().push(js.to_string());
    }
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let base = PathBuf::from(&args[1]);
    let web = PathBuf::from(&args[2]);
    let pdfjs = PathBuf::from(&args[3]);
    let porta: u16 = args.get(4).and_then(|p| p.parse().ok()).unwrap_or(8790);
    let lado = Arc::new(Lado { base: base.clone() });
    wifi::ligar(Arc::new(|c, l| EVENTOS.lock().unwrap().push(format!("window.__pcEvento&&window.__pcEvento({},{})", json!(c), json!(l)))));
    let srv = tiny_http::Server::http(("127.0.0.1", porta)).unwrap();
    for mut req in srv.incoming_requests() {
        let lado = lado.clone();
        let (web, pdfjs, dados) = (web.clone(), pdfjs.clone(), base.join("dados"));
        let atender = move || {
            let url = req.url().split('?').next().unwrap_or("/").to_string();
            if std::env::var("TESTE_LOG").is_ok() { eprintln!("<- {}", url); }
            let mut corpo = vec![];
            let _ = req.as_reader().read_to_end(&mut corpo);
            let (status, tipo, b): (u16, String, Vec<u8>) = if let Some(op) = url.strip_prefix("/__op/") {
                let r = ops::tratar(op, &corpo, &*lado);
                (r.status, r.tipo.into(), r.corpo)
            } else if url == "/__teste/eventos" {
                (200, "application/json".into(), json!(std::mem::take(&mut *EVENTOS.lock().unwrap())).to_string().into_bytes())
            } else if url == "/__teste/ipc" {
                (200, "application/json".into(), json!(std::mem::take(&mut *IPC.lock().unwrap())).to_string().into_bytes())
            } else if url == "/__teste/escolha" {
                *ESCOLHA.lock().unwrap() = serde_json::from_slice(&corpo).unwrap_or_default();
                (200, "application/json".into(), b"null".to_vec())
            } else {
                match ops::arquivo_de(&url, &web, &pdfjs, &dados).and_then(|f| std::fs::read(&f).ok().map(|d| (f, d))) {
                    Some((f, d)) => (200, ops::tipo_de(&f).into(), d),
                    None => (404, "text/plain".into(), b"nao".to_vec()),
                }
            };
            let h = tiny_http::Header::from_bytes(&b"Content-Type"[..], tipo.as_bytes()).unwrap();
            let r = req.respond(tiny_http::Response::from_data(b).with_status_code(status).with_header(h));
            if std::env::var("TESTE_LOG").is_ok() { eprintln!("-> {} {} {:?}", url, status, r.err()); }
        };
        if std::env::var("TESTE_LINHAS").is_ok() { std::thread::spawn(atender); } else { atender(); }
    }
}

// O que a página pede pelo endereço /__op/NOME (veja ponte/canal.js): arquivos, zip, contas de hash, internet.
// Este arquivo não depende do Tauri, para poder ser testado sozinho (pasta teste/). O que é da janela e do
// Windows (NVDA, área de transferência, celular pelo Wi-Fi...) vem pelo Lado.

use serde_json::{json, Value};
use std::collections::HashMap;
use std::fs::{self, File, OpenOptions};
use std::io::{self, Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU32, Ordering};
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

pub trait Lado: Send + Sync {
    /// O que o Electron fazia no processo principal (pc:inicio, pc:falar, remoto:mandar...).
    fn ipc(&self, canal: &str, a: &[Value]) -> Result<Value, String>;
    /// Roda um pedaço de JavaScript na página (eventos e progresso).
    fn rodar(&self, js: &str);
}

pub struct Resposta {
    pub status: u16,
    pub tipo: &'static str,
    pub corpo: Vec<u8>,
}

fn ok_json(v: Value) -> Resposta {
    Resposta { status: 200, tipo: "application/json; charset=utf-8", corpo: v.to_string().into_bytes() }
}
fn ok_bytes(b: Vec<u8>) -> Resposta {
    Resposta { status: 200, tipo: "application/octet-stream", corpo: b }
}
pub fn falha(cod: &str, msg: &str) -> Resposta {
    Resposta { status: 500, tipo: "text/plain; charset=utf-8", corpo: format!("{}|{}", cod, msg).into_bytes() }
}
fn falha_io(e: &io::Error) -> Resposta {
    let cod = match e.kind() {
        io::ErrorKind::NotFound => "ENOENT",
        io::ErrorKind::AlreadyExists => "EEXIST",
        io::ErrorKind::PermissionDenied => "EACCES",
        _ => "EIO",
    };
    let msg = match e.kind() {
        io::ErrorKind::NotFound => "arquivo não encontrado".to_string(),
        io::ErrorKind::PermissionDenied => "sem permissão para mexer no arquivo".to_string(),
        _ => e.to_string(),
    };
    falha(cod, &msg)
}

/// Separa o corpo: 4 bytes (tamanho do JSON), o JSON dos argumentos e os dados.
pub fn separar(corpo: &[u8]) -> (Value, &[u8]) {
    if corpo.len() < 4 {
        return (Value::Null, &[]);
    }
    let n = u32::from_le_bytes([corpo[0], corpo[1], corpo[2], corpo[3]]) as usize;
    let fim = (4 + n).min(corpo.len());
    let a = serde_json::from_slice(&corpo[4..fim]).unwrap_or(Value::Null);
    (a, &corpo[fim..])
}

fn texto(a: &Value, k: &str) -> String {
    a.get(k).and_then(|v| v.as_str()).unwrap_or("").to_string()
}
fn caminho(a: &Value, k: &str) -> Result<PathBuf, Resposta> {
    let s = texto(a, k);
    if s.is_empty() {
        return Err(falha("EINVAL", "caminho vazio"));
    }
    Ok(PathBuf::from(s))
}
macro_rules! tenta {
    ($e:expr) => {
        match $e {
            Ok(v) => v,
            Err(e) => return falha_io(&e),
        }
    };
}
macro_rules! cam {
    ($a:expr, $k:expr) => {
        match caminho($a, $k) {
            Ok(p) => p,
            Err(r) => return r,
        }
    };
}

fn arquivos_abertos() -> &'static Mutex<HashMap<u32, File>> {
    static M: OnceLock<Mutex<HashMap<u32, File>>> = OnceLock::new();
    M.get_or_init(|| Mutex::new(HashMap::new()))
}
static PROXIMO_FD: AtomicU32 = AtomicU32::new(10);

fn ms(t: SystemTime) -> f64 {
    t.duration_since(UNIX_EPOCH).map(|d| d.as_secs_f64() * 1000.0).unwrap_or(0.0)
}

/// Barras normais nos caminhos que voltam para a página (o path do JS é o de Linux).
pub fn barras(p: &Path) -> String {
    p.to_string_lossy().replace('\\', "/")
}

pub fn tratar(op: &str, corpo: &[u8], lado: &dyn Lado) -> Resposta {
    let (a, dados) = separar(corpo);
    match op {
        "ler" => ok_bytes(tenta!(fs::read(cam!(&a, "p")))),
        "gravar" => {
            let p = cam!(&a, "p");
            let juntar = a.get("juntar").and_then(|v| v.as_bool()).unwrap_or(false);
            let mut f = tenta!(OpenOptions::new().create(true).write(true).append(juntar).truncate(!juntar).open(&p));
            tenta!(f.write_all(dados));
            ok_json(Value::Null)
        }
        "listar" => {
            let mut l = vec![];
            for e in tenta!(fs::read_dir(cam!(&a, "p"))) {
                let e = tenta!(e);
                let dir = e.file_type().map(|t| t.is_dir()).unwrap_or(false);
                l.push(json!([e.file_name().to_string_lossy(), dir]));
            }
            ok_json(Value::Array(l))
        }
        "criar" => {
            tenta!(fs::create_dir_all(cam!(&a, "p")));
            ok_json(Value::Null)
        }
        "mover" => {
            tenta!(fs::rename(cam!(&a, "a"), cam!(&a, "b")));
            ok_json(Value::Null)
        }
        "copiar" => {
            tenta!(fs::copy(cam!(&a, "a"), cam!(&a, "b")));
            ok_json(Value::Null)
        }
        "info" => {
            let m = tenta!(fs::metadata(cam!(&a, "p")));
            ok_json(json!({ "size": m.len(), "mtimeMs": m.modified().map(ms).unwrap_or(0.0), "file": m.is_file(), "dir": m.is_dir() }))
        }
        "existe" => ok_json(json!(cam!(&a, "p").exists())),
        "apagarArq" => {
            tenta!(fs::remove_file(cam!(&a, "p")));
            ok_json(Value::Null)
        }
        "apagar" => {
            let p = cam!(&a, "p");
            let r = if p.is_dir() { fs::remove_dir_all(&p) } else { fs::remove_file(&p) };
            if let Err(e) = r {
                if e.kind() != io::ErrorKind::NotFound {
                    return falha_io(&e);
                }
            }
            ok_json(Value::Null)
        }
        "datas" => {
            let p = cam!(&a, "p");
            let m = a.get("m").and_then(|v| v.as_f64()).unwrap_or(0.0);
            if m > 0.0 {
                let t = UNIX_EPOCH + Duration::from_millis(m as u64);
                let f = tenta!(OpenOptions::new().write(true).open(&p));
                tenta!(f.set_times(fs::FileTimes::new().set_modified(t).set_accessed(t)));
            }
            ok_json(Value::Null)
        }
        "abrir" => {
            let p = cam!(&a, "p");
            let modo = texto(&a, "modo");
            let f = if modo.starts_with('w') {
                tenta!(File::create(&p))
            } else if modo.starts_with('a') {
                tenta!(OpenOptions::new().create(true).append(true).open(&p))
            } else {
                tenta!(File::open(&p))
            };
            let fd = PROXIMO_FD.fetch_add(1, Ordering::SeqCst);
            arquivos_abertos().lock().unwrap().insert(fd, f);
            ok_json(json!(fd))
        }
        "lerfd" => {
            let fd = a.get("fd").and_then(|v| v.as_u64()).unwrap_or(0) as u32;
            let n = a.get("n").and_then(|v| v.as_u64()).unwrap_or(0).min(64 << 20) as usize;
            let pos = a.get("pos").and_then(|v| v.as_i64()).unwrap_or(-1);
            let mut m = arquivos_abertos().lock().unwrap();
            let f = match m.get_mut(&fd) {
                Some(f) => f,
                None => return falha("EBADF", "arquivo fechado"),
            };
            if pos >= 0 {
                tenta!(f.seek(SeekFrom::Start(pos as u64)));
            }
            let mut b = vec![0u8; n];
            let mut lidos = 0;
            while lidos < n {
                let k = tenta!(f.read(&mut b[lidos..]));
                if k == 0 {
                    break;
                }
                lidos += k;
            }
            b.truncate(lidos);
            ok_bytes(b)
        }
        "gravarfd" => {
            let fd = a.get("fd").and_then(|v| v.as_u64()).unwrap_or(0) as u32;
            let mut m = arquivos_abertos().lock().unwrap();
            match m.get_mut(&fd) {
                Some(f) => {
                    tenta!(f.write_all(dados));
                    ok_json(json!(dados.len()))
                }
                None => falha("EBADF", "arquivo fechado"),
            }
        }
        "fechar" => {
            let fd = a.get("fd").and_then(|v| v.as_u64()).unwrap_or(0) as u32;
            arquivos_abertos().lock().unwrap().remove(&fd);
            ok_json(Value::Null)
        }
        "hash" => {
            use sha2::Digest;
            let h = match texto(&a, "alg").as_str() {
                "sha1" => hex::encode(sha1::Sha1::digest(dados)),
                "sha256" => hex::encode(sha2::Sha256::digest(dados)),
                _ => return falha("EINVAL", "conta desconhecida"),
            };
            ok_json(json!(h))
        }
        "zipListar" => match zip_listar(&cam!(&a, "arq")) {
            Ok(v) => ok_json(v),
            Err(e) => falha("EZIP", &e),
        },
        "zipLer" => match zip_ler(&cam!(&a, "arq"), &texto(&a, "n")) {
            Ok(b) => ok_bytes(b),
            Err(e) => falha("EZIP", &e),
        },
        "zipGravar" => match zip_gravar(&cam!(&a, "arq"), a.get("itens").cloned().unwrap_or(Value::Null)) {
            Ok(()) => ok_json(Value::Null),
            Err(e) => falha("EZIP", &e),
        },
        "ipc" => {
            let c = texto(&a, "c");
            let lista = a.get("a").and_then(|v| v.as_array()).cloned().unwrap_or_default();
            match lado.ipc(&c, &lista) {
                Ok(v) => ok_json(v),
                Err(e) => falha("EIPC", &e),
            }
        }
        "rede" => match rede(&a, lado) {
            Ok(v) => ok_json(v),
            Err(e) => falha("ENET", &e),
        },
        _ => falha("EINVAL", "pedido desconhecido"),
    }
}

// ---------- zip ----------
fn zip_abrir(arq: &Path) -> Result<zip::ZipArchive<File>, String> {
    let f = File::open(arq).map_err(|e| e.to_string())?;
    zip::ZipArchive::new(f).map_err(|_| "o arquivo não é um .zip que eu consiga abrir".to_string())
}
fn zip_listar(arq: &Path) -> Result<Value, String> {
    let mut z = zip_abrir(arq)?;
    let mut l = vec![];
    for i in 0..z.len() {
        let e = z.by_index_raw(i).map_err(|e| e.to_string())?;
        l.push(json!([e.name(), e.is_dir()]));
    }
    Ok(Value::Array(l))
}
fn zip_ler(arq: &Path, nome: &str) -> Result<Vec<u8>, String> {
    let mut z = zip_abrir(arq)?;
    let mut e = z.by_name(nome).map_err(|_| "não achei no zip: ".to_string() + nome)?;
    if e.size() > 2000 << 20 {
        return Err("o arquivo é grande demais".into());
    }
    let mut b = Vec::with_capacity(e.size() as usize);
    e.read_to_end(&mut b).map_err(|e| e.to_string())?;
    Ok(b)
}
fn zip_gravar(arq: &Path, itens: Value) -> Result<(), String> {
    use base64::Engine;
    let parte = arq.with_extension("zip.parte");
    let f = File::create(&parte).map_err(|e| e.to_string())?;
    let mut z = zip::ZipWriter::new(io::BufWriter::new(f));
    let op = zip::write::SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated).large_file(false);
    let guarda = zip::write::SimpleFileOptions::default().compression_method(zip::CompressionMethod::Stored);
    for it in itens.as_array().cloned().unwrap_or_default() {
        let n = texto(&it, "n");
        if n.is_empty() {
            continue;
        }
        // jpg e som já vêm comprimidos: guardar direto é mais rápido e do mesmo tamanho
        let ja = [".jpg", ".png", ".webp", ".mp3", ".m4a", ".ogg", ".opus", ".webm", ".aac"].iter().any(|x| n.to_lowercase().ends_with(x));
        z.start_file(n.as_str(), if ja { guarda } else { op }).map_err(|e| e.to_string())?;
        if let Some(f) = it.get("f").and_then(|v| v.as_str()) {
            let mut src = File::open(f).map_err(|e| e.to_string())?;
            io::copy(&mut src, &mut z).map_err(|e| e.to_string())?;
        } else {
            let b = base64::engine::general_purpose::STANDARD.decode(texto(&it, "b")).map_err(|e| e.to_string())?;
            z.write_all(&b).map_err(|e| e.to_string())?;
        }
    }
    let mut w = z.finish().map_err(|e| e.to_string())?;
    w.flush().map_err(|e| e.to_string())?;
    drop(w);
    fs::rename(&parte, arq).map_err(|e| e.to_string())?;
    Ok(())
}

// ---------- internet ----------
fn rede(a: &Value, lado: &dyn Lado) -> Result<Value, String> {
    let url = texto(a, "url");
    if !url.starts_with("https://") {
        return Err("endereço não permitido".into());
    }
    let id = a.get("id").and_then(|v| v.as_u64()).unwrap_or(0);
    let espera = a.get("espera").and_then(|v| v.as_u64()).unwrap_or(60000).clamp(1000, 600000);
    let metodo = { let m = texto(a, "metodo"); if m.is_empty() { "GET".to_string() } else { m } };
    let arquivo = texto(a, "arquivo");
    let tls = native_tls::TlsConnector::new().map_err(|e| e.to_string())?;
    let agente = ureq::AgentBuilder::new().tls_connector(std::sync::Arc::new(tls)).timeout(Duration::from_millis(espera)).redirects(5).build();
    let mut r = agente.request(&metodo, &url);
    if let Some(cab) = a.get("cab").and_then(|v| v.as_object()) {
        for (k, v) in cab {
            if let Some(s) = v.as_str() {
                r = r.set(k, s);
            }
        }
    }
    let resp = match a.get("corpo").and_then(|v| v.as_str()) {
        Some(c) => r.send_bytes(c.as_bytes()),
        None => r.call(),
    };
    let resp = match resp {
        Ok(x) => x,
        Err(ureq::Error::Status(_, x)) => x,
        Err(ureq::Error::Transport(t)) => {
            let s = t.to_string();
            let sem = matches!(t.kind(), ureq::ErrorKind::Dns | ureq::ErrorKind::ConnectionFailed);
            return Err(if sem { "sem internet".into() } else if s.contains("timed out") { "tempo esgotado".into() } else { s });
        }
    };
    let cod = resp.status();
    if !arquivo.is_empty() && cod < 400 {
        let total: u64 = resp.header("Content-Length").and_then(|s| s.parse().ok()).unwrap_or(0);
        let mut ler = resp.into_reader();
        let mut out = io::BufWriter::new(File::create(&arquivo).map_err(|e| e.to_string())?);
        let mut buf = vec![0u8; 65536];
        let (mut feito, mut avisado) = (0u64, 0u64);
        loop {
            let n = ler.read(&mut buf).map_err(|e| e.to_string())?;
            if n == 0 {
                break;
            }
            out.write_all(&buf[..n]).map_err(|e| e.to_string())?;
            feito += n as u64;
            if feito - avisado >= 262144 {
                avisado = feito;
                lado.rodar(&format!("window.__pcProgresso&&window.__pcProgresso({},{},{})", id, feito, total));
            }
        }
        out.flush().map_err(|e| e.to_string())?;
        lado.rodar(&format!("window.__pcProgresso&&window.__pcProgresso({},{},{})", id, feito, total.max(feito)));
        return Ok(json!({ "cod": cod, "corpo": "" }));
    }
    let mut b = vec![];
    resp.into_reader().take(64 << 20).read_to_end(&mut b).map_err(|e| e.to_string())?;
    Ok(json!({ "cod": cod, "corpo": String::from_utf8_lossy(&b) }))
}

// ---------- os arquivos da página ----------
pub fn tipo_de(p: &Path) -> &'static str {
    match p.extension().and_then(|e| e.to_str()).unwrap_or("").to_lowercase().as_str() {
        "html" => "text/html; charset=utf-8",
        "js" | "mjs" => "text/javascript; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "json" | "map" => "application/json",
        "jpg" | "jpeg" => "image/jpeg",
        "png" => "image/png",
        "svg" => "image/svg+xml",
        "webp" => "image/webp",
        "gif" => "image/gif",
        "ico" => "image/x-icon",
        "mp3" => "audio/mpeg",
        "m4a" => "audio/mp4",
        "aac" => "audio/aac",
        "ogg" | "opus" => "audio/ogg",
        "wav" => "audio/wav",
        "flac" => "audio/flac",
        "webm" => "audio/webm",
        "3gp" => "audio/3gpp",
        "amr" => "audio/amr",
        "woff2" => "font/woff2",
        "ttf" => "font/ttf",
        "otf" => "font/otf",
        _ => "application/octet-stream",
    }
}

/// Endereço da página → arquivo, sem deixar sair das pastas (como arquivoDe no main.js do Electron).
pub fn arquivo_de(caminho: &str, web: &Path, pdfjs: &Path, dados: &Path) -> Option<PathBuf> {
    let p = percent_decode(caminho);
    let p = if p.is_empty() || p == "/" { "/index.html".to_string() } else { p };
    let ok_id = |s: &str, max: usize| !s.is_empty() && s.len() <= max && s.bytes().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == b'-');
    let partes: Vec<&str> = p.trim_start_matches('/').split('/').collect();
    if partes.len() == 3 && partes[0] == "meus" {
        let (id, arq) = (partes[1], partes[2]);
        if ok_id(id, 60) && arq.ends_with(".jpg") && ok_id(&arq[..arq.len() - 4], 60) {
            return Some(dados.join("baralhos").join(id).join(arq));
        }
        return None;
    }
    if partes.len() == 3 && partes[0] == "perfil" {
        let (id, arq) = (partes[1], partes[2]);
        let (nome, ext) = arq.rsplit_once('.')?;
        if ok_id(id, 40) && ok_id(nome, 40) && (2..=5).contains(&ext.len()) && ext.bytes().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit()) {
            return Some(dados.join("perfis").join(id).join(arq));
        }
        return None;
    }
    if partes.len() == 2 && partes[0] == "pdfjs" {
        let n = partes[1];
        if n.ends_with(".mjs") && n.bytes().all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || c == b'.' || c == b'-') {
            return Some(pdfjs.join(n));
        }
        return None;
    }
    if partes.iter().any(|s| s.is_empty() || *s == ".." || *s == "." || s.contains('\\') || s.contains(':')) {
        return None;
    }
    let mut f = web.to_path_buf();
    for s in partes {
        f.push(s);
    }
    Some(f)
}

fn percent_decode(s: &str) -> String {
    let b = s.as_bytes();
    let mut out = Vec::with_capacity(b.len());
    let mut i = 0;
    while i < b.len() {
        if b[i] == b'%' && i + 2 < b.len() {
            if let Some(v) = std::str::from_utf8(&b[i + 1..i + 3]).ok().and_then(|h| u8::from_str_radix(h, 16).ok()) {
                out.push(v);
                i += 3;
                continue;
            }
        }
        out.push(b[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

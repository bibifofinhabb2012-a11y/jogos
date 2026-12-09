// Ânima para Windows, versão Tauri: a mesma página do celular (tarot-acessivel/web) numa janela do WebView2 do
// Windows, servida em http://anima.localhost/. O window.Android é o mesmo pc/ponte/android.js do Electron, juntado
// com os adaptadores de pc-tauri/ponte (gerado/ponte.js) e posto na página antes de ela abrir.
// Os dados ficam na mesma pasta da versão Electron (%APPDATA%\Anima): baralhos/ID/... e perfis/ID/...
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod ops;
mod sistema;
mod wifi;

use serde_json::{json, Value};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::Duration;
use tauri::menu::{Menu, MenuItem, PredefinedMenuItem, Submenu};
use tauri::webview::{NewWindowResponse, PermissionKind, PermissionResponse};
use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindow, WebviewWindowBuilder};

const PONTE: &str = include_str!(concat!(env!("CARGO_MANIFEST_DIR"), "/../gerado/ponte.js"));
const ARQUIVO_ATUALIZACAO: &str = "anima-pc-tauri.json";

struct Pastas {
    web: PathBuf,
    pdfjs: PathBuf,
    dados: PathBuf,
    temp: PathBuf,
    saida: PathBuf,
    imagens: PathBuf,
}
static APP: OnceLock<AppHandle> = OnceLock::new();
static PASTAS: OnceLock<Pastas> = OnceLock::new();
static ZOOM: Mutex<f64> = Mutex::new(1.0);

fn janela() -> Option<WebviewWindow> {
    APP.get()?.get_webview_window("principal")
}
fn rodar(js: &str) {
    if let Some(w) = janela() {
        let _ = w.eval(js);
    }
}
fn evento(canal: &str, arg: &str) {
    rodar(&format!("window.__pcEvento&&window.__pcEvento({},{})", json!(canal), json!(arg)));
}
fn falar_na_pagina(t: &str) {
    rodar(&format!("window.falar&&window.falar({},true)", json!(t)));
}

/// Traz a janela para a frente: o Windows não deixa um programa aberto por outro tomar a frente sozinho,
/// e sem isso o leitor de tela não falava nada.
fn mostrar() {
    if let Some(w) = janela() {
        let _ = w.unminimize();
        let _ = w.show();
        let _ = w.set_always_on_top(true);
        let _ = w.set_focus();
        std::thread::spawn(|| {
            std::thread::sleep(Duration::from_millis(700));
            if let Some(w) = janela() {
                let _ = w.set_always_on_top(false);
                let _ = w.set_focus();
            }
        });
    }
}

fn barras(p: &Path) -> String {
    ops::barras(p)
}

fn cor(s: &str) -> Option<tauri::window::Color> {
    let h = s.trim().strip_prefix('#')?;
    let v = |i: usize, n: usize| u8::from_str_radix(&h[i..i + n], 16).ok();
    match h.len() {
        6 | 8 => Some(tauri::window::Color(v(0, 2)?, v(2, 2)?, v(4, 2)?, 255)),
        3 => Some(tauri::window::Color(v(0, 1)? * 17, v(1, 1)? * 17, v(2, 1)? * 17, 255)),
        _ => None,
    }
}

fn zoom(passo: f64) {
    let mut z = ZOOM.lock().unwrap();
    *z = if passo == 0.0 { 1.0 } else { (*z + passo).clamp(0.5, 3.0) };
    if let Some(w) = janela() {
        let _ = w.set_zoom(*z);
    }
}
fn tela_cheia() {
    if let Some(w) = janela() {
        let f = w.is_fullscreen().unwrap_or(false);
        let _ = w.set_fullscreen(!f);
    }
}

fn escolher(op: &Value) -> Vec<String> {
    let mut d = rfd::FileDialog::new();
    if let Some(t) = op.get("title").and_then(|v| v.as_str()) {
        d = d.set_title(t);
    }
    for f in op.get("filters").and_then(|v| v.as_array()).cloned().unwrap_or_default() {
        let nome = f.get("name").and_then(|v| v.as_str()).unwrap_or("Arquivos").to_string();
        let ext: Vec<String> = f.get("extensions").and_then(|v| v.as_array()).cloned().unwrap_or_default().iter().filter_map(|x| x.as_str().map(String::from)).collect();
        if !ext.is_empty() {
            d = d.add_filter(nome, &ext);
        }
    }
    if let Some(w) = janela() {
        d = d.set_parent(&w);
    }
    let varios = op.get("properties").and_then(|v| v.as_array()).map(|l| l.iter().any(|x| x.as_str() == Some("multiSelections"))).unwrap_or(false);
    let r: Vec<PathBuf> = if varios { d.pick_files().unwrap_or_default() } else { d.pick_file().into_iter().collect() };
    r.iter().map(|p| barras(p)).collect()
}

/// O que o processo principal do Electron fazia (ipcMain em pc/main.js).
fn ipc(c: &str, a: &[Value]) -> Result<Value, String> {
    let s = |i: usize| a.get(i).and_then(|v| v.as_str()).unwrap_or("").to_string();
    let b = |i: usize| a.get(i).and_then(|v| v.as_bool()).unwrap_or(false);
    let app = APP.get().ok_or("o Ânima ainda não abriu")?;
    let p = PASTAS.get().ok_or("o Ânima ainda não abriu")?;
    Ok(match c {
        "pc:inicio" => json!({
            "dados": barras(&p.dados), "temp": barras(&p.temp), "saida": barras(&p.saida), "imagens": barras(&p.imagens),
            "versao": app.package_info().version.to_string(), "empacotado": !cfg!(debug_assertions),
            "plataforma": if cfg!(windows) { "win32" } else { "linux" }, "nome": wifi::nome_do_computador(),
            "json": ARQUIVO_ATUALIZACAO, "tauri": true
        }),
        "pc:leitor" => json!(sistema::leitor_ligado()),
        "pc:falar" => json!(sistema::falar(&s(0), b(1))),
        "pc:colar" => json!(sistema::colar()),
        "pc:copiar" => json!(sistema::copiar(&s(0))),
        "pc:copiarImagem" => json!(sistema::copiar_imagem(Path::new(&s(0)))),
        "pc:abrirLink" => {
            if s(0).starts_with("https://") {
                sistema::abrir(&s(0), None);
            }
            Value::Null
        }
        "pc:mostrarArquivo" => {
            if !s(0).is_empty() {
                sistema::mostrar_arquivo(&s(0));
            }
            Value::Null
        }
        "pc:abrirPasta" => {
            if !s(0).is_empty() {
                sistema::abrir(&sistema::janela_do_windows(&s(0)), None);
            }
            Value::Null
        }
        "pc:fundo" => {
            if let (Some(w), Some(k)) = (janela(), cor(&s(0))) {
                let _ = w.set_background_color(Some(k));
            }
            Value::Null
        }
        "pc:acordado" => {
            sistema::acordado(b(0));
            Value::Null
        }
        "pc:escolher" => json!(escolher(a.first().unwrap_or(&Value::Null))),
        "pc:instalar" => {
            // instalador do Tauri (NSIS): /S sem perguntas; /R abre o programa de novo no fim
            let exe = sistema::janela_do_windows(&s(0));
            if sistema::abrir(&exe, Some("/S /R")) {
                let app = app.clone();
                std::thread::spawn(move || {
                    std::thread::sleep(Duration::from_millis(500));
                    app.exit(0);
                });
            } else {
                falar_na_pagina("Não consegui abrir o instalador. Baixe de novo pelo link do Ânima para Windows.");
            }
            Value::Null
        }
        "pc:fechar" => {
            app.exit(0);
            Value::Null
        }
        "pc:zoom" => {
            zoom(a.first().and_then(|v| v.as_f64()).unwrap_or(0.0));
            Value::Null
        }
        "pc:telaCheia" => {
            tela_cheia();
            Value::Null
        }
        "pc:pasta" => {
            let alvo = if s(0) == "dados" { &p.dados } else { &p.saida };
            let _ = std::fs::create_dir_all(alvo);
            sistema::abrir(&alvo.to_string_lossy(), None);
            Value::Null
        }
        "remoto:codigo" => {
            wifi::codigo(&s(0));
            Value::Null
        }
        "remoto:mandar" => {
            wifi::mandar(&s(0));
            Value::Null
        }
        "remoto:desligar" => {
            wifi::desligar();
            Value::Null
        }
        _ => return Err(format!("pedido desconhecido: {}", c)),
    })
}

struct LadoTauri;
impl ops::Lado for LadoTauri {
    fn ipc(&self, canal: &str, a: &[Value]) -> Result<Value, String> {
        ipc(canal, a)
    }
    fn rodar(&self, js: &str) {
        rodar(js)
    }
}

fn resposta(status: u16, tipo: &str, corpo: Vec<u8>) -> tauri::http::Response<Vec<u8>> {
    tauri::http::Response::builder()
        .status(status)
        .header("Content-Type", tipo)
        .header("Cache-Control", "no-cache")
        .body(corpo)
        .unwrap()
}

/// Tudo o que a página pede em http://anima.localhost/: os arquivos dela, as fotos dos baralhos e a ponte (/__op/).
fn atender(req: tauri::http::Request<Vec<u8>>) -> tauri::http::Response<Vec<u8>> {
    let caminho = req.uri().path().to_string();
    if let Some(op) = caminho.strip_prefix("/__op/") {
        if req.method() != tauri::http::Method::POST {
            return resposta(405, "text/plain", b"so POST".to_vec());
        }
        let r = ops::tratar(op, req.body(), &LadoTauri);
        return resposta(r.status, r.tipo, r.corpo);
    }
    let p = match PASTAS.get() {
        Some(p) => p,
        None => return resposta(503, "text/plain", vec![]),
    };
    match ops::arquivo_de(&caminho, &p.web, &p.pdfjs, &p.dados).and_then(|f| std::fs::read(&f).ok().map(|d| (f, d))) {
        Some((f, d)) => resposta(200, ops::tipo_de(&f), d),
        None => resposta(404, "text/plain; charset=utf-8", "não achei".as_bytes().to_vec()),
    }
}

fn menu(app: &AppHandle) -> tauri::Result<Menu<tauri::Wry>> {
    // Os atalhos ficam escritos depois do \t e são atendidos pela página (ponte/entrada.js): no WebView2 as teclas
    // vão para a página, não para o menu da janela.
    let i = |id: &str, texto: &str| MenuItem::with_id(app, id, texto, true, None::<&str>);
    let sep = || PredefinedMenuItem::separator(app);
    Menu::with_items(
        app,
        &[
            &Submenu::with_items(
                app,
                "&Ânima",
                true,
                &[
                    &i("inicio", "Início\tAlt+Home")?,
                    &i("nova", "Nova tiragem\tCtrl+N")?,
                    &i("baralhos", "Baralhos\tCtrl+B")?,
                    &i("remoto", "Celular como baralho\tCtrl+L")?,
                    &i("sincronizar", "Sincronizar os baralhos com o celular agora\tCtrl+Shift+S")?,
                    &sep()?,
                    &i("pasta-saida", "Abrir a pasta das imagens e PDFs")?,
                    &i("pasta-dados", "Abrir a pasta dos dados (baralhos e perfis)")?,
                    &sep()?,
                    &i("fechar", "Fechar\tCtrl+Q")?,
                ],
            )?,
            &Submenu::with_items(
                app,
                "&Tiragem",
                true,
                &[
                    &i("embaralhar", "Embaralhar uma vez\tCtrl+E")?,
                    &i("cortar", "Cortar o monte\tCtrl+K")?,
                    &i("travar", "Travar o monte\tCtrl+T")?,
                    &i("tirar", "Tirar a próxima carta\tCtrl+Enter")?,
                    &i("ouvirMesa", "Ouvir a mesa (as cartas tiradas)\tCtrl+M")?,
                    &i("repetir", "Repetir a última fala\tCtrl+R")?,
                    &i("voltar", "Voltar\tAlt+Seta para a esquerda")?,
                ],
            )?,
            &Submenu::with_items(
                app,
                "&Ver",
                true,
                &[
                    &i("zoom-mais", "Aumentar\tCtrl+Mais")?,
                    &i("zoom-menos", "Diminuir\tCtrl+Menos")?,
                    &i("zoom-normal", "Tamanho normal\tCtrl+0")?,
                    &sep()?,
                    &i("tela-cheia", "Tela cheia\tF11")?,
                    &i("recarregar", "Recarregar a página\tCtrl+Shift+R")?,
                ],
            )?,
        ],
    )
}

fn no_menu(app: &AppHandle, id: &str) {
    let p = PASTAS.get();
    match id {
        "pasta-saida" => {
            if let Some(p) = p {
                let _ = std::fs::create_dir_all(&p.saida);
                sistema::abrir(&p.saida.to_string_lossy(), None);
            }
        }
        "pasta-dados" => {
            if let Some(p) = p {
                sistema::abrir(&p.dados.to_string_lossy(), None);
            }
        }
        "fechar" => app.exit(0),
        "zoom-mais" => zoom(0.1),
        "zoom-menos" => zoom(-0.1),
        "zoom-normal" => zoom(0.0),
        "tela-cheia" => tela_cheia(),
        "recarregar" => rodar("location.reload()"),
        acao => rodar(&format!("window.__menu&&window.__menu({})", json!(acao))),
    }
}

fn eh_da_pagina(u: &tauri::Url) -> bool {
    matches!(u.scheme(), "anima") || u.host_str() == Some("anima.localhost")
}

fn main() {
    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|_app, _args, _cwd| mostrar()))
        .register_asynchronous_uri_scheme_protocol("anima", |_ctx, req, responder| {
            std::thread::spawn(move || responder.respond(atender(req)));
        })
        .on_menu_event(|app, ev| no_menu(app, ev.id().as_ref()))
        .setup(|app| {
            let h = app.handle().clone();
            let _ = APP.set(h.clone());
            let caminhos = app.path();
            let recursos = caminhos.resource_dir().unwrap_or_else(|_| PathBuf::from("."));
            sistema::recursos(recursos.join("recursos"));
            // mesma pasta da versão Electron (productName "Anima"): os baralhos e perfis servem para as duas
            let dados = caminhos.data_dir().map(|d| d.join("Anima")).unwrap_or_else(|_| PathBuf::from("dados"));
            let saida = caminhos.download_dir().unwrap_or_else(|_| dados.clone()).join("Ânima");
            let imagens = caminhos.picture_dir().unwrap_or_else(|_| dados.clone()).join("Ânima");
            let temp = std::env::temp_dir().join("anima");
            for d in [&dados, &saida, &temp] {
                let _ = std::fs::create_dir_all(d);
            }
            let _ = PASTAS.set(Pastas { web: recursos.join("recursos").join("web"), pdfjs: recursos.join("recursos").join("pdfjs"), dados, temp, saida, imagens });

            let m = menu(&h)?;
            let endereco = if cfg!(windows) { "http://anima.localhost/index.html" } else { "anima://localhost/index.html" };
            let w = WebviewWindowBuilder::new(app, "principal", WebviewUrl::CustomProtocol(endereco.parse().unwrap()))
                .title("Ânima")
                .inner_size(1000.0, 900.0)
                .background_color(tauri::window::Color(0x1d, 0x14, 0x30, 255))
                .menu(m)
                .initialization_script(PONTE)
                // som de abertura e sino sem precisar de clique; tira os avisos do Edge que não servem aqui
                .additional_browser_args("--autoplay-policy=no-user-gesture-required --disable-features=msWebOOUI,msPdfOOUI,msSmartScreenProtection")
                // Ctrl+R, Ctrl+N, Ctrl+T... são atalhos do Ânima, não do navegador
                .browser_accelerator_keys(false)
                .zoom_hotkeys_enabled(false)
                // microfone e câmera (gravar o som de abertura, chamada com o consulente): sem perguntar
                .on_permission_request(|_w, tipo| match tipo {
                    PermissionKind::Microphone | PermissionKind::Camera | PermissionKind::ClipboardRead | PermissionKind::Notifications | PermissionKind::Autoplay => PermissionResponse::Allow,
                    _ => PermissionResponse::Deny,
                })
                .on_navigation(|u| {
                    if eh_da_pagina(u) {
                        return true;
                    }
                    if u.scheme() == "https" || u.scheme() == "http" {
                        sistema::abrir(u.as_str(), None);
                    }
                    false
                })
                .on_new_window(|u, _| {
                    if u.scheme() == "https" {
                        sistema::abrir(u.as_str(), None);
                    }
                    NewWindowResponse::Deny
                })
                .on_document_title_changed(|w, _| {
                    let _ = w.set_title("Ânima");
                })
                .build()?;
            let _ = w;
            mostrar();
            wifi::ligar(Arc::new(|c, l| evento(c, l)));
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("o Ânima não conseguiu abrir");
}

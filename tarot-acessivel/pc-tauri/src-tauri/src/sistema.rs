// Coisas do Windows: NVDA direto (nvdaControllerClient.dll), leitor de tela ligado, manter o computador acordado,
// abrir links e pastas, área de transferência e o instalador da atualização.

use std::path::{Path, PathBuf};
use std::sync::{mpsc, Mutex, OnceLock};

// ---------- NVDA ----------
// As regiões de aviso da página (aria-live) nem sempre chegam ao NVDA; com ele aberto, a fala vai direto para ele
// pela biblioteca oficial da NV Access (LGPL). Sem ele, a página continua usando as regiões de aviso.
struct Nvda {
    _lib: libloading::Library,
    rodando: unsafe extern "system" fn() -> u32,
    falar: unsafe extern "system" fn(*const u16) -> u32,
    calar: unsafe extern "system" fn() -> u32,
}
static NVDA: OnceLock<Option<Nvda>> = OnceLock::new();
static PASTA_RECURSOS: OnceLock<PathBuf> = OnceLock::new();

pub fn recursos(p: PathBuf) {
    let _ = PASTA_RECURSOS.set(p);
}

fn nvda() -> Option<&'static Nvda> {
    NVDA.get_or_init(|| {
        if !cfg!(windows) {
            return None;
        }
        let mut lugares = vec![];
        if let Some(r) = PASTA_RECURSOS.get() {
            lugares.push(r.join("nvdaControllerClient.dll"));
        }
        if let Ok(exe) = std::env::current_exe() {
            if let Some(d) = exe.parent() {
                lugares.push(d.join("nvdaControllerClient.dll"));
            }
        }
        let dll = lugares.into_iter().find(|f| f.exists())?;
        unsafe {
            let lib = libloading::Library::new(&dll).ok()?;
            let rodando = *lib.get::<unsafe extern "system" fn() -> u32>(b"nvdaController_testIfRunning\0").ok()?;
            let falar = *lib.get::<unsafe extern "system" fn(*const u16) -> u32>(b"nvdaController_speakText\0").ok()?;
            let calar = *lib.get::<unsafe extern "system" fn() -> u32>(b"nvdaController_cancelSpeech\0").ok()?;
            Some(Nvda { _lib: lib, rodando, falar, calar })
        }
    })
    .as_ref()
}

pub fn nvda_rodando() -> bool {
    nvda().map(|n| unsafe { (n.rodando)() == 0 }).unwrap_or(false)
}

pub fn falar(texto: &str, urgente: bool) -> bool {
    let n = match nvda() {
        Some(n) => n,
        None => return false,
    };
    unsafe {
        if (n.rodando)() != 0 {
            return false;
        }
        if urgente {
            (n.calar)();
        }
        let t: String = texto.chars().take(4000).collect();
        let w: Vec<u16> = t.encode_utf16().chain(std::iter::once(0)).collect();
        (n.falar)(w.as_ptr()) == 0
    }
}

/// Algum leitor de tela ligado (NVDA, JAWS, Narrador avisam o Windows).
pub fn leitor_ligado() -> bool {
    if nvda_rodando() {
        return true;
    }
    #[cfg(windows)]
    unsafe {
        use windows_sys::Win32::UI::WindowsAndMessaging::{SystemParametersInfoW, SPI_GETSCREENREADER};
        let mut v: i32 = 0;
        if SystemParametersInfoW(SPI_GETSCREENREADER, 0, &mut v as *mut i32 as *mut _, 0) != 0 {
            return v != 0;
        }
    }
    false
}

// ---------- manter acordado (chamada com o consulente) ----------
// O pedido do Windows vale para a linha de execução que o faz: por isso uma linha só para isso.
static ACORDADO: OnceLock<Mutex<mpsc::Sender<bool>>> = OnceLock::new();
pub fn acordado(sim: bool) {
    let tx = ACORDADO.get_or_init(|| {
        let (tx, rx) = mpsc::channel::<bool>();
        std::thread::spawn(move || {
            for sim in rx {
                #[cfg(windows)]
                unsafe {
                    use windows_sys::Win32::System::Power::{SetThreadExecutionState, ES_CONTINUOUS, ES_SYSTEM_REQUIRED};
                    SetThreadExecutionState(if sim { ES_CONTINUOUS | ES_SYSTEM_REQUIRED } else { ES_CONTINUOUS });
                }
                #[cfg(not(windows))]
                let _ = sim;
            }
        });
        Mutex::new(tx)
    });
    let _ = tx.lock().unwrap().send(sim);
}

// ---------- abrir coisas ----------
#[cfg(windows)]
fn wide(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(std::iter::once(0)).collect()
}

/// Abre com o programa do Windows (link no navegador, pasta no Explorador, instalador com parâmetros).
pub fn abrir(alvo: &str, parametros: Option<&str>) -> bool {
    #[cfg(windows)]
    unsafe {
        use windows_sys::Win32::UI::Shell::ShellExecuteW;
        use windows_sys::Win32::UI::WindowsAndMessaging::SW_SHOWNORMAL;
        let op = wide("open");
        let a = wide(alvo);
        let p = parametros.map(wide);
        let r = ShellExecuteW(std::ptr::null_mut(), op.as_ptr(), a.as_ptr(), p.as_ref().map(|x| x.as_ptr()).unwrap_or(std::ptr::null()), std::ptr::null(), SW_SHOWNORMAL);
        return r as isize > 32;
    }
    #[cfg(not(windows))]
    {
        let _ = parametros;
        std::process::Command::new("xdg-open").arg(alvo).spawn().is_ok()
    }
}

pub fn janela_do_windows(p: &str) -> String {
    p.replace('/', "\\")
}

/// Abre a pasta com o arquivo já selecionado.
pub fn mostrar_arquivo(p: &str) {
    let w = janela_do_windows(p);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        let _ = std::process::Command::new("explorer").raw_arg(format!("/select,\"{}\"", w)).spawn();
    }
    #[cfg(not(windows))]
    {
        if let Some(d) = Path::new(&w).parent() {
            abrir(&d.to_string_lossy(), None);
        }
    }
}

// ---------- área de transferência ----------
pub fn colar() -> String {
    arboard::Clipboard::new().and_then(|mut c| c.get_text()).unwrap_or_default()
}
pub fn copiar(t: &str) -> bool {
    arboard::Clipboard::new().and_then(|mut c| c.set_text(t.to_string())).is_ok()
}
pub fn copiar_imagem(p: &Path) -> bool {
    let img = match image::open(p) {
        Ok(i) => i.to_rgba8(),
        Err(_) => return false,
    };
    let (w, h) = img.dimensions();
    let dados = arboard::ImageData { width: w as usize, height: h as usize, bytes: std::borrow::Cow::Owned(img.into_raw()) };
    arboard::Clipboard::new().and_then(|mut c| c.set_image(dados)).is_ok()
}

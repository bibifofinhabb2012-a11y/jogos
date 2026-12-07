// Ponte da webcam: recebe a imagem do celular (Cena Falada) pela rede e entrega à câmera virtual "Cena Falada"
// (softcam, filtro DirectShow). Conversa com o programa (Electron) por linhas:
//   entrada (stdin):  "conectar <ip> <porta>", "desconectar", "sair"
//   saída (stdout):   JSON por linha: {"ev":"pronta"|"erro"|"conectando"|"conectado"|"caiu"|"medida"|"app", ...}
// Uso: ponte.exe [largura altura]   (padrão 1280 720)
//
// Quadro que vem do celular: 'C' 'F', giro (0 a 3: vezes 90° no sentido do relógio), opções (bit 0: preencher),
// tamanho do JPEG (4 bytes, big-endian), JPEG. Antes, o PC manda "CENA-WEBCAM 1 <nome>\n" e o celular responde
// "CENA-OK 1 <nome>\n". O PC manda "ping\n" a cada 2 s, para saber se a conexão caiu.

#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include <wincodec.h>
#include <softcam/softcam.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <iostream>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

using Relogio = std::chrono::steady_clock;

static int W = 1280, H = 720;
static std::mutex travaSaida;

static std::string jsonTexto(const std::string& s) {
    std::string o = "\"";
    for (unsigned char c : s) {
        if (c == '"' || c == '\\') { o += '\\'; o += (char)c; }
        else if (c < 0x20) { char b[8]; std::snprintf(b, sizeof b, "\\u%04x", c); o += b; }
        else o += (char)c;
    }
    return o + "\"";
}

static void avisar(const std::string& json) {
    std::lock_guard<std::mutex> l(travaSaida);
    std::fwrite(json.data(), 1, json.size(), stdout);
    std::fputc('\n', stdout);
    std::fflush(stdout);
}

static std::string utf8(const std::wstring& w) {
    if (w.empty()) return "";
    int n = WideCharToMultiByte(CP_UTF8, 0, w.c_str(), (int)w.size(), nullptr, 0, nullptr, nullptr);
    std::string s(n, '\0');
    WideCharToMultiByte(CP_UTF8, 0, w.c_str(), (int)w.size(), &s[0], n, nullptr, nullptr);
    return s;
}

static std::wstring largo(const std::string& s) {
    if (s.empty()) return L"";
    int n = MultiByteToWideChar(CP_UTF8, 0, s.c_str(), (int)s.size(), nullptr, 0);
    std::wstring w(n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.c_str(), (int)s.size(), &w[0], n);
    return w;
}

// ---------- quadros ----------

static std::mutex travaQuadro;
static std::vector<uint8_t> quadroBom;          // último quadro do celular, BGR de cima para baixo, W*H*3
static Relogio::time_point quadroEm;            // quando chegou
static std::atomic<bool> temQuadro{false};
static std::atomic<int> recebidos{0};

static std::mutex travaAviso;
static std::wstring avisoTela = L"Esperando o celular";
static std::atomic<int> versaoAviso{1};

static void mudarAviso(const std::wstring& t) {
    std::lock_guard<std::mutex> l(travaAviso);
    if (avisoTela == t) return;
    avisoTela = t;
    versaoAviso++;
}

/** Desenha a tela de espera (fundo escuro e duas linhas de texto) em BGR de cima para baixo. */
static void desenharEspera(std::vector<uint8_t>& saida) {
    std::wstring t;
    { std::lock_guard<std::mutex> l(travaAviso); t = avisoTela; }
    BITMAPINFO bi{};
    bi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    bi.bmiHeader.biWidth = W; bi.bmiHeader.biHeight = -H; // de cima para baixo
    bi.bmiHeader.biPlanes = 1; bi.bmiHeader.biBitCount = 32; bi.bmiHeader.biCompression = BI_RGB;
    void* bits = nullptr;
    HDC dc = CreateCompatibleDC(nullptr);
    HBITMAP bm = CreateDIBSection(dc, &bi, DIB_RGB_COLORS, &bits, nullptr, 0);
    if (!bm || !bits) { if (bm) DeleteObject(bm); DeleteDC(dc); std::fill(saida.begin(), saida.end(), 0); return; }
    HGDIOBJ antigo = SelectObject(dc, bm);
    RECT r{0, 0, W, H};
    HBRUSH fundo = CreateSolidBrush(RGB(22, 24, 34));
    FillRect(dc, &r, fundo); DeleteObject(fundo);
    SetBkMode(dc, TRANSPARENT);
    HFONT grande = CreateFontW(-(H / 9), 0, 0, 0, FW_BOLD, 0, 0, 0, DEFAULT_CHARSET, 0, 0, CLEARTYPE_QUALITY, 0, L"Segoe UI");
    HFONT media = CreateFontW(-(H / 22), 0, 0, 0, FW_NORMAL, 0, 0, 0, DEFAULT_CHARSET, 0, 0, CLEARTYPE_QUALITY, 0, L"Segoe UI");
    SetTextColor(dc, RGB(255, 200, 90));
    SelectObject(dc, grande);
    RECT r1{0, H * 32 / 100, W, H * 52 / 100};
    DrawTextW(dc, L"Cena Falada", -1, &r1, DT_CENTER | DT_SINGLELINE | DT_VCENTER);
    SetTextColor(dc, RGB(230, 230, 240));
    SelectObject(dc, media);
    RECT r2{W / 12, H * 56 / 100, W - W / 12, H * 85 / 100};
    DrawTextW(dc, t.c_str(), -1, &r2, DT_CENTER | DT_WORDBREAK);
    GdiFlush();
    const uint8_t* p = (const uint8_t*)bits;
    for (int i = 0, n = W * H; i < n; i++) { saida[i * 3] = p[i * 4]; saida[i * 3 + 1] = p[i * 4 + 1]; saida[i * 3 + 2] = p[i * 4 + 2]; }
    SelectObject(dc, antigo);
    DeleteObject(grande); DeleteObject(media); DeleteObject(bm); DeleteDC(dc);
}

// ---------- decodificar JPEG com o WIC do próprio Windows ----------

struct Decodificador {
    IWICImagingFactory* fab = nullptr;
    std::vector<uint8_t> temp;

    bool iniciar() {
        return SUCCEEDED(CoCreateInstance(CLSID_WICImagingFactory, nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&fab)));
    }
    ~Decodificador() { if (fab) fab->Release(); }

    template <class T> static void soltar(T*& p) { if (p) { p->Release(); p = nullptr; } }

    /** JPEG → W x H BGR, de pé e encaixado (preencher corta as bordas; senão, faixas pretas). */
    bool decodificar(const uint8_t* dados, size_t tam, int giro, bool preencher, std::vector<uint8_t>& saida) {
        IWICStream* fluxo = nullptr; IWICBitmapDecoder* dec = nullptr; IWICBitmapFrameDecode* qd = nullptr;
        IWICBitmapFlipRotator* gira = nullptr; IWICBitmapClipper* corte = nullptr; IWICBitmapScaler* esc = nullptr;
        IWICFormatConverter* conv = nullptr;
        bool ok = false;
        do {
            if (FAILED(fab->CreateStream(&fluxo))) break;
            if (FAILED(fluxo->InitializeFromMemory(const_cast<BYTE*>(dados), (DWORD)tam))) break;
            if (FAILED(fab->CreateDecoderFromStream(fluxo, nullptr, WICDecodeMetadataCacheOnDemand, &dec))) break;
            if (FAILED(dec->GetFrame(0, &qd))) break;
            IWICBitmapSource* fonte = qd;
            if (giro & 3) {
                if (FAILED(fab->CreateBitmapFlipRotator(&gira))) break;
                WICBitmapTransformOptions o = (giro & 3) == 1 ? WICBitmapTransformRotate90 : (giro & 3) == 2 ? WICBitmapTransformRotate180 : WICBitmapTransformRotate270;
                if (FAILED(gira->Initialize(fonte, o))) break;
                fonte = gira;
            }
            UINT rw = 0, rh = 0;
            if (FAILED(fonte->GetSize(&rw, &rh)) || !rw || !rh) break;
            int dw, dh, dx = 0, dy = 0;
            double s;
            if (preencher) {
                s = std::max((double)W / rw, (double)H / rh);
                int cw = std::min((int)rw, (int)std::lround(W / s)), ch = std::min((int)rh, (int)std::lround(H / s));
                WICRect rc{((int)rw - cw) / 2, ((int)rh - ch) / 2, cw, ch};
                if (cw != (int)rw || ch != (int)rh) {
                    if (FAILED(fab->CreateBitmapClipper(&corte))) break;
                    if (FAILED(corte->Initialize(fonte, &rc))) break;
                    fonte = corte;
                }
                dw = W; dh = H;
            } else {
                s = std::min((double)W / rw, (double)H / rh);
                dw = std::max(1, std::min(W, (int)std::lround(rw * s)));
                dh = std::max(1, std::min(H, (int)std::lround(rh * s)));
                dx = (W - dw) / 2; dy = (H - dh) / 2;
            }
            if (FAILED(fab->CreateBitmapScaler(&esc))) break;
            if (FAILED(esc->Initialize(fonte, dw, dh, s < 1.0 ? WICBitmapInterpolationModeFant : WICBitmapInterpolationModeLinear))) break;
            if (FAILED(fab->CreateFormatConverter(&conv))) break;
            if (FAILED(conv->Initialize(esc, GUID_WICPixelFormat24bppBGR, WICBitmapDitherTypeNone, nullptr, 0.0, WICBitmapPaletteTypeCustom))) break;
            UINT passo = (UINT)dw * 3;
            temp.resize((size_t)passo * dh);
            if (FAILED(conv->CopyPixels(nullptr, passo, (UINT)temp.size(), temp.data()))) break;
            if (dw == W && dh == H) saida.swap(temp);
            else {
                std::fill(saida.begin(), saida.end(), 0);
                for (int y = 0; y < dh; y++) std::memcpy(&saida[((size_t)(y + dy) * W + dx) * 3], &temp[(size_t)y * passo], passo);
            }
            if (saida.size() != (size_t)W * H * 3) saida.resize((size_t)W * H * 3);
            ok = true;
        } while (false);
        soltar(conv); soltar(esc); soltar(corte); soltar(gira); soltar(qd); soltar(dec); soltar(fluxo);
        return ok;
    }
};

// ---------- rede ----------

static std::mutex travaPedido;
static std::condition_variable pedidoMudou;
static std::string pedidoIp; static int pedidoPorta = 0; static int pedidoVersao = 0;
static std::atomic<bool> saindo{false};
static std::atomic<SOCKET> socketAtual{INVALID_SOCKET};
static std::atomic<bool> conectado{false};

static bool lerTudo(SOCKET s, uint8_t* p, size_t n, int versao) {
    size_t lido = 0;
    auto ultimoPing = Relogio::now();
    while (lido < n) {
        int r = recv(s, (char*)p + lido, (int)std::min<size_t>(n - lido, 1 << 20), 0);
        if (r > 0) { lido += r; continue; }
        if (r == 0) return false; // o celular fechou
        int e = WSAGetLastError();
        if (e != WSAETIMEDOUT) return false;
        // um segundo sem nada: confere se ainda é esta conexão, manda ping e avisa que a imagem parou
        { std::lock_guard<std::mutex> l(travaPedido); if (versao != pedidoVersao || saindo) return false; }
        if (Relogio::now() - ultimoPing > std::chrono::seconds(2)) {
            if (send(s, "ping\n", 5, 0) != 5) return false;
            ultimoPing = Relogio::now();
        }
    }
    return true;
}

static bool lerLinha(SOCKET s, std::string& linha, int versao) {
    linha.clear();
    for (int i = 0; i < 400; i++) {
        uint8_t c;
        if (!lerTudo(s, &c, 1, versao)) return false;
        if (c == '\n') return true;
        linha += (char)c;
    }
    return false;
}

static SOCKET conectar(const std::string& ip, int porta) {
    addrinfo dica{}; dica.ai_family = AF_INET; dica.ai_socktype = SOCK_STREAM;
    addrinfo* res = nullptr;
    if (getaddrinfo(ip.c_str(), std::to_string(porta).c_str(), &dica, &res) != 0 || !res) return INVALID_SOCKET;
    SOCKET s = socket(res->ai_family, res->ai_socktype, res->ai_protocol);
    if (s == INVALID_SOCKET) { freeaddrinfo(res); return s; }
    u_long nb = 1; ioctlsocket(s, FIONBIO, &nb);
    connect(s, res->ai_addr, (int)res->ai_addrlen);
    freeaddrinfo(res);
    fd_set w; FD_ZERO(&w); FD_SET(s, &w);
    fd_set e; FD_ZERO(&e); FD_SET(s, &e);
    timeval tv{5, 0};
    if (select(0, nullptr, &w, &e, &tv) <= 0 || FD_ISSET(s, &e)) { closesocket(s); return INVALID_SOCKET; }
    nb = 0; ioctlsocket(s, FIONBIO, &nb);
    DWORD to = 1000; setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, (const char*)&to, sizeof to);
    BOOL sim = TRUE; setsockopt(s, IPPROTO_TCP, TCP_NODELAY, (const char*)&sim, sizeof sim);
    int buf = 1 << 20; setsockopt(s, SOL_SOCKET, SO_RCVBUF, (const char*)&buf, sizeof buf);
    return s;
}

static std::string nomeDoPc() {
    wchar_t b[256]; DWORD n = 256;
    if (GetComputerNameW(b, &n)) return utf8(std::wstring(b, n));
    return "computador";
}

static void rede() {
    CoInitializeEx(nullptr, COINIT_MULTITHREADED);
    Decodificador dec;
    if (!dec.iniciar()) { avisar("{\"ev\":\"erro\",\"texto\":\"O Windows não abriu o decodificador de imagens (WIC).\"}"); return; }
    std::vector<uint8_t> jpeg, imagem((size_t)W * H * 3);
    const std::string eu = nomeDoPc();
    while (!saindo) {
        std::string ip; int porta; int versao;
        {
            std::unique_lock<std::mutex> l(travaPedido);
            pedidoMudou.wait(l, [] { return saindo || !pedidoIp.empty(); });
            if (saindo) break;
            ip = pedidoIp; porta = pedidoPorta; versao = pedidoVersao;
        }
        avisar("{\"ev\":\"conectando\",\"ip\":" + jsonTexto(ip) + "}");
        mudarAviso(L"Conectando ao celular…");
        SOCKET s = conectar(ip, porta);
        std::string motivo;
        if (s == INVALID_SOCKET) motivo = "Não consegui conectar ao celular em " + ip + ". Confira se a tela de webcam está aberta no celular e se os dois estão no mesmo Wi-Fi.";
        else {
            socketAtual = s;
            std::string ola = "CENA-WEBCAM 1 " + eu + "\n";
            std::string resp;
            if (send(s, ola.c_str(), (int)ola.size(), 0) != (int)ola.size() || !lerLinha(s, resp, versao) || resp.rfind("CENA-OK", 0) != 0) {
                motivo = "O celular em " + ip + " não respondeu como o Cena Falada.";
            } else {
                std::string nome = resp.size() > 10 ? resp.substr(10) : "celular";
                while (!nome.empty() && (nome.back() == '\r' || nome.back() == ' ')) nome.pop_back();
                conectado = true;
                avisar("{\"ev\":\"conectado\",\"nome\":" + jsonTexto(nome) + ",\"ip\":" + jsonTexto(ip) + "}");
                mudarAviso(L"Conectado ao " + largo(nome) + L". Esperando a imagem da câmera.");
                uint8_t cab[8];
                while (true) {
                    if (!lerTudo(s, cab, 8, versao)) { motivo = "A conexão com o celular caiu."; break; }
                    if (cab[0] != 'C' || cab[1] != 'F') { motivo = "O celular mandou dados estranhos."; break; }
                    uint32_t tam = ((uint32_t)cab[4] << 24) | ((uint32_t)cab[5] << 16) | ((uint32_t)cab[6] << 8) | cab[7];
                    if (tam == 0 || tam > (32u << 20)) { motivo = "O celular mandou um quadro grande demais."; break; }
                    jpeg.resize(tam);
                    if (!lerTudo(s, jpeg.data(), tam, versao)) { motivo = "A conexão com o celular caiu."; break; }
                    if (dec.decodificar(jpeg.data(), tam, cab[2], (cab[3] & 1) != 0, imagem)) {
                        std::lock_guard<std::mutex> l(travaQuadro);
                        quadroBom.swap(imagem);
                        if (imagem.size() != (size_t)W * H * 3) imagem.resize((size_t)W * H * 3);
                        quadroEm = Relogio::now(); temQuadro = true;
                        recebidos++;
                    }
                }
                { std::lock_guard<std::mutex> l(travaPedido); if (versao != pedidoVersao) motivo = ""; } // foi pedido, não caiu
            }
            socketAtual = INVALID_SOCKET;
            closesocket(s);
        }
        bool estava = conectado.exchange(false);
        { std::lock_guard<std::mutex> l(travaQuadro); temQuadro = false; }
        bool pedidoAtual;
        { std::lock_guard<std::mutex> l(travaPedido); pedidoAtual = versao == pedidoVersao; if (pedidoAtual) pedidoIp.clear(); }
        if (!motivo.empty()) avisar("{\"ev\":\"caiu\",\"texto\":" + jsonTexto(motivo) + ",\"estava\":" + (estava ? "true" : "false") + "}");
        mudarAviso(L"Esperando o celular");
        if (!motivo.empty() && pedidoAtual) std::this_thread::sleep_for(std::chrono::milliseconds(300));
    }
    CoUninitialize();
}

// ---------- câmera virtual ----------

static void camera(scCamera cam) {
    std::vector<uint8_t> espera((size_t)W * H * 3), saida((size_t)W * H * 3);
    int versaoDesenhada = 0;
    bool usando = false;
    auto ultimaMedida = Relogio::now();
    while (!saindo) {
        bool fresco = false;
        {
            std::lock_guard<std::mutex> l(travaQuadro);
            if (temQuadro && Relogio::now() - quadroEm < std::chrono::seconds(3)) { saida = quadroBom; fresco = true; }
        }
        if (!fresco) {
            if (conectado && !temQuadro) mudarAviso(L"Conectado. Esperando a imagem da câmera do celular.");
            else if (conectado) mudarAviso(L"A imagem do celular parou. A câmera do celular fechou ou a tela bloqueou.");
            if (versaoDesenhada != versaoAviso) { versaoDesenhada = versaoAviso; desenharEspera(espera); }
        }
        scSendFrame(cam, fresco ? saida.data() : espera.data()); // dorme até a hora do próximo quadro (30 por segundo)
        bool agora = scIsConnected(cam);
        if (agora != usando) { usando = agora; avisar(std::string("{\"ev\":\"app\",\"usando\":") + (usando ? "true" : "false") + "}"); }
        if (Relogio::now() - ultimaMedida >= std::chrono::seconds(2)) {
            double seg = std::chrono::duration<double>(Relogio::now() - ultimaMedida).count();
            ultimaMedida = Relogio::now();
            int n = recebidos.exchange(0);
            char b[160];
            std::snprintf(b, sizeof b, "{\"ev\":\"medida\",\"qps\":%.1f,\"usando\":%s,\"conectado\":%s}", n / seg, usando ? "true" : "false", conectado ? "true" : "false");
            avisar(b);
        }
    }
}

int main(int argc, char** argv) {
    if (argc >= 3) { W = std::atoi(argv[1]) & ~3; H = std::atoi(argv[2]) & ~3; }
    if (W < 160 || H < 120 || W > 3840 || H > 2160) { W = 1280; H = 720; }
    WSADATA wsa; WSAStartup(MAKEWORD(2, 2), &wsa);
    quadroBom.assign((size_t)W * H * 3, 0);
    scCamera cam = scCreateCamera(W, H, 30.0f);
    if (!cam) {
        avisar("{\"ev\":\"erro\",\"texto\":\"Não consegui criar a câmera Cena Falada. Outro programa Cena Falada já pode estar aberto, ou a instalação não registrou a câmera: instale de novo.\"}");
        return 2;
    }
    avisar("{\"ev\":\"pronta\",\"largura\":" + std::to_string(W) + ",\"altura\":" + std::to_string(H) + "}");
    std::thread tr(rede), tc(camera, cam);
    std::string linha;
    while (std::getline(std::cin, linha)) {
        while (!linha.empty() && (linha.back() == '\r' || linha.back() == ' ')) linha.pop_back();
        if (linha == "sair") break;
        if (linha == "desconectar" || linha.rfind("conectar ", 0) == 0) {
            std::string ip; int porta = 47820;
            if (linha != "desconectar") {
                std::string resto = linha.substr(9);
                size_t e = resto.find(' ');
                ip = resto.substr(0, e);
                if (e != std::string::npos) porta = std::atoi(resto.c_str() + e + 1);
                if (porta <= 0 || porta > 65535) porta = 47820;
            }
            {
                std::lock_guard<std::mutex> l(travaPedido);
                pedidoIp = ip; pedidoPorta = porta; pedidoVersao++;
            }
            SOCKET s = socketAtual;
            if (s != INVALID_SOCKET) shutdown(s, SD_BOTH); // derruba a conexão antiga na hora
            pedidoMudou.notify_all();
        }
    }
    saindo = true;
    pedidoMudou.notify_all();
    SOCKET s = socketAtual;
    if (s != INVALID_SOCKET) shutdown(s, SD_BOTH);
    tr.join(); tc.join();
    scDeleteCamera(cam);
    WSACleanup();
    return 0;
}

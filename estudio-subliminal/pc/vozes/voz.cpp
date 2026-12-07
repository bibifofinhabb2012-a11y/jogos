// Estúdio Subliminal para Windows: as vozes do computador, a voz do NVDA e o M4A.
//
//   voz.exe listar
//       JSON na saída: {"sapi":[{id,nome,idioma}],"onecore":[{id,nome,idioma}]}
//   voz.exe sapi <id do token ou -> <velocidade -10..10> <altura -10..10> <texto.txt> <saida.wav>
//       Vozes SAPI 5 (as "Desktop" da Microsoft e as de outras empresas). A versão de 32 bits do programa
//       fala com as vozes de 32 bits.
//   voz.exe onecore <id ou -> <velocidade 0.5..6> <altura 0..2> <texto.txt> <saida.wav>
//       Vozes do Windows 10 e 11 (as mesmas do Narrador e do NVDA em "Windows OneCore").
//   voz.exe nvda <texto.txt> <saida.wav>
//       Manda o NVDA ler o texto, com a voz e a velocidade que ele estiver usando, e grava só o som do NVDA
//       (captura por programa do Windows). Precisa de nvdaControllerClient.dll na mesma pasta.
//   voz.exe m4a <entrada.wav> <saida.m4a>
//       Codifica em AAC de 192 kbps com o Media Foundation do Windows.
//
// O texto chega num arquivo UTF-8. Erros vão para a saída de erro como "ERRO: motivo", em UTF-8, com código 1.
#include <windows.h>
#include <sapi.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#include <audioclientactivationparams.h>
#include <tlhelp32.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>
#include <wrl/client.h>
#include <wrl/implements.h>
#include <winrt/Windows.Foundation.h>
#include <winrt/Windows.Foundation.Collections.h>
#include <winrt/Windows.Media.SpeechSynthesis.h>
#include <winrt/Windows.Storage.Streams.h>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdint>
#include <string>
#include <thread>
#include <vector>

using Microsoft::WRL::ComPtr;
namespace WRL = Microsoft::WRL;

// ------------------------------------------------------------ texto e erros
static std::string utf8(const std::wstring& w) {
    if (w.empty()) return {};
    int n = WideCharToMultiByte(CP_UTF8, 0, w.data(), (int)w.size(), nullptr, 0, nullptr, nullptr);
    std::string s(n, '\0');
    WideCharToMultiByte(CP_UTF8, 0, w.data(), (int)w.size(), s.data(), n, nullptr, nullptr);
    return s;
}
static std::wstring largo(const std::string& s) {
    if (s.empty()) return {};
    int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), (int)s.size(), nullptr, 0);
    std::wstring w(n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), (int)s.size(), w.data(), n);
    return w;
}
struct Falha { std::wstring motivo; };
[[noreturn]] static void falhar(const std::wstring& motivo, HRESULT hr = S_OK) {
    wchar_t cod[32] = L"";
    if (hr != S_OK) swprintf(cod, 32, L" (código %08lx)", (unsigned long)hr);
    throw Falha{ motivo + cod };
}
static void checar(HRESULT hr, const wchar_t* motivo) { if (FAILED(hr)) falhar(motivo, hr); }

static std::wstring lerTexto(const std::wstring& caminho) {
    FILE* f = _wfopen(caminho.c_str(), L"rb");
    if (!f) falhar(L"não consegui ler o texto");
    std::string s; char buf[4096]; size_t n;
    while ((n = fread(buf, 1, sizeof buf, f)) > 0) s.append(buf, n);
    fclose(f);
    if (s.size() >= 3 && (unsigned char)s[0] == 0xEF && (unsigned char)s[1] == 0xBB && (unsigned char)s[2] == 0xBF) s.erase(0, 3);
    return largo(s);
}
static void gravarArquivo(const std::wstring& caminho, const void* dados, size_t n) {
    FILE* f = _wfopen(caminho.c_str(), L"wb");
    if (!f) falhar(L"não consegui criar o arquivo de som");
    size_t e = fwrite(dados, 1, n, f);
    fclose(f);
    if (e != n) falhar(L"não consegui gravar o arquivo de som (disco cheio?)");
}
static std::wstring escaparXml(const std::wstring& t) {
    std::wstring o;
    for (wchar_t c : t) {
        switch (c) {
            case L'&': o += L"&amp;"; break;
            case L'<': o += L"&lt;"; break;
            case L'>': o += L"&gt;"; break;
            case L'"': o += L"&quot;"; break;
            default: o += c;
        }
    }
    return o;
}
static std::string json(const std::wstring& w) {
    std::string s = utf8(w), o = "\"";
    for (unsigned char c : s) {
        if (c == '"' || c == '\\') { o += '\\'; o += (char)c; }
        else if (c < 0x20) { char b[8]; snprintf(b, sizeof b, "\\u%04x", c); o += b; }
        else o += (char)c;
    }
    return o + "\"";
}
static std::wstring pastaDoPrograma() {
    wchar_t p[MAX_PATH * 2];
    DWORD n = GetModuleFileNameW(nullptr, p, MAX_PATH * 2);
    std::wstring s(p, n);
    return s.substr(0, s.find_last_of(L"\\/") + 1);
}

// ------------------------------------------------------------ WAV
static std::vector<uint8_t> cabecalhoWav(uint32_t taxa, uint16_t canais, uint32_t bytesDados) {
    std::vector<uint8_t> h(44);
    auto p32 = [&](size_t i, uint32_t v) { memcpy(&h[i], &v, 4); };
    auto p16 = [&](size_t i, uint16_t v) { memcpy(&h[i], &v, 2); };
    memcpy(&h[0], "RIFF", 4); p32(4, 36 + bytesDados); memcpy(&h[8], "WAVE", 4);
    memcpy(&h[12], "fmt ", 4); p32(16, 16); p16(20, 1); p16(22, canais); p32(24, taxa);
    p32(28, taxa * canais * 2); p16(32, (uint16_t)(canais * 2)); p16(34, 16);
    memcpy(&h[36], "data", 4); p32(40, bytesDados);
    return h;
}

// ------------------------------------------------------------ listar
static std::wstring idiomaDoLcid(const std::wstring& atributo) {
    // "416" ou "416;409": o primeiro, em hexadecimal
    LCID lcid = (LCID)wcstoul(atributo.c_str(), nullptr, 16);
    wchar_t nome[LOCALE_NAME_MAX_LENGTH] = L"";
    if (lcid && LCIDToLocaleName(lcid, nome, LOCALE_NAME_MAX_LENGTH, 0) > 0) return nome;
    return L"";
}
static void listar() {
    std::string saida = "{\"sapi\":[";
    bool primeiro = true;
    ComPtr<ISpObjectTokenCategory> cat;
    if (SUCCEEDED(CoCreateInstance(CLSID_SpObjectTokenCategory, nullptr, CLSCTX_ALL, IID_PPV_ARGS(&cat))) &&
        SUCCEEDED(cat->SetId(SPCAT_VOICES, FALSE))) {
        ComPtr<IEnumSpObjectTokens> lista;
        if (SUCCEEDED(cat->EnumTokens(nullptr, nullptr, &lista))) {
            ComPtr<ISpObjectToken> t;
            while (lista->Next(1, &t, nullptr) == S_OK) {
                LPWSTR id = nullptr, nome = nullptr, lingua = nullptr;
                t->GetId(&id);
                t->GetStringValue(nullptr, &nome);
                ComPtr<ISpDataKey> attr;
                if (SUCCEEDED(t->OpenKey(L"Attributes", &attr))) attr->GetStringValue(L"Language", &lingua);
                if (id) {
                    if (!primeiro) saida += ",";
                    primeiro = false;
                    saida += "{\"id\":" + json(id) + ",\"nome\":" + json(nome ? nome : id) + ",\"idioma\":" + json(lingua ? idiomaDoLcid(lingua) : L"") + "}";
                }
                CoTaskMemFree(id); CoTaskMemFree(nome); CoTaskMemFree(lingua);
                t.Reset();
            }
        }
    }
    saida += "],\"onecore\":[";
    primeiro = true;
    try {
        using winrt::Windows::Media::SpeechSynthesis::SpeechSynthesizer;
        for (auto const& v : SpeechSynthesizer::AllVoices()) {
            if (!primeiro) saida += ",";
            primeiro = false;
            saida += "{\"id\":" + json(std::wstring(v.Id())) + ",\"nome\":" + json(std::wstring(v.DisplayName())) + ",\"idioma\":" + json(std::wstring(v.Language())) + "}";
        }
    } catch (...) { /* Windows sem as vozes novas */ }
    saida += "]}";
    fwrite(saida.data(), 1, saida.size(), stdout);
}

// ------------------------------------------------------------ SAPI 5
static void falarSapi(const std::wstring& id, long velocidade, long altura, const std::wstring& texto, const std::wstring& saida) {
    ComPtr<ISpVoice> voz;
    checar(CoCreateInstance(CLSID_SpVoice, nullptr, CLSCTX_ALL, IID_PPV_ARGS(&voz)), L"o Windows não abriu as vozes SAPI");
    if (id != L"-" && !id.empty()) {
        ComPtr<ISpObjectToken> token;
        checar(CoCreateInstance(CLSID_SpObjectToken, nullptr, CLSCTX_ALL, IID_PPV_ARGS(&token)), L"o Windows não abriu a voz");
        checar(token->SetId(nullptr, id.c_str(), FALSE), L"esta voz não está mais instalada");
        checar(voz->SetVoice(token.Get()), L"a voz não quis abrir");
    }
    WAVEFORMATEX f = {};
    f.wFormatTag = WAVE_FORMAT_PCM; f.nChannels = 1; f.nSamplesPerSec = 22050; f.wBitsPerSample = 16;
    f.nBlockAlign = 2; f.nAvgBytesPerSec = 44100;
    ComPtr<ISpStream> arq;
    checar(CoCreateInstance(CLSID_SpStream, nullptr, CLSCTX_ALL, IID_PPV_ARGS(&arq)), L"o Windows não abriu o arquivo de som");
    checar(arq->BindToFile(saida.c_str(), SPFM_CREATE_ALWAYS, &SPDFID_WaveFormatEx, &f, 0), L"não consegui criar o arquivo de som");
    checar(voz->SetOutput(arq.Get(), TRUE), L"a voz não aceitou gravar em arquivo");
    voz->SetRate(velocidade < -10 ? -10 : velocidade > 10 ? 10 : velocidade);
    std::wstring xml = L"<pitch absmiddle=\"" + std::to_wstring(altura < -10 ? -10 : altura > 10 ? 10 : altura) + L"\">" + escaparXml(texto) + L"</pitch>";
    HRESULT hr = voz->Speak(xml.c_str(), SPF_IS_XML, nullptr);
    if (FAILED(hr)) hr = voz->Speak(texto.c_str(), SPF_IS_NOT_XML, nullptr);
    arq->Close();
    checar(hr, L"a voz não conseguiu falar a frase");
}

// ------------------------------------------------------------ OneCore (WinRT)
static void falarOneCore(const std::wstring& id, double velocidade, double altura, const std::wstring& texto, const std::wstring& saida) {
    using namespace winrt::Windows::Media::SpeechSynthesis;
    using namespace winrt::Windows::Storage::Streams;
    try {
        SpeechSynthesizer s;
        if (id != L"-" && !id.empty()) {
            bool achou = false;
            for (auto const& v : SpeechSynthesizer::AllVoices()) if (std::wstring(v.Id()) == id) { s.Voice(v); achou = true; break; }
            if (!achou) falhar(L"esta voz não está mais instalada");
        }
        s.Options().SpeakingRate(velocidade < 0.5 ? 0.5 : velocidade > 6 ? 6 : velocidade);
        s.Options().AudioPitch(altura < 0 ? 0 : altura > 2 ? 2 : altura);
        SpeechSynthesisStream st = s.SynthesizeTextToStreamAsync(winrt::hstring(texto)).get();
        uint32_t n = (uint32_t)st.Size();
        DataReader r(st);
        r.LoadAsync(n).get();
        std::vector<uint8_t> b(n);
        r.ReadBytes(b);
        gravarArquivo(saida, b.data(), b.size());
    } catch (winrt::hresult_error const& e) {
        falhar(L"a voz do Windows falhou: " + std::wstring(e.message()), e.code());
    }
}

// ------------------------------------------------------------ NVDA
class Ativacao : public WRL::RuntimeClass<WRL::RuntimeClassFlags<WRL::ClassicCom>, WRL::FtmBase, IActivateAudioInterfaceCompletionHandler> {
public:
    HANDLE pronto = CreateEventW(nullptr, TRUE, FALSE, nullptr);
    HRESULT resultado = E_FAIL;
    ComPtr<IAudioClient> cliente;
    STDMETHOD(ActivateCompleted)(IActivateAudioInterfaceAsyncOperation* op) override {
        HRESULT hrAtivacao = E_FAIL;
        ComPtr<IUnknown> u;
        resultado = op->GetActivateResult(&hrAtivacao, &u);
        if (SUCCEEDED(resultado)) resultado = hrAtivacao;
        if (SUCCEEDED(resultado)) resultado = u.As(&cliente);
        SetEvent(pronto);
        return S_OK;
    }
};

typedef unsigned long(__stdcall* FnNada)();
typedef unsigned long(__stdcall* FnTexto)(const wchar_t*);
typedef unsigned long(__stdcall* FnPid)(unsigned long*);
typedef unsigned long(__stdcall* FnSsml)(const wchar_t*, int, int, unsigned char);

static DWORD procurarNvda() {
    DWORD minhaSessao = 0, sessao = 0, achado = 0;
    ProcessIdToSessionId(GetCurrentProcessId(), &minhaSessao);
    HANDLE snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);
    if (snap == INVALID_HANDLE_VALUE) return 0;
    PROCESSENTRY32W e = { sizeof e };
    for (BOOL ok = Process32FirstW(snap, &e); ok; ok = Process32NextW(snap, &e)) {
        if (_wcsicmp(e.szExeFile, L"nvda.exe") == 0 && ProcessIdToSessionId(e.th32ProcessID, &sessao) && sessao == minhaSessao) { achado = e.th32ProcessID; break; }
    }
    CloseHandle(snap);
    return achado;
}

static void gravarNvda(const std::wstring& texto, const std::wstring& saida) {
    HMODULE dll = LoadLibraryW((pastaDoPrograma() + L"nvdaControllerClient.dll").c_str());
    if (!dll) falhar(L"falta o arquivo nvdaControllerClient.dll junto do programa");
    auto testar = (FnNada)GetProcAddress(dll, "nvdaController_testIfRunning");
    auto calar = (FnNada)GetProcAddress(dll, "nvdaController_cancelSpeech");
    auto falarTexto = (FnTexto)GetProcAddress(dll, "nvdaController_speakText");
    auto pegarPid = (FnPid)GetProcAddress(dll, "nvdaController_getProcessId");
    auto falarSsml = (FnSsml)GetProcAddress(dll, "nvdaController_speakSsml");
    if (!testar || !calar || !falarTexto) falhar(L"o nvdaControllerClient.dll está incompleto");
    if (testar() != 0) falhar(L"o NVDA não está aberto");

    unsigned long pid = 0;
    if (!pegarPid || pegarPid(&pid) != 0 || !pid) pid = procurarNvda();
    if (!pid) falhar(L"não achei o programa do NVDA");

    // captura só o som do NVDA (e dos programas que ele abre, como o das vozes de 32 bits)
    AUDIOCLIENT_ACTIVATION_PARAMS params = {};
    params.ActivationType = AUDIOCLIENT_ACTIVATION_TYPE_PROCESS_LOOPBACK;
    params.ProcessLoopbackParams.TargetProcessId = pid;
    params.ProcessLoopbackParams.ProcessLoopbackMode = PROCESS_LOOPBACK_MODE_INCLUDE_TARGET_PROCESS_TREE;
    PROPVARIANT pv = {};
    pv.vt = VT_BLOB;
    pv.blob.cbSize = sizeof(params);
    pv.blob.pBlobData = reinterpret_cast<BYTE*>(&params);
    ComPtr<Ativacao> ativ = WRL::Make<Ativacao>();
    ComPtr<IActivateAudioInterfaceAsyncOperation> op;
    HRESULT hr = ActivateAudioInterfaceAsync(VIRTUAL_AUDIO_DEVICE_PROCESS_LOOPBACK, __uuidof(IAudioClient), &pv, ativ.Get(), &op);
    if (FAILED(hr)) falhar(L"este Windows não separa o som por programa; precisa do Windows 11 ou do Windows 10 bem atualizado", hr);
    if (WaitForSingleObject(ativ->pronto, 10000) != WAIT_OBJECT_0) falhar(L"o Windows demorou demais para liberar o som");
    if (FAILED(ativ->resultado) || !ativ->cliente) falhar(L"este Windows não separa o som por programa; precisa do Windows 11 ou do Windows 10 bem atualizado", ativ->resultado);

    const uint32_t TAXA = 48000;
    WAVEFORMATEX f = {};
    f.wFormatTag = WAVE_FORMAT_PCM; f.nChannels = 2; f.nSamplesPerSec = TAXA; f.wBitsPerSample = 16;
    f.nBlockAlign = 4; f.nAvgBytesPerSec = TAXA * 4;
    checar(ativ->cliente->Initialize(AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK | AUDCLNT_STREAMFLAGS_EVENTCALLBACK | AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM,
        200000, 0, &f, nullptr), L"o Windows recusou o formato do som");
    HANDLE evento = CreateEventW(nullptr, FALSE, FALSE, nullptr);
    checar(ativ->cliente->SetEventHandle(evento), L"o Windows recusou o aviso de som");
    ComPtr<IAudioCaptureClient> cap;
    checar(ativ->cliente->GetService(IID_PPV_ARGS(&cap)), L"o Windows não entregou a captura");

    // cala o que o NVDA estiver dizendo antes de começar
    calar();
    Sleep(200);
    checar(ativ->cliente->Start(), L"o Windows não começou a captura");

    std::vector<int16_t> mono;
    mono.reserve(TAXA * 20);
    using relogio = std::chrono::steady_clock;
    auto inicio = relogio::now(), ultimoSom = inicio;
    bool ouviu = false, temPosicao = false;
    UINT64 esperado = 0;
    std::atomic<bool> terminouDeFalar{ false };
    std::atomic<bool> esperaFim{ false }; // speakSsml síncrono: sabemos quando o NVDA acabou
    std::wstring textoNvda = texto;
    std::thread fala([&]() {
        bool ok = false;
        if (falarSsml) {
            std::wstring ssml = L"<speak>" + escaparXml(textoNvda) + L"</speak>";
            ok = falarSsml(ssml.c_str(), -1, 0, 0) == 0;
            if (ok) esperaFim = true;
        }
        if (!ok) falarTexto(textoNvda.c_str());
        terminouDeFalar = true;
    });

    auto descartar = [&]() { // os primeiros pedaços podem ser o fim do que foi calado
        UINT32 n = 0;
        while (SUCCEEDED(cap->GetNextPacketSize(&n)) && n > 0) {
            BYTE* d; UINT32 q; DWORD fl;
            if (FAILED(cap->GetBuffer(&d, &q, &fl, nullptr, nullptr))) break;
            cap->ReleaseBuffer(q);
        }
    };
    descartar();

    std::wstring erro;
    for (;;) {
        WaitForSingleObject(evento, 20);
        UINT32 n = 0;
        while (SUCCEEDED(cap->GetNextPacketSize(&n)) && n > 0) {
            BYTE* dados = nullptr; UINT32 quadros = 0; DWORD flags = 0; UINT64 posicao = 0;
            if (FAILED(cap->GetBuffer(&dados, &quadros, &flags, &posicao, nullptr))) break;
            // buraco sem pacotes (o NVDA parou de mandar som no meio da frase): vira silêncio
            if (ouviu && temPosicao && posicao > esperado && posicao - esperado < TAXA * 5) mono.insert(mono.end(), (size_t)(posicao - esperado), 0);
            temPosicao = true; esperado = posicao + quadros;
            const int16_t* s = reinterpret_cast<const int16_t*>(dados);
            int pico = 0;
            for (UINT32 i = 0; i < quadros; i++) {
                int v = (flags & AUDCLNT_BUFFERFLAGS_SILENT) ? 0 : ((int)s[2 * i] + (int)s[2 * i + 1]) / 2;
                int a = v < 0 ? -v : v;
                if (a > pico) pico = a;
                if (ouviu || a > 300) mono.push_back((int16_t)v); // corta o silêncio do começo
                if (a > 300) ouviu = true;
            }
            if (pico > 300) ultimoSom = relogio::now();
            cap->ReleaseBuffer(quadros);
        }
        auto agora = relogio::now();
        auto ms = [&](relogio::time_point t) { return std::chrono::duration_cast<std::chrono::milliseconds>(agora - t).count(); };
        if (!ouviu && ms(inicio) > 12000) { erro = L"o NVDA não falou nada; confira se a fala dele está ligada (NVDA+S muda o modo de fala) e se o volume dele não está no zero"; break; }
        if (ouviu && terminouDeFalar && ms(ultimoSom) > (esperaFim ? 400 : 1200)) break;
        if (ms(inicio) > 180000) break;
    }
    ativ->cliente->Stop();
    if (!terminouDeFalar) calar();
    fala.join();
    if (!erro.empty()) falhar(erro);

    // tira o silêncio do fim, deixando um respiro de 50 ms
    size_t fim = mono.size();
    while (fim > 0 && std::abs((int)mono[fim - 1]) <= 300) fim--;
    fim = std::min(mono.size(), fim + TAXA / 20);
    mono.resize(fim);
    std::vector<uint8_t> wav = cabecalhoWav(TAXA, 1, (uint32_t)(mono.size() * 2));
    wav.insert(wav.end(), reinterpret_cast<uint8_t*>(mono.data()), reinterpret_cast<uint8_t*>(mono.data()) + mono.size() * 2);
    gravarArquivo(saida, wav.data(), wav.size());
}

// ------------------------------------------------------------ M4A (Media Foundation)
static void paraM4a(const std::wstring& entrada, const std::wstring& saida) {
    FILE* f = _wfopen(entrada.c_str(), L"rb");
    if (!f) falhar(L"não consegui abrir o áudio gravado");
    char riff[12];
    if (fread(riff, 1, 12, f) != 12 || memcmp(riff, "RIFF", 4) || memcmp(riff + 8, "WAVE", 4)) { fclose(f); falhar(L"o áudio gravado não é WAV"); }
    uint32_t taxa = 0, tamDados = 0; uint16_t canais = 0, bits = 0;
    for (;;) {
        char id[4]; uint32_t tam;
        if (fread(id, 1, 4, f) != 4 || fread(&tam, 4, 1, f) != 1) { fclose(f); falhar(L"o WAV gravado está incompleto"); }
        if (!memcmp(id, "fmt ", 4)) {
            uint8_t b[64] = {}; fread(b, 1, std::min<uint32_t>(tam, 64), f);
            if (tam > 64) _fseeki64(f, tam - 64, SEEK_CUR);
            memcpy(&canais, b + 2, 2); memcpy(&taxa, b + 4, 4); memcpy(&bits, b + 14, 2);
        } else if (!memcmp(id, "data", 4)) { tamDados = tam; break; }
        else _fseeki64(f, tam + (tam & 1), SEEK_CUR);
    }
    if (bits != 16 || !canais || !taxa) { fclose(f); falhar(L"formato do WAV gravado inesperado"); }

    checar(MFStartup(MF_VERSION), L"o Windows não abriu o Media Foundation");
    ComPtr<IMFAttributes> at;
    MFCreateAttributes(&at, 1);
    at->SetGUID(MF_TRANSCODE_CONTAINERTYPE, MFTranscodeContainerType_MPEG4);
    ComPtr<IMFSinkWriter> w;
    HRESULT hr = MFCreateSinkWriterFromURL(saida.c_str(), nullptr, at.Get(), &w);
    if (FAILED(hr)) { fclose(f); falhar(L"não consegui criar o arquivo M4A", hr); }
    ComPtr<IMFMediaType> tipoSaida, tipoEntrada;
    MFCreateMediaType(&tipoSaida);
    tipoSaida->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Audio);
    tipoSaida->SetGUID(MF_MT_SUBTYPE, MFAudioFormat_AAC);
    tipoSaida->SetUINT32(MF_MT_AUDIO_BITS_PER_SAMPLE, 16);
    tipoSaida->SetUINT32(MF_MT_AUDIO_SAMPLES_PER_SECOND, taxa);
    tipoSaida->SetUINT32(MF_MT_AUDIO_NUM_CHANNELS, canais);
    tipoSaida->SetUINT32(MF_MT_AUDIO_AVG_BYTES_PER_SECOND, 24000); // 192 kbps
    DWORD fluxo = 0;
    hr = w->AddStream(tipoSaida.Get(), &fluxo);
    if (FAILED(hr)) { fclose(f); falhar(L"o codificador AAC do Windows recusou o formato", hr); }
    MFCreateMediaType(&tipoEntrada);
    tipoEntrada->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Audio);
    tipoEntrada->SetGUID(MF_MT_SUBTYPE, MFAudioFormat_PCM);
    tipoEntrada->SetUINT32(MF_MT_AUDIO_BITS_PER_SAMPLE, 16);
    tipoEntrada->SetUINT32(MF_MT_AUDIO_SAMPLES_PER_SECOND, taxa);
    tipoEntrada->SetUINT32(MF_MT_AUDIO_NUM_CHANNELS, canais);
    tipoEntrada->SetUINT32(MF_MT_AUDIO_BLOCK_ALIGNMENT, canais * 2);
    tipoEntrada->SetUINT32(MF_MT_AUDIO_AVG_BYTES_PER_SECOND, taxa * canais * 2);
    hr = w->SetInputMediaType(fluxo, tipoEntrada.Get(), nullptr);
    if (FAILED(hr)) { fclose(f); falhar(L"o codificador AAC do Windows recusou a entrada", hr); }
    hr = w->BeginWriting();
    if (FAILED(hr)) { fclose(f); falhar(L"o codificador AAC não começou", hr); }

    const uint32_t bloco = taxa * canais * 2; // um segundo
    std::vector<uint8_t> buf(bloco);
    uint64_t lidos = 0;
    LONGLONG tempo = 0;
    while (lidos < tamDados) {
        size_t quer = (size_t)std::min<uint64_t>(bloco, tamDados - lidos);
        size_t n = fread(buf.data(), 1, quer, f);
        if (n == 0) break;
        n -= n % (canais * 2);
        lidos += n;
        ComPtr<IMFMediaBuffer> mb;
        MFCreateMemoryBuffer((DWORD)n, &mb);
        BYTE* p = nullptr;
        mb->Lock(&p, nullptr, nullptr); memcpy(p, buf.data(), n); mb->Unlock();
        mb->SetCurrentLength((DWORD)n);
        ComPtr<IMFSample> s;
        MFCreateSample(&s);
        s->AddBuffer(mb.Get());
        LONGLONG dur = (LONGLONG)(n / (canais * 2)) * 10000000LL / taxa;
        s->SetSampleTime(tempo); s->SetSampleDuration(dur);
        tempo += dur;
        hr = w->WriteSample(fluxo, s.Get());
        if (FAILED(hr)) { fclose(f); falhar(L"o codificador AAC parou no meio", hr); }
    }
    fclose(f);
    hr = w->Finalize();
    MFShutdown();
    checar(hr, L"não consegui fechar o arquivo M4A");
}

// ------------------------------------------------------------
int wmain(int argc, wchar_t** argv) {
    try {
        winrt::init_apartment(winrt::apartment_type::multi_threaded);
        std::wstring cmd = argc > 1 ? argv[1] : L"";
        if (cmd == L"listar") listar();
        else if (cmd == L"sapi" && argc == 7) falarSapi(argv[2], _wtol(argv[3]), _wtol(argv[4]), lerTexto(argv[5]), argv[6]);
        else if (cmd == L"onecore" && argc == 7) falarOneCore(argv[2], _wtof(argv[3]), _wtof(argv[4]), lerTexto(argv[5]), argv[6]);
        else if (cmd == L"nvda" && argc == 4) gravarNvda(lerTexto(argv[2]), argv[3]);
        else if (cmd == L"m4a" && argc == 4) paraM4a(argv[2], argv[3]);
        else falhar(L"uso errado do programa de voz");
        fflush(stdout);
        return 0;
    } catch (Falha const& e) {
        std::string s = "ERRO: " + utf8(e.motivo) + "\n";
        fwrite(s.data(), 1, s.size(), stderr);
        return 1;
    } catch (winrt::hresult_error const& e) {
        std::string s = "ERRO: " + utf8(std::wstring(e.message())) + "\n";
        fwrite(s.data(), 1, s.size(), stderr);
        return 1;
    } catch (...) {
        fputs("ERRO: falha inesperada no programa de voz\n", stderr);
        return 1;
    }
}

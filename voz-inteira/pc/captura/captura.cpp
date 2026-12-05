// Captura o som que toca no Windows, menos o de um programa (e dos filhos dele).
// Uso: captura.exe <id do processo a excluir>
// Saída: PCM 48 kHz, estéreo, 16 bits, sem cabeçalho, na saída padrão.
// Na saída de erro: "OK" quando começou, ou "ERRO: motivo".
// Usa a captura por processo do Windows (AUDIOCLIENT_ACTIVATION_TYPE_PROCESS_LOOPBACK).
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#include <audioclientactivationparams.h>
#include <wrl/implements.h>
#include <cstdio>
#include <cstdlib>
#include <vector>
#include <fcntl.h>
#include <io.h>

using Microsoft::WRL::ComPtr;
using namespace Microsoft::WRL;

class Ativacao : public RuntimeClass<RuntimeClassFlags<ClassicCom>, FtmBase, IActivateAudioInterfaceCompletionHandler> {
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

static int erro(const char* motivo, HRESULT hr) {
    fprintf(stderr, "ERRO: %s (código %08lx)\n", motivo, (unsigned long)hr);
    fflush(stderr);
    return 1;
}

int main(int argc, char** argv) {
    if (argc < 2) return erro("falta o número do processo", E_INVALIDARG);
    DWORD processo = strtoul(argv[1], nullptr, 10);
    _setmode(_fileno(stdout), _O_BINARY);
    HRESULT hr = CoInitializeEx(nullptr, COINIT_MULTITHREADED);
    if (FAILED(hr)) return erro("o Windows não iniciou o som", hr);

    AUDIOCLIENT_ACTIVATION_PARAMS params = {};
    params.ActivationType = AUDIOCLIENT_ACTIVATION_TYPE_PROCESS_LOOPBACK;
    params.ProcessLoopbackParams.TargetProcessId = processo;
    params.ProcessLoopbackParams.ProcessLoopbackMode = PROCESS_LOOPBACK_MODE_EXCLUDE_TARGET_PROCESS_TREE;
    PROPVARIANT pv = {};
    pv.vt = VT_BLOB;
    pv.blob.cbSize = sizeof(params);
    pv.blob.pBlobData = reinterpret_cast<BYTE*>(&params);

    ComPtr<Ativacao> ativ = Make<Ativacao>();
    ComPtr<IActivateAudioInterfaceAsyncOperation> op;
    hr = ActivateAudioInterfaceAsync(VIRTUAL_AUDIO_DEVICE_PROCESS_LOOPBACK, __uuidof(IAudioClient), &pv, ativ.Get(), &op);
    if (FAILED(hr)) return erro("este Windows não separa o som por programa; precisa do Windows 11, ou do Windows 10 bem atualizado", hr);
    if (WaitForSingleObject(ativ->pronto, 10000) != WAIT_OBJECT_0) return erro("o Windows demorou demais para liberar o som", E_FAIL);
    if (FAILED(ativ->resultado) || !ativ->cliente) return erro("este Windows não separa o som por programa; precisa do Windows 11, ou do Windows 10 bem atualizado", ativ->resultado);

    WAVEFORMATEX f = {};
    f.wFormatTag = WAVE_FORMAT_PCM;
    f.nChannels = 2;
    f.nSamplesPerSec = 48000;
    f.wBitsPerSample = 16;
    f.nBlockAlign = f.nChannels * f.wBitsPerSample / 8;
    f.nAvgBytesPerSec = f.nSamplesPerSec * f.nBlockAlign;
    hr = ativ->cliente->Initialize(AUDCLNT_SHAREMODE_SHARED,
        AUDCLNT_STREAMFLAGS_LOOPBACK | AUDCLNT_STREAMFLAGS_EVENTCALLBACK | AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM,
        200000, 0, &f, nullptr);
    if (FAILED(hr)) return erro("o Windows recusou o formato do som", hr);

    HANDLE evento = CreateEventW(nullptr, FALSE, FALSE, nullptr);
    hr = ativ->cliente->SetEventHandle(evento);
    if (FAILED(hr)) return erro("o Windows recusou o aviso de som", hr);
    ComPtr<IAudioCaptureClient> cap;
    hr = ativ->cliente->GetService(IID_PPV_ARGS(&cap));
    if (FAILED(hr)) return erro("o Windows não entregou a captura", hr);
    hr = ativ->cliente->Start();
    if (FAILED(hr)) return erro("o Windows não começou a captura", hr);
    fprintf(stderr, "OK\n");
    fflush(stderr);

    std::vector<BYTE> silencio;
    for (;;) {
        WaitForSingleObject(evento, 1000);
        UINT32 n = 0;
        while (SUCCEEDED(cap->GetNextPacketSize(&n)) && n > 0) {
            BYTE* dados = nullptr; UINT32 quadros = 0; DWORD flags = 0;
            if (FAILED(cap->GetBuffer(&dados, &quadros, &flags, nullptr, nullptr))) break;
            size_t bytes = (size_t)quadros * f.nBlockAlign;
            if (flags & AUDCLNT_BUFFERFLAGS_SILENT) { silencio.assign(bytes, 0); dados = silencio.data(); }
            size_t escrito = fwrite(dados, 1, bytes, stdout);
            cap->ReleaseBuffer(quadros);
            if (escrito != bytes) return 0; // o Voz Inteira fechou a captura
        }
        if (fflush(stdout) != 0) return 0;
    }
}

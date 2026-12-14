// Zig's optimized builds define NDEBUG; the packaged --self-test must still check results.
#undef NDEBUG
#include <assert.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

enum { sampleCount = 4096, bands = 64 };
static float history[sampleCount], window[sampleCount];
static float cosine[sampleCount / 2], sine[sampleCount / 2];

static void prepare(void) {
    for (int i = 0; i < sampleCount / 2; i++) {
        double angle = 2 * 3.141592653589793 * i / sampleCount;
        cosine[i] = (float)cos(angle);
        sine[i] = (float)-sin(angle);
        window[i] = 0.5f - 0.5f * cosine[i];
        window[i + sampleCount / 2] = 0.5f + 0.5f * cosine[i];
    }
}

// Match the macOS tap's Hann window, forward FFT and -70 dBFS gate.
static void analyze(double rate, uint8_t *frame) {
    float real[sampleCount], imag[sampleCount] = {0};
    for (int i = 0, j = 0; i < sampleCount; i++) {
        real[j] = history[i] * window[i];
        int bit = sampleCount / 2;
        while (j & bit) { j ^= bit; bit >>= 1; }
        j |= bit;
    }
    for (int size = 2; size <= sampleCount; size *= 2) {
        for (int start = 0; start < sampleCount; start += size) {
            for (int i = 0; i < size / 2; i++) {
                int a = start + i, b = a + size / 2, k = i * (sampleCount / size);
                float x = real[b] * cosine[k] - imag[b] * sine[k];
                float y = real[b] * sine[k] + imag[b] * cosine[k];
                real[b] = real[a] - x;
                imag[b] = imag[a] - y;
                real[a] += x;
                imag[a] += y;
            }
        }
    }
    double step = log1p((fmin(rate / 2, 16000) - 25) / 100) / bands;
    int first = (int)fmax(1, round(25 * sampleCount / rate));
    for (int i = 0; i < bands; i++) {
        int end = (int)round((25 + 100 * expm1((i + 1) * step)) * sampleCount / rate);
        float peak = 0;
        for (int j = first; j == first || j < end; j++)
            peak = fmaxf(peak, real[j] * real[j] + imag[j] * imag[j]);
        first = end < 1 ? 1 : end;
        float db = 10 * log10f(fmaxf(1e-9f, peak * (16.0f / (sampleCount * sampleCount))));
        frame[i] = (uint8_t)fminf(255, fmaxf(0, (db + 70) * 255 / 70));
    }
}

// Zero bytes per sample denotes Float32; PCM samples are little-endian and left-aligned.
static float sample(const uint8_t *p, unsigned pcmBytes) {
    if (!pcmBytes) {
        float value;
        memcpy(&value, p, sizeof value);
        return isfinite(value) ? value : 0;
    }
    if (pcmBytes == 1) return (p[0] - 128) / 128.0f;
    uint32_t value = 0;
    memcpy(&value, p, pcmBytes);
    return (int32_t)(value << (32 - 8 * pcmBytes)) / 2147483648.0f;
}

static void collect(const uint8_t *data, unsigned count, unsigned channels, unsigned pcmBytes) {
    unsigned stride = pcmBytes ? pcmBytes : sizeof(float);
    if (count > sampleCount) {
        if (data) data += (size_t)(count - sampleCount) * channels * stride;
        count = sampleCount;
    }
    memmove(history, history + count, (sampleCount - count) * sizeof(float));
    for (unsigned i = sampleCount - count; i < sampleCount; i++) {
        float sum = 0;
        if (data) {
            for (unsigned c = 0; c < channels; c++, data += stride) sum += sample(data, pcmBytes);
        }
        history[i] = sum / channels;
    }
}

static void selfTest(void) {
    uint8_t frame[bands];
    const uint8_t stereo[] = {0x00, 0x80, 0x00, 0x40};
    collect(stereo, 1, 2, 2);
    assert(history[sampleCount - 1] == -0.25f);
    assert(sample((uint8_t[]){0, 0, 128}, 3) == -1);
    assert(sample((uint8_t[]){0, 0, 0, 64}, 4) == 0.5f);
    float tone[sampleCount];
    int last = -1;
    for (int hz = 100; hz <= 10000; hz *= 10) {
        for (int i = 0; i < sampleCount; i++) tone[i] = (float)sin(2 * 3.141592653589793 * hz * i / 48000);
        collect((const uint8_t *)tone, sampleCount, 1, 0);
        analyze(48000, frame);
        int peak = 0;
        for (int i = 1; i < bands; i++) if (frame[i] > frame[peak]) peak = i;
        assert(peak > last && frame[peak] >= 248);
        last = peak;
        for (int i = 0; i < sampleCount; i++) history[i] *= 0.01f;
        analyze(48000, frame);
        assert(frame[peak] > 100 && frame[peak] < 115);
    }
    collect(NULL, sampleCount, 2, 0);
    analyze(48000, frame);
    for (int i = 0; i < bands; i++) assert(frame[i] == 0);
    puts("PulseAudio (Windows DSP): self-test passed");
}

#ifdef _WIN32
#define COBJMACROS
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <initguid.h>
#include <mmdeviceapi.h>
#include <audioclient.h>
#include <ks.h>
#include <ksmedia.h>

static int formatBytes(const WAVEFORMATEX *format) {
    unsigned tag = format->wFormatTag, bits = format->wBitsPerSample;
    if (!format->nChannels || format->nSamplesPerSec < 8000 ||
        format->nBlockAlign * 8u != format->nChannels * bits) return -1;
    if (tag == WAVE_FORMAT_EXTENSIBLE) {
        if (format->cbSize < sizeof(WAVEFORMATEXTENSIBLE) - sizeof(WAVEFORMATEX)) return -1;
        const GUID *type = &((const WAVEFORMATEXTENSIBLE *)format)->SubFormat;
        if (IsEqualGUID(type, &KSDATAFORMAT_SUBTYPE_IEEE_FLOAT)) tag = WAVE_FORMAT_IEEE_FLOAT;
        else if (IsEqualGUID(type, &KSDATAFORMAT_SUBTYPE_PCM)) tag = WAVE_FORMAT_PCM;
        else return -1;
    }
    if (tag == WAVE_FORMAT_IEEE_FLOAT && bits == 32) return 0;
    if (tag == WAVE_FORMAT_PCM && bits >= 8 && bits <= 32 && bits % 8 == 0) return (int)bits / 8;
    return -1;
}

static HRESULT stream(IAudioCaptureClient *input, const WAVEFORMATEX *format, unsigned pcmBytes) {
    HANDLE output = GetStdHandle(STD_OUTPUT_HANDLE);
    for (;;) {
        Sleep(33);
        int received = 0;
        for (;;) {
            BYTE *data;
            UINT32 count;
            DWORD flags;
            HRESULT hr = IAudioCaptureClient_GetBuffer(input, &data, &count, &flags, NULL, NULL);
            if (hr == AUDCLNT_S_BUFFER_EMPTY) break;
            if (FAILED(hr)) return hr;
            if (flags & AUDCLNT_BUFFERFLAGS_DATA_DISCONTINUITY) memset(history, 0, sizeof history);
            collect((flags & AUDCLNT_BUFFERFLAGS_SILENT) ? NULL : data, count, format->nChannels, pcmBytes);
            hr = IAudioCaptureClient_ReleaseBuffer(input, count);
            if (FAILED(hr)) return hr;
            received = 1;
        }
        // Loopback may deliver no packets at all when nothing is playing.
        uint8_t frame[bands] = {0};
        if (received) analyze(format->nSamplesPerSec, frame);
        else memset(history, 0, sizeof history);
        DWORD written;
        if (!WriteFile(output, frame, sizeof frame, &written, NULL)) {
            DWORD error = GetLastError();
            return error == ERROR_BROKEN_PIPE ? S_OK : HRESULT_FROM_WIN32(error);
        }
        if (written != sizeof frame) return E_FAIL;
    }
}

static HRESULT capture(void) {
    IMMDeviceEnumerator *devices = NULL;
    IMMDevice *device = NULL;
    IAudioClient *client = NULL;
    IAudioCaptureClient *input = NULL;
    WAVEFORMATEX *format = NULL;
    HRESULT hr = CoInitializeEx(NULL, COINIT_APARTMENTTHREADED);
    if (FAILED(hr)) return hr;
#define CHECK(call) do { hr = (call); if (FAILED(hr)) goto cleanup; } while (0)
    CHECK(CoCreateInstance(&CLSID_MMDeviceEnumerator, NULL, CLSCTX_ALL,
                           &IID_IMMDeviceEnumerator, (void **)&devices));
    CHECK(IMMDeviceEnumerator_GetDefaultAudioEndpoint(devices, eRender, eConsole, &device));
    CHECK(IMMDevice_Activate(device, &IID_IAudioClient, CLSCTX_ALL, NULL, (void **)&client));
    CHECK(IAudioClient_GetMixFormat(client, &format));
    int pcmBytes = formatBytes(format);
    if (pcmBytes < 0) { hr = AUDCLNT_E_UNSUPPORTED_FORMAT; goto cleanup; }
    CHECK(IAudioClient_Initialize(client, AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK,
                                  1000000, 0, format, NULL));
    CHECK(IAudioClient_GetService(client, &IID_IAudioCaptureClient, (void **)&input));
    CHECK(IAudioClient_Start(client));
    hr = stream(input, format, (unsigned)pcmBytes);
    IAudioClient_Stop(client);
cleanup:
    if (input) IAudioCaptureClient_Release(input);
    CoTaskMemFree(format);
    if (client) IAudioClient_Release(client);
    if (device) IMMDevice_Release(device);
    if (devices) IMMDeviceEnumerator_Release(devices);
    CoUninitialize();
    return hr;
}
#endif

int main(int argc, char **argv) {
    prepare();
    if (argc == 2 && strcmp(argv[1], "--self-test") == 0) { selfTest(); return 0; }
#ifdef _WIN32
    if (argc == 1) {
        HRESULT hr = capture();
        if (SUCCEEDED(hr)) return 0;
        fprintf(stderr, "WASAPI loopback failed: 0x%08lx\n", (unsigned long)hr);
        return 1;
    }
#endif
    fprintf(stderr, "Usage: PulseAudio.exe [--self-test]\n");
    return 2;
}

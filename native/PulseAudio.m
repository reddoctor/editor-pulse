#import <Accelerate/Accelerate.h>
#import <CoreAudio/CoreAudio.h>
#import <CoreAudio/AudioHardwareTapping.h>
#import <CoreAudio/CATapDescription.h>
#import <Foundation/Foundation.h>
#include <assert.h>
#include <fcntl.h>
#include <poll.h>
#include <pthread.h>
#include <signal.h>
#include <unistd.h>

enum { logSize = 12, sampleCount = 1 << logSize, bands = 64 };
static float history[sampleCount], window[sampleCount];
static FFTSetup fft;
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static bool fresh;
static volatile sig_atomic_t stopping;

static void stop(int signum) { (void)signum; stopping = 1; }

// The real-time callback must never wait on analysis or the IDE's pipe.
static OSStatus collect(AudioDeviceID device, const AudioTimeStamp *now,
                        const AudioBufferList *input, const AudioTimeStamp *inTime,
                        AudioBufferList *output, const AudioTimeStamp *outTime, void *context) {
    (void)device; (void)now; (void)inTime; (void)output; (void)outTime; (void)context;
    if (!input || !input->mNumberBuffers) return noErr;
    const AudioBuffer *buffer = &input->mBuffers[0];
    if (!buffer->mData || !buffer->mDataByteSize || pthread_mutex_trylock(&lock)) return noErr;
    size_t bytes = MIN(sizeof history, buffer->mDataByteSize);
    memmove(history, (char *)history + bytes, sizeof history - bytes);
    memcpy((char *)history + sizeof history - bytes,
           (char *)buffer->mData + buffer->mDataByteSize - bytes, bytes);
    fresh = true;
    pthread_mutex_unlock(&lock);
    return noErr;
}

static void analyze(float *samples, double rate, uint8_t *frame) {
    float imag[sampleCount] = {0}, power[sampleCount / 2];
    DSPSplitComplex spectrum = {samples, imag};
    vDSP_vmul(samples, 1, window, 1, samples, 1, sampleCount);
    vDSP_fft_zip(fft, &spectrum, 1, logSize, FFT_FORWARD);
    vDSP_zvmags(&spectrum, 1, power, 1, sampleCount / 2);

    // Near-linear spacing in the bass, logarithmic spacing in the treble.
    double step = log1p((MIN(rate / 2, 16000) - 25) / 100) / bands;
    int first = MAX(1, (int)round(25 * sampleCount / rate));
    for (int i = 0; i < bands; i++) {
        int end = (int)round((25 + 100 * expm1((i + 1) * step)) * sampleCount / rate);
        float peak;
        vDSP_maxv(power + first, 1, &peak, MAX(1, end - first));
        first = MAX(1, end);
        // A full-scale sine's Hann-windowed peak magnitude is N/4. Gate below -70 dBFS.
        float db = 10 * log10f(fmaxf(1e-9f, peak * (16.0f / (sampleCount * sampleCount))));
        frame[i] = (uint8_t)fminf(255, fmaxf(0, (db + 70) * 255 / 70));
    }
}

static void selfTest(void) {
    float samples[sampleCount] = {0};
    uint8_t frame[bands];
    analyze(samples, 48000, frame);
    for (int i = 0; i < bands; i++) assert(frame[i] == 0);
    int last = -1;
    for (int hz = 100; hz <= 10000; hz *= 10) {
        for (int i = 0; i < sampleCount; i++) samples[i] = sin(2 * M_PI * hz * i / 48000);
        analyze(samples, 48000, frame);
        int peak = 0;
        for (int i = 1; i < bands; i++) if (frame[i] > frame[peak]) peak = i;
        assert(peak > last && frame[peak] >= 248);
        last = peak;
        for (int i = 0; i < sampleCount; i++) samples[i] = 0.01 * sin(2 * M_PI * hz * i / 48000);
        analyze(samples, 48000, frame);
        assert(frame[peak] > 100 && frame[peak] < 115);
    }
    puts("PulseAudio: self-test passed");
}

static int stream(double rate) {
    struct pollfd parent = {STDIN_FILENO, POLLIN, 0};
    if (fcntl(STDOUT_FILENO, F_SETFL, O_NONBLOCK) == -1) { perror("fcntl"); return 1; }
    while (!stopping) {
        int state = poll(&parent, 1, 33);
        if (state > 0 || stopping) break;
        if (state < 0) {
            if (errno == EINTR) continue;
            perror("poll"); return 1;
        }
        float samples[sampleCount];
        pthread_mutex_lock(&lock);
        bool received = fresh;
        fresh = false;
        if (received) memcpy(samples, history, sizeof history);
        pthread_mutex_unlock(&lock);
        uint8_t frame[bands] = {0};
        if (received) analyze(samples, rate, frame);
        ssize_t written = write(STDOUT_FILENO, frame, sizeof frame);
        if (written < 0 && (errno == EAGAIN || errno == EINTR)) continue;
        if (written < 0 && errno == EPIPE) break;
        if (written != sizeof frame) { perror("write"); return 1; }
    }
    return 0;
}

static bool failed(OSStatus status, const char *operation) {
    if (status) fprintf(stderr, "%s: Core Audio error %d\n", operation, (int)status);
    return status != noErr;
}

static int capture(void) {
    CATapDescription *desc = [[CATapDescription alloc] initMonoGlobalTapButExcludeProcesses:@[]];
    desc.name = @"PulseAudio";
    desc.privateTap = YES;
    desc.muteBehavior = CATapUnmuted;
    AudioObjectID tap = kAudioObjectUnknown, device = kAudioObjectUnknown;
    AudioDeviceIOProcID io = NULL;
    if (failed(AudioHardwareCreateProcessTap(desc, &tap), "Create tap")) return 1;
    @try {
        NSDictionary *config = @{
            @kAudioAggregateDeviceNameKey: desc.name,
            @kAudioAggregateDeviceUIDKey: NSUUID.UUID.UUIDString,
            @kAudioAggregateDeviceIsPrivateKey: @YES,
            @kAudioAggregateDeviceTapListKey: @[@{@kAudioSubTapUIDKey: desc.UUID.UUIDString,
                                                  @kAudioSubTapDriftCompensationKey: @YES}]
        };
        if (failed(AudioHardwareCreateAggregateDevice((__bridge CFDictionaryRef)config, &device),
                   "Create aggregate device")) return 1;
        AudioObjectPropertyAddress address = {kAudioDevicePropertyStreamFormat,
            kAudioObjectPropertyScopeInput, kAudioObjectPropertyElementMain};
        AudioStreamBasicDescription format = {0};
        UInt32 size = sizeof format;
        if (failed(AudioObjectGetPropertyData(device, &address, 0, NULL, &size, &format),
                   "Read input format")) return 1;
        if (format.mFormatID != kAudioFormatLinearPCM || !(format.mFormatFlags & kAudioFormatFlagIsFloat)
            || format.mChannelsPerFrame != 1 || format.mBytesPerFrame != sizeof(float)
            || !isfinite(format.mSampleRate) || format.mSampleRate < 8000) {
            fprintf(stderr, "Expected a mono Float32 audio tap\n"); return 1;
        }
        if (failed(AudioDeviceCreateIOProcID(device, collect, NULL, &io), "Register tap callback")) return 1;
        if (failed(AudioDeviceStart(device, io), "Start tap")) return 1;
        return stream(format.mSampleRate);
    } @finally {
        if (io) {
            AudioDeviceStop(device, io);
            AudioDeviceDestroyIOProcID(device, io);
        }
        if (device) AudioHardwareDestroyAggregateDevice(device);
        AudioHardwareDestroyProcessTap(tap);
    }
}

int main(int argc, char **argv) {
    @autoreleasepool {
        signal(SIGTERM, stop);
        signal(SIGINT, stop);
        signal(SIGPIPE, SIG_IGN);
        fft = vDSP_create_fftsetup(logSize, kFFTRadix2);
        if (!fft) { fprintf(stderr, "FFT setup failed\n"); return 1; }
        vDSP_hann_window(window, sampleCount, vDSP_HANN_DENORM);
        int status = 0;
        if (argc == 2 && strcmp(argv[1], "--self-test") == 0) selfTest();
        else if (argc == 1) status = capture();
        else { fprintf(stderr, "Usage: PulseAudio [--self-test]\n"); status = 2; }
        vDSP_destroy_fftsetup(fft);
        return status;
    }
}

// Offline test driver only. Arguments are known test files. Do not use private speech.
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include "tinyasr.h"

static int emit(const char *events) {
    if (!events) return -1;
    if (strcmp(events, "[]")) puts(events);
    return 0;
}

int main(int argc, char **argv) {
    if (argc != 5 || tinyasr_version() != 10) return 1;
    tinyasr_models *model = tinyasr_load_file(argv[1], argv[2], NULL, 0);
    if (!model) return 2;
    tinyasr_session *session = tinyasr_session_new(model, argv[3], NULL, 1, 1, NULL, 0);
    if (!session) return 3;
    FILE *audio = fopen(argv[4], "rb");
    if (!audio) return 4;
    int16_t pcm[320];
    float samples[320];
    size_t n;
    while ((n = fread(pcm, sizeof(int16_t), 320, audio))) {
        for (size_t i = 0; i < n; ++i) samples[i] = pcm[i] / 32768.0f;
        if (emit(tinyasr_session_push(session, samples, n))) return 5;
    }
    int status = ferror(audio) || emit(tinyasr_session_finish(session));
    fclose(audio);
    tinyasr_session_free(session);
    tinyasr_free(model);
    return status;
}

"""Generate a second, independent set of synthetic wake inputs, without a microphone.

Use espeakng-loader 0.2.4, NumPy and SciPy. Run with a fresh directory, then
run the compiled WakeCheck against these files from that directory in hey mode.
No voices, speech samples or speech library are linked into the Android app.
"""
from ctypes import CFUNCTYPE, POINTER, c_int, c_short, c_void_p, string_at
import os
from pathlib import Path
import sys

import espeakng_loader
import numpy as np
from scipy.signal import resample_poly

dest = Path(sys.argv[1])
dest.mkdir(parents=True, exist_ok=False)
speech = espeakng_loader.load_library()
rate = speech.espeak_Initialize(2, 0, os.fsencode(Path(espeakng_loader.get_data_path()).parent), 0)
if rate <= 0:
    raise RuntimeError("eSpeak initialization failed")
buffer = bytearray()

@CFUNCTYPE(c_int, POINTER(c_short), c_int, c_void_p)
def capture(data, length, events):
    if data and length:
        buffer.extend(string_at(data, length * 2))
    return 0

speech.espeak_SetSynthCallback(capture)
examples = [(168, 50), (158, 50), (178, 50), (145, 53), (189, 48), (172, 51)]
prompts = ["hey habble"] * 6 + [
    "able", "turn it up", "play another", "hey apple", "say hello",
    "hubble", "how are you", "hey rabbit", "open settings", "rain is coming",
    "take a look", "handle", "table", "hey google", "play music",
    "i have a question", "speed one", "hello again", "enable",
    "hey basil", "hey pebble", "hey people", "hey bumble", "hey buddy",
    "hey baby", "hey wolf",
]
assert len(prompts) == 32
for key, voice in zip(["us", "uk", "scot", "alto"], ["en-us", "en", "en-GB-scotland", "en-us+f3"]):
    if speech.espeak_SetVoiceByName(voice.encode()) != 0:
        raise RuntimeError(voice)
    for number, prompt in enumerate(prompts):
        speed, pitch = examples[number] if number < len(examples) else (168, 50)
        speech.espeak_SetParameter(1, speed, 0)
        speech.espeak_SetParameter(3, pitch, 0)
        buffer.clear()
        if speech.espeak_Synth(prompt.encode(), len(prompt) + 1, 0, 1, 0, 1, None, None) != 0:
            raise RuntimeError(prompt)
        values = np.frombuffer(bytes(buffer), dtype='<i2').astype(np.float64)
        samples = resample_poly(values, 16000, rate)
        samples.clip(-32768, 32767).astype('<i2').tofile(dest / (key + str(number) + ".pcm"))
speech.espeak_Terminate()

#!/usr/bin/env python3
"""Generate an original, royalty-free Yemeni-inspired instrumental demo for MUSIFY.
This is a procedural composition, not a recording or reproduction of an existing song.
"""
import math
import os
import wave
from array import array

SAMPLE_RATE = 22050
DURATION = 12.0
OUTPUT = "app/src/main/assets/music/yemeni_oud_demo.wav"
NOTES = [220.00, 233.08, 277.18, 293.66, 329.63, 349.23, 415.30, 440.00,
         415.30, 349.23, 329.63, 293.66, 277.18, 233.08]

def main():
    os.makedirs(os.path.dirname(OUTPUT), exist_ok=True)
    count = int(SAMPLE_RATE * DURATION)
    left = [0.0] * count
    right = [0.0] * count
    step = 0.42
    for index in range(math.ceil(DURATION / step)):
        start = int(index * step * SAMPLE_RATE)
        length = min(int(0.39 * SAMPLE_RATE), count - start)
        frequency = NOTES[index % len(NOTES)]
        for n in range(length):
            t = n / SAMPLE_RATE
            envelope = math.exp(-t * 5.5) * (1.0 - math.exp(-t * 80.0))
            tone = (math.sin(2 * math.pi * frequency * t)
                    + 0.30 * math.sin(4 * math.pi * frequency * t)
                    + 0.10 * math.sin(6 * math.pi * frequency * t))
            sample = 0.27 * tone * envelope
            left[start + n] += sample
            right[start + n] += sample * 0.98
    for n in range(count):
        t = n / SAMPLE_RATE
        drone = 0.035 * math.sin(2 * math.pi * 110 * t)
        left[n] += drone
        right[n] += drone
    fade = int(0.7 * SAMPLE_RATE)
    for n in range(fade):
        gain = n / max(1, fade)
        left[n] *= gain
        right[n] *= gain
        left[count - 1 - n] *= gain
        right[count - 1 - n] *= gain
    pcm = array("h")
    for l, r in zip(left, right):
        l = math.tanh(l * 1.7) * 0.82
        r = math.tanh(r * 1.7) * 0.82
        pcm.append(int(max(-1.0, min(1.0, l)) * 32767))
        pcm.append(int(max(-1.0, min(1.0, r)) * 32767))
    if os.sys.byteorder != "little":
        pcm.byteswap()
    with wave.open(OUTPUT, "wb") as audio:
        audio.setnchannels(2)
        audio.setsampwidth(2)
        audio.setframerate(SAMPLE_RATE)
        audio.writeframes(pcm.tobytes())
    print(f"Generated {OUTPUT} ({DURATION:.0f}s)")

if __name__ == "__main__":
    main()

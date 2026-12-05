#!/usr/bin/env python3
"""Render the original Nocturne score with Python and an FFmpeg Vorbis encoder."""
from __future__ import annotations

import argparse
from array import array
import json
import math
from pathlib import Path
import random
import subprocess
import sys
import tempfile
import wave

ROOT = Path(__file__).resolve().parents[1] / "resource-pack" / "assets" / "nocturne"
RATE = 32000
TAU = math.tau
MOTIF = ((0.00, 50, 0.89), (0.73, 57, 0.62), (1.39, 53, 0.94), (2.17, 52, 1.45))


class Score:
    def __init__(self, seconds: float) -> None:
        self.seconds = seconds
        self.size = round(seconds * RATE)
        self.left = array("f", [0.0]) * self.size
        self.right = array("f", [0.0]) * self.size

    def tone(self, start: float, length: float, note: int, voice: str, gain: float, pan: float = 0) -> None:
        first = round(start * RATE)
        steps = min(round(length * RATE), self.size - first)
        frequency = TAU * 440 * 2 ** ((note - 69) / 12) / RATE
        left, right = math.sqrt((1 - pan) / 2), math.sqrt((1 + pan) / 2)
        for index in range(steps):
            progress = index / steps
            phase = index * frequency
            if voice == "bell":
                value = (math.sin(phase) + 0.32 * math.sin(phase * 2.01) +
                         0.16 * math.sin(phase * 4.17)) * math.exp(-index / (RATE * 0.36))
                envelope = min(index / (RATE * 0.006), 1) * min((1 - progress) * 5, 1)
            elif voice == "bow":
                phase += 0.24 * math.sin(TAU * 4.4 * index / RATE)
                value = math.sin(phase) + 0.28 * math.sin(phase * 2) + 0.12 * math.sin(phase * 3.01)
                envelope = math.sin(math.pi * progress) ** 0.7
            else:
                value = math.sin(phase) + 0.25 * math.sin(phase * 1.998)
                envelope = min(index / (RATE * 0.012), 1) * math.exp(-index / (RATE * 0.18))
            sample = gain * envelope * value
            at = first + index
            self.left[at] += sample * left
            self.right[at] += sample * right

    def wind(self, gain: float, seed: int, dusk: bool = True) -> None:
        randomizer = random.Random(seed)
        smooth_left = smooth_right = 0.0
        for index in range(self.size):
            time = index / RATE
            envelope = min(time * 1.4, (self.seconds - time) * 1.2, 1)
            gust = (0.55 + 0.38 * math.sin(TAU * 0.39 * time) + 0.07 * math.sin(TAU * 1.2 * time)) * envelope
            smooth_left = smooth_left * 0.971 + randomizer.uniform(-1, 1) * 0.029
            smooth_right = smooth_right * 0.966 + randomizer.uniform(-1, 1) * 0.034
            rumble = 0.018 * math.sin(TAU * 48 * time) if dusk else 0
            self.left[index] += gain * gust * (smooth_left + rumble)
            self.right[index] += gain * gust * (smooth_right + rumble)

    def melody(self, start: float, notes, transpose: int = 0, pace: float = 1, gain: float = 0.35) -> None:
        for i, (delay, pitch, length) in enumerate(notes):
            time = start + delay * pace
            self.tone(time, length * pace, pitch + transpose, "bell", gain, (-1) ** i * 0.34)
            self.tone(time + 0.17, length * pace, pitch + transpose, "bell", gain * 0.17, (-1) ** (i + 1) * 0.7)

    def chord(self, start: float, length: float, pitches: tuple[int, ...], gain: float = 0.12) -> None:
        for index, pitch in enumerate(pitches):
            self.tone(start, length, pitch, "bow", gain, 0.44 * math.sin(index * TAU / len(pitches)))

    def wav(self, path: Path) -> None:
        peak = max(0.45, max(map(abs, self.left)), max(map(abs, self.right)))
        pcm = array("h")
        for i, (left, right) in enumerate(zip(self.left, self.right)):
            fade = min(i / (0.02 * RATE), (self.size - 1 - i) / (0.13 * RATE), 1)
            pcm.extend((round(26000 * math.tanh(left / peak) * fade),
                        round(26000 * math.tanh(right / peak) * fade)))
        if sys.byteorder != "little":
            pcm.byteswap()
        with wave.open(str(path), "wb") as output:
            output.setparams((2, 2, RATE, 0, "NONE", "slate"))
            output.writeframes(pcm.tobytes())


def theme(track: Score, key: str) -> None:
    palette = {
        "theme": ((38, 45, 53), 0, 1.1),
        "night": ((38, 44, 53), -12, 1.18),
        "dawn": ((43, 50, 55, 59), 5, 1.07),
        "election": ((38, 45, 50), 12, 0.69),
        "discussion": ((43, 50, 55), 5, 0.85),
        "tribunal": ((40, 46, 53), 2, 0.87),
        "village": ((38, 45, 54, 57), 12, 1.27),
        "wolves": ((35, 41, 47), -5, 1.32),
        "white_wolf": ((39, 46, 54), 1, 1.2),
        "lovers": ((41, 48, 56), 3, 1.21),
        "draw": ((38, 45, 52), -12, 1.25),
    }
    harmony, transpose, pace = palette[key]
    track.chord(0.1, track.seconds - 0.22, harmony, 0.087)
    track.melody(0.25, MOTIF, transpose, pace, 0.39)
    if key in {"theme", "village", "wolves", "white_wolf", "lovers"}:
        track.melody(3.9, MOTIF[1:], transpose - 5, pace * 0.7, 0.24)
    if key in {"night", "wolves", "white_wolf"}:
        track.wind(0.33, 19)


def texture(track: Score, key: str) -> None:
    if key == "night_air":
        track.wind(0.72, 638)
        track.chord(0.42, 7.4, (31, 38, 44), 0.044)
        # A distant howl bends as the two bowed notes overlap.
        track.tone(7.3, 3.9, 54, "bow", 0.076, -0.66)
        track.tone(8.1, 3.1, 56, "bow", 0.031, -0.63)
    elif key == "village_air":
        track.wind(0.47, 229, dusk=False)
        track.melody(1.0, MOTIF[1:], 19, 1.6, 0.105)
        track.tone(8.4, 2.0, 67, "bell", 0.055, 0.6)
    elif key == "council_call":
        for start, note, pan in ((0.05, 38, -0.22), (0.78, 45, 0.25), (1.52, 50, 0)):
            track.tone(start, 1.8, note, "bell", 0.44, pan)
            track.tone(start + 0.013, 1.7, note + 19, "bell", 0.13, -pan)
            track.tone(start + 0.24, 1.6, note, "bell", 0.07, -pan)
        track.chord(0.8, 2.7, (38, 45, 53), 0.027)
    elif key == "rampart_flight":
        track.wind(0.58, 419, dusk=False)
        track.chord(0.12, 2.0, (38, 45, 52), 0.063)
        track.melody(0.12, ((0.0, 57, 1.1), (0.42, 62, 0.98), (0.86, 65, 1.18)), gain=0.28)
    elif key.startswith("vote"):
        track.chord(0.05, track.seconds - 0.1, (34, 41, 49), 0.05)
        time, beat = 0.12, 0
        while time < track.seconds - 0.4:
            track.tone(time, 0.26, 30 + beat // 3, "pulse", 0.41)
            track.tone(time + 0.16, 0.20, 33, "pulse", 0.24, 0.17)
            time += max(0.32, 0.83 - 0.055 * beat)
            beat += 1
    else:
        effects = {
            "role_reveal": (50, 57, 62), "power_guard": (43, 50, 55), "power_seer": (58, 65, 69),
            "power_witch": (47, 52, 59), "power_wolf": (33, 40, 42), "power_lovers": (53, 57, 65),
            "power_raven": (49, 46, 42), "death": (46, 39, 34),
        }
        tones = effects[key]
        track.melody(0.08, tuple((i * 0.18, pitch, 0.7) for i, pitch in enumerate(tones)), gain=0.29)
        if key in {"death", "power_wolf"}:
            track.wind(0.35, 37)
            track.tone(0.0, track.seconds - 0.05, tones[-1] - 7, "bow", 0.13)


def main() -> None:
    clips = {
        "theme": 7.0, "night": 5.1, "dawn": 4.6, "election": 3.5, "discussion": 4.0,
        "tribunal": 4.1, "village": 7.0, "wolves": 7.1, "white_wolf": 6.9, "lovers": 7.0, "draw": 4.3,
        "night_air": 13.8, "village_air": 12.5, "vote": 5.1, "vote_pulse": 2.1, "role_reveal": 1.65,
        "power_guard": 1.2, "power_seer": 1.24, "power_witch": 1.25, "power_wolf": 1.40,
        "power_lovers": 1.28, "power_raven": 1.18, "death": 2.8, "council_call": 3.6, "rampart_flight": 2.25,
    }
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--encoder", default="ffmpeg")
    parser.add_argument("--clip", choices=clips, action="append", help="Render only these clips")
    args = parser.parse_args()
    selected = dict.fromkeys(args.clip) if args.clip else clips
    output = ROOT / "sounds" / "score"
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="nocturne-score-") as scratch:
        for key in selected:
            seconds = clips[key]
            track = Score(seconds)
            if key.startswith(("power_", "vote")) or key in {
                "night_air", "village_air", "role_reveal", "death", "council_call", "rampart_flight",
            }:
                texture(track, key)
            else:
                theme(track, key)
            pcm = Path(scratch) / f"{key}.wav"
            track.wav(pcm)
            subprocess.run([args.encoder, "-hide_banner", "-loglevel", "error", "-y", "-i", str(pcm),
                            "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4",
                            str(output / f"{key}.ogg")], check=True)
    manifest = {f"score.{key}": {"sounds": [{"name": f"nocturne:score/{key}", "stream": seconds >= 4}]}
                for key, seconds in clips.items()}
    (ROOT / "sounds.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8", newline="\n")
    print(f"{len(selected)} compositions originales en Ogg Vorbis")


if __name__ == "__main__":
    main()

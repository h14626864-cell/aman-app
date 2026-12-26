#!/usr/bin/env python3
"""Independent check of the pyvo 1.7 preprocessing contract, mirroring the Kotlin code in
app/src/main/java/com/example/ml/PyvoPreprocess.kt.

Two uses:

1. Compare this implementation with the model card's own reference harness (harness.py on
   https://huggingface.co/hamza-talal/pyvo-v1.7) on a real clip: the per-window probabilities must
   match, which proves the contract was read correctly.

       python3 scripts/pyvo_verify.py --wav clip.wav --model path/to/pyvo17_fp16.onnx

2. Print golden log-mel values for the JVM unit test (PyvoPipelineUnitTest):

       python3 scripts/pyvo_verify.py --goldens

Requires: numpy, onnxruntime. Optional: soundfile (only for --wav).
"""
import argparse
import math

import numpy as np

SR = 16000
W = 64600
N_FFT = 512
HOP = 160
N_MELS = 64
F_MIN = 20.0
F_MAX = 7600.0
N_FRAMES = 404
TAU_LO = 0.700
TAU_HI = 0.9138


def resample_linear(a, sr, target=SR):
    a = np.asarray(a, dtype=np.float32)
    if sr == target:
        return a
    n = len(a)
    m = int(round(n * target / sr))
    return np.interp(np.linspace(0, n - 1, m), np.arange(n), a).astype(np.float32)


def reflect_pad_right(a, size=W):
    a = np.asarray(a, dtype=np.float32)
    n = len(a)
    if n >= size:
        return a[:size]
    if n == 1:
        return np.full(size, a[0], dtype=np.float32)
    out = np.empty(size, dtype=np.float32)
    out[:n] = a
    period = 2 * (n - 1)
    idx = np.arange(n, size)
    mod = idx % period
    out[n:] = a[np.where(mod < n, mod, period - mod)]
    return out


def hz_to_mel(hz):
    return 2595.0 * np.log10(1.0 + hz / 700.0)


def mel_to_hz(mel):
    return 700.0 * (10.0 ** (mel / 2595.0) - 1.0)


def mel_filterbank():
    bins = N_FFT // 2 + 1
    all_freqs = np.linspace(0.0, SR / 2.0, bins)
    f_pts = mel_to_hz(np.linspace(hz_to_mel(F_MIN), hz_to_mel(F_MAX), N_MELS + 2))
    f_diff = f_pts[1:] - f_pts[:-1]
    slopes = f_pts[None, :] - all_freqs[:, None]
    down = -slopes[:, :-2] / f_diff[:-1]
    up = slopes[:, 2:] / f_diff[1:]
    return np.maximum(0.0, np.minimum(down, up))


FB = mel_filterbank()
HANN = 0.5 - 0.5 * np.cos(2.0 * np.pi * np.arange(N_FFT) / N_FFT)  # periodic


def logmel(window):
    w = np.asarray(window, dtype=np.float64)
    padded = np.pad(w, (N_FFT // 2, N_FFT // 2), mode="reflect")
    frames = 1 + (len(padded) - N_FFT) // HOP
    idx = np.arange(N_FFT)[None, :] + HOP * np.arange(frames)[:, None]
    spec = np.fft.rfft(padded[idx] * HANN, n=N_FFT, axis=1)
    power = spec.real ** 2 + spec.imag ** 2
    return np.log(power @ FB + 1e-6).T.astype(np.float32)  # [64, 404]


FRAME, GATE_HOP, ABS_FLOOR = 400, 160, 0.00316


def gate(a):
    a = np.asarray(a, dtype=np.float64)
    if len(a) < FRAME:
        a = np.pad(a, (0, FRAME - len(a)))
    n_fr = 1 + (len(a) - FRAME) // GATE_HOP
    idx = np.arange(FRAME)[None, :] + GATE_HOP * np.arange(n_fr)[:, None]
    fr = a[idx]
    rms = np.sqrt((fr ** 2).mean(1) + 1e-12)
    thr = max(ABS_FLOOR, float(np.percentile(rms, 10)) * 3.0)
    active = rms > thr
    active_s = float(active.sum() * GATE_HOP / SR)
    if active.any():
        win = np.hanning(FRAME)
        flats = []
        for f in fr[active][::3]:
            x = np.abs(np.fft.rfft(f * win)) + 1e-12
            flats.append(float(np.exp(np.mean(np.log(x))) / np.mean(x)))
        flatness = float(np.mean(flats))
    else:
        flatness = 1.0
    return active_s, flatness


def verdict(p):
    if p is None:
        return "NO_VERDICT"
    if p >= TAU_HI:
        return "SYNTHETIC"
    if p <= TAU_LO:
        return "HUMAN"
    return "INCONCLUSIVE"


def test_signal(seconds=4.0375):
    """Deterministic signal used by the JVM unit test (same numbers in Kotlin)."""
    n = int(round(seconds * SR))
    t = np.arange(n)
    return (0.12 * np.sin(2 * np.pi * 220.0 * t / SR) + 0.05 * np.sin(2 * np.pi * 1330.0 * t / SR)).astype(np.float32)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--wav")
    ap.add_argument("--model")
    ap.add_argument("--goldens", action="store_true")
    args = ap.parse_args()

    if args.goldens:
        w = test_signal()
        w = w[:W] if len(w) >= W else reflect_pad_right(w)
        m = logmel(w)
        print("shape", m.shape, "dtype", m.dtype)
        print("goldens (row 0, frames 0..4):", [round(float(v), 6) for v in m[0, :5]])
        print("goldens (row 32, frames 0..4):", [round(float(v), 6) for v in m[32, :5]])
        print("goldens (row 63, frame 403):", round(float(m[63, 403]), 6))
        print("min/max:", round(float(m.min()), 6), round(float(m.max()), 6))
        a, f = gate(w)
        print("gate active_s/flatness:", round(a, 3), round(f, 4))
        return

    if args.wav and args.model:
        import onnxruntime as ort
        import soundfile as sf

        audio, sr = sf.read(args.wav, dtype="float32", always_2d=True)
        audio = audio.mean(1)
        audio = resample_linear(audio, sr)
        active_s, flatness = gate(audio)
        print(f"clip {len(audio)/SR:.2f}s  active {active_s:.2f}s  flatness {flatness:.3f}")
        if active_s < 1.0 or flatness > 0.45:
            print("gate rejects the clip -> no verdict")
            return
        starts = [0] if len(audio) <= W else np.linspace(0, len(audio) - W, 3).astype(int)
        windows = [reflect_pad_right(audio[s:s + W]) for s in starts]
        tensor = np.stack([logmel(w) for w in windows])[:, None].astype(np.float32)
        print("tensor", tensor.shape, tensor.dtype)
        sess = ort.InferenceSession(args.model, providers=["CPUExecutionProvider"])
        probs = sess.run(None, {"logmel": tensor})[0].ravel()
        print("per-window:", [round(float(p), 4) for p in probs])
        best = float(probs.max())
        print(f"p_synth {best:.6f} -> {verdict(best)}")


if __name__ == "__main__":
    main()

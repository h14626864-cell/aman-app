Aman on-device models
=====================

pyvo17_fp16.onnx        the synthetic-speech detector the app uses (pyvo 1.7, float16, single file)
pyvo17.onnx             float32 graph, used only if the fp16 graph cannot be created
pyvo17.onnx.data        float32 weights for pyvo17.onnx (ONNX Runtime needs it next to the graph)
thresholds.json         the model's decision boundaries: 0.9138 synthetic / 0.700 human
PREPROCESSING.md        the preprocessing contract (log-mel, 64 x 404, per-clip normalisation inside the graph)
SHA256SUMS.txt          checksums of the files as published on the model card

Source: https://huggingface.co/hamza-talal/pyvo-v1.7

Optional neural denoiser / speaker-verifier models are still loaded if present:
  denoiser_rnnoise.onnx        16 kHz waveform denoiser
  speaker_ecapa_tdnn.onnx      speaker embedding model (log-mel or waveform input)

When those are absent Aman uses its pure-Kotlin spectral-gating denoiser and the
13-MFCC / F0 / spectral voiceprint verifier, without errors.

====================================================================
VeroFace — Bundled On-Device Model Assets (Ready Offline)
====================================================================

Both required on-device ML models are ALREADY bundled inside this
directory — no extra downloads or setup are required after install:

1. app/src/main/assets/blaze_face_short_range.tflite (225 KB)
   - Official Google MediaPipe BlazeFace short-range face detector
   - Provides real-time bounding box + facial eye/nose keypoints
   - Backed by bundled Google ML Kit Face Detection (16.1.7) for
     100% compatibility across every Android phone and emulator

2. app/src/main/assets/mobilefacenet.tflite (5.0 MB)
   - Input tensor:  'input'      [1, 112, 112, 3] Float32 RGB in [-1, 1]
   - Output tensor: 'embeddings' [1, 192] Float32 L2-normalized vector
   - Executed via LiteRT 1.4.0 (16 KB page-size compatible)

Note: Keep `noCompress += listOf("tflite", "task", "lite")` in
app/build.gradle.kts for direct zero-copy memory-mapped loading.

# SmartSnap – AI-Powered Smart Gallery Search
## Phase 1: Software Requirements Specification (SRS) & Library Verification

**Version:** 1.0  
**Target Platform:** Android (minSdk 26 / Android 8.0, targetSdk 35 / compileSdk 35)  
**Architecture:** MVVM + Modular Clean Layers (Kotlin + Jetpack Compose)  
**Privacy Posture:** 100% On-Device Indexing, Embedding, and Search  

---

## 1. Product Overview

**SmartSnap** is a privacy-first, on-device AI gallery search application for Android. Instead of manually scrolling through thousands of images, users can query their personal photo library using natural-language English descriptions (e.g., *"Girl wearing a black dress near a beach"*, *"Photos containing dogs"*), visual attributes (dominant colors, scenes, objects, dates), similarity search (*"Find images similar to this photo"*), or combined queries (*"Beach photos" + "December" + "Blue colour"*).

---

## 2. Functional Requirements

### FR-1: Gallery Access, Permissions & Media Management
- **FR-1.1 Permission Onboarding:** Clearly explain why gallery access is required (on-device indexing only, zero cloud uploads) before requesting runtime permissions:
  - Android 14+ (API 34+): `READ_MEDIA_IMAGES` + support for `READ_MEDIA_VISUAL_USER_SELECTED` (partial selection mode).
  - Android 13 (API 33): `READ_MEDIA_IMAGES`.
  - Android 8–12 (API 26–32): `READ_EXTERNAL_STORAGE`.
- **FR-1.2 Photo Picker Integration:** Support Android Photo Picker (`PickVisualMedia`) as a zero-permission fallback and for picking a query image for "Find similar photos".
- **FR-1.3 Gallery Display:** Render photos in an adaptive grid with smooth scrolling, fast thumbnail loading (Coil 3), and a full-screen viewer supporting pinch-to-zoom, swipe navigation, EXIF/metadata inspection, and "Find Similar" action.
- **FR-1.4 Large Gallery Handling:** Support 10,000+ images without OOM or UI jank using `Paging 3` / lazy grid virtualization, downsampled decode targets, and batched background indexing.
- **FR-1.5 Incremental Indexing:** Detect newly added, modified, and deleted photos via `MediaStore` (`DATE_MODIFIED`, `GENERATION_MODIFIED`, and `ContentObserver` / periodic `WorkManager` sync) so only changed items are processed.

### FR-2: AI-Powered Natural Language Search
- **FR-2.1 Dual-Encoder Embedding:** Convert gallery photos into L2-normalized dense float embeddings via an on-device Vision Encoder, and convert natural-language English queries into the shared embedding space via an on-device Text Encoder + BPE/SentencePiece tokenizer.
- **FR-2.2 Semantic Ranking:** Compute cosine similarity (equivalent to dot product on L2-normalized vectors) across indexed photos and rank results descending by relevance score.
- **FR-2.3 Thresholding & Empty States:** Filter low-confidence noise below a configurable similarity threshold and show helpful suggestions when no strong matches exist.

### FR-3: Visual Search & Structured Filters
- **FR-3.1 Dominant Color Extraction:** Extract top dominant colors per image during indexing (e.g., quantized Palette / k-means LAB/HSV color buckets: Red, Orange, Yellow, Green, Blue, Purple, Pink, Black, White, Gray, Brown) and enable chip-based color filtering.
- **FR-3.2 Objects & Scenes / Environments:** Support zero-shot attribute tagging (curated concept vocabulary matched against image embeddings during indexing, or queried dynamically) + optional fast on-device label verification for structured filter chips (e.g., *Dogs, Cars, Beach, Sunset, Mountains, Food, Documents*).
- **FR-3.3 Date & Time Filters:** Filter by year, month (e.g., *"December"*), date range, or relative periods using `DATE_TAKEN` / EXIF / `DATE_MODIFIED`.
- **FR-3.4 Image-to-Image Similarity Search:** Given any gallery photo or Photo-Picker image, retrieve the nearest neighbors in the image embedding space (excluding the query image itself).

### FR-4: Combined Hybrid Search
- **FR-4.1 Multi-Criteria Query Composer:** Combine free-text semantic queries with structured filters (Date/Month + Dominant Color + Scene/Object chips + Location/Album metadata).
- **FR-4.2 Natural Language Temporal/Color Parsing (Query Parser):** Optionally parse hints like *"December"* or *"red"* from natural language queries into structured SQL pre-filters or hybrid re-ranking boosts, while preserving full-sentence semantic scoring.

### FR-5: Privacy & Transparency
- **FR-5.1 Local-Only Execution:** All image decoding, embedding inference, color extraction, and similarity search execute strictly on-device.
- **FR-5.2 No Network Permissions for Media:** Core indexing and search modules do not declare or use any remote image upload endpoints (`INTERNET` permission omitted or strictly excluded from gallery/AI modules).
- **FR-5.3 Index Control:** Allow users to view indexing progress, pause/resume background indexing, inspect indexed count, and clear the local AI index at any time.

---

## 3. Non-Functional Requirements

| Category | Target / Requirement |
| :--- | :--- |
| **NFR-1 Search Latency** | Text encoding < 60 ms; cosine similarity scan over 10,000 × 512-d float16/float32 vectors < 80 ms on mid-range Snapdragon 7-series / Tensor SoCs. |
| **NFR-2 Indexing Throughput** | Background indexing runs safely via `WorkManager` with battery-not-low / thermal-friendly throttling and foreground notification for large initial scans (~30–120 ms/image depending on delegate). |
| **NFR-3 Storage Overhead** | ~1 KB per image for a 512-d `Float16` embedding (10,000 photos ≈ 10 MB in SQLite BLOBs), keeping total index footprint lightweight. |
| **NFR-4 Memory Footprint** | Process peak RAM during indexing kept within Android limits via `inSampleSize` decoding, explicit `Bitmap.recycle()` where applicable, and sequential batching. |
| **NFR-5 Reliability & Resumability** | Indexing checkpoints persisted in Room so interrupted jobs resume without re-embedding already-indexed photos. |
| **NFR-6 Offline Capability** | 100% functional with Airplane Mode enabled once models are bundled or downloaded. |
| **NFR-7 Maintainability** | Strict separation between `ui`, `gallery`, `ai`, `search`, `database`, `repository`, `workers`, and `utils` via Kotlin interfaces. |

---

## 4. Verified Technology, Licensing & Compatibility Audit

In accordance with the requirement to verify **compatibility, licensing, model availability, Android support, and performance** before integration:

### 4.1 AI Inference Runtime
| Option | Artifact / Version | Footprint | Hardware Acceleration | License | Verdict |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Google LiteRT** (formerly TFLite) | `com.google.ai.edge.litert:litert:2.4.2` + `litert-gpu:2.4.2` (Google Maven) | ~3.2 MB | CPU (XNNPACK), GPU, Vendor NPUs (`litert-npu-runtime-*`) | Apache 2.0 | **Primary Choice** — smallest APK footprint, first-class Android acceleration, `minSdk >= 24`. |
| **ONNX Runtime Mobile** | `com.microsoft.onnxruntime:onnxruntime-android` | ~8.5 MB | CPU, NNAPI/QNN | MIT | **Fallback Option** — useful if exporting PyTorch models directly to `.onnx` without TFLite conversion. |

### 4.2 Multimodal Vision-Language Embedding Model
| Model | Embedding Dim | Input Shape | Speed / Size (Mobile) | License | Verdict |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **MobileCLIP-S0 / MobileCLIP2** (Apple) | 512-d | Image: `224×224` (or `256×256` per export); Text: `[1, 77]` CLIP BPE | Ultra-fast mobile latency (FastViT/MCi); community TFLite ports exist (`anton96vice/mobileclip2_tflite`) | **`apple-amlr`** (**Non-Commercial Research & Academic Use Only**) | **Best for Academic / Personal Research** — prohibited for commercial Play Store monetization without Apple commercial license. |
| **SigLIP 2 Base** (`google/siglip2-base-patch16-224`) | 768-d | Image: `224×224`; Text: SentencePiece | ~185 MB FP16 `.tflite` (~10–15 ms on mobile GPU); higher memory/storage than MobileCLIP-S0 | **Apache 2.0** (Commercial-friendly) | **Best for Commercial Distribution** — permissive license, multilingual, strong localization. |

> **Architectural Decision:** Abstract the AI layer behind an `ImageTextEmbedder` interface (`ai/`). Model files + `ModelConfig` (input dimensions, normalization constants, tokenizer type, embedding dimension) are decoupled so SmartSnap can ship with either **MobileCLIP-S0/2** (academic/research) or **SigLIP 2** (commercial) without changing UI, database, or search code.

### 4.3 Core Android Jetpack & Kotlin Stack
- **Language / Build:** Kotlin 2.1.x + Compose Compiler Gradle Plugin, AGP 8.9.x, Gradle 8.11.1, Java 21 toolchain (note: local machine has JDK 27 and no Android SDK, so GitHub Actions CI with JDK 21 + Android SDK will build/verify APKs).
- **UI:** Jetpack Compose BOM (Material 3, Navigation Compose, Adaptive layouts).
- **Image Loading:** Coil 3 (`io.coil-kt.coil3:coil-compose:3.7.0`) — local `content://` URI loading only; no network fetcher needed.
- **Persistence:** Room (`androidx.room:room-runtime:2.8.5`, `room-ktx`, KSP `room-compiler`).
- **Background Processing:** WorkManager (`androidx.work:work-runtime-ktx:2.12.0`).
- **Color Extraction:** `androidx.palette:palette-ktx` + deterministic HSV/LAB color-bucket classifier.

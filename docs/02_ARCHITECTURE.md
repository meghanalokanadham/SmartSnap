# SmartSnap – System Architecture

## 1. Architectural Style
SmartSnap follows **MVVM (Model-View-ViewModel)** combined with **Unidirectional Data Flow (UDF)** and a **modular package-by-layer** structure inside `:app` (easily extractable into Gradle sub-modules later).

```text
+-------------------------------------------------------------------------+
|                              UI Layer (Compose)                         |
|  HomeGalleryScreen | SearchScreen | PhotoDetailScreen | IndexStatusUI   |
+------------------------------------+------------------------------------+
                                     | StateFlow<UiState> / Events
+------------------------------------v------------------------------------+
|                            ViewModel Layer                              |
|  GalleryViewModel | SearchViewModel | PhotoDetailViewModel | SettingsVM |
+------------------------------------+------------------------------------+
                                     | Suspend / Flow APIs
+------------------------------------v------------------------------------+
|                    Repository & Search Orchestration                    |
|  MediaRepository | SearchEngine (Hybrid: SQL Filter + Cosine Ranker)   |
+------------------+---------------------------------+--------------------+
                   |                                 |
+------------------v---------------+ +---------------v--------------------+
|       Gallery & Workers          | |            AI Pipeline             |
| MediaStoreDataSource             | | ImageTextEmbedder (LiteRT/TFLite)  |
| MediaObserver / PhotoPicker      | | ClipBpeTokenizer / SentencePiece   |
| GalleryIndexWorker (WorkManager) | | ColorExtractor | AttributeTagger   |
+------------------+---------------+ +---------------+--------------------+
                   |                                 |
+------------------v---------------------------------v--------------------+
|                        Persistence Layer (Room / SQLite)                |
|  MediaItemEntity | ImageEmbeddingEntity | VisualAttributeEntity | Meta  |
+-------------------------------------------------------------------------+
```

---

## 2. Package Structure

```text
app/src/main/java/com/smartsnap/app/
├── SmartSnapApplication.kt       # App entry, WorkManager Configuration, Manual/DI container
├── MainActivity.kt               # Single-activity Compose host + Navigation
├── ui/
│   ├── navigation/               # Type-safe NavHost routes & bottom bar
│   ├── screens/
│   │   ├── gallery/              # Gallery grid, permission rationale, indexing banner
│   │   ├── search/               # Natural language bar, filter chips (color/date/scene), results
│   │   ├── detail/               # Fullscreen zoomable viewer, EXIF, "Find Similar" trigger
│   │   └── settings/             # Index management, privacy summary, model info
│   ├── components/               # PhotoGrid, SearchBar, FilterChipRow, ColorDotPicker, PermissionCard
│   └── theme/                    # Material 3 color scheme, typography, spacing tokens
├── gallery/
│   ├── MediaStoreDataSource.kt   # Queries MediaStore.Images with incremental timestamps
│   ├── MediaChangeObserver.kt    # ContentObserver scheduling incremental WorkManager sync
│   ├── BitmapPreprocessor.kt     # Safe EXIF-aware downsampled RGB Bitmap loader
│   └── PermissionHelper.kt       # API 26–35+ permission abstraction + Partial Access check
├── ai/
│   ├── ImageTextEmbedder.kt      # Interface: encodeImage(Bitmap), encodeText(String), embeddingDim
│   ├── ModelConfig.kt            # Input size, mean/std normalization, tokenizer asset paths
│   ├── LiteRtEmbedder.kt         # LiteRT / TFLite CompiledModel/Interpreter + GPU/XNNPACK fallback
│   ├── ClipBpeTokenizer.kt       # Pure-Kotlin CLIP BPE tokenizer ([1, 77] int32 token IDs)
│   ├── ColorExtractor.kt         # Dominant RGB/HSV color extraction -> canonical ColorBucket tags
│   └── ZeroShotAttributeTagger.kt# Precomputed concept bank (scenes/objects) for filter chips
├── search/
│   ├── SearchQuery.kt            # Structured query: rawText, colors, scenes, dateRange, similarToId
│   ├── QueryParser.kt            # Extracts optional month/year/color hints from natural text
│   ├── VectorMath.kt             # L2-normalization & dot-product / cosine similarity (Float32/Float16)
│   └── HybridSearchEngine.kt     # Combines SQL pre-filtering + in-memory vector cosine ranking
├── database/
│   ├── SmartSnapDatabase.kt      # Room database definition & migrations
│   ├── entity/                   # MediaItemEntity, ImageEmbeddingEntity, VisualAttributeEntity, IndexMetaEntity
│   └── dao/                      # MediaDao, EmbeddingDao, AttributeDao, IndexMetaDao
├── repository/
│   ├── GalleryRepository.kt      # Syncs MediaStore <-> Room, exposes Paging/Flow streams
│   ├── IndexingRepository.kt     # Orchestrates batch embedding, color extraction, attribute tagging
│   └── SearchRepository.kt       # Coordinates QueryParser + Embedder + HybridSearchEngine
├── workers/
│   └── GalleryIndexWorker.kt     # CoroutineWorker with ForegroundInfo & checkpointed batching
└── utils/
    ├── Float16Utils.kt           # IEEE-754 Float32 <-> Float16 compact ByteArray encoding
    ├── DateUtils.kt              # Month/season/date-range helpers
    └── AppDispatchers.kt         # Default / IO / Main dispatcher injection for testability
```

---

## 3. Key Architectural Decisions

1. **Separated Vision & Text Model Lifecycle:**
   - During **background indexing**, only the **Vision Encoder** is loaded, keeping memory usage minimal; it is released when indexing finishes.
   - During **interactive search**, the **Text Encoder** is loaded on demand (and cached with an idle timeout) for sub-60 ms query encoding.
2. **Compact Float16 Vector Storage + In-Memory Cache:**
   - Storing 512-d embeddings as **IEEE-754 Float16 `ByteArray` (1,024 bytes/image)** cuts SQLite size and I/O in half compared to Float32, with negligible cosine-ranking precision loss (< 0.001).
   - For active search sessions, `HybridSearchEngine` caches decoded `FloatArray` vectors (or runs direct Float16-to-Float32 dot products) for candidate sets filtered by SQLite metadata.
3. **Hybrid SQL + Vector Search:**
   - Combined queries like `"Beach photos" + "December" + "Blue colour"` first narrow the candidate IDs in SQLite using `B-tree` indices on `month`, `year`, and `VisualAttributeEntity (type='COLOR', value='BLUE')`, then rank only the matching subset by cosine similarity against the text embedding for `"Beach photos"`.
4. **Zero-Network Privacy Boundary:**
   - All `ai/`, `gallery/`, `database/`, and `search/` classes operate purely on local `ContentResolver` URIs and local `Room` storage.

# SmartSnap – Complete Data Flow

## 1. End-to-End Indexing Pipeline (Incremental & Initial)

```mermaid
flowchart TD
    A["App Launch / MediaChangeObserver / Periodic Work"] --> B["GalleryIndexWorker (WorkManager)"]
    B --> C["MediaStoreDataSource: Query MediaStore.Images"]
    C --> D["Diff against Room media_items (New / Modified / Deleted)"]
    D -->|Deleted IDs| E["Delete from media_items (CASCADE deletes embeddings & attrs)"]
    D -->|New or Modified IDs| F["Upsert media_items (status = PENDING)"]
    F --> G["Batch Loop (e.g., 16 images/batch)"]
    G --> H["BitmapPreprocessor: Decode downsampled RGB + apply EXIF rotation"]
    H --> I1["Vision Encoder (LiteRT): Bitmap -> L2-normalized Embedding"]
    H --> I2["ColorExtractor: Extract top 2-3 ColorBuckets (e.g. BLUE, BLACK)"]
    I1 --> J["ZeroShotAttributeTagger: Dot-product vs precomputed Scene/Object anchors"]
    I1 & I2 & J --> K["Room Transaction: Save Float16 BLOB + visual_attributes + status=INDEXED"]
    K --> L["Update Progress Flow -> UI Banner"]
```

### Incremental Sync Rules
1. Query `MediaStore.Images.Media` returning `(_ID, DISPLAY_NAME, BUCKET_DISPLAY_NAME, MIME_TYPE, WIDTH, HEIGHT, SIZE, DATE_TAKEN, DATE_MODIFIED)`.
2. Compare `(mediaId, dateModifiedSec)` against `media_items`:
   - **New:** Insert as `PENDING`.
   - **Modified:** Update metadata and mark `PENDING` for re-embedding.
   - **Deleted:** Remove IDs missing from `MediaStore` (only when full gallery permission is granted; skip pruning in partial-selection mode so user-selected photos aren't lost unexpectedly).
   - **Model Upgrade:** If `active_model_id` changes, mark existing rows `PENDING` for re-indexing.

---

## 2. Natural Language + Visual Combined Search Flow

Example query: **`"Beach photos"` + `Month = December` + `Color = Blue`**

```mermaid
sequenceDiagram
    actor User
    participant UI as SearchScreen
    participant VM as SearchViewModel
    participant Parser as QueryParser
    participant Repo as SearchRepository
    participant DB as Room (SQLite)
    participant TextAI as LiteRT Text Encoder
    participant Ranker as HybridSearchEngine

    User->>UI: Enters "Beach photos" + chips [December, Blue]
    UI->>VM: onSearchChanged(queryState)
    VM->>Parser: parse("Beach photos", explicitFilters)
    Parser-->>VM: SearchQuery(semanticText="Beach photos", month=12, colors=[BLUE])
    VM->>Repo: executeSearch(SearchQuery)

    par Candidate Filtering (SQLite)
        Repo->>DB: Query indexed mediaIds matching month=12 AND color=BLUE
        DB-->>Repo: Candidate (mediaId, vectorBlob, metadata)
    and Query Encoding (On-Device AI)
        Repo->>TextAI: tokenize("Beach photos") -> [1, 77] -> Text Embedding (512-d, L2-norm)
        TextAI-->>Repo: queryVector
    end

    Repo->>Ranker: rank(candidates, queryVector, minScoreThreshold)
    Ranker->>Ranker: Compute cosineSimilarity = dot(queryVector, imageVector)
    Ranker-->>VM: Sorted List<SearchResult(mediaItem, score, matchedAttributes)>
    VM-->>UI: Render ranked photo grid with relevance badges
```

### Scoring & Hybrid Fusion Rules
- **Pure Text Query** (e.g., *"Girl wearing a black dress near a beach"*):
  - Candidate pool = all `INDEXED` photos.
  - Score = `cosineSimilarity(textEmbedding, imageEmbedding)`.
- **Filter-Only Query** (e.g., `December` + `Dogs` + `Blue` with empty search bar):
  - Candidate pool = SQLite intersection on `year/month` + `visual_attributes`.
  - Ranked by `confidence` and `dateTakenMillis DESC` (no text encoder run required).
- **Combined Query** (text + filters):
  - SQLite applies hard filters (`dateRange`, `month`, `colors`, `buckets`) first to shrink the scan set.
  - Cosine similarity ranks the filtered candidates by the natural-language prompt.
  - Optional soft boost (+0.05) when extracted `SCENE`/`OBJECT` tags overlap parsed keywords.

---

## 3. Image Similarity Search Flow ("Find images similar to this photo")

1. User taps **"Find Similar"** on a gallery photo (`mediaId`) or selects an external image via **Android Photo Picker**.
2. **If gallery photo is already indexed:** Read its `vectorBlob` directly from `image_embeddings` (0 ms AI latency!).
3. **If not yet indexed or picked via Photo Picker:** Run `BitmapPreprocessor` + `LiteRtEmbedder.encodeImage(bitmap)` in memory (without saving private external picks unless requested).
4. Pass `queryImageVector` to `HybridSearchEngine`, exclude `similarToId`, and return top-K photos sorted by `cosineSimilarity(queryImageVector, candidateVector)`.

---

## 4. Privacy & Threading Boundaries

| Operation | Thread / Dispatcher | Network Access | Data Persistence |
| :--- | :--- | :--- | :--- |
| MediaStore Query & Room Reads | `Dispatchers.IO` | None | Local SQLite only |
| Bitmap Decode & LiteRT Inference | `Dispatchers.Default` (single-threaded or bounded pool to prevent memory spikes) | None | Embeddings stored as local Float16 BLOBs |
| Cosine Similarity Scan | `Dispatchers.Default` | None | Ephemeral in-memory ranking |
| Coil Thumbnail Rendering | Coil internal pool | Disabled (no network fetcher) | Local memory/disk thumbnail cache (`app cacheDir`) |

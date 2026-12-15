# SmartSnap – Database Schema (Room / SQLite)

**Database Name:** `smartsnap.db`  
**Schema Version:** `1`

---

## 1. Entity-Relationship Diagram

```mermaid
erDiagram
    media_items ||--o| image_embeddings : "has 0..1"
    media_items ||--o{ visual_attributes : "has 0..N"

    media_items {
        INTEGER mediaId PK
        TEXT contentUri
        TEXT displayName
        TEXT bucketName
        TEXT mimeType
        INTEGER width
        INTEGER height
        INTEGER sizeBytes
        INTEGER dateTakenMillis
        INTEGER dateModifiedSec
        INTEGER year
        INTEGER month
        TEXT indexStatus
        INTEGER lastIndexedAt
    }

    image_embeddings {
        INTEGER mediaId PK,FK
        TEXT modelId
        INTEGER dimensions
        TEXT quantization
        BLOB vectorBlob
        INTEGER createdAt
    }

    visual_attributes {
        INTEGER id PK
        INTEGER mediaId FK
        TEXT attrType
        TEXT attrValue
        REAL confidence
    }

    index_metadata {
        TEXT key PK
        TEXT value
        INTEGER updatedAt
    }
```

---

## 2. Table Definitions

### 2.1 `media_items`
Stores authoritative local photo metadata synced from `MediaStore.Images.Media`.

| Column | SQLite Type | Constraints | Purpose |
| :--- | :--- | :--- | :--- |
| `mediaId` | `INTEGER` | `PRIMARY KEY` | `MediaStore.Images.Media._ID` |
| `contentUri` | `TEXT` | `NOT NULL` | `content://media/external/images/media/<id>` |
| `displayName` | `TEXT` | `NOT NULL` | Filename for display / filename fallback search |
| `bucketName` | `TEXT` | `NULLABLE` | Album/folder name (Camera, Screenshots, WhatsApp) |
| `mimeType` | `TEXT` | `NOT NULL` | e.g., `image/jpeg`, `image/png`, `image/webp` |
| `width` | `INTEGER` | `NOT NULL` | Original image width |
| `height` | `INTEGER` | `NOT NULL` | Original image height |
| `sizeBytes` | `INTEGER` | `NOT NULL` | File size |
| `dateTakenMillis` | `INTEGER` | `NOT NULL` | Capture timestamp (fallback to `dateModifiedSec * 1000`) |
| `dateModifiedSec` | `INTEGER` | `NOT NULL` | Used for incremental change detection |
| `year` | `INTEGER` | `NOT NULL` | Pre-extracted year (e.g., `2026`) for fast SQL filtering |
| `month` | `INTEGER` | `NOT NULL` | Pre-extracted month `1..12` (e.g., `12` for December) |
| `indexStatus` | `TEXT` | `NOT NULL` | `PENDING`, `INDEXED`, `FAILED` |
| `lastIndexedAt` | `INTEGER` | `NULLABLE` | Epoch millis of last successful embedding |

**Indices:**
- `idx_media_date_taken` on `(dateTakenMillis DESC)`
- `idx_media_year_month` on `(year, month)`
- `idx_media_status` on `(indexStatus)`

---

### 2.2 `image_embeddings`
Stores normalized vision embeddings separately from `media_items` so gallery scrolling never loads embedding BLOBs into memory.

| Column | SQLite Type | Constraints | Purpose |
| :--- | :--- | :--- | :--- |
| `mediaId` | `INTEGER` | `PRIMARY KEY`, `FOREIGN KEY -> media_items(mediaId) ON DELETE CASCADE` | 1:1 link to photo |
| `modelId` | `TEXT` | `NOT NULL` | e.g., `mobileclip-s0-v1` or `siglip2-base-224-v1` (enables safe model upgrades/re-indexing) |
| `dimensions` | `INTEGER` | `NOT NULL` | Vector length (e.g., `512` or `768`) |
| `quantization` | `TEXT` | `NOT NULL` | `FLOAT16` (2 bytes/dim) or `FLOAT32` (4 bytes/dim) |
| `vectorBlob` | `BLOB` | `NOT NULL` | L2-normalized embedding serialized as little-endian bytes |
| `createdAt` | `INTEGER` | `NOT NULL` | Timestamp |

**Indices:**
- `idx_embeddings_model` on `(modelId)`

---

### 2.3 `visual_attributes`
Stores structured searchable attributes extracted per image (dominant colors, zero-shot scenes, zero-shot objects) so SQLite can filter before vector ranking.

| Column | SQLite Type | Constraints | Purpose |
| :--- | :--- | :--- | :--- |
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` | Row ID |
| `mediaId` | `INTEGER` | `NOT NULL`, `FOREIGN KEY -> media_items(mediaId) ON DELETE CASCADE` | Photo ID |
| `attrType` | `TEXT` | `NOT NULL` | `COLOR`, `SCENE`, `OBJECT` |
| `attrValue` | `TEXT` | `NOT NULL` | Canonical uppercase tag (e.g., `BLUE`, `BEACH`, `DOG`, `SUNSET`) |
| `confidence` | `REAL` | `NOT NULL` | Normalized score `0.0..1.0` |

**Indices:**
- `idx_attr_type_value` on `(attrType, attrValue, mediaId)` — accelerates combined SQL filter queries (`WHERE attrType='COLOR' AND attrValue='BLUE'`).
- `idx_attr_media` on `(mediaId)`

---

### 2.4 `index_metadata`
Key-value state for incremental sync checkpoints and active model versioning.

| Column | SQLite Type | Constraints | Purpose |
| :--- | :--- | :--- | :--- |
| `key` | `TEXT` | `PRIMARY KEY` | e.g., `last_sync_modified_sec`, `active_model_id`, `total_indexed` |
| `value` | `TEXT` | `NOT NULL` | Stringified value |
| `updatedAt` | `INTEGER` | `NOT NULL` | Epoch millis |

---

## 3. Storage Sizing Estimate

For **10,000 photos** using 512-d `FLOAT16` embeddings:
- `media_items`: ~2.5 MB
- `image_embeddings`: `10,000 × 512 × 2 bytes` ≈ **10.24 MB**
- `visual_attributes` (~6 rows/photo): ~3.0 MB
- **Total Database Size:** ~16 MB (well within mobile storage budgets and SQLite page cache limits).

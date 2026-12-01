CREATE TABLE IF NOT EXISTS medicine_images (
  medicine_id TEXT PRIMARY KEY,
  pharmacy_id TEXT NOT NULL,
  mime_type TEXT NOT NULL CHECK (mime_type IN ('image/jpeg','image/png','image/webp')),
  image_data BLOB NOT NULL,
  updated_at INTEGER NOT NULL,
  FOREIGN KEY (medicine_id, pharmacy_id) REFERENCES medicines(id, pharmacy_id) ON DELETE CASCADE
);

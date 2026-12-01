CREATE TABLE IF NOT EXISTS medicine_community_images (
  medicine_key TEXT PRIMARY KEY,
  normalized_name TEXT NOT NULL,
  display_name TEXT NOT NULL,
  mime_type TEXT NOT NULL CHECK (mime_type = 'image/jpeg'),
  image_data BLOB NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_medicine_community_images_name
  ON medicine_community_images(normalized_name);

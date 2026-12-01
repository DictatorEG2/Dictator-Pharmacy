import hashlib
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
migration = (ROOT / "migrations" / "0008_global_community_medicine_images.sql").read_text()

db = sqlite3.connect(":memory:")
db.executescript(migration)

normalized = "panadol 500 بانادول 500"
key = hashlib.sha256(normalized.encode()).hexdigest()
first_image = b"first-watermarked-jpeg"
second_image = b"replacement-must-not-win"

db.execute(
    "INSERT OR IGNORE INTO medicine_community_images "
    "(medicine_key, normalized_name, display_name, mime_type, image_data, created_at) "
    "VALUES (?, ?, ?, 'image/jpeg', ?, ?)",
    (key, normalized, "Panadol 500", first_image, 100),
)
db.execute(
    "INSERT OR IGNORE INTO medicine_community_images "
    "(medicine_key, normalized_name, display_name, mime_type, image_data, created_at) "
    "VALUES (?, ?, ?, 'image/jpeg', ?, ?)",
    (key, normalized, "Panadol 500 alternate", second_image, 200),
)
stored = db.execute(
    "SELECT image_data, display_name FROM medicine_community_images WHERE medicine_key=?",
    (key,),
).fetchone()
assert stored == (first_image, "Panadol 500"), stored
assert db.execute("SELECT COUNT(*) FROM medicine_community_images").fetchone()[0] == 1
print("Global community medicine image migration and first-contribution-wins test passed.")

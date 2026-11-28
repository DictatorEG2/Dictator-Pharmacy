#!/usr/bin/env python3
"""SQLite regression tests for the D1 atomic sale-return migration."""
from pathlib import Path
import sqlite3

ROOT = Path(__file__).resolve().parents[1]
MIGRATION = ROOT / "migrations" / "0006_atomic_sale_returns.sql"

db = sqlite3.connect(":memory:")
db.execute("PRAGMA foreign_keys=ON")
db.executescript("""
CREATE TABLE sales (
  id TEXT PRIMARY KEY, pharmacy_id TEXT NOT NULL, status TEXT NOT NULL,
  total_minor INTEGER NOT NULL
);
CREATE TABLE sale_items (
  id TEXT PRIMARY KEY, pharmacy_id TEXT NOT NULL, sale_id TEXT NOT NULL,
  medicine_id TEXT NOT NULL, batch_id TEXT NOT NULL, quantity INTEGER NOT NULL,
  unit_price_minor INTEGER NOT NULL, line_total_minor INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE TABLE inventory_batches (
  id TEXT PRIMARY KEY, pharmacy_id TEXT NOT NULL, medicine_id TEXT NOT NULL,
  expiry_date TEXT, quantity INTEGER NOT NULL, updated_at INTEGER NOT NULL
);
CREATE TABLE stock_movements (
  id TEXT PRIMARY KEY, pharmacy_id TEXT NOT NULL, medicine_id TEXT NOT NULL,
  batch_id TEXT NOT NULL, device_id TEXT NOT NULL, movement_type TEXT NOT NULL,
  quantity_delta INTEGER NOT NULL, reference_type TEXT NOT NULL,
  reference_id TEXT NOT NULL, created_at INTEGER NOT NULL
);
""")
db.executescript(MIGRATION.read_text(encoding="utf-8"))

def operation(op, sale="sale-1", pharmacy="pharmacy-1", digest="hash"):
    db.execute(
        "INSERT INTO sale_return_operations(pharmacy_id,operation_id,sale_id,payload_hash,result_json,created_at) "
        "VALUES(?,?,?,?, '{}',1)",
        (pharmacy, op, sale, digest),
    )

def insert_return(op, item, quantity, refund, restock=1, sale="sale-1", pharmacy="pharmacy-1", batch="batch-1"):
    db.execute(
        "INSERT INTO sale_returns(id,pharmacy_id,sale_id,sale_item_id,medicine_id,batch_id,device_id,"
        "operation_id,quantity,refund_minor,restock,reason,created_at) "
        "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
        ("return-" + op, pharmacy, sale, item, "med-1", batch, "device-1",
         op, quantity, refund, restock, "customer return", 2),
    )

db.execute("INSERT INTO sales VALUES('sale-1','pharmacy-1','completed',2700)")
db.execute(
    "INSERT INTO sale_items(id,pharmacy_id,sale_id,medicine_id,batch_id,quantity,unit_price_minor,"
    "line_total_minor,created_at) VALUES('item-1','pharmacy-1','sale-1','med-1','batch-1',3,1000,3000,1)"
)
db.execute("INSERT INTO inventory_batches VALUES('batch-1','pharmacy-1','med-1','2099-12-31',7,1)")

# A 300-minor discount is allocated to this line. Partial returns must use net value.
db.execute("UPDATE sale_items SET discount_minor=300 WHERE id='item-1'")
operation("op-part-1")
insert_return("op-part-1", "item-1", 1, 900)
assert db.execute("SELECT quantity FROM inventory_batches WHERE id='batch-1'").fetchone()[0] == 8
assert db.execute("SELECT quantity_delta FROM stock_movements WHERE reference_id='return-op-part-1'").fetchone()[0] == 1

operation("op-part-2")
insert_return("op-part-2", "item-1", 2, 1800)
assert db.execute("SELECT SUM(refund_minor) FROM sale_returns WHERE sale_item_id='item-1'").fetchone()[0] == 2700
assert db.execute("SELECT quantity FROM inventory_batches WHERE id='batch-1'").fetchone()[0] == 10

# A return operation cannot be replayed or moved across pharmacy tenants.
try:
    operation("op-part-1", sale="sale-1")
    raise AssertionError("duplicate operation key unexpectedly succeeded")
except sqlite3.IntegrityError:
    pass
try:
    insert_return("op-part-1", "item-1", 1, 900, pharmacy="pharmacy-2")
    raise AssertionError("cross-tenant return unexpectedly succeeded")
except sqlite3.IntegrityError:
    pass
assert db.execute("SELECT COUNT(*) FROM sale_returns WHERE pharmacy_id='pharmacy-2'").fetchone()[0] == 0

# The database itself rejects over-returning, even if two devices race.
operation("op-over")
try:
    insert_return("op-over", "item-1", 1, 0)
    raise AssertionError("over-return unexpectedly succeeded")
except sqlite3.IntegrityError as exc:
    assert "return_quantity_exceeded" in str(exc)
assert db.execute("SELECT COUNT(*) FROM sale_returns WHERE operation_id='op-over'").fetchone()[0] == 0

# Expired stock can be recorded as a return but cannot be reintroduced into sellable stock.
db.execute("INSERT INTO sales VALUES('sale-2','pharmacy-1','completed',500)")
db.execute(
    "INSERT INTO sale_items(id,pharmacy_id,sale_id,medicine_id,batch_id,quantity,unit_price_minor,"
    "line_total_minor,created_at) VALUES('item-2','pharmacy-1','sale-2','med-1','batch-expired',1,500,500,1)"
)
db.execute("INSERT INTO inventory_batches VALUES('batch-expired','pharmacy-1','med-1','2000-01-01',0,1)")
operation("op-expired", sale="sale-2")
try:
    insert_return("op-expired", "item-2", 1, 500, restock=1, sale="sale-2", batch="batch-expired")
    raise AssertionError("expired batch was restocked")
except sqlite3.IntegrityError as exc:
    assert "return_batch_not_restockable" in str(exc)
assert db.execute("SELECT COUNT(*) FROM sale_returns WHERE operation_id='op-expired'").fetchone()[0] == 0
insert_return("op-expired", "item-2", 1, 500, restock=0, sale="sale-2", batch="batch-expired")
assert db.execute("SELECT COUNT(*) FROM sale_returns WHERE operation_id='op-expired'").fetchone()[0] == 1
assert db.execute("SELECT COUNT(*) FROM stock_movements WHERE reference_id='return-op-expired'").fetchone()[0] == 0

# If writing the stock ledger fails, the return insert and its idempotency row roll back together.
db.execute("INSERT INTO sales VALUES('sale-3','pharmacy-1','completed',100)")
db.execute(
    "INSERT INTO sale_items(id,pharmacy_id,sale_id,medicine_id,batch_id,quantity,unit_price_minor,"
    "line_total_minor,created_at) VALUES('item-3','pharmacy-1','sale-3','med-1','batch-3',1,100,100,1)"
)
db.execute("INSERT INTO inventory_batches VALUES('batch-3','pharmacy-1','med-1','2099-12-31',4,1)")
db.execute("""
CREATE TRIGGER fail_stock_ledger BEFORE INSERT ON stock_movements
BEGIN SELECT RAISE(ABORT, 'simulated_stock_ledger_failure'); END
""")
db.commit()
try:
    db.execute("BEGIN")
    operation("op-atomic", sale="sale-3")
    insert_return("op-atomic", "item-3", 1, 100, sale="sale-3", batch="batch-3")
    db.commit()
    raise AssertionError("simulated ledger failure did not abort")
except sqlite3.IntegrityError:
    db.rollback()
assert db.execute("SELECT COUNT(*) FROM sale_returns WHERE operation_id='op-atomic'").fetchone()[0] == 0
assert db.execute("SELECT COUNT(*) FROM sale_return_operations WHERE operation_id='op-atomic'").fetchone()[0] == 0
assert db.execute("SELECT quantity FROM inventory_batches WHERE id='batch-3'").fetchone()[0] == 4

print("atomic sale-return migration tests passed")

-- Atomic, tenant-scoped sale returns. Apply only after migrations 0001-0005.
ALTER TABLE sale_items
  ADD COLUMN discount_minor INTEGER NOT NULL DEFAULT 0
  CHECK (discount_minor >= 0);

CREATE TABLE sale_return_operations (
  pharmacy_id TEXT NOT NULL,
  operation_id TEXT NOT NULL,
  sale_id TEXT NOT NULL,
  payload_hash TEXT NOT NULL,
  result_json TEXT NOT NULL DEFAULT '{}',
  created_at INTEGER NOT NULL,
  PRIMARY KEY (pharmacy_id, operation_id)
);

CREATE TABLE sale_returns (
  id TEXT PRIMARY KEY,
  pharmacy_id TEXT NOT NULL,
  sale_id TEXT NOT NULL,
  sale_item_id TEXT NOT NULL,
  medicine_id TEXT NOT NULL,
  batch_id TEXT NOT NULL,
  device_id TEXT NOT NULL,
  operation_id TEXT NOT NULL,
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  refund_minor INTEGER NOT NULL CHECK (refund_minor >= 0),
  restock INTEGER NOT NULL CHECK (restock IN (0,1)),
  reason TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE INDEX idx_sale_returns_pharmacy_sale
  ON sale_returns(pharmacy_id, sale_id, created_at);
CREATE INDEX idx_sale_returns_pharmacy_item
  ON sale_returns(pharmacy_id, sale_item_id);
CREATE INDEX idx_sale_returns_operation
  ON sale_returns(pharmacy_id, operation_id);

CREATE TRIGGER sale_returns_validate
BEFORE INSERT ON sale_returns
BEGIN
  SELECT CASE WHEN NOT EXISTS (
    SELECT 1 FROM sale_return_operations o
    WHERE o.pharmacy_id=NEW.pharmacy_id
      AND o.operation_id=NEW.operation_id
      AND o.sale_id=NEW.sale_id
  ) THEN RAISE(ABORT, 'return_operation_missing') END;

  SELECT CASE WHEN NOT EXISTS (
    SELECT 1 FROM sales s
    JOIN sale_items si ON si.sale_id=s.id AND si.pharmacy_id=s.pharmacy_id
    WHERE s.id=NEW.sale_id AND s.pharmacy_id=NEW.pharmacy_id
      AND s.status='completed'
      AND si.id=NEW.sale_item_id
      AND si.medicine_id=NEW.medicine_id
      AND si.batch_id=NEW.batch_id
  ) THEN RAISE(ABORT, 'return_sale_item_mismatch') END;

  SELECT CASE WHEN NEW.quantity > (
    SELECT si.quantity - COALESCE((
      SELECT SUM(r.quantity) FROM sale_returns r
      WHERE r.pharmacy_id=NEW.pharmacy_id AND r.sale_item_id=NEW.sale_item_id
    ),0)
    FROM sale_items si
    WHERE si.id=NEW.sale_item_id AND si.pharmacy_id=NEW.pharmacy_id
  ) THEN RAISE(ABORT, 'return_quantity_exceeded') END;

  SELECT CASE WHEN NEW.refund_minor != (
    SELECT CASE
      WHEN NEW.quantity >= si.quantity - COALESCE((
        SELECT SUM(r.quantity) FROM sale_returns r
        WHERE r.pharmacy_id=NEW.pharmacy_id AND r.sale_item_id=NEW.sale_item_id
      ),0)
      THEN (si.line_total_minor - si.discount_minor) - COALESCE((
        SELECT SUM(r.refund_minor) FROM sale_returns r
        WHERE r.pharmacy_id=NEW.pharmacy_id AND r.sale_item_id=NEW.sale_item_id
      ),0)
      ELSE ((si.line_total_minor - si.discount_minor) * NEW.quantity) / si.quantity
    END
    FROM sale_items si
    WHERE si.id=NEW.sale_item_id AND si.pharmacy_id=NEW.pharmacy_id
  ) THEN RAISE(ABORT, 'return_refund_mismatch') END;

  SELECT CASE WHEN NEW.restock=1 AND NOT EXISTS (
    SELECT 1 FROM inventory_batches b
    WHERE b.id=NEW.batch_id AND b.pharmacy_id=NEW.pharmacy_id
      AND b.medicine_id=NEW.medicine_id
      AND (b.expiry_date IS NULL OR b.expiry_date>=date('now'))
  ) THEN RAISE(ABORT, 'return_batch_not_restockable') END;
END;

CREATE TRIGGER sale_returns_apply_stock
AFTER INSERT ON sale_returns
WHEN NEW.restock=1
BEGIN
  UPDATE inventory_batches
  SET quantity=quantity+NEW.quantity, updated_at=NEW.created_at
  WHERE id=NEW.batch_id AND pharmacy_id=NEW.pharmacy_id
    AND medicine_id=NEW.medicine_id;

  INSERT INTO stock_movements(
    id,pharmacy_id,medicine_id,batch_id,device_id,movement_type,
    quantity_delta,reference_type,reference_id,created_at
  ) VALUES (
    lower(hex(randomblob(16))),NEW.pharmacy_id,NEW.medicine_id,NEW.batch_id,
    NEW.device_id,'return',NEW.quantity,'sale_return',NEW.id,NEW.created_at
  );
END;

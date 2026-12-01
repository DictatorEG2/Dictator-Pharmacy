const json = (data, status = 200) => new Response(JSON.stringify(data), {
  status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...corsHeaders() }
});
function corsHeaders() {
  return { "access-control-allow-origin": "*", "access-control-allow-methods": "GET,POST,PUT,DELETE,OPTIONS", "access-control-allow-headers": "authorization,content-type" };
}
const now = () => Math.floor(Date.now() / 1000);
const randomToken = (bytes = 32) => {
  const data = new Uint8Array(bytes); crypto.getRandomValues(data);
  return Array.from(data, b => b.toString(16).padStart(2, "0")).join("");
};
async function hash(value) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
}
async function body(request) {
  const raw = await request.text();
  if (raw.length > 8192) throw new Error("body_too_large");
  return raw ? JSON.parse(raw) : {};
}
async function auth(request, env) {
  const token = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "");
  if (!token || !/^[a-f0-9]{64}$/i.test(token)) return null;
  const tokenHash = await hash(token);
  const device = await env.DB.prepare("SELECT d.id,d.name,d.role,d.status,d.pharmacy_id,d.last_seen_at FROM devices d JOIN pharmacies p ON p.id=d.pharmacy_id WHERE d.token_hash=? AND d.status='active' AND p.status='active'").bind(tokenHash).first();
  const timestamp = now();
  if (device && (device.last_seen_at == null || timestamp - device.last_seen_at >= 60)) {
    await env.DB.prepare("UPDATE devices SET last_seen_at=? WHERE id=? AND pharmacy_id=?")
      .bind(timestamp, device.id, device.pharmacy_id).run();
  }
  return device || null;
}
async function manager(request, env) {
  const d = await auth(request, env);
  return d?.role === "manager" ? d : null;
}
async function audit(env, pharmacyId, actor, action, target, details = null) {
  await env.DB.prepare("INSERT INTO audit_log(pharmacy_id,actor_device_id,action,target_id,created_at,details_json) VALUES(?,?,?,?,?,?)")
    .bind(pharmacyId, actor?.id || null, action, target || null, now(), details ? JSON.stringify(details) : null).run();
}
async function createPharmacy(request, env) {
  const input = await body(request);
  const pharmacyName = String(input.pharmacyName || "").trim().slice(0, 100);
  const deviceName = String(input.deviceName || "").trim().slice(0, 80);
  if (!pharmacyName || !deviceName) return json({ error: "pharmacy_name_and_device_name_required" }, 400);

  // Fail closed unless a strong, deployment-specific salt is configured.
  const rateLimitSalt = env.RATE_LIMIT_SALT;
  if (typeof rateLimitSalt !== "string" || rateLimitSalt.length < 32) {
    return json({ error: "registration_security_not_configured" }, 503);
  }

  // Hash the Cloudflare-provided client IP; never store the raw address.
  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  const ipHash = await hash(ip + rateLimitSalt);
  const timestamp = now();
  // One atomic statement prevents concurrent requests from bypassing the limit.
  const limit = await env.DB.prepare(`INSERT INTO registration_limits(ip_hash,window_started_at,attempts) VALUES(?,?,1)
    ON CONFLICT(ip_hash) DO UPDATE SET
      attempts=CASE WHEN registration_limits.window_started_at<=? THEN 1 ELSE registration_limits.attempts+1 END,
      window_started_at=CASE WHEN registration_limits.window_started_at<=? THEN excluded.window_started_at ELSE registration_limits.window_started_at END
    RETURNING attempts`)
    .bind(ipHash, timestamp, timestamp - 3600, timestamp - 3600).first();
  if ((limit?.attempts || 0) > 5) return json({ error: "registration_rate_limited", retryAfterSeconds: 3600 }, 429);

  const pharmacyId = crypto.randomUUID();
  const deviceId = crypto.randomUUID();
  const token = randomToken();
  const tokenHash = await hash(token);
  const results = await env.DB.batch([
    env.DB.prepare("INSERT INTO pharmacies(id,name,created_at,status) VALUES(?,?,?,'active')").bind(pharmacyId, pharmacyName, timestamp),
    env.DB.prepare("INSERT INTO devices(id,pharmacy_id,name,role,status,token_hash,created_at,approved_at,last_seen_at) SELECT ?,?,?,'manager','active',?,?,?,? WHERE EXISTS(SELECT 1 FROM pharmacies WHERE id=?)")
      .bind(deviceId, pharmacyId, deviceName, tokenHash, timestamp, timestamp, timestamp, pharmacyId),
    env.DB.prepare("INSERT INTO audit_log(pharmacy_id,actor_device_id,action,target_id,created_at) VALUES(?,?,'pharmacy_created',?,?)")
      .bind(pharmacyId, deviceId, pharmacyId, timestamp)
  ]);
  if (!results?.[1]?.meta?.changes) return json({ error: "pharmacy_creation_failed" }, 500);
  return json({ pharmacyId, pharmacyName, deviceId, token, role: "manager" }, 201);
}

function normalizeMedicineName(value) {
  return String(value || "").normalize("NFKC").trim().toLocaleLowerCase().replace(/\s+/g, " ");
}
function normalizeCommunityMedicineName(value) {
  return normalizeMedicineName(value)
    .replace(/[\\u064B-\\u065F\\u0670\\u0640]/g, "")
    .replace(/[أإآٱ]/g, "ا").replace(/ى/g, "ي")
    .replace(/[^\\p{L}\\p{N}]+/gu, " ").trim().replace(/\\s+/g, " ");
}
function validOptionalText(value, max) {
  if (value == null || value === "") return null;
  const text = String(value).trim();
  return text ? text.slice(0, max) : null;
}
function isSafeImageUrl(value) {
  try {
    const parsed = new URL(value);
    return parsed.protocol === "https:" && Boolean(parsed.hostname) && !parsed.username && !parsed.password;
  } catch {
    return false;
  }
}
async function medicineApi(request, env, device, url, path) {
  const match = path.match(/^\/v1\/medicines(?:\/([a-f0-9-]+))?$/i);
  if (!match) return null;
  const medicineId = match[1] || null;
  if (request.method !== "GET" && device.role !== "manager" && !(request.method === "POST" && device.role === "staff"))
    return json({ error: "manager_or_staff_required" }, 403);
  if (request.method === "GET" && !medicineId) {
    const q = normalizeMedicineName(url.searchParams.get("q") || "");
    const category = validOptionalText(url.searchParams.get("category"), 80);
    const pageValue = Number(url.searchParams.get("page") || 1);
    const page = Number.isSafeInteger(pageValue) && pageValue > 0 ? Math.min(pageValue, 100000) : 1;
    const where = ["pharmacy_id=?", "is_active=1"];
    const values = [device.pharmacy_id];
    if (q) { where.push("normalized_name LIKE ?"); values.push("%" + q + "%"); }
    if (category) { where.push("category=?"); values.push(category); }
    const result = await env.DB.prepare(`SELECT m.id,m.name,m.normalized_name,m.category,m.barcode,m.image_url,m.unit,m.sale_price_minor,m.low_stock_threshold,m.created_at,m.updated_at,
      COALESCE((SELECT SUM(b.quantity) FROM inventory_batches b WHERE b.pharmacy_id=m.pharmacy_id AND b.medicine_id=m.id AND b.quantity>0 AND (b.expiry_date IS NULL OR b.expiry_date>=date('now'))),0) AS stock_quantity
      FROM medicines m WHERE ${where.join(" AND ").replaceAll("pharmacy_id","m.pharmacy_id").replaceAll("is_active","m.is_active").replaceAll("normalized_name","m.normalized_name").replaceAll("category","m.category")}
      ORDER BY m.normalized_name ASC,m.id ASC LIMIT 21 OFFSET ?`)
      .bind(...values, (page - 1) * 20).all();
    const rows = result.results || [];
    return json({ medicines: rows.slice(0, 20), page, pageSize: 20, hasMore: rows.length > 20, nextPage: rows.length > 20 ? page + 1 : null });
  }
  if (request.method === "POST" && !medicineId) {
    const input = await body(request);
    const name = String(input.name || "").trim().slice(0, 160);
    const normalized = normalizeMedicineName(name);
    const price = input.salePriceMinor ?? 0;
    const threshold = input.lowStockThreshold ?? 0;
    if (!name || !Number.isSafeInteger(price) || price < 0 || !Number.isSafeInteger(threshold) || threshold < 0)
      return json({ error: "invalid_medicine_fields" }, 400);
    const image = validOptionalText(input.imageUrl, 2048);
    if (image && !isSafeImageUrl(image)) return json({ error: "invalid_image_url" }, 400);
    const id = crypto.randomUUID(), timestamp = now();
    try {
      await env.DB.prepare(`INSERT INTO medicines
        (id,pharmacy_id,name,normalized_name,category,barcode,image_url,unit,sale_price_minor,low_stock_threshold,is_active,created_at,updated_at)
        VALUES(?,?,?,?,?,?,?,?,?,?,1,?,?)`)
        .bind(id, device.pharmacy_id, name, normalized,
          validOptionalText(input.category, 80), validOptionalText(input.barcode, 100), image,
          validOptionalText(input.unit, 30) || "piece", price, threshold, timestamp, timestamp).run();
    } catch (error) {
      if (String(error?.message || "").includes("UNIQUE")) return json({ error: "barcode_already_exists" }, 409);
      throw error;
    }
    await audit(env, device.pharmacy_id, device, "medicine_created", id);
    return json({ id, name, normalizedName: normalized }, 201);
  }
  if (request.method === "PUT" && medicineId) {
    const input = await body(request);
    const name = String(input.name || "").trim().slice(0, 160);
    const normalized = normalizeMedicineName(name);
    const price = input.salePriceMinor;
    const threshold = input.lowStockThreshold;
    if (!name || !Number.isSafeInteger(price) || price < 0 || !Number.isSafeInteger(threshold) || threshold < 0)
      return json({ error: "invalid_medicine_fields" }, 400);
    const image = validOptionalText(input.imageUrl, 2048);
    if (image && !isSafeImageUrl(image)) return json({ error: "invalid_image_url" }, 400);
    try {
      const result = await env.DB.prepare(`UPDATE medicines SET name=?,normalized_name=?,category=?,barcode=?,image_url=?,unit=?,sale_price_minor=?,low_stock_threshold=?,updated_at=?
        WHERE id=? AND pharmacy_id=? AND is_active=1`)
        .bind(name, normalized, validOptionalText(input.category, 80), validOptionalText(input.barcode, 100), image,
          validOptionalText(input.unit, 30) || "piece", price, threshold, now(), medicineId, device.pharmacy_id).run();
      if (!result.meta?.changes) return json({ error: "medicine_not_found" }, 404);
    } catch (error) {
      if (String(error?.message || "").includes("UNIQUE")) return json({ error: "barcode_already_exists" }, 409);
      throw error;
    }
    await audit(env, device.pharmacy_id, device, "medicine_updated", medicineId);
    return json({ id: medicineId, updated: true });
  }
  if (request.method === "DELETE" && medicineId) {
    const result = await env.DB.prepare("UPDATE medicines SET is_active=0,updated_at=? WHERE id=? AND pharmacy_id=? AND is_active=1")
      .bind(now(), medicineId, device.pharmacy_id).run();
    if (!result.meta?.changes) return json({ error: "medicine_not_found" }, 404);
    await audit(env, device.pharmacy_id, device, "medicine_deactivated", medicineId);
    return json({ id: medicineId, deactivated: true });
  }
  return json({ error: "method_not_allowed" }, 405);
}


async function inventoryApi(request, env, device, url, path) {
  if (path === "/v1/inventory/batches" && request.method === "GET") {
    const medicineId = validOptionalText(url.searchParams.get("medicineId"), 64);
    const pageRaw = Number(url.searchParams.get("page") || 1);
    const page = Number.isSafeInteger(pageRaw) && pageRaw > 0 ? Math.min(pageRaw, 100000) : 1;
    const where = ["b.pharmacy_id=?"];
    const values = [device.pharmacy_id];
    if (medicineId) { where.push("b.medicine_id=?"); values.push(medicineId); }
    const result = await env.DB.prepare(`SELECT b.id,b.medicine_id,m.name AS medicine_name,b.batch_number,b.expiry_date,b.quantity,b.purchase_price_minor,b.created_at,b.updated_at
      FROM inventory_batches b JOIN medicines m ON m.id=b.medicine_id AND m.pharmacy_id=b.pharmacy_id
      WHERE ${where.join(" AND ")}
      ORDER BY CASE WHEN b.expiry_date IS NULL THEN 1 ELSE 0 END,b.expiry_date ASC,b.id ASC
      LIMIT 21 OFFSET ?`).bind(...values, (page - 1) * 20).all();
    const rows = result.results || [];
    return json({ batches: rows.slice(0, 20), page, pageSize: 20, hasMore: rows.length > 20, nextPage: rows.length > 20 ? page + 1 : null });
  }

  if (path === "/v1/inventory/batches" && request.method === "POST") {
    if (device.role !== "manager" && device.role !== "staff") return json({ error: "manager_or_staff_required" }, 403);
    const input = await body(request);
    const medicineId = String(input.medicineId || "").trim();
    const quantity = input.quantity;
    const purchasePrice = input.purchasePriceMinor ?? 0;
    const expiryDate = validOptionalText(input.expiryDate, 10);
    const batchNumber = validOptionalText(input.batchNumber, 80);
    if (!/^[a-f0-9-]{36}$/i.test(medicineId) ||
        !Number.isSafeInteger(quantity) || quantity <= 0 ||
        !Number.isSafeInteger(purchasePrice) || purchasePrice < 0)
      return json({ error: "invalid_batch_fields" }, 400);
    if (expiryDate && (!/^\d{4}-\d{2}-\d{2}$/.test(expiryDate) || !Number.isFinite(Date.parse(expiryDate)) || new Date(expiryDate).toISOString().slice(0,10) !== expiryDate))
      return json({ error: "invalid_expiry_date" }, 400);

    const id = crypto.randomUUID(), movementId = crypto.randomUUID(), timestamp = now();
    const results = await env.DB.batch([
      env.DB.prepare(`INSERT INTO inventory_batches
        (id,pharmacy_id,medicine_id,batch_number,expiry_date,quantity,purchase_price_minor,created_at,updated_at)
        SELECT ?,?,?,?,?,?,?,?,? WHERE EXISTS(
          SELECT 1 FROM medicines WHERE id=? AND pharmacy_id=? AND is_active=1
        )`)
        .bind(id, device.pharmacy_id, medicineId, batchNumber, expiryDate, quantity, purchasePrice, timestamp, timestamp, medicineId, device.pharmacy_id),
      env.DB.prepare(`INSERT INTO stock_movements
        (id,pharmacy_id,medicine_id,batch_id,device_id,movement_type,quantity_delta,reference_type,reference_id,created_at)
        SELECT ?,?,?,?,?, 'purchase', ?, 'inventory_batch', ?, ?
        WHERE EXISTS(
          SELECT 1 FROM inventory_batches WHERE id=? AND pharmacy_id=? AND medicine_id=?
        )`)
        .bind(movementId, device.pharmacy_id, medicineId, id, device.id, quantity, id, timestamp, id, device.pharmacy_id, medicineId)
    ]);
    if (!results?.[0]?.meta?.changes || !results?.[1]?.meta?.changes)
      return json({ error: "active_medicine_not_found_or_stock_insert_failed" }, 404);
    await audit(env, device.pharmacy_id, device, "inventory_batch_created", id, { medicineId, quantity, expiryDate });
    return json({ id, medicineId, quantity, expiryDate, created: true }, 201);
  }
  return null;
}



async function adjustInventoryApi(request, env, device, path) {
  if (path !== "/v1/inventory/adjust" || request.method !== "POST") return null;
  if (device.role !== "manager") return json({ error: "manager_required" }, 403);
  const input = await body(request);
  const medicineId = String(input.medicineId || "").trim();
  const delta = input.delta;
  const reason = validOptionalText(input.reason, 120) || "تعديل مخزون";
  if (!/^[a-f0-9-]{36}$/i.test(medicineId) || !Number.isSafeInteger(delta) || delta === 0 || Math.abs(delta) > 1000000)
    return json({ error: "invalid_stock_adjustment" }, 400);
  const medicine = await env.DB.prepare("SELECT id FROM medicines WHERE id=? AND pharmacy_id=? AND is_active=1")
    .bind(medicineId, device.pharmacy_id).first();
  if (!medicine) return json({ error: "medicine_not_found" }, 404);
  const stamp = now();
  if (delta > 0) {
    const batchId = crypto.randomUUID(), movementId = crypto.randomUUID();
    const results = await env.DB.batch([
      env.DB.prepare("INSERT INTO inventory_batches(id,pharmacy_id,medicine_id,quantity,purchase_price_minor,created_at,updated_at) VALUES(?,?,?,?,0,?,?)")
        .bind(batchId,device.pharmacy_id,medicineId,delta,stamp,stamp),
      env.DB.prepare("INSERT INTO stock_movements(id,pharmacy_id,medicine_id,batch_id,device_id,movement_type,quantity_delta,reference_type,reference_id,created_at) SELECT ?,?,?,?,?, 'adjustment', ?, 'manual', ?, ? WHERE EXISTS(SELECT 1 FROM inventory_batches WHERE id=? AND pharmacy_id=?)")
        .bind(movementId,device.pharmacy_id,medicineId,batchId,device.id,delta,reason,stamp,batchId,device.pharmacy_id)
    ]);
    if (!results?.[0]?.meta?.changes || !results?.[1]?.meta?.changes) return json({error:"stock_adjustment_failed"},500);
    await audit(env,device.pharmacy_id,device,"stock_adjusted",medicineId,{delta,reason});
    return json({medicineId,delta,updated:true});
  }
  let remaining = -delta;
  const today = new Date().toISOString().slice(0,10);
  const batches = await env.DB.prepare("SELECT id,quantity FROM inventory_batches WHERE pharmacy_id=? AND medicine_id=? AND quantity>0 AND (expiry_date IS NULL OR expiry_date>=?) ORDER BY CASE WHEN expiry_date IS NULL THEN 1 ELSE 0 END,expiry_date,created_at,id")
    .bind(device.pharmacy_id,medicineId,today).all();
  const allocations = [];
  for (const batch of batches.results || []) {
    if (!remaining) break;
    const take = Math.min(remaining,batch.quantity);
    allocations.push({id:batch.id,take});
    remaining -= take;
  }
  if (remaining) return json({error:"insufficient_stock",available:-delta-remaining,requested:-delta},409);
  const ids = allocations.map(x => x.id), marks = ids.map(() => "?").join(",");
  const caseSql = "CASE id " + allocations.map(() => "WHEN ? THEN ?").join(" ") + " ELSE 0 END";
  const caseArgs = allocations.flatMap(x => [x.id, x.take]);
  const update = env.DB.prepare("UPDATE inventory_batches SET quantity=quantity-(" + caseSql + "),updated_at=? " +
    "WHERE pharmacy_id=? AND id IN (" + marks + ") AND quantity>=(" + caseSql + ") " +
    "AND (SELECT COUNT(*) FROM inventory_batches WHERE pharmacy_id=? AND id IN (" + marks +
    ") AND quantity>=(" + caseSql + "))=?")
    .bind(...caseArgs,stamp,device.pharmacy_id,...ids,...caseArgs,device.pharmacy_id,...ids,...caseArgs,allocations.length);
  const movementSelects = allocations.map(() =>
    "SELECT ?,?,?,?,?, 'adjustment', ?, 'manual', ?, ? WHERE changes()=?"
  ).join(" UNION ALL ");
  const movementArgs = allocations.flatMap(item => [
    crypto.randomUUID(),device.pharmacy_id,medicineId,item.id,device.id,-item.take,reason,stamp,allocations.length
  ]);
  const movementInsert = env.DB.prepare(
    "INSERT INTO stock_movements(id,pharmacy_id,medicine_id,batch_id,device_id,movement_type,quantity_delta,reference_type,reference_id,created_at) " +
    movementSelects
  ).bind(...movementArgs);
  const results = await env.DB.batch([update,movementInsert]);
  if ((results?.[0]?.meta?.changes || 0) !== allocations.length)
    return json({error:"stock_changed_retry"},409);
  await audit(env,device.pharmacy_id,device,"stock_adjusted",medicineId,{delta,reason});
  return json({medicineId,delta,updated:true});
}


async function customersApi(request, env, device, url, path) {
  const match = path.match(/^\/v1\/customers(?:\/([a-f0-9-]+))?$/i);
  if (!match) return null;
  const customerId = match[1] || null;
  if (request.method === "GET" && !customerId) {
    const q = validOptionalText(url.searchParams.get("q"), 100);
    const pageRaw = Number(url.searchParams.get("page") || 1);
    const page = Number.isSafeInteger(pageRaw) && pageRaw > 0 ? Math.min(pageRaw, 100000) : 1;
    const where = ["pharmacy_id=?"]; const values = [device.pharmacy_id];
    if (q) {
      where.push("(name LIKE ? OR phone LIKE ?)");
      values.push("%" + q + "%", "%" + q + "%");
    }
    const result = await env.DB.prepare(`SELECT id,name,phone,notes,created_at,updated_at
      FROM customers WHERE ${where.join(" AND ")}
      ORDER BY name COLLATE NOCASE,id LIMIT 21 OFFSET ?`)
      .bind(...values,(page-1)*20).all();
    const rows = result.results || [];
    return json({customers:rows.slice(0,20),page,pageSize:20,hasMore:rows.length>20,nextPage:rows.length>20?page+1:null});
  }
  if (request.method === "POST" && !customerId) {
    const input = await body(request);
    const name = String(input.name || "").trim().slice(0,120);
    const phone = validOptionalText(input.phone,30);
    const notes = validOptionalText(input.notes,500);
    if (!name) return json({error:"customer_name_required"},400);
    const id = crypto.randomUUID(), stamp = now();
    await env.DB.prepare("INSERT INTO customers(id,pharmacy_id,name,phone,notes,created_at,updated_at) VALUES(?,?,?,?,?,?,?)")
      .bind(id,device.pharmacy_id,name,phone,notes,stamp,stamp).run();
    await audit(env,device.pharmacy_id,device,"customer_created",id);
    return json({id,name,phone,notes},201);
  }
  if (request.method === "PUT" && customerId) {
    const input = await body(request);
    const name = String(input.name || "").trim().slice(0,120);
    if (!name) return json({error:"customer_name_required"},400);
    const phone = validOptionalText(input.phone,30), notes = validOptionalText(input.notes,500);
    const result = await env.DB.prepare("UPDATE customers SET name=?,phone=?,notes=?,updated_at=? WHERE id=? AND pharmacy_id=?")
      .bind(name,phone,notes,now(),customerId,device.pharmacy_id).run();
    if (!result.meta?.changes) return json({error:"customer_not_found"},404);
    await audit(env,device.pharmacy_id,device,"customer_updated",customerId);
    return json({id:customerId,name,phone,notes});
  }
  return json({error:"method_not_allowed"},405);
}

async function salesReadApi(request, env, device, url, path) {
  if (path === "/v1/sales" && request.method === "GET") {
    const pageRaw = Number(url.searchParams.get("page") || 1);
    const page = Number.isSafeInteger(pageRaw) && pageRaw > 0 ? Math.min(pageRaw,100000) : 1;
    const fromRaw = Number(url.searchParams.get("from") || 0);
    const toRaw = Number(url.searchParams.get("to") || 0);
    const from = Number.isSafeInteger(fromRaw) && fromRaw > 0 ? fromRaw : null;
    const to = Number.isSafeInteger(toRaw) && toRaw > 0 ? toRaw : null;
    const where = ["s.pharmacy_id=?"]; const values = [device.pharmacy_id];
    if (from !== null) { where.push("s.created_at>=?"); values.push(from); }
    if (to !== null) { where.push("s.created_at<?"); values.push(to); }
    const result = await env.DB.prepare(`SELECT s.id,s.invoice_number,s.status,s.total_minor,s.created_at,s.device_id,d.name AS device_name,
      s.customer_id,c.name AS customer_name,
      COALESCE((SELECT SUM(p.amount_minor) FROM sale_payments p WHERE p.sale_id=s.id AND p.pharmacy_id=s.pharmacy_id),0) AS paid_minor,
      COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.sale_id=s.id AND r.pharmacy_id=s.pharmacy_id),0) AS refunded_minor
      FROM sales s LEFT JOIN customers c ON c.id=s.customer_id AND c.pharmacy_id=s.pharmacy_id
      LEFT JOIN devices d ON d.id=s.device_id AND d.pharmacy_id=s.pharmacy_id
      WHERE ${where.join(" AND ")} ORDER BY s.created_at DESC,s.id DESC LIMIT 21 OFFSET ?`)
      .bind(...values,(page-1)*20).all();
    const rows = (result.results || []).map(row => ({
      ...row,
      net_total_minor: Math.max(0, row.total_minor - row.refunded_minor),
      due_minor: Math.max(0, row.total_minor - row.refunded_minor - row.paid_minor),
      refund_due_minor: Math.max(0, row.paid_minor - (row.total_minor - row.refunded_minor))
    }));
    return json({sales:rows.slice(0,20),page,pageSize:20,hasMore:rows.length>20,nextPage:rows.length>20?page+1:null});
  }
  if (path === "/v1/sales/details" && request.method === "GET") {
    const ids = [...new Set((url.searchParams.get("ids") || "").split(",").map(x => x.trim()).filter(Boolean))];
    if (!ids.length || ids.length > 20 || ids.some(id => !/^[a-f0-9-]{36}$/i.test(id)))
      return json({error:"invalid_sale_ids",maxItems:20},400);
    const marks = ids.map(() => "?").join(",");
    const [salesResult,itemsResult,paymentsResult,returnsResult] = await Promise.all([
      env.DB.prepare(`SELECT s.id,s.invoice_number,s.status,s.total_minor,s.created_at,s.customer_id,s.device_id,d.name AS device_name,
        c.name AS customer_name,COALESCE((SELECT SUM(p.amount_minor) FROM sale_payments p WHERE p.sale_id=s.id AND p.pharmacy_id=s.pharmacy_id),0) AS paid_minor,
        COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.sale_id=s.id AND r.pharmacy_id=s.pharmacy_id),0) AS refunded_minor
        FROM sales s LEFT JOIN customers c ON c.id=s.customer_id AND c.pharmacy_id=s.pharmacy_id
        LEFT JOIN devices d ON d.id=s.device_id AND d.pharmacy_id=s.pharmacy_id
        WHERE s.pharmacy_id=? AND s.id IN (${marks})`)
        .bind(device.pharmacy_id,...ids).all(),
      env.DB.prepare("SELECT id,sale_id,medicine_id,batch_id,medicine_name_snapshot,quantity,unit_price_minor,line_total_minor,discount_minor FROM sale_items WHERE pharmacy_id=? AND sale_id IN ("+marks+") ORDER BY sale_id,id")
        .bind(device.pharmacy_id,...ids).all(),
      env.DB.prepare("SELECT sale_id,amount_minor,payment_method,notes,created_at FROM sale_payments WHERE pharmacy_id=? AND sale_id IN ("+marks+") ORDER BY sale_id,created_at,id")
        .bind(device.pharmacy_id,...ids).all(),
      env.DB.prepare("SELECT id,sale_id,sale_item_id,quantity,refund_minor,restock,reason,created_at FROM sale_returns WHERE pharmacy_id=? AND sale_id IN ("+marks+") ORDER BY sale_id,created_at,id")
        .bind(device.pharmacy_id,...ids).all()
    ]);
    const items = itemsResult.results || [], payments = paymentsResult.results || [], returns = returnsResult.results || [];
    return json({sales:(salesResult.results || []).map(sale => ({
      ...sale,
      net_total_minor:Math.max(0,sale.total_minor-sale.refunded_minor),
      due_minor:Math.max(0,sale.total_minor-sale.refunded_minor-sale.paid_minor),
      refund_due_minor:Math.max(0,sale.paid_minor-(sale.total_minor-sale.refunded_minor)),
      items:items.filter(item => item.sale_id === sale.id),
      payments:payments.filter(payment => payment.sale_id === sale.id),
      returns:returns.filter(record => record.sale_id === sale.id)
    }))});
  }
  const saleMatch = path.match(/^\/v1\/sales\/([a-f0-9-]+)$/i);
  if (saleMatch && request.method === "GET") {
    const saleId = saleMatch[1];
    const sale = await env.DB.prepare(`SELECT s.id,s.invoice_number,s.status,s.total_minor,s.created_at,s.customer_id,s.device_id,d.name AS device_name,
      c.name AS customer_name,COALESCE((SELECT SUM(p.amount_minor) FROM sale_payments p WHERE p.sale_id=s.id AND p.pharmacy_id=s.pharmacy_id),0) AS paid_minor,
      COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.sale_id=s.id AND r.pharmacy_id=s.pharmacy_id),0) AS refunded_minor
      FROM sales s LEFT JOIN customers c ON c.id=s.customer_id AND c.pharmacy_id=s.pharmacy_id
      LEFT JOIN devices d ON d.id=s.device_id AND d.pharmacy_id=s.pharmacy_id
      WHERE s.id=? AND s.pharmacy_id=?`).bind(saleId,device.pharmacy_id).first();
    if (!sale) return json({error:"sale_not_found"},404);
    const [items,payments,returns] = await Promise.all([
      env.DB.prepare("SELECT id,medicine_id,batch_id,medicine_name_snapshot,quantity,unit_price_minor,line_total_minor,discount_minor FROM sale_items WHERE sale_id=? AND pharmacy_id=? ORDER BY id")
        .bind(saleId,device.pharmacy_id).all(),
      env.DB.prepare("SELECT id,amount_minor,payment_method,notes,created_at FROM sale_payments WHERE sale_id=? AND pharmacy_id=? ORDER BY created_at,id")
        .bind(saleId,device.pharmacy_id).all(),
      env.DB.prepare("SELECT id,sale_item_id,quantity,refund_minor,restock,reason,created_at FROM sale_returns WHERE sale_id=? AND pharmacy_id=? ORDER BY created_at,id")
        .bind(saleId,device.pharmacy_id).all()
    ]);
    const netTotal = Math.max(0, sale.total_minor - sale.refunded_minor);
    return json({...sale,net_total_minor:netTotal,due_minor:Math.max(0,netTotal-sale.paid_minor),
      refund_due_minor:Math.max(0,sale.paid_minor-netTotal),items:items.results||[],
      payments:payments.results||[],returns:returns.results||[]});
  }
  const paymentMatch = path.match(/^\/v1\/sales\/([a-f0-9-]+)\/payments$/i);
  if (paymentMatch && request.method === "POST") {
    const saleId = paymentMatch[1], input = await body(request);
    const amount = input.amountMinor, method = String(input.paymentMethod || "cash");
    const notes = validOptionalText(input.notes,250);
    if (!Number.isSafeInteger(amount) || amount <= 0 || !["cash","card","transfer","other"].includes(method))
      return json({error:"invalid_payment"},400);
    const paymentId = crypto.randomUUID(), stamp = now();
    const result = await env.DB.prepare(`INSERT INTO sale_payments(id,pharmacy_id,sale_id,customer_id,device_id,amount_minor,payment_method,notes,created_at)
      SELECT ?,s.pharmacy_id,s.id,s.customer_id,?,?,?, ?,?
      FROM sales s WHERE s.id=? AND s.pharmacy_id=? AND s.status='completed'
      AND ? <= s.total_minor
        -COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.sale_id=s.id AND r.pharmacy_id=s.pharmacy_id),0)
        -COALESCE((SELECT SUM(p.amount_minor) FROM sale_payments p WHERE p.sale_id=s.id AND p.pharmacy_id=s.pharmacy_id),0)`)
      .bind(paymentId,device.id,amount,method,notes,stamp,saleId,device.pharmacy_id,amount).run();
    if (!result.meta?.changes) return json({error:"sale_not_found_or_payment_exceeds_due"},409);
    await audit(env,device.pharmacy_id,device,"sale_payment_recorded",paymentId,{saleId,amountMinor:amount});
    return json({paymentId,saleId,amountMinor:amount,createdAt:stamp},201);
  }
  return null;
}


async function saleReturnsApi(request, env, device, path) {
  const prefix = "/v1/sales/";
  const suffix = "/returns";
  if (request.method !== "POST" || !path.startsWith(prefix) || !path.endsWith(suffix)) return null;
  const saleId = path.slice(prefix.length, -suffix.length);
  if (saleId.length !== 36 || !/^[a-f0-9-]+$/i.test(saleId)) return null;
  if (device.role !== "manager") return json({ error: "manager_required_for_returns" }, 403);
  const input = await body(request);
  const operationId = String(input.operationId || "").trim();
  const reason = validOptionalText(input.reason, 250);
  if (!/^[A-Za-z0-9_-]{16,80}$/.test(operationId)) return json({ error: "valid_operation_id_required" }, 400);
  if (!reason) return json({ error: "return_reason_required" }, 400);
  if (!Array.isArray(input.items) || !input.items.length || input.items.length > 20)
    return json({ error: "return_requires_1_to_20_items" }, 400);

  const merged = new Map();
  for (const item of input.items) {
    const saleItemId = String(item && item.saleItemId || "").trim();
    const quantity = item && item.quantity;
    if (saleItemId.length !== 36 || !/^[a-f0-9-]+$/i.test(saleItemId) ||
        !Number.isSafeInteger(quantity) || quantity <= 0 ||
        (item.restock !== undefined && typeof item.restock !== "boolean"))
      return json({ error: "invalid_return_item" }, 400);
    const previous = merged.get(saleItemId);
    merged.set(saleItemId, {
      saleItemId,
      quantity: (previous ? previous.quantity : 0) + quantity,
      restock: item.restock !== false
    });
  }
  const lines = [...merged.values()].sort((a, b) => a.saleItemId.localeCompare(b.saleItemId));
  if (lines.some(line => !Number.isSafeInteger(line.quantity)))
    return json({ error: "return_quantity_too_large" }, 400);

  const payloadHash = await hash(JSON.stringify({ saleId, reason, items: lines }));
  const findOperation = () => env.DB.prepare(
    "SELECT payload_hash,result_json FROM sale_return_operations WHERE pharmacy_id=? AND operation_id=?"
  ).bind(device.pharmacy_id, operationId).first();
  const prior = await findOperation();
  if (prior) {
    if (prior.payload_hash !== payloadHash) return json({ error: "operation_id_payload_mismatch" }, 409);
    return json({ ...JSON.parse(prior.result_json), replayed: true });
  }

  const sale = await env.DB.prepare(
    "SELECT id FROM sales WHERE id=? AND pharmacy_id=? AND status='completed'"
  ).bind(saleId, device.pharmacy_id).first();
  if (!sale) return json({ error: "sale_not_found_or_not_returnable" }, 404);
  const ids = lines.map(line => line.saleItemId);
  const marks = ids.map(() => "?").join(",");
  const owned = await env.DB.prepare(
    "SELECT id FROM sale_items WHERE pharmacy_id=? AND sale_id=? AND id IN (" + marks + ")"
  ).bind(device.pharmacy_id, saleId, ...ids).all();
  if ((owned.results || []).length !== ids.length) return json({ error: "sale_item_not_found" }, 404);

  const stamp = now();
  const statements = [
    env.DB.prepare("INSERT INTO sale_return_operations(pharmacy_id,operation_id,sale_id,payload_hash,result_json,created_at) VALUES(?,?,?,?, '{}',?)")
      .bind(device.pharmacy_id, operationId, saleId, payloadHash, stamp)
  ];
  for (const line of lines) {
    const sql =
      "INSERT INTO sale_returns(id,pharmacy_id,sale_id,sale_item_id,medicine_id,batch_id,device_id,operation_id,quantity,refund_minor,restock,reason,created_at) " +
      "SELECT ?,s.pharmacy_id,s.id,si.id,si.medicine_id,si.batch_id,?,?,?," +
      "CASE WHEN ? >= si.quantity-COALESCE((SELECT SUM(r.quantity) FROM sale_returns r WHERE r.pharmacy_id=si.pharmacy_id AND r.sale_item_id=si.id),0) " +
      "THEN (si.line_total_minor-si.discount_minor)-COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.pharmacy_id=si.pharmacy_id AND r.sale_item_id=si.id),0) " +
      "ELSE ((si.line_total_minor-si.discount_minor)*?)/si.quantity END,?,?,? " +
      "FROM sales s JOIN sale_items si ON si.sale_id=s.id AND si.pharmacy_id=s.pharmacy_id " +
      "WHERE s.id=? AND s.pharmacy_id=? AND s.status='completed' AND si.id=?";
    statements.push(env.DB.prepare(sql).bind(
      crypto.randomUUID(), device.id, operationId, line.quantity,
      line.quantity, line.quantity, line.restock ? 1 : 0, reason, stamp,
      saleId, device.pharmacy_id, line.saleItemId
    ));
  }
  const finishSql =
    "UPDATE sale_return_operations SET result_json=json_object(" +
    "'saleId',sale_id,'operationId',operation_id," +
    "'returnedQuantity',(SELECT COALESCE(SUM(quantity),0) FROM sale_returns WHERE pharmacy_id=? AND operation_id=?)," +
    "'refundMinor',(SELECT COALESCE(SUM(refund_minor),0) FROM sale_returns WHERE pharmacy_id=? AND operation_id=?)," +
    "'returns',json(COALESCE((SELECT json_group_array(json_object('id',id,'saleItemId',sale_item_id,'quantity',quantity,'refundMinor',refund_minor,'restocked',restock)) FROM sale_returns WHERE pharmacy_id=? AND operation_id=?),'[]'))" +
    ") WHERE pharmacy_id=? AND operation_id=?";
  statements.push(env.DB.prepare(finishSql).bind(
    device.pharmacy_id, operationId, device.pharmacy_id, operationId,
    device.pharmacy_id, operationId, device.pharmacy_id, operationId
  ));
  statements.push(env.DB.prepare(
    "INSERT INTO audit_log(pharmacy_id,actor_device_id,action,target_id,created_at,details_json) VALUES(?,?,'sale_return_recorded',?,?,?)"
  ).bind(device.pharmacy_id, device.id, saleId, stamp,
    JSON.stringify({ operationId, itemCount: lines.length, reason })));

  try {
    await env.DB.batch(statements);
  } catch (error) {
    const raced = await findOperation();
    if (raced) {
      if (raced.payload_hash !== payloadHash) return json({ error: "operation_id_payload_mismatch" }, 409);
      return json({ ...JSON.parse(raced.result_json), replayed: true });
    }
    const message = String(error && error.message || "");
    if (message.includes("return_quantity_exceeded") ||
        message.includes("return_batch_not_restockable") ||
        message.includes("return_sale_item_mismatch") ||
        message.toLowerCase().includes("unique"))
      return json({ error: "return_conflict_or_stock_batch_not_restockable" }, 409);
    throw error;
  }
  const saved = await findOperation();
  if (!saved || !saved.result_json || saved.result_json === "{}")
    throw new Error("sale_return_commit_verification_failed");
  return json(JSON.parse(saved.result_json), 201);
}

async function reportsApi(request, env, device, url, path) {
  if (path !== "/v1/reports/summary" || request.method !== "GET") return null;
  if (device.role !== "manager") return json({ error: "manager_required" }, 403);
  const from = Number(url.searchParams.get("from"));
  const to = Number(url.searchParams.get("to"));
  if (!Number.isSafeInteger(from) || !Number.isSafeInteger(to) || from < 0 || to <= from)
    return json({error:"valid_from_and_to_required"},400);
  const [summary,top] = await Promise.all([
    env.DB.prepare(`SELECT COUNT(*) AS sale_count,
      COALESCE(SUM(MAX(0,s.total_minor-COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.sale_id=s.id AND r.pharmacy_id=s.pharmacy_id),0))),0) AS revenue_minor,
      COALESCE(SUM((SELECT COALESCE(SUM(p.amount_minor),0) FROM sale_payments p WHERE p.sale_id=s.id AND p.pharmacy_id=s.pharmacy_id)),0) AS paid_minor
      FROM sales s WHERE s.pharmacy_id=? AND s.status='completed' AND s.created_at>=? AND s.created_at<?`)
      .bind(device.pharmacy_id,from,to).first(),
    env.DB.prepare(`SELECT si.medicine_id,si.medicine_name_snapshot AS medicine_name,
      SUM(MAX(0,si.quantity-COALESCE((SELECT SUM(r.quantity) FROM sale_returns r WHERE r.sale_item_id=si.id AND r.pharmacy_id=si.pharmacy_id),0))) AS sold_quantity,
      SUM(MAX(0,si.line_total_minor-si.discount_minor-COALESCE((SELECT SUM(r.refund_minor) FROM sale_returns r WHERE r.sale_item_id=si.id AND r.pharmacy_id=si.pharmacy_id),0))) AS revenue_minor
      FROM sale_items si JOIN sales s ON s.id=si.sale_id AND s.pharmacy_id=si.pharmacy_id
      WHERE si.pharmacy_id=? AND s.status='completed' AND s.created_at>=? AND s.created_at<?
      GROUP BY si.medicine_id,si.medicine_name_snapshot
      HAVING sold_quantity>0 ORDER BY sold_quantity DESC,revenue_minor DESC LIMIT 10`)
      .bind(device.pharmacy_id,from,to).all()
  ]);
  const revenue = summary?.revenue_minor || 0, paid = summary?.paid_minor || 0;
  return json({from,to,saleCount:summary?.sale_count||0,revenueMinor:revenue,paidMinor:paid,
    dueMinor:Math.max(0,revenue-paid),refundDueMinor:Math.max(0,paid-revenue),topSelling:top.results||[]});
}

async function salesApi(request, env, device, path) {
  if (path !== "/v1/sales" || request.method !== "POST") return null;
  const input = await body(request);
  const operationId = String(input.operationId || "").trim();
  if (!/^[A-Za-z0-9_-]{16,80}$/.test(operationId)) return json({ error: "valid_operation_id_required" }, 400);
  if (!Array.isArray(input.items) || !input.items.length || input.items.length > 20)
    return json({ error: "sale_requires_1_to_20_items" }, 400);

  const merged = new Map();
  for (const item of input.items) {
    const id = String(item?.medicineId || "").trim(), qty = item?.quantity;
    if (!/^[a-f0-9-]{36}$/i.test(id) || !Number.isSafeInteger(qty) || qty <= 0)
      return json({ error: "invalid_sale_item" }, 400);
    merged.set(id, (merged.get(id) || 0) + qty);
    if (!Number.isSafeInteger(merged.get(id))) return json({ error: "sale_quantity_too_large" }, 400);
  }
  const lines = [...merged].map(([medicineId, quantity]) => ({ medicineId, quantity }))
    .sort((a,b) => a.medicineId.localeCompare(b.medicineId));
  const customerId = validOptionalText(input.customerId, 64);
  if (customerId && !/^[a-f0-9-]{36}$/i.test(customerId)) return json({ error: "invalid_customer_id" }, 400);
  const paid = input.paymentAmountMinor ?? 0, method = String(input.paymentMethod || "cash");
  const discount = input.discountMinor ?? 0;
  if (!Number.isSafeInteger(paid) || paid < 0 || !["cash","card","transfer","other"].includes(method))
    return json({ error: "invalid_payment" }, 400);
  if (!Number.isSafeInteger(discount) || discount < 0) return json({ error: "invalid_discount" }, 400);
  const payloadHash = await hash(JSON.stringify({ customerId, items: lines, paymentAmountMinor: paid, paymentMethod: method, discountMinor: discount }));

  const findOperation = () => env.DB.prepare("SELECT payload_hash,result_json FROM sync_operations WHERE pharmacy_id=? AND operation_id=?")
    .bind(device.pharmacy_id, operationId).first();
  const prior = await findOperation();
  if (prior) {
    if (prior.payload_hash !== payloadHash) return json({ error: "operation_id_payload_mismatch" }, 409);
    return json({ ...JSON.parse(prior.result_json), replayed: true });
  }

  const ids = lines.map(x => x.medicineId), marks = ids.map(() => "?").join(",");
  const medResult = await env.DB.prepare("SELECT id,name,sale_price_minor FROM medicines WHERE pharmacy_id=? AND is_active=1 AND id IN (" + marks + ")")
    .bind(device.pharmacy_id, ...ids).all();
  const meds = new Map((medResult.results || []).map(x => [x.id,x]));
  if (meds.size !== ids.length) return json({ error: "medicine_not_found_or_inactive" }, 404);
  let total = 0;
  for (const line of lines) {
    const med = meds.get(line.medicineId), amount = med.sale_price_minor * line.quantity;
    if (!Number.isSafeInteger(amount) || !Number.isSafeInteger(total + amount))
      return json({ error: "sale_total_out_of_range" }, 400);
    Object.assign(line, { name: med.name, unitPrice: med.sale_price_minor, lineTotal: amount });
    total += amount;
  }
  const subtotal = total;
  if (subtotal <= 0) return json({ error: "sale_total_must_be_positive" }, 400);
  if (discount > subtotal) return json({ error: "discount_exceeds_sale_total" }, 400);
  let unallocatedDiscount = discount;
  lines.forEach((line, index) => {
    line.discountMinor = index === lines.length - 1
      ? unallocatedDiscount
      : Math.floor(discount * line.lineTotal / subtotal);
    unallocatedDiscount -= line.discountMinor;
  });
  total = subtotal - discount;
  if (paid > total) return json({ error: "payment_exceeds_sale_total" }, 400);
  if (customerId) {
    const customer = await env.DB.prepare("SELECT id FROM customers WHERE id=? AND pharmacy_id=?")
      .bind(customerId,device.pharmacy_id).first();
    if (!customer) return json({ error: "customer_not_found" }, 404);
  }

  const today = new Date().toISOString().slice(0,10);
  const stock = await env.DB.prepare("SELECT id,medicine_id,expiry_date,quantity FROM inventory_batches WHERE pharmacy_id=? AND medicine_id IN (" +
    marks + ") AND quantity>0 AND (expiry_date IS NULL OR expiry_date>=?) ORDER BY medicine_id,CASE WHEN expiry_date IS NULL THEN 1 ELSE 0 END,expiry_date,created_at,id")
    .bind(device.pharmacy_id,...ids,today).all();
  const byMedicine = new Map(ids.map(id => [id,[]]));
  for (const batch of stock.results || []) byMedicine.get(batch.medicine_id).push(batch);
  const allocations = [];
  for (const line of lines) {
    let left = line.quantity;
    for (const batch of byMedicine.get(line.medicineId)) {
      if (!left) break;
      const take = Math.min(left,batch.quantity);
      if (take) allocations.push({ ...batch,take,line });
      left -= take;
    }
    if (left) return json({ error:"insufficient_stock",medicineId:line.medicineId,
      requested:line.quantity,available:line.quantity-left },409);
  }
  if (!allocations.length || allocations.length > 40) return json({ error:"sale_allocation_limit_exceeded" },400);
  for (const line of lines) {
    const parts = allocations.filter(item => item.line.medicineId === line.medicineId);
    let remainingDiscount = line.discountMinor;
    parts.forEach((part, index) => {
      part.discountMinor = index === parts.length - 1
        ? remainingDiscount
        : Math.floor(line.discountMinor * part.take / line.quantity);
      remainingDiscount -= part.discountMinor;
    });
  }

  const saleId = crypto.randomUUID(), stamp = now(), expected = allocations.length;
  const resultBody = { saleId,invoiceNumber:saleId,subtotalMinor:subtotal,discountMinor:discount,totalMinor:total,paidMinor:paid,dueMinor:total-paid,
    itemCount:lines.length,createdAt:stamp };
  const allocationIds = allocations.map(x => x.id), batchMarks = allocationIds.map(() => "?").join(",");
  const caseSql = "CASE id " + allocations.map(() => "WHEN ? THEN ?").join(" ") + " ELSE 0 END";
  const caseArgs = allocations.flatMap(x => [x.id,x.take]);
  const statements = [
    env.DB.prepare("UPDATE inventory_batches SET quantity=quantity-(" + caseSql + "),updated_at=? " +
      "WHERE pharmacy_id=? AND id IN (" + batchMarks + ") AND quantity>=(" + caseSql + ") " +
      "AND (SELECT COUNT(*) FROM inventory_batches WHERE pharmacy_id=? AND id IN (" + batchMarks +
      ") AND quantity>=(" + caseSql + "))=?")
      .bind(...caseArgs,stamp,device.pharmacy_id,...allocationIds,...caseArgs,device.pharmacy_id,...allocationIds,...caseArgs,expected),
    env.DB.prepare("INSERT INTO sales(id,pharmacy_id,device_id,customer_id,invoice_number,status,total_minor,discount_minor,created_at,updated_at) " +
      "SELECT ?,?,?,?,?, 'completed',?,?,?,? WHERE changes()=?")
      .bind(saleId,device.pharmacy_id,device.id,customerId,saleId,total,discount,stamp,stamp,expected)
  ];

  for (const a of allocations) {
    statements.push(env.DB.prepare("INSERT INTO sale_items(id,pharmacy_id,sale_id,medicine_id,batch_id,medicine_name_snapshot,quantity,unit_price_minor,line_total_minor,discount_minor,created_at) " +
      "SELECT ?,?,?,?,?,?,?,?,?,?,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
      .bind(crypto.randomUUID(),device.pharmacy_id,saleId,a.line.medicineId,a.id,a.line.name,a.take,
        a.line.unitPrice,a.take*a.line.unitPrice,a.discountMinor,stamp,saleId,device.pharmacy_id));
    statements.push(env.DB.prepare("INSERT INTO stock_movements(id,pharmacy_id,medicine_id,batch_id,device_id,movement_type,quantity_delta,reference_type,reference_id,created_at) " +
      "SELECT ?,?,?,?,?, 'sale', ?, 'sale', ?, ? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
      .bind(crypto.randomUUID(),device.pharmacy_id,a.line.medicineId,a.id,device.id,-a.take,saleId,stamp,saleId,device.pharmacy_id));
  }
  if (paid > 0) statements.push(env.DB.prepare("INSERT INTO sale_payments(id,pharmacy_id,sale_id,customer_id,device_id,amount_minor,payment_method,created_at) " +
    "SELECT ?,?,?,?,?,?,?,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
    .bind(crypto.randomUUID(),device.pharmacy_id,saleId,customerId,device.id,paid,method,stamp,saleId,device.pharmacy_id));

  statements.push(env.DB.prepare("INSERT INTO sync_operations(pharmacy_id,operation_id,payload_hash,result_json,created_at) " +
    "SELECT ?,?,?,?,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
    .bind(device.pharmacy_id,operationId,payloadHash,JSON.stringify(resultBody),stamp,saleId,device.pharmacy_id));
  statements.push(env.DB.prepare("INSERT INTO audit_log(pharmacy_id,actor_device_id,action,target_id,created_at,details_json) " +
    "SELECT ?,?,'sale_created',?,?,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
    .bind(device.pharmacy_id,device.id,saleId,stamp,JSON.stringify({subtotalMinor:subtotal,discountMinor:discount,totalMinor:total,paidMinor:paid,itemCount:lines.length}),saleId,device.pharmacy_id));

  try {
    const results = await env.DB.batch(statements);
    if ((results?.[0]?.meta?.changes || 0) !== expected) {
      const raced = await findOperation();
      if (raced) {
        if (raced.payload_hash !== payloadHash) return json({error:"operation_id_payload_mismatch"},409);
        return json({...JSON.parse(raced.result_json),replayed:true});
      }
      return json({error:"insufficient_stock_or_stock_changed_retry"},409);
    }
    if (!results?.[1]?.meta?.changes) throw new Error("sale_insert_failed");
    return json(resultBody,201);
  } catch (error) {
    const raced = await findOperation();
    if (raced) {
      if (raced.payload_hash !== payloadHash) return json({error:"operation_id_payload_mismatch"},409);
      return json({...JSON.parse(raced.result_json),replayed:true});
    }
    throw error;
  }
}

async function appendSaleItemsApi(request, env, device, path) {
  const match = path.match(/^\/v1\/sales\/([a-f0-9-]+)\/items$/i);
  if (!match || request.method !== "POST") return null;
  const saleId = match[1], input = await body(request);
  const operationId = String(input.operationId || "").trim();
  if (!/^[A-Za-z0-9_-]{16,80}$/.test(operationId)) return json({ error: "valid_operation_id_required" }, 400);
  if (!Array.isArray(input.items) || !input.items.length || input.items.length > 20)
    return json({ error: "sale_requires_1_to_20_items" }, 400);
  const merged = new Map();
  for (const item of input.items) {
    const medicineId = String(item?.medicineId || "").trim(), quantity = item?.quantity;
    if (!/^[a-f0-9-]{36}$/i.test(medicineId) || !Number.isSafeInteger(quantity) || quantity <= 0)
      return json({ error: "invalid_sale_item" }, 400);
    merged.set(medicineId, (merged.get(medicineId) || 0) + quantity);
    if (!Number.isSafeInteger(merged.get(medicineId))) return json({ error: "sale_quantity_too_large" }, 400);
  }
  const lines = [...merged].map(([medicineId, quantity]) => ({ medicineId, quantity }))
    .sort((a,b) => a.medicineId.localeCompare(b.medicineId));
  const payloadHash = await hash(JSON.stringify({ saleId, items: lines }));
  const findOperation = () => env.DB.prepare("SELECT payload_hash,result_json FROM sync_operations WHERE pharmacy_id=? AND operation_id=?")
    .bind(device.pharmacy_id, operationId).first();
  const prior = await findOperation();
  if (prior) {
    if (prior.payload_hash !== payloadHash) return json({ error: "operation_id_payload_mismatch" }, 409);
    return json({ ...JSON.parse(prior.result_json), replayed: true });
  }
  const sale = await env.DB.prepare("SELECT id,total_minor,customer_id,status FROM sales WHERE id=? AND pharmacy_id=?")
    .bind(saleId, device.pharmacy_id).first();
  if (!sale || sale.status !== "completed") return json({ error: "sale_not_found" }, 404);
  if (!sale.customer_id) return json({ error: "customer_sale_required" }, 400);
  const ids = lines.map(line => line.medicineId), marks = ids.map(() => "?").join(",");
  const medicines = await env.DB.prepare("SELECT id,name,sale_price_minor FROM medicines WHERE pharmacy_id=? AND is_active=1 AND id IN (" + marks + ")")
    .bind(device.pharmacy_id, ...ids).all();
  const byId = new Map((medicines.results || []).map(item => [item.id, item]));
  if (byId.size !== ids.length) return json({ error: "medicine_not_found_or_inactive" }, 404);
  let addedTotal = 0;
  for (const line of lines) {
    const medicine = byId.get(line.medicineId), lineTotal = medicine.sale_price_minor * line.quantity;
    if (!Number.isSafeInteger(lineTotal) || !Number.isSafeInteger(addedTotal + lineTotal))
      return json({ error: "sale_total_out_of_range" }, 400);
    Object.assign(line, { name: medicine.name, unitPrice: medicine.sale_price_minor, lineTotal });
    addedTotal += lineTotal;
  }
  if (addedTotal <= 0 || !Number.isSafeInteger(sale.total_minor + addedTotal))
    return json({ error: "sale_total_out_of_range" }, 400);
  const today = new Date().toISOString().slice(0,10);
  const stock = await env.DB.prepare("SELECT id,medicine_id,quantity FROM inventory_batches WHERE pharmacy_id=? AND medicine_id IN (" +
    marks + ") AND quantity>0 AND (expiry_date IS NULL OR expiry_date>=?) ORDER BY medicine_id,CASE WHEN expiry_date IS NULL THEN 1 ELSE 0 END,expiry_date,created_at,id")
    .bind(device.pharmacy_id, ...ids, today).all();
  const byMedicine = new Map(ids.map(id => [id, []]));
  for (const batch of stock.results || []) byMedicine.get(batch.medicine_id).push(batch);
  const allocations = [];
  for (const line of lines) {
    let left = line.quantity;
    for (const batch of byMedicine.get(line.medicineId)) {
      if (!left) break;
      const take = Math.min(left, batch.quantity);
      if (take) allocations.push({ ...batch, take, line });
      left -= take;
    }
    if (left) return json({ error: "insufficient_stock", medicineId: line.medicineId,
      requested: line.quantity, available: line.quantity - left }, 409);
  }
  if (!allocations.length || allocations.length > 40) return json({ error: "sale_allocation_limit_exceeded" }, 400);
  const stamp = now(), allocationIds = allocations.map(item => item.id), batchMarks = allocationIds.map(() => "?").join(",");
  const caseSql = "CASE id " + allocations.map(() => "WHEN ? THEN ?").join(" ") + " ELSE 0 END";
  const caseArgs = allocations.flatMap(item => [item.id, item.take]);
  const resultBody = { saleId, addedTotalMinor: addedTotal, totalMinor: sale.total_minor + addedTotal,
    itemCount: lines.length, createdAt: stamp };
  const statements = [
    env.DB.prepare("UPDATE inventory_batches SET quantity=quantity-(" + caseSql + "),updated_at=? WHERE pharmacy_id=? AND id IN (" +
      batchMarks + ") AND quantity>=(" + caseSql + ") AND (SELECT COUNT(*) FROM inventory_batches WHERE pharmacy_id=? AND id IN (" +
      batchMarks + ") AND quantity>=(" + caseSql + "))=?")
      .bind(...caseArgs, stamp, device.pharmacy_id, ...allocationIds, ...caseArgs, device.pharmacy_id, ...allocationIds, ...caseArgs, allocations.length),
    env.DB.prepare("UPDATE sales SET total_minor=total_minor+?,updated_at=? WHERE id=? AND pharmacy_id=? AND status='completed' AND changes()=?")
      .bind(addedTotal, stamp, saleId, device.pharmacy_id, allocations.length)
  ];
  for (const allocation of allocations) {
    statements.push(env.DB.prepare("INSERT INTO sale_items(id,pharmacy_id,sale_id,medicine_id,batch_id,medicine_name_snapshot,quantity,unit_price_minor,line_total_minor,discount_minor,created_at) " +
      "SELECT ?,?,?,?,?,?,?,?,?,0,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
      .bind(crypto.randomUUID(), device.pharmacy_id, saleId, allocation.line.medicineId, allocation.id,
        allocation.line.name, allocation.take, allocation.line.unitPrice, allocation.take * allocation.line.unitPrice,
        stamp, saleId, device.pharmacy_id));
    statements.push(env.DB.prepare("INSERT INTO stock_movements(id,pharmacy_id,medicine_id,batch_id,device_id,movement_type,quantity_delta,reference_type,reference_id,created_at) " +
      "SELECT ?,?,?,?,?, 'sale', ?, 'sale', ?, ? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
      .bind(crypto.randomUUID(), device.pharmacy_id, allocation.line.medicineId, allocation.id, device.id,
        -allocation.take, saleId, stamp, saleId, device.pharmacy_id));
  }
  statements.push(env.DB.prepare("INSERT INTO sync_operations(pharmacy_id,operation_id,payload_hash,result_json,created_at) " +
    "SELECT ?,?,?,?,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
    .bind(device.pharmacy_id, operationId, payloadHash, JSON.stringify(resultBody), stamp, saleId, device.pharmacy_id));
  statements.push(env.DB.prepare("INSERT INTO audit_log(pharmacy_id,actor_device_id,action,target_id,created_at,details_json) " +
    "SELECT ?,?,'sale_items_appended',?,?,? WHERE EXISTS(SELECT 1 FROM sales WHERE id=? AND pharmacy_id=?)")
    .bind(device.pharmacy_id, device.id, saleId, stamp, JSON.stringify({ operationId, addedTotalMinor: addedTotal, itemCount: lines.length }), saleId, device.pharmacy_id));
  try {
    const results = await env.DB.batch(statements);
    if ((results?.[0]?.meta?.changes || 0) !== allocations.length || (results?.[1]?.meta?.changes || 0) !== 1) {
      const raced = await findOperation();
      if (raced) {
        if (raced.payload_hash !== payloadHash) return json({ error: "operation_id_payload_mismatch" }, 409);
        return json({ ...JSON.parse(raced.result_json), replayed: true });
      }
      return json({ error: "insufficient_stock_or_sale_changed_retry" }, 409);
    }
    return json(resultBody, 201);
  } catch (error) {
    const raced = await findOperation();
    if (raced) {
      if (raced.payload_hash !== payloadHash) return json({ error: "operation_id_payload_mismatch" }, 409);
      return json({ ...JSON.parse(raced.result_json), replayed: true });
    }
    throw error;
  }
}

async function handle(request, env) {
  if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders() });
  const url = new URL(request.url), path = url.pathname;
  if (path === "/health" && request.method === "GET") return json({ ok: true, service: "dictator-pharmacy-sync", version: 2, multiTenant: true });
  if (path === "/v1/pharmacies" && request.method === "POST") return createPharmacy(request, env);
  // The old global bootstrap model is intentionally disabled.
  if (path === "/v1/setup/manager" && request.method === "POST")
    return json({ error: "legacy_global_setup_disabled", use: "POST /v1/pharmacies" }, 410);

  if (path === "/v1/enroll" && request.method === "POST") {
    const rateLimitSalt = env.RATE_LIMIT_SALT;
    if (typeof rateLimitSalt !== "string" || rateLimitSalt.length < 32) {
      return json({ error: "registration_security_not_configured" }, 503);
    }
    const ip = request.headers.get("cf-connecting-ip") || "unknown";
    const ipHash = await hash("enroll:" + ip + rateLimitSalt);
    const timestamp = now();
    const limit = await env.DB.prepare(`INSERT INTO registration_limits(ip_hash,window_started_at,attempts) VALUES(?,?,1)
      ON CONFLICT(ip_hash) DO UPDATE SET
        attempts=CASE WHEN registration_limits.window_started_at<=? THEN 1 ELSE registration_limits.attempts+1 END,
        window_started_at=CASE WHEN registration_limits.window_started_at<=? THEN excluded.window_started_at ELSE registration_limits.window_started_at END
      RETURNING attempts`)
      .bind(ipHash, timestamp, timestamp - 3600, timestamp - 3600).first();
    if ((limit?.attempts || 0) > 20) return json({ error: "enrollment_rate_limited", retryAfterSeconds: 3600 }, 429);

    const input = await body(request), code = String(input.code || "").trim().toUpperCase();
    const name = String(input.deviceName || "").trim().slice(0, 80);
    if (!/^[A-F0-9]{16}$/.test(code) || !name) return json({ error: "invalid_code_or_device_name" }, 400);
    const codeHash = await hash(code);
    const invite = await env.DB.prepare("SELECT i.code_hash,i.pharmacy_id,i.expires_at,i.used_at FROM invitations i JOIN pharmacies p ON p.id=i.pharmacy_id WHERE i.code_hash=? AND p.status='active'").bind(codeHash).first();
    if (!invite || invite.used_at || invite.expires_at < timestamp || !invite.pharmacy_id) return json({ error: "invite_invalid_or_expired" }, 410);
    const id = crypto.randomUUID();
    // This credential is scoped to the pending device and cannot authenticate until approval.
    const deviceToken = randomToken(), deviceTokenHash = await hash(deviceToken);
    const results = await env.DB.batch([
      env.DB.prepare("UPDATE invitations SET used_at=? WHERE code_hash=? AND used_at IS NULL AND expires_at>=? AND pharmacy_id=? AND EXISTS(SELECT 1 FROM pharmacies WHERE id=? AND status='active')")
        .bind(timestamp, codeHash, timestamp, invite.pharmacy_id, invite.pharmacy_id),
      env.DB.prepare("INSERT INTO devices(id,pharmacy_id,name,role,status,token_hash,created_at) SELECT ?,?,?,'staff','pending',?,? WHERE changes()=1")
        .bind(id, invite.pharmacy_id, name, deviceTokenHash, timestamp)
    ]);
    if (!results?.[1]?.meta?.changes) return json({ error: "invite_invalid_or_expired" }, 410);
    await audit(env, invite.pharmacy_id, null, "device_enrollment_requested", id);
    return json({ deviceId: id, pharmacyId: invite.pharmacy_id, status: "pending", token: deviceToken, message: "Awaiting manager approval" }, 202);
  }

  if (path === "/v1/invites" && request.method === "POST") {
    const actor = await manager(request, env);
    if (!actor) return json({ error: "manager_auth_required" }, 403);
    const code = randomToken(8).toUpperCase(), timestamp = now(), expiry = timestamp + 600;
    await env.DB.prepare("INSERT INTO invitations(code_hash,pharmacy_id,created_by,expires_at,created_at) VALUES(?,?,?,?,?)")
      .bind(await hash(code), actor.pharmacy_id, actor.id, expiry, timestamp).run();
    await audit(env, actor.pharmacy_id, actor, "invite_created", null, { expiresAt: expiry });
    return json({ code, expiresAt: expiry, expiresInSeconds: 600 }, 201);
  }

  if (path === "/v1/manager/devices" && request.method === "GET") {
    const actor = await manager(request, env);
    if (!actor) return json({ error: "manager_auth_required" }, 403);
    const { results } = await env.DB.prepare("SELECT id,name,role,status,created_at,approved_at,last_seen_at FROM devices WHERE pharmacy_id=? ORDER BY created_at DESC LIMIT 100")
      .bind(actor.pharmacy_id).all();
    return json({ devices: results || [] });
  }

  const deviceAction = path.match(/^\/v1\/manager\/devices\/([a-f0-9-]+)\/(approve|revoke)$/i);
  if (deviceAction && request.method === "POST") {
    const actor = await manager(request, env);
    if (!actor) return json({ error: "manager_auth_required" }, 403);
    const [, targetId, action] = deviceAction;
    if (targetId === actor.id) return json({ error: "cannot_change_manager_device" }, 400);
    if (action === "approve") {
      const timestamp = now();
      const result = await env.DB.prepare("UPDATE devices SET status='active',approved_at=? WHERE id=? AND pharmacy_id=? AND role='staff' AND status='pending' AND token_hash IS NOT NULL")
        .bind(timestamp, targetId, actor.pharmacy_id).run();
      if (!result.meta?.changes) return json({ error: "pending_device_not_found" }, 404);
      await audit(env, actor.pharmacy_id, actor, "device_approved", targetId);
      return json({ deviceId: targetId, status: "active" }, 200);
    }
    const result = await env.DB.prepare("UPDATE devices SET status='revoked',token_hash=NULL WHERE id=? AND pharmacy_id=? AND role='staff' AND status!='revoked'")
      .bind(targetId, actor.pharmacy_id).run();
    if (!result.meta?.changes) return json({ error: "device_not_found" }, 404);
    await audit(env, actor.pharmacy_id, actor, "device_revoked", targetId);
    return json({ deviceId: targetId, status: "revoked" });
  }

  // A pending employee can only read the status of the device bound to this secret.
  if (path === "/v1/enrollment/status" && request.method === "GET") {
    const enrollmentToken = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "");
    if (!enrollmentToken || !/^[a-f0-9]{64}$/i.test(enrollmentToken)) return json({ error: "invalid_enrollment_token" }, 401);
    const enrollmentHash = await hash(enrollmentToken);
    const enrollment = await env.DB.prepare("SELECT d.id,d.pharmacy_id,d.status,p.status AS pharmacy_status FROM devices d JOIN pharmacies p ON p.id=d.pharmacy_id WHERE d.token_hash=? AND d.role='staff'").bind(enrollmentHash).first();
    if (!enrollment || enrollment.pharmacy_status !== "active") return json({ error: "enrollment_not_found" }, 404);
    return json({ deviceId: enrollment.id, pharmacyId: enrollment.pharmacy_id, status: enrollment.status });
  }

  const communityImageMatch = path.match(/^\/v1\/community-medicine-images(?:\/([a-f0-9]{64}))?$/i);
  if (communityImageMatch && request.method === "GET") {
    if (communityImageMatch[1]) {
      const image = await env.DB.prepare("SELECT image_data,mime_type FROM medicine_community_images WHERE medicine_key=?")
        .bind(communityImageMatch[1]).first();
      if (!image) return json({ error: "community_image_not_found" }, 404);
      return new Response(image.image_data, {
        headers: { "content-type": image.mime_type, "cache-control": "public, max-age=86400, immutable", ...corsHeaders() }
      });
    }
    const rawName = String(url.searchParams.get("name") || "").slice(0, 160);
    const normalizedName = normalizeCommunityMedicineName(rawName);
    if (normalizedName.length < 3) return json({ error: "medicine_name_required" }, 400);
    const medicineKey = await hash(normalizedName);
    const image = await env.DB.prepare("SELECT medicine_key FROM medicine_community_images WHERE medicine_key=?")
      .bind(medicineKey).first();
    if (!image) return json({ error: "community_image_not_found" }, 404);
    return json({ imageUrl: new URL(request.url).origin + "/v1/community-medicine-images/" + medicineKey });
  }

  const publicImageMatch = path.match(/^\/v1\/medicines\/([a-f0-9-]+)\/image$/i);
  if (publicImageMatch && request.method === "GET") {
    const image = await env.DB.prepare("SELECT image_data,mime_type FROM medicine_images WHERE medicine_id=?")
      .bind(publicImageMatch[1]).first();
    if (!image) return json({ error: "medicine_image_not_found" }, 404);
    return new Response(image.image_data, {
      headers: { "content-type": image.mime_type, "cache-control": "public, max-age=300", ...corsHeaders() }
    });
  }

  const device = await auth(request, env);
  if (!device) return json({ error: "authentication_required" }, 401);
  if (path === "/v1/me" && request.method === "GET")
    return json({ deviceId: device.id, deviceName: device.name, role: device.role, status: device.status, pharmacyId: device.pharmacy_id });
  const communityUploadMatch = path.match(/^\/v1\/community-medicine-images$/i);
  if (communityUploadMatch && (request.method === "POST" || request.method === "PUT")) {
    if (device.role !== "manager" && device.role !== "staff") return json({ error: "manager_or_staff_required" }, 403);
    const rawName = String(url.searchParams.get("name") || "").trim().slice(0, 160);
    const normalizedName = normalizeCommunityMedicineName(rawName);
    if (normalizedName.length < 3) return json({ error: "medicine_name_required" }, 400);
    const mimeType = (request.headers.get("content-type") || "").split(";")[0].trim().toLowerCase();
    if (mimeType !== "image/jpeg") return json({ error: "jpeg_required" }, 415);
    const imageBytes = new Uint8Array(await request.arrayBuffer());
    if (imageBytes.length < 4 || imageBytes.length > 350 * 1024) return json({ error: "image_size_must_be_under_350kb" }, 413);
    if (imageBytes[0] !== 0xff || imageBytes[1] !== 0xd8 || imageBytes[2] !== 0xff)
      return json({ error: "invalid_jpeg_image" }, 415);
    const medicineKey = await hash(normalizedName);
    const stamp = now();
    const inserted = await env.DB.prepare("INSERT OR IGNORE INTO medicine_community_images(medicine_key,normalized_name,display_name,mime_type,image_data,created_at) VALUES(?,?,?,'image/jpeg',?,?)")
      .bind(medicineKey, normalizedName, rawName, imageBytes, stamp).run();
    const imageUrl = new URL(request.url).origin + "/v1/community-medicine-images/" + medicineKey;
    const uploaded = (inserted.meta?.changes || 0) > 0;
    if (uploaded) await audit(env, device.pharmacy_id, device, "community_medicine_image_uploaded", medicineKey, { size: imageBytes.length });
    return json({ medicineKey, imageUrl, uploaded, alreadyExists: !uploaded }, uploaded ? 201 : 200);
  }
  const imageUploadMatch = path.match(/^\/v1\/medicines\/([a-f0-9-]+)\/image$/i);
  if (imageUploadMatch && (request.method === "POST" || request.method === "PUT")) {
    if (device.role !== "manager" && device.role !== "staff") return json({ error: "manager_or_staff_required" }, 403);
    const mimeType = (request.headers.get("content-type") || "").split(";")[0].trim().toLowerCase();
    if (!["image/jpeg", "image/png", "image/webp"].includes(mimeType)) return json({ error: "unsupported_image_type" }, 415);
    const imageBytes = new Uint8Array(await request.arrayBuffer());
    if (!imageBytes.length || imageBytes.length > 350 * 1024) return json({ error: "image_size_must_be_under_350kb" }, 413);
    const medicineId = imageUploadMatch[1];
    const medicine = await env.DB.prepare("SELECT id FROM medicines WHERE id=? AND pharmacy_id=? AND is_active=1")
      .bind(medicineId, device.pharmacy_id).first();
    if (!medicine) return json({ error: "medicine_not_found" }, 404);
    const stamp = now();
    const imageUrl = new URL(request.url).origin + path;
    await env.DB.batch([
      env.DB.prepare("INSERT INTO medicine_images(medicine_id,pharmacy_id,mime_type,image_data,updated_at) VALUES(?,?,?,?,?) ON CONFLICT(medicine_id) DO UPDATE SET mime_type=excluded.mime_type,image_data=excluded.image_data,updated_at=excluded.updated_at")
        .bind(medicineId, device.pharmacy_id, mimeType, imageBytes, stamp),
      env.DB.prepare("UPDATE medicines SET image_url=?,updated_at=? WHERE id=? AND pharmacy_id=?")
        .bind(imageUrl, stamp, medicineId, device.pharmacy_id)
    ]);
    await audit(env, device.pharmacy_id, device, "medicine_image_uploaded", medicineId, { mimeType, size: imageBytes.length });
    return json({ medicineId, imageUrl, uploaded: true });
  }
  const customerResponse = await customersApi(request, env, device, url, path);
  if (customerResponse) return customerResponse;
  const salesReadResponse = await salesReadApi(request, env, device, url, path);
  if (salesReadResponse) return salesReadResponse;
  const reportsResponse = await reportsApi(request, env, device, url, path);
  if (reportsResponse) return reportsResponse;
  const appendSaleItemsResponse = await appendSaleItemsApi(request, env, device, path);
  if (appendSaleItemsResponse) return appendSaleItemsResponse;
  const saleResponse = await salesApi(request, env, device, path);
  if (saleResponse) return saleResponse;
  const returnResponse = await saleReturnsApi(request, env, device, path);
  if (returnResponse) return returnResponse;
  const medicineResponse = await medicineApi(request, env, device, url, path);
  if (medicineResponse) return medicineResponse;
  const adjustmentResponse = await adjustInventoryApi(request, env, device, path);
  if (adjustmentResponse) return adjustmentResponse;
  const inventoryResponse = await inventoryApi(request, env, device, url, path);
  if (inventoryResponse) return inventoryResponse;
  return json({ error: "not_found" }, 404);
}
export default {
  async fetch(request, env) {
    try { return await handle(request, env); }
    catch (error) {
      const message = error instanceof SyntaxError ? "invalid_json" : (error?.message || "internal_error");
      const status = message === "body_too_large" ? 413 : message === "invalid_json" ? 400 : 500;
      return json({ error: status === 500 ? "internal_error" : message }, status);
    }
  }
};

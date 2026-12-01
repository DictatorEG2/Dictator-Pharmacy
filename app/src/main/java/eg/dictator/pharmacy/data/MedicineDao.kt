package eg.dictator.pharmacy.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class MedicineDao {

    @Query("SELECT COUNT(*) FROM medicine_reference")
    abstract suspend fun referenceCount(): Int

    @Query("SELECT COUNT(*) FROM medicine_reference")
    abstract fun observeReferenceCount(): Flow<Int>

    @Query("DELETE FROM medicine_reference WHERE id > :lastId")
    abstract suspend fun pruneMedicineReferences(lastId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertMedicineReferences(rows: List<MedicineReference>)

    @Query("SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses FROM medicine_reference ORDER BY commercialNameAr COLLATE NOCASE, commercialNameEn COLLATE NOCASE, id LIMIT :limit OFFSET :offset")
    abstract fun browseMedicineReference(limit: Int, offset: Int): Flow<List<MedicineReference>>

    // ---- Category browsing (uses the stored classification, see MedicineClassifier) ----
    @Query("SELECT COUNT(*) FROM medicine_reference_class")
    abstract suspend fun classificationCount(): Int

    @Query("SELECT id, drugClass, uses FROM medicine_reference WHERE id > :afterId ORDER BY id LIMIT :limit")
    abstract suspend fun classificationInputs(afterId: Int, limit: Int): List<ReferenceClassificationInput>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertReferenceClasses(rows: List<MedicineReferenceClass>)

    @Query("DELETE FROM medicine_reference_class WHERE id NOT IN (SELECT id FROM medicine_reference)")
    abstract suspend fun pruneReferenceClasses()

    @Query("""
        SELECT r.id AS id, r.commercialNameEn AS commercialNameEn, r.commercialNameAr AS commercialNameAr,
               r.scientificName AS scientificName, r.manufacturer AS manufacturer, r.drugClass AS drugClass,
               r.route AS route, r.priceEgp AS priceEgp, r.barcode AS barcode, r.uses AS uses
        FROM medicine_reference r
        INNER JOIN medicine_reference_class c ON c.id = r.id
        WHERE c.categoryKeys LIKE '%|' || :category || '|%'
        ORDER BY r.commercialNameAr COLLATE NOCASE, r.commercialNameEn COLLATE NOCASE, r.id
        LIMIT :limit OFFSET :offset
    """)
    abstract fun medicineReferencesByCategory(category: String, limit: Int, offset: Int): Flow<List<MedicineReference>>

    @Query("""
        SELECT r.id AS id, r.commercialNameEn AS commercialNameEn, r.commercialNameAr AS commercialNameAr,
               r.scientificName AS scientificName, r.manufacturer AS manufacturer, r.drugClass AS drugClass,
               r.route AS route, r.priceEgp AS priceEgp, r.barcode AS barcode, r.uses AS uses
        FROM medicine_reference r
        INNER JOIN medicine_reference_class c ON c.id = r.id
        WHERE c.subcategoryKeys LIKE '%|' || :subcategory || '|%'
        ORDER BY r.commercialNameAr COLLATE NOCASE, r.commercialNameEn COLLATE NOCASE, r.id
        LIMIT :limit OFFSET :offset
    """)
    abstract fun medicineReferencesBySubcategory(subcategory: String, limit: Int, offset: Int): Flow<List<MedicineReference>>

    @Query("SELECT COUNT(*) FROM medicine_reference_class WHERE categoryKeys LIKE '%|' || :category || '|%'")
    abstract fun countByCategory(category: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM medicine_reference_class WHERE subcategoryKeys LIKE '%|' || :subcategory || '|%'")
    abstract fun countBySubcategory(subcategory: String): Flow<Int>

    // ---- Used by the offline photo downloader ----
    @Query("SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses FROM medicine_reference WHERE id > :afterId ORDER BY id LIMIT :limit")
    abstract suspend fun referencesAfter(afterId: Int, limit: Int): List<MedicineReference>

    @Query("SELECT name FROM medicines ORDER BY name COLLATE NOCASE")
    abstract suspend fun stockNames(): List<String>

    @Query("SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses FROM medicine_reference WHERE LOWER(commercialNameEn) LIKE '%' || :query || '%' OR REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(LOWER(commercialNameAr),'أ','ا'),'إ','ا'),'آ','ا'),'ٱ','ا'),'ى','ي') LIKE '%' || :query || '%'  ORDER BY commercialNameAr COLLATE NOCASE LIMIT :limit OFFSET :offset")
    abstract fun searchMedicineReference(query: String, limit: Int = 20, offset: Int = 0): Flow<List<MedicineReference>>

    // Bounded candidate set used only when a normal partial match returns nothing.
    // This supports small spelling mistakes without scanning the full 27K catalogue.
    @Query("SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses FROM medicine_reference WHERE LOWER(commercialNameEn) LIKE '%' || :prefix || '%' OR REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(LOWER(commercialNameAr),'أ','ا'),'إ','ا'),'آ','ا'),'ٱ','ا'),'ى','ي') LIKE '%' || :prefix || '%'  ORDER BY commercialNameAr COLLATE NOCASE LIMIT :limit")
    abstract fun searchMedicineReferenceCandidates(prefix: String, limit: Int = 250): Flow<List<MedicineReference>>

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE LOWER(name) LIKE '%' || :query || '%' OR REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(LOWER(name),'أ','ا'),'إ','ا'),'آ','ا'),'ٱ','ا'),'ى','ي') LIKE '%' || :query || '%' OR LOWER(category) LIKE '%' || :query || '%' OR REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(LOWER(category),'أ','ا'),'إ','ا'),'آ','ا'),'ٱ','ا'),'ى','ي') LIKE '%' || :query || '%' ORDER BY name COLLATE NOCASE LIMIT 200")
    abstract fun search(query: String): Flow<List<Medicine>>

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines ORDER BY name COLLATE NOCASE LIMIT 500")
    abstract fun allMedicines(): Flow<List<Medicine>>

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE quantity <= 0 ORDER BY name COLLATE NOCASE LIMIT 500")
    abstract fun outOfStock(): Flow<List<Medicine>>

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE quantity > 0 AND quantity <= minimumQuantity ORDER BY quantity ASC LIMIT 500")
    abstract fun lowStock(): Flow<List<Medicine>>

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE id = :id LIMIT 1")
    abstract suspend fun medicineById(id: Long): Medicine?

    @Query("""
        SELECT stock_movements.id, stock_movements.medicineId, stock_movements.delta,
               stock_movements.reason, stock_movements.actor, stock_movements.createdAt,
               medicines.name AS medicineName
        FROM stock_movements
        INNER JOIN medicines ON medicines.id = stock_movements.medicineId
        ORDER BY stock_movements.createdAt DESC, stock_movements.id DESC
        LIMIT :limit OFFSET :offset
    """)
    abstract suspend fun stockMovementsPage(limit: Int, offset: Int): List<StockMovementWithMedicine>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertMedicine(medicine: Medicine): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertRemoteMedicine(medicine: Medicine)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertRemoteMedicines(medicines: List<Medicine>)

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE remoteId IN (:remoteIds)")
    abstract suspend fun medicinesByRemoteIds(remoteIds: List<String>): List<Medicine>

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE remoteId IS NOT NULL")
    abstract suspend fun remoteMedicines(): List<Medicine>

    @Query("DELETE FROM medicines WHERE remoteId IS NOT NULL")
    abstract suspend fun clearRemoteMedicines()

    @Query("DELETE FROM medicines WHERE remoteId IS NOT NULL AND remoteId NOT IN (:remoteIds)")
    abstract suspend fun removeMissingRemoteMedicines(remoteIds: List<String>)

    @Query("UPDATE medicines SET quantity=:quantity, updatedAt=:now WHERE remoteId=:remoteId")
    abstract suspend fun setRemoteQuantity(remoteId: String, quantity: Int, now: Long): Int

    @Transaction
    open suspend fun applyRemoteStockAdjustment(
        medicineId: Long,
        remoteId: String,
        quantity: Int,
        delta: Int,
        reason: String,
        now: Long
    ): Boolean {
        require(delta != 0) { "كمية الحركة لا يمكن أن تكون صفرًا" }
        require(quantity >= 0) { "المخزون لا يمكن أن يكون سالبًا" }
        if (setRemoteQuantity(remoteId, quantity, now) != 1) return false
        insertMovement(
            StockMovement(
                medicineId = medicineId,
                delta = delta,
                reason = reason,
                createdAt = now
            )
        )
        return true
    }

    @Query("SELECT id, name, category, sellingPrice, quantity, minimumQuantity, barcode, imageUri, updatedAt, remoteId FROM medicines WHERE remoteId=:remoteId LIMIT 1")
    abstract suspend fun medicineByRemoteId(remoteId: String): Medicine?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertSale(sale: Sale): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertRemoteSale(sale: Sale): Long

    @Query("SELECT id, total, createdAt, remoteSaleId, createdByDeviceName FROM sales WHERE remoteSaleId IN (:remoteSaleIds)")
    abstract suspend fun salesByRemoteSaleIds(remoteSaleIds: List<String>): List<Sale>

    @Query("DELETE FROM sale_items WHERE saleId=:saleId")
    abstract suspend fun clearSaleItems(saleId: Long)



    @Query("SELECT id, saleId, medicineId, medicineName, unitPrice, quantity, lineTotal, remoteId FROM sale_items WHERE id = :id LIMIT 1")
    abstract suspend fun saleItemById(id: Long): SaleItem?

    @Query("SELECT s.remoteSaleId FROM sales s INNER JOIN sale_items si ON si.saleId=s.id WHERE si.id=:saleItemId LIMIT 1")
    abstract suspend fun remoteSaleIdForItem(saleItemId: Long): String?

    @Query("SELECT id, saleId, medicineId, medicineName, unitPrice, quantity, lineTotal, remoteId FROM sale_items WHERE remoteId IN (:remoteIds)")
    abstract suspend fun saleItemsByRemoteIds(remoteIds: List<String>): List<SaleItem>

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM sale_returns WHERE saleItemId = :saleItemId")
    abstract suspend fun returnedQuantity(saleItemId: Long): Int

    @Query("SELECT id, saleItemId, medicineId, quantity, refundAmount, reason, createdAt, remoteOperationId FROM sale_returns WHERE remoteOperationId=:operationId LIMIT 1")
    abstract suspend fun saleReturnByOperationId(operationId: String): SaleReturn?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertPendingSaleReturn(operation: PendingSaleReturn): Long

    @Query("SELECT operationId, operationKey, saleItemId, quantity, reason, createdAt FROM pending_sale_returns WHERE operationKey=:key LIMIT 1")
    abstract suspend fun pendingSaleReturn(key: String): PendingSaleReturn?

    @Query("DELETE FROM pending_sale_returns WHERE operationKey=:key")
    abstract suspend fun deletePendingSaleReturn(key: String)

    @Query("SELECT id FROM sale_items WHERE remoteId=:remoteId LIMIT 1")
    abstract suspend fun saleItemLocalIdByRemoteId(remoteId: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertRemoteSaleReturns(records: List<SaleReturn>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertSaleReturn(record: SaleReturn)

    @Transaction
    open suspend fun recordSaleReturn(saleItemId: Long, quantity: Int, reason: String, refundAmountOverride: Double? = null, remoteOperationId: String? = null): Double {
        if (!remoteOperationId.isNullOrBlank()) {
            saleReturnByOperationId(remoteOperationId)?.let { return it.refundAmount }
        }
        require(quantity > 0) { "كمية المرتجع يجب أن تكون أكبر من صفر" }
        require(reason.isNotBlank()) { "اكتب سبب المرتجع" }
        val item = saleItemById(saleItemId) ?: error("الصنف غير موجود في الفاتورة")
        val alreadyReturned = returnedQuantity(saleItemId)
        require(quantity <= item.quantity - alreadyReturned) {
            "الكمية المتبقية للإرجاع: ${(item.quantity - alreadyReturned).coerceAtLeast(0)}"
        }
        val medicine = medicineById(item.medicineId) ?: error("لا يمكن ربط الصنف بمخزون الصيدلية")
        require(medicine.remoteId != null) { "الصنف غير مرتبط بمخزون الصيدلية السحابي" }
        val now = System.currentTimeMillis()
        val refund = refundAmountOverride ?: (item.unitPrice * quantity)
        require(refund.isFinite() && refund >= 0.0) { "قيمة المرتجع غير صالحة" }
        check(updateQuantity(medicine.id, quantity, now) == 1) { "تعذر إعادة الكمية للمخزون" }
        insertMovement(StockMovement(medicineId = medicine.id, delta = quantity, reason = "مرتجع فاتورة #${item.saleId}: ${reason.trim()}", createdAt = now))
        insertSaleReturn(SaleReturn(saleItemId = item.id, medicineId = medicine.id, quantity = quantity, refundAmount = refund, reason = reason.trim(), createdAt = now, remoteOperationId = remoteOperationId))
        return refund
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertDebt(debt: CustomerDebt): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertDebtItems(items: List<DebtItem>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertDebtPayment(payment: DebtPayment)

    @Query("UPDATE customer_debts SET paidAmount = :paid, updatedAt = :now WHERE id = :debtId AND paidAmount <= totalAmount AND :paid <= totalAmount")
    abstract suspend fun updateDebtPaidAmount(debtId: Long, paid: Double, now: Long): Int

    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId, createdByDeviceName FROM customer_debts WHERE paidAmount < totalAmount ORDER BY CASE WHEN :sort = 0 THEN customerName END COLLATE NOCASE ASC, CASE WHEN :sort = 1 THEN (totalAmount - paidAmount) END DESC, CASE WHEN :sort = 2 THEN createdAt END DESC, CASE WHEN :sort = 3 THEN createdAt END ASC, createdAt DESC LIMIT 500")
    abstract fun activeDebts(sort: Int): Flow<List<CustomerDebtWithDetails>>

    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId, createdByDeviceName FROM customer_debts WHERE paidAmount >= totalAmount ORDER BY createdAt DESC LIMIT 100")
    abstract fun paidDebts(): Flow<List<CustomerDebtWithDetails>>

    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId, createdByDeviceName FROM customer_debts WHERE id = :id LIMIT 1")
    abstract suspend fun debtById(id: Long): CustomerDebt?
    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId, createdByDeviceName FROM customer_debts WHERE remoteSaleId IN (:remoteSaleIds)")
    abstract suspend fun debtsByRemoteSaleIds(remoteSaleIds: List<String>): List<CustomerDebt>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertRemoteDebt(debt: CustomerDebt): Long

    @Query("DELETE FROM debt_items WHERE debtId=:debtId")
    abstract suspend fun clearDebtItems(debtId: Long)

    @Query("DELETE FROM debt_payments WHERE debtId=:debtId")
    abstract suspend fun clearDebtPayments(debtId: Long)


    @Query("UPDATE customer_debts SET remoteSaleId=:remoteSaleId WHERE id=:debtId")
    abstract suspend fun setDebtRemoteSaleId(debtId: Long, remoteSaleId: String)

    
    @Transaction
    open suspend fun createDebt(customerName: String, lines: List<DebtLineRequest>, initialPayment: Double): Long {
        require(customerName.isNotBlank()) { "اكتب اسم العميل" }
        require(lines.isNotEmpty() && lines.all { it.quantity > 0 }) { "أضف صنفًا واحدًا على الأقل" }
        require(initialPayment >= 0.0) { "الدفعة غير صحيحة" }
        val merged = lines.groupBy { it.medicineId }.mapValues { (_, rows) -> rows.sumOf { it.quantity } }
        val details = merged.map { (id, quantity) ->
            val medicine = medicineById(id) ?: error("أحد الأصناف لم يعد موجودًا")
            require(medicine.sellingPrice >= 0.0) { "سعر غير صالح" }
            Triple(medicine, quantity, medicine.sellingPrice)
        }
        val total = details.sumOf { (_, quantity, price) -> quantity * price }
        require(total > 0.0 && initialPayment <= total) { "الدفعة أكبر من إجمالي المديونية" }
        val now = System.currentTimeMillis()
        val debtId = insertDebt(CustomerDebt(customerName = customerName.trim(), totalAmount = total, paidAmount = initialPayment, createdAt = now, updatedAt = now))
        // A purchase recorded as debt is still a sale: deduct stock in the same
        // Room transaction so the same units cannot be sold a second time.
        details.forEach { (medicine, quantity, _) ->
            check(updateQuantity(medicine.id, -quantity, now) == 1) {
                "تعذر خصم مخزون الصنف: ${medicine.name}"
            }
            insertMovement(
                StockMovement(
                    medicineId = medicine.id,
                    delta = -quantity,
                    reason = "بيع آجل #$debtId",
                    createdAt = now
                )
            )
        }
        insertDebtItems(details.map { (medicine, quantity, price) ->
            DebtItem(debtId = debtId, medicineId = medicine.id, medicineName = medicine.name, unitPrice = price, quantity = quantity, lineTotal = price * quantity)
        })
        if (initialPayment > 0.0) insertDebtPayment(DebtPayment(debtId = debtId, amount = initialPayment, note = "دفعة عند إنشاء المديونية", createdAt = now))
        return debtId
    }

    @Transaction
    open suspend fun recordDebtPayment(debtId: Long, amount: Double) {
        require(amount.isFinite() && amount > 0.0) { "أدخل مبلغًا صحيحًا أكبر من صفر" }
        val debt = debtById(debtId) ?: error("المديونية غير موجودة")
        val remaining = debt.totalAmount - debt.paidAmount
        require(amount <= remaining + 0.000001) { "المبلغ أكبر من المتبقي: %.2f".format(remaining) }
        val now = System.currentTimeMillis()
        check(updateDebtPaidAmount(debtId, debt.paidAmount + amount, now) == 1) { "تعذر تحديث المديونية" }
        insertDebtPayment(DebtPayment(debtId = debtId, amount = amount, note = "دفعة جزئية", createdAt = now))
    }

    @Transaction
    open suspend fun markDebtPaid(debtId: Long) {
        val debt = debtById(debtId) ?: error("المديونية غير موجودة")
        val remaining = debt.totalAmount - debt.paidAmount
        if (remaining <= 0.000001) return
        val now = System.currentTimeMillis()
        check(updateDebtPaidAmount(debtId, debt.totalAmount, now) == 1) { "تعذر تسوية المديونية" }
        insertDebtPayment(DebtPayment(debtId = debtId, amount = remaining, note = "تسوية كاملة", createdAt = now))
    }

    @Transaction
    @Query("SELECT * FROM sales ORDER BY createdAt DESC LIMIT 100")
    abstract fun recentSales(): Flow<List<SaleWithItems>>

    @Query("SELECT medicineId, medicineName, SUM(quantity) AS soldQuantity, SUM(lineTotal) AS revenue FROM sale_items INNER JOIN sales ON sales.id = sale_items.saleId WHERE sales.createdAt >= :fromTime AND sales.createdAt < :toTime GROUP BY medicineId, medicineName ORDER BY soldQuantity DESC, revenue DESC LIMIT 10")
    abstract fun topSelling(fromTime: Long, toTime: Long): Flow<List<TopSellingMedicine>>

    @Query("SELECT COALESCE(SUM(total), 0) FROM sales WHERE createdAt >= :fromTime AND createdAt < :toTime")
    abstract fun revenueBetween(fromTime: Long, toTime: Long): Flow<Double>

    @Query("SELECT COUNT(*) FROM sales WHERE createdAt >= :fromTime AND createdAt < :toTime")
    abstract fun salesCountBetween(fromTime: Long, toTime: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertSaleItems(items: List<SaleItem>)

    @Query("UPDATE medicines SET quantity = quantity + :delta, updatedAt = :now WHERE id = :id AND quantity + :delta >= 0")
    abstract suspend fun updateQuantity(id: Long, delta: Int, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertMovement(movement: StockMovement)

    @Transaction
    open suspend fun adjustStock(id: Long, delta: Int, reason: String): Boolean {
        if (delta == 0) return false
        val changed = updateQuantity(id, delta, System.currentTimeMillis())
        if (changed != 1) return false
        insertMovement(StockMovement(medicineId = id, delta = delta, reason = reason))
        return true
    }

    @Transaction
    open suspend fun completeSale(lines: List<SaleLineRequest>): Long {
        require(lines.isNotEmpty()) { "السلة فارغة" }
        require(lines.all { it.quantity > 0 }) { "الكمية يجب أن تكون أكبر من صفر" }
        val merged = lines.groupBy { it.medicineId }.mapValues { (_, entries) -> entries.sumOf { it.quantity } }
        val medicines = merged.map { (id, quantity) ->
            val medicine = medicineById(id) ?: error("أحد الأصناف لم يعد موجودًا")
            require(medicine.quantity >= quantity) { "الكمية غير كافية للصنف: ${medicine.name}" }
            require(medicine.sellingPrice >= 0.0) { "سعر غير صالح للصنف: ${medicine.name}" }
            Triple(medicine, quantity, medicine.sellingPrice)
        }
        val now = System.currentTimeMillis()
        val total = medicines.sumOf { (_, quantity, price) -> price * quantity }
        val saleId = insertSale(Sale(total = total, createdAt = now))
        insertSaleItems(medicines.map { (medicine, quantity, price) ->
            SaleItem(
                saleId = saleId,
                medicineId = medicine.id,
                medicineName = medicine.name,
                unitPrice = price,
                quantity = quantity,
                lineTotal = price * quantity
            )
        })
        medicines.forEach { (medicine, quantity, _) ->
            check(updateQuantity(medicine.id, -quantity, now) == 1) {
                "تعذر خصم مخزون الصنف: ${medicine.name}"
            }
            insertMovement(StockMovement(medicineId = medicine.id, delta = -quantity, reason = "بيع #$saleId", createdAt = now))
        }
        return saleId
    }
}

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

    @Query("SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses FROM medicine_reference ORDER BY commercialNameAr COLLATE NOCASE, commercialNameEn COLLATE NOCASE LIMIT :limit OFFSET :offset")
    abstract fun browseMedicineReference(limit: Int, offset: Int): Flow<List<MedicineReference>>

    @Query("""
        SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses
        FROM medicine_reference
        WHERE CASE :category
            WHEN 'eye' THEN (LOWER(drugClass) LIKE '%eye%' OR LOWER(drugClass) LIKE '%ear%' OR LOWER(uses) LIKE '%العين%' OR LOWER(uses) LIKE '%الأذن%')
            WHEN 'pain' THEN (LOWER(drugClass) LIKE '%analges%' OR LOWER(drugClass) LIKE '%pain%' OR LOWER(drugClass) LIKE '%anti-inflammatory%' OR LOWER(uses) LIKE '%الألم%' OR LOWER(uses) LIKE '%الصداع%' OR LOWER(uses) LIKE '%الحرارة%')
            WHEN 'allergy' THEN (LOWER(drugClass) LIKE '%allerg%' OR LOWER(uses) LIKE '%الحساسية%')
            WHEN 'cold' THEN (LOWER(drugClass) LIKE '%cold%' OR LOWER(drugClass) LIKE '%cough%' OR LOWER(drugClass) LIKE '%decongest%' OR LOWER(uses) LIKE '%البرد%' OR LOWER(uses) LIKE '%الكحة%')
            WHEN 'antimicrobial' THEN (LOWER(drugClass) LIKE '%antimicrobial%' OR LOWER(drugClass) LIKE '%antibiot%' OR LOWER(drugClass) LIKE '%antibacterial%' OR LOWER(drugClass) LIKE '%antifungal%' OR LOWER(drugClass) LIKE '%antiviral%' OR LOWER(drugClass) LIKE '%antiparasitic%' OR LOWER(uses) LIKE '%البكتيريا%')
            WHEN 'digestive' THEN (LOWER(drugClass) LIKE '%digest%' OR LOWER(drugClass) LIKE '%gastro%' OR LOWER(uses) LIKE '%الهضم%' OR LOWER(uses) LIKE '%المعدة%')
            WHEN 'cardiovascular' THEN (LOWER(drugClass) LIKE '%cardio%' OR LOWER(drugClass) LIKE '%heart%' OR LOWER(drugClass) LIKE '%blood%' OR LOWER(uses) LIKE '%القلب%' OR LOWER(uses) LIKE '%الضغط%')
            WHEN 'diabetes' THEN (LOWER(drugClass) LIKE '%diabet%' OR LOWER(uses) LIKE '%السكري%' OR LOWER(uses) LIKE '%الأنسولين%')
            WHEN 'respiratory' THEN (LOWER(drugClass) LIKE '%respir%' OR LOWER(drugClass) LIKE '%asthma%' OR LOWER(uses) LIKE '%الربو%' OR LOWER(uses) LIKE '%التنفس%')
            WHEN 'dermatology' THEN (LOWER(drugClass) LIKE '%skin%' OR LOWER(drugClass) LIKE '%dermat%' OR LOWER(uses) LIKE '%الجلد%' OR LOWER(uses) LIKE '%الحروق%')
            WHEN 'women' THEN (LOWER(drugClass) LIKE '%women%' OR LOWER(drugClass) LIKE '%gyne%' OR LOWER(uses) LIKE '%المرأة%' OR LOWER(uses) LIKE '%الحمل%')
            WHEN 'oral' THEN (LOWER(drugClass) LIKE '%oral%' OR LOWER(drugClass) LIKE '%dental%' OR LOWER(drugClass) LIKE '%mouth%' OR LOWER(uses) LIKE '%الفم%' OR LOWER(uses) LIKE '%اللثة%')
            WHEN 'urinary' THEN (LOWER(drugClass) LIKE '%urinar%' OR LOWER(drugClass) LIKE '%renal%' OR LOWER(drugClass) LIKE '%kidney%' OR LOWER(uses) LIKE '%الكلى%' OR LOWER(uses) LIKE '%المسالك%')
            WHEN 'hormones' THEN (LOWER(drugClass) LIKE '%hormon%' OR LOWER(drugClass) LIKE '%endocrin%' OR LOWER(drugClass) LIKE '%thyroid%' OR LOWER(uses) LIKE '%الهرمون%' OR LOWER(uses) LIKE '%الغدة%')
            WHEN 'immunity' THEN (LOWER(drugClass) LIKE '%immun%' OR LOWER(uses) LIKE '%المناعة%')
            WHEN 'neurological' THEN (LOWER(drugClass) LIKE '%neuro%' OR LOWER(drugClass) LIKE '%nervous%' OR LOWER(uses) LIKE '%الأعصاب%' OR LOWER(uses) LIKE '%الصرع%')
            WHEN 'bone' THEN (LOWER(drugClass) LIKE '%bone%' OR LOWER(drugClass) LIKE '%joint%' OR LOWER(uses) LIKE '%العظام%' OR LOWER(uses) LIKE '%المفاصل%')
            WHEN 'hemorrhoids' THEN (LOWER(drugClass) LIKE '%hemorrhoid%' OR LOWER(drugClass) LIKE '%varicose%' OR LOWER(uses) LIKE '%البواسير%' OR LOWER(uses) LIKE '%الدوالي%')
            WHEN 'sexual' THEN (LOWER(drugClass) LIKE '%sexual%' OR LOWER(drugClass) LIKE '%erectile%' OR LOWER(uses) LIKE '%الانتصاب%' OR LOWER(uses) LIKE '%القذف%')
            WHEN 'smoking' THEN (LOWER(drugClass) LIKE '%smoking%' OR LOWER(drugClass) LIKE '%cessation%' OR LOWER(uses) LIKE '%التدخين%')
            WHEN 'sera' THEN (LOWER(drugClass) LIKE '%serum%' OR LOWER(drugClass) LIKE '%vaccine%' OR LOWER(drugClass) LIKE '%immunoglobulin%' OR LOWER(uses) LIKE '%الأمصال%')
            WHEN 'oncology' THEN (LOWER(drugClass) LIKE '%oncolog%' OR LOWER(drugClass) LIKE '%antineoplastic%' OR LOWER(uses) LIKE '%الأورام%' OR LOWER(uses) LIKE '%السرطان%')
            WHEN 'specialized' THEN (LOWER(drugClass) LIKE '%fertility%' OR LOWER(drugClass) LIKE '%rheumatoid%' OR LOWER(drugClass) LIKE '%specialty%' OR LOWER(uses) LIKE '%الخصوبة%' OR LOWER(uses) LIKE '%الروماتويدي%')
            ELSE 0
        END
        ORDER BY commercialNameAr COLLATE NOCASE
        LIMIT :limit OFFSET :offset
    """)
    abstract fun searchMedicineReferenceWebsiteCategory(category: String, limit: Int = 20, offset: Int = 0): Flow<List<MedicineReference>>

    @Query("""
        SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer,
               drugClass, route, priceEgp, barcode, uses
        FROM medicine_reference
        WHERE
            (:term1 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term1) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term1) || '%'))
            OR (:term2 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term2) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term2) || '%'))
            OR (:term3 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term3) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term3) || '%'))
            OR (:term4 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term4) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term4) || '%'))
            OR (:term5 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term5) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term5) || '%'))
            OR (:term6 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term6) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term6) || '%'))
            OR (:term7 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term7) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term7) || '%'))
            OR (:term8 != '' AND (LOWER(COALESCE(drugClass, '')) LIKE '%' || LOWER(:term8) || '%' OR LOWER(COALESCE(uses, '')) LIKE '%' || LOWER(:term8) || '%'))
        ORDER BY commercialNameAr COLLATE NOCASE
        LIMIT :limit OFFSET :offset
    """)
    abstract fun searchMedicineReferenceWebsiteSubcategory(
        term1: String, term2: String, term3: String, term4: String,
        term5: String, term6: String, term7: String, term8: String,
        limit: Int = 20, offset: Int = 0
    ): Flow<List<MedicineReference>>: Flow<List<MedicineReference>>

    @Query("SELECT id, commercialNameEn, commercialNameAr, scientificName, manufacturer, drugClass, route, priceEgp, barcode, uses FROM medicine_reference WHERE CASE :category WHEN 'cardiovascular' THEN (LOWER(drugClass) LIKE '%cardio%' OR LOWER(drugClass) LIKE '%heart%' OR LOWER(drugClass) LIKE '%blood%' OR LOWER(uses) LIKE '%القلب%' OR LOWER(uses) LIKE '%الضغط%') WHEN 'neurological' THEN (LOWER(drugClass) LIKE '%neuro%' OR LOWER(drugClass) LIKE '%nervous%' OR LOWER(uses) LIKE '%الأعصاب%' OR LOWER(uses) LIKE '%الصرع%') WHEN 'digestive' THEN (LOWER(drugClass) LIKE '%digest%' OR LOWER(drugClass) LIKE '%gastro%' OR LOWER(uses) LIKE '%الهضم%' OR LOWER(uses) LIKE '%المعدة%') WHEN 'diabetes' THEN (LOWER(drugClass) LIKE '%diabet%' OR LOWER(uses) LIKE '%السكري%' OR LOWER(uses) LIKE '%الأنسولين%') WHEN 'respiratory' THEN (LOWER(drugClass) LIKE '%respir%' OR LOWER(drugClass) LIKE '%asthma%' OR LOWER(uses) LIKE '%الربو%' OR LOWER(uses) LIKE '%التنفس%') WHEN 'allergy' THEN (LOWER(drugClass) LIKE '%allerg%' OR LOWER(uses) LIKE '%الحساسية%') WHEN 'cold' THEN (LOWER(drugClass) LIKE '%cold%' OR LOWER(drugClass) LIKE '%cough%' OR LOWER(uses) LIKE '%البرد%' OR LOWER(uses) LIKE '%الكحة%') WHEN 'antimicrobial' THEN (LOWER(drugClass) LIKE '%antimicrobial%' OR LOWER(drugClass) LIKE '%antibiot%' OR LOWER(drugClass) LIKE '%antibacterial%' OR LOWER(drugClass) LIKE '%antifungal%' OR LOWER(uses) LIKE '%البكتيريا%') WHEN 'eye' THEN (LOWER(drugClass) LIKE '%eye%' OR LOWER(drugClass) LIKE '%ear%' OR LOWER(uses) LIKE '%العين%' OR LOWER(uses) LIKE '%الأذن%') WHEN 'dermatology' THEN (LOWER(drugClass) LIKE '%skin%' OR LOWER(drugClass) LIKE '%dermat%' OR LOWER(uses) LIKE '%الجلد%' OR LOWER(uses) LIKE '%الحروق%') WHEN 'women' THEN (LOWER(drugClass) LIKE '%women%' OR LOWER(drugClass) LIKE '%gyne%' OR LOWER(uses) LIKE '%المرأة%' OR LOWER(uses) LIKE '%الحمل%') WHEN 'urinary' THEN (LOWER(drugClass) LIKE '%urinar%' OR LOWER(drugClass) LIKE '%renal%' OR LOWER(uses) LIKE '%الكلى%' OR LOWER(uses) LIKE '%المسالك%') WHEN 'bone' THEN (LOWER(drugClass) LIKE '%bone%' OR LOWER(drugClass) LIKE '%joint%' OR LOWER(uses) LIKE '%العظام%' OR LOWER(uses) LIKE '%المفاصل%') WHEN 'oncology' THEN (LOWER(drugClass) LIKE '%oncolog%' OR LOWER(drugClass) LIKE '%antineoplastic%' OR LOWER(uses) LIKE '%الأورام%' OR LOWER(uses) LIKE '%السرطان%') WHEN 'vitamins' THEN (LOWER(drugClass) LIKE '%vitamin%' OR LOWER(drugClass) LIKE '%supplement%' OR LOWER(uses) LIKE '%فيتامين%' OR LOWER(uses) LIKE '%المكملات%') ELSE 0 END ORDER BY commercialNameAr COLLATE NOCASE LIMIT :limit OFFSET :offset")
    abstract fun searchMedicineReferenceCategory(category: String, limit: Int = 20, offset: Int = 0): Flow<List<MedicineReference>>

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

    @Query("SELECT id, total, createdAt, remoteSaleId FROM sales WHERE remoteSaleId IN (:remoteSaleIds)")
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

    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId FROM customer_debts WHERE paidAmount < totalAmount ORDER BY CASE WHEN :sort = 0 THEN customerName END COLLATE NOCASE ASC, CASE WHEN :sort = 1 THEN (totalAmount - paidAmount) END DESC, CASE WHEN :sort = 2 THEN createdAt END DESC, CASE WHEN :sort = 3 THEN createdAt END ASC, createdAt DESC LIMIT 500")
    abstract fun activeDebts(sort: Int): Flow<List<CustomerDebtWithDetails>>

    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId FROM customer_debts WHERE paidAmount >= totalAmount ORDER BY createdAt DESC LIMIT 100")
    abstract fun paidDebts(): Flow<List<CustomerDebtWithDetails>>

    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId FROM customer_debts WHERE id = :id LIMIT 1")
    abstract suspend fun debtById(id: Long): CustomerDebt?
    @Query("SELECT id, customerName, totalAmount, paidAmount, createdAt, updatedAt, remoteSaleId FROM customer_debts WHERE remoteSaleId IN (:remoteSaleIds)")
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

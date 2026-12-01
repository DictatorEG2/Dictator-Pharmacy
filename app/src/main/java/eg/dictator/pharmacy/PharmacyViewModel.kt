package eg.dictator.pharmacy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import eg.dictator.pharmacy.network.PharmacyDataApi
import eg.dictator.pharmacy.network.CommunityMedicineImageApi
import eg.dictator.pharmacy.security.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import eg.dictator.pharmacy.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch


private fun compressSharedMedicineImage(context: Context, imageUri: String?): ByteArray? {
    if (imageUri.isNullOrBlank() || imageUri.startsWith("https://", ignoreCase = true) || imageUri.startsWith("http://", ignoreCase = true)) return null
    val uri = Uri.parse(imageUri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsStream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalArgumentException("تعذر فتح صورة الدواء")
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("ملف الصورة غير صالح")
    var sample = 1
    while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IllegalArgumentException("تعذر قراءة صورة الدواء")
    val scale = minOf(1.0, 900.0 / maxOf(decoded.width, decoded.height))
    val bitmap = if (scale < 1.0) Bitmap.createScaledBitmap(
        decoded, (decoded.width * scale).toInt().coerceAtLeast(1),
        (decoded.height * scale).toInt().coerceAtLeast(1), true
    ) else decoded
    val branded = applyDictatorPharmacyWatermark(bitmap)
    val output = ByteArrayOutputStream()
    var quality = 82
    do {
        output.reset()
        branded.compress(Bitmap.CompressFormat.JPEG, quality, output)
        quality -= 8
    } while (output.size() > 350 * 1024 && quality >= 42)
    branded.recycle()
    if (bitmap !== decoded) bitmap.recycle()
    decoded.recycle()
    if (output.size() > 350 * 1024) throw IllegalArgumentException("حجم الصورة كبير جدًا حتى بعد الضغط")
    return output.toByteArray()
}

private fun applyDictatorPharmacyWatermark(source: Bitmap): Bitmap {
    val branded = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(branded)
    canvas.drawBitmap(source, 0f, 0f, null)
    val width = source.width.toFloat()
    val height = source.height.toFloat()
    val band = (minOf(width, height) * 0.12f).coerceIn(38f, 88f)

    val barPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(190, 13, 20, 32)
        style = android.graphics.Paint.Style.FILL
    }
    canvas.drawRect(0f, 0f, width, band, barPaint)
    canvas.drawRect(0f, height - band, width, height, barPaint)

    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        textSize = band * 0.52f
        setShadowLayer(band * 0.035f, 0f, 1f, android.graphics.Color.BLACK)
    }
    canvas.drawText("Dictator", width / 2f, band * 0.69f, textPaint)
    canvas.drawText("pharmacy", width / 2f, height - band * 0.28f, textPaint)

    // Small Rod of Asclepius emblem: a staff with a single winding serpent.
    val cx = width / 2f
    val cy = height / 2f
    val radius = minOf(width, height) * 0.105f
    val sealPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(175, 13, 20, 32)
        style = android.graphics.Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, radius, sealPaint)

    val staffPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(214, 178, 104)
        strokeWidth = (radius * 0.11f).coerceAtLeast(2f)
        strokeCap = android.graphics.Paint.Cap.ROUND
        style = android.graphics.Paint.Style.STROKE
    }
    canvas.drawLine(cx, cy - radius * 0.72f, cx, cy + radius * 0.72f, staffPaint)

    val snakePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(220, 230, 238)
        strokeWidth = (radius * 0.13f).coerceAtLeast(2.5f)
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        style = android.graphics.Paint.Style.STROKE
    }
    val snake = android.graphics.Path().apply {
        moveTo(cx - radius * 0.04f, cy - radius * 0.62f)
        cubicTo(cx + radius * 0.88f, cy - radius * 0.48f, cx + radius * 0.82f, cy - radius * 0.05f, cx, cy + radius * 0.02f)
        cubicTo(cx - radius * 0.82f, cy + radius * 0.10f, cx - radius * 0.78f, cy + radius * 0.48f, cx + radius * 0.03f, cy + radius * 0.60f)
    }
    canvas.drawPath(snake, snakePaint)
    canvas.drawCircle(cx - radius * 0.05f, cy - radius * 0.64f, radius * 0.10f, snakePaint.apply { style = android.graphics.Paint.Style.FILL })
    return branded
}

private fun fuzzyMedicineMatches(query: String, candidates: List<MedicineReference>): List<MedicineReference> {
    val maxDistance = maxOf(1, query.length / 3)
    fun distance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, previous[j] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
    fun bestWindowDistance(target: String): Int {
        if (target.isBlank()) return Int.MAX_VALUE
        val minLength = (query.length - maxDistance).coerceAtLeast(1)
        val maxLength = (query.length + maxDistance).coerceAtMost(target.length)
        if (maxLength < minLength) return Int.MAX_VALUE
        var best = Int.MAX_VALUE
        for (length in minLength..maxLength) {
            for (start in 0..(target.length - length)) {
                best = minOf(best, distance(query, target.substring(start, start + length)))
                if (best == 0) return 0
            }
        }
        return best
    }
    return candidates.map { medicine ->
        val score = listOf(medicine.commercialNameAr, medicine.commercialNameEn)
            .map { bestWindowDistance(normalizeMedicineQuery(it)) }.minOrNull() ?: Int.MAX_VALUE
        medicine to score
    }.asSequence()
        .filter { it.second <= maxDistance }
        .sortedWith(compareBy<Pair<MedicineReference, Int>> { it.second }.thenBy { it.first.commercialNameAr })
        .take(20)
        .map { it.first }
        .toList()
}

internal class PharmacyViewModel(
    private val dao: MedicineDao,
    private val session: SecureSessionStore.Session
) : ViewModel() {
    init {
        refreshCloudCatalog()
        setReportRange(startOfDay(), startOfDay() + 24L * 60 * 60 * 1000)
    }

    fun refreshNow() { refreshCloudCatalog() }

    private fun refreshCloudCatalog() {
        viewModelScope.launch {
            try {
                val remoteIds = mutableListOf<String>()
                var page = 1
                var catalogueComplete = false
                while (page <= 5000) {
                    val remotePage = withContext(Dispatchers.IO) {
                        PharmacyDataApi.listMedicines(session.token, page = page)
                    }
                    val pageIds = remotePage.map { it.id }
                    val existingByRemoteId = if (pageIds.isEmpty()) emptyMap() else {
                        dao.medicinesByRemoteIds(pageIds).associateBy { it.remoteId }
                    }
                    val syncedAt = System.currentTimeMillis()
                    if (remotePage.isNotEmpty()) {
                        dao.upsertRemoteMedicines(remotePage.map { item ->
                            val old = existingByRemoteId[item.id]
                            Medicine(
                                id = old?.id ?: 0,
                                name = item.name,
                                category = item.category.orEmpty(),
                                sellingPrice = item.salePriceMinor / 100.0,
                                quantity = item.quantity,
                                minimumQuantity = item.lowStockThreshold,
                                barcode = item.barcode,
                                imageUri = item.imageUrl ?: old?.imageUri,
                                updatedAt = syncedAt,
                                remoteId = item.id
                            )
                        })
                        remoteIds += pageIds
                    }
                    if (remotePage.size < 20) {
                        catalogueComplete = true
                        break
                    }
                    page++
                }

                if (!catalogueComplete) error("اكتمل حد صفحات مزامنة المخزون قبل تنزيل كل البيانات.")
                if (remoteIds.isNotEmpty()) dao.removeMissingRemoteMedicines(remoteIds)
                else dao.clearRemoteMedicines()
                refreshCloudDebts()
            } catch (_: Exception) {
                // Keep cached rows and remove stale entries only after every page succeeds.
            }
        }
    }

    private suspend fun refreshCloudDebts() {
        var page = 1
        var globalIndex = 0

        while (page <= 5000) {
            val sales = withContext(Dispatchers.IO) {
                PharmacyDataApi.getSales(session.token, page)
            }
            if (sales.isEmpty()) break

            val saleIds = sales.map { it.id }
            val existingSales = dao.salesByRemoteSaleIds(saleIds).associateBy { it.remoteSaleId }
            val existingDebts = dao.debtsByRemoteSaleIds(saleIds).associateBy { it.remoteSaleId }
            val selectedSales = sales.filter { sale ->
                val selected = globalIndex < 20 || sale.customerName != null || sale.dueMinor > 0 || sale.refundedMinor > 0 || existingDebts[sale.id] != null
                globalIndex++
                selected
            }

            val detailsBySaleId = selectedSales.chunked(20).flatMap { batch ->
                withContext(Dispatchers.IO) {
                    PharmacyDataApi.getSaleDetailsBatch(session.token, batch.map { it.id })
                }
            }.associateBy { it.sale.id }
            val remoteMedicineIds = detailsBySaleId.values
                .flatMap { it.items }
                .map { it.medicineId }
                .distinct()
            val localMedicineByRemoteId = if (remoteMedicineIds.isEmpty()) emptyMap() else {
                dao.medicinesByRemoteIds(remoteMedicineIds).associateBy { it.remoteId }
            }

            selectedSales.forEach { sale ->
                val oldDebt = existingDebts[sale.id]
                val details = detailsBySaleId[sale.id] ?: return@forEach
                val oldSale = existingSales[sale.id]
                val localSaleId = dao.upsertRemoteSale(
                    Sale(
                        id = oldSale?.id ?: 0,
                        total = sale.totalMinor / 100.0,
                        createdAt = sale.createdAt * 1000L,
                        remoteSaleId = sale.id,
                        createdByDeviceName = sale.createdByDeviceName
                    )
                )

                if (details.items.isNotEmpty()) {
                    val remoteItemIds = details.items.map { it.id }
                    val knownItemIds = dao.saleItemsByRemoteIds(remoteItemIds).mapNotNull { it.remoteId }.toSet()
                    val newItems = details.items.filterNot { it.id in knownItemIds }
                    if (newItems.isNotEmpty()) {
                        dao.insertSaleItems(newItems.map { item ->
                            SaleItem(
                                saleId = localSaleId,
                                medicineId = localMedicineByRemoteId[item.medicineId]?.id ?: 0L,
                                medicineName = item.medicineName,
                                unitPrice = item.unitPriceMinor / 100.0,
                                quantity = item.quantity,
                                lineTotal = item.lineTotalMinor / 100.0,
                                remoteId = item.id
                            )
                        })
                    }
                }

                if (details.returns.isNotEmpty()) {
                    val localReturns = details.returns.mapNotNull { record ->
                        val localItemId = dao.saleItemLocalIdByRemoteId(record.saleItemId) ?: return@mapNotNull null
                        val item = dao.saleItemById(localItemId) ?: return@mapNotNull null
                        SaleReturn(
                            saleItemId = localItemId,
                            medicineId = item.medicineId,
                            quantity = record.quantity,
                            refundAmount = record.refundMinor / 100.0,
                            reason = record.reason,
                            createdAt = record.createdAt * 1000L,
                            remoteReturnId = record.id
                        )
                    }
                    if (localReturns.isNotEmpty()) dao.insertRemoteSaleReturns(localReturns)
                }

                if (sale.customerName != null || sale.dueMinor > 0 || oldDebt != null) {
                    val debtId = dao.upsertRemoteDebt(
                        CustomerDebt(
                            id = oldDebt?.id ?: 0,
                            customerName = sale.customerName ?: "عميل بدون اسم",
                            totalAmount = sale.totalMinor / 100.0,
                            paidAmount = sale.paidMinor / 100.0,
                            createdAt = sale.createdAt * 1000L,
                            updatedAt = System.currentTimeMillis(),
                            remoteSaleId = sale.id,
                            createdByDeviceName = sale.createdByDeviceName
                        )
                    )
                    dao.clearDebtItems(debtId)
                    dao.clearDebtPayments(debtId)
                    if (details.items.isNotEmpty()) {
                        dao.insertDebtItems(details.items.map { item ->
                            DebtItem(
                                debtId = debtId,
                                medicineId = localMedicineByRemoteId[item.medicineId]?.id,
                                medicineName = item.medicineName,
                                unitPrice = item.unitPriceMinor / 100.0,
                                quantity = item.quantity,
                                lineTotal = item.lineTotalMinor / 100.0
                            )
                        })
                    }
                    details.payments.forEach { payment ->
                        dao.insertDebtPayment(
                            DebtPayment(
                                debtId = debtId,
                                amount = payment.amountMinor / 100.0,
                                note = "دفعة سحابية",
                                createdAt = payment.createdAt * 1000L
                            )
                        )
                    }
                }
            }

            if (sales.size < 20) break
            page++
        }
        if (page > 5000) error("اكتمل حد صفحات مزامنة المبيعات قبل الوصول لنهاية البيانات.")
    }
    val searchText = MutableStateFlow("")
    private val referencePage = MutableStateFlow(0)
    private val categoryFilter = MutableStateFlow<String?>(null)
    private val subcategoryFilter = MutableStateFlow<String?>(null)
    fun setCategoryFilter(value: String?) {
        referencePage.value = 0
        categoryFilter.value = value
        subcategoryFilter.value = null
    }
    /** [value] is a key from websiteSubcategoryKey(), e.g. "pain:2". */
    fun setSubcategoryFilter(value: String?) {
        referencePage.value = 0
        subcategoryFilter.value = value
    }
    fun setSearchText(value: String) {
        referencePage.value = 0
        searchText.value = value
    }
    fun loadMoreReferenceMedicines() { referencePage.value += 1 }
    private val pageSize = 20
    // Each page re-queries from the start with a growing limit, so the list keeps the items of
    // earlier pages. (Offset-only paging replaced the list with just the newest 20 items and
    // made the "show more" button disappear after the first click.)
    val referenceMedicines = combine(searchText, categoryFilter, subcategoryFilter, referencePage) { query, category, subcategory, page ->
        listOf(query, category, subcategory, page)
    }.flatMapLatest { values ->
        val query = values[0] as String
        val category = values[1] as String?
        val subcategory = values[2] as String?
        val page = values[3] as Int
        val limit = pageSize * (page + 1)
        val normalized = normalizeMedicineQuery(query)
        when {
            subcategory != null && normalized.isBlank() -> dao.medicineReferencesBySubcategory(subcategory, limit, 0)
            category != null && normalized.isBlank() -> dao.medicineReferencesByCategory(category, limit, 0)
            normalized.isBlank() -> dao.browseMedicineReference(limit = limit, offset = 0)
            else -> dao.searchMedicineReference(normalized, limit = limit, offset = 0).flatMapLatest { exact ->
                if (exact.isNotEmpty() || page > 0 || normalized.length < 3) flowOf(exact)
                else dao.searchMedicineReferenceCandidates(normalized.take(3), limit = 250).map { candidates -> fuzzyMedicineMatches(normalized, candidates) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Number of drugs in the selected section/subsection (null when no section is selected). */
    val selectedSectionCount = combine(categoryFilter, subcategoryFilter) { category, subcategory -> category to subcategory }
        .flatMapLatest { (category, subcategory) ->
            when {
                subcategory != null -> dao.countBySubcategory(subcategory).map<Int, Int?> { it }
                category != null -> dao.countByCategory(category).map<Int, Int?> { it }
                else -> flowOf(null)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val referenceMedicineCount = dao.observeReferenceCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val referencePageIndex = referencePage.asStateFlow()
    val medicines = searchText.flatMapLatest { dao.search(normalizeMedicineQuery(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allMedicines = dao.allMedicines().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val lowStock = dao.lowStock().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val outOfStock = dao.outOfStock().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val stockMovementPageSize = 20
    private val mutableStockMovements = MutableStateFlow<List<StockMovementWithMedicine>>(emptyList())
    val stockMovements = mutableStockMovements.asStateFlow()
    private val mutableHasMoreStockMovements = MutableStateFlow(true)
    val hasMoreStockMovements = mutableHasMoreStockMovements.asStateFlow()
    private var loadingStockMovements = false
    private var stockMovementGeneration = 0

    init {
        loadMoreStockMovements()
    }

    fun loadMoreStockMovements() {
        if (loadingStockMovements || !mutableHasMoreStockMovements.value) return
        loadingStockMovements = true
        val generation = stockMovementGeneration
        viewModelScope.launch {
            try {
                val offset = mutableStockMovements.value.size
                val page = withContext(Dispatchers.IO) {
                    dao.stockMovementsPage(stockMovementPageSize, offset)
                }
                if (generation == stockMovementGeneration) {
                    mutableStockMovements.value = if (offset == 0) page else mutableStockMovements.value + page
                    mutableHasMoreStockMovements.value = page.size == stockMovementPageSize
                }
            } finally {
                if (generation == stockMovementGeneration) loadingStockMovements = false
            }
        }
    }

    private fun refreshStockMovements() {
        stockMovementGeneration++
        loadingStockMovements = false
        mutableStockMovements.value = emptyList()
        mutableHasMoreStockMovements.value = true
        loadMoreStockMovements()
    }
    val recentSales = dao.recentSales().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val debtSort = MutableStateFlow(2)
    val activeDebts = debtSort.flatMapLatest { dao.activeDebts(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val paidDebts = dao.paidDebts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun setDebtSort(sort: Int) { debtSort.value = sort }
    fun createDebt(name: String, lines: List<DebtLineRequest>, paid: Double, done: (Result<Long>) -> Unit) {
        viewModelScope.launch {
            try {
                val remoteLines = lines.map { line ->
                    val medicine = dao.medicineById(line.medicineId) ?: error("أحد الأصناف لم يعد موجودًا")
                    val remoteId = medicine.remoteId ?: error("هذا الصنف غير مرتبط بمخزون الصيدلية السحابي")
                    remoteId to line.quantity
                }
                val remoteSaleId = withContext(Dispatchers.IO) {
                    val customer = PharmacyDataApi.listCustomers(session.token, name, 1)
                        .firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
                    val customerId = customer?.id ?: PharmacyDataApi.createCustomer(session.token, name.trim(), null, null)
                    val response = PharmacyDataApi.createSale(
                        session.token, java.util.UUID.randomUUID().toString(), remoteLines,
                        customerId, (paid * 100.0).toLong()
                    )
                    response.optString("saleId").takeIf { it.isNotBlank() }
                        ?: error("لم يصل رقم الفاتورة من الخادم")
                }
                val localId = dao.createDebt(name, lines, paid)
                dao.setDebtRemoteSaleId(localId, remoteSaleId)
                refreshCloudCatalog()
                done(Result.success(localId))
            } catch (e: Exception) { done(Result.failure(e)) }
        }
    }
    private val pendingDebtAppendOperations = mutableMapOf<String, String>()

    fun appendDebtItems(id: Long, lines: List<DebtLineRequest>, done: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            try {
                require(lines.isNotEmpty()) { "أضف صنفًا واحدًا على الأقل" }
                val debt = dao.debtById(id) ?: error("المديونية غير موجودة")
                val remoteSaleId = debt.remoteSaleId ?: error("هذه المديونية غير مرتبطة بالخادم")
                val remoteLines = lines.map { line ->
                    val medicine = dao.medicineById(line.medicineId) ?: error("أحد الأصناف لم يعد موجودًا")
                    val remoteId = medicine.remoteId ?: error("أحد الأصناف غير مرتبط بالمخزون السحابي")
                    remoteId to line.quantity
                }
                val operationKey = id.toString() + "|" + remoteLines.sortedBy { it.first }.joinToString("|") { "${it.first}:${it.second}" }
                val operationId = pendingDebtAppendOperations.getOrPut(operationKey) { java.util.UUID.randomUUID().toString() }
                withContext(Dispatchers.IO) {
                    PharmacyDataApi.appendSaleItems(session.token, remoteSaleId, operationId, remoteLines)
                }
                pendingDebtAppendOperations.remove(operationKey)
                refreshCloudCatalog()
                done(Result.success(Unit))
            } catch (error: Exception) {
                done(Result.failure(error))
            }
        }
    }

    fun payDebt(id: Long, amount: Double, done: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            try {
                val debt = dao.debtById(id) ?: error("المديونية غير موجودة")
                debt.remoteSaleId?.let { remoteId ->
                    withContext(Dispatchers.IO) {
                        PharmacyDataApi.addSalePayment(session.token, remoteId, (amount * 100.0).toLong())
                    }
                }
                dao.recordDebtPayment(id, amount)
                done(Result.success(Unit))
            } catch (e: Exception) { done(Result.failure(e)) }
        }
    }
    fun settleDebt(id: Long, done: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            try {
                val debt = dao.debtById(id) ?: error("المديونية غير موجودة")
                val remaining = (debt.totalAmount - debt.paidAmount).coerceAtLeast(0.0)
                if (remaining > 0.000001) {
                    debt.remoteSaleId?.let { remoteId ->
                        withContext(Dispatchers.IO) {
                            PharmacyDataApi.addSalePayment(session.token, remoteId, (remaining * 100.0).toLong())
                        }
                    }
                }
                dao.markDebtPaid(id)
                done(Result.success(Unit))
            } catch (e: Exception) { done(Result.failure(e)) }
        }
    }
    private val remoteReport = MutableStateFlow(
        eg.dictator.pharmacy.network.RemoteReport(0, 0, 0, 0)
    )
    val reportRevenue = remoteReport.map { it.revenueMinor / 100.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
    val reportCount = remoteReport.map { it.saleCount }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val reportTopSelling = remoteReport.map { report ->
        report.topSelling.mapIndexed { index, item ->
            TopSellingMedicine(index.toLong(), item.medicineName, item.soldQuantity, item.revenueMinor / 100.0)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setReportRange(from: Long, to: Long) {
        if (session.role != "manager") return
        viewModelScope.launch {
            try {
                remoteReport.value = withContext(Dispatchers.IO) {
                    PharmacyDataApi.getReport(session.token, from / 1000L, to / 1000L)
                }
            } catch (_: Exception) { }
        }
    }

    fun addMedicine(
        context: Context, name: String, category: String, price: Double, quantity: Int, imageUri: String?,
        done: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val imageBytes = withContext(Dispatchers.IO) { compressSharedMedicineImage(context, imageUri) }
                var imageUploadError: Exception? = null
                val result = withContext(Dispatchers.IO) {
                    val id = PharmacyDataApi.createMedicine(
                        session.token, name.trim(), category.trim(), null,
                        "piece", (price * 100.0).toLong(), 3,
                        imageUri?.takeIf { it.startsWith("https://", ignoreCase = true) }
                    )
                    if (quantity > 0) PharmacyDataApi.receiveStock(session.token, id, quantity)
                    val sharedImageUrl = if (imageBytes != null) {
                        try { PharmacyDataApi.uploadMedicineImage(session.token, id, imageBytes) }
                        catch (error: Exception) { imageUploadError = error; null }
                    } else imageUri?.takeIf { it.startsWith("https://", ignoreCase = true) }
                    id to sharedImageUrl
                }
                val remoteId = result.first
                val sharedImageUrl = result.second
                dao.upsertRemoteMedicine(
                    Medicine(
                        name = name.trim(), category = category.trim(),
                        sellingPrice = price, quantity = quantity,
                        imageUri = sharedImageUrl ?: imageUri,
                        remoteId = remoteId
                    )
                )
                if (quantity > 0) {
                    val saved = dao.medicineByRemoteId(remoteId) ?: error("تمت إضافة الدواء لكن تعذر العثور عليه محليًا")
                    dao.insertMovement(
                        StockMovement(
                            medicineId = saved.id,
                            delta = quantity,
                            reason = "رصيد افتتاحي عند إضافة الدواء"
                        )
                    )
                }
                refreshStockMovements()
                refreshCloudCatalog()
                if (imageUploadError != null) {
                    done(Result.failure(IllegalStateException("تمت إضافة الدواء والمخزون، لكن تعذر رفع الصورة: " + imageUploadError?.message)))
                } else done(Result.success(Unit))
            } catch (error: Exception) {
                done(Result.failure(error))
            }
        }
    }

    fun uploadCommunityMedicineImage(
        context: Context, medicineName: String, imageUri: String,
        done: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val imageBytes = withContext(Dispatchers.IO) {
                    compressSharedMedicineImage(context, imageUri)
                        ?: throw IllegalArgumentException("اختر صورة من الجهاز أولًا")
                }
                val result = withContext(Dispatchers.IO) {
                    CommunityMedicineImageApi.uploadImage(session.token, medicineName, imageBytes)
                }
                if (result.uploaded) {
                    invalidateCommunityMedicineImageLookup(medicineName)
                    MedicineImageStore.delete(
                        context,
                        "community_" + MedicineImageStore.nameId(medicineName)
                    )
                }
                done(Result.success(result.uploaded))
            } catch (error: Exception) {
                done(Result.failure(error))
            }
        }
    }

    fun adjustStock(id: Long, delta: Int, reason: String, done: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val medicine = dao.medicineById(id) ?: error("الدواء غير موجود")
                val remoteId = medicine.remoteId ?: error("هذا الدواء غير مرتبط بالخادم")
                withContext(Dispatchers.IO) {
                    PharmacyDataApi.adjustStock(session.token, remoteId, delta, reason)
                }
                val now = System.currentTimeMillis()
                val updated = dao.applyRemoteStockAdjustment(
                    medicineId = medicine.id,
                    remoteId = remoteId,
                    quantity = medicine.quantity + delta,
                    delta = delta,
                    reason = reason,
                    now = now
                )
                check(updated) { "تم تعديل المخزون بالخادم لكن تعذر تحديث سجل الجهاز؛ أعد المزامنة." }
                refreshStockMovements()
                done(Result.success(Unit))
            } catch (error: Exception) {
                done(Result.failure(error))
            }
        }
    }

    private val pendingSaleOperations = mutableMapOf<String, String>()

    fun completeSale(lines: List<SaleLineRequest>, discountPercent: Double, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val operationKey = lines.sortedBy { it.medicineId }
                    .joinToString("|") { "${it.medicineId}:${it.quantity}" } + "|discount:" + discountPercent
                val operationId = pendingSaleOperations.getOrPut(operationKey) {
                    java.util.UUID.randomUUID().toString()
                }
                require(discountPercent.isFinite() && discountPercent >= 0.0 && discountPercent <= 100.0) { "نسبة الخصم يجب أن تكون بين 0 و100" }
                val selected = lines.map { line ->
                    val medicine = dao.medicineById(line.medicineId) ?: error("أحد الأصناف لم يعد موجودًا")
                    val remoteId = medicine.remoteId ?: error("هذا الصنف محلي وغير مرتبط بمخزون الصيدلية السحابي")
                    Triple(remoteId, line.quantity, medicine.sellingPrice)
                }
                val remoteLines = selected.map { it.first to it.second }
                val subtotalMinor = selected.sumOf { (_, quantity, price) -> kotlin.math.round(price * 100.0 * quantity).toLong() }
                val discountMinor = kotlin.math.round(subtotalMinor * discountPercent / 100.0).toLong()
                val response = withContext(Dispatchers.IO) {
                    PharmacyDataApi.createSale(session.token, operationId, remoteLines, discountMinor = discountMinor)
                }
                pendingSaleOperations.remove(operationKey)
                refreshCloudCatalog()
                onResult(Result.success(response.optString("invoiceNumber", response.optString("saleId"))))
            } catch (error: Exception) { onResult(Result.failure(error)) }
        }
    }

    fun returnSaleItem(saleItemId: Long, quantity: Int, reason: String, done: (Result<Double>) -> Unit) {
        viewModelScope.launch {
            try {
                require(quantity > 0) { "أدخل كمية صحيحة" }
                require(reason.isNotBlank()) { "اكتب سبب المرتجع" }
                val item = dao.saleItemById(saleItemId) ?: error("الصنف غير موجود في الفاتورة")
                val alreadyReturned = dao.returnedQuantity(saleItemId)
                require(quantity <= item.quantity - alreadyReturned) { "الكمية المتبقية للإرجاع: " + (item.quantity - alreadyReturned).coerceAtLeast(0) }
                val remoteSaleId = dao.remoteSaleIdForItem(saleItemId) ?: error("الفاتورة غير مرتبطة بالخادم")
                val remoteItemId = item.remoteId ?: error("بند الفاتورة غير مرتبط بالخادم؛ حدّث الفواتير أولًا")
                val key = "$remoteSaleId:$remoteItemId:$quantity:" + reason.trim()
                val pending = dao.pendingSaleReturn(key)
                val operationId = pending?.operationId ?: java.util.UUID.randomUUID().toString().also { id ->
                    dao.insertPendingSaleReturn(PendingSaleReturn(key, id, saleItemId, quantity, reason.trim()))
                }
                val stableOperationId = dao.pendingSaleReturn(key)?.operationId ?: operationId
                val response = withContext(Dispatchers.IO) {
                    PharmacyDataApi.createSaleReturn(
                        session.token, remoteSaleId, stableOperationId,
                        listOf(Triple(remoteItemId, quantity, true)), reason.trim()
                    )
                }
                val refundMinor = response.optLong("refundMinor", -1L)
                require(refundMinor >= 0L) { "لم تصل قيمة المرتجع المعتمدة من الخادم" }
                val refund = dao.recordSaleReturn(saleItemId, quantity, reason, refundMinor / 100.0, stableOperationId)
                dao.deletePendingSaleReturn(key)
                refreshStockMovements()
                refreshCloudCatalog()
                done(Result.success(refund))
            } catch (error: Exception) { done(Result.failure(error)) }
        }
    }
    companion object {
        fun factory(dao: MedicineDao, session: SecureSessionStore.Session) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PharmacyViewModel(dao, session) as T
        }
    }
}


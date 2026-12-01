package eg.dictator.pharmacy

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import eg.dictator.pharmacy.network.ManagerApi
import eg.dictator.pharmacy.network.PharmacyDevice
import eg.dictator.pharmacy.security.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import eg.dictator.pharmacy.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Composable
internal fun MedicineStockList(medicines: List<Medicine>, canAdjust: Boolean, onAdjust: (Medicine) -> Unit) {
    val context = LocalContext.current
    LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
        items(medicines, key = { it.id }) { medicine ->
            val packageImage = medicine.imageUri?.takeIf { it.isNotBlank() } ?: MedicinePackageImages.forName(context, medicine.name)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    MedicineImageWithSeal(model = packageImage, contentDescription = medicine.name, modifier = Modifier.size(62.dp), contentScale = ContentScale.Fit, searchName = medicine.name)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(medicine.name, color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                        Text("القسم: " + medicine.category, color = Muted, style = MaterialTheme.typography.bodySmall)
                        MedicinePackageImages.sourceLabel(packageImage)?.let { source ->
                            Text(source, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        Text("السعر: %.2f ج.م • المتاح: %d".format(medicine.sellingPrice, medicine.quantity), color = Blue, style = MaterialTheme.typography.bodySmall)
                    }
                    if (canAdjust) IconButton(onClick = { onAdjust(medicine) }) { Icon(Icons.Default.Inventory2, contentDescription = "تعديل المخزون", tint = Crimson) }
                }
            }
        }
    }
}

@Composable
internal fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = Color(0xFF172B36), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun AddMedicineDialog(
    initialName: String = "",
    initialCategory: String = "",
    initialPrice: String = "",
    initialImageUri: String? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Int, String?, (Result<Unit>) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var category by remember { mutableStateOf(initialCategory) }
    var price by remember { mutableStateOf(initialPrice) }
    var quantity by remember { mutableStateOf("0") }
    var imageUri by remember { mutableStateOf(initialImageUri) }
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            imageUri = uri.toString()
        }
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("إضافة دواء") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("اسم الدواء") }, enabled = !saving)
                OutlinedTextField(category, { category = it; error = null }, label = { Text("القسم") }, enabled = !saving)
                OutlinedTextField(price, { price = it; error = null }, label = { Text("سعر البيع") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !saving)
                OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit); error = null }, label = { Text("الكمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = !saving)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MedicineImageWithSeal(model = imageUri, contentDescription = "صورة الدواء", modifier = Modifier.size(64.dp), contentScale = ContentScale.Crop, searchName = name)
                    OutlinedButton(enabled = !saving, onClick = { imagePicker.launch(arrayOf("image/*")) }) { Text(if (imageUri == null) "إضافة صورة الدواء" else "تغيير الصورة") }
                }
                MedicinePackageImages.sourceLabel(imageUri)?.let { source ->
                    Text(source, color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Text("تُضغط الصورة وتُرفع إلى الصيدلية لتظهر على أجهزة المدير والموظفين.", color = Muted, style = MaterialTheme.typography.labelSmall)
                error?.let { Text(it, color = Color(0xFFFF8888)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val p = price.toDoubleOrNull()
                val q = quantity.toIntOrNull()
                if (name.isBlank() || category.isBlank() || p == null || p < 0 || q == null || q < 0) {
                    error = "راجع اسم الدواء والقسم والسعر والكمية"
                } else {
                    saving = true
                    onSave(name, category, p, q, imageUri) { result ->
                        saving = false
                        result.onSuccess { onDismiss() }
                            .onFailure { error = it.message ?: "تعذر حفظ الدواء على الخادم" }
                    }
                }
            }) { Text(if (saving) "جارٍ الحفظ..." else "حفظ") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
internal fun AdjustStockDialog(
    medicine: Medicine, onDismiss: () -> Unit,
    onApply: (Int, String, (Result<Unit>) -> Unit) -> Unit
) {
    var amount by remember { mutableStateOf("1") }
    var movementType by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("تعديل مخزون " + medicine.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("إضافة", "خصم", "مرتجع").forEachIndexed { index, label ->
                        FilterChip(selected = movementType == index, onClick = { movementType = index }, enabled = !saving, label = { Text(label) })
                    }
                }
                Text(
                    when (movementType) {
                        1 -> "سيتم خصم الكمية من الدفعات المتاحة."
                        2 -> "سيتم تسجيل الكمية كمرتجع وإضافتها للمخزون."
                        else -> "سيتم تسجيل الكمية كإضافة يدوية للمخزون."
                    },
                    color = Muted, style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(amount, { amount = it.filter(Char::isDigit); error = null }, label = { Text("الكمية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = !saving)
                Text("المخزون الحالي: " + medicine.quantity)
                error?.let { Text(it, color = Color(0xFFFF8888)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val value = amount.toIntOrNull()
                if (value == null || value <= 0 || (movementType == 1 && value > medicine.quantity)) {
                    error = "راجع الكمية المطلوبة"
                } else {
                    saving = true
                    val delta = if (movementType == 1) -value else value
                    val reason = when (movementType) {
                        1 -> "خصم مخزون يدوي"
                        2 -> "مرتجع مخزون يدوي"
                        else -> "إضافة مخزون يدوية"
                    }
                    onApply(delta, reason) { result ->
                        saving = false
                        result.onFailure { error = it.message ?: "تعذر تعديل المخزون" }
                    }
                }
            }) { Text(if (saving) "جارٍ الحفظ..." else "تأكيد") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("إلغاء") } }
    )
}


@Composable
internal fun SaleDialog(
    medicines: List<Medicine>,
    onDismiss: () -> Unit,
    onComplete: (List<SaleLineRequest>, Double, (Result<String>) -> Unit) -> Unit
) {
    val cart = remember { mutableStateMapOf<Long, Int>() }
    var query by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("0") }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val filtered = medicines.filter {
        it.quantity > 0 && (query.isBlank() || it.name.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true))
    }
    val cartMedicines = medicines.filter { (cart[it.id] ?: 0) > 0 }
    val subtotal = cartMedicines.sumOf { it.sellingPrice * (cart[it.id] ?: 0) }
    val discountPercent = discountText.toDoubleOrNull()?.takeIf { it >= 0.0 && it <= 100.0 } ?: 0.0
    val discountAmount = subtotal * discountPercent / 100.0
    val total = subtotal - discountAmount

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("عملية بيع جديدة") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ابحث عن دواء") }, singleLine = true)
                Text("الأصناف المتاحة", fontWeight = FontWeight.Bold)
                filtered.take(80).forEach { medicine ->
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(medicine.name, color = Color(0xFF172B36), fontWeight = FontWeight.SemiBold)
                            Text("${medicine.sellingPrice} ج.م • المتاح ${medicine.quantity}", color = Muted)
                        }
                        TextButton(onClick = {
                            val current = cart[medicine.id] ?: 0
                            if (current < medicine.quantity) cart[medicine.id] = current + 1
                        }) { Text("+") }
                        Text((cart[medicine.id] ?: 0).toString(), color = Color(0xFF172B36))
                        TextButton(onClick = {
                            val current = cart[medicine.id] ?: 0
                            if (current <= 1) cart.remove(medicine.id) else cart[medicine.id] = current - 1
                        }) { Text("−") }
                    }
                }
                Divider()
                Text("السلة", fontWeight = FontWeight.Bold)
                if (cartMedicines.isEmpty()) Text("لم تضف أي صنف بعد", color = Muted)
                cartMedicines.forEach { medicine ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(medicine.name, modifier = Modifier.weight(1f))
                        Text("${cart[medicine.id]} × ${medicine.sellingPrice} ج.م")
                    }
                }
                OutlinedTextField(discountText, { discountText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6) }, label = { Text("خصم بالنسبة المئوية %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                if (discountText.toDoubleOrNull() == null || discountText.toDouble() < 0.0 || discountText.toDouble() > 100.0) Text("أدخل نسبة من 0 إلى 100", color = Color(0xFFB3261E))
                Text("قبل الخصم: %.2f ج.م".format(subtotal), color = Muted)
                Text("قيمة الخصم: %.2f ج.م".format(discountAmount), color = Blue)
                Text("الإجمالي بعد الخصم: %.2f ج.م".format(total), color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                message?.let { Text(it, color = Color(0xFFFF8888)) }
            }
        },
        confirmButton = {
            TextButton(enabled = cart.isNotEmpty() && !saving && discountText.toDoubleOrNull()?.let { it >= 0.0 && it <= 100.0 } == true, onClick = {
                saving = true
                val lines = cart.map { SaleLineRequest(it.key, it.value) }
                onComplete(lines, discountPercent) { result ->
                    saving = false
                    result.onSuccess { saleId ->
                        message = "تم تسجيل الفاتورة #$saleId"
                        cart.clear()
                        onDismiss()
                    }.onFailure { error ->
                        message = error.message ?: "تعذر إتمام عملية البيع"
                    }
                }
            }) { Text(if (saving) "جارٍ الحفظ..." else "تأكيد البيع") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("إلغاء") } }
    )
}


@Composable
internal fun SalesReportDialog(
    sales: List<SaleWithItems>,
    revenue: Double,
    salesCount: Int,
    topSelling: List<TopSellingMedicine>,
    onRangeChanged: (Long, Long) -> Unit,
    onReturn: () -> Unit,
    onDismiss: () -> Unit
) {
    var period by remember { mutableIntStateOf(0) }
    var expandedSale by remember { mutableStateOf<Long?>(null) }

    fun applyPeriod(selected: Int) {
        val now = java.util.Calendar.getInstance()
        val start = java.util.Calendar.getInstance()
        when (selected) {
            0 -> {
                start.set(java.util.Calendar.HOUR_OF_DAY, 0)
                start.set(java.util.Calendar.MINUTE, 0)
                start.set(java.util.Calendar.SECOND, 0)
                start.set(java.util.Calendar.MILLISECOND, 0)
            }
            1 -> {
                start.set(java.util.Calendar.DAY_OF_WEEK, start.firstDayOfWeek)
                start.set(java.util.Calendar.HOUR_OF_DAY, 0)
                start.set(java.util.Calendar.MINUTE, 0)
                start.set(java.util.Calendar.SECOND, 0)
                start.set(java.util.Calendar.MILLISECOND, 0)
            }
            else -> {
                start.set(java.util.Calendar.DAY_OF_MONTH, 1)
                start.set(java.util.Calendar.HOUR_OF_DAY, 0)
                start.set(java.util.Calendar.MINUTE, 0)
                start.set(java.util.Calendar.SECOND, 0)
                start.set(java.util.Calendar.MILLISECOND, 0)
            }
        }
        period = selected
        onRangeChanged(start.timeInMillis, now.timeInMillis + 1)
    }

    LaunchedEffect(Unit) { applyPeriod(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تقارير المبيعات") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("اليوم", "الأسبوع", "الشهر").forEachIndexed { index, label ->
                        OutlinedButton(
                            onClick = { applyPeriod(index) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (period == index) Crimson else Color.Transparent,
                                contentColor = Color.White
                            )
                        ) { Text(label) }
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("إجمالي المبيعات", color = Muted)
                        Text("%.2f ج.م".format(revenue), color = Color(0xFF172B36), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("عدد الفواتير: $salesCount", color = Muted)
                    }
                }
                Text("الأكثر مبيعًا", fontWeight = FontWeight.Bold)
                if (topSelling.isEmpty()) Text("لا توجد مبيعات في هذه الفترة.", color = Muted)
                topSelling.forEachIndexed { index, item ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("${index + 1}. ${item.medicineName}")
                            Text("الكمية: ${item.soldQuantity}", color = Muted)
                        }
                        Text("%.2f ج.م".format(item.revenue))
                    }
                }
                Divider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("آخر الفواتير", fontWeight = FontWeight.Bold)
                    TextButton(onClick = onReturn) { Text("تسجيل مرتجع") }
                }
                if (sales.isEmpty()) Text("لا توجد فواتير مسجلة.", color = Muted)
                sales.forEach { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            TextButton(onClick = {
                                expandedSale = if (expandedSale == entry.sale.id) null else entry.sale.id
                            }) {
                                Text("فاتورة #${entry.sale.id} • ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(entry.sale.createdAt))} • %.2f ج.م".format(entry.sale.total))
                            }
                            if (expandedSale == entry.sale.id) {
                                Text("سجل الفاتورة بواسطة: " + (entry.sale.createdByDeviceName ?: "غير محدد"), color = Blue, style = MaterialTheme.typography.bodySmall)
                                entry.items.forEach { item ->
                                    Text("${item.medicineName} — ${item.quantity} × ${item.unitPrice} = ${item.lineTotal} ج.م", color = Muted)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
internal fun SaleReturnsDialog(
    sales: List<SaleWithItems>,
    onReturn: (Long, Int, String, (Result<Double>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val quantities = remember { mutableStateMapOf<Long, String>() }
    val reasons = remember { mutableStateMapOf<Long, String>() }
    var busyItem by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مرتجعات الفواتير") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("اختر الصنف من الفاتورة وحدد الكمية. سيُعاد المخزون بعد اعتماد العملية.", color = Muted)
                if (sales.isEmpty()) Text("لا توجد فواتير محلية متاحة.", color = Muted)
                sales.forEach { sale ->
                    Text("فاتورة #" + sale.sale.id, fontWeight = FontWeight.Bold)
                    sale.items.forEach { item ->
                        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.medicineName, fontWeight = FontWeight.SemiBold)
                                Text("المباع: " + item.quantity + " • سعر الوحدة: " + "%.2f".format(item.unitPrice) + " ج.م", color = Muted)
                                OutlinedTextField(value = quantities[item.id] ?: "1", onValueChange = { quantities[item.id] = it.filter(Char::isDigit).take(5) }, label = { Text("كمية المرتجع") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = busyItem == null)
                                OutlinedTextField(value = reasons[item.id] ?: "استرجاع عميل", onValueChange = { reasons[item.id] = it }, label = { Text("سبب المرتجع") }, singleLine = true, enabled = busyItem == null)
                                Button(onClick = {
                                    val qty = quantities[item.id]?.toIntOrNull() ?: 0
                                    busyItem = item.id
                                    onReturn(item.id, qty, reasons[item.id] ?: "استرجاع عميل") { result ->
                                        busyItem = null
                                        message = result.fold({ "تم تسجيل المرتجع بقيمة " + "%.2f".format(it) + " ج.م وإعادة الكمية للمخزون. راجع تسوية المبلغ مع العميل." }, { it.message ?: "تعذر تسجيل المرتجع" })
                                    }
                                }, enabled = busyItem == null, modifier = Modifier.fillMaxWidth()) { Text(if (busyItem == item.id) "جارٍ التسجيل..." else "اعتماد المرتجع") }
                            }
                        }
                    }
                }
                if (message.isNotBlank()) Text(message, color = Blue)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}
@Composable
internal fun CustomerDebtsDialog(
    medicines: List<Medicine>, debts: List<CustomerDebtWithDetails>, paidDebts: List<CustomerDebtWithDetails>,
    onSortChanged: (Int) -> Unit,
    onCreate: (String, List<DebtLineRequest>, Double, (Result<Long>) -> Unit) -> Unit,
    onAppend: (Long, List<DebtLineRequest>, (Result<Unit>) -> Unit) -> Unit,
    onPay: (Long, Double, (Result<Unit>) -> Unit) -> Unit,
    onSettle: (Long, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var adding by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<CustomerDebtWithDetails?>(null) }
    var sort by remember { mutableIntStateOf(2) }
    var showPaid by remember { mutableStateOf(false) }
    var customerSearch by remember { mutableStateOf("") }
    var prefilledCustomerName by remember { mutableStateOf("") }
    var appendTarget by remember { mutableStateOf<CustomerDebtWithDetails?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("مديونيات العملاء") }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { appendTarget = null; prefilledCustomerName = ""; adding = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Crimson)) { Text("إضافة مديونية") }
            OutlinedTextField(customerSearch, { customerSearch = it }, modifier = Modifier.fillMaxWidth(), label = { Text("بحث باسم العميل") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("الأحدث", "الأقدم", "الاسم", "الأعلى").forEachIndexed { i, label ->
                    OutlinedButton(onClick = { sort = i; onSortChanged(i) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp)) { Text(label) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (showPaid) "المديونيات المدفوعة" else "المديونيات الحالية", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = { showPaid = !showPaid }) { Text(if (showPaid) "الحالية" else "المدفوعة") }
            }
            val allRows = if (showPaid) paidDebts else debts
            val rows = allRows.filter { normalizeMedicineQuery(it.debt.customerName).contains(normalizeMedicineQuery(customerSearch)) }
            if (rows.isEmpty()) Text("لا توجد سجلات هنا.", color = Muted)
            rows.forEach { entry ->
                val d = entry.debt
                val remaining = (d.totalAmount - d.paidAmount).coerceAtLeast(0.0)
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(d.customerName, color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                        Text("سجلها: " + (d.createdByDeviceName ?: "غير محدد"), color = Blue, style = MaterialTheme.typography.labelSmall)
                        Text("الإجمالي: %.2f • المدفوع: %.2f ج.م".format(d.totalAmount, d.paidAmount), color = Muted)
                        Text("المتبقي: %.2f ج.م".format(remaining), color = if (remaining > 0) Color(0xFFFFC36B) else Color(0xFF75C995), fontWeight = FontWeight.Bold)
                        entry.items.forEach { item -> Text("• ${item.medicineName} — ${item.quantity} × ${item.unitPrice}", color = Muted) }
                        entry.payments.forEach { payment -> Text("دفعة: %.2f ج.م • %s".format(payment.amount, java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(payment.createdAt))), color = Muted, style = MaterialTheme.typography.labelSmall) }
                        Row {
                            TextButton(onClick = { appendTarget = entry; prefilledCustomerName = d.customerName; adding = true }) { Text("إضافة أصناف لنفس المديونية") }
                            if (remaining > 0) TextButton(onClick = { selected = entry }) { Text("تسجيل دفعة") }
                            if (remaining > 0) TextButton(onClick = { onSettle(d.id) { result -> message = result.exceptionOrNull()?.message ?: "تم تسجيل التسوية بالكامل" } }) { Text("تم الدفع بالكامل") }
                        }
                    }
                }
            }
            message?.let { Text(it, color = Color(0xFF75C995)) }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } })
    if (adding) AddCustomerDebtDialog(
        medicines,
        initialName = prefilledCustomerName,
        isAppending = appendTarget != null,
        onDismiss = { adding = false },
        onCreate = { name, lines, paid ->
            onCreate(name, lines, paid) { result ->
                result.onSuccess { adding = false; message = "تم تسجيل المديونية #${it}" }
                    .onFailure { message = it.message ?: "تعذر حفظ المديونية" }
            }
        },
        onAppend = { lines ->
            val target = appendTarget
            if (target != null) onAppend(target.debt.id, lines) { result ->
                result.onSuccess { adding = false; appendTarget = null; message = "تمت إضافة الأصناف إلى نفس المديونية" }
                    .onFailure { message = it.message ?: "تعذر إضافة الأصناف إلى المديونية" }
            }
        }
    )
    selected?.let { entry ->
        DebtPaymentDialog(entry.debt.customerName, entry.debt.totalAmount - entry.debt.paidAmount,
            onDismiss = { selected = null }, onPay = { amount ->
                onPay(entry.debt.id, amount) { result ->
                    result.onSuccess { selected = null; message = "تم تسجيل الدفعة" }
                        .onFailure { message = it.message ?: "تعذر تسجيل الدفعة" }
                }
            })
    }
}

@Composable
internal fun AddCustomerDebtDialog(
    medicines: List<Medicine>, initialName: String = "", isAppending: Boolean = false, onDismiss: () -> Unit,
    onCreate: (String, List<DebtLineRequest>, Double) -> Unit,
    onAppend: (List<DebtLineRequest>) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var query by remember { mutableStateOf("") }
    var firstPayment by remember { mutableStateOf("0") }
    val cart = remember { mutableStateMapOf<Long, Int>() }
    var error by remember { mutableStateOf<String?>(null) }
    val selected = medicines.filter { (cart[it.id] ?: 0) > 0 }
    val total = selected.sumOf { it.sellingPrice * (cart[it.id] ?: 0) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (isAppending) "إضافة أصناف للمديونية الحالية" else "إضافة مديونية") }, text = {
        Column(Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اسم العميل") }, singleLine = true)
            OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ابحث عن دواء") }, singleLine = true)
            val matchingMedicines = medicines.filter { it.quantity > 0 && (query.isBlank() || normalizeMedicineQuery(it.name).contains(normalizeMedicineQuery(query)) || normalizeMedicineQuery(it.category).contains(normalizeMedicineQuery(query))) }.take(100)
            if (matchingMedicines.isEmpty()) Text("لا توجد أدوية متاحة بهذا الاسم في مخزون الصيدلية. أضف الدواء من قسم الأدوية أولًا.", color = Muted)
            matchingMedicines.forEach { m ->
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!m.imageUri.isNullOrBlank()) AsyncImage(model = m.imageUri, contentDescription = m.name, modifier = Modifier.size(48.dp), contentScale = ContentScale.Crop) else Surface(modifier = Modifier.size(48.dp), color = Color(0xFFE9EEF0), shape = RoundedCornerShape(8.dp)) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Medication, contentDescription = null, tint = Crimson) } }; Spacer(Modifier.width(8.dp)); Column(Modifier.weight(1f)) { Text(m.name, color = Color(0xFF172B36)); Text("القسم: " + m.category, color = Muted); Text("%.2f ج.م • المتاح %d".format(m.sellingPrice, m.quantity), color = Muted) }
                    TextButton(onClick = { val n = cart[m.id] ?: 0; if (n < m.quantity) cart[m.id] = n + 1 }) { Text("+") }
                    Text((cart[m.id] ?: 0).toString())
                    TextButton(onClick = { val n = cart[m.id] ?: 0; if (n <= 1) cart.remove(m.id) else cart[m.id] = n - 1 }) { Text("−") }
                }
            }
            Text("الإجمالي: %.2f ج.م".format(total), fontWeight = FontWeight.Bold)
            if (!isAppending) OutlinedTextField(firstPayment, { firstPayment = it }, modifier = Modifier.fillMaxWidth(), label = { Text("دفعة أولى (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (isAppending) Text("ستُضاف الأصناف إلى نفس فاتورة العميل، وسيُحسب ثمنها على المتبقي دون إنشاء مديونية جديدة.", color = Blue, style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = Color(0xFFFF8888)) }
        }
    }, confirmButton = {
        TextButton(enabled = name.isNotBlank() && cart.isNotEmpty(), onClick = {
            val lines = cart.map { DebtLineRequest(it.key, it.value) }
            if (isAppending) onAppend(lines) else {
                val paid = firstPayment.toDoubleOrNull()
                if (paid == null || paid < 0 || paid > total) error = "راجع قيمة الدفعة الأولى"
                else onCreate(name, lines, paid)
            }
        }) { Text(if (isAppending) "إضافة الأصناف للفاتورة" else "حفظ المديونية") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

@Composable
internal fun DebtPaymentDialog(customer: String, remaining: Double, onDismiss: () -> Unit, onPay: (Double) -> Unit) {
    var amount by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("دفعة من ${customer}") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("المتبقي: %.2f ج.م".format(remaining))
            OutlinedTextField(amount, { amount = it }, label = { Text("المبلغ المدفوع") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
    }, confirmButton = {
        TextButton(onClick = { val v = amount.toDoubleOrNull(); if (v != null && v > 0 && v <= remaining) onPay(v) }) { Text("تسجيل الدفعة") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}


@Composable
internal fun ManagerDashboardDialog(
    session: SecureSessionStore.Session,
    revenue: Double,
    salesCount: Int,
    lowStockCount: Int,
    outOfStockCount: Int,
    activeDebts: List<CustomerDebtWithDetails>,
    onRangeChanged: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var period by remember { mutableIntStateOf(0) }
    fun applyPeriod(selected: Int) {
        val now = java.util.Calendar.getInstance()
        val start = java.util.Calendar.getInstance()
        when (selected) {
            0 -> {
                start.set(java.util.Calendar.HOUR_OF_DAY, 0)
                start.set(java.util.Calendar.MINUTE, 0)
                start.set(java.util.Calendar.SECOND, 0)
                start.set(java.util.Calendar.MILLISECOND, 0)
            }
            1 -> {
                start.set(java.util.Calendar.DAY_OF_WEEK, start.firstDayOfWeek)
                start.set(java.util.Calendar.HOUR_OF_DAY, 0)
                start.set(java.util.Calendar.MINUTE, 0)
                start.set(java.util.Calendar.SECOND, 0)
                start.set(java.util.Calendar.MILLISECOND, 0)
            }
            else -> {
                start.set(java.util.Calendar.DAY_OF_MONTH, 1)
                start.set(java.util.Calendar.HOUR_OF_DAY, 0)
                start.set(java.util.Calendar.MINUTE, 0)
                start.set(java.util.Calendar.SECOND, 0)
                start.set(java.util.Calendar.MILLISECOND, 0)
            }
        }
        period = selected
        onRangeChanged(start.timeInMillis, now.timeInMillis + 1)
    }
    LaunchedEffect(Unit) { applyPeriod(0) }
    val debtBalance = activeDebts.sumOf { (it.debt.totalAmount - it.debt.paidAmount).coerceAtLeast(0.0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("لوحة المدير") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("نظرة عامة على أداء الصيدلية", color = Muted)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("اليوم", "الأسبوع", "الشهر").forEachIndexed { index, label ->
                        OutlinedButton(
                            onClick = { applyPeriod(index) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (period == index) Crimson else Color.Transparent,
                                contentColor = Color.White
                            )
                        ) { Text(label) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryTile("المبيعات", "%.2f".format(revenue) + " ج.م", Modifier.weight(1f))
                    SummaryTile("الفواتير", salesCount.toString(), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryTile("النواقص", lowStockCount.toString(), Modifier.weight(1f))
                    SummaryTile("النافد", outOfStockCount.toString(), Modifier.weight(1f))
                }
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("مديونيات العملاء المفتوحة", color = Muted)
                        Text("${activeDebts.size} مديونية", color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                        Text("إجمالي المتبقي: %.2f ج.م".format(debtBalance), color = Color(0xFFFFC36B))
                    }
                }
                Divider()
                ManagerDevicesSection(session)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}


@Composable
internal fun ManagerDevicesSection(session: SecureSessionStore.Session) {
    var devices by remember { mutableStateOf<List<PharmacyDevice>>(emptyList()) }
    var inviteCode by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun refreshDevices() {
        if (session.role != "manager") return
        loading = true
        scope.launch {
            try {
                devices = withContext(Dispatchers.IO) { ManagerApi.listDevices(session.token) }
                message = null
            } catch (error: Exception) {
                message = error.message ?: "تعذر تحميل الأجهزة"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(session.deviceId) { refreshDevices() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("إدارة الأجهزة", fontWeight = FontWeight.Bold)
        if (session.role != "manager") {
            Text("إدارة الأجهزة والدعوات متاحة لمدير الصيدلية فقط.", color = Muted)
        } else {
            Button(
                onClick = {
                    loading = true
                    scope.launch {
                        try {
                            val invite = withContext(Dispatchers.IO) { ManagerApi.createInvite(session.token) }
                            inviteCode = invite.code
                            message = "صلاحية الرمز 10 دقائق ويستخدم مرة واحدة"
                            refreshDevices()
                        } catch (error: Exception) {
                            message = error.message ?: "تعذر إنشاء الدعوة"
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Crimson)
            ) { Text(if (loading) "جارٍ التنفيذ..." else "إنشاء دعوة لموظف") }

            inviteCode?.let { code ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("رمز الدعوة", color = Muted)
                        Text(code, color = Color(0xFF172B36), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(code)) }) {
                            Text("نسخ الرمز")
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("أجهزة الصيدلية", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = { refreshDevices() }, enabled = !loading) { Text("تحديث") }
            }
            if (devices.isEmpty() && !loading) Text("لا توجد أجهزة إضافية مسجلة حتى الآن.", color = Muted)
            devices.forEach { device ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(device.name, color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                        Text(
                            when (device.status) {
                                "pending" -> "بانتظار موافقة المدير"
                                "active" -> if (device.role == "manager") "مدير نشط" else "موظف نشط"
                                "revoked" -> "تم إيقاف الجهاز"
                                else -> device.status
                            },
                            color = if (device.status == "pending") Color(0xFFFFC36B) else Muted
                        )
                        if (device.status == "pending") {
                            Button(
                                onClick = {
                                    loading = true
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                ManagerApi.approveDevice(session.token, device.id)
                                            }
                                            message = "تمت الموافقة. سيدخل الموظف تلقائيًا على جهازه دون رمز إضافي."
                                            refreshDevices()
                                        } catch (error: Exception) {
                                            message = error.message ?: "تعذرت الموافقة"
                                        } finally { loading = false }
                                    }
                                },
                                enabled = !loading
                            ) { Text("الموافقة على الجهاز") }
                        } else if (device.status == "active" && device.role == "staff") {
                            TextButton(
                                onClick = {
                                    loading = true
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO) { ManagerApi.revokeDevice(session.token, device.id) }
                                            message = "تم إيقاف الجهاز"
                                            refreshDevices()
                                        } catch (error: Exception) {
                                            message = error.message ?: "تعذر إيقاف الجهاز"
                                        } finally { loading = false }
                                    }
                                },
                                enabled = !loading
                            ) { Text("إيقاف الجهاز", color = Color(0xFFFF8888)) }
                        }
                    }
                }
            }
            message?.let { Text(it, color = Color(0xFFFFC36B)) }
        }
    }
}


@Composable
internal fun CommunityMedicineImageDialog(
    medicineName: String,
    onDismiss: () -> Unit,
    onUpload: (String, (Result<Boolean>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var imageUri by remember(medicineName) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var resultIsError by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            imageUri = uri.toString()
            resultMessage = null
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("إضافة صورة مشتركة") },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(medicineName, color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                if (imageUri != null) {
                    MedicineImageWithSeal(
                        model = imageUri,
                        contentDescription = "الصورة المختارة للدواء",
                        modifier = Modifier.fillMaxWidth().height(170.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(130.dp),
                        color = Color(0xFFF0F2F4),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("اختر صورة واضحة لعبوة الدواء", color = Muted)
                        }
                    }
                }
                OutlinedButton(
                    enabled = !saving,
                    onClick = { picker.launch(arrayOf("image/*")) }
                ) { Text(if (imageUri == null) "اختيار صورة" else "تغيير الصورة") }
                Text(
                    "ستُضاف العلامة المائية تلقائيًا: Dictator بالأعلى، رمز الصيدلية في المنتصف، وpharmacy بالأسفل. بعد قبول أول صورة ستظهر لجميع مستخدمي التطبيق.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
                resultMessage?.let {
                    Text(
                        it,
                        color = if (resultIsError) Color(0xFFB3261E) else Blue,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && (imageUri != null || resultMessage != null),
                onClick = {
                    if (resultMessage != null) {
                        onDismiss()
                    } else {
                        val selectedUri = imageUri ?: return@TextButton
                        saving = true
                        onUpload(selectedUri) { result ->
                            saving = false
                            result.onSuccess { uploaded ->
                                resultIsError = false
                                resultMessage = if (uploaded) {
                                    "تم نشر الصورة بنجاح، وستظهر لدى مستخدمي التطبيق."
                                } else {
                                    "توجد صورة مشتركة لهذا الدواء بالفعل؛ لم يتم استبدالها."
                                }
                            }.onFailure {
                                resultIsError = true
                                resultMessage = it.message ?: "تعذر نشر الصورة."
                            }
                        }
                    }
                }
            ) {
                Text(
                    when {
                        saving -> "جارٍ النشر..."
                        resultMessage != null -> "تم"
                        else -> "نشر الصورة للجميع"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

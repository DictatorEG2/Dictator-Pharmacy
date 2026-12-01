package eg.dictator.pharmacy

import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import eg.dictator.pharmacy.network.PharmacyApi
import eg.dictator.pharmacy.security.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel
import eg.dictator.pharmacy.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private fun hasValidatedInternet(context: Context): Boolean {
    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = connectivity.activeNetwork ?: return false
    val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

internal fun normalizeMedicineQuery(value: String): String = value.lowercase()
    .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
    .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
    .replace('ى', 'ي').trim()

internal fun startOfDay(): Long {
    val calendar = java.util.Calendar.getInstance()
    calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
    calendar.set(java.util.Calendar.MINUTE, 0)
    calendar.set(java.util.Calendar.SECOND, 0)
    calendar.set(java.util.Calendar.MILLISECOND, 0)
    return calendar.timeInMillis
}

internal val Ink = Color(0xFFF4F2ED)
internal val Panel = Color(0xFFFFFFFF)
internal val Crimson = Color(0xFF183B4E)
internal val Blue = Color(0xFF2F6D68)
internal val Muted = Color(0xFF687780)
internal val Champagne = Color(0xFFC5A46D)

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        AppUpdater.installPendingIfPermitted(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var session by remember { mutableStateOf(SecureSessionStore.read(this)) }
            MaterialTheme(colorScheme = lightColorScheme(primary = Crimson, secondary = Blue, background = Ink, surface = Panel)) {
                if (session == null) {
                    PharmacyOnboardingScreen(onRegistered = { created -> session = created })
                } else {
                    val current = session!!
                    val dao = remember(current.pharmacyId) {
                        PharmacyDatabase.get(this, current.pharmacyId).medicineDao()
                    }
                    val vm: PharmacyViewModel = viewModel(
                        key = "pharmacy_${current.pharmacyId}",
                        factory = PharmacyViewModel.factory(dao, current)
                    )
                    LaunchedEffect(current.pharmacyId) { MedicineReferenceImporter.ensureImported(this@MainActivity, dao) }
                    PharmacyScreen(vm, current)
                }
            }
        }
    }
}


@Composable
private fun PharmacyOnboardingScreen(onRegistered: (SecureSessionStore.Session) -> Unit) {
    var pharmacyName by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf("جهاز المدير") }
    var signInMode by remember { mutableStateOf(false) }
    var joinMode by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var deviceToken by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Box(Modifier.fillMaxSize().background(Ink).padding(22.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("DICTATOR", color = Color(0xFF172B36), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
            Text("PHARMACY", color = Color(0xFFB9C5D8), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Divider(color = Crimson)
            Text("اختر طريقة الدخول", color = Color(0xFF172B36), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("مسار المدير لإنشاء الصيدلية، ومسار الموظف للانضمام بدعوة أو الدخول بجهاز تمت الموافقة عليه.", color = Muted)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { signInMode = false; joinMode = false; deviceName = "جهاز المدير"; error = null }, modifier = Modifier.fillMaxWidth()) { Text("مدير الصيدلية • إنشاء صيدلية") }
                OutlinedButton(onClick = { signInMode = false; joinMode = true; deviceName = "جهاز موظف"; error = null }, modifier = Modifier.fillMaxWidth()) { Text("موظف • الانضمام بكود دعوة") }
                OutlinedButton(onClick = { signInMode = true; joinMode = false; error = null }, modifier = Modifier.fillMaxWidth()) { Text("مدير أو موظف • دخول جهاز معتمد") }
            }
            if (signInMode) {
                Text("دخول جهاز تمت الموافقة عليه من مدير الصيدلية", color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = deviceToken, onValueChange = { deviceToken = it.trim(); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("رمز دخول الجهاز") },
                    singleLine = true, enabled = !loading
                )
                error?.let { Text(it, color = Color(0xFFFF7777)) }
                Button(
                    onClick = {
                        if (deviceToken.length < 32) {
                            error = "أدخل رمز الدخول الذي أرسله مدير الصيدلية"
                        } else {
                            loading = true
                            error = null
                            scope.launch {
                                try {
                                    val signedIn = withContext(Dispatchers.IO) {
                                        PharmacyApi.signInWithDeviceToken(deviceToken)
                                    }
                                    val saved = SecureSessionStore.Session(
                                        token = signedIn.token, pharmacyId = signedIn.pharmacyId,
                                        pharmacyName = signedIn.pharmacyName, deviceId = signedIn.deviceId,
                                        role = signedIn.role
                                    )
                                    SecureSessionStore.save(context, saved)
                                    onRegistered(saved)
                                } catch (e: Exception) {
                                    error = e.message ?: "تعذر تسجيل الدخول"
                                } finally { loading = false }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(), enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Crimson)
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFF172B36), strokeWidth = 2.dp)
                    else Text("تسجيل الدخول")
                }
            } else if (joinMode) {
                Text("انضمام الموظف إلى صيدلية موجودة", color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = inviteCode, onValueChange = { inviteCode = it.filter { ch -> ch.isLetterOrDigit() }.take(16).uppercase(); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("رمز دعوة المدير") },
                    singleLine = true, enabled = !loading
                )
                OutlinedTextField(
                    value = deviceName, onValueChange = { deviceName = it.take(80); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("اسم هذا الجهاز") },
                    singleLine = true, enabled = !loading
                )
                error?.let { Text(it, color = Color(0xFFFF7777)) }
                Button(
                    onClick = {
                        loading = true
                        error = null
                        scope.launch {
                            try {
                                val enrollment = withContext(Dispatchers.IO) {
                                    PharmacyApi.requestEnrollment(inviteCode, deviceName)
                                }
                                val pendingToken = enrollment.optString("token")
                                if (!pendingToken.matches(Regex("^[a-f0-9]{64}$"))) {
                                    throw IllegalStateException("لم يصل رمز تأمين الجهاز من الخادم")
                                }
                                inviteCode = ""
                                error = "تم إرسال الطلب. انتظر موافقة المدير، وسيتم فتح التطبيق تلقائيًا."
                                while (true) {
                                    kotlinx.coroutines.delay(2500)
                                    val status = try {
                                        withContext(Dispatchers.IO) {
                                            PharmacyApi.enrollmentStatus(pendingToken)
                                        }
                                    } catch (_: Exception) {
                                        // Temporary network loss must not force the employee to repeat the invite.
                                        kotlinx.coroutines.delay(3000)
                                        continue
                                    }
                                    when (status) {
                                        "active" -> {
                                            val signedIn = withContext(Dispatchers.IO) {
                                                PharmacyApi.signInWithDeviceToken(pendingToken)
                                            }
                                            val saved = SecureSessionStore.Session(
                                                token = signedIn.token,
                                                pharmacyId = signedIn.pharmacyId,
                                                pharmacyName = signedIn.pharmacyName,
                                                deviceId = signedIn.deviceId,
                                                role = signedIn.role
                                            )
                                            SecureSessionStore.save(context, saved)
                                            onRegistered(saved)
                                            break
                                        }
                                        "pending" -> Unit
                                        "revoked" -> throw IllegalStateException("تم رفض أو إيقاف طلب هذا الجهاز من المدير")
                                        else -> throw IllegalStateException("حالة طلب الانضمام غير معروفة")
                                    }
                                }
                            } catch (e: Exception) {
                                error = e.message ?: "تعذر إرسال طلب الانضمام"
                            } finally { loading = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(), enabled = !loading && inviteCode.length == 16 && deviceName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFF172B36), strokeWidth = 2.dp)
                    else Text("إرسال طلب الانضمام")
                }
                Text("أدخل كود الدعوة مرة واحدة فقط. بعد موافقة المدير، سيدخل الجهاز تلقائيًا دون رمز إضافي.", color = Muted, style = MaterialTheme.typography.bodySmall)
            } else {
                OutlinedTextField(
                    value = pharmacyName, onValueChange = { pharmacyName = it.take(100); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("اسم الصيدلية") },
                    singleLine = true, enabled = !loading
                )
                OutlinedTextField(
                    value = deviceName, onValueChange = { deviceName = it.take(80); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("اسم هذا الجهاز") },
                    singleLine = true, enabled = !loading
                )
                error?.let { Text(it, color = Color(0xFFFF7777)) }
                Button(
                    onClick = {
                        if (pharmacyName.isBlank() || deviceName.isBlank()) {
                            error = "اكتب اسم الصيدلية واسم الجهاز أولًا"
                        } else {
                            loading = true
                            error = null
                            scope.launch {
                                try {
                                    val created = withContext(Dispatchers.IO) {
                                        PharmacyApi.registerPharmacy(pharmacyName, deviceName)
                                    }
                                    val saved = SecureSessionStore.Session(
                                        token = created.token, pharmacyId = created.pharmacyId,
                                        pharmacyName = created.pharmacyName, deviceId = created.deviceId,
                                        role = created.role
                                    )
                                    SecureSessionStore.save(context, saved)
                                    onRegistered(saved)
                                } catch (e: Exception) {
                                    error = e.message ?: "تعذر الاتصال بالخادم"
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(), enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Crimson)
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color(0xFF172B36), strokeWidth = 2.dp)                    else Text("إنشاء الصيدلية كمدير")
                }
                Text("بإنشاء الصيدلية يصبح هذا الجهاز مديرًا. لا تشارك رمز الجهاز مع أي شخص.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}


@Composable
private fun DetailLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(value, color = Color(0xFF172B36), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PharmacyScreen(vm: PharmacyViewModel, session: SecureSessionStore.Session) {
    var search by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var showSale by remember { mutableStateOf(false) }
    var showReports by remember { mutableStateOf(false) }
    var showReturns by remember { mutableStateOf(false) }
    var showDebts by remember { mutableStateOf(false) }
    var showManager by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Medicine?>(null) }
    var selectedReference by remember { mutableStateOf<MedicineReference?>(null) }
    var selectedDetailReference by remember { mutableStateOf<MedicineReference?>(null) }
    var showCommunityPhotoDialog by remember { mutableStateOf(false) }
    var communityPhotoRefresh by remember { mutableIntStateOf(0) }
    var selectedCatalogueCategory by remember { mutableStateOf<String?>(null) }
    var expandedWebsiteCategory by remember { mutableStateOf<String?>(null) }
    var selectedWebsiteSubcategory by remember { mutableStateOf<String?>(null) }
    var catalogueLayout by remember { mutableIntStateOf(0) } // 0 = product grid, 1 = compact list
    val medicines by vm.medicines.collectAsState()
    val allMedicines by vm.allMedicines.collectAsState()
    val stockByNormalizedName = remember(allMedicines) { allMedicines.associateBy { normalizeMedicineQuery(it.name) } }
    val referenceMedicines by vm.referenceMedicines.collectAsState()
    val referenceMedicineCount by vm.referenceMedicineCount.collectAsState()
    val referencePageIndex by vm.referencePageIndex.collectAsState()
    val selectedSectionCount by vm.selectedSectionCount.collectAsState()
    val lowStock by vm.lowStock.collectAsState()
    val outOfStock by vm.outOfStock.collectAsState()
    val stockMovements by vm.stockMovements.collectAsState()
    val hasMoreStockMovements by vm.hasMoreStockMovements.collectAsState()
    val recentSales by vm.recentSales.collectAsState()
    val activeDebts by vm.activeDebts.collectAsState()
    val paidDebts by vm.paidDebts.collectAsState()
    val reportRevenue by vm.reportRevenue.collectAsState()
    val reportCount by vm.reportCount.collectAsState()
    val reportTopSelling by vm.reportTopSelling.collectAsState()
    var stockFilterTab by remember { mutableIntStateOf(0) }
    var activeNav by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val updateScope = rememberCoroutineScope()
    var availableRelease by remember { mutableStateOf<AppRelease?>(null) }
    var downloadedUpdate by remember { mutableStateOf<java.io.File?>(null) }
    var updateBusy by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf("الإصدار الحالي: " + BuildConfig.VERSION_NAME) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var hasInternet by remember(context) { mutableStateOf(hasValidatedInternet(context)) }

    DisposableEffect(context) {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val capabilities = connectivity.getNetworkCapabilities(network)
                hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onLost(network: Network) {
                hasInternet = hasValidatedInternet(context)
            }
        }
        connectivity.registerDefaultNetworkCallback(callback)
        onDispose { connectivity.unregisterNetworkCallback(callback) }
    }

    LaunchedEffect(session.pharmacyId, hasInternet) {
        if (!hasInternet) {
            updateMessage = "سيتم فحص التحديث تلقائيًا عند عودة الاتصال بالإنترنت."
            return@LaunchedEffect
        }
        updateBusy = true
        try {
            val found = withContext(Dispatchers.IO) { AppUpdater.checkForUpdate() }
            availableRelease = found
            if (found != null) {
                updateMessage = "يتوفر تحديث جديد: " + found.tag
                showUpdateDialog = true
            } else {
                updateMessage = "أنت تستخدم أحدث إصدار متاح (" + BuildConfig.VERSION_NAME + ")."
            }
        } catch (error: Exception) {
            updateMessage = error.message ?: "تعذر فحص التحديث تلقائيًا. يمكنك إعادة المحاولة من قسم المزيد."
        } finally {
            updateBusy = false
        }
    }

    if (showUpdateDialog && availableRelease != null) {
        val release = availableRelease!!
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text("تحديث جديد متاح") },
            text = {
                Text("يتوفر الإصدار ${release.tag}. سيتم تنزيله ثم فتح مثبت Android لتأكيد التحديث، مع الاحتفاظ ببيانات الصيدلية.")
            },
            confirmButton = {
                TextButton(enabled = !updateBusy, onClick = {
                    showUpdateDialog = false
                    updateBusy = true
                    updateMessage = "جارٍ تنزيل الإصدار " + release.tag + "..."
                    updateScope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) { AppUpdater.downloadRelease(context, release) }
                            downloadedUpdate = file
                            val opened = AppUpdater.installOrRequestPermission(context, file)
                            updateMessage = if (opened) "تم فتح مثبت Android. أكّد التثبيت لإكمال التحديث." else "اسمح بالتثبيت من هذا المصدر، ثم ارجع إلى قسم المزيد واضغط تثبيت التحديث."
                        } catch (error: Exception) {
                            updateMessage = error.message ?: "تعذر تنزيل التحديث."
                        } finally {
                            updateBusy = false
                        }
                    }
                }) { Text("تنزيل التحديث") }
            },
            dismissButton = {
                TextButton(onClick = { showUpdateDialog = false }) { Text("لاحقًا") }
            }
        )
    }
    val visibleMedicines = when (stockFilterTab) {
        1 -> lowStock
        2 -> outOfStock
        else -> medicines
    }.filter { search.isBlank() || normalizeMedicineQuery(it.name).contains(normalizeMedicineQuery(search)) || normalizeMedicineQuery(it.category).contains(normalizeMedicineQuery(search)) }

    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Panel, contentColor = Crimson) {
                NavigationBarItem(selected = activeNav == 0, onClick = { activeNav = 0; stockFilterTab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                NavigationBarItem(selected = activeNav == 1, onClick = { activeNav = 1; stockFilterTab = 0 }, icon = { Icon(Icons.Default.Medication, null) }, label = { Text("الأدوية") })
                NavigationBarItem(selected = activeNav == 2, onClick = { activeNav = 2; showSale = true }, icon = { Icon(Icons.Default.PointOfSale, null) }, label = { Text("المبيعات") })
                NavigationBarItem(selected = activeNav == 3, onClick = { activeNav = 3; stockFilterTab = 1 }, icon = { Icon(Icons.Default.Inventory2, null) }, label = { Text("المخزون") })
                NavigationBarItem(selected = activeNav == 4, onClick = { activeNav = 4; showDebts = true }, icon = { Icon(Icons.Default.MoreHoriz, null) }, label = { Text("المزيد") })
            }
        },
        topBar = {
            Column(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("DICTATOR PHARMACY", color = Crimson, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                Text("إدارة دقيقة… وصيدلية أكثر كفاءة", color = Blue, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("تطوير Dictator_EG@", color = Muted, style = MaterialTheme.typography.labelSmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("إدارة الصيدلية  •  ${session.pharmacyName}", color = Muted, style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = { vm.refreshNow() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Refresh, contentDescription = "تحديث البيانات", tint = Blue, modifier = Modifier.size(19.dp)) }
                    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Dictator_channel2"))) }) {
                        Icon(Icons.Default.Send, contentDescription = null, tint = Blue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("قناة تيليجرام")
                    }
                }
                Text("دليل الأدوية محفوظ محليًا ويعمل دون إنترنت. البيع وتعديل المخزون والمديونيات تتطلب الاتصال بالخادم حاليًا.", color = Blue, style = MaterialTheme.typography.bodySmall)
            }
        },
        floatingActionButton = {
            if (session.role == "manager") {
                FloatingActionButton(onClick = { showAdd = true }, containerColor = Crimson, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة دواء")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            when (activeNav) {
                0 -> {
                    Text("أهلاً بك في " + session.pharmacyName, color = Color(0xFF172B36), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("ملخص سريع لإدارة الصيدلية", color = Muted)
                    Button(onClick = { showSale = true; activeNav = 2 }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Crimson)) { Text("بدء عملية بيع") }
                    OutlinedButton(onClick = { showDebts = true; activeNav = 4 }, modifier = Modifier.fillMaxWidth()) { Text("فتح مديونيات العملاء") }
                    if (session.role == "manager") { OutlinedButton(onClick = { showReports = true }, modifier = Modifier.fillMaxWidth()) { Text("سجل الفواتير وتقارير المبيعات") }; Button(onClick = { showManager = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("لوحة المدير") } }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SummaryTile("أدوية المخزون", allMedicines.size.toString(), Modifier.weight(1f)); SummaryTile("مخزون منخفض", lowStock.size.toString(), Modifier.weight(1f)); SummaryTile("نفد", outOfStock.size.toString(), Modifier.weight(1f)) }
                    Text("قائمة الأدوية موجودة في قسم الأدوية أسفل الشاشة.", color = Muted)
                }
                1 -> {
                    Text("دليل الأدوية المصري", color = Color(0xFF172B36), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(if (referenceMedicineCount > 0) "$referenceMedicineCount دواء مسجل في الدليل • اعرض وأضف لمخزونك" else "جارٍ تجهيز قاعدة بيانات الأدوية...", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = search, onValueChange = { search = it; selectedCatalogueCategory = null; expandedWebsiteCategory = null; selectedWebsiteSubcategory = null; vm.setCategoryFilter(null); vm.setSearchText(it) }, modifier = Modifier.fillMaxWidth(), label = { Text("ابحث باسم الدواء") }, singleLine = true)
                    Text("تصفح حسب القسم", color = Color(0xFF172B36), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("تصنيف الصيدلية: ${websiteMedicineCategories.size} قسمًا رئيسيًا و${websiteMedicineCategories.sumOf { it.subcategories.size }} قسمًا فرعيًا", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedCatalogueCategory == null,
                            onClick = {
                                selectedCatalogueCategory = null
                                expandedWebsiteCategory = null
                                selectedWebsiteSubcategory = null
                                vm.setCategoryFilter(null)
                            },
                            label = { Text("كل الأدوية") }
                        )
                        websiteMedicineCategories.forEach { category ->
                            FilterChip(
                                selected = selectedCatalogueCategory == category.key,
                                onClick = {
                                    val wasExpanded = expandedWebsiteCategory == category.key
                                    selectedCatalogueCategory = category.key
                                    expandedWebsiteCategory = if (wasExpanded) null else category.key
                                    selectedWebsiteSubcategory = null
                                    search = ""
                                    vm.setSearchText("")
                                    vm.setCategoryFilter(category.key)
                                },
                                label = { Text(category.label) }
                            )
                        }
                    }
                    websiteMedicineCategories.firstOrNull { it.key == expandedWebsiteCategory }?.let { category ->
                        Text("الأقسام الفرعية • " + category.label, color = Blue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            category.subcategories.forEachIndexed { subIndex, subcategory ->
                                val subKey = websiteSubcategoryKey(category.key, subIndex)
                                FilterChip(
                                    selected = selectedWebsiteSubcategory == subKey,
                                    onClick = {
                                        selectedWebsiteSubcategory = subKey
                                        search = ""
                                        vm.setSearchText("")
                                        vm.setSubcategoryFilter(subKey)
                                    },
                                    label = { Text(subcategory) }
                                )
                            }
                        }
                        Text(
                            "كل دواء يُصنَّف حسب تصنيفه العلاجي المسجل في دليل الأدوية، وقد يظهر الدواء في أكثر من قسم إذا كان تصنيفه يشمل أكثر من استخدام.",
                            color = Muted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (selectedCatalogueCategory != null) {
                        Text(websiteMedicineCategories.firstOrNull { it.key == selectedCatalogueCategory }?.label ?: "القسم المحدد", color = Blue, fontWeight = FontWeight.Bold)
                        selectedSectionCount?.let { count -> Text("عدد الأدوية في هذا القسم: $count", color = Muted, style = MaterialTheme.typography.labelMedium) }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("طريقة العرض", color = Muted, style = MaterialTheme.typography.labelMedium)
                        FilterChip(
                            selected = catalogueLayout == 0,
                            onClick = { catalogueLayout = 0 },
                            label = { Text("شبكة المنتجات") }
                        )
                        FilterChip(
                            selected = catalogueLayout == 1,
                            onClick = { catalogueLayout = 1 },
                            label = { Text("قائمة") }
                        )
                    }
                    
                    if (referenceMedicineCount == 0) {
                        Text("يتم تحميل دليل الأدوية أول مرة. تأكد من اتصال الإنترنت إذا لم تظهر القائمة.", color = Muted)
                    } else if (referenceMedicines.isEmpty()) {
                        val emptyMessage = when {
                            selectedWebsiteSubcategory != null -> "لا توجد أدوية مصنفة في هذا القسم الفرعي في بيانات الدليل الحالية."
                            selectedCatalogueCategory != null -> "لا توجد أدوية في هذا القسم."
                            search.isBlank() -> "جارٍ تحميل الأدوية..."
                            else -> "لا توجد أدوية بهذا الاسم. جرّب كتابة الاسم التجاري بالعربية أو الإنجليزية."
                        }
                        Text(emptyMessage, color = Muted)
                    }
                    val productCards = referenceMedicines.map { reference ->
                        val names = listOf(
                            normalizeMedicineQuery(reference.commercialNameAr),
                            normalizeMedicineQuery(reference.commercialNameEn),
                            normalizeMedicineQuery(reference.commercialNameAr + " " + reference.commercialNameEn),
                            normalizeMedicineQuery(reference.commercialNameAr + " / " + reference.commercialNameEn)
                        ).filter { it.isNotBlank() }.distinct()
                        val existingMedicine = names.firstNotNullOfOrNull { stockByNormalizedName[it] }
                        val savedImage = existingMedicine?.imageUri?.takeIf { it.isNotBlank() }
                        val isUserLocalImage = savedImage?.startsWith("content://") == true ||
                            savedImage?.startsWith("file://") == true
                        val packageImage = if (isUserLocalImage) savedImage
                            else MedicinePackageImages.forReference(context, reference) ?: savedImage
                        Triple(reference, existingMedicine, packageImage)
                    }
                    if (catalogueLayout == 0) {
                        productCards.chunked(2).forEach { rowCards ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                rowCards.forEach { (reference, existingMedicine, packageImage) ->
                                    ReferenceMedicineProductCard(
                                        reference = reference,
                                        existingMedicine = existingMedicine,
                                        packageImage = packageImage,
                                        grid = true,
                                        modifier = Modifier.weight(1f),
                                        canAdd = true,
                                        photoRefreshKey = communityPhotoRefresh,
                                        onOpen = { selectedDetailReference = reference },
                                        onAdd = { selectedReference = reference; showAdd = true }
                                    )
                                }
                                if (rowCards.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        productCards.forEach { (reference, existingMedicine, packageImage) ->
                            ReferenceMedicineProductCard(
                                reference = reference,
                                existingMedicine = existingMedicine,
                                packageImage = packageImage,
                                grid = false,
                                modifier = Modifier.fillMaxWidth(),
                                canAdd = true,
                                photoRefreshKey = communityPhotoRefresh,
                                onOpen = { selectedDetailReference = reference },
                                onAdd = { selectedReference = reference; showAdd = true }
                            )
                        }
                    }
                    if (referenceMedicines.size == 20 * (referencePageIndex + 1)) {
                        OutlinedButton(onClick = { vm.loadMoreReferenceMedicines() }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (search.isBlank()) "عرض 20 دواء آخر" else "عرض 20 نتيجة أخرى")
                        }
                    }
                    Text("تظهر صور العبوات المتاحة، وقد لا تتوفر صورة موثقة لكل صنف.", color = Muted, style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/mahmoudfalous/eg-drugs"))) }) {
                        Text("مصدر دليل الأدوية: Egyptian Drug Database • CC BY 4.0")
                    }
                }
                2 -> { Text("المبيعات", color = Crimson, fontWeight = FontWeight.Bold); Button(onClick = { showSale = true }, modifier = Modifier.fillMaxWidth()) { Text("عملية بيع جديدة") }; if (session.role == "manager") OutlinedButton(onClick = { showReports = true }, modifier = Modifier.fillMaxWidth()) { Text("الفواتير والتقارير") } }
                3 -> {
                    // Inventory view includes low-stock filters and the local movement ledger.
                    Text("المخزون", color = Color(0xFF172B36), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("الكل", "نواقص", "نفد").forEachIndexed { index, label ->
                            FilterChip(selected = stockFilterTab == index, onClick = { stockFilterTab = index }, label = { Text(label) })
                        }
                    }
                    val stockRows = when (stockFilterTab) { 1 -> lowStock; 2 -> outOfStock; else -> allMedicines }
                    if (stockRows.isEmpty()) Text("لا توجد أصناف في هذا القسم.", color = Muted)
                    else MedicineStockList(stockRows, session.role == "manager") { selected = it }
                    Divider(color = Muted.copy(alpha = 0.25f))
                    Text("سجل حركات المخزون", color = Color(0xFF172B36), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("سجل محلي يعرض 20 حركة في كل مرة.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (stockMovements.isEmpty()) {
                        Text("لا توجد حركات مسجلة حتى الآن.", color = Muted)
                    } else {
                        stockMovements.forEach { entry ->
                            val movement = entry.movement
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp)) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(entry.medicineName, color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                                        Text(movement.reason, color = Muted, style = MaterialTheme.typography.bodySmall)
                                        Text(java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm", java.util.Locale.getDefault()).format(java.util.Date(movement.createdAt)), color = Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(if (movement.delta > 0) "+${movement.delta}" else movement.delta.toString(), color = if (movement.delta > 0) Blue else Crimson, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (hasMoreStockMovements) {
                        OutlinedButton(
                            onClick = { vm.loadMoreStockMovements() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("عرض 20 حركة أخرى") }
                    }
                }
                else -> {
                    Text("المزيد", color = Crimson, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { showDebts = true }, modifier = Modifier.fillMaxWidth()) { Text("مديونيات العملاء") }
                    if (session.role == "manager") {
                        OutlinedButton(onClick = { showReports = true }, modifier = Modifier.fillMaxWidth()) { Text("التقارير والفواتير") }
                        OutlinedButton(onClick = { showManager = true }, modifier = Modifier.fillMaxWidth()) { Text("إدارة الأجهزة ولوحة المدير") }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("تحديث التطبيق", color = Color(0xFF172B36), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("نزّل آخر إصدار وثبّته مباشرة دون حذف التطبيق أو بيانات الصيدلية.", color = Muted)
                            Text(updateMessage, color = Blue, style = MaterialTheme.typography.bodySmall)
                            Button(enabled = !updateBusy, modifier = Modifier.fillMaxWidth(), onClick = {
                                updateBusy = true
                                updateMessage = "جارٍ التحقق من GitHub Releases..."
                                updateScope.launch {
                                    try {
                                        val found = withContext(Dispatchers.IO) { AppUpdater.checkForUpdate() }
                                        availableRelease = found
                                        downloadedUpdate = null
                                        updateMessage = if (found == null) "أنت تستخدم أحدث إصدار متاح." else "يتوفر الإصدار " + found.tag + " — الحجم التقريبي " + if (found.apkSize > 0) "%.1f MB".format(found.apkSize / 1048576.0) else "غير معروف"
                                    } catch (error: Exception) { updateMessage = error.message ?: "تعذر التحقق من التحديث." }
                                    finally { updateBusy = false }
                                }
                            }) { Text(if (updateBusy) "جارٍ التحقق..." else "التحقق من وجود تحديث") }
                            availableRelease?.let { release ->
                                Button(enabled = !updateBusy, modifier = Modifier.fillMaxWidth(), onClick = {
                                    updateBusy = true
                                    updateMessage = "جارٍ تنزيل الإصدار " + release.tag + "..."
                                    updateScope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) { AppUpdater.downloadRelease(context, release) }
                                            downloadedUpdate = file
                                            val opened = AppUpdater.installOrRequestPermission(context, file)
                                            updateMessage = if (opened) "تم فتح مثبت Android. أكّد التثبيت لإكمال التحديث." else "اسمح بالتثبيت من هذا المصدر، ثم ارجع واضغط تثبيت التحديث."
                                        } catch (error: Exception) { updateMessage = error.message ?: "تعذر تنزيل التحديث." }
                                        finally { updateBusy = false }
                                    }
                                }) { Text(if (updateBusy) "جارٍ التنزيل..." else "تنزيل وتثبيت " + release.tag) }
                            }
                            downloadedUpdate?.let { file ->
                                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                    try {
                                        val opened = AppUpdater.installOrRequestPermission(context, file)
                                        updateMessage = if (opened) "أكّد التثبيت في شاشة Android." else "فعّل إذن التثبيت ثم ارجع واضغط هذا الزر مرة أخرى."
                                    } catch (error: Exception) { updateMessage = error.message ?: "تعذر فتح مثبت Android." }
                                }) { Text("تثبيت التحديث الذي تم تنزيله") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManager && session.role == "manager") ManagerDashboardDialog(
        session = session,
        revenue = reportRevenue, salesCount = reportCount, lowStockCount = lowStock.size,
        outOfStockCount = outOfStock.size, activeDebts = activeDebts,
        onRangeChanged = vm::setReportRange, onDismiss = { showManager = false }
    )

    if (showDebts) CustomerDebtsDialog(
        medicines = allMedicines, debts = activeDebts, paidDebts = paidDebts,
        onSortChanged = vm::setDebtSort,
        onCreate = { name, lines, paid, done -> vm.createDebt(name, lines, paid, done) },
        onAppend = { id, lines, done -> vm.appendDebtItems(id, lines, done) },
        onPay = { id, amount, done -> vm.payDebt(id, amount, done) },
        onSettle = { id, done -> vm.settleDebt(id, done) },
        onDismiss = { showDebts = false }
    )

    if (showReports && session.role == "manager") SalesReportDialog(
        sales = recentSales,
        revenue = reportRevenue,
        salesCount = reportCount,
        topSelling = reportTopSelling,
        onRangeChanged = vm::setReportRange,
        onReturn = { showReturns = true },
        onDismiss = { showReports = false }
    )

    if (showReturns && session.role == "manager") SaleReturnsDialog(
        sales = recentSales,
        onReturn = { saleItemId, quantity, reason, done -> vm.returnSaleItem(saleItemId, quantity, reason, done) },
        onDismiss = { showReturns = false }
    )
    if (showSale) SaleDialog(
        medicines = allMedicines,
        onDismiss = { showSale = false },
        onComplete = { lines, discountPercent, callback -> vm.completeSale(lines, discountPercent, callback) }
    )

    selectedDetailReference?.let { reference ->
        val detailImage = MedicinePackageImages.forReference(context, reference)
        var detailPhotoAvailable by remember(reference.id, communityPhotoRefresh) { mutableStateOf<Boolean?>(null) }
        AlertDialog(
            onDismissRequest = { selectedDetailReference = null },
            title = { Text(reference.commercialNameAr.orEmpty().ifBlank { reference.commercialNameEn.orEmpty() }, color = Color(0xFF172B36), fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    MedicineImageWithSeal(
                        model = detailImage,
                        contentDescription = "عبوة " + reference.commercialNameAr.orEmpty(),
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                        contentScale = ContentScale.Fit,
                        searchName = listOf(reference.commercialNameEn.orEmpty(), reference.commercialNameAr.orEmpty()).filter { it.isNotBlank() }.joinToString(" | "),
                        refreshKey = communityPhotoRefresh,
                        onResolved = { detailPhotoAvailable = it }
                    )
                    Text(reference.commercialNameEn.orEmpty(), color = Muted, style = MaterialTheme.typography.titleSmall)
                    Text("السعر المرجعي: " + (reference.priceEgp?.let { "%.2f ج.م".format(it) } ?: "غير متاح"), color = Blue, fontWeight = FontWeight.Bold)
                    if (reference.manufacturer.orEmpty().isNotBlank()) DetailLine("الشركة المنتجة", reference.manufacturer.orEmpty())
                    if (reference.drugClass.orEmpty().isNotBlank()) DetailLine("التصنيف", reference.drugClass.orEmpty().replace('.', ' '))
                    if (reference.route.orEmpty().isNotBlank()) DetailLine("الشكل أو طريقة الاستخدام", reference.route.orEmpty())
                    if (reference.barcode.orEmpty().isNotBlank()) DetailLine("الباركود", reference.barcode.orEmpty())
                    if (reference.uses.orEmpty().isNotBlank()) DetailLine("الاستخدامات المسجلة", reference.uses.orEmpty())
                    Text("السعر المعروض مرجعي وقد يختلف عن سعر البيع الفعلي في الصيدلية.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { selectedDetailReference = null }) { Text("إغلاق") } },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (detailPhotoAvailable == false) {
                        TextButton(onClick = { showCommunityPhotoDialog = true }) { Text("إضافة صورة للجميع") }
                    }
                    TextButton(onClick = { selectedReference = reference; selectedDetailReference = null; showAdd = true }) { Text("إضافة للمخزون") }
                }
            }
        )
    }

    if (showCommunityPhotoDialog && selectedDetailReference != null) {
        val reference = selectedDetailReference!!
        val communityName = listOf(reference.commercialNameEn.orEmpty(), reference.commercialNameAr.orEmpty())
            .filter { it.isNotBlank() }.joinToString(" | ")
        CommunityMedicineImageDialog(
            medicineName = communityName,
            onDismiss = { showCommunityPhotoDialog = false },
            onUpload = { imageUri, done ->
                vm.uploadCommunityMedicineImage(context, communityName, imageUri) { result ->
                    result.onSuccess { uploaded ->
                        if (uploaded) communityPhotoRefresh++
                    }
                    done(result)
                }
            }
        )
    }

    if (showAdd) AddMedicineDialog(
        initialName = selectedReference?.let { reference -> val nameAr = reference.commercialNameAr.orEmpty(); val nameEn = reference.commercialNameEn.orEmpty(); if (nameAr.isNotBlank() && nameEn.isNotBlank()) "$nameAr / $nameEn" else nameAr.ifBlank { nameEn } } ?: "",
        initialCategory = selectedReference?.drugClass ?: "",
        initialPrice = selectedReference?.priceEgp?.toString() ?: "",
        initialImageUri = selectedReference?.let { MedicinePackageImages.forReference(context, it) },
        onDismiss = { showAdd = false; selectedReference = null },
        onSave = { name, category, price, quantity, imageUri, done ->
            vm.addMedicine(context, name, category, price, quantity, imageUri, done)
        }
    )

    if (session.role == "manager") selected?.let { medicine ->
        AdjustStockDialog(
            medicine = medicine,
            onDismiss = { selected = null },
            onApply = { delta, reason, done ->
                vm.adjustStock(medicine.id, delta, reason) { result ->
                    result.onSuccess { selected = null }
                    done(result)
                }
            }
        )
    }
}


/** Product-style catalogue card inspired by the pharmacy website's grid/list catalogue. */
@Composable
private fun ReferenceMedicineProductCard(
    reference: MedicineReference,
    existingMedicine: Medicine?,
    packageImage: String?,
    grid: Boolean,
    modifier: Modifier,
    canAdd: Boolean,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    photoRefreshKey: Int = 0
) {
    Card(
        onClick = onOpen,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(14.dp)
    ) {
        if (grid) {
            Column(
                Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().height(142.dp),
                    contentAlignment = Alignment.Center
                ) {
                    MedicineImageWithSeal(
                        model = packageImage,
                        contentDescription = "صورة عبوة " + reference.commercialNameAr,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        searchName = listOf(reference.commercialNameEn, reference.commercialNameAr)
                            .filter { it.isNotBlank() }.joinToString(" | "),
                        refreshKey = photoRefreshKey
                    )
                }
                Text(
                    reference.commercialNameAr.ifBlank { reference.commercialNameEn },
                    color = Color(0xFF172B36),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    minLines = 2,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    reference.commercialNameEn,
                    color = Muted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
                Text(
                    reference.priceEgp?.let { "السعر المرجعي: %.2f ج.م".format(it) } ?: "السعر المرجعي غير متاح",
                    color = Blue,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    if (existingMedicine != null) "في مخزونك: ${existingMedicine.quantity}" else "غير مضاف للمخزون",
                    color = if (existingMedicine != null) Blue else Muted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
                if (existingMedicine == null && canAdd) {
                    TextButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                        Text("إضافة للمخزون")
                    }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MedicineImageWithSeal(
                    model = packageImage,
                    contentDescription = "صورة عبوة " + reference.commercialNameAr,
                    modifier = Modifier.size(88.dp),
                    contentScale = ContentScale.Fit,
                    searchName = listOf(reference.commercialNameEn, reference.commercialNameAr)
                        .filter { it.isNotBlank() }.joinToString(" | "),
                    refreshKey = photoRefreshKey
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(reference.commercialNameAr.ifBlank { reference.commercialNameEn }, color = Color(0xFF172B36), fontWeight = FontWeight.Bold)
                    Text(reference.commercialNameEn, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Text(reference.manufacturer, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Text(reference.priceEgp?.let { "السعر المرجعي: %.2f ج.م".format(it) } ?: "السعر المرجعي غير متاح", color = Blue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    Text(if (existingMedicine != null) "في مخزونك: ${existingMedicine.quantity}" else "غير مضاف للمخزون", color = if (existingMedicine != null) Blue else Muted, style = MaterialTheme.typography.labelSmall)
                    MedicinePackageImages.sourceLabel(packageImage)?.let { source ->
                        Text(source, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                if (existingMedicine == null && canAdd) {
                    TextButton(onClick = onAdd) { Text("إضافة") }
                }
            }
        }
    }
}


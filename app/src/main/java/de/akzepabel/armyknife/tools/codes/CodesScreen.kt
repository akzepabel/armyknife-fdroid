package de.akzepabel.armyknife.tools.codes

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.tools.rememberGpsFix
import de.akzepabel.armyknife.tools.rememberLocationAccess
import de.akzepabel.armyknife.tools.camera.CameraViewer
import de.akzepabel.armyknife.tools.lookup.IsbnIndex
import de.akzepabel.armyknife.tools.lookup.IsbnQuery
import de.akzepabel.armyknife.tools.lookup.IsbnReadingCards
import de.akzepabel.armyknife.tools.lookup.Isbns
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.copyText
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.components.sharePng
import de.akzepabel.armyknife.ui.components.shareText
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.Currency
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

private val palette get() = ToolPalettes.Codes
private enum class Tab { Scan, Create }
private enum class Kind { Text, Wifi, Contact, Geo }

@Composable
fun CodesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val pendingScan = remember { CodesStore.pendingScan.also { CodesStore.pendingScan = null } }
    var tab by remember { mutableStateOf(if (CodesStore.pendingCreate != null) Tab.Create else Tab.Scan) }
    var scan by remember { mutableStateOf(pendingScan) }
    var noCode by remember { mutableStateOf(CodesStore.pendingError.also { CodesStore.pendingError = false }) }
    var history by remember { mutableStateOf(CodesStore.history(context)) }
    var historyPage by remember { mutableStateOf(false) }
    var cameraView by remember { mutableStateOf<PreviewView?>(null) }
    var frozen by remember { mutableStateOf<Bitmap?>(null) }
    var text by remember { mutableStateOf(CodesStore.pendingCreate.orEmpty().also { CodesStore.pendingCreate = null }) }
    var kind by remember { mutableStateOf(Kind.Text) }
    var ssid by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var security by remember { mutableStateOf("WPA") }
    var name by remember { mutableStateOf("") }; var phone by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }
    var latitude by remember { mutableStateOf("") }; var longitude by remember { mutableStateOf("") }
    var ecc by remember { mutableStateOf("M") }; var full by remember { mutableStateOf(false) }
    val access = rememberLocationAccess()
    val fix = rememberGpsFix(access)
    val payload = when (kind) {
        Kind.Text -> text.trim()
        Kind.Wifi -> if (ssid.isBlank()) "" else buildWifi(WifiCode(ssid, if (security == "nopass") "" else password, security))
        Kind.Contact -> if (name.isBlank() && phone.isBlank() && email.isBlank()) "" else buildVCard(ContactCode(name, phone, email))
        Kind.Geo -> parseGeo("geo:$latitude,$longitude")?.let(::buildGeo).orEmpty()
    }
    val qr by produceState<Bitmap?>(null, payload, ecc) { value = if (payload.isBlank()) null else withContext(Dispatchers.Default) { makeQr(payload, ecc) } }
    val scope = rememberCoroutineScope()
    fun found(value: CodeScan?, fromCamera: Boolean = false) {
        if (value == null) { noCode = true; return }
        frozen = if (fromCamera) cameraView?.bitmap else null
        scan = value; noCode = false
        history = pushHistory(history, value.copy(at = System.currentTimeMillis()))
        CodesStore.save(context, history)
        CodesStore.setLast(context, "scan")
    }
    LaunchedEffect(Unit) { pendingScan?.let { found(it) } }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val decoded = withContext(Dispatchers.IO) { runCatching { decodePhoto(context, uri) }.getOrNull() }
            found(decoded)
        }
    }
    if (full && qr != null) {
        FullCode(qr!!, { full = false }); return
    }
    BackHandler(historyPage) { historyPage = false }
    if (historyPage) {
        CodesHistory(history, { historyPage = false }, { item ->
            scan = item; frozen = null; noCode = false; historyPage = false
        }, { item ->
            history = history.filterNot { it.format == item.format && it.payload == item.payload }
            CodesStore.save(context, history)
            if (history.isEmpty()) historyPage = false
        }, {
            history = emptyList(); CodesStore.save(context, history); historyPage = false
        })
        return
    }
    ToolScaffold(stringResource(R.string.tool_codes), onBack,
        header = { HeaderTitle(stringResource(R.string.tool_codes)) },
        actions = {
            if (tab == Tab.Scan && history.isNotEmpty()) CircleIconButton(
                AppIcons.History, stringResource(R.string.codes_history), { historyPage = true })
        }) {
        Segmented(Tab.entries, tab, { tab = it }, { stringResource(if (it == Tab.Scan) R.string.codes_scan else R.string.codes_create) }, Modifier.fillMaxWidth().padding(top = 16.dp), height = 48.dp)
        if (tab == Tab.Scan) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Scanner(frozen, scan != null, { found(it, fromCamera = true) }, { cameraView = it }, {
                        scan = null; frozen = null; noCode = false
                    })
                    if (noCode) Card { Text(stringResource(R.string.codes_none), style = AppType.body, color = appColors.text) }
                }
                scan?.let { result ->
                    ResultSheet(result, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).heightIn(max = maxHeight * 0.78f)) {
                        scan = null; frozen = null; noCode = false
                    }
                }
            }
            PillButton(stringResource(R.string.codes_photo), { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(), palette.accent, Color.White)
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ListPicker(stringResource(R.string.codes_content), Kind.entries, kind, { kind = it }, palette, Modifier.fillMaxWidth(), showTitle = false) {
                    stringResource(when (it) { Kind.Text -> R.string.codes_text; Kind.Wifi -> R.string.codes_wifi; Kind.Contact -> R.string.codes_contact; Kind.Geo -> R.string.codes_geo })
                }
                when (kind) {
                    Kind.Text -> Field(text, { text = it }, R.string.codes_text)
                    Kind.Wifi -> {
                        Field(ssid, { ssid = it }, R.string.codes_ssid)
                        if (security != "nopass") Field(password, { password = it }, R.string.codes_password)
                        ListPicker(stringResource(R.string.codes_security), listOf("WPA", "WEP", "nopass"), security, { security = it }, palette, Modifier.fillMaxWidth()) { if (it == "nopass") stringResource(R.string.codes_none_security) else it }
                    }
                    Kind.Contact -> { Field(name, { name = it }, R.string.codes_name); Field(phone, { phone = it }, R.string.codes_phone); Field(email, { email = it }, R.string.codes_email) }
                    Kind.Geo -> {
                        Field(latitude, { latitude = it }, R.string.codes_latitude); Field(longitude, { longitude = it }, R.string.codes_longitude)
                        PillButton(stringResource(R.string.codes_position), {
                            if (!access.allowed) access.request() else if (!access.gpsOn) access.openLocationSettings()
                            else fix?.let { latitude = it.latitude.toString(); longitude = it.longitude.toString() }
                        }, Modifier.fillMaxWidth(), palette.accent, Color.White, height = 48.dp)
                        LaunchedEffect(fix, access.allowed) { if (access.allowed && fix != null && latitude.isBlank()) { latitude = fix.latitude.toString(); longitude = fix.longitude.toString() } }
                    }
                }
                ListPicker(stringResource(R.string.codes_ecc), listOf("L", "M", "Q", "H"), ecc, { ecc = it }, palette, Modifier.fillMaxWidth()) { it }
                qr?.let { bitmap ->
                    Card {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.codes_preview), style = AppType.title, color = appColors.text, modifier = Modifier.weight(1f))
                            ShareGlyph(tint = palette.ink(appColors.isDark)) { payload }
                        }
                        Image(bitmap.asImageBitmap(), stringResource(R.string.codes_preview), Modifier.fillMaxWidth().height(280.dp))
                        PillButton(stringResource(R.string.codes_full), { CodesStore.setLast(context, "create"); full = true }, Modifier.fillMaxWidth(), palette.accent, Color.White, height = 48.dp)
                    }
                }
            }
            PillButton(stringResource(R.string.codes_share_png), {
                qr?.let { bitmap -> CodesStore.setLast(context, "create"); scope.launch { sharePng(context, bitmap) } }
            }, Modifier.fillMaxWidth(), palette.accent, Color.White, enabled = qr != null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodesHistory(history: List<CodeScan>, onBack: () -> Unit, onOpen: (CodeScan) -> Unit,
    onDelete: (CodeScan) -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val labels = CodeHistoryLabels(
        stringResource(R.string.codes_link), stringResource(R.string.codes_wifi),
        stringResource(R.string.codes_contact), stringResource(R.string.codes_location),
        stringResource(R.string.codes_phone), stringResource(R.string.codes_history_isbn),
        stringResource(R.string.codes_history_gs1), stringResource(R.string.codes_pzn),
        stringResource(R.string.codes_history_medicine), stringResource(R.string.codes_email),
    )
    val isbnTitles by produceState<Map<String, String>>(emptyMap(), history, locale) {
        value = withContext(Dispatchers.Default) {
            if (history.none(::isIsbnCode)) emptyMap() else {
                val index = IsbnIndex.get(context)
                history.filter(::isIsbnCode).mapNotNull { scan ->
                    (Isbns.read(scan.payload, index, locale) as? IsbnQuery.Read)?.reading?.hyphenated
                        ?.let { scan.payload to it }
                }.toMap()
            }
        }
    }
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, containerColor = appColors.surface,
        title = { Text(stringResource(R.string.codes_clear_history_question), style = AppType.title, color = appColors.text) },
        confirmButton = { TextButton(onClick = { confirmClear = false; onClear() }) {
            Text(stringResource(R.string.codes_clear), style = AppType.button, color = palette.ink(appColors.isDark))
        } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) {
            Text(stringResource(R.string.codes_cancel), style = AppType.button, color = appColors.muted)
        } },
    )
    ToolScaffold(stringResource(R.string.codes_history), onBack,
        header = { HeaderTitle(stringResource(R.string.codes_history)) }) {
        LazyColumn(Modifier.fillMaxSize().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(history, key = { "${it.format}:${it.payload}" }) { item ->
                val title = historyRowTitle(item, labels, isbnTitles[item.payload])
                val removeLabel = stringResource(R.string.codes_remove_history)
                SwipeToDismissBox(
                    rememberSwipeToDismissBoxState(),
                    modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction(removeLabel) { onDelete(item); true }) },
                    onDismiss = { onDelete(item) },
                    backgroundContent = {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(appColors.surface2),
                            contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Close, removeLabel, Modifier.size(24.dp), tint = appColors.muted)
                        }
                    },
                ) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                        .pressable(label = title) { onOpen(item) }.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, style = AppType.title, color = appColors.text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val whenText = item.at?.let { at ->
                            val date = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
                            val clock = SimpleDateFormat("HH:mm", locale).format(Date(at))
                            val day = when (date) {
                                LocalDate.now() -> stringResource(R.string.codes_today)
                                LocalDate.now().minusDays(1) -> stringResource(R.string.codes_yesterday)
                                else -> DateFormat.getDateInstance(DateFormat.SHORT, locale).format(Date(at))
                            }
                            "$day $clock"
                        }
                        Text(listOfNotNull(formatName(item.format), whenText).joinToString(" · "),
                            style = AppType.small, color = appColors.muted, maxLines = 1)
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { confirmClear = true }) {
                        Text(stringResource(R.string.codes_clear_all), style = AppType.button,
                            color = palette.ink(appColors.isDark))
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: Int) {
    OutlinedTextField(value, onChange, label = { Text(stringResource(label)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp))
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Scanner(frozen: Bitmap?, paused: Boolean, onFound: (CodeScan?) -> Unit, onView: (PreviewView) -> Unit, onResume: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    if (!allowed) {
        Card { PillButton(stringResource(R.string.camera_allow), { permission.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth(), palette.accent, Color.White) }
        return
    }
    val delivered = remember { AtomicBoolean(false) }
    val confirm = remember { ScanConfirmation() }
    val currentFound by rememberUpdatedState(onFound)
    LaunchedEffect(paused) { if (!paused) { delivered.set(false); confirm.reset() } }
    CameraViewer(
        Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(28.dp)),
        frozen = frozen,
        paused = paused,
        analysisEnabled = !paused,
        analyzer = { image ->
            if (!delivered.get()) {
                val bitmap = image.toBitmap()
                val decoded = try { decodeCode(bitmap, image.imageInfo.rotationDegrees) } finally { bitmap.recycle() }
                val result = confirm.offer(decoded, android.os.SystemClock.elapsedRealtime())
                if (result != null && delivered.compareAndSet(false, true)) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post { currentFound(result) }
                }
            }
        },
        onView = onView,
        onFrozenTap = onResume,
    )
}

@Composable
private fun ResultSheet(scan: CodeScan, modifier: Modifier = Modifier, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val url = isWebUrl(scan.payload)
    val wifi = parseWifi(scan.payload)
    val contact = parseVCard(scan.payload) ?: parseMecard(scan.payload)
    val geo = parseGeo(scan.payload)
    val dial = scan.payload.takeIf { it.startsWith("tel:", true) }
    val email = parseEmail(scan.payload)
    val gtin = groupedGtin(scan)
    val gs1 = remember(scan) { parseGs1(scan) }
    val pzn = remember(scan) { parsePzn(scan) }
    val ifa = remember(scan) { parseIfa(scan) }
    val isbnPayload = if (isIsbnCode(scan)) scan.payload else gs1?.let(::gs1Isbn)
    val isbn = isbnPayload != null
    val reading by produceState<IsbnQuery.Read?>(null, scan, locale) {
        value = if (isbn) withContext(Dispatchers.Default) {
            val index = IsbnIndex.get(context).also { it.prepare(locale) }
            Isbns.read(isbnPayload, index, locale) as? IsbnQuery.Read
        } else null
    }
    var passwordShown by remember(scan) { mutableStateOf(false) }
    var drag by remember { mutableStateOf(0f) }
    var pull by remember(scan) { mutableFloatStateOf(0f) }
    val dismiss by rememberUpdatedState(onDismiss)
    val threshold = with(LocalDensity.current) { 70.dp.toPx() }
    val sheetScroll = remember(threshold) { object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput) {
                pull = if (available.y > 0f) pull + available.y else 0f
                if (pull > threshold) { pull = 0f; dismiss() }
            }
            return Offset.Zero
        }
    } }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
        .nestedScroll(sheetScroll)
        .background(appColors.surface).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().pointerInput(scan) {
            detectVerticalDragGestures(onVerticalDrag = { _, amount -> drag += amount }, onDragEnd = {
                if (drag > 70.dp.toPx()) onDismiss()
                drag = 0f
            })
        }, verticalAlignment = Alignment.CenterVertically) {
            val type = when {
                ifa != null -> stringResource(R.string.codes_medicine)
                pzn != null -> stringResource(R.string.codes_pzn)
                gs1 != null -> "GS1"
                isbn -> "ISBN"
                url -> stringResource(R.string.codes_url)
                wifi != null -> stringResource(R.string.codes_wifi)
                contact != null -> stringResource(R.string.codes_contact)
                geo != null -> stringResource(R.string.codes_geo)
                dial != null -> stringResource(R.string.codes_phone)
                email != null -> stringResource(R.string.codes_email)
                else -> null
            }
            Text(listOfNotNull(type, formatName(scan.format)).joinToString(" · "), style = AppType.title,
                color = palette.ink(appColors.isDark), modifier = Modifier.weight(1f))
            CircleIconButton(AppIcons.Copy, stringResource(R.string.share_copy), { copyText(context, scan.payload) },
                size = 40.dp, iconSize = 19.dp, container = Color.Transparent, content = palette.ink(appColors.isDark))
            CircleIconButton(AppIcons.Share, stringResource(R.string.share_share), { shareText(context, scan.payload) },
                size = 40.dp, iconSize = 19.dp, container = Color.Transparent, content = palette.ink(appColors.isDark))
        }
        when {
            ifa != null -> {
                ResultField(stringResource(R.string.codes_pzn), ifa.pzn.number)
                CheckLine(ifa.pzn.valid)
                ResultField("PPN", ifa.ppn)
                CheckLine(ifa.ppnValid)
                ifa.batch?.let { ResultField(stringResource(R.string.codes_batch), it) }
                ifa.expiry?.let { ResultField(stringResource(R.string.codes_expiry), ifaExpiryDate(it, locale) ?: it) }
                ifa.serial?.let { ResultField(stringResource(R.string.codes_serial), it) }
                ifa.gtin?.let { ResultField(stringResource(R.string.codes_gtin), "${it.take(1)} ${it.substring(1, 7)} ${it.substring(7)}") }
            }
            pzn != null -> {
                ResultField(stringResource(R.string.codes_pzn), pzn.number)
                CheckLine(pzn.valid)
            }
            gs1 != null -> {
                gs1.forEach { element ->
                    val label = when (element.ai) {
                        "01" -> stringResource(R.string.codes_gtin)
                        "10" -> stringResource(R.string.codes_batch)
                        "21" -> stringResource(R.string.codes_serial)
                        "11" -> stringResource(R.string.codes_production)
                        "13" -> stringResource(R.string.codes_packaging)
                        "15" -> stringResource(R.string.codes_best_before)
                        "16" -> stringResource(R.string.codes_sell_by)
                        "17" -> stringResource(R.string.codes_expiry)
                        "30", "37" -> stringResource(R.string.codes_count)
                        else -> if (element.ai.startsWith("310")) stringResource(R.string.codes_net_weight_kg)
                            else if (element.ai.startsWith("320")) stringResource(R.string.codes_net_weight_lb)
                            else if (element.ai.startsWith("392") || element.ai.startsWith("393"))
                            stringResource(R.string.codes_price) else if (locale.language == "de") element.germanTitle.replace(Regex("""\s*\((JJ|YY)[A-Za-z]*\)$"""), "") else element.title.lowercase().replaceFirstChar { it.uppercase() }
                    }
                    val value = when {
                        element.ai == "01" -> element.value.let { "${it.take(1)} ${it.substring(1, 7)} ${it.substring(7)}" }
                        element.ai in setOf("11", "12", "13", "15", "16", "17") -> gs1Date(element.value, locale) ?: element.value
                        element.ai.length == 4 && element.ai.take(2).toIntOrNull() in 31..36 -> {
                            val unit = if (element.ai.startsWith("337")) "kg/m²" else
                                element.title.substringAfter('(', "").substringBeforeLast(')', "")
                            gs1Decimal(element.ai, element.value, locale) + if (unit.isEmpty()) "" else " $unit"
                        }
                        element.ai.startsWith("393") -> {
                            val currency = Currency.getAvailableCurrencies().firstOrNull { it.numericCode.toString().padStart(3, '0') == element.value.take(3) }
                            val number = gs1Decimal(element.ai, element.value.drop(3), locale)
                            if (currency == null) "${element.value.take(3)} $number" else "$number ${currency.currencyCode}"
                        }
                        element.ai.startsWith("392") -> gs1Decimal(element.ai, element.value, locale)
                        else -> element.value
                    }
                    ResultField(label, value)
                    if (element.ai == "01") CheckLine(gtinCheckDigit(element.value.dropLast(1)) == element.value.last())
                }
                if (isbn) reading?.let { IsbnReadingCards(it.reading) }
            }
            isbn -> reading?.let { IsbnReadingCards(it.reading) }
            url -> {
                Text(Uri.parse(scan.payload).host.orEmpty(), style = AppType.title, color = palette.ink(appColors.isDark), fontWeight = FontWeight.Bold)
            }
            wifi != null -> {
                ResultField(stringResource(R.string.codes_name), wifi.ssid)
                ResultField(stringResource(R.string.codes_security), wifi.security)
                if (wifi.password.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    ResultField(stringResource(R.string.codes_password), if (passwordShown) wifi.password else "••••••••", Modifier.weight(1f))
                    CircleIconButton(if (passwordShown) AppIcons.EyeOff else AppIcons.Eye,
                        stringResource(if (passwordShown) R.string.codes_hide_password else R.string.codes_show_password),
                        { passwordShown = !passwordShown }, size = 40.dp, iconSize = 19.dp,
                        container = Color.Transparent, content = palette.ink(appColors.isDark))
                }
            }
            contact != null -> {
                if (contact.name.isNotEmpty()) ResultField(stringResource(R.string.codes_name), contact.name)
                if (contact.phone.isNotEmpty()) ResultField(stringResource(R.string.codes_phone), contact.phone)
                if (contact.email.isNotEmpty()) ResultField(stringResource(R.string.codes_email), contact.email)
            }
            geo != null -> {
                ResultField(stringResource(R.string.codes_latitude), geo.latitude.toString())
                ResultField(stringResource(R.string.codes_longitude), geo.longitude.toString())
            }
            dial != null -> ResultField(stringResource(R.string.codes_phone), dial.substringAfter(':'))
            email != null -> {
                ResultField(stringResource(R.string.codes_email), email.address)
                if (email.subject.isNotEmpty()) ResultField(stringResource(R.string.codes_subject), email.subject)
                if (email.body.isNotEmpty()) ResultField(stringResource(R.string.codes_message), email.body)
            }
            gtin != null -> {
                Text(gtin, style = AppType.title, color = appColors.text)
                CheckLine(gtinCheckValid(scan) == true)
            }
        }
        SelectionContainer {
            // A Wi-Fi password stays hidden in the raw text too until the eye shows it.
            val raw = if (wifi != null && wifi.password.isNotEmpty() && !passwordShown) scan.payload.replace(wifi.password, "••••••••") else scan.payload
            Text(visibleCodeText(raw), style = AppType.body, fontFamily = FontFamily.Monospace, color = appColors.text)
        }
        when {
            gs1 != null || pzn != null || ifa != null -> Unit
            isbn -> Unit
            url -> PillButton(stringResource(R.string.codes_open), { context.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(scan.payload))) },
                container = palette.accent, content = Color.White, height = 40.dp)
            wifi != null -> PillButton(stringResource(R.string.codes_connect), {
                context.tryStart(wifiAddIntent(wifi) ?: Intent(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS))
            }, container = palette.accent, content = Color.White, height = 40.dp)
            email != null -> PillButton(stringResource(R.string.codes_write_email), {
                context.tryStart(Intent(Intent.ACTION_SENDTO, Uri.parse(emailUri(email))))
            }, container = palette.accent, content = Color.White, height = 40.dp)
            contact != null -> PillButton(stringResource(R.string.codes_add_contact), {
                context.tryStart(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
                    putExtra(ContactsContract.Intents.Insert.NAME, contact.name)
                    putExtra(ContactsContract.Intents.Insert.PHONE, contact.phone)
                    putExtra(ContactsContract.Intents.Insert.EMAIL, contact.email)
                })
            }, container = palette.accent, content = Color.White, height = 40.dp)
            dial != null -> PillButton(stringResource(R.string.codes_dial), { context.tryStart(Intent(Intent.ACTION_DIAL, Uri.parse(dial))) },
                container = palette.accent, content = Color.White, height = 40.dp)
            geo != null -> PillButton(stringResource(R.string.codes_map), {
                context.tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(scan.payload)))
            }, container = palette.accent, content = Color.White, height = 40.dp)
        }
    }
}

/** Check-digit result under the number it belongs to; a wrong one in red. */
@Composable
private fun CheckLine(ok: Boolean) {
    val dark = appColors.isDark
    Text(stringResource(if (ok) R.string.codes_check_ok else R.string.codes_check_bad), style = AppType.body,
        color = if (ok) palette.ink(dark) else if (dark) Color(0xFFFF9B8F) else Color(0xFFB3261E))
}

/** Android 11+ "Save network?" sheet with the code's network; null where the system can't take it (WEP, older Android). */
private fun wifiAddIntent(wifi: WifiCode): Intent? {
    if (Build.VERSION.SDK_INT < 30) return null
    return runCatching {
        val security = wifi.security.uppercase()
        val builder = android.net.wifi.WifiNetworkSuggestion.Builder().setSsid(wifi.ssid).setIsHiddenSsid(wifi.hidden)
        when {
            security == "NOPASS" || security.isEmpty() -> Unit
            "SAE" in security || "WPA3" in security -> builder.setWpa3Passphrase(wifi.password)
            security.startsWith("WPA") -> builder.setWpa2Passphrase(wifi.password)
            else -> return null
        }
        Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(builder.build()))
    }.getOrNull()
}

@Composable
private fun ResultField(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = AppType.small, color = appColors.muted)
        Text(value, style = AppType.title, color = appColors.text)
    }
}

@Composable
private fun formatName(format: com.google.zxing.BarcodeFormat): String = stringResource(when (format) {
    com.google.zxing.BarcodeFormat.QR_CODE -> R.string.codes_format_qr
    com.google.zxing.BarcodeFormat.EAN_13 -> R.string.codes_format_ean13
    com.google.zxing.BarcodeFormat.EAN_8 -> R.string.codes_format_ean8
    com.google.zxing.BarcodeFormat.UPC_A -> R.string.codes_format_upca
    com.google.zxing.BarcodeFormat.UPC_E -> R.string.codes_format_upce
    com.google.zxing.BarcodeFormat.CODE_39 -> R.string.codes_format_code39
    com.google.zxing.BarcodeFormat.CODE_128 -> R.string.codes_format_code128
    com.google.zxing.BarcodeFormat.ITF -> R.string.codes_format_itf
    com.google.zxing.BarcodeFormat.CODABAR -> R.string.codes_format_codabar
    com.google.zxing.BarcodeFormat.DATA_MATRIX -> R.string.codes_format_datamatrix
    com.google.zxing.BarcodeFormat.RSS_14 -> R.string.codes_format_databar
    com.google.zxing.BarcodeFormat.RSS_EXPANDED -> R.string.codes_format_databar_expanded
    else -> R.string.codes_format_aztec
})

@Composable
private fun FullCode(bitmap: Bitmap, onClose: () -> Unit) {
    BackHandler { onClose() }
    KeepScreenOn()
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val old = activity?.window?.attributes?.screenBrightness ?: -1f
        activity?.window?.attributes = activity?.window?.attributes?.apply { screenBrightness = 1f } ?: WindowManager.LayoutParams()
        onDispose { activity?.window?.attributes = activity?.window?.attributes?.apply { screenBrightness = old } ?: WindowManager.LayoutParams() }
    }
    Box(Modifier.fillMaxSize().background(Color.White).pressable(onClick = onClose), contentAlignment = Alignment.Center) {
        Image(bitmap.asImageBitmap(), stringResource(R.string.codes_full), Modifier.fillMaxWidth().padding(16.dp))
    }
}

/** A code may name something no installed app handles; then the tap does nothing. */
private fun Context.tryStart(intent: Intent) { runCatching { startActivity(intent) } }

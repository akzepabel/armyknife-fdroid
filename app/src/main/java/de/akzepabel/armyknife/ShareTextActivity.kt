package de.akzepabel.armyknife

import android.content.Context
import android.content.Intent
import android.os.Build
import de.akzepabel.armyknife.tools.codes.CodesStore
import de.akzepabel.armyknife.tools.codes.decodePhoto
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.home.HomeLayout
import de.akzepabel.armyknife.home.HomeSearchField
import de.akzepabel.armyknife.home.HomeSearchResults
import de.akzepabel.armyknife.home.HomeSettings
import de.akzepabel.armyknife.home.SearchTarget
import de.akzepabel.armyknife.ui.theme.ArmyKnifeTheme
import de.akzepabel.armyknife.ui.theme.appColors
import de.akzepabel.armyknife.ui.theme.isAppInDarkTheme

/** Text arriving from the system stays in this short-lived activity, separate from home's query. */
class ShareTextActivity : ComponentActivity() {
    private var incoming by mutableStateOf("")

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (handleImage(intent)) return
        incoming = textFrom(intent) ?: run { finish(); return }
        setContent {
            val context = LocalContext.current
            val settings = remember { HomeSettings(context.applicationContext) }
            val layout by settings.layout.collectAsStateWithLifecycle(HomeLayout.Default)
            val tools = layout.visible { it.isSupported(context.packageManager) }
            val glance = rememberHomeGlance()
            val focus = LocalFocusManager.current
            var query by remember(incoming) { mutableStateOf(incoming) }
            val insets = WindowInsets.safeDrawing.asPaddingValues()
            val direction = LocalLayoutDirection.current
            val start = insets.calculateStartPadding(direction) + 16.dp
            val end = insets.calculateEndPadding(direction) + 16.dp

            ArmyKnifeTheme(isAppInDarkTheme()) {
                Surface(Modifier.fillMaxSize(), color = appColors.background) {
                    Column(Modifier.fillMaxSize().background(appColors.background)) {
                        HomeSearchField(
                            query, { query = it },
                            Modifier.padding(start = start, end = end, top = insets.calculateTopPadding() + 12.dp),
                            maxLength = 500,
                            onSearch = { focus.clearFocus() },
                        )
                        if (query.isNotBlank()) {
                            HomeSearchResults(
                                query, tools, glance,
                                onGo = { target -> focus.clearFocus(); open(target) },
                                contentPadding = PaddingValues(
                                    start = start, end = end, top = 12.dp,
                                    bottom = insets.calculateBottomPadding() + 24.dp,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (handleImage(intent)) return
        incoming = textFrom(intent) ?: run { finish(); return }
    }

    private fun handleImage(intent: Intent): Boolean {
        if (intent.action != Intent.ACTION_SEND || !intent.type.orEmpty().startsWith("image/")) return false
        @Suppress("DEPRECATION")
        val uri = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        Thread {
            val result = runCatching { uri?.let { decodePhoto(this, it) } }.getOrNull()
            CodesStore.pendingScan = result
            CodesStore.pendingError = result == null
            runOnUiThread {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TOOL_URI + "codes"), this, MainActivity::class.java))
                finish()
            }
        }.start()
        return true
    }

    private fun open(target: SearchTarget) {
        target.prepare()
        val path = target.route.removePrefix("tool/")
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TOOL_URI + path), this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        })
        finish()
    }

    private fun textFrom(intent: Intent): String? = extractSharedText(
        intent.action, intent.type,
        intent.getCharSequenceExtra(Intent.EXTRA_TEXT),
        intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT),
    )
}

/** Reject unsupported intents, trim surrounding whitespace and search at most 500 characters. */
internal fun extractSharedText(
    action: String?, mimeType: String?, sharedText: CharSequence?, selectedText: CharSequence?,
): String? {
    val text = when (action) {
        Intent.ACTION_SEND -> if (mimeType == "text/plain") sharedText else null
        Intent.ACTION_PROCESS_TEXT -> selectedText
        else -> null
    } ?: return null
    return text.toString().trim().take(500).ifEmpty { null }
}

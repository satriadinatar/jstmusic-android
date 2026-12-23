package com.satriadinatar.jstmusic

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.satriadinatar.jstmusic.core.ui.screenPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SOURCE_URL = "https://github.com/satriadinatar/jstmusic-android"

/** The licence texts bundled with the app, so that a forwarded APK carries them too. */
enum class License(@param:StringRes val title: Int, val asset: String) {
    GPL(R.string.about_gpl, "licenses/gpl-3.0.txt"),
    APACHE(R.string.about_apache, "licenses/apache-2.0.txt"),
}

@Composable
fun AboutScreen(onOpenLicense: (License) -> Unit, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    LazyColumn(Modifier.fillMaxSize().screenPadding(contentPadding)) {
        item {
            Section(stringResource(R.string.about_app, version), R.string.about_license)
            Link(R.string.about_source) { links.openUri("$SOURCE_URL/tree/v$version") }
            Link(R.string.about_gpl) { onOpenLicense(License.GPL) }
            Section(stringResource(R.string.about_privacy_title), R.string.about_privacy)
            Section(stringResource(R.string.about_credits_title), R.string.about_credits)
            Link(R.string.about_ytm_rs) { links.openUri("https://github.com/grapedjuice/ytm-rs") }
            Section(stringResource(R.string.about_libraries_title), R.string.about_libraries)
            Link(R.string.about_apache) { onOpenLicense(License.APACHE) }
        }
    }
}

@Composable
private fun Section(title: String, @StringRes text: Int) = Column(Modifier.padding(16.dp)) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Text(stringResource(text), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Link(@StringRes text: Int, onClick: () -> Unit) =
    TextButton(onClick, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(text)) }

@Composable
fun LicenseScreen(license: License, contentPadding: PaddingValues) {
    val assets = LocalContext.current.assets
    // In paragraphs, because the whole text is too much for one layout.
    val paragraphs by produceState(emptyList<String>(), license) {
        value = withContext(Dispatchers.IO) {
            assets.open(license.asset).bufferedReader().use { it.readText() }.trim('\n').split(Regex("\n\\s*\n"))
        }
    }
    LazyColumn(Modifier.fillMaxSize().screenPadding(contentPadding), contentPadding = PaddingValues(16.dp)) {
        items(paragraphs) {
            Text(
                it.trimIndent(),
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

package com.abdo.myaccounts

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFB7A6FF), background = Color(0xFF0E0D14), surface = Color(0xFF0E0D14)
    ) else lightColorScheme(
        primary = Color(0xFF5B3FD1), background = Color(0xFFF6F5FD), surface = Color(0xFFF6F5FD)
    )
    MaterialTheme(colorScheme = colors, content = content)
}

fun colorOf(hex: String, fallback: Color = Color(0xFF5B3FD1)): Color =
    try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { fallback }

fun glyph(name: String) = when (name) {
    "bank" -> "🏦"; "mail" -> "✉️"; "apps" -> "📱"; "coins" -> "💰"; "id" -> "🪪"; "repeat" -> "🔁"
    "wallet" -> "👛"; "star" -> "⭐"; "user" -> "👤"; "lock" -> "🔒"; else -> "📁"
}
val GLYPHS = listOf("bank", "mail", "apps", "coins", "id", "repeat", "wallet", "star", "user", "lock", "folder")

val FIELD_TYPES = listOf(
    "text" to "نص", "masked" to "كلمة سر", "number" to "رقم", "phone" to "تليفون", "date" to "تاريخ",
    "long" to "ملاحظات", "image" to "صورة", "cardnum" to "رقم الكارت", "expiry" to "تاريخ انتهاء",
    "cvv" to "CVV", "cardpin" to "PIN الكارت", "email" to "إيميل", "username" to "اسم مستخدم",
    "apppass" to "كلمة سر تطبيق"
)
val SECRET_TYPES = setOf("masked", "cvv", "cardpin", "apppass")

fun keyboardFor(type: String) = KeyboardOptions(
    keyboardType = when (type) {
        "number", "cardnum" -> KeyboardType.Number
        "cvv", "cardpin" -> KeyboardType.NumberPassword
        "phone" -> KeyboardType.Phone
        "email" -> KeyboardType.Email
        "masked", "apppass" -> KeyboardType.Password
        else -> KeyboardType.Text
    }
)

fun toast(c: Context, m: String) = Toast.makeText(c, m, Toast.LENGTH_SHORT).show()

fun copyText(c: Context, value: String, secret: Boolean) {
    val clip = ClipData.newPlainText("value", value)
    if (secret && Build.VERSION.SDK_INT >= 24) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
    }
    (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    toast(c, "اتنسخ")
}

/** Downsamples so very large photos cannot exhaust memory. */
fun decodeScaled(bytes: ByteArray?, max: Int): Bitmap? {
    if (bytes == null) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (o.outWidth / sample > max || o.outHeight / sample > max) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    nav: Nav,
    actions: @Composable () -> Unit = {},
    fab: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    if (nav.depth > 1) IconButton(onClick = { nav.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = { actions() }
            )
        },
        floatingActionButton = fab
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun Empty(text: String) {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Confirm(title: String, text: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onOk() }) { Text(ok) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun Ask(title: String, initial: String, ok: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val value = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column { OutlinedTextField(value.value, { value.value = it }, singleLine = true) }
        },
        confirmButton = {
            TextButton(enabled = value.value.isNotBlank(), onClick = { onDismiss(); onOk(value.value.trim()) }) { Text(ok) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

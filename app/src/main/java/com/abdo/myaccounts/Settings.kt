package com.abdo.myaccounts

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun extOf(mime: String) = mime.substringAfter('/').replace("jpeg", "jpg")
private fun stamp() = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date())

fun shareImage(context: Context, bytes: ByteArray) {
    val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
    val mime = mimeOf(bytes)
    val file = File(dir, "image_${stamp()}.${extOf(mime)}").apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    context.startActivity(Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "مشاركة"
    ))
}

/** Android 10+: saves straight into Pictures/My Accounts, no permission needed. */
fun saveToGallery(context: Context, bytes: ByteArray): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val mime = mimeOf(bytes)
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "image_${stamp()}.${extOf(mime)}")
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/My Accounts")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
    return true
}

private fun write(context: Context, uri: Uri, block: (java.io.OutputStream) -> Unit): Boolean = try {
    context.contentResolver.openOutputStream(uri, "wt")!!.use(block)
    true
} catch (e: Exception) {
    false
}

@Composable
fun ImageViewer(store: Store, ref: String, name: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val bytes = remember(ref) { store.mediaBytes(ref) }
    val bitmap = remember(ref) { decodeScaled(bytes, 2400)?.asImageBitmap() }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
        if (uri != null && bytes != null) toast(context, if (write(context, uri) { it.write(bytes) }) "اتحفظت" else "مقدرتش أحفظ الصورة")
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onClose) { Text("إغلاق", color = Color.White) }
                Row {
                    TextButton(onClick = { bytes?.let { shareImage(context, it) } }) { Text("مشاركة", color = Color.White) }
                    TextButton(onClick = {
                        val b = bytes ?: return@TextButton
                        try {
                            if (Build.VERSION.SDK_INT >= 29) {
                                toast(context, if (saveToGallery(context, b)) "اتحفظت في Pictures/My Accounts" else "مقدرتش أحفظ الصورة")
                            } else create.launch("image_${stamp()}.${extOf(mimeOf(b))}")
                        } catch (e: Exception) {
                            toast(context, "مقدرتش أحفظ الصورة")
                        }
                    }) { Text("حفظ على الجهاز", color = Color.White) }
                }
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
                    }
                }, contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) Image(bitmap, name, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                })
                else Text("الصورة مش موجودة", color = Color.White)
            }
        }
    }
}

@Composable
fun SettingsScreen(store: Store, nav: Nav) {
    store.revision
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Store.Parsed?>(null) }
    var code by remember { mutableStateOf("") }
    var pinDialog by remember { mutableStateOf(false) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) toast(context, if (write(context, uri) { store.export(it) }) "النسخة اتحفظت" else "فشل حفظ النسخة")
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = try {
                context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                ""
            } catch (e: OutOfMemoryError) {
                ""
            }
            pending = store.parseBackup(text)
            if (pending == null) toast(context, "الملف ده مش نسخة صالحة")
        }
    }

    Page("الإعدادات", nav) {
        item { Text("المظهر", fontSize = 18.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val mode = store.settings.str("mode")
                listOf("light" to "نهاري", "dark" to "ليلي", "system" to "حسب الموبايل").forEach { (id, label) ->
                    FilterChip(mode == id, { store.setSetting("mode", id) }, { Text(label) })
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("تأكيد قبل المسح", Modifier.weight(1f))
                Switch(store.settings.optBoolean("confirmDelete", true), { store.setSetting("confirmDelete", it) })
            }
        }
        item { Spacer(Modifier.height(8.dp)); Text("قفل التطبيق", fontSize = 18.sp) }
        item {
            if (store.hasPin) OutlinedButton(onClick = { store.setPin(null) }) { Text("الغي الـ PIN") }
            else OutlinedButton(onClick = { pinDialog = true }) { Text("اعمل PIN") }
        }
        item { Spacer(Modifier.height(8.dp)); Text("البيانات", fontSize = 18.sp) }
        item {
            Button(onClick = { import.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("استرجاع من ملف (نسخة القديم أو الجديد)") }
        }
        item {
            OutlinedButton(onClick = { export.launch("my-accounts-${stamp()}.json") }, Modifier.fillMaxWidth()) { Text("حفظ نسخة كملف") }
        }
        item { Text("ملف النسخة فيه كل بياناتك من غير تشفير، فاحتفظ بيه في مكان آمن.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
        item {
            OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), label = { Text("أو الصق كود النسخة هنا") }, maxLines = 4)
        }
        if (code.isNotBlank()) item {
            OutlinedButton(onClick = {
                pending = store.parseBackup(code)
                if (pending == null) toast(context, "الكود مش صالح")
            }) { Text("استرجاع من الكود") }
        }
        item { Text("الإصدار 2.0 beta 1 · من غير إنترنت", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
    }

    pending?.let { p ->
        Confirm("استرجاع النسخة", "النسخة فيها ${p.sectionCount} قسم و${p.recordCount} سجل، وهتحل محل البيانات الحالية.", "استرجع", { pending = null }) {
            try {
                val missing = store.restore(p)
                code = ""
                toast(context, if (missing == 0) "تم الاسترجاع" else "تم الاسترجاع، بس $missing صورة مش موجودة في الملف")
            } catch (e: Exception) {
                toast(context, "فشل الاسترجاع")
            }
        }
    }
    if (pinDialog) Ask("PIN جديد (4 أرقام على الأقل)", "", "حفظ", { pinDialog = false }) { pin ->
        if (pin.length >= 4 && pin.all { it.isDigit() }) store.setPin(pin) else toast(context, "لازم 4 أرقام على الأقل")
    }
}

@Composable
fun LockScreen(store: Store, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(0) }
    var until by remember { mutableStateOf(0L) }
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("🔒", fontSize = 48.sp)
        OutlinedTextField(pin, { pin = it }, label = { Text("PIN") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            if (System.currentTimeMillis() < until) return@Button
            if (store.checkPin(pin)) onUnlock()
            else {
                wrong++
                if (wrong >= 5) until = System.currentTimeMillis() + 30_000
                pin = ""
            }
        }) { Text("فتح") }
        if (wrong > 0) Text(if (wrong >= 5) "PIN غلط. استنى 30 ثانية." else "PIN غلط", color = MaterialTheme.colorScheme.error)
    }
}

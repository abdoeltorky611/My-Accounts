package com.abdo.myaccounts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** Flat gradient card: no blur or overlay layers, so scrolling stays cheap. */
@Composable
fun ColorCard(c1: String, c2: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(colorOf(c1), colorOf(c2, colorOf(c1)))))
            .clickable(onClick = onClick).padding(18.dp)
    ) { content() }
}

@Composable
fun HomeScreen(store: Store, nav: Nav) {
    store.revision
    Page(
        "حساباتي", nav,
        actions = {
            IconButton(onClick = { nav.open(Screen.Search) }) { Icon(Icons.Default.Search, "بحث") }
            IconButton(onClick = { nav.open(Screen.Settings) }) { Icon(Icons.Default.Settings, "الإعدادات") }
        },
        fab = {
            ExtendedFloatingActionButton(onClick = { nav.open(Screen.SectionEdit(null)) },
                icon = { Icon(Icons.Default.Add, null) }, text = { Text("قسم جديد") })
        }
    ) {
        store.loadProblem?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        items(store.sections, key = { it.str("id") }) { s ->
            ColorCard(s.str("color"), s.str("color2"), { nav.open(Screen.Section(s.str("id"))) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(glyph(s.str("glyph")), fontSize = 30.sp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(s.str("name"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("${store.recordsOf(s.str("id")).size} سجل", color = Color.White.copy(alpha = .85f))
                    }
                }
            }
        }
    }
}

private fun amountOf(store: Store, s: JSONObject, r: JSONObject): Double {
    fun one(x: JSONObject): Double {
        val f = store.fieldsOf(s, x).firstOrNull { it.str("type") == "number" }
            ?: store.fieldsOf(s, r).firstOrNull { it.str("type") == "number" } ?: return 0.0
        return x.optJSONObject("values")?.str(f.str("id"))?.replace(",", "")?.trim()?.toDoubleOrNull() ?: 0.0
    }
    return one(r) + r.optJSONArray("accounts").objects().filter { !it.optBoolean("paid") }.sumOf { one(it) }
}

private fun num(d: Double) = if (d % 1.0 == 0.0) d.toLong().toString() else "%.2f".format(java.util.Locale.US, d)

private fun total(store: Store, s: JSONObject, list: List<JSONObject>): String? = when (s.str("kind")) {
    "due" -> "المستحق: " + num(list.filter { !it.optBoolean("paid") }.sumOf { amountOf(store, s, it) })
    "subscriptions" -> "شهريًا: " + num(list.filter { !it.optBoolean("paid") }.sumOf { r ->
        val cycle = store.fieldsOf(s, r).firstOrNull { it.str("label").contains("دورة") || it.str("label").contains("cycle", true) }
        val v = cycle?.let { r.optJSONObject("values")?.str(it.str("id")) }.orEmpty()
        val yearly = v.contains("سن") || v.contains("year", true)
        amountOf(store, s, r) / if (yearly) 12 else 1
    })
    else -> null
}

/** What a list card shows under the title: the card number and expiry, or the first two values. */
private fun preview(store: Store, s: JSONObject, r: JSONObject): List<Pair<JSONObject, String>> {
    val values = r.optJSONObject("values") ?: return emptyList()
    val filled = store.fieldsOf(s, r).mapNotNull { f ->
        if (f.str("type") == "image") null
        else values.str(f.str("id")).takeIf { it.isNotBlank() }?.let { f to it }
    }
    val card = filled.filter { it.first.str("type") == "cardnum" || it.first.str("type") == "expiry" }
    return card.ifEmpty { filled.take(2) }
}

@Composable
fun RecordCard(store: Store, nav: Nav, s: JSONObject, r: JSONObject) {
    val context = LocalContext.current
    var shown by remember(r.str("id")) { mutableStateOf(false) }
    ColorCard(
        r.str("color").ifBlank { s.str("color") },
        r.str("color2").ifBlank { r.str("color").ifBlank { s.str("color2") } },
        { nav.open(Screen.Record(r.str("id"))) }
    ) {
        Text(r.str("title").ifBlank { "بدون اسم" }, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        val subtitle = r.str("subtitle")
        if (subtitle.isNotBlank()) Text(subtitle, color = Color.White.copy(alpha = .8f))
        val rows = preview(store, s, r)
        if (rows.isEmpty()) Text("افتح للتفاصيل", color = Color.White.copy(alpha = .75f))
        rows.forEach { (f, v) ->
            val type = f.str("type")
            val secret = type in SECRET_TYPES || type == "cardnum"
            val display = when {
                !secret || shown -> v
                type == "cardnum" -> "•••• •••• •••• " + v.filter { it.isDigit() }.takeLast(4)
                else -> "••••••"
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(f.str("label"), color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                    Text(display, color = Color.White, fontSize = 17.sp, maxLines = 1,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                }
                if (secret) TextButton(onClick = { shown = !shown }) { Text(if (shown) "إخفاء" else "إظهار", color = Color.White) }
                TextButton(onClick = { copyText(context, v, secret) }) { Text("نسخ", color = Color.White) }
            }
        }
    }
}

@Composable
fun SectionScreen(store: Store, nav: Nav, id: String) {
    store.revision
    val s = store.section(id) ?: return
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    val folders = s.optJSONArray("folders").strings()
    val all = store.recordsOf(id)
    if (folder != null && folder !in folders) folder = null
    val list = all.filter { folder == null || it.str("folder") == folder }

    Page(
        s.str("name"), nav,
        actions = { IconButton(onClick = { nav.open(Screen.SectionEdit(id)) }) { Icon(Icons.Default.Edit, "تعديل القسم") } },
        fab = {
            ExtendedFloatingActionButton(onClick = { nav.open(Screen.Edit(id, folder = folder.orEmpty())) },
                icon = { Icon(Icons.Default.Add, null) }, text = { Text("إضافة") })
        }
    ) {
        item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(folder == null, { folder = null }, { Text("الكل") }) }
                items(folders) { f -> FilterChip(folder == f, { folder = f }, { Text(f) }) }
                item { TextButton(onClick = { adding = true }) { Text("+ فولدر") } }
            }
        }
        folder?.let { f ->
            item {
                Row {
                    TextButton(onClick = { renaming = f }) { Text("غيّر اسم الفولدر") }
                    TextButton(onClick = { removing = f }) { Text("امسح الفولدر") }
                }
            }
        }
        total(store, s, list)?.let { item { Text(it, fontSize = 18.sp, fontWeight = FontWeight.Bold) } }
        if (list.isEmpty()) item { Empty("مفيش حاجة هنا لسه.\nدوس «إضافة».") }
        val groups = if (folder == null) (folders + "").map { f -> f to list.filter { r ->
            if (f == "") r.str("folder") !in folders else r.str("folder") == f
        } } else listOf("" to list)
        groups.filter { it.second.isNotEmpty() }.forEach { (name, rows) ->
            if (folder == null && folders.isNotEmpty()) item {
                Text(name.ifBlank { "بدون فولدر" }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            items(rows, key = { it.str("id") }) { RecordCard(store, nav, s, it) }
        }
    }

    fun update(newFolders: List<String>, from: String?, to: String) {
        if (from != null) store.recordsOf(id).filter { it.str("folder") == from }.forEach { it.put("folder", to) }
        store.putSection(s.put("folders", newFolders.toJson()))
    }
    if (adding) Ask("فولدر جديد", "", "إضافة", { adding = false }) { n -> if (n !in folders) update(folders + n, null, "") }
    renaming?.let { old ->
        Ask("اسم الفولدر", old, "حفظ", { renaming = null }) { n ->
            if (n !in folders) { folder = null; update(folders.map { if (it == old) n else it }, old, n) }
        }
    }
    removing?.let { old ->
        Confirm("مسح الفولدر", "السجلات اللي جواه مش هتتمسح، هتتنقل لـ «بدون فولدر».", "امسح", { removing = null }) {
            folder = null
            update(folders - old, old, "")
        }
    }
}

@Composable
fun RecordScreen(store: Store, nav: Nav, id: String, accountId: String?) {
    store.revision
    val parent = store.record(id) ?: return
    val s = store.section(parent.str("sectionId")) ?: return
    val accounts = parent.optJSONArray("accounts").objects()
    val r = if (accountId == null) parent else accounts.firstOrNull { it.str("id") == accountId } ?: return
    var deleting by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    fun delete() {
        if (accountId == null) store.deleteRecord(id)
        else store.putRecord(parent.put("accounts", accounts.filter { it.str("id") != accountId }.toJson()))
        nav.back()
    }

    Page(
        r.str("title").ifBlank { "بدون اسم" }, nav,
        actions = {
            IconButton(onClick = { nav.open(Screen.Edit(s.str("id"), id, accountId, accountId != null)) }) { Icon(Icons.Default.Edit, "تعديل") }
            IconButton(onClick = {
                if (store.settings.optBoolean("confirmDelete", true)) deleting = true else delete()
            }) { Icon(Icons.Default.Delete, "مسح") }
        }
    ) {
        if (s.str("kind") == "due") item {
            FilterChip(r.optBoolean("paid"), {
                r.put("paid", !r.optBoolean("paid"))
                store.putRecord(parent)
            }, { Text(if (r.optBoolean("paid")) "اتدفع (مش محسوب)" else "مستحق") })
        }
        val values = r.optJSONObject("values") ?: JSONObject()
        val fields = store.fieldsOf(s, parent.takeIf { accountId == null } ?: r.takeIf { it.has("fields") } ?: parent)
        val filled = fields.filter { f ->
            val v = values.opt(f.str("id"))
            v != null && v.toString().isNotBlank() && v.toString() != "[]" && v != JSONObject.NULL
        }
        if (filled.isEmpty()) item { Empty("مفيش بيانات لسه. دوس على القلم عشان تضيف.") }
        items(filled, key = { it.str("id") }) { f ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(f.str("label"), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                    if (f.str("type") == "image") {
                        imageRefs(values.opt(f.str("id"))).forEach { ref ->
                            Thumbnail(store, ref) { viewing = ref }
                        }
                    } else {
                        val v = values.str(f.str("id"))
                        val secret = f.str("type") in SECRET_TYPES
                        var shown by remember(f.str("id")) { mutableStateOf(!secret) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (shown) v else "••••••", Modifier.weight(1f), fontSize = 18.sp,
                                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                            if (secret) TextButton(onClick = { shown = !shown }) { Text(if (shown) "إخفاء" else "إظهار") }
                            TextButton(onClick = { copyText(context, v, secret) }) { Text("نسخ") }
                        }
                    }
                }
            }
        }
        if (accountId == null) {
            item { Text("الحسابات (${accounts.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            items(accounts, key = { "a" + it.str("id") }) { a ->
                Card(Modifier.fillMaxWidth().clickable { nav.open(Screen.Record(id, a.str("id"))) }) {
                    Text(a.str("title").ifBlank { "بدون اسم" }, Modifier.padding(16.dp), fontSize = 17.sp)
                }
            }
            item {
                TextButton(onClick = { nav.open(Screen.Edit(s.str("id"), id, null, true)) }) { Text("+ إضافة حساب") }
            }
        }
    }
    if (deleting) Confirm("مسح", "متأكد إنك عايز تمسح «${r.str("title")}»؟", "امسح", { deleting = false }) { delete() }
    viewing?.let { ImageViewer(store, it, r.str("title")) { viewing = null } }
}

@Composable
fun Thumbnail(store: Store, ref: String, onClick: () -> Unit) {
    val bitmap = remember(ref) { decodeScaled(store.mediaBytes(ref), 900)?.asImageBitmap() }
    if (bitmap == null) Text("الصورة مش موجودة على الجهاز", color = MaterialTheme.colorScheme.error)
    else Image(bitmap, "صورة", contentScale = ContentScale.Crop,
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(190.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick))
}

@Composable
fun SearchScreen(store: Store, nav: Nav) {
    store.revision
    var q by rememberSaveable { mutableStateOf("") }
    val term = q.trim()
    val hits = if (term.isEmpty()) emptyList() else store.records.filter { r ->
        fun matches(x: JSONObject): Boolean {
            val s = store.section(r.str("sectionId")) ?: return false
            val values = x.optJSONObject("values") ?: JSONObject()
            return x.str("title").contains(term, true) || store.fieldsOf(s, x).any {
                it.str("type") !in SECRET_TYPES && it.str("type") != "image" && values.str(it.str("id")).contains(term, true)
            }
        }
        matches(r) || r.optJSONArray("accounts").objects().any { matches(it) }
    }
    Page("بحث", nav) {
        item { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("اكتب اسم أو إيميل أو رقم") }, singleLine = true) }
        if (term.isNotEmpty() && hits.isEmpty()) item { Empty("مفيش نتائج.") }
        items(hits, key = { it.str("id") }) { r ->
            store.section(r.str("sectionId"))?.let { RecordCard(store, nav, it, r) }
        }
    }
}

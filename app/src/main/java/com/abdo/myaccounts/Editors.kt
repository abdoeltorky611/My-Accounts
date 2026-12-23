package com.abdo.myaccounts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

fun imageRefs(v: Any?): List<String> = when (v) {
    is JSONArray -> v.strings().filter { it.isNotBlank() }
    is String -> if (v.isBlank()) emptyList() else listOf(v)
    else -> emptyList()
}

@Composable
private fun TypePicker(type: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("النوع: " + (FIELD_TYPES.firstOrNull { it.first == type }?.second ?: type)) }
        DropdownMenu(open, { open = false }) {
            FIELD_TYPES.forEach { (id, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(id) })
            }
        }
    }
}

/**
 * Editing works on a private copy of one record and its own field list, so a
 * change here can never leak into another account or into the section template.
 */
@Composable
fun EditScreen(store: Store, nav: Nav, target: Screen.Edit) {
    val s = store.section(target.sectionId) ?: return
    val context = LocalContext.current
    val parent = target.recordId?.let { store.record(it) }
    val draft = remember(target) {
        val existing = if (target.isAccount) parent?.optJSONArray("accounts").objects()
            .firstOrNull { it.str("id") == target.accountId } else parent
        val d = existing?.copy() ?: JSONObject().put("id", newId("r")).put("sectionId", target.sectionId)
            .put("title", "").put("subtitle", "").put("folder", parent?.str("folder") ?: target.folder)
            .put("values", JSONObject()).put("paid", false)
        if (d.optJSONArray("fields").objects().isEmpty()) {
            val template = parent?.takeIf { target.isAccount }?.let { store.fieldsOf(s, it) }
                ?: s.optJSONArray("fields").objects()
            d.put("fields", template.map { it.copy() }.toJson())
        }
        if (d.optJSONObject("values") == null) d.put("values", JSONObject())
        d
    }
    var tick by remember { mutableStateOf(0) }
    fun changed() {
        tick++
        nav.unsaved = true
    }
    tick
    val values = draft.getJSONObject("values")
    val fields = draft.optJSONArray("fields").objects()
    var pickFor by remember { mutableStateOf<JSONObject?>(null) }
    var removing by remember { mutableStateOf<JSONObject?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val f = pickFor
        if (uri != null && f != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val ref = store.addMedia(bytes)
                val id = f.str("id")
                if (f.optBoolean("multi")) values.put(id, (imageRefs(values.opt(id)) + ref).toJson())
                else values.put(id, ref)
                changed()
            } catch (e: Exception) {
                toast(context, "مقدرتش أقرا الصورة")
            } catch (e: OutOfMemoryError) {
                toast(context, "الصورة أكبر من اللازم")
            }
        }
    }

    fun setFields(list: List<JSONObject>) {
        draft.put("fields", list.toJson())
        changed()
    }

    fun save() {
        if (draft.str("title").isBlank()) {
            toast(context, "اكتب اسم الأول")
            return
        }
        if (target.isAccount) {
            val p = parent ?: return
            val accounts = p.optJSONArray("accounts").objects().toMutableList()
            val i = accounts.indexOfFirst { it.str("id") == draft.str("id") }
            if (i >= 0) accounts[i] = draft else accounts.add(draft)
            store.putRecord(p.put("accounts", accounts.toJson()))
        } else store.putRecord(draft)
        nav.forceBack()
    }

    Page(
        if (target.recordId == null || (target.isAccount && target.accountId == null)) "إضافة" else "تعديل", nav,
        actions = { Button(onClick = { save() }, Modifier.padding(end = 8.dp)) { Text("حفظ") } }
    ) {
        item {
            OutlinedTextField(draft.str("title"), { draft.put("title", it); changed() },
                Modifier.fillMaxWidth(), label = { Text("الاسم") }, singleLine = true)
        }
        val folders = s.optJSONArray("folders").strings()
        if (!target.isAccount && folders.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("") + folders) { f ->
                    FilterChip(draft.str("folder") == f, { draft.put("folder", f); changed() }, { Text(f.ifBlank { "بدون فولدر" }) })
                }
            }
        }
        itemsIndexed(fields, key = { _, f -> f.str("id") }) { index, f ->
            val id = f.str("id")
            val type = f.str("type")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    OutlinedTextField(f.str("label"), { f.put("label", it); changed() },
                        Modifier.fillMaxWidth(), label = { Text("اسم الحقل") }, singleLine = true)
                    if (type == "image") {
                        val refs = imageRefs(values.opt(id))
                        refs.forEach { ref ->
                            Thumbnail(store, ref) {}
                            TextButton(onClick = {
                                if (f.optBoolean("multi")) values.put(id, (refs - ref).toJson()) else values.remove(id)
                                changed()
                            }) { Text("شيل الصورة") }
                        }
                        OutlinedButton(onClick = {
                            pickFor = f
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(if (refs.isEmpty()) "اختار صورة" else if (f.optBoolean("multi")) "ضيف صورة" else "غيّر الصورة") }
                    } else {
                        OutlinedTextField(values.str(id), { values.put(id, it); changed() },
                            Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("القيمة") },
                            singleLine = type != "long", keyboardOptions = keyboardFor(type))
                    }
                    Row {
                        TypePicker(type) { t ->
                            if ((t == "image") != (type == "image")) values.remove(id)
                            f.put("type", t)
                            setFields(fields)
                        }
                        if (index > 0) TextButton(onClick = {
                            setFields(fields.toMutableList().also { java.util.Collections.swap(it, index, index - 1) })
                        }) { Text("▲", fontSize = 16.sp) }
                        if (index < fields.lastIndex) TextButton(onClick = {
                            setFields(fields.toMutableList().also { java.util.Collections.swap(it, index, index + 1) })
                        }) { Text("▼", fontSize = 16.sp) }
                        TextButton(onClick = { removing = f }) { Text("مسح", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { setFields(fields + Defaults.field("حقل جديد", "text")) }, Modifier.fillMaxWidth()) {
                Text("+ حقل جديد")
            }
        }
        item { Button(onClick = { save() }, Modifier.fillMaxWidth()) { Text("حفظ التعديلات") } }
    }
    removing?.let { f ->
        Confirm("مسح الحقل", "«${f.str("label")}» هيتمسح من الحساب ده بس.", "امسح", { removing = null }) {
            values.remove(f.str("id"))
            setFields(fields.filter { it.str("id") != f.str("id") })
        }
    }
}

private val PALETTE = listOf(
    "#8b5cf6" to "#4a2fd0", "#22b8f0" to "#1f7ad0", "#ff5c8a" to "#c9328c", "#ff9f43" to "#e0662a",
    "#22c55e" to "#0f8a45", "#4a7cff" to "#2a3fc0", "#c0263d" to "#7a1530", "#4b5563" to "#1f2937"
)

@Composable
fun SectionEditScreen(store: Store, nav: Nav, id: String?) {
    val context = LocalContext.current
    val draft = remember(id) {
        id?.let { store.section(it)?.copy() } ?: JSONObject().put("id", newId("s")).put("name", "").put("en", "")
            .put("kind", "normal").put("color", PALETTE[0].first).put("color2", PALETTE[0].second)
            .put("glyph", "folder").put("folders", JSONArray())
            .put("fields", listOf(Defaults.field("اسم المستخدم", "username"), Defaults.field("كلمة السر", "masked")).toJson())
    }
    var tick by remember { mutableStateOf(0) }
    fun changed() {
        tick++
        nav.unsaved = true
    }
    tick
    var deleting by remember { mutableStateOf(false) }
    val fields = draft.optJSONArray("fields").objects()

    Page(if (id == null) "قسم جديد" else "تعديل القسم", nav) {
        item {
            OutlinedTextField(draft.str("name"), { draft.put("name", it); changed() },
                Modifier.fillMaxWidth(), label = { Text("اسم القسم") }, singleLine = true)
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(GLYPHS) { g -> FilterChip(draft.str("glyph") == g, { draft.put("glyph", g); changed() }, { Text(glyph(g), fontSize = 20.sp) }) }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(PALETTE) { (a, b) ->
                    Box(Modifier.size(40.dp)
                        .border(if (draft.str("color") == a) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        .padding(4.dp).background(colorOf(a), CircleShape)
                        .clickable { draft.put("color", a).put("color2", b); changed() })
                }
            }
        }
        item { Text("الحقول الافتراضية للسجلات الجديدة (مش بتغيّر القديمة)") }
        items(fields, key = { it.str("id") }) { f ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    OutlinedTextField(f.str("label"), { f.put("label", it); changed() }, Modifier.fillMaxWidth(), singleLine = true)
                    Row {
                        TypePicker(f.str("type")) { f.put("type", it); changed() }
                        TextButton(onClick = { draft.put("fields", fields.filter { it.str("id") != f.str("id") }.toJson()); changed() }) {
                            Text("مسح", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { draft.put("fields", (fields + Defaults.field("حقل جديد", "text")).toJson()); changed() }, Modifier.fillMaxWidth()) {
                Text("+ حقل جديد")
            }
        }
        item {
            Button(onClick = {
                if (draft.str("name").isBlank()) toast(context, "اكتب اسم القسم")
                else {
                    // Older records without their own fields keep the template they were created with.
                    if (id != null) store.section(id)?.let { old ->
                        store.recordsOf(id).filter { it.optJSONArray("fields").objects().isEmpty() }
                            .forEach { r -> r.put("fields", old.optJSONArray("fields").objects().map { it.copy() }.toJson()) }
                    }
                    store.putSection(draft)
                    nav.forceBack()
                }
            }, Modifier.fillMaxWidth()) { Text("حفظ") }
        }
        if (id != null) item {
            TextButton(onClick = { deleting = true }) { Text("امسح القسم كله", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (deleting && id != null) Confirm("مسح القسم", "القسم وكل السجلات اللي فيه (${store.recordsOf(id).size}) هيتمسحوا.", "امسح", { deleting = false }) {
        store.deleteSection(id)
        nav.home()
    }
}

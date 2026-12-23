package com.abdo.myaccounts

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }

fun List<Any>.toJson(): JSONArray = JSONArray().also { a -> forEach { a.put(it) } }

fun JSONObject.copy(): JSONObject = JSONObject(toString())

/** optString that treats JSON null as empty. */
fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

fun newId(prefix: String) = prefix + "_" + UUID.randomUUID().toString().replace("-", "").take(12)

const val MEDIA = "ma-media:"

/** AES-GCM with a key that never leaves the Android Keystore. */
object Crypto {
    private const val ALIAS = "myaccounts-data"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return gen.generateKey()
    }

    fun write(file: File, data: ByteArray) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val tmp = File(file.path + ".tmp")
        tmp.outputStream().use {
            it.write(c.iv.size)
            it.write(c.iv)
            it.write(c.doFinal(data))
            it.fd.sync()
        }
        if (!tmp.renameTo(file)) error("rename failed")
    }

    fun read(file: File): ByteArray {
        val all = file.readBytes()
        val n = all[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 1, n))
        return c.doFinal(all, 1 + n, all.size - 1 - n)
    }
}

/**
 * The whole state is kept as the same JSON the old app used, so a backup from
 * the old app loses nothing: unknown keys are carried along untouched.
 */
class Store(context: Context) {
    private val dir = context.filesDir
    private val stateFile = File(dir, "state.bin")
    private val backupFile = File(dir, "state.bak")
    private val mediaDir = File(dir, "media").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    var revision by mutableStateOf(0)
        private set
    var loadProblem: String? = null
        private set
    var state: JSONObject = load()
        private set

    private fun load(): JSONObject {
        for (f in listOf(stateFile, backupFile)) {
            if (!f.exists()) continue
            try {
                val o = JSONObject(String(Crypto.read(f)))
                if (f == backupFile) loadProblem = "الملف الأساسي كان تالف، فاتحمّلت آخر نسخة احتياطية."
                return o
            } catch (e: Exception) {
                loadProblem = "تعذّر قراءة البيانات المحفوظة."
                f.copyTo(File(dir, f.name + ".corrupt"), overwrite = true)
            }
        }
        return Defaults.state()
    }

    fun save() {
        if (stateFile.exists()) stateFile.copyTo(backupFile, overwrite = true)
        Crypto.write(stateFile, state.toString().toByteArray())
        revision++
    }

    val sections: List<JSONObject> get() = state.optJSONArray("sections").objects()
    val records: List<JSONObject> get() = state.optJSONArray("records").objects()
    val settings: JSONObject
        get() = state.optJSONObject("settings") ?: JSONObject().also { state.put("settings", it) }

    fun section(id: String) = sections.firstOrNull { it.str("id") == id }
    fun record(id: String) = records.firstOrNull { it.str("id") == id }
    fun recordsOf(sectionId: String) = records.filter { it.str("sectionId") == sectionId }

    /** A record's own field list; old records without one borrow the section template. */
    fun fieldsOf(section: JSONObject, record: JSONObject): List<JSONObject> {
        val own = record.optJSONArray("fields").objects()
        return own.ifEmpty { section.optJSONArray("fields").objects() }
    }

    private fun replace(key: String, list: List<JSONObject>) {
        state.put(key, list.toJson())
        save()
    }

    fun putRecord(r: JSONObject) {
        val list = records.toMutableList()
        val i = list.indexOfFirst { it.str("id") == r.str("id") }
        if (i >= 0) list[i] = r else list.add(r)
        replace("records", list)
    }

    fun deleteRecord(id: String) = replace("records", records.filter { it.str("id") != id })

    fun putSection(s: JSONObject) {
        val list = sections.toMutableList()
        val i = list.indexOfFirst { it.str("id") == s.str("id") }
        if (i >= 0) list[i] = s else list.add(s)
        replace("sections", list)
    }

    fun deleteSection(id: String) {
        state.put("records", records.filter { it.str("sectionId") != id }.toJson())
        replace("sections", sections.filter { it.str("id") != id })
    }

    fun setSetting(key: String, value: Any) {
        settings.put(key, value)
        save()
    }

    // ---- media ----

    private fun mediaFile(key: String) = File(mediaDir, key.filter { it.isLetterOrDigit() || it == '_' || it == '-' })

    fun addMedia(bytes: ByteArray): String {
        val key = newId("m")
        Crypto.write(mediaFile(key), bytes)
        return MEDIA + key
    }

    /** Accepts a ma-media: reference or a legacy data: URL. */
    fun mediaBytes(ref: String): ByteArray? = try {
        when {
            ref.startsWith(MEDIA) -> mediaFile(ref.removePrefix(MEDIA)).takeIf { it.exists() }?.let { Crypto.read(it) }
            ref.startsWith("data:") -> Base64.decode(ref.substringAfter(','), Base64.DEFAULT)
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    private fun mediaRefs(v: Any?, out: MutableSet<String>) {
        when (v) {
            is String -> if (v.startsWith(MEDIA)) out.add(v)
            is JSONArray -> for (i in 0 until v.length()) mediaRefs(v.opt(i), out)
            is JSONObject -> v.keys().forEach { mediaRefs(v.opt(it), out) }
        }
    }

    // ---- backup ----

    /** Same JSON layout as the old app's full backup. Images are streamed one at a time. */
    fun export(out: OutputStream) {
        val w = out.bufferedWriter()
        val body = state.copy().apply { remove("_media") }.toString()
        w.write(body.dropLast(1))
        w.write(",\"_media\":{")
        val refs = mutableSetOf<String>().also { mediaRefs(state, it) }
        var first = true
        for (ref in refs) {
            val bytes = mediaBytes(ref) ?: continue
            if (!first) w.write(",")
            first = false
            val mime = mimeOf(bytes)
            w.write(JSONObject.quote(ref.removePrefix(MEDIA)))
            w.write(":{\"n\":\"image\",\"m\":\"$mime\",\"d\":\"data:$mime;base64,")
            w.write(Base64.encodeToString(bytes, Base64.NO_WRAP))
            w.write("\"}")
        }
        w.write("}}")
        w.flush()
    }

    class Parsed(val state: JSONObject, val media: JSONObject?) {
        val sectionCount get() = state.optJSONArray("sections")?.length() ?: 0
        val recordCount get() = state.optJSONArray("records")?.length() ?: 0
    }

    /** Reads a backup file or pasted code: plain JSON, or Z1. + base64url(gzip(JSON)). */
    fun parseBackup(text: String): Parsed? = try {
        var t = text.trim().removePrefix("\uFEFF")
        if (t.startsWith("Z1.")) {
            val gz = Base64.decode(t.substring(3).filterNot { it.isWhitespace() }, Base64.URL_SAFE)
            t = GZIPInputStream(ByteArrayInputStream(gz)).bufferedReader().readText()
        }
        val o = JSONObject(t)
        val media = o.optJSONObject("_media")
        o.remove("_media")
        if (o.optJSONArray("sections").objects().isEmpty() || o.optJSONObject("settings") == null) null
        else {
            if (o.optJSONArray("records") == null) o.put("records", JSONArray())
            Parsed(o, media)
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    /** Returns how many images the backup referenced but could not be restored. */
    fun restore(p: Parsed): Int {
        p.media?.let { m ->
            m.keys().forEach { k ->
                val d = m.optJSONObject(k)?.str("d").orEmpty()
                if (d.startsWith("data:")) Crypto.write(mediaFile(k), Base64.decode(d.substringAfter(','), Base64.DEFAULT))
            }
        }
        if (stateFile.exists()) stateFile.copyTo(File(dir, "before-restore.bin"), overwrite = true)
        state = p.state
        save()
        val refs = mutableSetOf<String>().also { mediaRefs(state, it) }
        return refs.count { !mediaFile(it.removePrefix(MEDIA)).exists() }
    }

    // ---- app lock ----

    val hasPin: Boolean get() = prefs.contains("pinHash")

    private fun hash(pin: String, salt: ByteArray): String = Base64.encodeToString(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded,
        Base64.NO_WRAP
    )

    fun setPin(pin: String?) {
        if (pin == null) {
            prefs.edit().remove("pinHash").remove("pinSalt").apply()
        } else {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            prefs.edit().putString("pinSalt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("pinHash", hash(pin, salt)).apply()
        }
        revision++
    }

    fun checkPin(pin: String): Boolean =
        hash(pin, Base64.decode(prefs.getString("pinSalt", ""), Base64.NO_WRAP)) == prefs.getString("pinHash", "")
}

fun mimeOf(b: ByteArray): String = when {
    b.size > 3 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() -> "image/png"
    b.size > 12 && b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() -> "image/webp"
    b.size > 3 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() -> "image/gif"
    else -> "image/jpeg"
}

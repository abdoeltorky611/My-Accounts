package com.abdo.myaccounts

import org.json.JSONArray
import org.json.JSONObject

/** Starter content, matching the old app's six sections. */
object Defaults {
    fun field(label: String, type: String, multi: Boolean = false): JSONObject =
        JSONObject().put("id", newId("f")).put("label", label).put("type", type).put("multi", multi)

    private fun section(
        name: String, en: String, kind: String, color: String, color2: String, glyph: String,
        vararg fields: Pair<String, String>
    ): JSONObject = JSONObject()
        .put("id", newId("s")).put("name", name).put("en", en).put("kind", kind)
        .put("color", color).put("color2", color2).put("glyph", glyph)
        .put("folders", JSONArray())
        .put("fields", fields.map { field(it.first, it.second, it.second == "image" && it.first.startsWith("ش")) }.toJson())

    fun state(): JSONObject = JSONObject()
        .put(
            "sections", listOf(
                section("البنوك", "Banking", "normal", "#8b5cf6", "#4a2fd0", "bank",
                    "رقم الكارت" to "cardnum", "تاريخ الانتهاء" to "expiry", "كلمة السر (الرقم الثلاثي)" to "cvv",
                    "رقم المكينة (الرقم الرباعي)" to "cardpin", "الإيميل" to "email", "اسم المستخدم" to "username",
                    "كلمة سر التطبيق" to "apppass", "ملاحظات" to "long"),
                section("الإيميلات", "Emails", "emails", "#22b8f0", "#1f7ad0", "mail",
                    "الباسورد" to "masked", "إيميل الاسترجاع" to "text", "التليفون" to "phone", "ملاحظات" to "long"),
                section("السوشيال والأبس", "Social & apps", "normal", "#ff5c8a", "#c9328c", "apps",
                    "اليوزر" to "text", "الباسورد" to "masked", "الإيميل" to "text", "التليفون" to "phone", "ملاحظات" to "long"),
                section("فلوس مستحقة", "Money owed", "due", "#ff9f43", "#e0662a", "coins",
                    "المبلغ" to "number", "السبب" to "text", "تاريخ الاستحقاق" to "date", "ملاحظات" to "long"),
                section("الهوية", "ID & papers", "id", "#22c55e", "#0f8a45", "id",
                    "البطاقة وش" to "image", "البطاقة ضهر" to "image", "شهادات الميلاد" to "image", "ملاحظات" to "long"),
                section("الاشتراكات", "Subscriptions", "subscriptions", "#4a7cff", "#2a3fc0", "repeat",
                    "المبلغ" to "number", "العملة" to "text", "التجديد" to "date", "الدورة" to "text", "ملاحظات" to "long")
            ).toJson()
        )
        .put("records", JSONArray())
        .put("settings", JSONObject().put("mode", "light").put("confirmDelete", true))
}

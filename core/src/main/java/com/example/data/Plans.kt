package com.example.data

import android.content.Context

/** باقات Pro. غيّر الأسعار والمميزات من هنا، وحدود العيلة والأرقام كمان في supabase/plans.sql. */
enum class Plan(val id: String, val title: String, val price: Int, val family: Int, val list: Int, val autoReject: Boolean) {
    BASIC("basic", "الأساسية", 49, 2, 50, false),
    FAMILY("family", "العيلة", 99, 5, 200, true),
    MAX("max", "الشاملة", 199, 20, 500, true);

    fun features() = listOf("تحليل AI للمكالمة", "لحد $family من العيلة", "آخر $list رقم متبلّغ عنه") +
        if (autoReject) listOf("رفض تلقائي للأرقام المتبلّغ عنها") else emptyList()

    companion object {
        /** null = مفيش اشتراك. كود "pro" القديم = الشاملة. */
        fun current(c: Context): Plan? {
            if (!Edition.isPro(c)) return null
            val id = Activation.plan(c) ?: return null
            return if (id == "pro") MAX else entries.firstOrNull { it.id == id }
        }
    }
}

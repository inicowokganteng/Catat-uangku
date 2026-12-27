package com.example.data.export

import com.example.data.local.AiAuditReportEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtInstallmentEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.MonthlyBalanceEntity
import com.example.data.local.RecurringTransactionEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.repository.FullDatabaseSnapshot
import org.json.JSONArray
import org.json.JSONObject

data class UserProfileBackup(
    val displayName: String,
    val avatarKey: String,
    val customAvatarBase64: String? = null,
    val themePreference: String? = null,
    val visualStyle: String? = null,
)

data class JsonBackupPreview(
    val exportedAtMillis: Long,
    val appVersion: Int,
    val snapshot: FullDatabaseSnapshot,
    val profile: UserProfileBackup? = null,
)

object JsonBackupManager {
    private const val SCHEMA_VERSION = 2

    fun serialize(
        snapshot: FullDatabaseSnapshot,
        exportedAtMillis: Long = System.currentTimeMillis(),
        profile: UserProfileBackup? = null,
    ): String {
        val root = JSONObject()
        root.put("app", "Catat Uangku")
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("exportedAtMillis", exportedAtMillis)

        if (profile != null) {
            root.put(
                "userProfile",
                JSONObject().apply {
                    put("displayName", profile.displayName)
                    put("avatarKey", profile.avatarKey)
                    put("customAvatarBase64", profile.customAvatarBase64 ?: JSONObject.NULL)
                    put("themePreference", profile.themePreference ?: JSONObject.NULL)
                    put("visualStyle", profile.visualStyle ?: JSONObject.NULL)
                },
            )
        }

        root.put(
            "categories",
            JSONArray().apply {
                snapshot.categories.forEach { c ->
                    put(
                        JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("type", c.type)
                            put("iconKey", c.iconKey)
                            put("colorKey", c.colorKey)
                            put("isDefault", c.isDefault)
                            put("isActive", c.isActive)
                            put("createdAt", c.createdAt)
                            put("updatedAt", c.updatedAt)
                        },
                    )
                }
            },
        )

        root.put(
            "transactions",
            JSONArray().apply {
                snapshot.transactions.forEach { t ->
                    put(
                        JSONObject().apply {
                            put("id", t.id)
                            put("type", t.type)
                            put("amount", t.amount)
                            put("categoryId", t.categoryId ?: JSONObject.NULL)
                            put("categoryNameSnapshot", t.categoryNameSnapshot)
                            put("dateMillis", t.dateMillis)
                            put("periodKey", t.periodKey)
                            put("description", t.description)
                            put("notes", t.notes)
                            put("attachmentUri", t.attachmentUri ?: JSONObject.NULL)
                            put("inputMethod", t.inputMethod)
                            put("createdAt", t.createdAt)
                            put("updatedAt", t.updatedAt)
                            put("deletedAt", t.deletedAt ?: JSONObject.NULL)
                            put("isTestData", t.isTestData)
                        },
                    )
                }
            },
        )

        root.put(
            "monthlyBalances",
            JSONArray().apply {
                snapshot.monthlyBalances.forEach { m ->
                    put(
                        JSONObject().apply {
                            put("period", m.period)
                            put("month", m.month)
                            put("year", m.year)
                            put("openingBalance", m.openingBalance)
                            put("openingBalanceSource", m.openingBalanceSource)
                            put("updatedAt", m.updatedAt)
                        },
                    )
                }
            },
        )

        root.put(
            "budgets",
            JSONArray().apply {
                snapshot.budgets.forEach { b ->
                    put(
                        JSONObject().apply {
                            put("id", b.id)
                            put("period", b.period)
                            put("categoryId", b.categoryId ?: JSONObject.NULL)
                            put("categoryNameSnapshot", b.categoryNameSnapshot)
                            put("limitAmount", b.limitAmount)
                            put("isActive", b.isActive)
                            put("createdAt", b.createdAt)
                            put("updatedAt", b.updatedAt)
                        },
                    )
                }
            },
        )

        root.put(
            "savingsGoals",
            JSONArray().apply {
                snapshot.savingsGoals.forEach { g ->
                    put(
                        JSONObject().apply {
                            put("id", g.id)
                            put("name", g.name)
                            put("targetAmount", g.targetAmount)
                            put("currentAmount", g.currentAmount)
                            put("targetDateMillis", g.targetDateMillis ?: JSONObject.NULL)
                            put("isCompleted", g.isCompleted)
                            put("notes", g.notes)
                            put("createdAt", g.createdAt)
                            put("updatedAt", g.updatedAt)
                        },
                    )
                }
            },
        )

        root.put(
            "debts",
            JSONArray().apply {
                snapshot.debts.forEach { d ->
                    put(
                        JSONObject().apply {
                            put("id", d.id)
                            put("type", d.type)
                            put("counterpartyName", d.counterpartyName)
                            put("principalAmount", d.principalAmount)
                            put("recordDateMillis", d.recordDateMillis)
                            put("dueDateMillis", d.dueDateMillis ?: JSONObject.NULL)
                            put("notes", d.notes)
                            put("isSettled", d.isSettled)
                            put("createdAt", d.createdAt)
                            put("updatedAt", d.updatedAt)
                        },
                    )
                }
            },
        )

        root.put(
            "debtInstallments",
            JSONArray().apply {
                snapshot.debtInstallments.forEach { i ->
                    put(
                        JSONObject().apply {
                            put("id", i.id)
                            put("debtId", i.debtId)
                            put("amount", i.amount)
                            put("paidDateMillis", i.paidDateMillis)
                            put("notes", i.notes)
                            put("createdAt", i.createdAt)
                        },
                    )
                }
            },
        )

        root.put(
            "recurring",
            JSONArray().apply {
                snapshot.recurring.forEach { r ->
                    put(
                        JSONObject().apply {
                            put("id", r.id)
                            put("type", r.type)
                            put("amount", r.amount)
                            put("categoryId", r.categoryId ?: JSONObject.NULL)
                            put("categoryNameSnapshot", r.categoryNameSnapshot)
                            put("description", r.description)
                            put("notes", r.notes)
                            put("frequency", r.frequency)
                            put("nextDueDateMillis", r.nextDueDateMillis)
                            put("endDateMillis", r.endDateMillis ?: JSONObject.NULL)
                            put("status", r.status)
                            put("lastConfirmedDateMillis", r.lastConfirmedDateMillis ?: JSONObject.NULL)
                            put("reminderEnabled", r.reminderEnabled)
                            put("createdAt", r.createdAt)
                            put("updatedAt", r.updatedAt)
                        },
                    )
                }
            },
        )

        root.put(
            "aiAuditReports",
            JSONArray().apply {
                snapshot.aiAuditReports.forEach { report ->
                    put(
                        JSONObject().apply {
                            put("periodKey", report.periodKey)
                            put("reportMarkdown", report.reportMarkdown)
                            put("modelUsed", report.modelUsed)
                            put("dataFingerprint", report.dataFingerprint)
                            put("generatedAt", report.generatedAt)
                        },
                    )
                }
            },
        )

        return root.toString(2)
    }

    fun parse(jsonString: String): JsonBackupPreview {
        val root = JSONObject(jsonString)
        val version = root.optInt("schemaVersion", 1)
        val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())

        val categories = root.optJSONArray("categories").toList { o ->
            CategoryEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                type = o.getString("type"),
                iconKey = o.optString("iconKey", "category"),
                colorKey = o.optString("colorKey", "blue"),
                isDefault = o.optBoolean("isDefault", false),
                isActive = o.optBoolean("isActive", true),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val transactions = root.optJSONArray("transactions").toList { o ->
            TransactionEntity(
                id = o.getString("id"),
                type = o.getString("type"),
                amount = o.getLong("amount"),
                categoryId = o.optNullableString("categoryId"),
                categoryNameSnapshot = o.getString("categoryNameSnapshot"),
                dateMillis = o.getLong("dateMillis"),
                periodKey = o.getString("periodKey"),
                description = o.getString("description"),
                notes = o.optString("notes", ""),
                attachmentUri = o.optNullableString("attachmentUri"),
                inputMethod = o.optString("inputMethod", "MANUAL"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                deletedAt = o.optNullableLong("deletedAt"),
                isTestData = o.optBoolean("isTestData", false),
            )
        }

        val monthlyBalances = root.optJSONArray("monthlyBalances").toList { o ->
            MonthlyBalanceEntity(
                period = o.getString("period"),
                month = o.getInt("month"),
                year = o.getInt("year"),
                openingBalance = o.getLong("openingBalance"),
                openingBalanceSource = o.optString("openingBalanceSource", "MANUAL"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val budgets = root.optJSONArray("budgets").toList { o ->
            BudgetEntity(
                id = o.getString("id"),
                period = o.getString("period"),
                categoryId = o.optNullableString("categoryId"),
                categoryNameSnapshot = o.optString("categoryNameSnapshot", "Total Pengeluaran Bulanan"),
                limitAmount = o.getLong("limitAmount"),
                isActive = o.optBoolean("isActive", true),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val goals = root.optJSONArray("savingsGoals").toList { o ->
            SavingsGoalEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                targetAmount = o.getLong("targetAmount"),
                currentAmount = o.optLong("currentAmount", 0L),
                targetDateMillis = o.optNullableLong("targetDateMillis"),
                isCompleted = o.optBoolean("isCompleted", false),
                notes = o.optString("notes", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val debts = root.optJSONArray("debts").toList { o ->
            DebtReceivableEntity(
                id = o.getString("id"),
                type = o.getString("type"),
                counterpartyName = o.getString("counterpartyName"),
                principalAmount = o.getLong("principalAmount"),
                recordDateMillis = o.getLong("recordDateMillis"),
                dueDateMillis = o.optNullableLong("dueDateMillis"),
                notes = o.optString("notes", ""),
                isSettled = o.optBoolean("isSettled", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val installments = root.optJSONArray("debtInstallments").toList { o ->
            DebtInstallmentEntity(
                id = o.getString("id"),
                debtId = o.getString("debtId"),
                amount = o.getLong("amount"),
                paidDateMillis = o.getLong("paidDateMillis"),
                notes = o.optString("notes", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val recurring = root.optJSONArray("recurring").toList { o ->
            RecurringTransactionEntity(
                id = o.getString("id"),
                type = o.getString("type"),
                amount = o.getLong("amount"),
                categoryId = o.optNullableString("categoryId"),
                categoryNameSnapshot = o.getString("categoryNameSnapshot"),
                description = o.getString("description"),
                notes = o.optString("notes", ""),
                frequency = o.optString("frequency", "MONTHLY"),
                nextDueDateMillis = o.getLong("nextDueDateMillis"),
                endDateMillis = o.optNullableLong("endDateMillis"),
                status = o.optString("status", "ACTIVE"),
                lastConfirmedDateMillis = o.optNullableLong("lastConfirmedDateMillis"),
                reminderEnabled = o.optBoolean("reminderEnabled", true),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }

        val aiAuditReports = root.optJSONArray("aiAuditReports").toList { o ->
            AiAuditReportEntity(
                periodKey = o.getString("periodKey"),
                reportMarkdown = o.getString("reportMarkdown"),
                modelUsed = o.optString("modelUsed", ""),
                dataFingerprint = o.optString("dataFingerprint", ""),
                generatedAt = o.optLong("generatedAt", System.currentTimeMillis()),
            )
        }

        val profileObj = root.optJSONObject("userProfile")
        val profile = profileObj?.let { p ->
            val displayName = p.optString("displayName", "Pengguna").trim().ifBlank { "Pengguna" }
            val avatarKey = p.optString("avatarKey", "anime_portrait").trim().ifBlank { "anime_portrait" }
            UserProfileBackup(
                displayName = displayName,
                avatarKey = avatarKey,
                customAvatarBase64 = p.optNullableString("customAvatarBase64"),
                themePreference = p.optNullableString("themePreference"),
                visualStyle = p.optNullableString("visualStyle"),
            )
        }

        return JsonBackupPreview(
            exportedAtMillis = exportedAt,
            appVersion = version,
            snapshot = FullDatabaseSnapshot(
                categories = categories,
                transactions = transactions,
                monthlyBalances = monthlyBalances,
                budgets = budgets,
                savingsGoals = goals,
                debts = debts,
                debtInstallments = installments,
                recurring = recurring,
                aiAuditReports = aiAuditReports,
            ),
            profile = profile,
        )
    }

    private fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).map { mapper(getJSONObject(it)) }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (isNull(key)) null else optLong(key)
}

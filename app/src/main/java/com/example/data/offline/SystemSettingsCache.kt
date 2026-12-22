package com.example.data.offline

import android.content.Context
import androidx.core.content.edit
import com.example.data.model.SystemSettings

/**
 * Durable on-device backup for core workspace settings (Gibi Gubae Vision, Mission,
 * Objectives, Plan, and General Assembly Approved Budget).
 *
 * Stored in app SharedPreferences so values survive in-place APK updates, display instantly
 * on cold launch / offline, and are never wiped by default empty SystemSettings() snapshots.
 */
object SystemSettingsCache {
    private const val PREFS_NAME = "wku_audit_permanent_settings_cache"

    private const val KEY_HAS_SAVED_ONCE = "has_saved_once"
    private const val KEY_FISCAL_YEAR = "fiscal_year"
    private const val KEY_LEADER_TITLE = "leader_title"
    private const val KEY_LEADER_NAME = "leader_name"
    private const val KEY_GA_BUDGET = "ga_approved_budget_bits"
    private const val KEY_HAS_GA_BUDGET = "has_ga_approved_budget"
    private const val KEY_GA_MINUTES_REF = "ga_minutes_ref"
    private const val KEY_TOTAL_PLAN_POINTS = "total_plan_points_bits"
    private const val KEY_BREAD_TIERS = "bread_price_tiers"
    private const val KEY_VISION = "gibi_gubae_vision"
    private const val KEY_MISSION = "gibi_gubae_mission"
    private const val KEY_OBJECTIVES = "gibi_gubae_objectives"
    private const val KEY_PLAN = "gibi_gubae_plan"
    private const val KEY_GITHUB_REPO = "github_update_repo"
    private const val KEY_OPEN_DAY = "monthly_plan_open_day"
    private const val KEY_DEADLINE_DAY = "monthly_plan_deadline_day"
    private const val KEY_WINDOW_ENABLED = "monthly_plan_window_enabled"
    private const val KEY_FORCE_CLOSED = "monthly_plan_force_closed"

    fun load(context: Context): SystemSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_HAS_SAVED_ONCE, false)) {
            return SystemSettings()
        }
        val budget = if (prefs.getBoolean(KEY_HAS_GA_BUDGET, false)) {
            java.lang.Double.longBitsToDouble(prefs.getLong(KEY_GA_BUDGET, 0L)).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val points = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_TOTAL_PLAN_POINTS, java.lang.Double.doubleToRawLongBits(100.0))
        ).coerceAtLeast(0.0)

        return SystemSettings(
            fiscalYear = prefs.getString(KEY_FISCAL_YEAR, "2019 ዓ.ም").orEmpty().ifBlank { "2019 ዓ.ም" },
            leaderTitle = prefs.getString(KEY_LEADER_TITLE, "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ").orEmpty()
                .ifBlank { "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ" },
            leaderNamePlaceholder = prefs.getString(KEY_LEADER_NAME, "[Editable Leader Name]").orEmpty(),
            gaApprovedBudget = budget,
            gaMinutesRef = prefs.getString(KEY_GA_MINUTES_REF, "").orEmpty(),
            totalPlanPointsTarget = points,
            breadPriceTiers = prefs.getString(KEY_BREAD_TIERS, "9,10,11,12,15").orEmpty()
                .ifBlank { "9,10,11,12,15" },
            gibiGubaeVision = prefs.getString(KEY_VISION, "").orEmpty(),
            gibiGubaeMission = prefs.getString(KEY_MISSION, "").orEmpty(),
            gibiGubaeObjectives = prefs.getString(KEY_OBJECTIVES, "").orEmpty(),
            gibiGubaePlan = prefs.getString(KEY_PLAN, "").orEmpty(),
            githubUpdateRepo = prefs.getString(KEY_GITHUB_REPO, "").orEmpty(),
            monthlyPlanOpenDay = prefs.getLong(KEY_OPEN_DAY, 1L).coerceIn(1L, 30L),
            monthlyPlanDeadlineDay = prefs.getLong(KEY_DEADLINE_DAY, 10L).coerceIn(1L, 30L),
            monthlyPlanWindowEnabled = prefs.getBoolean(KEY_WINDOW_ENABLED, false),
            monthlyPlanForceClosed = prefs.getBoolean(KEY_FORCE_CLOSED, false)
        )
    }

    /**
     * Merges a live Firestore settings snapshot with the local durable backup.
     * - Real non-empty remote values always update the local cache.
     * - If remote unexpectedly comes back blank/zero (e.g., doc missing right after update or offline fallback),
     *   previously saved local values are preserved so the UI never resets or asks the user to re-enter them.
     */
    fun mergeWithRemote(context: Context, remote: SystemSettings, remoteDocExists: Boolean): SystemSettings {
        val local = load(context)
        val effectiveVision = remote.gibiGubaeVision.ifBlank { local.gibiGubaeVision }
        val effectiveMission = remote.gibiGubaeMission.ifBlank { local.gibiGubaeMission }
        val effectiveObjectives = remote.gibiGubaeObjectives.ifBlank { local.gibiGubaeObjectives }
        val effectivePlan = remote.gibiGubaePlan.ifBlank { local.gibiGubaePlan }
        val effectiveBudget = if (remote.gaApprovedBudget > 0.0) remote.gaApprovedBudget else local.gaApprovedBudget
        val effectiveMinutes = remote.gaMinutesRef.ifBlank { local.gaMinutesRef }

        val merged = if (remoteDocExists) {
            remote.copy(
                gibiGubaeVision = effectiveVision,
                gibiGubaeMission = effectiveMission,
                gibiGubaeObjectives = effectiveObjectives,
                gibiGubaePlan = effectivePlan,
                gaApprovedBudget = effectiveBudget,
                gaMinutesRef = effectiveMinutes,
                githubUpdateRepo = remote.githubUpdateRepo.ifBlank { local.githubUpdateRepo }
            )
        } else {
            local
        }

        if (remoteDocExists) {
            saveFull(context, merged)
        }
        return merged
    }

    fun saveFull(context: Context, settings: SystemSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_HAS_SAVED_ONCE, true)
            putString(KEY_FISCAL_YEAR, settings.fiscalYear)
            putString(KEY_LEADER_TITLE, settings.leaderTitle)
            putString(KEY_LEADER_NAME, settings.leaderNamePlaceholder)
            putBoolean(KEY_HAS_GA_BUDGET, true)
            putLong(KEY_GA_BUDGET, java.lang.Double.doubleToRawLongBits(settings.gaApprovedBudget.coerceAtLeast(0.0)))
            putString(KEY_GA_MINUTES_REF, settings.gaMinutesRef)
            putLong(
                KEY_TOTAL_PLAN_POINTS,
                java.lang.Double.doubleToRawLongBits(settings.totalPlanPointsTarget.coerceAtLeast(0.0))
            )
            putString(KEY_BREAD_TIERS, settings.breadPriceTiers)
            putString(KEY_VISION, settings.gibiGubaeVision)
            putString(KEY_MISSION, settings.gibiGubaeMission)
            putString(KEY_OBJECTIVES, settings.gibiGubaeObjectives)
            putString(KEY_PLAN, settings.gibiGubaePlan)
            putString(KEY_GITHUB_REPO, settings.githubUpdateRepo)
            putLong(KEY_OPEN_DAY, settings.monthlyPlanOpenDay.coerceIn(1L, 30L))
            putLong(KEY_DEADLINE_DAY, settings.monthlyPlanDeadlineDay.coerceIn(1L, 30L))
            putBoolean(KEY_WINDOW_ENABLED, settings.monthlyPlanWindowEnabled)
            putBoolean(KEY_FORCE_CLOSED, settings.monthlyPlanForceClosed)
        }
    }

    fun saveMissionVisionPlan(
        context: Context,
        vision: String,
        mission: String,
        objectives: String,
        plan: String
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_HAS_SAVED_ONCE, true)
            putString(KEY_VISION, vision.trim())
            putString(KEY_MISSION, mission.trim())
            putString(KEY_OBJECTIVES, objectives.trim())
            putString(KEY_PLAN, plan.trim())
        }
    }

    fun saveGaBudget(context: Context, amount: Double, minutesRef: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_HAS_SAVED_ONCE, true)
            putBoolean(KEY_HAS_GA_BUDGET, true)
            putLong(KEY_GA_BUDGET, java.lang.Double.doubleToRawLongBits(amount.coerceAtLeast(0.0)))
            putString(KEY_GA_MINUTES_REF, minutesRef.trim())
        }
    }

    fun saveOwnerDefaults(context: Context, githubRepo: String?, leaderName: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_HAS_SAVED_ONCE, true)
            if (!githubRepo.isNullOrBlank()) putString(KEY_GITHUB_REPO, githubRepo.trim())
            if (!leaderName.isNullOrBlank()) putString(KEY_LEADER_NAME, leaderName.trim())
        }
    }
}

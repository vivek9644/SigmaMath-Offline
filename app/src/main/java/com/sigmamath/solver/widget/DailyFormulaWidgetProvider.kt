package com.sigmamath.solver.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.sigmamath.solver.MainActivity
import com.sigmamath.solver.R
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.repository.FormulaRepository
import com.sigmamath.solver.ui.components.formatMathForPlainText
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/**
 * Home-Screen AppWidget displaying a rotating Daily Math Formula (localized Hindi/English)
 * with 1-tap Next Formula cycling and 1-tap Quick Camera Scan launcher.
 */
class DailyFormulaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val offset = getFormulaOffset(context)
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId, offset)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT_FORMULA) {
            // Verify app-scoped token and throttle rapid bursts to guard the exported AppWidget receiver
            val expectedToken = getOrCreateWidgetToken(context)
            val providedToken = intent.getStringExtra(EXTRA_WIDGET_TOKEN)
            if (providedToken != expectedToken) return

            val now = SystemClock.elapsedRealtime()
            val prev = lastNextClickElapsedMs
            if (prev != Long.MIN_VALUE && now >= prev && now - prev < MIN_CYCLE_INTERVAL_MS) return
            lastNextClickElapsedMs = now

            val nextOffset = incrementFormulaOffset(context)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DailyFormulaWidgetProvider::class.java))
            for (widgetId in ids) {
                updateWidget(context, manager, widgetId, nextOffset)
            }
        }
    }

    companion object {
        const val ACTION_NEXT_FORMULA = "com.sigmamath.solver.widget.ACTION_NEXT_FORMULA"
        internal const val EXTRA_WIDGET_TOKEN = "com.sigmamath.solver.widget.EXTRA_TOKEN"
        private const val WIDGET_PREFS = "sigmamath_daily_formula_widget"
        private const val APP_PREFS = "sigmamath_prefs"
        private const val KEY_OFFSET = "formula_offset"
        private const val KEY_TOKEN = "widget_action_token"
        private const val MIN_CYCLE_INTERVAL_MS = 200L

        @Volatile
        private var lastNextClickElapsedMs: Long = Long.MIN_VALUE

        fun pickDailyFormula(
            epochDay: Long = LocalDate.now().toEpochDay(),
            offset: Int = 0
        ): MathFormula {
            val all = FormulaRepository.formulas
            val safeIndex = (((epochDay + offset) % all.size) + all.size).toInt() % all.size
            return all[safeIndex]
        }

        internal fun resolveWidgetLanguageIsHindi(context: Context): Boolean {
            val prefs = context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
            val savedLang = prefs.getString("app_language", null)
                ?: prefs.getString("pref_language", null)
            return if (!savedLang.isNullOrBlank()) {
                savedLang == "hi"
            } else {
                Locale.getDefault().language.equals("hi", ignoreCase = true)
            }
        }

        internal fun getOrCreateWidgetToken(context: Context): String {
            val sp = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            val existing = sp.getString(KEY_TOKEN, null)
            if (!existing.isNullOrBlank()) return existing
            val created = UUID.randomUUID().toString()
            sp.edit().putString(KEY_TOKEN, created).apply()
            return created
        }

        private fun getFormulaOffset(context: Context): Int =
            context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).getInt(KEY_OFFSET, 0)

        private fun incrementFormulaOffset(context: Context): Int {
            val sp = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            val next = (sp.getInt(KEY_OFFSET, 0) + 1) % FormulaRepository.formulas.size.coerceAtLeast(1)
            sp.edit().putInt(KEY_OFFSET, next).apply()
            return next
        }

        fun resetOffset(context: Context) {
            val sp = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            sp.edit().remove(KEY_OFFSET).apply()
            refreshAllWidgets(context)
        }

        fun refreshAllWidgets(context: Context) {
            try {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(appContext, DailyFormulaWidgetProvider::class.java))
                val offset = getFormulaOffset(appContext)
                for (widgetId in ids) {
                    updateWidget(appContext, manager, widgetId, offset)
                }
            } catch (_: Exception) {}
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            offset: Int = getFormulaOffset(context)
        ) {
            val isHindi = resolveWidgetLanguageIsHindi(context)
            val formula = pickDailyFormula(offset = offset)

            val views = RemoteViews(context.packageName, R.layout.widget_daily_formula)
            views.setTextViewText(
                R.id.widget_badge,
                if (isHindi) "सिग्मा मैथ्स • आज का सूत्र" else "SigmaMath • Daily Formula"
            )
            views.setTextViewText(
                R.id.widget_btn_next,
                if (isHindi) "↻ अगला" else "↻ Next"
            )
            views.setTextViewText(
                R.id.widget_formula_title,
                if (isHindi) formula.titleHi else formula.title
            )
            views.setTextViewText(
                R.id.widget_formula_expr,
                formatMathForPlainText(formula.formula).ifBlank { formula.formula }
            )
            views.setTextViewText(
                R.id.widget_formula_category,
                FormulaRepository.localizedCategory(formula.category, isHindi)
            )
            views.setTextViewText(
                R.id.widget_btn_scan,
                if (isHindi) "📷 स्कैन करें" else "📷 Quick Scan"
            )

            // Tap card -> Open SigmaMath Formulas Tab directly
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "FORMULAS")
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                1001,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            // Tap Scan -> Open Camera Scanner directly
            val scanIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("OPEN_SCANNER", true)
            }
            val scanPending = PendingIntent.getActivity(
                context,
                1002,
                scanIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_scan, scanPending)

            // Tap Next -> Cycle to next formula right on home screen (explicit package + install-scoped token)
            val nextIntent = Intent(context, DailyFormulaWidgetProvider::class.java).apply {
                action = ACTION_NEXT_FORMULA
                setPackage(context.packageName)
                putExtra(EXTRA_WIDGET_TOKEN, getOrCreateWidgetToken(context))
            }
            val nextPending = PendingIntent.getBroadcast(
                context,
                1003,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_next, nextPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

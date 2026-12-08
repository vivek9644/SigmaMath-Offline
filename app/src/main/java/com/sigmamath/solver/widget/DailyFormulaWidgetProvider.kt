package com.sigmamath.solver.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.sigmamath.solver.MainActivity
import com.sigmamath.solver.R
import com.sigmamath.solver.data.local.PreferencesManager
import com.sigmamath.solver.data.model.MathFormula
import com.sigmamath.solver.data.repository.FormulaRepository
import java.time.LocalDate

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
        private const val WIDGET_PREFS = "sigmamath_daily_formula_widget"
        private const val KEY_OFFSET = "formula_offset"

        fun pickDailyFormula(
            epochDay: Long = LocalDate.now().toEpochDay(),
            offset: Int = 0
        ): MathFormula {
            val all = FormulaRepository.formulas
            val safeIndex = (((epochDay + offset) % all.size) + all.size).toInt() % all.size
            return all[safeIndex]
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
            context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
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
            val prefs = PreferencesManager(context).getPreferences()
            val isHindi = prefs.appLanguage == "hi"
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
            views.setTextViewText(R.id.widget_formula_expr, formula.formula)
            views.setTextViewText(
                R.id.widget_formula_category,
                FormulaRepository.localizedCategory(formula.category, isHindi)
            )
            views.setTextViewText(
                R.id.widget_btn_scan,
                if (isHindi) "📷 स्कैन करें" else "📷 Quick Scan"
            )

            // Tap card -> Open SigmaMath Solver
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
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

            // Tap Next -> Cycle to next formula right on home screen
            val nextIntent = Intent(context, DailyFormulaWidgetProvider::class.java).apply {
                action = ACTION_NEXT_FORMULA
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

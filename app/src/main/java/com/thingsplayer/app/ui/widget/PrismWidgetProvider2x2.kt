package com.thingsplayer.app.ui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.thingsplayer.app.ui.service.PlaybackService

class PrismWidgetProvider2x2 : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PrismWidgetManager.restoreState2x2(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            PrismWidgetProvider.ACTION_PLAY_PAUSE, PrismWidgetProvider.ACTION_NEXT, PrismWidgetProvider.ACTION_PREV -> {
                val serviceIntent = Intent(context, PlaybackService::class.java).apply { action = intent.action }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                } catch (e: Exception) {
                    Log.e("PrismWidgetProvider2x2", "Failed to dispatch action ${intent.action}: ${e.message}")
                }
            }
        }
    }
}

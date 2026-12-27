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

class PrismWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PrismWidgetManager.restoreState4x1(appContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREV -> {
                val serviceIntent = Intent(context, PlaybackService::class.java).apply { action = intent.action }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                } catch (e: Exception) {
                    Log.e("PrismWidgetProvider", "Failed to dispatch action ${intent.action}: ${e.message}")
                }
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.thingsplayer.app.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.thingsplayer.app.ACTION_NEXT"
        const val ACTION_PREV = "com.thingsplayer.app.ACTION_PREV"
        const val ACTION_OPEN_PLAYER = "com.thingsplayer.app.OPEN_PLAYER"
    }
}
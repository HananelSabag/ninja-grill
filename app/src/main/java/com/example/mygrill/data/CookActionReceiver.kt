package com.example.mygrill.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The ongoing card's one direct action: skip the warm-up. Stopping opens the app and asks there. */
class CookActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == SKIP) GrillRepository.get(context).skipPreheat()
    }

    companion object {
        const val SKIP = "com.example.mygrill.SKIP"
    }
}

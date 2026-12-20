package app.catpause

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.catpause.infrastructure.UpdateInstaller

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        UpdateInstaller.forApp(context).onResult(intent)
    }
}

package app.lawnchair.smartspace.model

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon

data class SmartspaceAction(
    val id: String,
    val icon: Icon? = null,
    val title: CharSequence,
    val subtitle: CharSequence? = null,
    val contentDescription: CharSequence? = null,
    val pendingIntent: PendingIntent? = null,
    val intent: Intent? = null,
    val onClick: Runnable? = null,
)

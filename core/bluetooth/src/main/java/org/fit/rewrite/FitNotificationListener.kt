package org.fit.rewrite
import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class FitNotificationListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private var lastKey = ""
    private var lastAt = 0L
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName || sbn.isOngoing || sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        main.post {
            if (PhoneAlerts.allowed?.invoke(pkg) != true) return@post
            val extras = sbn.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val value = listOf(title,body).filter { it.isNotBlank() }.joinToString(": ")
            if(value.isBlank()) return@post
            val text=StringBuilder()
            var bytes=0
            val iterator=value.codePoints().iterator()
            while(iterator.hasNext()) {
                val chars=String(Character.toChars(iterator.nextInt()))
                val n=chars.toByteArray(Charsets.UTF_8).size
                if(bytes+n>255) break
                text.append(chars);bytes+=n
            }
            val now=android.os.SystemClock.elapsedRealtime()
            if(sbn.key==lastKey && now-lastAt<5000) return@post
            if(PhoneAlerts.deliver?.invoke(1,text.toString())==true) {lastKey=sbn.key;lastAt=now}
        }
    }
}

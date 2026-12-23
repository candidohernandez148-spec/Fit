package org.fit.rewrite
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
object PhoneIntegrations {
    fun media(context:Context,action:Int) {
        val audio=context.getSystemService(AudioManager::class.java) ?: return
        if(action==5 || action==6) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,if(action==5)AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,0);return
        }
        val key=when(action){0->KeyEvent.KEYCODE_MEDIA_PAUSE;1->KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;2->KeyEvent.KEYCODE_MEDIA_PLAY;3->KeyEvent.KEYCODE_MEDIA_PREVIOUS;4->KeyEvent.KEYCODE_MEDIA_NEXT;else->return}
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP,key))
    }
    fun camera(activity:Activity) {
        runCatching { activity.startActivity(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
    }
}

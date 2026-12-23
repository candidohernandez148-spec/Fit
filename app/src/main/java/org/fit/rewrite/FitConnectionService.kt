package org.fit.rewrite
import android.app.*
import android.content.*
import android.os.*
import android.telephony.TelephonyManager
class FitConnectionService:Service(){
    companion object {
        fun start(c:Context){val i=Intent(c,FitConnectionService::class.java);if(Build.VERSION.SDK_INT>=26)c.startForegroundService(i)else c.startService(i)}
        fun stop(c:Context){c.stopService(Intent(c,FitConnectionService::class.java))}
    }
    private val calls=object:BroadcastReceiver(){override fun onReceive(c:Context?,i:Intent?){
        if(!FitSession.allowCalls||!FitSession.connected)return
        when(i?.getStringExtra(TelephonyManager.EXTRA_STATE)){
            TelephonyManager.EXTRA_STATE_RINGING->FitSession.ensure(this@FitConnectionService).extra(3,intArrayOf(1))
            TelephonyManager.EXTRA_STATE_IDLE,TelephonyManager.EXTRA_STATE_OFFHOOK->FitSession.ensure(this@FitConnectionService).extra(3,intArrayOf(0))
        }
    }}
    override fun onCreate(){super.onCreate();FitSession.ensure(this)
        if(Build.VERSION.SDK_INT>=33)registerReceiver(calls,IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED),Context.RECEIVER_EXPORTED)else registerReceiver(calls,IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
    }
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int {
        if(i?.action=="STOP"){stopSelf();return START_NOT_STICKY}
        val nm=getSystemService(NotificationManager::class.java)
        if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(NotificationChannel("fit_ble","Conexión Fit",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop=PendingIntent.getService(this,1,Intent(this,FitConnectionService::class.java).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder=if(Build.VERSION.SDK_INT>=26)Notification.Builder(this,"fit_ble")else Notification.Builder(this)
        startForeground(41,builder.setSmallIcon(android.R.drawable.stat_sys_data_bluetooth).setContentTitle("Fit · WAT-101").setContentText("Servicio Bluetooth activo").setContentIntent(open).setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Desconectar",stop).build())
        runCatching{FitSession.start(this)}.onFailure{stopSelf()}
        return START_NOT_STICKY
    }
    override fun onBind(i:Intent?)=null
    override fun onDestroy(){runCatching{unregisterReceiver(calls)};FitSession.stop();super.onDestroy()}
}

package org.fit.rewrite
import android.content.Context
import android.os.Handler
import android.os.Looper
object FitSession {
    private lateinit var core:BleConnection
    private lateinit var store:LocalRecords
    lateinit var weather:WeatherSync;private set
    var connected=false;private set
    var onLog:((String)->Unit)?=null
    var onReady:((Boolean)->Unit)?=null
    var onPacket:((ByteArray)->Unit)?=null
    var cameraEvent:((ByteArray)->Unit)?=null
    var allowAlerts=false
    var allowMedia=false
    var allowCalls=false
    var alertPackages="com.whatsapp"
    private val sport=SportAssembler()
    private val routes=RouteCollector()
    private var sportGeneration=0
    private var sportActive=false
    private val main=Handler(Looper.getMainLooper())
    private var wanted=false
    private var backoff=5000L
    private val retry=Runnable {if(wanted&&!connected)runCatching{core.start()}.onFailure{scheduleRetry()}}
    private fun scheduleRetry(){main.removeCallbacks(retry);if(wanted){main.postDelayed(retry,backoff);backoff=(backoff*2).coerceAtMost(60000L)}}
    private val cached=linkedMapOf<Int,ByteArray>()
    fun ensure(context:Context):BleConnection {
        if(::core.isInitialized)return core
        val app=context.applicationContext
        store=LocalRecords(app)
        core=BleConnection(app,{onLog?.invoke(it)},{ready->
            connected=ready
            if(!ready){cached.clear();resetSports();sportActive=false;scheduleRetry()}else{main.removeCallbacks(retry);backoff=5000L;main.postDelayed({if(wanted&&connected)core.control(0,true)},300)}
            onReady?.invoke(ready)
        },{packet->
            val code=packet.firstOrNull()?.toInt()?.and(255)
            if(code==0x95)HistoryPackets.sleep(packet).forEach{StructuredHistory.putSleep(store.writableDatabase,it)}
            if(code==0x9b && sportActive){
                routes.header(packet)
                val sessions=sport.accept(packet)
                if(sessions!=null){
                    sessions.forEach{StructuredHistory.putSport(store.writableDatabase,it)}
                    routes.save(store.writableDatabase,sessions.map{it.start}.toSet())
                    sportActive=false;sportGeneration++
                }
            }
            if(code==0xdd){
                StructuredHistory.putGps(store.writableDatabase,packet,HistoryPackets.gps(packet))
                val next=if(sportActive)routes.accept(packet)?.next else null
                if(next!=null){
                    val gen=sportGeneration
                    main.postDelayed({if(wanted&&connected&&sportActive&&gen==sportGeneration&&routes.active)core.continueGps(next)},500)
                }
            }
            val d=runCatching{NativeCore.describePacket(packet)}.getOrDefault("")
            if(d.isNotEmpty() && code in listOf(0x93,0x95,0x96,0xe1,0xb2,0xb3,0x9b,0xdd) && !d.startsWith("Fin de") && d!="Sin medición disponible") store.add(code?:0,d)
            if(code in listOf(0x83,0x94,0x9f,0x93,0xe1,0xb3,0x98,0xe4,0x02,0x9b,0xdd))cached[(code?:0)*256+(if(code==2)packet.getOrNull(1)?.toInt()?:0 else 0)]=packet.copyOf()
            if(code==0x99 && allowMedia)PhoneIntegrations.media(app,packet.getOrNull(1)?.toInt()?:-1)
            if(code==0xa2)cameraEvent?.invoke(packet)
            onPacket?.invoke(packet)
        })
        weather=WeatherSync(app,core){onLog?.invoke(it)}
        PhoneAlerts.deliver={kind,text->allowAlerts && connected && core.sendMessage(kind,text)}
        PhoneAlerts.allowed={pkg->allowAlerts && connected && pkg in alertPackages.split(",").map{it.trim()}}
        return core
    }
    fun replay(){cached.values.toList().forEach{onPacket?.invoke(it.copyOf())}}
    fun start(context:Context){ensure(context);wanted=true;main.removeCallbacks(retry);core.start();weather.start()}
    fun resetSports(){sport.reset();routes.reset();sportGeneration++;sportActive=true}
    fun cancelSports(){sport.reset();routes.reset();sportGeneration++;sportActive=false}
    fun stop(){wanted=false;main.removeCallbacks(retry);cancelSports();if(::core.isInitialized){weather.stop();core.stop()};allowAlerts=false;allowMedia=false;allowCalls=false}
}

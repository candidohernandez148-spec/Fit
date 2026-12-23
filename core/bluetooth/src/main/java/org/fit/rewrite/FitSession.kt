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
    private var prefs:android.content.SharedPreferences?=null
    var allowMedia=true
        set(value){field=value;prefs?.edit()?.putBoolean("media",value)?.apply()}
    var lastMediaEvent="Sin comandos recibidos";private set
    private var lastMediaAt=0L
    private var lastMediaAction=-1
    private var measurementActive=false
    var measurementKind:Int?=null;private set
    var measurementStatus="Selecciona una medición";private set
    var onMeasurement:((Int?,String)->Unit)?=null
    private var measurementPhase=0 // 0 idle, 1 starting, 2 measuring, 3 stopping
    private var measurementResult=false
    private var stopReason=""
    private var stopDeadline=0L
    private fun measurementState(kind:Int?,message:String){measurementKind=kind;measurementStatus=message;onMeasurement?.invoke(kind,message)}
    private fun finishMeasurement(message:String){
        main.removeCallbacks(measureTimeout);main.removeCallbacks(stopMeasurement)
        measurementPhase=0;measurementActive=false;measurementState(null,message)
    }
    private val measureTimeout=Runnable{if(measurementKind!=null)requestMeasurementStop("Tiempo máximo de medición alcanzado")}
    private val stopMeasurement=object:Runnable{override fun run(){
        val kind=measurementKind?:return
        if(!connected){finishMeasurement("Reloj desconectado");return}
        if(android.os.SystemClock.elapsedRealtime()>=stopDeadline){finishMeasurement("Detención no confirmada; reconectando");core.stop();return}
        if(!core.idle){main.postDelayed(this,200);return}
        if(!core.measure(kind,false)){main.postDelayed(this,400);return}
        main.postDelayed(this,16000)
    }}
    private fun requestMeasurementStop(reason:String){
        if(measurementKind==null||measurementPhase==3)return
        main.removeCallbacks(measureTimeout);measurementPhase=3;stopReason=reason
        measurementState(measurementKind,"$reason · deteniendo sensor…")
        stopDeadline=android.os.SystemClock.elapsedRealtime()+35000
        main.removeCallbacks(stopMeasurement);main.post(stopMeasurement)
    }
    fun measure(kind:Int,start:Boolean){
        if(!start){if(measurementKind==kind)requestMeasurementStop("Medición cancelada");return}
        if(!connected||kind !in 0..2||measurementKind!=null)return
        if(!core.idle){measurementState(null,"Sincronizando; intenta nuevamente al finalizar");return}
        measurementPhase=1;measurementActive=true;measurementResult=false
        measurementState(kind,"Iniciando medición…")
        if(!core.measure(kind,true)){finishMeasurement("No se pudo iniciar; reintenta");return}
        main.removeCallbacks(measureTimeout);main.postDelayed(measureTimeout,60000)
    }
    fun measurementTransportFailed(){
        if(measurementKind==null)return
        if(measurementPhase!=3)requestMeasurementStop("Confirmación no recibida")
    }
    private fun measurementPacket(packet:ByteArray){
        val code=packet.firstOrNull()?.toInt()?.and(255)
        if(code==0xe0&&packet.size>=3){
            val kind=packet[1].toInt();val state=packet[2].toInt()
            if(kind !in 0..2||state !in 0..1)return
            if(measurementKind==kind){
                if(state==0){
                    val message=when(measurementPhase){
                        1->"El reloj no inició la medición; comprueba batería y colocación"
                        3->if(measurementResult)"Medición guardada · sensor detenido" else "$stopReason · sensor detenido"
                        else->"Medición finalizada por el reloj"
                    }
                    finishMeasurement(message)
                }else if(measurementPhase==1){measurementPhase=2;measurementState(kind,"Midiendo…")}
            }
        }
        if(code==0xe1&&measurementPhase in 1..2){
            val kind=measurementKind?:return
            val valid=HealthData.parse(packet).any{when(kind){0->it.pulse!=null;1->it.systolic!=null&&it.diastolic!=null;else->it.oxygen!=null}}
            if(valid){measurementResult=true;requestMeasurementStop("Resultado guardado")}
        }
    }
    private val findStop=Runnable{if(connected)core.control(1,false)}
    fun findWatch(start:Boolean){
        main.removeCallbacks(findStop)
        if(!connected)return
        core.control(1,start)
        if(start)main.postDelayed(findStop,15000)
    }
    private var clockPending=true
    private var clockFormat=1
    private var lastFullSync=0L
    private var fullSync=true
    private val periodic=object:Runnable{override fun run(){if(!wanted)return;if(connected&&!measurementActive)synchronize(android.os.SystemClock.elapsedRealtime()-lastFullSync>=1800000L||lastFullSync==0L);main.postDelayed(this,300000)}}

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
    var syncStatus="Sin sincronizar";private set
    var onSync:((String)->Unit)?=null
    private var initialFailures=0
    private var syncIndex=0
    private var syncRunning=false
    private var syncDate=java.util.Calendar.getInstance()
    private var syncDeadline=0L
    private fun status(value:String){syncStatus=value;onSync?.invoke(value)}
    private val syncStep=object:Runnable{override fun run(){
        if(!wanted||!connected||!syncRunning)return
        if(measurementActive){syncRunning=false;status("Sincronización aplazada durante medición");return}
        if(android.os.SystemClock.elapsedRealtime()>syncDeadline){syncRunning=false;status("Sincronización incompleta");return}
        if(!core.idle){main.postDelayed(this,200);return}
        val y=syncDate.get(java.util.Calendar.YEAR);val m=syncDate.get(java.util.Calendar.MONTH)+1;val d=syncDate.get(java.util.Calendar.DAY_OF_MONTH)
        if(!fullSync&&syncIndex>=5)syncIndex=8
        when(syncIndex++){
            0->if(clockPending){val now=System.currentTimeMillis();clockPending=false;core.control(3,true,now/1000,java.util.TimeZone.getDefault().getOffset(now)/1000,clockFormat,2)}else core.control(0,true)
            1->core.control(0,true)
            2->core.query(0)
            3->if(fullSync)core.query(1)else Unit
            4->core.history(0,y,m,d)
            5->core.history(1,y,m,d)
            6->core.history(2,y,m,d)
            7->core.query(3)
            else->{syncRunning=false;val ok=core.failureCount==initialFailures;if(ok&&fullSync)lastFullSync=android.os.SystemClock.elapsedRealtime();if(ok)prefs?.edit()?.putLong("lastSync",System.currentTimeMillis())?.apply();status((if(ok)"Sincronizado · " else "Sincronización parcial · ")+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date()));if(fullSync)weather.refresh();return}
        }
        main.postDelayed(this,400)
    }}
    fun synchronize(full:Boolean=true){if(!connected||syncRunning||measurementActive)return;fullSync=full||clockPending;initialFailures=core.failureCount;syncIndex=if(clockPending)0 else if(fullSync)1 else 2;syncDate=java.util.Calendar.getInstance();syncRunning=true;syncDeadline=android.os.SystemClock.elapsedRealtime()+150000;status("Sincronizando…");main.removeCallbacks(syncStep);main.post(syncStep)}
    private val cached=linkedMapOf<Int,ByteArray>()
    var alarmValues:List<WatchEvents.Alarm>?=null;private set
    var alarmRevision=0;private set
    var sportEvent="Sin eventos deportivos";private set
    var allowFindPhone=true
        set(value){field=value;prefs?.edit()?.putBoolean("findPhone",value)?.apply();if(!value)WatchEvents.stopPhone()}
    fun setAlarms(values:List<WatchEvents.Alarm>){if(connected&&alarmValues!=null)core.alarms(values)}
    fun ensure(context:Context):BleConnection {
        if(::core.isInitialized)return core
        val app=context.applicationContext
        prefs=app.getSharedPreferences("fit_session",Context.MODE_PRIVATE)
        allowMedia=prefs?.getBoolean("media",true)?:true
        clockFormat=if(android.text.format.DateFormat.is24HourFormat(app))1 else 2
        allowFindPhone=prefs?.getBoolean("findPhone",true)?:true
        store=LocalRecords(app)
        core=BleConnection(app,{onLog?.invoke(it)},{ready->
            connected=ready
            if(!ready){lastFullSync=0L;cached.clear();alarmValues=null;alarmRevision++;WatchEvents.stopPhone();finishMeasurement("Reloj desconectado");main.removeCallbacks(findStop);clockPending=true;cancelSports();main.removeCallbacks(syncStep);syncRunning=false;status("Sin conexión");scheduleRetry()}else{main.removeCallbacks(retry);backoff=5000L;main.postDelayed({if(wanted&&connected)synchronize()},300)}
            onReady?.invoke(ready)
        },{packet->
            val code=packet.firstOrNull()?.toInt()?.and(255)
            DailyHistory.parse(packet)?.let{DailyHistory.put(store.writableDatabase,it)}
            if(code==0xe1||code==0x96)HealthData.parse(packet).forEach{HealthData.put(store.writableDatabase,it)}
            if(code==0x95)HistoryPackets.sleep(packet).forEach{StructuredHistory.putSleep(store.writableDatabase,it)}
            val sportState=WatchEvents.sportState(packet)
            if(sportState!=null){sportEvent="Evento deportivo: estado $sportState";onLog?.invoke(sportEvent)}
            if(code==0x9b && sportActive && sportState==null){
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
            if(sportState==null && d.isNotEmpty() && code in listOf(0x93,0x95,0x96,0xe1,0xb2,0xb3,0x9b,0xdd) && !d.startsWith("Fin de") && d!="Sin medición disponible") store.add(code?:0,d)
            if(sportState==null && code in listOf(0x83,0x94,0x9f,0x93,0xe1,0xb3,0x95,0x96,0x02,0x9b,0xdd))cached[(code?:0)*256+(if(code==2)packet.getOrNull(1)?.toInt()?:0 else 0)]=packet.copyOf()
            measurementPacket(packet)
            if(code==0x99 && packet.size>=2){
                val action=packet[1].toInt() and 255
                if(action in 0..6){
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(action!=lastMediaAction||now-lastMediaAt>=180){
                        lastMediaAction=action;lastMediaAt=now
                        lastMediaEvent=listOf("Pausa","Reproducir/pausar","Reproducir","Anterior","Siguiente","Subir volumen","Bajar volumen")[action]+if(allowMedia)" · recibido" else " · control desactivado"
                        onLog?.invoke("Música: "+lastMediaEvent)
                        if(allowMedia)runCatching{PhoneIntegrations.media(app,action)}.onFailure{onLog?.invoke("Control multimedia rechazado")}
                    }
                }
            }
            WatchEvents.alarms(packet)?.let{alarmValues=it;alarmRevision++}
            if(code==0x02&&packet.size>=2&&packet[1].toInt() in listOf(2,3,4)){
                val key="config_"+packet[1].toInt()
                prefs?.edit()?.putString(key,android.util.Base64.encodeToString(packet,android.util.Base64.NO_WRAP))?.apply()
            }
            if(code==0x53&&packet.size==2&&packet[1].toInt() in 0..1){if(allowFindPhone||packet[1].toInt()==0)WatchEvents.findPhone(app,packet[1].toInt()==1);onLog?.invoke("Buscar teléfono: "+if(packet[1].toInt()==1)"solicitud de inicio" else "detención")}
            if(code==0x0d){val now=System.currentTimeMillis();core.control(3,true,now/1000,java.util.TimeZone.getDefault().getOffset(now)/1000,clockFormat,2)}
            if(code==0x41&&packet.size>=3&&packet[1].toInt()==4&&allowMedia){runCatching{val audio=app.getSystemService(android.media.AudioManager::class.java);audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,(packet[2].toInt() and 255).coerceAtMost(audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)),0)};lastMediaEvent="Volumen absoluto recibido"}
            if(code==0x54&&packet.size==8)onLog?.invoke("Información de Bluetooth clásico recibida (dirección omitida)")
            if(code==0xa2)cameraEvent?.invoke(packet)
            onPacket?.invoke(packet)
        })
        weather=WeatherSync(app,core){onLog?.invoke(it)}
        PhoneAlerts.deliver={kind,text->allowAlerts && connected && core.sendMessage(kind,text)}
        PhoneAlerts.allowed={pkg->allowAlerts && connected && pkg in alertPackages.split(",").map{it.trim()}}
        return core
    }
    fun lastSuccessfulSync():Long=prefs?.getLong("lastSync",0L)?:0L
    fun autoConnectEnabled()=prefs?.getBoolean("autoConnect",true)?:true
    fun replay(){cached.values.toList().forEach{onPacket?.invoke(it.copyOf())}}
    fun start(context:Context){ensure(context);wanted=true;prefs?.edit()?.putBoolean("autoConnect",true)?.apply();main.removeCallbacks(retry);main.removeCallbacks(periodic);main.postDelayed(periodic,300000);core.start();weather.start()}
    fun resetSports(){sport.reset();routes.reset();sportGeneration++;sportActive=true}
    fun cancelSports(){sport.reset();routes.reset();sportGeneration++;sportActive=false}
    fun stop(){WatchEvents.stopPhone();wanted=false;prefs?.edit()?.putBoolean("autoConnect",false)?.apply();main.removeCallbacks(periodic);main.removeCallbacks(retry);main.removeCallbacks(syncStep);syncRunning=false;main.removeCallbacks(findStop);finishMeasurement("Reloj desconectado");cancelSports();if(::core.isInitialized){weather.stop();core.stop()};allowAlerts=false;allowCalls=false}
}

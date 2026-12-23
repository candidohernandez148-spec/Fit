package org.fit.rewrite
import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.math.roundToInt
class WeatherSync(context:Context,private val ble:BleConnection,private val report:(String)->Unit){
    private val prefs=context.getSharedPreferences("weather",Context.MODE_PRIVATE)
    private val main=Handler(Looper.getMainLooper())
    private var running=false
    private var fetching=false
    private var generation=0
    var status="Desactivado";private set
    private val tick=object:Runnable{override fun run(){if(!running)return;fetch();main.postDelayed(this,7200000)}}
    fun configure(lat:Double?,lon:Double?){
        generation++
        if(lat==null||lon==null){prefs.edit().clear().apply();status="Desactivado";return}
        if(!lat.isFinite()||!lon.isFinite()||lat !in -90.0..90.0||lon !in -180.0..180.0)return
        prefs.edit().putString("lat",lat.toString()).putString("lon",lon.toString()).apply()
        if(running){main.removeCallbacks(tick);main.post(tick)}
    }
    fun refresh(){if(running){main.removeCallbacks(tick);main.post(tick)}}
    fun start(){if(running)return;running=true;main.post(tick)}
    fun stop(){running=false;generation++;main.removeCallbacks(tick)}
    private fun code(w:Int)=when(w){0->1;1,2->2;3->0;45,48->12;51,53,55,61,80->8;63,81->7;65,82->6;66,67,77->11;71,85->11;73->10;75,86->9;95->4;96,99->5;else->0}
    private fun fetch(){
        if(fetching||ble.deviceMode !in listOf(0,6))return
        val lat=prefs.getString("lat",null)?.toDoubleOrNull()?:return
        val lon=prefs.getString("lon",null)?.toDoubleOrNull()?:return
        fetching=true;val token=generation
        Thread{
            val result=runCatching {
                val url=URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,relative_humidity_2m,wind_direction_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,uv_index_max&timezone=auto&forecast_days=4")
                val conn=url.openConnection() as HttpsURLConnection;conn.connectTimeout=10000;conn.readTimeout=10000
                try {
                    val json=JSONObject(conn.inputStream.bufferedReader().use{it.readText()})
                    val c=json.getJSONObject("current");val d=json.getJSONObject("daily")
                    val temp=c.getDouble("temperature_2m").roundToInt()
                    val max=d.getJSONArray("temperature_2m_max");val min=d.getJSONArray("temperature_2m_min");val codes=d.getJSONArray("weather_code")
                    val values=mutableListOf(code(c.getInt("weather_code")),temp,maxOf(temp,max.getDouble(0).roundToInt()),minOf(temp,min.getDouble(0).roundToInt()))
                    for(i in 1..3){values.add(code(codes.getInt(i)));values.add(max.getDouble(i).roundToInt());values.add(min.getDouble(i).roundToInt())}
                    val uv=d.getJSONArray("uv_index_max").getDouble(0)
                    values.add(when{uv<3->0;uv<6->1;uv<8->2;uv<10->3;else->4})
                    val dir=((c.getDouble("wind_direction_10m")/45).roundToInt()+8)%8
                    values.add(listOf(4,6,1,5,2,8,3,7)[dir]);values.add(c.getInt("relative_humidity_2m"))
                    values.toIntArray()
                } finally {conn.disconnect()}
            }
            main.post {fetching=false;if(running&&token==generation){
                status=result.fold({if(ble.weather(it))"Clima enviado localmente: ${it[1]} °C" else "Clima disponible; reloj ocupado"},{ "No se pudo consultar clima"})
                report(status)
            }}
        }.start()
    }
}

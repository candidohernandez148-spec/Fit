package org.fit.rewrite
import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Camera
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
@Suppress("DEPRECATION")
class RemoteCameraActivity:ComponentActivity(),SurfaceHolder.Callback {
    private var camera:Camera?=null
    private lateinit var surface:SurfaceView
    private lateinit var status:TextView
    private var active=false
    private var taking=false
    private var lastCapture=0L
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){if(it)open()else status.text="Permiso denegado"}
    override fun onCreate(b:Bundle?){super.onCreate(b)
        val layout=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        status=TextView(this).apply{text="Cámara remota: solo mientras esta pantalla está abierta"}
        surface=SurfaceView(this);surface.holder.addCallback(this)
        layout.addView(status);layout.addView(surface,LinearLayout.LayoutParams(-1,0,1f))
        layout.addView(Button(this).apply{text="Capturar";setOnClickListener{capture()}})
        layout.addView(Button(this).apply{text="Cerrar";setOnClickListener{finish()}})
        setContentView(layout)
    }
    override fun onResume(){super.onResume();active=true;FitSession.cameraEvent={p->when(p.getOrNull(1)?.toInt()?.and(255)){3->capture();162->finish()}}
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.CAMERA)else open()
    }
    override fun surfaceCreated(h:SurfaceHolder){open()}
    override fun surfaceChanged(h:SurfaceHolder,f:Int,w:Int,he:Int){}
    override fun surfaceDestroyed(h:SurfaceHolder){closeCamera()}
    private fun open(){
        if(!active||camera!=null||!surface.holder.surface.isValid||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return
        runCatching{Camera.open().also{camera=it;it.setDisplayOrientation(90);it.setPreviewDisplay(surface.holder);it.startPreview()};FitSession.ensure(this).extra(1,intArrayOf(1));status.text="Cámara lista; pulsa el obturador del reloj"}
            .onFailure{closeCamera();status.text="Cámara no disponible"}
    }
    private fun capture(){
        val c=camera?:return;val now=android.os.SystemClock.elapsedRealtime();if(!active||taking||now-lastCapture<400)return;lastCapture=now;taking=true
        runCatching{c.takePicture(null,null,Camera.PictureCallback{data,cam->
            try{if(data!=null&&active){val dir=File(filesDir,"photos").apply{mkdirs()};val f=File(dir,"fit-${System.currentTimeMillis()}.jpg");f.writeBytes(data);status.text="Foto guardada en Fit: ${f.name}"}}
            catch(e:Exception){status.text="No se pudo guardar la foto"}
            finally{taking=false;if(active&&camera===cam)runCatching{cam.startPreview()}}
        })}.onFailure{taking=false;status.text="No se pudo capturar"}
    }
    private fun closeCamera(){val c=camera;camera=null;taking=false;runCatching{c?.stopPreview()};runCatching{c?.release()}}
    override fun onPause(){active=false;FitSession.cameraEvent=null;closeCamera();if(FitSession.connected)FitSession.ensure(this).extra(1,intArrayOf(0));super.onPause()}
}

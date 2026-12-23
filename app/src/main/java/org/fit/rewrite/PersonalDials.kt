package org.fit.rewrite
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import com.jieli.bmp_convert.BmpConvert
import com.jieli.bmp_convert.ConvertParam
object PersonalDials {
    private const val MAX=524288
    data class Entry(val file:File,val custom:Boolean)
    private fun dir(c:Context,w:Int,h:Int)=File(c.filesDir,"dials/${w}x${h}").apply{mkdirs()}
    fun list(c:Context,w:Int,h:Int)=dir(c,w,h).listFiles()?.filter{it.isFile&&it.extension in listOf("watch","bin")&&it.length() in 1L..MAX.toLong()}?.sortedByDescending{it.lastModified()}?.map{Entry(it,it.extension=="watch")}?:emptyList()
    fun read(e:Entry):ByteArray{require(e.file.length() in 1L..MAX.toLong());return e.file.readBytes()}
    fun save(c:Context,w:Int,h:Int,data:ByteArray,custom:Boolean):Entry {
        require(w in 1..1024&&h in 1..1024&&data.size in 1..MAX)
        val f=File(dir(c,w,h),java.util.UUID.randomUUID().toString()+if(custom)".watch" else ".bin")
        f.writeBytes(data);return Entry(f,custom)
    }
    @Synchronized fun create(c:Context,uri:Uri,w:Int,h:Int):Entry {
        require(w in 1..1024&&h in 1..1024&&w*h<=262144)
        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        c.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,opts)}
        require(opts.outWidth>0&&opts.outHeight>0)
        var sample=1
        while(opts.outWidth/sample>2048||opts.outHeight/sample>2048)sample*=2
        val src=c.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Imagen inválida")
        val bmp=Bitmap.createScaledBitmap(src,w,h,true)
        val tmp=File(c.cacheDir,"jl-"+java.util.UUID.randomUUID()).apply{mkdirs()}
        try{
            val input=File(tmp,"watch.bin");val output=File(tmp,"watch")
            val px=IntArray(w*h);bmp.getPixels(px,0,w,0,0,w,h)
            val bytes=ByteArray(px.size*4)
            for(i in px.indices){val p=px[i];for(j in 0..3)bytes[i*4+j]=(p ushr (8*j)).toByte()}
            input.writeBytes(bytes)
            val result=BmpConvert().bmpConvert_native(5,input.absolutePath,w,h,output.absolutePath,ConvertParam())
            require(result.isConvertSuccess&&output.length() in 1L..MAX.toLong()){"Conversión Jieli rechazada: ${result.result}"}
            return save(c,w,h,output.readBytes(),true)
        }finally{if(bmp!==src)bmp.recycle();src.recycle();tmp.deleteRecursively()}
    }
    fun download(c:Context,address:String,w:Int,h:Int):Entry {
        val url=URL(address);require(url.protocol=="https"&&url.userInfo==null&&url.host.isNotBlank())
        val con=url.openConnection() as HttpsURLConnection
        con.instanceFollowRedirects=false;con.connectTimeout=10000;con.readTimeout=15000
        try{
            require(con.responseCode==200){"HTTP ${con.responseCode}"}
            require(con.contentLengthLong<=MAX)
            val type=con.contentType.orEmpty().lowercase()
            require(!type.startsWith("text/")&&!type.contains("json")&&!type.startsWith("image/")){"Se requiere un archivo binario de esfera"}
            val out=java.io.ByteArrayOutputStream()
            con.inputStream.use{input->val buf=ByteArray(8192);while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<=MAX);out.write(buf,0,n)}}
            return save(c,w,h,out.toByteArray(),false)
        }finally{con.disconnect()}
    }
}
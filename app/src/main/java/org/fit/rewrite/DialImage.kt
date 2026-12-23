package org.fit.rewrite
import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Bitmap
object DialImage {
    fun convert(context:Context,uri:Uri,w:Int,h:Int):ByteArray {
        require(w in 1..1024 && h in 1..1024 && w*h<=262144)
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
        require(bounds.outWidth>0 && bounds.outHeight>0)
        var sample=1
        while(bounds.outWidth/sample>maxOf(w,1024)||bounds.outHeight/sample>maxOf(h,1024))sample*=2
        val original=context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Imagen inválida")
        val scaled=Bitmap.createScaledBitmap(original,w,h,true)
        try{val pixels=IntArray(w*h);scaled.getPixels(pixels,0,w,0,0,w,h);return NativeCore.rgb565(pixels)}
        finally{if(scaled!==original)scaled.recycle();original.recycle()}
    }
}

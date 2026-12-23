package com.jieli.bmp_convert;
public final class BmpConvert {
    static { System.loadLibrary("jl_bmp_convert"); }
    public native ConvertResult bmpConvert_native(int algorithm,String input,int width,int height,String output,ConvertParam param);
}
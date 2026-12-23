package com.jieli.bmp_convert;
public class ConvertResult {
    private int algorithm,bufSize,compressMode,pixelFormat,result;
    public ConvertResult(){}
    public int getAlgorithm(){return algorithm;}
    public int getBufSize(){return bufSize;}
    public int getCompressMode(){return compressMode;}
    public int getPixelFormat(){return pixelFormat;}
    public int getResult(){return result;}
    public boolean isConvertSuccess(){return result>0;}
    public ConvertResult setAlgorithm(int v){algorithm=v;return this;}
    public ConvertResult setBufSize(int v){bufSize=v;return this;}
    public ConvertResult setCompressMode(int v){compressMode=v;return this;}
    public ConvertResult setPixelFormat(int v){pixelFormat=v;return this;}
    public ConvertResult setResult(int v){result=v;return this;}
}
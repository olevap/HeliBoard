package com.android.inputmethod.latin.utils;
public class BinaryDictionaryUtils {
 public static native boolean createEmptyDictFileNative(String f,long v,String l,String[] a,String[] b);
 public static native float calcNormalizedScoreNative(int[] b,int[] a,int s);
 public static native int setCurrentTimeForTestNative(int t);
}

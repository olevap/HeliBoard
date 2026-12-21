package com.android.inputmethod.latin;
public class DicTraverseSession {
 public static native long setDicTraverseSessionNative(String l,long s);
 public static native void initDicTraverseSessionNative(long n,long d,int[] p,int l);
 public static native void releaseDicTraverseSessionNative(long n);
}

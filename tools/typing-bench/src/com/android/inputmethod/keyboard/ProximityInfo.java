package com.android.inputmethod.keyboard;
public class ProximityInfo {
 public static native long setProximityInfoNative(int dw,int dh,int gw,int gh,int kw,int kh,int[] prox,int kc,int[] kx,int[] ky,int[] kws,int[] khs,int[] codes,float[] sx,float[] sy,float[] sr);
 public static native void releaseProximityInfoNative(long n);
}

package com.android.inputmethod.latin;
import java.util.ArrayList;
import com.android.inputmethod.latin.utils.WordInputEventForPersonalization;
public class BinaryDictionary {
 static { System.load(System.getProperty("lib")); }
 public static native long openNative(String s,long o,long z,boolean u);
 public static native long createOnMemoryNative(long f,String l,String[] a,String[] b);
 public static native void getHeaderInfoNative(long d,int[] a,int[] b,ArrayList<int[]> c,ArrayList<int[]> e);
 public static native boolean flushNative(long d,String p);
 public static native boolean needsToRunGCNative(long d,boolean m);
 public static native boolean flushWithGCNative(long d,String p);
 public static native void closeNative(long d);
 public static native int getFormatVersionNative(long d);
 public static native int getProbabilityNative(long d,int[] w);
 public static native int getMaxProbabilityOfExactMatchesNative(long d,int[] w);
 public static native int getNgramProbabilityNative(long d,int[][] p,boolean[] b,int[] w);
 public static native void getWordPropertyNative(long d,int[] w,boolean b,int[] o,boolean[] f,int[] pi,ArrayList<int[][]> a1,ArrayList<boolean[]> a2,ArrayList<int[]> a3,ArrayList<int[]> a4,ArrayList<int[]> a5,ArrayList<Integer> a6);
 public static native int getNextWordNative(long d,int t,int[] o,boolean[] b);
 public static native void getSuggestionsNative(long d,long p,long t,int[] x,int[] y,int[] ti,int[] pid,int[] cps,int n,int[] opt,int[][] prev,boolean[] bos,int prevCount,int[] cnt,int[] outCps,int[] scores,int[] idx,int[] types,int[] conf,float[] w);
 public static native boolean addUnigramEntryNative(long d,int[] w,int p,int[] s,int sp,boolean b,boolean n,boolean o,int ts);
 public static native boolean removeUnigramEntryNative(long d,int[] w);
 public static native boolean addNgramEntryNative(long d,int[][] p,boolean[] b,int[] w,int pr,int ts);
 public static native boolean removeNgramEntryNative(long d,int[][] p,boolean[] b,int[] w);
 public static native boolean updateEntriesForWordWithNgramContextNative(long d,int[][] p,boolean[] b,int[] w,boolean v,int c,int ts);
 public static native int updateEntriesForInputEventsNative(long d,WordInputEventForPersonalization[] e,int s);
 public static native String getPropertyNative(long d,String q);
 public static native boolean isCorruptedNative(long d);
 public static native boolean migrateNative(long d,String p,long v);
}

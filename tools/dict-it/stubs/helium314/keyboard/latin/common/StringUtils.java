package helium314.keyboard.latin.common;
public final class StringUtils {
 public static int[] toCodePointArray(CharSequence s){ return s.toString().codePoints().toArray(); }
 public static String getStringFromNullTerminatedCodePointArray(int[] a){ int n=0; while(n<a.length && a[n]!=0) n++; return new String(a,0,n); } }

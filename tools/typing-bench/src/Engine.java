import java.util.*; import java.nio.file.*;
import helium314.keyboard.latin.suggestions.SmartTyping;
/** Comportamento nuovo. */
public class Engine {
  static final SmartTyping.Geometry G=new SmartTyping.Geometry(Bench.KW,Bench.RH);
  static { for(int[] k:Bench.keys)G.addKey(k[0],k[1],k[2],k[3],k[4]);
    try{SmartTyping.setPlaces(Files.readAllLines(Path.of(System.getProperty("places"))));}catch(Exception e){throw new RuntimeException(e);} 
    String p=System.getProperty("par");if(p!=null)for(String kv:p.split(",")){try{var f=SmartTyping.class.getDeclaredField(kv.split("=")[0]);f.setAccessible(true);f.setDouble(null,Double.parseDouble(kv.split("=")[1]));}catch(Exception e){throw new RuntimeException(e);}} }
  static final boolean AUTOSPACE=!"0".equals(System.getProperty("autospace"));
  static final SmartTyping.Lexicon L=new SmartTyping.Lexicon(){
    public int frequency(String w){return Bench.freq(w);}
    public int frequencyIgnoringCaseAndAccents(String w){return com.android.inputmethod.latin.BinaryDictionary.getMaxProbabilityOfExactMatchesNative(Bench.dict,Bench.cp(w));}
    public int frequencyAfter(String p,String w){return com.android.inputmethod.latin.BinaryDictionary.getNgramProbabilityNative(Bench.dict,new int[][]{Bench.cp(p),new int[0],new int[0]},new boolean[3],Bench.cp(w));}};
  static List<String> order(String t,String p,List<Bench.S> l){List<String> r=new ArrayList<>();for(Bench.S s:l)r.add(s.w);if(t.isEmpty())return r;List<String> n=new ArrayList<>();for(Bench.S s:Bench.suggest("",new int[0],new int[0],List.of(p)))n.add(s.w);return SmartTyping.orderCompletions(t,p,r,n);}
  static SmartTyping.Result res;
  static String fix(String t,Bench.Word w,List<String> prev){
    String r=Bench.wp(t);if(r!=null)return r; List<Bench.S> all=Bench.suggest(t,w.xs(),w.ys(),prev);boolean cap=Character.isUpperCase(t.charAt(0));
    List<String> c=new ArrayList<>();boolean known=false;for(Bench.S s:all){String x=cap?Bench.cap(s.w):s.w;if(x.equals(t)){known=true;continue;}c.add(x);}
    res=SmartTyping.rank(t,w.xs(),w.ys(),prev.isEmpty()?null:prev.get(0),c,known,G,L,1);
    if(res==null){r=Bench.autocorrect(t,w,prev);return r==null?t:r;}
    return res.autoCorrect?res.ranked.get(0):t; }
  static String run(List<int[]> ev){ StringBuilder out=new StringBuilder();List<String> prev=new ArrayList<>();Bench.Word w=new Bench.Word();boolean ph=false;
    for(int i=0;i<=ev.size();i++){int c=i<ev.size()?ev.get(i)[0]:-1; if(c>0&&(Character.isLetter(c)||(c=='\''&&w.s.length()>0))){if(ph){out.append(' ');ph=false;}w.add(c,ev.get(i)[1],ev.get(i)[2]);continue;}
      ph=false; if(w.s.length()>0){String t=w.s.toString(),r=fix(t,w,prev);String lp=SmartTyping.fixWithPreviousWords(r,prev);if(lp!=null&&out.length()>=lp.length()-r.length()){out.setLength(out.length()-(lp.length()-r.length()));out.append(lp);}else out.append(r);for(String p:r.split(" "))prev.add(0,p);while(prev.size()>3)prev.remove(prev.size()-1);w.clear();if(c>0&&",;:!?".indexOf(c)>=0)ph=AUTOSPACE;}
      if(c>0){out.appendCodePoint(c);if(".?!".indexOf(c)>=0)prev.clear();}}
    return out.toString(); }
}

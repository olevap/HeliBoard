import com.android.inputmethod.latin.*; import com.android.inputmethod.latin.utils.*; import com.android.inputmethod.keyboard.*;
import java.nio.file.*; import java.util.*;
/** Simula la digitazione su Tastiera BB con il motore nativo vero. */
public class Bench {
  // --- tastiera 1080 px, 4 file da 135 px
  static final int W=1080,RH=135,H=4*RH,KW=108;
  static List<int[]> keys=new ArrayList<>(); static Map<Integer,int[]> byCode=new HashMap<>();
  static void key(int c,int x,int y,int w){int[] k={c,x,y,w,RH};keys.add(k);byCode.put(c,k);}
  static { String[] r={"qwertyuiop","asdfghjkl","zxcvbnm"}; int[] x0={0,54,162};
    for(int i=0;i<3;i++)for(int j=0;j<r[i].length();j++)key(r[i].charAt(j),x0[i]+j*KW,i*RH,KW);
    key(',',162,3*RH,108); key(' ',270,3*RH,540); key('.',810,3*RH,108); }
  static long prox; static final int GW=32,GH=16;
  static double edge2(int[] k,int x,int y){int cx=Math.max(k[1],Math.min(x,k[1]+k[3])),cy=Math.max(k[2],Math.min(y,k[2]+k[4]));double dx=x-cx,dy=y-cy;return dx*dx+dy*dy;}
  static void initProx(){ int cw=(W+GW-1)/GW,ch=(H+GH-1)/GH; int[] pc=new int[GW*GH*16];Arrays.fill(pc,-1); double t=(int)(KW*1.2);t*=t;
    for(int gy=0;gy<GH;gy++)for(int gx=0;gx<GW;gx++){int n=0;for(int[] k:keys)if(edge2(k,gx*cw+cw/2,gy*ch+ch/2)<t&&n<16)pc[(gy*GW+gx)*16+n++]=k[0];}
    int n=keys.size();int[] kx=new int[n],ky=new int[n],kw=new int[n],kh=new int[n],kc=new int[n];float[] sx=new float[n],sy=new float[n],sr=new float[n];
    double[][] tc={{0.0038756,-0.0005677,0.1577026},{-0.0236678,0.0381731,0.1529972},{-0.0086827,0.0880847,0.1522819}};
    for(int i=0;i<n;i++){int[] k=keys.get(i);kx[i]=k[1];ky[i]=k[2];kw[i]=k[3];kh[i]=k[4];kc[i]=k[0];sx[i]=k[1]+k[3]/2f;sy[i]=k[2]+k[4]/2f;sr[i]=0.15f*(float)Math.hypot(KW,RH);
      int row=k[2]/RH;if(row<3){sx[i]+=tc[row][0]*k[3];sy[i]+=tc[row][1]*k[4];sr[i]=(float)(tc[row][2]*Math.hypot(k[3],k[4]));}}
    prox=ProximityInfo.setProximityInfoNative(W,H,GW,GH,KW,RH,pc,n,kx,ky,kw,kh,kc,sx,sy,sr); }
  static class S{String w;int score,type,idx;S(String w,int s,int t,int i){this.w=w;score=s;type=t;idx=i;} int kind(){return type&255;} boolean ok(){return (type&0x10000000)!=0;} public String toString(){return w+"/"+score+"/"+kind()+(ok()?"+":"");}}
  static long dict,sess;
  static int[] cp(String s){return s.codePoints().toArray();}
  /** prev[0] = parola precedente; null = inizio frase */
  static List<S> suggest(String typed,int[] xs,int[] ys,List<String> prev){
    int n=typed.codePointCount(0,typed.length()); int[] c=new int[48];Arrays.fill(c,-1);int[] t=cp(typed);if(n>47)return new ArrayList<>();System.arraycopy(t,0,c,0,n);
    while(n>0&&c[n-1]=='\''){n--;}
    int[] X=new int[48],Y=new int[48],T=new int[48],P=new int[48];for(int i=0;i<n;i++){X[i]=xs[i];Y[i]=ys[i];}
    int pc=Math.min(3,prev.size()+1);int[][] pw=new int[3][];boolean[] bos=new boolean[3];for(int i=0;i<3;i++)pw[i]=new int[0];
    int cnt=0;for(int i=0;i<3;i++){if(i<prev.size()){pw[i]=cp(prev.get(i));cnt++;}else{bos[i]=true;cnt++;break;}}
    int[] oc=new int[1],ocp=new int[48*18],os=new int[18],oi=new int[18],ot=new int[18],of=new int[1];float[] w={-1f};
    BinaryDictionary.getSuggestionsNative(dict,prox,sess,X,Y,T,P,c,n,new int[]{0,0,1,0,1000},pw,bos,cnt,oc,ocp,os,oi,ot,of,w);
    List<S> r=new ArrayList<>();for(int j=0;j<oc[0];j++){int l=0;while(l<48&&ocp[j*48+l]!=0)l++;if(l>0)r.add(new S(new String(ocp,j*48,l),os[j],ot[j],oi[j]));}
    r.sort((a,b)->a.score!=b.score?Integer.compare(b.score,a.score):a.w.length()!=b.w.length()?a.w.length()-b.w.length():a.w.compareTo(b.w));return r;}
  static int freq(String w){return BinaryDictionary.getProbabilityNative(dict,cp(w));}
  static boolean valid(String w){return freq(w)>=0;}
  static float norm(String a,String b,int s){return BinaryDictionaryUtils.calcNormalizedScoreNative(cp(a),cp(b),s);}
  static String cap(String s){return s.isEmpty()?s:Character.toUpperCase(s.charAt(0))+s.substring(1);}
  static final double CONF=0.24; static final float THR=(float)(0.5-0.5*Math.pow(CONF,0.33)); static final int LIMIT=(int)((1.14-0.2*Math.pow(CONF+0.47,3.5))*900000);
  static Map<String,String> table=new HashMap<>();
  static class Word{StringBuilder s=new StringBuilder();List<Integer> x=new ArrayList<>(),y=new ArrayList<>();int[] xs(){return x.stream().mapToInt(i->i).toArray();}int[] ys(){return y.stream().mapToInt(i->i).toArray();}void add(int c,int X,int Y){s.appendCodePoint(c);x.add(X);y.add(Y);}void clear(){s.setLength(0);x.clear();y.clear();}}
  static String wp(String typed){ String lo=typed.toLowerCase();String r=table.get(lo);if(r!=null){if(!typed.equals(lo)&&valid(typed))return null;return Character.isUpperCase(typed.charAt(0))?cap(r):r;}return null;}
  static S first; static List<S> last;
  /** logica attuale di Suggest.shouldBeAutoCorrected */
  static String autocorrect(String typed,Word w,List<String> prev){
    List<S> all=suggest(typed,w.xs(),w.ys(),prev);last=all;first=null; if(all.isEmpty())return null;
    boolean cap=Character.isUpperCase(typed.charAt(0)); if(cap)for(S s:all)s.w=cap(s.w); int q=0;while(q<typed.length()&&typed.charAt(typed.length()-1-q)=='\'')q++;if(q>0)for(S s:all){int m=q-(s.w.contains("'")?1:0);for(int z=0;z<m;z++)s.w+="'";}
    S ti=null;List<S> c=new ArrayList<>();for(S s:all){if(s.w.equals(typed)){if(ti==null)ti=s;}else c.add(s);}
    S f=c.isEmpty()?null:c.get(0);first=f;if(f==null)return null; S fe=null,te=null;boolean allow;
    if(f.kind()==3||(typed.length()>1&&ti==null))allow=true;
    else{ for(S s:suggest("",new int[0],new int[0],prev)){if(s.w.equals(f.w)&&fe==null)fe=s;if(s.w.equals(typed)&&te==null)te=s;}
      allow=f.score>LIMIT||(fe!=null&&(te==null||fe.score-te.score>20)); }
    if(!allow)return null; if(typed.chars().anyMatch(Character::isDigit))return null;
    if(f.kind()!=3){if(!f.ok())return null;if(norm(typed,f.w,f.score)<THR)return null;}
    if(ti!=null&&ti.score>LIMIT){ if(f.score<LIMIT)return null; if(fe==null&&te==null)for(S s:suggest("",new int[0],new int[0],prev)){if(s.w.equals(f.w)&&fe==null)fe=s;if(s.w.equals(typed)&&te==null)te=s;}
      int b=(f.kind()==3?20:0)+(typed.chars().allMatch(ch->ch>='a'&&ch<='z')?5:0)+(f.score>ti.score?5:0);
      return (fe==null?0:fe.score)+b>=(te==null?0:te.score)+20?f.w:null; }
    return f.w; }
  static final Random R=new Random(Integer.getInteger("seed",7));
  static int nearest(double x,double y){int b=0;double d=1e18;for(int[] k:keys){double e=edge2(k,(int)x,(int)y);if(e<d){d=e;b=k[0];}}return b;}
  // evento di tocco: codice,x,y
  static int[] tap(int c){int[] k=byCode.get(c);if(k==null)return new int[]{c,-1,-1};
    double x,y;if(c==' '){x=540+R.nextGaussian()*110;y=k[2]+RH*(0.5-0.15)+R.nextGaussian()*RH*SPS;}else{x=k[1]+k[3]/2.0+R.nextGaussian()*KW*SX;y=k[2]+RH/2.0+R.nextGaussian()*RH*SY;}
    x=Math.max(0,Math.min(W-1,x));y=Math.max(0,Math.min(H-1,y));int n=nearest(x,y);if((c=='.'||c==',')&&n!=c)n=c;if(n=='.'||n==',')if(c!=n)n=c;return new int[]{n,(int)x,(int)y};}
  static double SX=.19,SY=.17,SPS=.21,OM=.008,TR=.007,DB=.004,SO=.025,AC=.5,LC=.7;
  static List<int[]> type(String s){ List<Integer> cs=new ArrayList<>(); String[] pw=s.split(" ");StringBuilder sb=new StringBuilder();
    for(String w:pw){ if(sb.length()>0)sb.append(' ');if(R.nextDouble()<AC)w=w.replace('à','a').replace('è','e').replace('é','e').replace('ì','i').replace('ò','o').replace('ù','u');if(w.length()>1&&R.nextDouble()<LC)w=w.toLowerCase();sb.append(w);}
    String t=sb.toString();for(int i=0;i<t.length();i++){char c=t.charAt(i);boolean l=Character.isLetter(c);
      if(l&&R.nextDouble()<OM)continue;if(c==' '&&R.nextDouble()<SO)continue;
      if(l&&i+1<t.length()&&Character.isLetter(t.charAt(i+1))&&R.nextDouble()<TR){cs.add((int)t.charAt(i+1));cs.add((int)c);i++;continue;}
      cs.add((int)c);if(l&&R.nextDouble()<DB)cs.add((int)c);}
    List<int[]> ev=new ArrayList<>();for(int c:cs){boolean up=Character.isUpperCase(c);int[] e=tap(Character.toLowerCase(c));if(up&&Character.isLetter(e[0]))e[0]=Character.toUpperCase(e[0]);ev.add(e);}return ev;}
  static Set<String> FAMOUS=new HashSet<>();
  static String run(List<int[]> ev){return Engine.run(ev);}
  static int lev(String[] a,String[] b,Map<String,Integer> conf){int[][] d=new int[a.length+1][b.length+1];for(int i=0;i<=a.length;i++)d[i][0]=i;for(int j=0;j<=b.length;j++)d[0][j]=j;
    for(int i=1;i<=a.length;i++)for(int j=1;j<=b.length;j++)d[i][j]=Math.min(Math.min(d[i-1][j],d[i][j-1])+1,d[i-1][j-1]+(a[i-1].equals(b[j-1])?0:1));return d[a.length][b.length];}
  static String[] tok(String s){return s.replaceAll("[,.?!:;]"," ").trim().split(" +");}
  public static void main(String[] a)throws Exception{
    String d=System.getProperty("dict");dict=BinaryDictionary.openNative(d,0,Files.size(Path.of(d)),false);sess=DicTraverseSession.setDicTraverseSessionNative("it",Files.size(Path.of(d)));DicTraverseSession.initDicTraverseSessionNative(sess,dict,null,0);initProx();
    for(String l:Files.readAllLines(Path.of(System.getProperty("table"))))if(!l.startsWith("#")&&l.contains("\t")){String[] p=l.split("\t");table.put(p[0],p[1]);}
    if(a[0].equals("q")){ for(int i=1;i<a.length;i++){String[] p=a[i].split("\\|",-1);String t=p[p.length-1];List<String> pv=new ArrayList<>();for(int j=p.length-2;j>=0;j--)pv.add(p[j]);Word w=new Word();for(char c:t.toCharArray()){int[] k=byCode.get((int)Character.toLowerCase(c));w.add(c,k==null?-1:k[1]+k[3]/2,k==null?-1:k[2]+k[4]/2);}
        String r=t.isEmpty()?null:Engine.fix(t,w,pv);System.out.println(a[i]+" -> "+r+"   freq="+freq(t)+"  "+(t.isEmpty()?suggest("",new int[0],new int[0],pv):(last==null?"":last.subList(0,Math.min(7,last.size()))))+(first!=null?" n="+norm(t,first.w,first.score):""));}return;}
    if(a[0].equals("p")){int[] hit=new int[4];int n=0;for(String l:Files.readAllLines(Path.of(a[1]))){String[] t=l.toLowerCase().replaceAll("[^a-zàèéìòù' ]"," ").trim().split(" +");for(int i=1;i<t.length;i++){if(t[i].length()<2)continue;n++;for(int k=0;k<3;k++){if(t[i].length()<=k)continue;Word w=new Word();for(int j=0;j<k;j++){char c=t[i].charAt(j);int[] q=byCode.get((int)c);w.add(c,q==null?-1:q[1]+q[3]/2,q==null?-1:q[2]+q[4]/2);}
      int c=0;Set<Character> nx=new HashSet<>();for(String z:Engine.order(w.s.toString(),t[i-1],suggest(w.s.toString(),w.xs(),w.ys(),List.of(t[i-1])))){String x=z.toLowerCase();if(x.length()<=k||!x.startsWith(w.s.toString())||!nx.add(x.charAt(k)))continue;if(x.equals(t[i])){hit[k]++;break;}if(++c>=3)break;}}}}
      System.out.printf("parola giusta tra le 3 sopra i tasti: senza lettere %.1f%%, dopo 1 lettera %.1f%%, dopo 2 %.1f%% (%d parole)%n",100.0*hit[0]/n,100.0*hit[1]/n,100.0*hit[2]/n,n);return;}
    if(System.getProperty("noise")!=null){double q=Double.parseDouble(System.getProperty("noise"));SX*=q;SY*=q;SPS*=q;OM*=q;TR*=q;SO*=q;}
    int rep=Integer.parseInt(a[1]);List<String> L=Files.readAllLines(Path.of(a[0]));boolean show=a.length>2&&a[2].equals("show"); if(a.length>2&&a[2].equals("clean")){SX=SY=0.01;SPS=0.01;OM=TR=DB=SO=AC=0;LC=System.getProperty("lc")!=null?1:0;}
    int words=0,rawE=0,outE=0,sp=0,spFix=0,cleanWords=0,clean=0;long t0=System.nanoTime();
    for(int r=0;r<rep;r++)for(String s:L){ s=s.trim();if(s.isEmpty())continue;List<int[]> ev=type(s);StringBuilder raw=new StringBuilder();for(int[] e:ev)raw.appendCodePoint(e[0]);
      String out=run(ev);String[] T=tok(s),RW=tok(raw.toString()),O=tok(out);words+=T.length;int e1=lev(T,RW,null),e2=lev(T,O,null);rawE+=e1;outE+=e2;
      // spazi: numero di confini di parola persi o in più
      int s1=Math.abs(T.length-RW.length),s2=Math.abs(T.length-O.length);sp+=s1;spFix+=s2; if(e1==0){cleanWords+=T.length;clean+=e2;}
      if((show||(a.length>2&&a[2].equals("clean")))&&e2>0)System.out.println("  voluto:  "+s+"\n  battuto: "+raw+"\n  uscito:  "+out+"\n");}
    System.out.printf(Locale.ROOT,"parole %d | errori battuti %.2f%% | errori finali %.2f%% | spazi sbagliati: battuti %d, finali %d (%.0f%% risolti) | frasi battute giuste ma rovinate: %d su %d parole | %.1f ms/parola%n",words,100.0*rawE/words,100.0*outE/words,sp,spFix,100.0*(sp-spFix)/Math.max(1,sp),clean,cleanWords,(System.nanoTime()-t0)/1e6/words);
  }
}

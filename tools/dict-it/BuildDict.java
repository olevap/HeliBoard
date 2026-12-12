import helium314.keyboard.latin.makedict.*;
import helium314.keyboard.latin.makedict.FormatSpec.DictionaryOptions;
import helium314.keyboard.latin.makedict.FusionDictionary.PtNodeArray;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Input TSV: H key value | W word freq offensive(0/1) | B word next freq | S word shortcut freq */
public class BuildDict {
    public static void main(String[] a) throws Exception {
        HashMap<String, String> attrs = new HashMap<>();
        List<String[]> words = new ArrayList<>(), bigrams = new ArrayList<>(), shortcuts = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(a[0]), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) {
                String[] p = l.split("\t");
                switch (p[0]) {
                    case "H": attrs.put(p[1], p[2]); break;
                    case "W": words.add(p); break;
                    case "B": bigrams.add(p); break;
                    case "S": shortcuts.add(p); break;
                }
            }
        }
        FusionDictionary dict = new FusionDictionary(new PtNodeArray(), new DictionaryOptions(attrs));
        HashMap<String, ArrayList<WeightedString>> sc = new HashMap<>();
        for (String[] s : shortcuts) sc.computeIfAbsent(s[1], k -> new ArrayList<>()).add(new WeightedString(s[2], Integer.parseInt(s[3])));
        for (String[] w : words) dict.add(w[1], new ProbabilityInfo(Integer.parseInt(w[2])), sc.get(w[1]), false, "1".equals(w[3]));
        int nb = 0;
        for (String[] b : bigrams) { if (dict.hasWord(b[1]) && dict.hasWord(b[2])) { dict.setBigram(b[1], b[2], new ProbabilityInfo(Integer.parseInt(b[3]))); nb++; } }
        System.err.println("words " + words.size() + " bigrams " + nb + " shortcuts " + shortcuts.size());
        new Ver2DictEncoder(new BufferedOutputStream(new FileOutputStream(a[1]))).writeDictionary(dict, new FormatSpec.FormatOptions(FormatSpec.VERSION202));
    }
}

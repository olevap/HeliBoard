import org.languagetool.*;
import org.languagetool.rules.*;
import org.languagetool.language.Italian;
import java.util.*;

public class Probe {
  public static void main(String[] a) throws Exception {
    Runtime rt = Runtime.getRuntime();
    long t0 = System.currentTimeMillis();
    Language it = Languages.getLanguageForShortCode("it");
    JLanguageTool lt = new JLanguageTool(it);
    long t1 = System.currentTimeMillis();
    System.out.println("RES init ms " + (t1 - t0) + " lang " + it.getClass().getName());
    String[] s = {
      "Qual'è il problema?", "Aspetta un pò di tempo.", "A me mi piace molto il mare.",
      "Le ragazze è andate al mare.", "Se avrei tempo verrei da te.", "Perchè non vieni domani?",
      "Il libri sono sul tavolo.", "Io andiamo a casa stasera.", "Ci vediamo dopo pranzo va bene.",
      "Un'amico mi ha chiamato ieri.", "Gli ho detto che non posso venire.", "Ho comprato delle mele rosse e verde.",
      "Domani vado a Roma con mia sorella.", "C'è ne sono tanti.", "Pultroppo non posso.","Scrivimi a paolo@example.com o vai su https://www.servizict.it/pagina?x=1 per info.","Il meeting del weekend è stato utile, mandami un feedback su WhatsApp e fai un selfie.","Costa 12,50 € e pesa 3 kg (circa) – vero? «Sì», disse lui... 10:30 del 12/12/2026 :) 👍","Ho scaricato l'app sullo smartphone, ma il wifi non va e il backup su cloud è fallito.","Questo è un paragrafo lungo. Contiene molte frasi. Alcune sono corrette, altre no. Perchè no? Qual'è il senso? Boh."
    };
    for (String x : s) {
      long a0 = System.nanoTime();
      List<RuleMatch> m = lt.check(x);
      long ms = (System.nanoTime() - a0) / 1000000;
      StringBuilder sb = new StringBuilder();
      for (RuleMatch r : m) sb.append(" | [").append(r.getRule().getId()).append("] '")
        .append(x, r.getFromPos(), r.getToPos()).append("' -> ").append(r.getSuggestedReplacements().subList(0, Math.min(3, r.getSuggestedReplacements().size())))
        .append(" : ").append(r.getShortMessage().isEmpty() ? r.getMessage() : r.getShortMessage());
      System.out.println("RES " + ms + "ms  " + x + sb);
    }
    System.gc();
    System.out.println("RES heap MB " + (rt.totalMemory() - rt.freeMemory()) / 1048576);
    int n = 0; for (Rule r : lt.getAllActiveRules()) n++;
    System.out.println("RES active rules " + n);
    Set<String> cats = new TreeSet<>(); for (Rule r : lt.getAllActiveRules()) cats.add(r.getClass().getSimpleName());
    System.out.println("RES rule classes " + cats);
  }
}

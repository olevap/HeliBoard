package helium314.keyboard.latin;
public class NgramContext { public static class WordInfo { public static final WordInfo BEGINNING_OF_SENTENCE_WORD_INFO = new WordInfo(""); public WordInfo(CharSequence w){} }
 public NgramContext(WordInfo... w){} public int getPrevWordCount(){return 1;} }

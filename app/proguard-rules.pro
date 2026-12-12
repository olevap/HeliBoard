# Keep native methods
-keepclassmembers class * {
    native <methods>;
}

# Keep classes that are used as a parameter type of methods that are also marked as keep
# to preserve changing those methods' signature.
-keep class helium314.keyboard.latin.dictionary.Dictionary
-keep class helium314.keyboard.latin.NgramContext
-keep class helium314.keyboard.latin.makedict.ProbabilityInfo

# after upgrading to gradle 8, stack traces contain "unknown source"
-keepattributes SourceFile,LineNumberTable
-dontobfuscate

# Tastiera BB: LanguageTool carica lingue, regole e filtri per riflessione
-keep class helium314.keyboard.latin.grammar.compat.** { *; }
-keep class org.languagetool.** { *; }
-keep class morfologik.** { *; }
-keep class net.loomchild.segment.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
# classi delle parti di LanguageTool non incluse (server, controlli remoti, n-grammi, altre lingue)
-dontwarn io.grpc.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.api.**
-dontwarn org.apache.lucene.**
-dontwarn com.optimaize.**
-dontwarn com.sun.jna.**
-dontwarn dumonts.**
-dontwarn com.fasterxml.jackson.**
-dontwarn javax.xml.bind.**
-dontwarn jakarta.**
-dontwarn com.sun.**
-dontwarn org.glassfish.**
-dontwarn io.vavr.**
-dontwarn io.micrometer.**
-dontwarn io.prometheus.**
-dontwarn io.github.resilience4j.**
-dontwarn tech.units.**
-dontwarn javax.measure.**
-dontwarn org.HdrHistogram.**
-dontwarn org.LatencyUtils.**
-dontwarn io.perfmark.**
-dontwarn net.arnx.**
-dontwarn com.google.gson.**
-dontwarn org.apache.commons.validator.**
-dontwarn org.apache.commons.digester.**
-dontwarn org.apache.commons.text.**
-dontwarn org.apache.commons.pool2.**
-dontwarn com.github.difflib.**
-dontwarn edu.washington.**
-dontwarn com.hankcs.**
-dontwarn javax.annotation.**
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn javax.naming.**
-dontwarn java.lang.management.**
-dontwarn javax.management.**
-dontwarn org.slf4j.**
-dontwarn io.opentelemetry.**
-dontwarn com.google.errorprone.**
-dontwarn com.google.j2objc.**
-dontwarn org.checkerframework.**
-dontwarn org.jetbrains.annotations.**
-ignorewarnings

# SQLCipher loads its classes from native code; keep them whole.
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }

# kotlinx.serialization: the bundled card reward rules and the Ilakya files are read with
# generated serializers. The library ships rules too; these make sure nothing they need is renamed.
-keepattributes *Annotation*, InnerClasses, Signature
-keep class com.inbakumar.finance.core.rewards.** { *; }
-keep class com.inbakumar.finance.core.ilakya.** { *; }
-keepclassmembers class com.inbakumar.finance.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Crash reports keep line numbers, so a report from Don's phone still says where it stopped.
-keepattributes SourceFile, LineNumberTable

# 1.4.0: card statement PDFs are read with PdfBox-Android. Its optional JPEG 2000 reader isn't
# included (statements have no such pictures), and its font tables are looked up by name.
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }

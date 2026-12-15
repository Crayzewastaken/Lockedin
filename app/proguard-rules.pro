# JavaScript bridge used by the YouTube player page.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
# pdfbox-android: optional JPEG 2000 support that this app does not ship.
-dontwarn com.gemalto.jp2.**
# The app is open source. Real names and line numbers make crash reports readable.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# EnvelopeX does not enable minification for the debug build. Keep Room and
# kotlinx.serialization metadata intact if release minification is enabled later.
-keep class com.mani.envelopex.data.db.** { *; }
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }

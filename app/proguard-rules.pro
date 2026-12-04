# Keep Mozilla GeckoView native/JNI & delegate interfaces
-keep class org.mozilla.geckoview.** { *; }

# Keep Room entities & DAOs
-keep class com.aura.browser.core.database.entity.** { *; }
-keep class com.aura.browser.core.database.dao.** { *; }

# Keep kotlinx.serialization if used
-keepattributes *Annotation*, InnerClasses
-dontwarn org.mozilla.geckoview.**

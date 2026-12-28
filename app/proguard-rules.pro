# LSPosed loads this class by the name written in assets/xposed_init, so R8 sees no reference to it
-keep class com.dre698.yuki.banner.Hook { *; }

# Provided by the framework at runtime, not packaged in the APK
-dontwarn de.robv.android.xposed.**

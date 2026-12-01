-keep class com.keepscreenon.ModuleMain { *; }

# Entry points and AIDL/provider classes invoked by LSPosed or the Android framework.
-keep class io.github.libxposed.service.** { *; }
-dontwarn io.github.libxposed.**

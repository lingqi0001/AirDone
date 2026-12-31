# R8 miscompiles the giant TodoApp composable body in MainActivityKt (VerifyError at launch:
# "register v0 has type Undefined but expected Integer"). Keep its methods out of optimization;
# names may still be obfuscated and unused code still removed.
-keep,allowobfuscation,allowshrinking class com.todo.app.MainActivityKt { *; }

# R8 mis-optimised the huge TodoApp composable lambdas (VerifyError: register undefined at entry, crash on
# launch). Keep their signatures so R8 does not rewrite their arguments.
-keepclassmembers,allowobfuscation class com.todo.app.MainActivityKt {
    *** TodoApp$lambda$*(...);
}
# 2026-12-12: the VerifyError in TodoApp$lambda$1 came back despite the keep rule above, and keeping the
# menu overlays out of it did not help either. Protect the generated classes as
# well as the facade, while allowing R8 to optimize the rest of the application.
-keep,allowobfuscation class com.todo.app.MainActivityKt$* { *; }

# Skykeep Rust engine (quince-mobile) reached via JNA + UniFFI bindings.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class uniffi.** { *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**

# RetroSnap does not minify by default. Keep Camera2 callbacks and Compose stable
# if a custom release configuration enables shrinking.
-keep class com.retrosnap.camera.** { *; }
-dontwarn org.jetbrains.annotations.**

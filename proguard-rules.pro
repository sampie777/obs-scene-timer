-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,*Annotation*

-keep class nl.sajansen.obsscenetimer.ApplicationKt { *; }

# Config reflection (PropertyLoader iterates declaredFields)
-keep class nl.sajansen.obsscenetimer.config.Config { *; }

# Dynamic theme instantiation (Theme.loadTheme)
-keep class * extends nl.sajansen.obsscenetimer.themes.BaseTheme {
    <init>(...);
}

# Gson DTOs
-keep class nl.sajansen.obsscenetimer.objects.Json { *; }
-keep class nl.sajansen.obsscenetimer.objects.Json$** { *; }
-keep class nl.sajansen.obsscenetimer.remotesync.objects.** { *; }
-keep class nl.sajansen.obsscenetimer.updater.LatestVersionResponseJson { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Enum reflection (EnumSet, EnumMap, Class.getEnumConstants, Gson, etc.)
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Jetty WebSocket annotated/reflected endpoints
-keep class nl.sajansen.obsscenetimer.remotesync.server.EventServlet { *; }
-keep class nl.sajansen.obsscenetimer.remotesync.server.EventSocket { *; }
-keep class nl.sajansen.obsscenetimer.remotesync.client.TimerClientSocket { *; }
-keep class org.eclipse.jetty.** { *; }
-keep class javax.servlet.** { *; }

# OBS WebSocket client (Gson DTOs and reflection)
-keep class io.obswebsocket.** { *; }

# JNA & native Windows APIs
-keep class nl.sajansen.obsscenetimer.themes.WindowsDwmApi { *; }
-keep class nl.sajansen.obsscenetimer.themes.WindowsDwmApi$** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }

# JavaCPP & FFmpeg JNI/native bindings
-keep class org.bytedeco.** { *; }

# Logging & error reporting
-keep class ch.qos.logback.** { *; }
-keep class org.slf4j.** { *; }
-keep class com.rollbar.** { *; }

# Suppress harmless warnings from optional/platform-specific dependencies
-dontwarn org.bytedeco.**
-dontwarn com.sun.jna.**
-dontwarn org.eclipse.jetty.**
-dontwarn com.rollbar.**
-dontwarn ch.qos.logback.**
-dontwarn org.slf4j.**
-dontwarn com.google.gson.**
-dontwarn io.obswebsocket.**
-dontwarn java.lang.invoke.**
-dontwarn sun.misc.**
-dontwarn javax.annotation.**
-dontwarn kotlin.**
-dontwarn kotlinx.**
-dontwarn org.jetbrains.skia.**
-dontwarn org.jetbrains.skiko.**

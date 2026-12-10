-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.localcine.player.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}

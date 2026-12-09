# kotlinx.serialization：@Serializable 的 serializer 走伴生对象，R8 不能裁掉
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keep,includedescriptorclasses class app.lingyun.astrbot.remote.**$$serializer { *; }
-keepclassmembers class app.lingyun.astrbot.remote.** {
    *** Companion;
}
-keepclasseswithmembers class app.lingyun.astrbot.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kotlinx.serialization.json.** { *; }
-dontwarn kotlinx.serialization.**
-dontwarn javax.annotation.**

# 关于页读版本号
-keep class app.lingyun.astrbot.remote.BuildConfig { *; }

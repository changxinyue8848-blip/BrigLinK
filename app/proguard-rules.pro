# ML Kit and AndroidX provide their own consumer rules.
-keep class com.google.mlkit.** { *; }

# ---------- BrigLinK 扩展契约 ----------
# 扩展是通过反射实例化的，接口与枚举不能混淆，否则第三方编译时的
# 方法名/字段名与运行时不符，加载时会抛 NoSuchMethodError。
-keep interface com.bubblelens.api.** { *; }
-keep class com.bubblelens.api.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod

# 宿主侧靠反射拿入口类并做接口判断，因此扩展实现类也要保留签名。
-keep class * implements com.bubblelens.api.BrigLinkExtension { *; }
-keep class * implements com.bubblelens.api.BrigLinkEntryPoint { *; }

# 扩展 APK 的类由 PathClassLoader 在运行时加载，不属于本 APK 的混淆范围。
-dontwarn com.bubblelens.api.**

# BrigLinK 扩展契约：宿主通过反射实例化扩展入口类，
# 因此扩展模块必须保留入口类与接口实现的签名。
-keep interface com.bubblelens.api.** { *; }
-keep class * implements com.bubblelens.api.BrigLinkExtension { *; }
-keepattributes Signature,*Annotation*

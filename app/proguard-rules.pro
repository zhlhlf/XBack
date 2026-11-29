# libsu 内部有少量反射/动态调用，整体保留
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# 保留行号便于看崩溃日志
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

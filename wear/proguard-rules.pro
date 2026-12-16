# Wearbuddy R8 规则。
# 数据层全部是显式 JSON 解析（org.json），没有反射；Compose / Coroutines /
# Lifecycle 自带 consumer 规则。这里只做少量补充。

# 崩溃堆栈可读性
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 保持构建配置常量（关于页版本号）
-keep class com.wear.wearbuddy.BuildConfig { *; }

# org.json 在部分设备上由 boot classpath 提供
-dontwarn org.json.**

# Shizuku 13.1.x 的 newProcess 为私有方法，通过反射调用，需保留方法名与签名
-keep class rikka.shizuku.Shizuku { *; }
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }

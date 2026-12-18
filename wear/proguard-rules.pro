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

# Shizuku 13.1.x 的 newProcess 为私有方法，通过反射调用，需保留方法名与签名。
# 关键：ShizukuProvider 是 ContentProvider，会在应用进程启动时由系统实例化并初始化
# Shizuku；其 AIDL Binder 类（moe.shizuku.server.*）通过 Binder 按类名反射反序列化，
# R8 静态分析无法感知，一旦被移除会在启动时抛 NoClassDefFoundError 导致闪退。
# 必须完整保留所有 Shizuku 类（含内部类与 Binder Stub）。
-keep class moe.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn moe.shizuku.**
-dontwarn rikka.shizuku.**

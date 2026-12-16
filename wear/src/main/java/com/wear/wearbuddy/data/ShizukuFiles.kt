package com.wear.wearbuddy.data

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * 借助 Shizuku（ADB / Root 权限）为本应用授予「所有文件访问」权限。
 *
 * 部分手表系统的「设置 → 应用」里没有存储权限条目，用户无法手动授权；
 * 这里在 Shizuku 已授权的前提下，以 shell 身份执行 appops / pm grant 命令完成授权，
 * 之后 [android.os.Environment.isExternalStorageManager] 返回 true，文件选择器即可浏览全部文件。
 */
object ShizukuFiles {

    const val REQUEST_CODE_ALL_FILES = 0x5A01

    /** Shizuku binder 是否可用（即 Shizuku 服务已启动）。 */
    fun available(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    /** 本应用是否已获得 Shizuku 的调用授权。 */
    fun isShizukuGranted(): Boolean = runCatching {
        available() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** 是否已拥有「所有文件访问」（可能来自系统设置，也可能来自 shell 授权）。 */
    fun hasAllFilesAccess(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return false
        return runCatching { android.os.Environment.isExternalStorageManager() }.getOrDefault(false)
    }

    fun addPermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
    }

    fun removePermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    /** 请求 Shizuku 调用授权，结果通过已注册的 listener 回调。 */
    fun requestPermission() {
        runCatching {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                // 已授权不会触发回调，交由调用方自行刷新状态。
                return
            }
            Shizuku.requestPermission(REQUEST_CODE_ALL_FILES)
        }
    }

    /**
     * 以 Shizuku 的 shell 权限授予本应用「所有文件访问」并补齐相关运行时权限。
     * 返回 shell 输出；失败时抛出带上下文的异常。必须在协程中调用。
     *
     * Shizuku 13.1.1 起 newProcess 转为 private（计划 14 移除），这里通过反射调用，
     * 并用 ProGuard 规则保留该方法名；反射失败时给出明确的降级提示。
     */
    suspend fun grantAllFilesAccess(context: Context): String = withContext(Dispatchers.IO) {
        check(isShizukuGranted()) { "Shizuku 尚未授权" }
        val pkg = context.packageName
        val script = buildString {
            append("appops set $pkg MANAGE_EXTERNAL_STORAGE allow")
            append("; pm grant $pkg android.permission.READ_EXTERNAL_STORAGE")
            append("; pm grant $pkg android.permission.WRITE_EXTERNAL_STORAGE")
            append("; pm grant $pkg android.permission.READ_MEDIA_IMAGES")
            append("; pm grant $pkg android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        }
        val process = newRemoteProcess(arrayOf("sh", "-c", script))
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exitCode = process.waitFor()
        if (exitCode != 0 || output.contains("Exception", ignoreCase = true) ||
            output.contains("denied", ignoreCase = true)
        ) {
            error(output.ifBlank { "shell exit code $exitCode" })
        }
        output
    }

    /** 反射调用 Shizuku 的远程进程工厂（13.1.x 为私有方法，返回 java.lang.Process）。 */
    private fun newRemoteProcess(cmd: Array<String>): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        ).apply { isAccessible = true }
        return try {
            method.invoke(null, cmd, null, null) as Process
        } catch (e: java.lang.reflect.InvocationTargetException) {
            throw (e.targetException ?: e)
        }
    }
}

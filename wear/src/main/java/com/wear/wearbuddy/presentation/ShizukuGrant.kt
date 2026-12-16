package com.wear.wearbuddy.presentation

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.wear.wearbuddy.data.ShizukuFiles
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

/**
 * Shizuku 授权入口：手表系统设置里没有存储权限条目时，借助 Shizuku 的 shell 权限
 * 为应用授予「所有文件访问」。授权完成后回调 [onGranted]。
 *
 * 状态说明：
 * - Shizuku 未安装 / 服务未启动 → 提示用户先安装并启动 Shizuku；
 * - Shizuku 已就绪但未授权本应用 → 点按请求 Shizuku 调用授权；
 * - Shizuku 已授权 → 点按执行 shell 授权命令；
 * - 已获得全部文件访问 → 按钮变为不可点，显示成功文案。
 */
@Composable
fun ShizukuGrantControl(
    onGranted: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    var available by remember { mutableStateOf(false) }
    var shizukuAuthorized by remember { mutableStateOf(false) }
    var allFiles by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        available = ShizukuFiles.available()
        shizukuAuthorized = ShizukuFiles.isShizukuGranted()
        allFiles = ShizukuFiles.hasAllFilesAccess()
    }

    suspend fun doGrant() {
        busy = true
        val result = runCatching { ShizukuFiles.grantAllFilesAccess(context) }
        busy = false
        result.fold(
            onSuccess = {
                allFiles = true
                message = strings.shizukuGranted
                onGranted()
            },
            onFailure = { message = "${strings.shizukuFailed}: ${it.message}" }
        )
    }

    val listener = remember {
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                shizukuAuthorized = true
                scope.launch { doGrant() }
            } else {
                message = strings.shizukuDenied
            }
        }
    }

    DisposableEffect(Unit) {
        refresh()
        ShizukuFiles.addPermissionListener(listener)
        onDispose { ShizukuFiles.removePermissionListener(listener) }
    }

    Column(modifier) {
        FilledTonalButton(
            onClick = {
                when {
                    !available -> message = strings.shizukuNotInstalled
                    !shizukuAuthorized -> {
                        ShizukuFiles.requestPermission()
                        message = strings.shizukuRequesting
                    }
                    else -> scope.launch { doGrant() }
                }
            },
            enabled = !busy && !allFiles,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    busy -> strings.shizukuWorking
                    allFiles -> strings.shizukuGranted
                    else -> strings.shizukuGrantAction
                },
                maxLines = if (compact) 1 else 2
            )
        }
        val status = message ?: when {
            !available -> strings.shizukuNotInstalled
            !shizukuAuthorized -> strings.shizukuNeedAuth
            allFiles -> strings.shizukuGranted
            else -> null
        }
        if (status != null && !compact) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

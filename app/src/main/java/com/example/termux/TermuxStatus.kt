package com.example.termux

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

const val TERMUX_PACKAGE = "com.termux"
const val TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
const val TERMUX_ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
const val TERMUX_PERMISSION_RUN_COMMAND = "com.termux.permission.RUN_COMMAND"

data class TermuxDiagnostics(
    val isInstalled: Boolean,
    val versionName: String?,
    val hasRunCommandPermission: Boolean,
    val isServiceResolvable: Boolean
) {
    val isReady: Boolean
        get() = isInstalled && hasRunCommandPermission && isServiceResolvable
}

object TermuxStatusChecker {
    fun check(context: Context): TermuxDiagnostics {
        val pm = context.packageManager
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(TERMUX_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(TERMUX_PACKAGE, 0)
            }
        }.getOrNull()

        val installed = pkgInfo != null
        val versionName = pkgInfo?.versionName

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            TERMUX_PERMISSION_RUN_COMMAND
        ) == PackageManager.PERMISSION_GRANTED

        val intent = Intent(TERMUX_ACTION_RUN_COMMAND).apply {
            setClassName(TERMUX_PACKAGE, TERMUX_RUN_COMMAND_SERVICE)
        }
        val serviceResolvable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveService(intent, PackageManager.ResolveInfoFlags.of(0)) != null
        } else {
            @Suppress("DEPRECATION")
            pm.resolveService(intent, 0) != null
        }

        return TermuxDiagnostics(
            isInstalled = installed,
            versionName = versionName,
            hasRunCommandPermission = hasPermission,
            isServiceResolvable = serviceResolvable
        )
    }
}

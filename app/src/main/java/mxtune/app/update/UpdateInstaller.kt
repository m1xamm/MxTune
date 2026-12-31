package mxtune.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException

internal class InvalidUpdate : IOException()

@Suppress("DEPRECATION")
private fun PackageInfo.signers(): Set<Signature> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        signingInfo?.apkContentsSigners.orEmpty().toSet()
    } else {
        signatures.orEmpty().toSet()
    }

@Suppress("DEPRECATION")
internal fun verifyUpdate(context: Context, apk: File, version: String) {
    val manager = context.packageManager
    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }
    val installed = manager.getPackageInfo(context.packageName, flags)
    val candidate = manager.getPackageArchiveInfo(apk.absolutePath, flags) ?: throw InvalidUpdate()
    val trusted = installed.signers()
    if (
        candidate.packageName != context.packageName || candidate.versionName != version ||
        PackageInfoCompat.getLongVersionCode(candidate) <= PackageInfoCompat.getLongVersionCode(installed) ||
        trusted.isEmpty() || candidate.signers() != trusted
    ) throw InvalidUpdate()
}

internal fun installUpdate(context: Context, apk: File) {
    if (!apk.isFile) throw InvalidUpdate()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}

package com.antigravity.youtubetimeguard.domain

import android.content.Context
import android.content.pm.PackageManager

enum class MonitoredApp(
  val packageName: String,
  val displayName: String,
  val shortLabel: String,
) {
  YOUTUBE(
    packageName = "com.google.android.youtube",
    displayName = "YouTube",
    shortLabel = "YT",
  ),
  YOUTUBE_KIDS(
    packageName = "com.google.android.apps.youtube.kids",
    displayName = "YouTube Kids",
    shortLabel = "Kids",
  );

  companion object {
    fun fromPackage(packageName: String?): MonitoredApp? {
      if (packageName == null) return null
      return entries.firstOrNull { it.packageName == packageName }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
      return try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
      } catch (_: PackageManager.NameNotFoundException) {
        false
      }
    }
  }
}

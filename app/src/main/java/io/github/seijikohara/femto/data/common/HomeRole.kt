package io.github.seijikohara.femto.data.common

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.getSystemService

/**
 * Whether this app holds the HOME role, i.e. is the device's default home app.
 * Shared because several domains read it: diagnostics reports it, the updater
 * picks its post-install path by it (the home app may start an activity from
 * the background, though not always; see the updater's comeBack), and the
 * dashboard keeps the system back by it (see StayHomeOnBack).
 */
internal fun Context.holdsHomeRole(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        getSystemService<RoleManager>()?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } else {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName ==
            packageName
    }

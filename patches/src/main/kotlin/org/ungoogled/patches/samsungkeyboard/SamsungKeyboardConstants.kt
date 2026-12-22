package org.ungoogled.patches.samsungkeyboard

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object SamsungKeyboardConstants {
    /**
     * Samsung Keyboard ships inside One UI as a single system APK (/system/app/HoneyBoard), signed by Samsung and
     * sharing the user id android.uid.honeyboard. Pinned to measured versions: 5.9.40.75 from the user's Galaxy Z
     * Flip7, the rest from APKMirror ("Samsung Keyboard", samsung-honey-board). Samsung ships two builds under one
     * version name (versionCode ...300 / ...400); R8 renames classes in every build.
     */
    private fun keyboard(vararg targets: AppTarget) = Compatibility(
        name = "Samsung Keyboard",
        packageName = "com.samsung.android.honeyboard",
        apkFileType = ApkFileType.APK,
        appIconColor = 0x3E91FF,
        targets = targets.toList(),
    )

    val COMPATIBILITY_SAMSUNG_KEYBOARD = keyboard(
        AppTarget(version = "5.9.40.75", minSdk = 33),
        AppTarget(version = "5.9.40.48"),
        AppTarget(version = "5.9.40.12"),
        AppTarget(version = "5.9.40.11"),
        AppTarget(version = "5.9.40.6"),
        AppTarget(version = "5.9.30.97"),
        AppTarget(version = "5.9.30.95"),
        AppTarget(version = "5.9.30.90"),
    )

    // These resource and bytecode patches also check this exact build at execution time.
    val COMPATIBILITY_SAMSUNG_KEYBOARD_594075400 = keyboard(
        AppTarget(version = "5.9.40.75", versionCode = 594075400, minSdk = 33),
    )
}

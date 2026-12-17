extension {
    name = "extensions/samsungkeyboard.mpe"
}

android {
    namespace = "org.ungoogled.samsungkeyboard"

    sourceSets.getByName("main").java.srcDir(file("../../patches/src/main/java/org/ungoogled/honeyboardexport"))

    defaultConfig {
        // Samsung Keyboard 5.9 itself requires Android 13 (API 33).
        minSdk = 33
    }
}

// Plain Java, like the other extensions: keep the Kotlin stdlib out of the dex.
configurations.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    exclude(group = "org.jetbrains", module = "annotations")
}

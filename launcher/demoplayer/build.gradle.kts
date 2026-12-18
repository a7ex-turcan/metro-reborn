// A pretend music player, for trying the music tile and the now playing page on an emulator
// that has no music on it. It plays no sound: it only tells Android that a song is playing.
// Not part of the launcher and never shipped.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.a7exturcan.metroreborn.demoplayer"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.a7exturcan.metroreborn.demoplayer"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

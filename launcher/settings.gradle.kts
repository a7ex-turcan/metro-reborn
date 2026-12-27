pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "metro-reborn"
include(":app")
// A pretend music player for trying the launcher on an emulator. See demoplayer/build.gradle.kts.
include(":demoplayer")

include(":camera")
project(":camera").projectDir = file("../camera")
include(":keyboard")
project(":keyboard").projectDir = file("../keyboard")
include(":clock")
project(":clock").projectDir = file("../clock")
include(":phone")
project(":phone").projectDir = file("../phone")
include(":iris")
project(":iris").projectDir = file("../iris")
include(":settings")
project(":settings").projectDir = file("../settings")
include(":music")
project(":music").projectDir = file("../music")
include(":messages")
project(":messages").projectDir = file("../messages")
include(":setup")
project(":setup").projectDir = file("../setup")
include(":photos")
project(":photos").projectDir = file("../photos")
include(":people")
project(":people").projectDir = file("../people")
include(":calendar")
project(":calendar").projectDir = file("../calendar")
include(":weather")
project(":weather").projectDir = file("../weather")
include(":calculator")
project(":calculator").projectDir = file("../calculator")
include(":recorder")
project(":recorder").projectDir = file("../recorder")

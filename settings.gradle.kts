// Maven Central often turns GitHub's build machines away ("429 Too Many Requests"), so its
// libraries are fetched from Google's mirror of it first, falling back to Maven Central itself.
// This only affects downloading libraries for the build.
val mavenCentralMirror = "https://maven-central.storage-download.googleapis.com/maven2/"

pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven(mavenCentralMirror)
        mavenCentral()
        // NewPipe Extractor and its JSON parser are published through JitPack, which builds
        // them from their GitHub tags and commits. Only those are fetched from there.
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\.[Tt]eam[Nn]ew[Pp]ipe.*") }
        }
    }
}

rootProject.name = "Siphon"
include(":app")

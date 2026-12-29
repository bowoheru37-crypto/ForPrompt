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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // Prefer the Google-hosted Maven Central mirror for Robolectric artifacts to
    // reduce CI failures from Maven Central HTTP 429 responses. Maven Central
    // remains the fallback and source for all other dependency groups.
    maven {
      name = "RobolectricMavenCentralMirror"
      url = uri("https://maven-central.storage-download.googleapis.com/maven2")
      content {
        includeGroup("org.robolectric")
      }
    }
    mavenCentral()
  }
}

rootProject.name = "Forge Studio"

include(":app")

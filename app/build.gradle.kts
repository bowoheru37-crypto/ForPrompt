import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

/*
 * Lock all resolvable app configurations. CI resolves the dependency graph with
 * --write-locks and scans the generated lockfile with OSV-Scanner.
 */
dependencyLocking {
  lockAllConfigurations()
}

/*
 * Pin vulnerable transitive components to patched releases across the app's
 * runtime, unit-test, instrumentation and AGP-created configurations. Preserve
 * Guava's Android/JRE artifact flavor to avoid changing its API surface.
 */
configurations.configureEach {
  resolutionStrategy.eachDependency {
    when {
      requested.group == "com.google.guava" && requested.name == "guava" -> {
        val variant = if (requested.version?.endsWith("-android") == true) "android" else "jre"
        useVersion("33.7.2-$variant")
      }
      requested.group == "io.netty" -> useVersion("4.1.142.Final")
      requested.group == "org.apache.commons" && requested.name == "commons-lang3" ->
        useVersion("3.18.0")
      requested.group == "org.apache.httpcomponents" && requested.name == "httpclient" ->
        useVersion("4.5.13")
      requested.group == "org.bouncycastle" &&
        requested.name in setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on") ->
        useVersion("1.85")
    }
  }
}

// Release signing is supplied only by the build environment. Never fall back to a
// repository-local keystore or silently produce a release with incomplete credentials.
val releaseKeystorePath = providers.environmentVariable("KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("KEY_ALIAS").orNull ?: "upload"
val releaseKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull
val releaseSigningConfigured = !releaseKeystorePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

val releaseTaskRequested = gradle.startParameter.taskNames.any { taskName ->
  val taskLeaf = taskName.substringAfterLast(':').lowercase()
  taskLeaf.contains("release") || taskLeaf in setOf("build", "assemble", "bundle")
}
if (releaseTaskRequested) {
  check(
    releaseSigningConfigured &&
      rootProject.file(requireNotNull(releaseKeystorePath)).isFile
  ) {
    "Release signing is not configured. Supply KEYSTORE_PATH, STORE_PASSWORD, " +
      "KEY_PASSWORD, and (optionally) KEY_ALIAS through the build environment."
  }
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.aistudio.forgestudio.kvrpzx"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"
    // Embed the exact Actions checkout SHA in CI-built APKs; local builds stay explicitly unknown.
    val sourceRevision = providers.environmentVariable("GITHUB_SHA").orElse("unknown").get()
    buildConfigField("String", "SOURCE_REVISION", "\"$sourceRevision\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      storeFile = releaseKeystorePath?.let { rootProject.file(it) }
      storePassword = releaseStorePassword
      keyAlias = releaseKeyAlias
      keyPassword = releaseKeyPassword
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        // Robolectric downloads android-all independently of Gradle dependency resolution.
        it.systemProperty(
          "robolectric.dependency.repo.url",
          "https://maven-central.storage-download.googleapis.com/maven2"
        )
        it.systemProperty("robolectric.dependency.repo.id", "google-maven-central-mirror")
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Debug builds may intentionally run as local/offline-only when no Firebase project is
// configured. If a config file is supplied, validate that it belongs to this exact app.
// Release builds are Firebase-enabled and must never be produced with a missing or
// mismatched Android client configuration.
val firebaseConfigFile = rootProject.file("app/google-services.json")
val expectedFirebasePackage = android.defaultConfig.applicationId

fun validateFirebaseConfig(required: Boolean) {
  if (!firebaseConfigFile.isFile) {
    if (required) {
      throw GradleException(
        "Firebase release configuration is missing: app/google-services.json. " +
          "Register Android app $expectedFirebasePackage in the approved Firebase project " +
          "and provide its unmodified google-services.json through the secure build path."
      )
    }
    logger.lifecycle(
      "Firebase Android config absent; this build is local/offline-only. " +
        "Cloud Firebase features remain unavailable."
    )
    return
  }

  val root = groovy.json.JsonSlurper().parse(firebaseConfigFile) as? Map<*, *>
    ?: throw GradleException("Firebase config is not a JSON object.")
  val projectInfo = root["project_info"] as? Map<*, *>
    ?: throw GradleException("Firebase config is missing project_info.")
  val projectId = projectInfo["project_id"]?.toString()?.trim().orEmpty()
  if (projectId.isEmpty()) {
    throw GradleException("Firebase config is missing project_info.project_id.")
  }

  val clients = root["client"] as? List<*>
    ?: throw GradleException("Firebase config is missing the Android client list.")
  val matchingClient = clients
    .filterIsInstance<Map<*, *>>()
    .firstOrNull { client ->
      val clientInfo = client["client_info"] as? Map<*, *>
      val androidInfo = clientInfo?.get("android_client_info") as? Map<*, *>
      androidInfo?.get("package_name")?.toString() == expectedFirebasePackage
    }

  if (matchingClient == null) {
    val registeredPackages = clients.mapNotNull { client ->
      val clientInfo = (client as? Map<*, *>)?.get("client_info") as? Map<*, *>
      val androidInfo = clientInfo?.get("android_client_info") as? Map<*, *>
      androidInfo?.get("package_name")?.toString()
    }.distinct().sorted()
    throw GradleException(
      "Firebase config project '$projectId' has no Android client for " +
        "'$expectedFirebasePackage'. Registered packages: " +
        (registeredPackages.joinToString().ifEmpty { "(none)" })
    )
  }

  val appId = (matchingClient["client_info"] as? Map<*, *>)?.get("mobilesdk_app_id")
    ?.toString()?.trim().orEmpty()
  if (appId.isEmpty()) {
    throw GradleException("Matching Firebase Android client is missing mobilesdk_app_id.")
  }
  logger.lifecycle(
    "Firebase Android config validated for $expectedFirebasePackage (project $projectId)."
  )
}

val verifyFirebaseAndroidConfiguration = tasks.register("verifyFirebaseAndroidConfiguration") {
  group = "verification"
  description = "Validates optional Firebase config against the Android application ID."
  // The validator intentionally reads a local, operator-supplied JSON file through
  // the build script. It is a small configuration gate, not a cacheable task.
  notCompatibleWithConfigurationCache("Reads local Firebase configuration through the Gradle build script.")
  doLast { validateFirebaseConfig(required = false) }
}

val verifyFirebaseReleaseConfiguration = tasks.register("verifyFirebaseReleaseConfiguration") {
  group = "verification"
  description = "Requires a valid Firebase Android client before a release build."
  notCompatibleWithConfigurationCache("Reads local Firebase configuration through the Gradle build script.")
  doLast { validateFirebaseConfig(required = true) }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
  dependsOn(verifyFirebaseReleaseConfiguration)
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  kspTest(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

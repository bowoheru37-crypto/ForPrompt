import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import org.gradle.api.GradleException

// Release artifacts must never be produced with an absent or incomplete signing setup.
// Keep debug/test builds independent from release credentials.
val releaseSigningRequested = gradle.startParameter.taskNames.any { taskName ->
  when (taskName.substringAfterLast(':').lowercase()) {
    "assemblerelease", "bundlerelease" -> true
    else -> false
  }
}
if (releaseSigningRequested) {
  val releaseKeystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
  val releaseKeystoreExists = file(releaseKeystorePath).isFile
  val hasReleasePasswords = !System.getenv("STORE_PASSWORD").isNullOrBlank() &&
    !System.getenv("KEY_PASSWORD").isNullOrBlank()
  if (!releaseKeystoreExists || !hasReleasePasswords) {
    throw GradleException("Release signing is not configured.")
  }
}

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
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

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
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
  testOptions { unitTests { isIncludeAndroidResources = true } }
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

// Mirror .github/scripts/prepare-firebase-android-config.sh validation so local Gradle builds
// and CI share a single contract without relying on manual checks or skipped task warnings.
abstract class VerifyFirebaseAndroidConfigurationTask : org.gradle.api.DefaultTask() {
  @get:org.gradle.api.tasks.InputFile
  abstract val googleServicesJson: org.gradle.api.file.RegularFileProperty

  @get:org.gradle.api.tasks.Input
  abstract val applicationId: org.gradle.api.provider.Property<String>

  @org.gradle.api.tasks.TaskAction
  fun verify() {
    val configFile = googleServicesJson.get().asFile
    val expectedAppId = applicationId.get()
    if (!configFile.isFile) {
      throw GradleException(
        "Firebase Android configuration is missing at ${configFile.path}. " +
          "Provide app/google-services.json or FIREBASE_GOOGLE_SERVICES_JSON_BASE64."
      )
    }
    @Suppress("UNCHECKED_CAST")
    val root = groovy.json.JsonSlurper().parse(configFile) as? Map<String, Any?>
      ?: throw GradleException("Firebase Android config is not a valid JSON object.")
    @Suppress("UNCHECKED_CAST")
    val projectInfo = root["project_info"] as? Map<String, Any?>
    val projectId = projectInfo?.get("project_id") as? String
    if (projectId.isNullOrBlank()) {
      throw GradleException("Firebase Android config is missing project_info.project_id.")
    }
    @Suppress("UNCHECKED_CAST")
    val clients = root["client"] as? List<Map<String, Any?>>
      ?: throw GradleException("Firebase Android config is missing the client array.")
    val matchingClient = clients.firstOrNull { client ->
      @Suppress("UNCHECKED_CAST")
      val clientInfo = client["client_info"] as? Map<String, Any?>
      @Suppress("UNCHECKED_CAST")
      val androidInfo = clientInfo?.get("android_client_info") as? Map<String, Any?>
      androidInfo?.get("package_name") == expectedAppId
    } ?: throw GradleException(
      "Firebase Android config has no client matching applicationId $expectedAppId."
    )
    @Suppress("UNCHECKED_CAST")
    val clientInfo = matchingClient["client_info"] as? Map<String, Any?>
    val mobileSdkAppId = clientInfo?.get("mobilesdk_app_id") as? String
    if (mobileSdkAppId.isNullOrBlank()) {
      throw GradleException("Firebase Android config is missing client_info.mobilesdk_app_id.")
    }
    @Suppress("UNCHECKED_CAST")
    val apiKeys = (matchingClient["api_key"] as? List<Map<String, Any?>>).orEmpty()
    if (apiKeys.none { !(it["current_key"] as? String).isNullOrBlank() }) {
      throw GradleException("Firebase Android config has no current API key for $expectedAppId.")
    }
    @Suppress("UNCHECKED_CAST")
    val oauthClients = (matchingClient["oauth_client"] as? List<Map<String, Any?>>).orEmpty()
    val hasWebOauthClient = oauthClients.any { client ->
      val typeNum = client["client_type"] as? Number
      val clientId = client["client_id"] as? String
      typeNum?.toInt() == 3 && !clientId.isNullOrBlank()
    }
    if (!hasWebOauthClient) {
      throw GradleException(
        "Firebase Android config has no Web OAuth client (client_type 3); " +
          "Google Sign-In resource default_web_client_id cannot be generated."
      )
    }
    logger.lifecycle("Verified Firebase Android configuration for $expectedAppId (project $projectId).")
  }
}

tasks.register<VerifyFirebaseAndroidConfigurationTask>("verifyFirebaseAndroidConfiguration") {
  group = "verification"
  description = "Validates app/google-services.json matches applicationId and required Firebase/OAuth fields."
  googleServicesJson.set(layout.projectDirectory.file("google-services.json"))
  applicationId.set(android.defaultConfig.applicationId)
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
  // implementation(libs.converter.moshi)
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
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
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
  // "ksp"(libs.moshi.kotlin.codegen)
}

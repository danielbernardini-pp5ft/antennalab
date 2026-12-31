import java.time.Instant
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val defaultUpdateManifestUrl =
    "https://github.com/danielbernardini-pp5ft/antennalab/releases/latest/download/update.json"
// Configuração por ambiente, sem alterar o código: propriedade Gradle (-P) ou variável de ambiente.
fun configValue(property: String, envName: String): String? =
    (project.findProperty(property) as String?)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(envName)?.trim()?.takeIf { it.isNotEmpty() }
val updateManifestUrl = configValue("antennalabUpdateUrl", "ANTENNALAB_UPDATE_URL") ?: defaultUpdateManifestUrl
val diagnosticsEndpoint = configValue("antennalabDiagnosticsUrl", "ANTENNALAB_DIAGNOSTICS_URL") ?: ""
val appVersionCode = (project.findProperty("antennalabVersionCode") as String?)?.toIntOrNull() ?: 11
val appVersionName = (project.findProperty("antennalabVersionName") as String?)?.trim()?.takeIf { it.isNotEmpty() }
    ?: "0.3.8"
val buildDate = (project.findProperty("antennalabBuildDate") as String?)?.trim()?.takeIf { it.isNotEmpty() }
    ?: Instant.now().toString()

fun esc(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")

// Configuração de assinatura: lida de keystore.properties (fora do Git) ou de variáveis de ambiente.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
fun secret(name: String, envName: String): String? =
    (keystoreProps.getProperty(name) ?: System.getenv(envName))?.trim()?.takeIf { it.isNotEmpty() }

val releaseStoreFile = secret("storeFile", "KEYSTORE_FILE")
val releaseStorePassword = secret("storePassword", "KEYSTORE_PASSWORD")
val releaseKeyAlias = secret("keyAlias", "KEY_ALIAS")
val releaseKeyPassword = secret("keyPassword", "KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrEmpty() && !releaseStorePassword.isNullOrEmpty() &&
    !releaseKeyAlias.isNullOrEmpty() && !releaseKeyPassword.isNullOrEmpty()

android {
    namespace = "br.org.antennalab"
    compileSdk = 34

    defaultConfig {
        applicationId = "br.org.antennalab"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"${esc(updateManifestUrl)}\"")
        buildConfigField("String", "DIAGNOSTICS_ENDPOINT", "\"${esc(diagnosticsEndpoint)}\"")
        buildConfigField("String", "BUILD_DATE", "\"${esc(buildDate)}\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:protocol-sark100"))
    implementation(project(":device:api"))
    implementation(project(":device:sark100"))
    implementation(project(":device:simulator"))
    implementation(project(":feature:diagnostics"))
    implementation(project(":feature:updater"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("com.github.mik3y:usb-serial-for-android:3.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

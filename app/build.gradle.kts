import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}

val releaseStoreFile = (keystoreProperties.getProperty("storeFile")
    ?: System.getenv("LATKWAT_STORE_FILE"))?.takeIf { it.isNotBlank() }
val releaseStorePassword = (keystoreProperties.getProperty("storePassword")
    ?: System.getenv("LATKWAT_STORE_PASSWORD"))?.takeIf { it.isNotBlank() }
val releaseKeyAlias = (keystoreProperties.getProperty("keyAlias")
    ?: System.getenv("LATKWAT_KEY_ALIAS"))?.takeIf { it.isNotBlank() }
val releaseKeyPassword = (keystoreProperties.getProperty("keyPassword")
    ?: System.getenv("LATKWAT_KEY_PASSWORD"))?.takeIf { it.isNotBlank() }
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

val rawProxyBaseUrl = (providers.gradleProperty("latkwat.proxyBaseUrl").orNull
    ?: System.getenv("LATKWAT_PROXY_BASE_URL"))
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: "https://dl.htetoowai.me"
val proxyBaseUrl = rawProxyBaseUrl.trimEnd('/')
val escapedProxyBaseUrl = proxyBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "me.htetoowai.latkwat"
    compileSdk = 35

    defaultConfig {
        applicationId = "me.htetoowai.latkwat"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "0.6.0"
        buildConfigField("String", "PROXY_BASE_URL", "\"$escapedProxyBaseUrl\"")
    }

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    implementation(project(":core-ime"))
    implementation(project(":engine-en"))
    implementation(project(":engine-my"))
    implementation(project(":engine-ja"))
    implementation(project(":engine-ko"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mlkit.digital.ink.recognition)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

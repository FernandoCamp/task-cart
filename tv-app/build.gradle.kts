import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun escapeBuildConfigString(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\r", "\\r")
        .replace("\n", "\\n")

val tvLocalProps = Properties().apply {
    val propsFile = rootProject.file("tv-local.properties")
    if (propsFile.isFile) {
        propsFile.inputStream().use { load(it) }
    }
}

val defaultTvServerUrl: String = (
    System.getenv("HOMECORE_TV_URL")?.takeIf { it.isNotBlank() }
        ?: tvLocalProps.getProperty("HOMECORE_TV_URL")?.takeIf { it.isNotBlank() }
        ?: "http://192.168.0.56:8090"
    ).trim()

val defaultTvToken: String = (
    System.getenv("HOMECORE_TV_TOKEN")?.takeIf { it.isNotBlank() }
        ?: tvLocalProps.getProperty("HOMECORE_TV_TOKEN")?.takeIf { it.isNotBlank() }
        ?: ""
    ).trim()

val tvAbis: List<String> = (
    project.findProperty("tvAbis")
        ?.toString()
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.takeIf { it.isNotEmpty() }
        ?: listOf("armeabi-v7a", "arm64-v8a")
    )

android {
    namespace = "com.homecore.tv"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.homecore.tv"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += tvAbis
        }

        buildConfigField(
            "String",
            "DEFAULT_SERVER_URL",
            "\"${escapeBuildConfigString(defaultTvServerUrl)}\""
        )
        buildConfigField(
            "String",
            "DEFAULT_TV_TOKEN",
            "\"${escapeBuildConfigString(defaultTvToken)}\""
        )
    }

    val keystorePath = System.getenv("KEYSTORE_PATH")
    val keystorePassword = System.getenv("KEYSTORE_PASSWORD")
    val keyAliasValue = System.getenv("KEY_ALIAS")
    val keyPasswordValue = System.getenv("KEY_PASSWORD")
    val hasReleaseSigning = !keystorePath.isNullOrBlank() &&
        !keystorePassword.isNullOrBlank() &&
        !keyAliasValue.isNullOrBlank() &&
        !keyPasswordValue.isNullOrBlank() &&
        file(keystorePath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":feature-media"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.dev.jdtech.mpv.libmpv)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

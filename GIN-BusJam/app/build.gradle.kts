plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21"
}

android {
    namespace = "com.gincz.busjam"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gincz.busjam"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "v002"
    }

    val signing = listOf("STORE_FILE", "STORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
        .associateWith { providers.environmentVariable("BUSJAM_$it").orNull }
    if (signing.values.all { !it.isNullOrBlank() }) {
        signingConfigs.create("production") {
            storeFile = file(signing.getValue("STORE_FILE")!!)
            storePassword = signing.getValue("STORE_PASSWORD")
            keyAlias = signing.getValue("KEY_ALIAS")
            keyPassword = signing.getValue("KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("production")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation("junit:junit:4.13.2")
}

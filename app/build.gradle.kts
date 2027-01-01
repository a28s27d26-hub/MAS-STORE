plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mas.store"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables { useSupportLibrary = true }
    }

    flavorDimensions += "app"
    productFlavors {
        create("store") {
            dimension = "app"
            applicationId = "com.mas.store"
            resValue("string", "app_name", "MAS STORE")
            buildConfigField("boolean", "IS_ADMIN", "false")
        }
        create("admin") {
            dimension = "app"
            applicationId = "com.mas.store.admin"
            resValue("string", "app_name", "MAS ADMIN")
            buildConfigField("boolean", "IS_ADMIN", "true")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    val ks = rootProject.file("signing/mas-store.jks")
    signingConfigs {
        if (ks.exists()) {
            create("stable") {
                storeFile = ks
                storePassword = System.getenv("KS_PASS") ?: "masstore2027"
                keyAlias = System.getenv("KS_ALIAS") ?: "masstore"
                keyPassword = System.getenv("KS_PASS") ?: "masstore2027"
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            if (ks.exists()) signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            if (ks.exists()) signingConfig = signingConfigs.getByName("stable")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime:2.9.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
}

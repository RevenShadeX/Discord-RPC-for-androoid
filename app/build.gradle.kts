plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val discordSdkAar = file("libs/discord_partner_sdk.aar")
val discordSdkAvailable = discordSdkAar.exists()

android {
    namespace = "cc.revenshadex.rvnxrpc"
    compileSdk = 35

    defaultConfig {
        applicationId = "cc.revenshadex.rvnxrpc"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.2.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        // Required for the Discord Social SDK AAR's Prefab C++ package.
        prefab = true
    }

    if (discordSdkAvailable) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/discordrpc/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    // Discord's proprietary AAR is supplied by the developer, never downloaded by CI.
    if (discordSdkAvailable) {
        implementation(files("libs/discord_partner_sdk.aar"))
    }
}

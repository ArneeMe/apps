plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val nokkel = System.getenv("NOKKEL_FIL")
val versjon = 100 + ((findProperty("versjon.waddle") as String?)?.toInt() ?: 0)
val waddleos = file(System.getenv("WADDLEOS") ?: "../../waddleos")
val cmakeFil = listOf("phone/cpp", "phone/app/src/main/cpp").map { waddleos.resolve("$it/CMakeLists.txt") }.firstOrNull { it.exists() }

android {
    namespace = "me.arnee.waddle"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "me.arnee.waddle"
        minSdk = 26
        targetSdk = 35
        versionCode = versjon
        versionName = versjon.toString()
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    if (cmakeFil != null) {
        externalNativeBuild {
            cmake {
                path = cmakeFil
                version = "3.22.1"
            }
        }
    }

    signingConfigs {
        if (nokkel != null) {
            create("release") {
                storeFile = file(nokkel)
                storePassword = System.getenv("NOKKEL_PASSORD")
                keyAlias = System.getenv("NOKKEL_ALIAS")
                keyPassword = System.getenv("NOKKEL_PASSORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            if (nokkel != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":felles"))
}

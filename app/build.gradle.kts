import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

layout.buildDirectory = file("${rootProject.projectDir}/build/app")

val releaseSigningProperties = Properties().apply {
    val propertiesFile = rootProject.file("local.properties")
    if (propertiesFile.exists()) propertiesFile.inputStream().use(::load)
}

android {
    namespace = "com.janioofi.minhasfinancas"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.janioofi.minhasfinancas"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.create("release") {
                val storePath = releaseSigningProperties.getProperty("RELEASE_STORE_FILE")
                    ?: error("Configure RELEASE_STORE_FILE em local.properties para assinar a release.")
                storeFile = rootProject.file(storePath)
                storePassword = releaseSigningProperties.getProperty("RELEASE_STORE_PASSWORD")
                    ?: error("Configure RELEASE_STORE_PASSWORD em local.properties.")
                keyAlias = releaseSigningProperties.getProperty("RELEASE_KEY_ALIAS")
                    ?: error("Configure RELEASE_KEY_ALIAS em local.properties.")
                keyPassword = releaseSigningProperties.getProperty("RELEASE_KEY_PASSWORD")
                    ?: error("Configure RELEASE_KEY_PASSWORD em local.properties.")
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        jvmToolchain(21)
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.compose.activity)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.postgresql.jdbc)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
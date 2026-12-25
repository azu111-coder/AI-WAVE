import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.aiwave.app"

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = "iway-upload"
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileSdk = 36

    buildFeatures {
        compose = true
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.aiwave.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "0.2"
        buildConfigField("String", "SUPABASE_URL", "\"https://czapaetcunoiqjeoiobl.supabase.co\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"sb_publishable_Wjdx7gJkYStGvAFS-DpLgg_5Ea5DxXs\"")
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
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("androidx.media3:media3-ui:1.11.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}


// Bundle the open-source Pixelify Sans font locally (Latin + Cyrillic).
// Pinning the upstream commit keeps CI builds reproducible.
val pixelifyFontFile = layout.projectDirectory.file("src/main/res/font/pixelify_sans.ttf").asFile
val pixelifyLicenseFile = layout.projectDirectory.file("src/main/assets/licenses/PixelifySans-OFL.txt").asFile

val downloadPixelifyFont by tasks.registering {
    outputs.files(pixelifyFontFile, pixelifyLicenseFile)
    doLast {
        if (!pixelifyFontFile.exists()) {
            pixelifyFontFile.parentFile.mkdirs()
            URL("https://cdn.jsdelivr.net/gh/google/fonts@ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/pixelifysans/PixelifySans%5Bwght%5D.ttf")
                .openStream().use { input ->
                    pixelifyFontFile.outputStream().use { output -> input.copyTo(output) }
                }
        }
        if (!pixelifyLicenseFile.exists()) {
            pixelifyLicenseFile.parentFile.mkdirs()
            URL("https://cdn.jsdelivr.net/gh/google/fonts@ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/pixelifysans/OFL.txt")
                .openStream().use { input ->
                    pixelifyLicenseFile.outputStream().use { output -> input.copyTo(output) }
                }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadPixelifyFont)
}

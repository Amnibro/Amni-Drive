import java.util.Properties
plugins {
    id("com.android.application")
}
val ksFile = listOfNotNull(
    System.getenv("AMNI_DRIVE_SIGNING"),
    rootProject.file("keystore.properties").path,
    "${System.getProperty("user.home")}/.config/amni/signing/android/amni-drive.properties"
).map(::File).firstOrNull { it.exists() }
val ksProp = Properties().apply { ksFile?.inputStream()?.use { load(it) } }
android {
    namespace = "com.amni.drive"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.amni.drive"
        minSdk = 26
        targetSdk = 36
        versionCode = 149
        versionName = "3.1.5"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            buildConfigField("boolean", "NON_SCREENSHARE_DRM", "false")
        }
        create("drm") {
            dimension = "edition"
            applicationIdSuffix = ".drm"
            buildConfigField("boolean", "NON_SCREENSHARE_DRM", "true")
        }
    }
    bundle {
        language { enableSplit = false }
        density { enableSplit = false }
        abi { enableSplit = false }
    }
    signingConfigs {
        create("release") {
            storeFile = ksProp.getProperty("storeFile")?.let { file(it) }
            storePassword = ksProp.getProperty("storePassword", "")
            keyAlias = ksProp.getProperty("keyAlias", "")
            keyPassword = ksProp.getProperty("keyPassword", "")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
            signingConfig = if (ksFile != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isDebuggable = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all { it.systemProperty("java.library.path", "${projectDir}/build/helium-host") }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}
configurations.all {
    exclude(group = "org.jetbrains.kotlin")
    exclude(group = "org.jetbrains", module = "annotations")
    exclude(group = "androidx.annotation")
}
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.github.MuntashirAkon.spake2-java:spake2-android:2.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

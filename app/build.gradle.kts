import java.util.Properties

plugins {
    // AGP 9 compiles Kotlin itself, so the separate kotlin-android plugin is no longer applied.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Each environment ("flavor") has its own Supabase project and its own app id:
//   local       the Supabase stack on this computer  (local.properties: supabase.*)
//   staging     the hosted test project              (local.properties: staging.supabase.*)
//   production  the hosted live project              (set by the deploy workflow only)
// CI passes hosted values as -P<environment>.supabase.url / .publishableKey.
// Only the publishable (anon) key belongs in the app; never the secret key.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun setting(name: String): String =
    (providers.gradleProperty(name).orNull ?: localProps.getProperty(name, "")).trim()

// the release signing key is only present in the deploy workflow
val keystoreFile: String? = System.getenv("ANDROID_KEYSTORE_FILE")

android {
    namespace = "com.example.carelink"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.carelink"
        minSdk = 24
        targetSdk = 36
        // every deployment gets a higher number; Android refuses to install a lower one
        versionCode = setting("carelink.versionCode").toIntOrNull() ?: 1
        versionName = setting("carelink.versionName").ifEmpty { "1.0-dev" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    flavorDimensions += "environment"
    productFlavors {
        fun com.android.build.api.dsl.ApplicationProductFlavor.supabase(prefix: String) {
            buildConfigField("String", "SUPABASE_URL", "\"${setting("${prefix}supabase.url")}\"")
            buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${setting("${prefix}supabase.publishableKey")}\"")
        }
        // different app ids, so all three can be installed side by side
        create("local") {
            dimension = "environment"
            isDefault = true
            applicationIdSuffix = ".local"
            supabase("")
        }
        create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            supabase("staging.")
        }
        create("production") {
            dimension = "environment"
            supabase("production.")
        }
    }

    signingConfigs {
        if (keystoreFile != null) create("release") {
            storeFile = file(keystoreFile)
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

androidComponents {
    // no local release build, and no debuggable app that talks to production
    beforeVariants { variant ->
        if (variant.name == "localRelease" || variant.name == "productionDebug") variant.enable = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.ktor.client.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

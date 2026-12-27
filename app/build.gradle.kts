import java.util.Properties
import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

/**
 * Optional second Firebase project used only to sync watched episodes.
 * Drop that project's google-services.json at app/watched-sync.json; without it sync is disabled.
 */
val watchedSync: Map<String, String> = run {
    val f = file("watched-sync.json")
    if (!f.exists()) return@run emptyMap()
    @Suppress("UNCHECKED_CAST")
    val json = JsonSlurper().parse(f) as Map<String, Any?>
    val project = json["project_info"] as Map<*, *>
    @Suppress("UNCHECKED_CAST")
    val clients = json["client"] as List<Map<*, *>>
    val client = clients.firstOrNull {
        ((it["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>)["package_name"] == "com.axiel7.tioanime3"
    } ?: clients.first()
    mapOf(
        "projectId" to project["project_id"] as String,
        "appId" to (client["client_info"] as Map<*, *>)["mobilesdk_app_id"] as String,
        "apiKey" to ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"] as String,
    )
}

// Secrets kept out of git: read from local.properties (tioanime.auth=...).
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.axiel7.tioanime3"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.axiel7.tioanime3"
        minSdk = 21
        targetSdk = 35
        versionCode = 37
        versionName = "3.2.0"
        vectorDrawables.useSupportLibrary = true
        multiDexEnabled = true
        buildConfigField("String", "WATCHED_PROJECT_ID", "\"${watchedSync["projectId"].orEmpty()}\"")
        buildConfigField("String", "WATCHED_APP_ID", "\"${watchedSync["appId"].orEmpty()}\"")
        buildConfigField("String", "WATCHED_API_KEY", "\"${watchedSync["apiKey"].orEmpty()}\"")
        buildConfigField("String", "TIOANIME_AUTH", "\"${localProps.getProperty("tioanime.auth", "")}\"")
        // Testing only: `gradlew assembleDebug -PdashForceVoe=true` skips YourUpload so dash uses Voe.
        buildConfigField("boolean", "DASH_FORCE_VOE", (project.findProperty("dashForceVoe") == "true").toString())
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        buildConfig = true
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    // AndroidX / Material (same libraries as the original APK, current versions)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.viewpager:viewpager:1.0.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("androidx.multidex:multidex:2.0.1")
    implementation("com.google.android.material:material:1.12.0")

    // Networking
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Images
    implementation("io.coil-kt:coil:2.7.0")

    // Player (ExoPlayer 2.13 -> Media3) + Cast
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")
    implementation("androidx.media3:media3-cast:1.5.0")
    implementation("com.google.android.gms:play-services-cast-framework:22.0.0")

    // UI extras
    implementation("com.github.skydoves:balloon:1.6.12")
    implementation("me.zhanghai.android.fastscroll:library:1.3.0")

    // Push / Firebase
    implementation("com.onesignal:OneSignal:5.1.26")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-config")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-firestore") // watched-episodes sync (second project)
}

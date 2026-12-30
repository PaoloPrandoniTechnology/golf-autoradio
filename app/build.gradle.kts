import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Facoltativi e mai su git: la chiave di firma, la stessa di Auto OBD, in ../chiavi; l'indirizzo di Home Assistant in local.properties (casa.url).
val chiavi = rootProject.file("../chiavi")
val firma = Properties().apply {
    File(chiavi, "auto-obd-keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val casa = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }.getProperty("casa.url", "")
// il codice in comune con Auto OBD, scaricato in una cartella accanto a questa
val comune = listOf("../05-auto/comune", "../auto-obd/comune").map(rootProject::file).let { l -> checkNotNull(l.firstOrNull { it.exists() }) { "Manca Auto OBD: scarica la repository auto-obd accanto a questa cartella" } }

android {
    namespace = "org.prandoni.autoradio"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.prandoni.autoradio"
        minSdk = 24
        // 28 apposta: sulle radio Android basta un servizio in primo piano semplice e l'app non passa dal Play Store
        targetSdk = 28
        versionCode = 16
        versionName = "2.13"
        buildConfigField("String", "CASA", "\"$casa\"")
    }
    signingConfigs {
        create("casa") {
            firma.getProperty("storeFile")?.let { storeFile = File(chiavi, it) }
            storePassword = firma.getProperty("storePassword")
            keyAlias = firma.getProperty("keyAlias")
            keyPassword = firma.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (firma.isEmpty) "debug" else "casa")     // senza chiave propria va bene quella di prova di Android Studio
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true; compose = true }
    lint { checkReleaseBuilds = false }
    sourceSets["main"].java.srcDir(comune)       // canale cifrato e plancia, gli stessi file di Auto OBD
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")   // mappa dei viaggi, come in Auto OBD
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

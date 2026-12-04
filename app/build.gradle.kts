import java.util.Properties

plugins {
    id("com.android.application") version "8.5.2"
    id("org.jetbrains.kotlin.android") version "1.9.24"
}

android {
    namespace = "home.hermenegildo.quemo"
    compileSdk = 34

    defaultConfig {
        applicationId = "home.hermenegildo.quemo"
        minSdk = 26              // burbuja de ventana propia (TYPE_APPLICATION_OVERLAY)
        targetSdk = 34
        versionCode = 17
        versionName = "1.7"

        // La URL y el token entran al compilar, desde local.properties (nunca al repositorio)
        val props = Properties()
        val f = rootProject.file("local.properties")
        if (f.exists()) f.inputStream().use { props.load(it) }
        buildConfigField("String", "QUEMO_BASE_URL", "\"${props.getProperty("quemo.baseUrl") ?: ""}\"")
        buildConfigField("String", "QUEMO_TOKEN", "\"${props.getProperty("quemo.token") ?: ""}\"")
        // el almacén de la persona, para que el campo venga relleno (se puede cambiar en la app)
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    testImplementation("junit:junit:4.13.2")
    // org.json de verdad en las pruebas: el de Android es un doble que no hace nada
    testImplementation("org.json:json:20240303")
}

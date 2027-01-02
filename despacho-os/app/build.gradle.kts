import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "br.com.despachoos"
    compileSdk = 35
    defaultConfig {
        applicationId = "br.com.despachoos"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "1.13"
        // O nome do grupo também fica fora do repositório; vazio, a pessoa escreve em Ajustes.
        buildConfigField("String", "GRUPO", "\"${System.getenv("DESPACHO_GRUPO").orEmpty()}\"")
    }
    // A chave de assinatura fica fora do repositório (que é público).
    val chave = System.getenv("DESPACHO_KEYSTORE")
    signingConfigs {
        if (chave != null) create("release") {
            storeFile = file(chave)
            storePassword = System.getenv("DESPACHO_SENHA")
            keyAlias = "despacho"
            keyPassword = System.getenv("DESPACHO_SENHA")
        }
    }
    // "completa" lê o grupo sozinha; "manual" só cadastra por colar, compartilhar ou conversa exportada.
    flavorDimensions += "leitura"
    productFlavors {
        create("completa") { dimension = "leitura"; buildConfigField("boolean", "LEITURA", "true") }
        create("manual") { dimension = "leitura"; versionNameSuffix = "-manual"; buildConfigField("boolean", "LEITURA", "false") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxParallelForks = 2 }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.01.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    testImplementation(platform("androidx.compose:compose-bom:2025.01.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}

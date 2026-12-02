import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Credenciais de assinatura ficam FORA do projeto (~/.android-keys ou ZION_KEYSTORE_PROPS).
val keystorePropsFile = File(
    System.getenv("ZION_KEYSTORE_PROPS")
        ?: "${System.getProperty("user.home")}/.android-keys/zion-clientes.properties"
)
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) keystorePropsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.systekna.zion.clientes"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.systekna.zion.clientes"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "0.5.1"
    }

    signingConfigs {
        create("release") {
            if (keystorePropsFile.isFile) {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

// Só o build de release exige o arquivo de assinatura; debug segue funcionando sem ele.
gradle.taskGraph.whenReady {
    val pedeRelease = allTasks.any { it.project == project && it.name.contains("Release") && it.name.startsWith("assemble", true) || it.name.startsWith("bundle") && it.name.contains("Release") }
    if (pedeRelease && !keystorePropsFile.isFile) {
        throw GradleException(
            "Assinatura de release indisponível: arquivo ${keystorePropsFile.path} não existe. " +
                "Crie-o (storeFile, storePassword, keyAlias, keyPassword) ou defina ZION_KEYSTORE_PROPS."
        )
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // SQLite real na JVM só para testar a migração v1 para v2 (não entra no APK).
    testImplementation(libs.sqlite.jdbc)
}

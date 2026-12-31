plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "br.com.rotadagestao"
    compileSdk = 36

    defaultConfig {
        applicationId = "br.com.rotadagestao"
        minSdk = 26
        targetSdk = 36  // Play Store exige Android 16 (API 36) para apps novos desde 31/08/2026
        // versionCode = número da compilação no GitHub (sempre maior que o anterior => nunca há downgrade).
        // Fora do GitHub usa o valor fixo abaixo.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 3
        versionName = "1.5.0"
        // Repositório do atualizador (usado só na versão "github", ver productFlavors).
        buildConfigField("String", "UPDATE_REPO", "\"tailsbr13-cmd/Rota-da-Gest-o\"")
        // Central de Suporte: endereço do serviço de envio (Google Apps Script). Vazio = abre o app de e-mail.
        // Endereço padrão abaixo; para trocar sem mexer no código, crie a variável RG_SUPPORT_URL no GitHub (Actions > Variables).
        val supportUrl = System.getenv("RG_SUPPORT_URL")?.trim()?.takeIf { it.isNotEmpty() }
            ?: "https://script.google.com/macros/s/AKfycbzTNUC_nXb7aggbtqUWnh-_pcK72RdYC0nJRcVm2QZKQ-XIK1pNbe47QFjQJeS6FiPk/exec"
        buildConfigField("String", "SUPPORT_URL", "\"" + supportUrl + "\"")
    }

    // Duas versões do mesmo app:
    //  - play:   publicada na Google Play. SEM autoatualização e SEM permissão de instalar apps (política da loja).
    //  - github: APK de testes distribuído pelo GitHub Releases, com o atualizador automático.
    flavorDimensions += "distribuicao"
    productFlavors {
        create("play") {
            dimension = "distribuicao"
            buildConfigField("boolean", "UPDATER_ENABLED", "false")
        }
        create("github") {
            dimension = "distribuicao"
            buildConfigField("boolean", "UPDATER_ENABLED", "true")
        }
    }

    // Assinatura da versão final (Play Store): configure os "secrets" no GitHub (ver PUBLICAR-NA-PLAY.md).
    val ksFile = System.getenv("RG_KEYSTORE_FILE")
    signingConfigs {
        // Chave fixa de teste: assim cada APK novo instala POR CIMA do anterior, sem perder os dados.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (ksFile != null && file(ksFile).exists()) {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("RG_KEYSTORE_PASSWORD")
                // O nome (alias) não é segredo: usa "rota-upload" se o secret não existir.
                keyAlias = System.getenv("RG_KEY_ALIAS")?.trim()?.takeIf { it.isNotEmpty() } ?: "rota-upload"
                // Na chave gerada para o projeto, a senha da chave é a mesma do arquivo.
                keyPassword = System.getenv("RG_KEY_PASSWORD")?.takeIf { it.isNotEmpty() } ?: System.getenv("RG_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        // Robolectric baixa o "android-all" na primeira execução: usa o espelho do Maven Central
        // mantido pelo Google (mais estável) e o cache ~/.m2 entre compilações (ver workflow).
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.systemProperty("robolectric.dependency.repo.id", "google-maven-central")
            // Capturas da Play Store (StoreScreenshotsTest): só quando RG_SCREENSHOTS=true.
            it.systemProperty("rg.screenshots", System.getenv("RG_SCREENSHOTS") ?: "false")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    implementation("androidx.documentfile:documentfile:1.0.1")

    testImplementation("junit:junit:4.13.2")
    // Testes de migração do banco com SQLite real (Robolectric)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    // Capturas de tela da loja a partir das telas reais (Compose + Robolectric)
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

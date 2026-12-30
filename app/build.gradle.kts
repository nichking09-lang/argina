plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Valori che cambiano tra prova e pubblicazione: arrivano dall'ambiente (GitHub Actions) e,
// se mancano, si usano valori di PROVA che non possono incassare nulla.
fun env(name: String, fallback: String): String = System.getenv(name)?.takeIf { it.isNotBlank() } ?: fallback

// Versione di PROVA con tutto sbloccato: mostra abbonamento e annunci (solo di prova) ma non limita niente.
val unlimited = env("MURO_UNLIMITED", "false") == "true"
val admobAppId = if (unlimited) "ca-app-pub-3940256099942544~3347511713" else env("ADMOB_APP_ID", "ca-app-pub-3940256099942544~3347511713")
val admobRewarded = if (unlimited) "ca-app-pub-3940256099942544/5224354917" else env("ADMOB_REWARDED_ID", "ca-app-pub-3940256099942544/5224354917")
val privacyUrl = env("MURO_PRIVACY_URL", "https://example.com/privacy")
val termsUrl = env("MURO_TERMS_URL", "https://example.com/terms")
val supportMail = env("MURO_SUPPORT_EMAIL", "support@example.com")
val skuMonthly = env("MURO_SKU_MONTHLY", "pro_monthly")
val skuYearly = env("MURO_SKU_YEARLY", "pro_yearly")
val monetization = unlimited || env("MURO_MONETIZATION", "false") == "true"
val keystorePath = System.getenv("MURO_STORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "it.muro.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "it.argina.app"
        minSdk = 26
        targetSdk = 36
        versionCode = env("VERSION_CODE", "1").toInt()
        versionName = env("VERSION_NAME", "1.0.0") + (if (unlimited) "-prova" else "")
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_REWARDED", "\"$admobRewarded\"")
        buildConfigField("boolean", "MONETIZATION", monetization.toString())
        buildConfigField("boolean", "UNLIMITED", unlimited.toString())
        buildConfigField("String", "PRIVACY_URL", "\"$privacyUrl\"")
        buildConfigField("String", "TERMS_URL", "\"$termsUrl\"")
        buildConfigField("String", "SUPPORT_MAIL", "\"$supportMail\"")
        buildConfigField("String", "SKU_MONTHLY", "\"$skuMonthly\"")
        buildConfigField("String", "SKU_YEARLY", "\"$skuYearly\"")
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (keystorePath != null) {
            create("upload") {
                storeFile = file(checkNotNull(keystorePath))
                storePassword = System.getenv("MURO_STORE_PASSWORD")
                keyAlias = System.getenv("MURO_KEY_ALIAS")
                keyPassword = System.getenv("MURO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystorePath != null) signingConfigs.getByName("upload") else signingConfigs.getByName("debug")
        }
    }

    // Le lingue dell'app si scelgono dentro l'app: nessuna divisione per lingua nel bundle.
    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")
    implementation("com.android.billingclient:billing:7.1.1")
}

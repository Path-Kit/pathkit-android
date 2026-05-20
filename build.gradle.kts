// PathKit Android SDK — Kotlin library, no transitive deps beyond kotlin-stdlib + coroutines.

plugins {
    id("com.android.library") version "8.5.0"
    kotlin("android") version "2.0.0"
    `maven-publish`
}

android {
    namespace = "dev.pathkit"
    compileSdk = 34

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("proguard-consumer-rules.pro")
    }

    buildFeatures {
        buildConfig = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
            withJavadocJar()
        }
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = "dev.pathkit"
            artifactId = "pathkit-android"
            version = "0.1.0"
            afterEvaluate { from(components["release"]) }
            pom {
                name.set("PathKit Android SDK")
                description.set("Deferred deep links + attribution + native share. Branch replacement.")
                url.set("https://pathkit.dev")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }
            }
        }
    }
}

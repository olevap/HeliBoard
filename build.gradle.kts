// Top-level build file where you can add configuration options common to all sub-projects/modules.

buildscript {
    val kotlinVersion = "2.4.0"
    repositories {
        google() // Tastiera BB: prima google, così il plugin Android non passa da Maven Central (errori 429)
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:9.1.1")
        classpath(kotlin("gradle-plugin", version = kotlinVersion))

        // NOTE: Do not place your application dependencies here; they belong
        // in the individual module build.gradle files
    }
}

allprojects {
    repositories {
        // Tastiera BB: LanguageTool è compilato per la versione "jre" di Guava. Con i metadati Gradle,
        // su Android verrebbe scelta la versione "android", incompatibile (es. Supplier). Per Guava si usa
        // quindi il solo file POM, così vale la versione indicata (33.5.0-jre).
        exclusiveContent {
            forRepository {
                maven("https://repo.maven.apache.org/maven2") {
                    name = "MavenCentralGuavaPomOnly"
                    metadataSources { mavenPom(); artifact(); ignoreGradleMetadataRedirection() }
                }
            }
            filter { includeModule("com.google.guava", "guava") }
        }
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

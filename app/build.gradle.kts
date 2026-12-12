import com.android.build.api.variant.ApplicationVariant
import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * Tastiera BB: dentro LanguageTool le chiamate regex vengono reindirizzate a RegexCompat,
 * che adatta le espressioni di Java desktop al motore ICU di Android (es. toglie "(?U)"),
 * e le opzioni dei parser XML a XmlCompat, che ignora quelle che il parser di Android non conosce.
 */
abstract class RegexCompatFactory : AsmClassVisitorFactory<InstrumentationParameters.None> {
    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor =
        object : ClassVisitor(Opcodes.ASM9, nextClassVisitor) {
            override fun visitMethod(access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?): MethodVisitor {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                return object : MethodVisitor(Opcodes.ASM9, mv) {
                    override fun visitMethodInsn(opcode: Int, owner: String, name: String, desc: String, isInterface: Boolean) {
                        val helper = "helium314/keyboard/latin/grammar/RegexCompat"
                        val xml = "helium314/keyboard/latin/grammar/XmlCompat"
                        if (opcode == Opcodes.INVOKESTATIC && owner == "java/util/regex/Pattern" && (name == "compile" || name == "matches")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, helper, name, desc, false)
                        } else if (opcode == Opcodes.INVOKEVIRTUAL && owner == "java/lang/String"
                            && name in setOf("matches", "replaceAll", "replaceFirst", "split") && desc.startsWith("(Ljava/lang/String;")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, helper, "s_$name", "(Ljava/lang/String;" + desc.substring(1), false)
                        } else if (owner == "org/xml/sax/XMLReader" && (name == "setFeature" || name == "setProperty")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, xml, "xr_$name", "(Lorg/xml/sax/XMLReader;" + desc.substring(1), false)
                        } else if (owner == "javax/xml/parsers/SAXParser" && name == "setProperty") {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, xml, "sp_setProperty", "(Ljavax/xml/parsers/SAXParser;" + desc.substring(1), false)
                        } else if (owner == "javax/xml/parsers/SAXParserFactory" && (name == "setFeature" || name == "setXIncludeAware")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, xml, "spf_$name", "(Ljavax/xml/parsers/SAXParserFactory;" + desc.substring(1), false)
                        } else if (owner == "javax/xml/parsers/DocumentBuilderFactory" && (name == "setFeature" || name == "setXIncludeAware" || name == "setAttribute")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, xml, "dbf_$name", "(Ljavax/xml/parsers/DocumentBuilderFactory;" + desc.substring(1), false)
                        } else {
                            super.visitMethodInsn(opcode, owner, name, desc, isInterface)
                        }
                    }
                }
            }
        }

    override fun isInstrumentable(classData: ClassData) =
        classData.className.startsWith("org.languagetool.") || classData.className.startsWith("net.loomchild.")
}

plugins {
    id("com.android.application")
    kotlin("plugin.serialization") version "2.4.0"
    kotlin("plugin.compose") version "2.4.0"
}

android {
    compileSdk = 37

    defaultConfig {
        applicationId = "olevap.tastierabb"
        minSdk = 26 // Tastiera BB: niente desugaring dei metodi di interfaccia, che rompeva fastutil (LanguageTool)
        targetSdk = 37
        versionCode = 4304
        versionName = "4.3-bb4"
        ndk {
            abiFilters.clear()
            abiFilters.addAll(listOf("arm64-v8a")) // Tastiera BB: solo telefoni a 64 bit (CMF Phone 1, P40)
        }
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }

    signingConfigs {
        create("tastierabb") {
            storeFile = file("tastierabb.jks")
            storePassword = "tastierabb"
            keyAlias = "tastierabb"
            keyPassword = "tastierabb"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("tastierabb")
            isMinifyEnabled = true
            isShrinkResources = false
            isDebuggable = false
            isJniDebuggable = false
        }
        create("nouserlib") { // same as release, but does not allow the user to provide a library
            isMinifyEnabled = true
            isShrinkResources = false
            isDebuggable = false
            isJniDebuggable = false
        }
        debug {
            // "normal" debug has minify for smaller APK to fit the GitHub 25 MB limit when zipped
            // and for better performance in case users want to install a debug APK
            isMinifyEnabled = true
            ndk { abiFilters += "x86_64" } // Tastiera BB: per il test sull'emulatore
            isJniDebuggable = false
            applicationIdSuffix = ".debug"
        }
        create("runTests") { // build variant for running tests on CI that skips tests known to fail
            isMinifyEnabled = false
            isJniDebuggable = false
        }
        create("debugNoMinify") { // for faster builds in IDE
            isDebuggable = true
            isMinifyEnabled = false
            isJniDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".debug"
            //isDefault = true // would be nice as default, but breaks unit test handling in Android Studio
        }

        androidComponents.onVariants { variant: ApplicationVariant ->
            variant.instrumentation.transformClassesWith(RegexCompatFactory::class.java, InstrumentationScope.ALL) {}
            if (variant.buildType == "debug") {
                // got a little too big for GitHub after some dependency upgrades, so we remove the largest dictionary
                variant.androidResources.ignoreAssetsPatterns = listOf("main_ro.dict")
                variant.proguardFiles = emptyList()
                //noinspection ProguardAndroidTxtUsage we intentionally use the "normal" file here
                variant.proguardFiles.add(project.layout.buildDirectory.file(project.buildFile.parent + "/dontoptimize.pro"))
                variant.proguardFiles.add(project.layout.buildDirectory.file(project.buildFile.parent + "/proguard-rules.pro"))
            }
            variant.outputs.forEach { output ->
                if (output is com.android.build.api.variant.impl.VariantOutputImpl) {
                    output.outputFileName = "TastieraBB_${defaultConfig.versionName}-${variant.buildType}.apk"
                }
            }
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }

    externalNativeBuild {
        ndkBuild {
            path = File("src/main/jni/Android.mk")
        }
    }
    ndkVersion = "28.0.13004108"

    packaging {
        jniLibs {
            // shrinks APK by 3 MB, zipped size unchanged
            useLegacyPackaging = true
        }
        resources {
            // file duplicati nelle librerie di LanguageTool
            excludes += listOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST",
                "META-INF/*.md", "META-INF/maven/**", "META-INF/versions/**/module-info.class", "module-info.class",
                "META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/*.txt")
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // see https://github.com/HeliBorg/HeliBoard/issues/477
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    namespace = "helium314.keyboard.latin"
    lint {
        abortOnError = true
        // commons-logging (usata da LanguageTool) ha le stesse classi della vecchia libreria Apache
        // di Android, che dalle versioni recenti non è più visibile alle app: nessun conflitto reale
        disable += "DuplicatePlatformClasses"
    }
}

configurations.all {
    resolutionStrategy.force("com.google.guava:guava:33.5.0-jre") // Tastiera BB: LanguageTool
}

dependencies {
    // androidx
    implementation("androidx.core:core-ktx:1.17.0") // 1.18.0 requires minSdk 23
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.autofill:autofill:1.3.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")

    // kotlin
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    // compose
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(platform("androidx.compose:compose-bom:2025.11.01")) // newer requires minSdk 23
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    "debugNoMinifyImplementation"("androidx.compose.ui:ui-tooling")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("sh.calvin.reorderable:reorderable:3.1.0") // for easier re-ordering
    implementation("com.github.skydoves:colorpicker-compose:1.1.3") // for user-defined colors, newer requires minSdk 23

    // Tastiera BB: controllo grammaticale offline (LanguageTool, LGPL 2.1).
    // Le dipendenze escluse servono solo al server, ai controlli remoti o ad altre lingue
    // (verificato caricando l'italiano senza di esse).
    implementation("org.languagetool:language-it:6.8") {
        exclude(group = "net.loomchild", module = "segment") // copia adattata ad Android in src/main/java/net/loomchild
        exclude(group = "io.grpc", module = "grpc-netty-shaded")
        exclude(group = "io.grpc", module = "grpc-core")
        exclude(group = "io.grpc", module = "grpc-stub")
        exclude(group = "io.grpc", module = "grpc-protobuf")
        exclude(group = "io.grpc", module = "grpc-protobuf-lite")
        exclude(group = "io.grpc", module = "grpc-util")
        exclude(group = "com.google.protobuf")
        exclude(group = "com.google.api.grpc")
        exclude(group = "org.apache.lucene")
        exclude(group = "com.optimaize.languagedetector")
        exclude(group = "net.java.dev.jna")
        exclude(group = "com.gitlab.dumonts")
        exclude(group = "com.fasterxml.jackson.core")
        exclude(group = "com.sun.xml.bind")
        exclude(group = "org.glassfish.jaxb")
        exclude(group = "jakarta.xml.bind")
        exclude(group = "com.sun.activation")
        exclude(group = "jakarta.activation")
        exclude(group = "javax.activation")
        exclude(group = "com.sun.istack")
        exclude(group = "org.eclipse.angus")
        exclude(group = "io.vavr")
        exclude(group = "io.micrometer")
        exclude(group = "io.prometheus")
        exclude(group = "io.github.resilience4j")
        exclude(group = "tech.units")
        exclude(group = "javax.measure")
        exclude(group = "tech.uom.lib")
        exclude(group = "org.hdrhistogram")
        exclude(group = "org.latencyutils")
        exclude(group = "io.perfmark")
        exclude(group = "net.arnx")
        exclude(group = "com.google.code.gson")
        exclude(group = "org.json")
        exclude(group = "io.opentelemetry", module = "opentelemetry-semconv")
        exclude(group = "commons-validator")
        exclude(group = "commons-digester")
        exclude(group = "org.apache.commons", module = "commons-text")
        exclude(group = "org.apache.commons", module = "commons-pool2")
        exclude(group = "io.github.java-diff-utils")
        exclude(group = "edu.washington.cs.knowitall")
        exclude(group = "com.hankcs")
        exclude(group = "com.intellij")
        exclude(group = "javax.annotation")
        exclude(group = "com.google.code.findbugs")
        exclude(group = "com.google.errorprone")
        exclude(group = "com.google.j2objc")
    }
    implementation("io.grpc:grpc-api:1.75.0") // poche classi referenziate dal motore di LanguageTool
    implementation("com.google.guava:guava:33.5.0-jre") // versione per cui è compilato LanguageTool (vedi build.gradle.kts principale)

    // test
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit")
    testImplementation("org.mockito:mockito-core:5.23.0")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:runner:1.7.0")
    testImplementation("androidx.test:core:1.7.0")
}

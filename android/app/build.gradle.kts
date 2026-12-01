import java.util.Properties

// App Android do FileSwift: o mesmo servidor (main.py, Flask + waitress) rodando dentro do
// celular, com o Python do Chaquopy. O código do servidor NÃO é copiado para cá: na hora de
// compilar, a tarefa copiarServidor pega main.py, templates/ e o logo da raiz do repositório e
// os coloca nos assets do app; na primeira vez que o servidor liga (ou depois de atualizar),
// o app os extrai para a pasta interna dele.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.chaquo.python")
}

val raizRepo = rootProject.projectDir.parentFile
// versão do app Android, separada do VERSION da raiz (o do desktop): o app pode ganhar
// coisas só dele (como o Compartilhar) sem mudar a versão do .deb/.exe
val versao = "1.1.0"
val numeroVersao = 2

android {
    namespace = "io.github.brunomint.fileswift"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.brunomint.fileswift"
        minSdk = 24
        targetSdk = 35
        versionCode = numeroVersao
        versionName = versao
        // arm64 = celulares. Para testar no emulador do PC: ./gradlew assembleDebug -Pemulador
        ndk {
            abiFilters += listOf("arm64-v8a")
            if (project.hasProperty("emulador")) abiFilters += listOf("x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // assinatura: keystore.properties (fora do git); sem ela, sai com a chave de debug
            val props = rootProject.file("keystore.properties")
            if (props.exists()) {
                val p = Properties().apply { props.inputStream().use { load(it) } }
                signingConfig = signingConfigs.create("lancamento") {
                    storeFile = file(p.getProperty("storeFile"))
                    storePassword = p.getProperty("storePassword")
                    keyAlias = p.getProperty("keyAlias")
                    keyPassword = p.getProperty("keyPassword")
                }
            } else {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/servidor"))
}

chaquopy {
    defaultConfig {
        version = "3.10"   // igual ao Python do computador que compila (o pip roda nele)
        pip {
            install("-r", rootProject.file("requirements-android.txt").path)
        }
    }
}

val copiarServidor by tasks.registering(Sync::class) {
    from(raizRepo) {
        include("main.py", "VERSION", "LICENSE", "templates/**", "static/logo.png")
        exclude("**/__pycache__/**")
    }
    into(layout.buildDirectory.dir("generated/servidor/servidor"))
    // marca da versão: o app só extrai os arquivos de novo quando ela muda
    doLast {
        destinationDir.resolve("MARCA").writeText("$versao-${System.currentTimeMillis()}")
    }
}
tasks.named("preBuild") { dependsOn(copiarServidor) }

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.google.zxing:core:3.5.3")
}

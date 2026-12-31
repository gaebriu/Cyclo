plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// A versão (= a tag do GitHub) decide a app: "beta-…" é a Cyclo Beta, outra app no Android
// (com.gaebriu.cyclo.beta: dados, preferências, widgets, notificações e atualizações à parte, instala-se
// ao lado da estável); "release-…" é a Cyclo estável (com.gaebriu.cyclo, nunca muda). O namespace
// (classes, R) é o mesmo nas duas.
val cycloVersionName = "release-3.4.5"
val cycloBeta = cycloVersionName.startsWith("beta-")

android {
    namespace = "com.gaebriu.cyclo"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = if (cycloBeta) "com.gaebriu.cyclo.beta" else "com.gaebriu.cyclo"
        minSdk = 33
        targetSdk = 37
        // versionName = a tag do GitHub ("beta-3.0", prerelease; as estáveis são "release-x.x"). Mostra-se "Cyclo Beta 3.0".
        // versionCode 86 (release-3.4.5: widget do tempo até acordar, Routine Widget também em 2 x 2 e 2 x 1, os widgets abrem e fecham com morph, a rotina liga e desliga com animação, as caixas crescem com mola); do 83 ao 85 foram as beta-3.4.5 (builds locais para testes); 82 (release-3.4.4 refeita: horas de deitar todas a branco, idade a partir dos 6); o 81 foi a primeira release-3.4.4, retirada no mesmo dia ( descrever uma rotina em voz alta, ditado sem internet, Routine Widget em quatro tamanhos, segurar no + e no − da água e da cafeína, quatro tempos a adormecer, horas de deitar corrigidas); do 78 ao 80 foram as beta-3.4.4 (builds locais para testes); 77 (release-3.4.3: pesquisa das rotinas, medidores e rodas da hora com um movimento mais calmo, dias escolhidos no botão da repetição); do 74 ao 76 foram as beta-3.4.3 (builds locais para testes); 73 (release-3.4.2: botões do cartão configuráveis, rotinas "Só uma vez" removidas sozinhas, widgets sem redimensionar); o 72 foi a beta-3.4.2 (build local para testes); o 71 a release-3.4.1 (prompt cyclo-running-slow, pausa das texturas na poupança de bateria, reduzir movimento); o 70 foi a release-3.4; o 69 (beta-3.4, build local para testes: o redesign 3.4 e o movimento novo); a 68 (beta-3.2.10, build local para testes com o Figma de 11/12: sem grão nos brilhos, ícones e dias a cinzento, Novidades novas; a 67 foi a primeira beta-3.2.10 local de 9/12); versionCode 67 (beta-3.2.10, build local para testes, instala-se ao lado da estável; o 66 ficou gasto numa build local release-3.2.10 de 9/12: o Archive fecha com swipe para baixo; separador do Routine Widget em outlineVariant com a Paleta de cores); a 64 foi a beta-3.2.9 ( só para testes locais, não publicada: arquivo de rotinas, app de relógio, News, Intro 5 novo, ícone novo; o 63 ficou gasto numa build local release-3.2.9 de 7/12, por isso a estável 3.2.9 tem de ser 65 ou mais); a release-3.2.8 foi o 62 ( o save-routine-b guarda e fecha o editor; widgets com a Paleta de cores do Android; a release-3.2.7 foi o 61: o brilho do topo com dez faixas horárias e cores novas (Feed, Saved e Introduction 0), base do Feed a 100 %; a release-3.2.6 foi o 60: o save-routine-b no editor (guarda a meio, só com mudanças reais), o texto do Introduction 7 e do loading-data com o movimento do "Hello!"; a release-3.2.5 foi o 59: o vidro do Figma de 3.2.5 (duas camadas, fios de luz a 9 %, botões sem sombra interior), o done-b no Introduction 6 e no editor, desfoque progressivo 24, nova animação de apagar; a release-3.2.4 foi o 58: o "Done" do editor entra depois de a página aterrar e sai com ela; a release-3.2.3 foi o 57: prompts novos com side swipe, menu do Feed com "Log sleep", fim das subidas sem corte (limiar na mola), mini-menu e toques afinados; a release-3.2.2 foi o 56: dados só no aparelho (sem backup do Android), cópia automática a cada mudança, pesquisa das rotinas, fase do dia sem consultas ao relógio, fim da subida sem salto; a release-3.2.1 foi o 55: desempenho do deslize Feed ↔ Saved, do scroll e dos desfoques de fundo, sombras dos medidores mais suaves; a release-3.2 foi o 54: paleta de cinco cores, medidores novos com brilho ao premir, blocos do mês com a cor do nível, scroll das Settings; os 50 a 53 foram builds temporárias de emulador; a release-3.1 foi o 49, a release-3.0 o 48; a beta-3.2.2 foi o 47: menus da repetição desfocam também o X, o indicador e o "Done"; "Seamless view"; a beta-3.2.1 foi o 46: indicadores só na primeira página e sem toque, menus por cima do "Done"; a beta-3.2 foi o 45: navegação das Introduction por gestos, anel de progresso, movimento refeito; a beta-3.1 foi o 44: ícones das Introduction, contadores por algarismo, 120 Hz no deslize das sobreposições; a beta-3.0 foi o 43: água, Unified view e widgets sólidos; a beta-3.0.1 (só por adb) foi o 42, a release-2.4 republicada o 41, a beta-3.0 refeita o 40, a primeira release-2.4 o 39 e a beta-3.0 antiga, em com.gaebriu.cyclo, foi o 38; a release-2.3 foi o 37, a release-2.2 o 36, a release-2.1 o 35, a release-2.0 o 34, a beta-2.4 o 33; a beta-2.2 o 31, saltando o 30 de uma build release-1.2 de testes).
        versionCode = 86

        versionName = cycloVersionName
        // O nome no launcher (e nos widgets e nas definições do Android): "Cyclo Beta" na beta.
        manifestPlaceholders["appLabel"] = if (cycloBeta) "Cyclo Beta" else "Cyclo"
        // O canal do atualizador (CycloUpdates): a beta só anuncia betas, a estável só estáveis.
        buildConfigField("boolean", "BETA_APP", cycloBeta.toString())

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Chave das releases: o keystore e as palavras-passe ficam FORA do repositório, no
    // ~/.gradle/gradle.properties (CYCLO_RELEASE_*). Sem elas, o release sai sem assinatura.
    // Todas as releases têm de usar a mesma chave: o Android só aceita atualizações assinadas igual.
    val releaseStore = providers.gradleProperty("CYCLO_RELEASE_STORE_FILE").orNull
    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = providers.gradleProperty("CYCLO_RELEASE_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("CYCLO_RELEASE_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("CYCLO_RELEASE_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            if (releaseStore != null) signingConfig = signingConfigs.getByName("release")
            proguardFiles("proguard-rules.pro")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// O ficheiro do APK chama-se sempre "<applicationId>.apk" (com.gaebriu.cyclo.apk), em debug e em
// release; é este o ficheiro que vai para as releases do GitHub. (O AGP não tem API pública para
// o nome: VariantOutputImpl.outputFileName é a forma suportada na prática; rever ao subir o AGP.)
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            (output as? com.android.build.api.variant.impl.VariantOutputImpl)
                ?.outputFileName
                ?.set(variant.applicationId.map { "$it.apk" })
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    testImplementation(libs.junit)
    // O org.json do Android é só um esboço nos testes locais (lança exceção): usa-se o verdadeiro.
    testImplementation(libs.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
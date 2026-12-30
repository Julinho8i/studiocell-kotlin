package com.studiocell.app.data

/**
 * Templates de projeto Android (Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, Java 17, SDK 34).
 *
 * Port fiel de `studio-web/templates.js` (`StudioTemplates.create`): monta um
 * [Map] caminho -> conteúdo para projetos Views ou Compose.
 */
object ProjectTemplates {

    val versionsText = "Gradle 8.9 · AGP 8.7.3 · Kotlin 2.0.21"

    private fun escXml(s: String?): String =
        (s ?: "")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private val WORKFLOW: String =
        """
        name: Build APK

        on:
          workflow_dispatch:
          push:
            branches: [main]

        permissions:
          contents: read

        jobs:
          build:
            runs-on: ubuntu-latest
            steps:
              - name: Checkout
                uses: actions/checkout@v4

              - name: Configurar Java 17
                uses: actions/setup-java@v4
                with:
                  distribution: temurin
                  java-version: "17"
                  cache: gradle

              - name: Configurar Android SDK
                uses: android-actions/setup-android@v3

              - name: Configurar Gradle 8.9
                uses: gradle/actions/setup-gradle@v4
                with:
                  gradle-version: "8.9"

              - name: Gerar Gradle Wrapper 8.9
                run: gradle wrapper --gradle-version 8.9 --distribution-type bin

              - name: Compilar APK de debug
                run: ./gradlew assembleDebug --no-daemon

              - name: Publicar APK como artefato
                uses: actions/upload-artifact@v4
                with:
                  name: app-debug
                  path: app/build/outputs/apk/debug/app-debug.apk
                  if-no-files-found: error
        """.trimIndent() + "\n"

    fun create(type: String, name: String, pkg: String): Map<String, String> {
        val isCompose = type == "compose"
        val appName = name.trim().ifEmpty { "Meu App" }
        val packageName = pkg.trim().ifEmpty { "com.example.app" }
        val safeName = appName.replace("\"", "'")

        val rootBuild = mutableListOf(
            "plugins {",
            "    id(\"com.android.application\") version \"8.7.3\" apply false",
            "    id(\"org.jetbrains.kotlin.android\") version \"2.0.21\" apply false"
        )
        if (isCompose) rootBuild.add("    id(\"org.jetbrains.kotlin.plugin.compose\") version \"2.0.21\" apply false")
        rootBuild.add("}")
        rootBuild.add("")

        val appBuild = mutableListOf(
            "plugins {",
            "    id(\"com.android.application\")",
            "    id(\"org.jetbrains.kotlin.android\")"
        )
        if (isCompose) appBuild.add("    id(\"org.jetbrains.kotlin.plugin.compose\")")
        appBuild.addAll(
            listOf(
                "}",
                "",
                "android {",
                "    namespace = \"$packageName\"",
                "    compileSdk = 34",
                "",
                "    defaultConfig {",
                "        applicationId = \"$packageName\"",
                "        minSdk = 24",
                "        targetSdk = 34",
                "        versionCode = 1",
                "        versionName = \"1.0\"",
                "    }",
                "",
                "    buildTypes {",
                "        release {",
                "            isMinifyEnabled = false",
                "            proguardFiles(",
                "                getDefaultProguardFile(\"proguard-android-optimize.txt\"),",
                "                \"proguard-rules.pro\"",
                "            )",
                "        }",
                "    }",
                "    compileOptions {",
                "        sourceCompatibility = JavaVersion.VERSION_17",
                "        targetCompatibility = JavaVersion.VERSION_17",
                "    }",
                "    kotlinOptions {",
                "        jvmTarget = \"17\"",
                "    }"
            )
        )
        if (isCompose) appBuild.add("    buildFeatures { compose = true }")
        appBuild.addAll(
            listOf(
                "}",
                "",
                "dependencies {",
                "    implementation(\"androidx.core:core-ktx:1.13.1\")",
                "    implementation(\"androidx.appcompat:appcompat:1.7.0\")"
            )
        )
        if (isCompose) {
            appBuild.addAll(
                listOf(
                    "    implementation(\"androidx.activity:activity-compose:1.9.3\")",
                    "    implementation(platform(\"androidx.compose:compose-bom:2024.10.01\"))",
                    "    implementation(\"androidx.compose.ui:ui\")",
                    "    implementation(\"androidx.compose.ui:ui-graphics\")",
                    "    implementation(\"androidx.compose.ui:ui-tooling-preview\")",
                    "    implementation(\"androidx.compose.material3:material3\")",
                    "    debugImplementation(\"androidx.compose.ui:ui-tooling\")",
                    "    debugImplementation(\"androidx.compose.ui:ui-test-manifest\")"
                )
            )
        } else {
            appBuild.addAll(
                listOf(
                    "    implementation(\"com.google.android.material:material:1.12.0\")",
                    "    implementation(\"androidx.constraintlayout:constraintlayout:2.2.0\")"
                )
            )
        }
        appBuild.add("}")
        appBuild.add("")

        val mainActivity: String = if (isCompose) {
            """
            package $packageName

            import android.os.Bundle
            import androidx.activity.ComponentActivity
            import androidx.activity.compose.setContent
            import androidx.compose.foundation.layout.Arrangement
            import androidx.compose.foundation.layout.Column
            import androidx.compose.foundation.layout.fillMaxSize
            import androidx.compose.foundation.layout.padding
            import androidx.compose.material3.MaterialTheme
            import androidx.compose.material3.Surface
            import androidx.compose.material3.Text
            import androidx.compose.runtime.Composable
            import androidx.compose.ui.Alignment
            import androidx.compose.ui.Modifier
            import androidx.compose.ui.res.stringResource
            import androidx.compose.ui.text.font.FontWeight
            import androidx.compose.ui.tooling.preview.Preview
            import androidx.compose.ui.unit.dp
            import androidx.compose.ui.unit.sp

            class MainActivity : ComponentActivity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContent {
                        MaterialTheme {
                            Surface(modifier = Modifier.fillMaxSize()) {
                                TelaInicial()
                            }
                        }
                    }
                }
            }

            @Composable
            fun TelaInicial() {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.hello_message),
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    // __STUDIOCELL_INSERT__
                }
            }

            @Preview(showBackground = true)
            @Composable
            fun TelaInicialPreview() {
                MaterialTheme { TelaInicial() }
            }
            """.trimIndent() + "\n"
        } else {
            """
            package $packageName

            import android.os.Bundle
            import android.widget.Button
            import android.widget.TextView
            import androidx.appcompat.app.AppCompatActivity

            class MainActivity : AppCompatActivity() {

                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContentView(R.layout.activity_main)

                    val tvMessage = findViewById<TextView>(R.id.tvMessage)
                    val btnAction = findViewById<Button>(R.id.btnAction)

                    btnAction.setOnClickListener {
                        tvMessage.text = getString(R.string.thanks_message)
                    }
                }
            }
            """.trimIndent() + "\n"
        }

        val themeParent = if (isCompose) {
            "android:Theme.Material.Light.NoActionBar"
        } else {
            "Theme.MaterialComponents.DayNight.NoActionBar"
        }

        val layoutXml: String =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:gravity="center"
                android:orientation="vertical"
                android:padding="24dp">

                <TextView
                    android:id="@+id/tvTitle"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/app_name"
                    android:textSize="26sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/tvMessage"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="12dp"
                    android:text="@string/hello_message" />

                <Button
                    android:id="@+id/btnAction"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="20dp"
                    android:text="@string/action_button" />

            </LinearLayout>
            """.trimIndent() + "\n"

        val files = mutableMapOf<String, String>()

        files["settings.gradle.kts"] =
            """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "${safeName.replace("\\", "\\\\").replace("\"", "\\\"")}"
            include(":app")
            """.trimIndent() + "\n"

        files["build.gradle.kts"] = rootBuild.joinToString("\n")

        files["gradle.properties"] =
            """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            kotlin.code.style=official
            android.nonTransitiveRClass=true
            """.trimIndent() + "\n"

        files[".gitignore"] =
            """
            *.iml
            .gradle/
            /local.properties
            /.idea/
            /*/build/
            /build/
            captures/
            .externalNativeBuild/
            .cxx/
            *.apk
            *.aab
            """.trimIndent() + "\n"

        files["README.md"] =
            """
            # $appName

            Projeto criado com o **StudioCell** (template ${if (isCompose) "Compose" else "Views"}).

            ## Como gerar o APK

            1. Conecte um repositório do GitHub nas configurações do StudioCell.
            2. Toque em **Build APK**: os arquivos são enviados e o GitHub Actions (Java 17, Gradle 8.9) compila o `app-debug.apk`.
            3. Toque em **Baixar e instalar APK** para instalar no celular.

            Também é possível compilar localmente com Android Studio / `./gradlew assembleDebug`.

            - Pacote: `${packageName}`
            - compileSdk/targetSdk: 34 · minSdk: 24 · Kotlin 2.0.21 · AGP 8.7.3
            """.trimIndent() + "\n"

        files[".github/workflows/build-apk.yml"] = WORKFLOW

        files["app/build.gradle.kts"] = appBuild.joinToString("\n")
        files["app/proguard-rules.pro"] = "# Regras do Proguard — nenhuma por enquanto.\n"

        files["app/src/main/AndroidManifest.xml"] =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">

                <application
                    android:allowBackup="true"
                    android:label="@string/app_name"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.StudioCell">

                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>

                </application>

            </manifest>
            """.trimIndent() + "\n"

        files["app/src/main/java/" + packageName.split(".").joinToString("/") + "/MainActivity.kt"] = mainActivity

        if (!isCompose) files["app/src/main/res/layout/activity_main.xml"] = layoutXml

        files["app/src/main/res/values/strings.xml"] =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">${escXml(appName)}</string>
                <string name="hello_message">Olá do StudioCell!</string>
                <string name="thanks_message">Funcionou! Edite este texto em strings.xml.</string>
                <string name="action_button">Toque aqui</string>
            </resources>
            """.trimIndent() + "\n"

        files["app/src/main/res/values/themes.xml"] =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <style name="Theme.StudioCell" parent="${themeParent}">
                    <item name="android:statusBarColor">@color/purple_700</item>
                </style>
            </resources>
            """.trimIndent() + "\n"

        files["app/src/main/res/values/colors.xml"] =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <color name="purple_200">#FFBB86FC</color>
                <color name="purple_500">#FF6200EE</color>
                <color name="purple_700">#FF3700B3</color>
                <color name="teal_200">#FF03DAC5</color>
                <color name="teal_700">#FF018786</color>
                <color name="black">#FF000000</color>
                <color name="white">#FFFFFFFF</color>
            </resources>
            """.trimIndent() + "\n"

        return files
    }
}

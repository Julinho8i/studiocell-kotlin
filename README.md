# StudioCell v2 (Kotlin + Jetpack Compose)

IDE Android no celular, estilo Sketchware: Meus Projetos, workspace com abas
Vista (paleta de widgets + propriedades), Código (Monaco offline), Build
(GitHub Actions), IA (chave própria) e Ajustes.

## Build

Push para `main` dispara `.github/workflows/build-apk.yml`
(Java 17, Gradle 8.9, AGP 8.7.3, Kotlin 2.0.21, SDK 34),
que gera `app-debug.apk` como artefato.

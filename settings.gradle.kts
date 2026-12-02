pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "DocMind"
include(":app")
include(":domain")
include(":core:database")
include(":core:pdf")
include(":core:ocr")
include(":core:background")
include(":core:embeddings")
include(":core:search")
include(":core:llm")
include(":data")
include(":ml")

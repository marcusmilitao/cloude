pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "SwingLivre"
include(":core", ":app", ":zumbi-core", ":zumbi")

pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "SeiriGallery"
include(
    ":app",
    ":core:model",
    ":core:tags",
    ":core:data",
)

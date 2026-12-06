pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "SeiriGallery"
include(
    ":app",
    ":core:model",
    ":core:tags",
    ":core:data",
    ":core:bridge",
    ":core:ui",
    ":feature:albums",
    ":feature:album",
    ":feature:viewer",
    ":feature:onboarding",
    ":feature:settings",
    ":feature:search",
    ":baselineprofile",
)

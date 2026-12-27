pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "quadrocloud"

include(
    "cloud-api",
    "cloud-common",
    "cloud-shield",
    "cloud-node",
    "cloud-controller",
    "cloud-velocity",
    "cloud-guard",
    "cloud-launcher",
)

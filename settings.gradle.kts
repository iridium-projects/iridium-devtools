pluginManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("iridium.settings") version "27.0.0"
}

rootProject.name = "iridium-devtools"

include("iridium-hot-reloading")
include("iridium-bean-graph")
include("iridium-build-validator")
include("iridium-openapi-generator")

plugins {
    id("java-library")
    id("iridium.java")
    id("iridium.publish")
    id("iridium.test")
}

dependencies {
    api(platform(iridiumLibs.iridium.platform))
    api(iridiumLibs.iridium.core)
    api(iridiumLibs.iridium)
}

tasks.jar {
    manifest {
        attributes(
            "Premain-Class" to "io.iridium4j.reloading.agent.HotReloadingAgent",
            "Agent-Class" to "io.iridium4j.reloading.agent.HotReloadingAgent",
            "Can-Redefine-Classes" to "true",
        )
    }
}

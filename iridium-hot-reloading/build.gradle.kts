plugins {
    id("java-library")
    id("iridium.java")
    id("iridium.publish")
    id("iridium.test")
}

dependencies {
    api(platform(iridiumLibs.iridium.platform))
    api(iridiumLibs.iridium.core)
    api(iridiumLibs.iridium.web)
}

tasks.jar {
    manifest {
        attributes(
            "Premain-Class" to "cc.asylum.iridium.reloading.agent.HotReloadingAgent",
            "Agent-Class" to "cc.asylum.iridium.reloading.agent.HotReloadingAgent",
            "Can-Redefine-Classes" to "true",
        )
    }
}

plugins {
    id("java-library")
    id("iridium.java")
    id("iridium.publish")
    id("iridium.test")
}

dependencies {
    api(platform(iridiumLibs.iridium.platform))
    annotationProcessor(platform(iridiumLibs.iridium.platform))

    api(iridiumLibs.iridium.core)
    api(iridiumLibs.iridium.config)
    api(iridiumLibs.iridium.log)
    api(iridiumLibs.iridium.serialization)
    api(iridiumLibs.iridium.json.avaje)
    api(project(":iridium-bean-graph"))
    implementation(iridiumLibs.picocli)

    compileOnly(iridiumLibs.iridium.codegen)
    testImplementation(iridiumLibs.archunit.junit5)

    annotationProcessor(iridiumLibs.iridium.codegen)
    annotationProcessor(iridiumLibs.iridium.core)
    annotationProcessor(iridiumLibs.iridium.serialization)
    annotationProcessor(iridiumLibs.iridium.json.avaje)
    annotationProcessor(iridiumLibs.avaje.jsonb.generator)
}

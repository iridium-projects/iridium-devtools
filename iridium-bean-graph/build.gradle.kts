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
    api(iridiumLibs.iridium.serialization)
    api(iridiumLibs.iridium.json.avaje)
    implementation(iridiumLibs.picocli)

    compileOnly(iridiumLibs.iridium.codegen)
    testImplementation(iridiumLibs.iridium.codegen)
    annotationProcessor(iridiumLibs.iridium.codegen)
    annotationProcessor(iridiumLibs.iridium.serialization)
    annotationProcessor(iridiumLibs.iridium.json.avaje)
    annotationProcessor(iridiumLibs.avaje.jsonb.generator)
}

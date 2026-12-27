plugins {
    id("java-library")
    id("iridium.java")
    id("iridium.publish")
    id("iridium.test")
}

dependencies {
    api(platform(iridiumLibs.iridium.platform))
    api(iridiumLibs.swagger.parser.v3)
    implementation(iridiumLibs.forgery.jodist)
    implementation(iridiumLibs.iridium.log)
    implementation(iridiumLibs.picocli)
}

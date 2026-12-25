allprojects {
    group = "io.iridium4j"
    version = providers.gradleProperty("releaseVersion").getOrElse("27.0.0")
}

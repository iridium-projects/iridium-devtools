allprojects {
    group = "cc.asylum"
    version = providers.gradleProperty("releaseVersion").getOrElse("27.0.0")
}

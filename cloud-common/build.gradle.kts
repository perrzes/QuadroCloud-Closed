description = "Utilities, configuration loading, Minecraft protocol and console framework"

dependencies {
    api(project(":cloud-api"))
    api(libs.guice)
    api(libs.gson)
    api(libs.slf4j.api)
    implementation(libs.configurate.yaml)
    implementation(libs.jline)
}

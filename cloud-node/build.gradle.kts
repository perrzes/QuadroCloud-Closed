description = "Node agent that prepares, runs and supervises services"

dependencies {
    api(project(":cloud-common"))
    implementation(libs.guice.assistedinject)
    implementation(libs.configurate.yaml)
    implementation(libs.nightconfig.toml)
}

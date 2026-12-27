description = "Cluster controller with scheduling, scaling and the internal API"

dependencies {
    api(project(":cloud-common"))
    api(project(":cloud-shield"))
    implementation(libs.configurate.yaml)
    implementation(libs.h2.mvstore)
}

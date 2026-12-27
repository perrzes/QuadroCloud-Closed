description = "Shared models and contracts between controller, nodes and the proxy plugin"

val apiJar by tasks.registering(Copy::class) {
    from(tasks.jar)
    into(rootProject.layout.projectDirectory.dir("dist"))
    rename { "quadrocloud-api.jar" }
}

tasks.build {
    dependsOn(apiJar)
}

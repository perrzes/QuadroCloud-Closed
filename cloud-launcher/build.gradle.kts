description = "Executable distribution of the cloud"

plugins {
    alias(libs.plugins.shadow)
}

val velocityPlugin by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val guardPlugin by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    implementation(project(":cloud-controller"))
    implementation(project(":cloud-node"))
    implementation(libs.logback.classic)
    velocityPlugin(project(mapOf("path" to ":cloud-velocity", "configuration" to "pluginArtifact")))
    guardPlugin(project(mapOf("path" to ":cloud-guard", "configuration" to "pluginArtifact")))
}

tasks.processResources {
    from(velocityPlugin) {
        into("plugins")
        rename { "quadrocloud-velocity.jar" }
    }
    from(guardPlugin) {
        into("plugins")
        rename { "quadrocloud-guard.jar" }
    }
}

tasks.shadowJar {
    archiveFileName = "quadrocloud.jar"
    destinationDirectory = rootProject.layout.projectDirectory.dir("dist")
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    manifest {
        attributes(
            "Main-Class" to "de.perrzes.quadrocloud.launcher.QuadroCloud",
            "Enable-Native-Access" to "ALL-UNNAMED",
            "Multi-Release" to "true",
        )
    }
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

val e2eTest by sourceSets.creating

dependencies {
    "e2eTestImplementation"(project(":cloud-common"))
}

tasks.register<Jar>("stubServerJar") {
    archiveFileName = "stub-server.jar"
    dependsOn(configurations["e2eTestRuntimeClasspath"])
    from(e2eTest.output)
    from({ configurations["e2eTestRuntimeClasspath"].map { zipTree(it) } })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    manifest { attributes("Main-Class" to "de.perrzes.quadrocloud.e2e.StubServer") }
}

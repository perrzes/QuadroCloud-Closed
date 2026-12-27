description = "Folia and Paper plugin that protects servers against lag machines, crash exploits and hangs"

plugins {
    alias(libs.plugins.shadow)
}

java {
    disableAutoTargetJvm()
}

dependencies {
    compileOnly(libs.folia.api)
    compileOnly(platform(libs.netty.bom))
    compileOnly(libs.netty.handler)
    implementation(libs.guice)
    testImplementation(platform(libs.netty.bom))
    testImplementation(libs.netty.handler)
}

tasks.shadowJar {
    archiveFileName = "quadrocloud-guard.jar"
    manifest {
        attributes("paperweight-mappings-namespace" to "mojang")
    }
    relocate("com.google.inject", "de.perrzes.quadrocloud.guard.libs.inject")
    relocate("jakarta.inject", "de.perrzes.quadrocloud.guard.libs.jakarta")
    relocate("javax.inject", "de.perrzes.quadrocloud.guard.libs.javax")
    relocate("org.aopalliance", "de.perrzes.quadrocloud.guard.libs.aopalliance")
    dependencies {
        exclude(dependency("com.google.guava:.*"))
        exclude(dependency("org.checkerframework:.*"))
        exclude(dependency("com.google.errorprone:.*"))
        exclude(dependency("com.google.j2objc:.*"))
        exclude(dependency("com.google.code.findbugs:.*"))
    }
}

val pluginArtifact by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}

artifacts {
    add(pluginArtifact.name, tasks.shadowJar)
}

description = "Anti-bot engine and the Netty based public edge proxy"

dependencies {
    api(project(":cloud-common"))
    implementation(platform(libs.netty.bom))
    implementation(libs.netty.handler)
    implementation(libs.netty.codec.haproxy)
    implementation(libs.netty.codec.http)
    implementation(libs.netty.epoll)
    runtimeOnly(variantOf(libs.netty.epoll) { classifier("linux-x86_64") })
    runtimeOnly(variantOf(libs.netty.epoll) { classifier("linux-aarch_64") })
}

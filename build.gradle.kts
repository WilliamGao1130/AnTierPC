plugins {
    java
    application
    id("org.openjfx.javafxplugin") version "0.0.13"
}

group = "com.antier"
version = "0.1.0"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

application {
    mainClass.set("com.antier.pc.MainApp")
}

javafx {
    version = "21.0.2"
    modules = listOf("javafx.controls", "javafx.graphics")
}

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-databind:2.19.4")
}

tasks.register<JavaExec>("smoke") {
    group = "verification"
    description = "无界面冒烟测试：探测/配置校验/启停 no-tun core"
    mainClass.set("com.antier.pc.HeadlessSmoke")
    classpath = sourceSets["main"].runtimeClasspath
}

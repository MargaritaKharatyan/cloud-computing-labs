plugins {
    kotlin("jvm") version "1.9.22"
    id("io.ktor.plugin") version "2.3.7"
}

group = "com.eduplatform"
version = "0.0.1"

application {
    mainClass.set("com.eduplatform.activity.ActivityConsumerApplicationKt")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("io.ktor:ktor-server-core-jvm")
    implementation("io.ktor:ktor-server-netty-jvm")
    implementation("io.ktor:ktor-server-content-negotiation-jvm")
    implementation("io.ktor:ktor-serialization-gson-jvm")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.apache.kafka:kafka-clients:3.7.0")
    implementation("ch.qos.logback:logback-classic:1.4.14")
}

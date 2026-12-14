plugins {
    java
    application
}

group = "com.example"
version = "1.0-SNAPSHOT"

val githubPackagesUser = providers.environmentVariable("GITHUB_ACTOR")
    .orElse(providers.gradleProperty("gpr.user"))

val githubPackagesToken = providers.environmentVariable("GITHUB_TOKEN")
    .orElse(providers.gradleProperty("gpr.key"))

repositories {
    mavenCentral()

    maven("https://maven.pkg.github.com/ShimmerEngineering/Shimmer-Java-Android-API") {
        credentials {
            username = githubPackagesUser.orNull ?: ""
            password = githubPackagesToken.orNull ?: ""
        }
    }
}

dependencies {
    implementation("com.shimmerresearch:shimmerdriverpc:0.11.7_beta")
    implementation("com.shimmerresearch:shimmerdriver:0.11.7_beta")
    implementation("org.knowm.xchart:xchart:3.8.8")
    implementation("org.apache.pdfbox:pdfbox:3.0.3")

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("org.example.Main")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks.test {
    useJUnitPlatform()
}


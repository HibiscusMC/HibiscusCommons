import org.gradle.kotlin.dsl.invoke

plugins {
    id("java")
    id("io.papermc.paperweight.userdev")
}

dependencies {
    paperweight.paperDevBundle("26.4.1.build.+")
    implementation(project(":common"))
}

configurations.all {
    resolutionStrategy.capabilitiesResolution.withCapability("org.spongepowered:configurate-core") {
        selectHighestVersion()
    }
}

tasks {
    compileJava {
        options.encoding = Charsets.UTF_8.name()
        options.release = 21
    }
    java {
        disableAutoTargetJvm()
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    }

    javadoc {
        options.encoding = Charsets.UTF_8.name()
    }
    processResources {
        filteringCharset = Charsets.UTF_8.name()
    }
}
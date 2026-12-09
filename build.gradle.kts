plugins {
    kotlin("jvm") version "2.3.0" apply false
    id("com.gradleup.shadow") version "9.0.0-beta12" apply false
    id("com.modrinth.minotaur") version "2.8.7"
    id("me.modmuss50.mod-publish-plugin") version "0.8.4"
}

allprojects {
    group = "com.salyvn"
    version = "1.0.0"

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://nexus.phoenixdevt.fr/repository/maven-public/")
        maven("https://repo.extendedclip.com/releases/")
        maven("https://jitpack.io")
    }
}

subprojects {
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            jvmToolchain(21)
        }
    }
}

evaluationDependsOn(":omnicraft-paper-legacy")
evaluationDependsOn(":omnicraft-paper-26")

modrinth {
    token.set(providers.environmentVariable("MODRINTH_TOKEN"))
    projectId.set("rnYvADwE")
    versionNumber.set(project.version.toString())
    versionName.set("OmniCraft ${project.version}")
    versionType.set("release")
    uploadFile.set(project(":omnicraft-paper-legacy").tasks.named("shadowJar"))
    additionalFiles.add(project(":omnicraft-paper-26").tasks.named("shadowJar"))
    gameVersions.addAll(
        "1.20.4", "1.20.6",
        "1.21", "1.21.1", "1.21.4", "1.21.5", "1.21.8", "1.21.11",
        "26.1"
    )
    loaders.addAll("paper", "purpur", "folia")
    changelog.set(providers.provider {
        rootProject.file("CHANGELOG.md").takeIf { it.exists() }?.readText() ?: ""
    })
    syncBodyFrom.set(providers.provider {
        rootProject.file("README.md").takeIf { it.exists() }?.readText() ?: ""
    })
}

publishMods {
    file.set(
        project(":omnicraft-paper-legacy")
            .tasks.named<org.gradle.jvm.tasks.Jar>("shadowJar")
            .flatMap { it.archiveFile }
    )
    additionalFiles.from(
        project(":omnicraft-paper-26")
            .tasks.named<org.gradle.jvm.tasks.Jar>("shadowJar")
            .flatMap { it.archiveFile }
    )
    changelog.set(providers.provider {
        rootProject.file("CHANGELOG.md").takeIf { it.exists() }?.readText() ?: ""
    })
    type.set(me.modmuss50.mpp.ReleaseType.STABLE)
    displayName.set("OmniCraft ${project.version}")
    version.set(project.version.toString())
    modLoaders.addAll("paper", "purpur", "folia")

    modrinth {
        projectId.set("rnYvADwE")
        accessToken.set(providers.environmentVariable("MODRINTH_TOKEN"))
        minecraftVersions.addAll(
            "1.20.4", "1.20.6",
            "1.21", "1.21.1", "1.21.4", "1.21.5", "1.21.8", "1.21.11"
        )
    }

    github {
        repository.set(providers.environmentVariable("GITHUB_REPOSITORY").orElse("SalyyS1/OmniCraft"))
        accessToken.set(providers.environmentVariable("GITHUB_TOKEN"))
        commitish.set("main")
    }
}

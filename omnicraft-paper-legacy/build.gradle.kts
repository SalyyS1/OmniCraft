plugins {
    kotlin("jvm")
    id("com.gradleup.shadow")
}

dependencies {
    implementation(project(":omnicraft-core"))
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.3.0")
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly("net.Indyuce:MMOItems-API:6.10.1-SNAPSHOT")
    compileOnly("io.lumine:MythicLib-dist:1.7.1-SNAPSHOT")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1")
    compileOnly("me.clip:placeholderapi:2.11.6")
    compileOnly("dev.aurelium:auraskills-api-bukkit:2.3.3")
}

tasks {
    shadowJar {
        archiveClassifier.set("")
        archiveVersion.set("")
        archiveFileName.set("OmniCraft-legacy.jar")
        relocate("kotlin", "com.salyvn.omnicraft.libs.kotlin")
    }
    assemble { dependsOn(shadowJar) }
}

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

    // Tests run on the oldest supported server API, not on the newer one compiled against above.
    testImplementation(kotlin("test"))
    testImplementation("io.papermc.paper:paper-api:1.20.4-R0.1-SNAPSHOT")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testImplementation("com.github.seeseemelk:MockBukkit-v1.20:3.93.2")
}

tasks {
    test { useJUnitPlatform() }
    shadowJar {
        archiveClassifier.set("")
        archiveVersion.set("")
        archiveFileName.set("OmniCraft-legacy.jar")
        relocate("kotlin", "com.salyvn.omnicraft.libs.kotlin")
    }
    assemble { dependsOn(shadowJar) }
}

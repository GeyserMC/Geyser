plugins {
    id("geyser.modded-conventions")
}

architectury {
    platformSetupLoomIde()
    // Its runtime leaves threads running, so the client gametests' Minecraft wouldn't exit
    compileOnly()
    fabric()
}

loom {
    mods {
        create("geyser-gametest") {
            sourceSet(sourceSets.main.get())
            sourceSet("main", projects.mod)
            sourceSet("main", projects.core)
        }
    }
}

dependencies {
    implementation(libs.fabric.loader)
    api(libs.fabric.api)
    api(project(":mod"))
    // implementation(libs.cloud.fabric)
    implementation(libs.mini.cloud.fabric)
}

relocate("org.cloudburstmc.netty")
relocate("org.cloudburstmc.protocol")
relocate("org.spongepowered.configurate")

fabricApi {
    configureTests {
        modId = "geyser-gametest"
        enableClientGameTests = true
        eula = true
    }

    configureDataGeneration {
        client = true
    }
}

tasks {
    // We don't want to produce a jar!
    jar.get().enabled = false
    shadowJar.get().enabled = false
    mergeShadowAndJarJar.get().enabled = false

    withType(PublishToMavenRepository::class).configureEach {
        enabled = false
    }

    // Gametests are not published to Modrinth
    modrinth.configure {
        enabled = false
        // hacks, love em
        setDependsOn(emptyList<Any>())
    }
    modrinthSyncBody.configure {
        enabled = false
    }
    renameModrinthJar.configure {
        enabled = false
    }
}

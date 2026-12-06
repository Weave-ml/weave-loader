plugins {
    application
}

application {
    mainClass.set("org.weavemc.install.WeaveCli")
    applicationName = "weave"
}

dependencies {
    implementation(project(":weave-metadata"))
    implementation("com.google.code.gson:gson:2.11.0")

    testImplementation(platform("org.junit:junit-bom:5.11.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "org.weavemc.install.WeaveCli"
        attributes["Implementation-Title"] = "Weave Installer"
        attributes["Implementation-Version"] = project.version
    }
}

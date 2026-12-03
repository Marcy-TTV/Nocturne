plugins { java }

group = "fr.marcy"
version = "1.0.0-dev"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") {
        content { includeGroupByRegex("io\\.papermc.*"); includeGroupByRegex("net\\.kyori.*"); includeGroup("com.mojang"); includeGroup("net.md-5") }
    }
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }

// Exact resolved release; override with -PpaperVersion and regenerate dependency locks when upgrading.
val paperVersion = providers.gradleProperty("paperVersion").orElse("26.3.build.242-stable")
dependencies {
    compileOnly("io.papermc.paper:paper-api:${paperVersion.get()}")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Persistence tests use Bukkit's YAML implementation, but the standalone engine tests remain Paper-free.
configurations.testCompileClasspath { extendsFrom(configurations.compileOnly.get()) }
configurations.testRuntimeClasspath { extendsFrom(configurations.compileOnly.get()) }

tasks.withType<JavaCompile>().configureEach { 
    options.encoding = "UTF-8"
    options.release.set(25)
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing"))
}
tasks.withType<Test>().configureEach { useJUnitPlatform(); testLogging { events("passed", "failed", "skipped") } }
tasks.processResources {
    filesMatching("plugin.yml") { expand("version" to project.version) }
}
tasks.jar { archiveFileName.set("Nocturne-${project.version}.jar") }
dependencyLocking { lockAllConfigurations() }

// Runs the real rules tests without resolving Paper: useful when its repository is unavailable.
val engine = sourceSets.create("engine") {
    java.setSrcDirs(listOf("src/main/java"))
    java.include("fr/marcy/nocturne/game/**", "fr/marcy/nocturne/role/**", "fr/marcy/nocturne/player/Participant.java")
    java.include("fr/marcy/nocturne/simulation/engine/**", "fr/marcy/nocturne/simulation/scenario/**",
        "fr/marcy/nocturne/simulation/preset/SimulationPreset.java", "fr/marcy/nocturne/simulation/report/SimulationReport.java")
    java.exclude("fr/marcy/nocturne/game/GameController.java")
}
val engineTest = sourceSets.create("engineTest") {
    java.setSrcDirs(listOf("src/test/java"))
    java.exclude(
        "fr/marcy/nocturne/game/ArenaSeatingTest.java",
        "fr/marcy/nocturne/simulation/persistence/**",
        "fr/marcy/nocturne/connected/**",
        "fr/marcy/nocturne/gui/**",
        "fr/marcy/nocturne/presentation/**",
        "fr/marcy/nocturne/config/**",
        "fr/marcy/nocturne/persistence/**",
        "fr/marcy/nocturne/world/**",
        "fr/marcy/nocturne/player/**",
        "fr/marcy/nocturne/listener/**",
        "fr/marcy/nocturne/bootstrap/**",
        "fr/marcy/nocturne/command/**"
    )
    compileClasspath += engine.output
    runtimeClasspath += engine.output
}
configurations[engineTest.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[engineTest.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())
tasks.register<Test>("engineTest") {
    description = "Tests the actual game engine independently of the Paper API."
    group = "verification"
    testClassesDirs = engineTest.output.classesDirs
    classpath = engineTest.runtimeClasspath
}

tasks.register<JavaExec>("simulationCampaign") {
    group = "verification"
    description = "Runs a seeded comparative campaign of headless bot games and exports CSV reports."
    classpath = engine.runtimeClasspath
    mainClass = "fr.marcy.nocturne.simulation.engine.CampaignCli"
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
    maxHeapSize = "512m"
}

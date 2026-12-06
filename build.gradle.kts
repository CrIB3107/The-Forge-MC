plugins {
    java
}

val pluginVersion = project.property("pluginVersion") as String
val paperApi = project.property("paperApi") as String
val apiVersion = project.property("apiVersion") as String
val javaVer = (project.property("javaVersion") as String).toInt()

group = "com.theforgemc"
version = pluginVersion

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Paper ya incluye Adventure (MiniMessage) y el driver SQLite en el servidor.
    compileOnly("io.papermc.paper:paper-api:$paperApi")
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release.set(javaVer)
    }
    processResources {
        val props = mapOf(
            "version" to pluginVersion,
            "apiVersion" to apiVersion
        )
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") { expand(props) }
    }
    jar {
        archiveBaseName.set("TheForgeMC")
    }
}

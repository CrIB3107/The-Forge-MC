plugins {
    java
}

group = "com.theforgemc"
version = property("pluginVersion") as String

val javaVer = (property("javaVersion") as String).toInt()

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Paper ya incluye Adventure (MiniMessage) y el driver SQLite en el servidor.
    compileOnly("io.papermc.paper:paper-api:${property("paperApi")}")
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release.set(javaVer)
    }
    processResources {
        val props = mapOf(
            "version" to project.version.toString(),
            "apiVersion" to property("apiVersion").toString()
        )
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") { expand(props) }
    }
    jar {
        archiveBaseName.set("TheForgeMC")
    }
}

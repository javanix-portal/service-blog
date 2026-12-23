pluginManagement {
    repositories {
        maven {
            url = uri("https://javanix-portal.github.io/shared-java-libs/maven")
            content { includeGroup("com.javanix.portal") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "blog"

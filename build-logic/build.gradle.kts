plugins {
  `kotlin-dsl`
}

dependencies {
  implementation(plugin(libs.plugins.errorprone))
  implementation(plugin(libs.plugins.nullaway))
  implementation(plugin(libs.plugins.spotless))
}

// The library behind a plugin, under the name Gradle publishes for every plugin.
fun plugin(plugin: Provider<PluginDependency>) = plugin.map { "${it.pluginId}:${it.pluginId}.gradle.plugin:${it.version}" }

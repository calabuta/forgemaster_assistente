import java.security.MessageDigest
import java.util.HexFormat

plugins {
    id("com.android.application") version "9.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.21" apply false
}

// Separe os arquivos gerados de cada cópia do projeto, inclusive no Android Studio.
val home = File(providers.systemProperty("user.home").get())
fun cacheFrom(name: String, fallback: File) =
    providers.environmentVariable(name).orNull?.let { File(it) }?.takeIf { it.isAbsolute } ?: fallback

fun platformCache(os: String) = when {
    os.startsWith("Windows") -> cacheFrom("LOCALAPPDATA", home.resolve("AppData/Local"))
    os.startsWith("Mac") -> home.resolve("Library/Caches")
    else -> cacheFrom("XDG_CACHE_HOME", home.resolve(".cache"))
}
val cache = platformCache(providers.systemProperty("os.name").get())
val digest = MessageDigest.getInstance("SHA-256").digest(rootDir.canonicalPath.toByteArray())
val checkout = HexFormat.of().formatHex(digest, 0, 8)
val localRoot = cache.canonicalFile.resolve("ForgeMasterAssistente/$checkout")
fun localDirectory(name: String) = localRoot.resolve(name).also { dir ->
    require(cache.isAbsolute && dir == dir.canonicalFile &&
        !dir.toPath().startsWith(rootDir.parentFile.canonicalFile.toPath()) &&
        dir.toPath().none { it.toString().startsWith("OneDrive", ignoreCase = true) }) {
        "Escolha um cache local fora do OneDrive e do projeto. Destino recusado: $dir"
    }
}

allprojects {
    layout.buildDirectory.fileValue(localDirectory(name))
    extra["kotlin.project.persistent.dir"] = localDirectory("kotlin").absolutePath
}

val appBuild = project(":app").layout.buildDirectory
tasks.register("printApkDir") {
    group = "help"
    description = "Mostra o diretório local dos APKs desta cópia do projeto."
    val apkDirectory = appBuild.dir("outputs/apk")
    doLast { println(apkDirectory.get().asFile.absolutePath) }
}

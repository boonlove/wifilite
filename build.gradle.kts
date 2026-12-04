plugins {
    id("com.android.application") version "9.2.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
}

val androidMinSdkVersion by extra(29)
val androidTargetSdkVersion by extra(37)
val androidCompileSdkVersion by extra(37)
val androidNameSpace by extra("dev.wifilite")
val androidApplicationId by extra("dev.wifilite")
val androidVersionCode by extra(getVersionCode())
val androidVersionName by extra(getVersionName())

fun getGitRef(): String {
    val process = Runtime.getRuntime().exec(
        arrayOf("git", "show-ref", "--verify", "--quiet", "refs/heads/main")
    )

    return if (process.waitFor() == 0) {
        "main"
    } else {
        "HEAD"
    }
}

fun getGitCommitCount(): Int {
    val ref = getGitRef()
    val process = Runtime.getRuntime().exec(arrayOf("git", "rev-list", "--count", ref))
    return process.inputStream.bufferedReader().use { it.readText().trim().toInt() }
}

fun getGitDescribe(): String {
    val ref = getGitRef()
    val process = Runtime.getRuntime().exec(arrayOf("git", "describe", "--tags", "--abbrev=0", ref))
    val result = process.inputStream.bufferedReader().use { it.readText().trim() }
    return result.ifEmpty { "v1.0.0" }
}

fun getVersionCode(): Int {
    val commitCount = getGitCommitCount()
    return commitCount
}

fun getVersionName(): String {
    return getGitDescribe().removePrefix("v")
}

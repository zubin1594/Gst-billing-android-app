plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

run {
    val keystoreFile = file("${rootDir}/debug.keystore")
    val base64File = file("${rootDir}/debug.keystore.base64")
    if (!keystoreFile.exists() && base64File.exists()) {
        val encoded = base64File.readText().replace(Regex("\\s+"), "")
        if (encoded.isNotEmpty()) {
            keystoreFile.writeBytes(java.util.Base64.getDecoder().decode(encoded))
        }
    }
}


package app.lingyun.astrbot.remote.core.auth

/**
 * 存进设备的密文出口。Android 实现见 [KeystoreSecretBox]：密钥在 AndroidKeyStore 里，
 * 不进 APK、不进备份、拿到 DataStore 文件也解不开。
 */
interface SecretBox {

    fun encrypt(plain: String): String

    /** 解不开要抛异常，由调用方决定是丢弃还是提示。 */
    fun decrypt(blob: String): String
}

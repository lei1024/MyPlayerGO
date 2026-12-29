package lei.myplayergo.core

import android.content.Context
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.TimeZone

object NativeBridge {
    init { System.loadLibrary("mpgcore") }
    private external fun startNative(config: ByteArray): ByteArray
    private external fun callNative(method: ByteArray,args: ByteArray): ByteArray
    private external fun drainNative(): ByteArray
    private fun decode(bytes: ByteArray): Any {
        val envelope = JSONObject(bytes.toString(Charsets.UTF_8))
        check(envelope.optBoolean("ok")) { envelope.optString("error", "共享核心调用失败") }
        return envelope.opt("data") ?: JSONObject.NULL
    }

    suspend fun start(context: Context) = withContext(Dispatchers.IO) {
        val certFile=File(context.filesDir,"cloud-ca.pem")
        context.assets.open("cacert.pem").use { input -> certFile.outputStream().use { output -> input.copyTo(output) } }
        val config = json(
            "openList" to File(context.applicationInfo.nativeLibraryDir,"libopenlist.so").absolutePath,
            "certFile" to certFile.absolutePath,
            "dataDir" to File(context.filesDir,"core").absolutePath,
            "cacheDir" to File(context.cacheDir,"core").absolutePath,
            "downloadDir" to (context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(context.filesDir,"downloads")).absolutePath,
            "container" to context.applicationInfo.dataDir, "language" to Locale.getDefault().toLanguageTag(),
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}", "timeZone" to TimeZone.getDefault().id,
            "light" to false, "memoryLimitMb" to 256, "diskCacheMb" to 512
        )
        decode(startNative(config.toString().toByteArray()))
    }
    suspend fun call(name:String,vararg args:Any?):Any = withContext(Dispatchers.IO) {
        decode(callNative(name.toByteArray(), JSONArray(args.toList()).toString().toByteArray()))
    }
    suspend fun drain(): List<JSONObject> = withContext(Dispatchers.IO) { (decode(drainNative()) as JSONArray).objects() }
}
fun json(vararg pairs: Pair<String,Any?>) = JSONObject().apply { pairs.forEach { (key,value) -> put(key,value ?: JSONObject.NULL) } }
fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
fun JSONObject.name() = optString("title").ifBlank { optString("name").ifBlank { optString("path").substringAfterLast('/') } }

package lei.myplayergo.core

import org.json.JSONObject
import java.net.URI

/** Authorization presentation maps directly from upstream internal/drives.Kind. */
data class DriveAuth(
    val flow:String,val loginUrl:String,val cookieUrl:String,val cookieName:String,val tokenUrl:String
) {
    val qr:Boolean get()=flow in setOf("115","aliyun","driver")
    val web:Boolean get()=flow=="cookie" && loginUrl.isNotBlank() && cookieUrl.isNotBlank() && cookieName.isNotBlank()
    val token:Boolean get()=flow=="page" || flow=="aliyun" || tokenUrl.isNotBlank()
    companion object {
        fun from(form:JSONObject?)=DriveAuth(form?.optString("flow").orEmpty(),form?.optString("loginUrl").orEmpty(),
            form?.optString("cookieUrl").orEmpty(),form?.optString("cookieName").orEmpty(),form?.optString("tokenUrl").orEmpty())
    }
    fun cookiePresent(cookie:String):Boolean = cookieName.isNotBlank() &&
        cookie.split(';').any { part->part.substringBefore('=').trim()==cookieName && part.substringAfter('=',"").isNotBlank() }
}

/** Standard browser desktop mode, preserving the installed Chromium version. */
fun desktopSiteAgent(userAgent:String):String {
    val version=Regex("Chrome/([0-9.]+)").find(userAgent)?.groupValues?.get(1) ?: "130.0.0.0"
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
}

/** Main-frame HTTPS navigation is restricted to the two providers' sites. */
fun allowedDrivePage(kind:String,url:String):Boolean {
    val base=when(kind){"quark"->"quark.cn";"uc"->"uc.cn";else->return false}
    val urlParts=runCatching{URI(url)}.getOrNull()?:return false
    val host=urlParts.host?.lowercase().orEmpty()
    return urlParts.scheme=="https" && urlParts.rawUserInfo==null && (host==base||host.endsWith(".$base"))
}

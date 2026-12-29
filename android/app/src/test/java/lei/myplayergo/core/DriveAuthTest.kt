package lei.myplayergo.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DriveAuthTest {
    @Test fun providerFlowsComeFromSharedCore() {
        val q=DriveAuth.from(JSONObject("""{"flow":"cookie","loginUrl":"https://pan.quark.cn/","cookieUrl":"https://drive.quark.cn/","cookieName":"__pus"}"""))
        assertTrue(q.web);assertFalse(q.qr)
        assertTrue(q.cookiePresent("other=ignored; __pus=test-value"))
        assertFalse(q.cookiePresent("prefix__pus=wrong; __pus="))
        assertTrue(DriveAuth.from(JSONObject("""{"flow":"aliyun"}""")).qr)
        assertTrue(DriveAuth.from(JSONObject("""{"flow":"page"}""")).token)
    }
    @Test fun desktopSiteModePreservesEngineVersion() {
        val ua=desktopSiteAgent("Mozilla/5.0 (Linux; Android 15) Chrome/135.0.7049.38 Mobile")
        assertTrue(ua.contains("Chrome/135.0.7049.38"))
        assertFalse(ua.contains("Mobile"));assertFalse(ua.contains("Android"))
    }
    @Test fun mainFrameHostPolicy() {
        assertTrue(allowedDrivePage("quark","https://pan.quark.cn/"))
        assertTrue(allowedDrivePage("quark","https://drive.quark.cn/login"))
        assertTrue(allowedDrivePage("uc","https://drive.uc.cn/"))
        listOf("https://h5.sm.cn/promo","https://quark.cn.evil.example/","https://evilquark.cn/","http://pan.quark.cn/","https://evil@pan.quark.cn/","file:///tmp/nope").forEach {
            assertFalse(it,allowedDrivePage("quark",it))
        }
    }
}

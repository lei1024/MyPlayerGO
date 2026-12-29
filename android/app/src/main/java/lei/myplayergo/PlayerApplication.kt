package lei.myplayergo

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import lei.myplayergo.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class PlayerApplication: Application() {
    lateinit var model:PlayerModel
    override fun onCreate() { super.onCreate(); model=PlayerModel(this) }
}

class PlayerModel(private val app:Application) {
    val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    val engine=MpvEngine(app,scope)
    var state by mutableStateOf(JSONObject()); private set
    var library by mutableStateOf(emptyList<JSONObject>()); private set
    var entries by mutableStateOf(emptyList<JSONObject>()); private set
    var activeServer by mutableStateOf<JSONObject?>(null); private set
    var directory by mutableStateOf(""); private set
    var downloads by mutableStateOf(emptyList<JSONObject>()); private set
    var channels by mutableStateOf(emptyList<JSONObject>()); private set
    var iptvSources by mutableStateOf(emptyList<JSONObject>()); private set
    var tickets by mutableStateOf(emptyList<JSONObject>()); private set
    var local by mutableStateOf(emptyList<JSONObject>()); private set
    var ready by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf("")
    var playerVisible by mutableStateOf(false); private set
    var driveStatus by mutableStateOf(JSONObject()); private set
    var driveForms by mutableStateOf(emptyList<JSONObject>()); private set
    var driveBusy by mutableStateOf(false); private set
    var driveError by mutableStateOf(""); private set
    var driveSignIn by mutableStateOf(JSONObject()); private set
    private var driveGeneration=0
    var title by mutableStateOf(""); private set
    var comments by mutableStateOf(emptyList<JSONObject>()); private set
    var discTitles by mutableStateOf(emptyList<JSONObject>()); private set
    private var discRequest:JSONObject?=null
    private var pendingSubtitles=emptyList<String>()
    private var subtitlesAttached=false
    private var currentUri:Uri?=null
    private var progressTick=0
    private var remote=false
    private val prefs=app.getSharedPreferences("media",0)
    init {
        local=runCatching { JSONArray(prefs.getString("local","[]")).objects() }.getOrDefault(emptyList())
        scope.launch {
            try { NativeBridge.start(app); refreshState(); ready=true } catch(e:Throwable) { error=e.message?: "核心初始化失败" }
            if(ready) launch {
                while(isActive) {
                    try { NativeBridge.drain().forEach { event(it) } } catch(e:Exception) { error=e.message.orEmpty() }
                    delay(150)
                }
            }
            while(isActive) {
                if(playerVisible && remote && ready) runCatching {
                    NativeBridge.call("HostState",engine.hostState(),true)
                    if(engine.snapshot.ready && !subtitlesAttached) {
                        subtitlesAttached=true
                        val side=(NativeBridge.call("HostSideSubtitles") as? JSONArray).strings()
                        (pendingSubtitles+side).distinct().forEach { engine.command("sub-add",it,"auto") }
                    }
                    if(engine.snapshot.ready) comments=(NativeBridge.call("DanmakuComments") as? JSONArray).objects()
                }
                if(playerVisible && ++progressTick%5==0) checkpointLocal()
                delay(1000)
            }
        }
    }
    private suspend fun refreshState() { state=NativeBridge.call("GetState") as JSONObject }
    fun job(action:suspend ()->Unit)=scope.launch {
        if(busy) return@launch
        busy=true; error=""
        try { action() } catch(e:Exception) { error=e.message?: "操作失败" } finally { busy=false }
    }
    fun refresh()=job { refreshState() }
    fun browse(server:JSONObject,path:String="/")=job {
        val result=NativeBridge.call("ListDirectory",server.optString("id"),path) as JSONObject
        activeServer=server; directory=result.optString("path",path); entries=result.optJSONArray("entries").objects()
    }
    fun clearBrowse() { activeServer=null; entries=emptyList(); directory="" }
    fun parent() { val server=activeServer ?: return
        if(directory.isBlank() || directory=="/") clearBrowse()
        else browse(server,directory.trimEnd('/').substringBeforeLast('/',"").ifBlank { "/" })
    }
    fun scan()=job {
        val all=(NativeBridge.call("ScanAllSources") as? JSONArray).objects()
        val req=all.map { json("key" to "${it.optString("serverId")}|${it.optString("path")}","name" to it.name()) }
        val meta=runCatching { NativeBridge.call("MetaLookup",JSONArray(req)) as JSONObject }.getOrDefault(JSONObject())
        library=all.map { item ->
            val key="${item.optString("serverId")}|${item.optString("path")}"
            val match=meta.optJSONObject(key)
            if(match!=null) JSONObject(item.toString()).apply {
                listOf("posterUrl","backdropUrl","overview","year","title").forEach { field -> if(match.has(field)&&match.optString(field).isNotBlank()) put(field,match.get(field)) }
            } else item
        }
    }
    fun refreshDriveForms()=scope.launch {
        if(driveBusy)return@launch
        driveBusy=true; driveError=""
        try {
            driveStatus=NativeBridge.call("AndroidDriveStatus") as JSONObject
            if(driveStatus.optBoolean("installed")&&driveStatus.optBoolean("enabled")) {
                driveForms=(NativeBridge.call("AndroidDriveForms") as? JSONArray).objects()
            } else driveForms=emptyList()
        } catch(e:Exception) { driveError=e.message?:"网盘引擎启动失败" } finally { driveBusy=false }
    }
    fun setDriveEnabled(enabled:Boolean)=scope.launch {
        if(driveBusy)return@launch
        driveBusy=true;driveError=""
        try {
            NativeBridge.call("AndroidDriveEnabled",enabled);refreshState()
            driveStatus=NativeBridge.call("AndroidDriveStatus") as JSONObject
            driveForms=if(enabled)(NativeBridge.call("AndroidDriveForms") as? JSONArray).objects() else emptyList()
        } catch(e:Exception) {driveError=e.message.orEmpty()} finally {driveBusy=false}
    }
    fun clearDriveError(){driveError=""}
    fun resetDriveSignIn(){driveSignIn=JSONObject();driveError=""}
    fun startDriveQr(kind:String, serverId:String, space:String)=scope.launch {
        if (driveBusy) return@launch
        val generation=++driveGeneration
        driveBusy=true;driveError="";driveSignIn=json("kind" to kind,"phase" to "loading")
        try {
            val result=NativeBridge.call("DriveSignInStart",kind,serverId,json("space" to space)) as JSONObject
            if(generation!=driveGeneration) {
                NativeBridge.call("DriveSignInCancel",result.optLong("id"))
            } else if(driveSignIn.optString("phase")=="loading") driveSignIn=result
        } catch(e:Exception) {
            if(generation==driveGeneration) { driveError=e.message.orEmpty();driveSignIn=json("kind" to kind,"phase" to "error") }
        } finally { if(generation==driveGeneration)driveBusy=false }
    }
    fun cancelDriveQr()=scope.launch {
        ++driveGeneration
        val id=driveSignIn.optLong("id")
        driveSignIn=JSONObject();driveBusy=false
        if(id!=0L)runCatching{NativeBridge.call("DriveSignInCancel",id)}
    }
    fun connectDrive(kind:String,serverId:String,name:String,values:JSONObject)=scope.launch {
        if(driveBusy)return@launch
        driveBusy=true;driveError="";driveSignIn=json("kind" to kind,"phase" to "opening")
        try {
            val server=NativeBridge.call("AndroidDriveSignInForm",kind,serverId,name,values) as JSONObject
            refreshState()
            driveSignIn=json("kind" to kind,"phase" to "done","server" to server)
        } catch(e:Exception) {
            driveError=e.message?:"连接失败";driveSignIn=json("kind" to kind,"phase" to "error")
        } finally {
            driveBusy=false
            values.keys().asSequence().toList().forEach { values.remove(it) }
        }
    }
    fun removeServer(id:String)=job { NativeBridge.call("DeleteServer",id);clearBrowse();refreshState() }
    fun addCurrentFolderToLibrary()=job {
        val server=activeServer ?: return@job
        val updated=JSONObject(server.toString())
        val paths=server.optJSONArray("libraryPaths").strings().toMutableSet()
        paths.add(directory.ifBlank { "/" }); updated.put("libraryPaths",JSONArray(paths.toList()))
        activeServer=NativeBridge.call("UpsertServer",updated) as JSONObject;refreshState()
    }
    fun configureMetadata(key:String)=job { val settings=JSONObject(state.optJSONObject("settings")?.toString()?:"{}");settings.put("tmdbKey",key);NativeBridge.call("SaveSettings",settings);refreshState() }
    fun configureCloud(host:String,port:String,path:String,username:String,pass:String,account:String,mode:String)=job {
        state=NativeBridge.call("AccountCloudEnable",json("syncHost" to host,"syncPort" to (port.toIntOrNull()?:443),"syncScheme" to "https","syncPath" to path,"syncUser" to username,"syncPassword" to pass),mode,account) as JSONObject
    }
    fun saveServer(server:JSONObject)=job {
        val testing=NativeBridge.call("TestServer",server) as JSONObject
        if(testing.has("ok")&&!testing.optBoolean("ok")) kotlin.error(testing.optString("message",testing.optString("error","连接失败")))
        if(testing.optString("hostKey").isNotBlank()) server.put("hostKey",testing.optString("hostKey"))
        val records=state.optJSONArray("servers").objects().filter { it.optString("id")!=server.optString("id") }.plus(server)
        NativeBridge.call("SaveServers",JSONArray(records)); refreshState()
    }
    fun newServer(protocol:String,name:String,host:String,port:String,path:String,user:String,password:String,scheme:String)=json(
        "id" to UUID.randomUUID().toString(),"protocol" to protocol,"name" to name.ifBlank { host },
        "host" to host,"port" to (port.toIntOrNull()?:0),"path" to path,"scheme" to scheme,"username" to user,"password" to password
    )
    fun saveFavorite(item:JSONObject)=job {
        val id=item.optString("id").ifBlank { item.optString("mediaId") }
        if(id.isBlank()) kotlin.error("媒体尚无片库 ID")
        val ids=state.optJSONArray("favoriteIds").strings().toMutableSet()
        if(!ids.remove(id)) ids.add(id)
        NativeBridge.call("SaveFavorites",JSONArray(ids.toList())); refreshState()
    }
    fun openUri(uri:Uri,remember:Boolean=true) {
        scope.launch {
            try {
                if(remote) closeRemote()
                if(remember) runCatching { app.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val display=app.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { c ->
                    if(c.moveToFirst()) c.getString(0) else null
                } ?: uri.lastPathSegment ?: "本地视频"
                val descriptor=app.contentResolver.openFileDescriptor(uri,"r") ?: kotlin.error("无法打开文件")
                val fd=descriptor.detachFd(); descriptor.close()
                currentUri=uri; remote=false; title=display
                val existing=local.firstOrNull { it.optString("uri")==uri.toString() }
                local=listOf(json("uri" to uri.toString(),"title" to display,"position" to (existing?.optDouble("position",0.0)?:0.0)))+local.filterNot { it.optString("uri")==uri.toString() }
                persistLocal()
                playerVisible=true; engine.load("fdclose://$fd",display,existing?.optDouble("position",0.0)?:0.0)
            } catch(e:Throwable) { error=e.message?: "无法读取文件"; playerVisible=false }
        }
    }
    private fun persistLocal() { prefs.edit().putString("local",JSONArray(local).toString()).apply() }
    fun play(item:JSONObject,serverId:String=activeServer?.optString("id").orEmpty())=job {
        if(item.has("uri")) { openUri(Uri.parse(item.optString("uri"))); return@job }
        title=item.name(); remote=true; currentUri=null;discTitles=emptyList();discRequest=null;comments=emptyList();subtitlesAttached=false;pendingSubtitles=emptyList()
        val actual=item.optJSONObject("media")?:item
        val req=json("path" to actual.optString("path",item.optString("path")),"title" to title,
            "serverId" to actual.optString("serverId",serverId),"mediaId" to actual.optString("mediaId",actual.optString("id")),
            "startSec" to actual.optDouble("positionSec",0.0),"hasBlurayMenu" to (actual.optBoolean("hasBlurayMenu")||item.optString("kind")=="disc"),
            "reportItemId" to actual.optString("remoteId"))
        playerVisible=true
        try { NativeBridge.call("HostPlay",req) } catch(e:Exception) { playerVisible=false; remote=false; throw e }
    }
    fun testClip()=scope.launch {
        try {
            val file=File(app.cacheDir,"diagnostic.mp4")
            withContext(Dispatchers.IO) { app.assets.open("diagnostic.mp4").use { input -> file.outputStream().use { input.copyTo(it) } } }
            if(remote) closeRemote()
            currentUri=null;remote=false;title="播放诊断 · 本地测试片";playerVisible=true;engine.load(file.absolutePath,title)
        } catch(e:Throwable) { error=e.message.orEmpty() }
    }
    private suspend fun event(e:JSONObject) {
        val data=e.optJSONObject("data")
        when(e.optString("name")) {
            "mpg:load" -> if(data!=null && remote && playerVisible) {
                val req=data.optJSONObject("request")?:JSONObject()
                try {
                    val path=when(data.optString("kind")) {
                        "bytes" -> NativeBridge.call("AndroidStream",data.optString("server"),data.optString("path")).toString()
                        "url" -> data.optString("url")
                        "disc" -> {
                            if(req.optString("displayPath").isNotBlank()) req.put("path",req.optString("displayPath"))
                            discRequest=JSONObject(req.toString())
                            val plan=NativeBridge.call("AndroidDisc",req) as JSONObject
                            discTitles=plan.optJSONArray("titles").objects()
                            if(plan.optString("device").isNotBlank()) { engine.ensure(); engine.property("bluray-device",plan.optString("device")) }
                            plan.optString("path").ifBlank { kotlin.error("没有可直接播放的蓝光标题") }
                        }
                        else -> data.optString("path")
                    }
                    title=req.optString("title",data.optString("name",title))
                    pendingSubtitles=data.optJSONArray("subFiles").strings();subtitlesAttached=false
                    engine.load(path,title,req.optDouble("startSec",0.0),data.optJSONObject("headers"))
                } catch(ex:Throwable) { error=ex.message.orEmpty(); playerVisible=false; remote=false }
            }
            "mpg:command" -> if(remote && playerVisible && data!=null) {
                val args=data.optJSONArray("args")?.strings().orEmpty()
                if(args.isNotEmpty() && args[0] in setOf("seek","set_property","set","cycle","add","sub-add","audio-add","stop","script-message","show-text","playlist-next")) engine.command(*args.toTypedArray())
            }
            "mpg:stopped" -> if(remote) { engine.stop(); remote=false;playerVisible=false }
            "myplayergo:drive-signin" -> if(data!=null && data.optLong("id")!=0L && data.optString("kind")==driveSignIn.optString("kind") && (driveSignIn.optLong("id")==0L||driveSignIn.optLong("id")==data.optLong("id"))) {
                driveSignIn=data
                if(data.optString("phase")=="done")refreshState()
                if(data.optString("phase")=="error")driveError=data.optString("error")
            }
            "myplayergo:iptv-changed" -> runCatching { refreshTv() }
            "myplayergo:downloads" -> runCatching { refreshDownloads() }
        }
    }
    private suspend fun closeRemote() {
        if(remote) {
            runCatching { NativeBridge.call("HostState",engine.hostState(),false);NativeBridge.call("HostSaveProgress");NativeBridge.call("HostClose") }
            remote=false
        }
    }
    fun selectDiscTitle(playlist:String)=job {
        val req=JSONObject(discRequest?.toString()?:kotlin.error("没有蓝光播放请求"))
        req.put("discPlaylist",playlist);req.put("startSec",0.0)
        val plan=NativeBridge.call("AndroidDisc",req) as JSONObject
        val path=plan.optString("path").ifBlank { kotlin.error("无法解析标题") }
        discRequest=req;discTitles=plan.optJSONArray("titles").objects();engine.load(path,title)
    }
    fun checkpointLocal() {
        val uri=currentUri ?: return
        if(!engine.snapshot.ready) return
        val pos=if(engine.snapshot.eof) 0.0 else engine.snapshot.position
        local=local.map { if(it.optString("uri")==uri.toString()) JSONObject(it.toString()).put("position",pos) else it }
        persistLocal()
    }
    fun checkpoint() { checkpointLocal(); if(remote && playerVisible) scope.launch { runCatching { NativeBridge.call("HostState",engine.hostState(),false);NativeBridge.call("HostSaveProgress") } } }
    fun closePlayer()=scope.launch {
        checkpointLocal()
        closeRemote();currentUri=null;engine.stop();playerVisible=false;comments=emptyList();discTitles=emptyList();discRequest=null; if(ready) runCatching { refreshState() }
    }
    fun refreshDl()=job { refreshDownloads() }
    private suspend fun refreshDownloads() { downloads=(NativeBridge.call("DownloadsGet") as JSONObject).optJSONArray("items").objects() }
    fun download(item:JSONObject)=job { val req=JSONObject((item.optJSONObject("media")?:item).toString())
        req.put("title",item.name()); if(!req.has("serverId"))req.put("serverId",activeServer?.optString("id").orEmpty())
        NativeBridge.call("DownloadsStart",JSONArray(listOf(req)));refreshDownloads()
    }
    fun pauseDownloads(pause:Boolean)=job { NativeBridge.call(if(pause)"DownloadsPauseAll" else "DownloadsResumeAll");refreshDownloads() }
    fun playDownload(item:JSONObject) { val path=item.optString("localPath"); if(item.optString("state")=="done" && path.isNotBlank()) {
        scope.launch { closeRemote(); currentUri=null;title=item.name();playerVisible=true; engine.load(path,title) }
    } }
    private suspend fun refreshTv() { val tv=NativeBridge.call("IptvGetData") as JSONObject; channels=tv.optJSONArray("channels").objects();iptvSources=tv.optJSONArray("sources").objects() }
    fun tv()=job { refreshTv() }
    fun addTv(name:String,url:String)=job { NativeBridge.call("IptvSaveSource",json("name" to name,"url" to url));refreshTv() }
    fun playTv(channel:JSONObject)=job {
        title=channel.name();remote=true;currentUri=null;playerVisible=true;subtitlesAttached=false;pendingSubtitles=emptyList();comments=emptyList();discTitles=emptyList()
        try { NativeBridge.call("IptvPlay",channel.optString("id"),"") } catch(e:Exception){ playerVisible=false;remote=false;throw e }
    }
    fun sync()=job { NativeBridge.call("AccountSyncNow");refreshState() }
    fun tickets()=job { tickets=(NativeBridge.call("TicketList") as? JSONArray).objects() }
    fun danmaku(server:String)=job { NativeBridge.call("DanmakuSetServer",server);NativeBridge.call("DanmakuSetOn",true) }
    fun readComments()=job { comments=(NativeBridge.call("DanmakuComments") as? JSONArray).objects() }
}

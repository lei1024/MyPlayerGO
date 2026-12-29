package lei.myplayergo.core

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Track(val id:Int,val type:String,val title:String,val selected:Boolean)
data class Playback(val title:String="", val ready:Boolean=false, val loading:Boolean=false,
    val paused:Boolean=true, val position:Double=0.0, val duration:Double=0.0,
    val width:Int=0,val height:Int=0,val decoder:String="",val gamma:String="",
    val tracks:List<Track> = emptyList(),val speed:Double=1.0,val volume:Double=100.0,
    val eof:Boolean=false,val error:String="")

class MpvEngine(private val context:Context,private val scope:CoroutineScope) {
    var snapshot by mutableStateOf(Playback()); private set
    private var initialized=false
    private var attached=false
    private var pending:Pair<String,Double>?=null
    private var active=false
    private val observer=object:MPVLib.EventObserver {
        override fun eventProperty(property:String) {}
        override fun eventProperty(property:String,value:Long) {}
        override fun eventProperty(property:String,value:Boolean) {}
        override fun eventProperty(property:String,value:String) {}
        override fun eventProperty(property:String,value:Double) {}
        override fun event(eventId:Int) {
            scope.launch {
                when(eventId) {
                    6 -> { snapshot=snapshot.copy(loading=true,eof=false,error="") }
                    8 -> { snapshot=snapshot.copy(ready=true,loading=false); refresh() }
                    7 -> if(active && snapshot.loading) snapshot=snapshot.copy(loading=false,error="无法打开媒体，请检查文件或网络")
                    17,21 -> refresh()
                }
            }
        }
    }

    fun ensure() {
        if(initialized) return
        MPVLib.create(context)
        val dir=File(context.filesDir,"mpv").apply { mkdirs() }
        val options=mapOf("config" to "no","config-dir" to dir.absolutePath,
            "gpu-shader-cache-dir" to context.cacheDir.absolutePath,"vo" to "gpu",
            "gpu-context" to "android","hwdec" to (if(android.os.Build.FINGERPRINT.contains("generic") || android.os.Build.MODEL.contains("sdk",true)) "no" else "auto-safe"),"ao" to "audiotrack,opensles",
            "idle" to "yes","keep-open" to "yes","force-window" to "no","input-default-bindings" to "no",
            "cache" to "yes","demuxer-max-bytes" to "96MiB","tls-verify" to "yes",
            "sub-font" to "sans-serif","sub-auto" to "fuzzy")
        options.forEach { (k,v)->MPVLib.setOptionString(k,v) }
        runCatching {
            val cert=File(dir,"cacert.pem")
            context.assets.open("cacert.pem").use { input -> cert.outputStream().use { output -> input.copyTo(output) } }
            MPVLib.setOptionString("tls-ca-file",cert.absolutePath)
        }
        MPVLib.init()
        MPVLib.addObserver(observer)
        initialized=true
        scope.launch { while(isActive) { if(active) refresh(); delay(250) } }
    }
    fun surface(context:Context) = SurfaceView(context).apply {
        ensure()
        holder.addCallback(object:SurfaceHolder.Callback {
            override fun surfaceCreated(holder:SurfaceHolder) {
                MPVLib.attachSurface(holder.surface); attached=true
                MPVLib.setPropertyString("force-window","yes")
                MPVLib.setPropertyString("vo","gpu")
                startPending()
            }
            override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int) {
                MPVLib.setPropertyString("android-surface-size","${width}x${height}")
            }
            override fun surfaceDestroyed(holder:SurfaceHolder) {
                attached=false; MPVLib.setPropertyString("vo","null")
                MPVLib.setPropertyString("force-window","no"); MPVLib.detachSurface()
            }
        })
    }
    fun load(path:String,title:String,start:Double=0.0,headers:JSONObject?=null) {
        ensure()
        snapshot=Playback(title=title,loading=true,paused=false)
        active=true
        val fields=headers?.keys()?.asSequence()?.mapNotNull { k ->
            val v=headers.optString(k); if(k.contains('\n')||k.contains('\r')||v.contains('\r')||v.contains('\n')) null else "$k: $v"
        }?.joinToString(",").orEmpty()
        MPVLib.setPropertyString("http-header-fields",fields)
        pending=path to start
        startPending()
    }
    private fun startPending() {
        if(!attached) return
        val (path,start)=pending ?: return
        pending=null
        MPVLib.setPropertyBoolean("pause",false)
        MPVLib.command(arrayOf("loadfile",path,"replace","0","start=${start.coerceAtLeast(0.0)}"))
    }
    fun command(vararg args:String) { if(initialized) MPVLib.command(args) }
    fun property(name:String,value:String) { if(initialized) MPVLib.setPropertyString(name,value) }
    fun toggle() { property("pause",if(snapshot.paused) "no" else "yes"); refresh() }
    fun seek(seconds:Double) { command("seek",seconds.coerceIn(0.0,snapshot.duration.coerceAtLeast(0.0)).toString(),"absolute+exact") }
    fun stop() { if(initialized) { active=false; pending=null; command("stop") }; snapshot=Playback() }
    private fun refresh() {
        if(!initialized || !active) return
        val count=(MPVLib.getPropertyInt("track-list/count")?:0).coerceIn(0,100)
        val tracks=(0 until count).mapNotNull { i ->
            val p="track-list/$i"; val id=MPVLib.getPropertyInt("$p/id")?:return@mapNotNull null
            val type=MPVLib.getPropertyString("$p/type").orEmpty()
            val name=MPVLib.getPropertyString("$p/title") ?: MPVLib.getPropertyString("$p/lang") ?: "$type $id"
            Track(id,type,name,MPVLib.getPropertyBoolean("$p/selected")?:false)
        }
        snapshot=snapshot.copy(paused=MPVLib.getPropertyBoolean("pause")?:snapshot.paused,
            position=MPVLib.getPropertyDouble("time-pos")?:snapshot.position,
            duration=MPVLib.getPropertyDouble("duration")?:snapshot.duration,
            width=MPVLib.getPropertyInt("width")?:0,height=MPVLib.getPropertyInt("height")?:0,
            decoder=MPVLib.getPropertyString("hwdec-current").orEmpty(),
            gamma=MPVLib.getPropertyString("video-params/gamma").orEmpty(),
            speed=MPVLib.getPropertyDouble("speed")?:1.0,volume=MPVLib.getPropertyDouble("volume")?:100.0,
            eof=MPVLib.getPropertyBoolean("eof-reached")?:false,tracks=tracks)
    }
    fun hostState()=json("running" to true,"loading" to snapshot.loading,"playing" to !snapshot.paused,
        "timePos" to snapshot.position,"duration" to snapshot.duration,"speed" to snapshot.speed,
        "volume" to snapshot.volume,"videoWidth" to snapshot.width,"videoHeight" to snapshot.height,
        "hwdecCurrent" to snapshot.decoder,"eof" to snapshot.eof,"error" to snapshot.error,
        "tracks" to JSONArray(snapshot.tracks.map { json("id" to it.id,"type" to it.type,"title" to it.title,"selected" to it.selected) }))
}

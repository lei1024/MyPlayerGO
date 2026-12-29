package lei.myplayergo

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import lei.myplayergo.design.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import lei.myplayergo.core.*
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlin.math.abs

private val bg:Color @Composable get()=MaterialTheme.colorScheme.background
private val surface:Color @Composable get()=MaterialTheme.colorScheme.surface
private val accent:Color @Composable get()=MaterialTheme.colorScheme.primary
private val muted:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant

class MainActivity:ComponentActivity() {
    private val model get()=(application as PlayerApplication).model
    var pip by mutableStateOf(false); private set
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.statusBarColor=android.graphics.Color.TRANSPARENT
        window.navigationBarColor=android.graphics.Color.TRANSPARENT
        val appearancePrefs=getSharedPreferences("appearance",0)
        setContent {
            var appearance by remember { mutableStateOf(appearancePrefs.getString("mode","system") ?: "system") }
            val dark=when(appearance){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
            val visible=model.playerVisible
            PlayerTheme(dark=visible||dark) {
            LaunchedEffect(visible,pip,dark) {
                val control=WindowInsetsControllerCompat(window,window.decorView)
                control.isAppearanceLightStatusBars=!visible&&!dark;control.isAppearanceLightNavigationBars=!visible&&!dark
                if(visible) { control.hide(WindowInsetsCompat.Type.systemBars()); control.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
                else { control.show(WindowInsetsCompat.Type.systemBars());requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; window.attributes=window.attributes.apply { screenBrightness=-1f } }
            }
            if(visible) PlaybackScreen(model,pip,this@MainActivity) else LibraryScreen(model,appearance){appearance=it;appearancePrefs.edit().putString("mode",it).apply()}
        } }
        process(intent)
    }
    override fun onPause() { super.onPause(); model.checkpoint() }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent);process(intent) }
    private fun process(intent:Intent?) { if(intent?.action==Intent.ACTION_VIEW) intent.data?.let { model.openUri(it,false) } }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if(model.playerVisible && !model.engine.snapshot.paused) enterPip() }
    fun enterPip() {
        if(!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build()) }
    }
    override fun onPictureInPictureModeChanged(inPictureInPictureMode:Boolean,newConfig:android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode,newConfig);pip=inPictureInPictureMode
    }
}

@Composable private fun LibraryScreen(m:PlayerModel,appearance:String,onAppearance:(String)->Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<JSONObject?>(null) }
    var driveServer by remember { mutableStateOf<JSONObject?>(null) }
    var query by remember { mutableStateOf("") }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { m.openUri(it) } }
    val open={ picker.launch(arrayOf("video/*","audio/*","application/octet-stream")) }
    val nav=listOf("首页","片库","片源","直播","我的")
    BackHandler(m.activeServer!=null && tab==2) { m.parent() }
    LaunchedEffect(tab,m.ready) { if(m.ready) when(tab) { 3->m.tv();4->m.refreshDl() } }
    Scaffold(containerColor=bg,contentWindowInsets=WindowInsets.safeDrawing,
        bottomBar={ NavigationCapsule(tab){tab=it;query=""} }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad),contentPadding=PaddingValues(horizontal=18.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(bottom=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("MYPLAYERGO",fontSize=10.sp,color=muted,letterSpacing=1.5.sp,fontWeight=FontWeight.SemiBold)
                        Text(nav[tab],style=MaterialTheme.typography.headlineLarge)
                    }
                    QuietIcon(Icons.Outlined.Link,"播放链接",{sheet="url"})
                    QuietIcon(Icons.Outlined.FolderOpen,"打开文件",open)
                }
                if(!m.ready) { LinearProgressIndicator(Modifier.fillMaxWidth());Text("正在连接",color=muted,fontSize=12.sp) }
                if(m.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(m.error.isNotBlank()) Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.errorContainer) {
                    Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){Text(m.error,Modifier.weight(1f),color=MaterialTheme.colorScheme.onErrorContainer,fontSize=13.sp);IconButton(onClick={m.error=""}){Icon(Icons.Outlined.Close,"关闭错误",tint=MaterialTheme.colorScheme.onErrorContainer)}}
                }
            }
            when(tab) {
                0 -> {
                    item {
                        HairlineCard {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Icon(Icons.Outlined.MovieFilter,null,Modifier.size(25.dp))}
                                    Column(Modifier.weight(1f).padding(start=12.dp)){Text("私人影院",style=MaterialTheme.typography.titleLarge);Text("${m.state.optJSONArray("servers").objects().size} 个片源 · ${m.library.size} 项媒体",style=MaterialTheme.typography.bodySmall,color=muted)}
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    Button(onClick=open,modifier=Modifier.weight(1f)){Icon(Icons.Outlined.PlayArrow,null,Modifier.size(18.dp));Text("打开媒体")}
                                    OutlinedButton(onClick={tab=2;sheet="server"},enabled=m.ready,modifier=Modifier.weight(1f)){Icon(Icons.Outlined.Add,null,Modifier.size(18.dp));Text("添加片源")}
                                }
                            }
                        }
                    }
                    item { FlatAction("连接我的网盘",Icons.Outlined.CloudQueue,"夸克、115、阿里、百度、天翼等",enabled=m.ready){tab=2;driveServer=null;sheet="drives"} }
                    if(m.library.isNotEmpty()) {
                        item { Section("最近影片","${m.library.size} 部已扫描媒体") }
                        items(m.library.take(6).chunked(2)) { row ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                row.forEach { v->PosterTile(v,Modifier.weight(1f),{selected=v;sheet="media"},{m.play(v)}) }
                                if(row.size==1)Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    item { Section("继续观看","") }
                    items(m.local){v->MediaRow(v,"本地  "+formatTime(v.optDouble("position",0.0)),onClick={m.play(v)})}
                    items(m.state.optJSONArray("history").objects()){v->MediaRow(v,"继续观看  "+formatTime(v.optDouble("positionSec",0.0)),onClick={m.play(v)})}
                    if(m.local.isEmpty()&&m.state.optJSONArray("history").objects().isEmpty()) item { Empty("还没有播放记录","打开视频后，这里会出现续播入口。") }
                    item { TextButton(onClick={m.testClip()}){Icon(Icons.Default.Science,null);Text(" 播放诊断测试片")} }
                }
                1 -> {
                    item { Row(verticalAlignment=Alignment.CenterVertically) {
                        OutlinedTextField(query,{query=it},placeholder={Text("搜索片库")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true,modifier=Modifier.weight(1f));IconButton(enabled=m.ready&&!m.busy,onClick={m.scan()}){Icon(Icons.Default.Refresh,"扫描片库")}
                    } }
                    val filtered=m.library.filter { it.name().contains(query,true) }
                    item { Section("媒体库","${filtered.size} 项 · 扫描你的片源") }
                    if(filtered.isEmpty()) item { Empty("片库尚未扫描","添加媒体源后，点右上角扫描。") }
                    items(filtered.chunked(2)) { row ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            row.forEach { v->PosterTile(v,Modifier.weight(1f),{selected=v;sheet="media"},{m.play(v)}) }
                            if(row.size==1)Spacer(Modifier.weight(1f))
                        }
                    }
                }
                2 -> {
                    val srv=m.activeServer
                    if(srv==null) {
                        item { FlatAction("添加网盘",Icons.Outlined.CloudQueue,"手机内置 OpenList",enabled=m.ready){driveServer=null;sheet="drives"} }
                        item { FlatAction("添加媒体源",Icons.Outlined.Add,"本地、NAS 与影视服务器",enabled=m.ready){sheet="server"} }
                        item { Section("我的片源","") }
                        items(m.state.optJSONArray("servers").objects()){v->
                            val kind=driveKind(v)
                            MediaRow(v,if(kind.isNotBlank()) "网盘 · "+driveName(kind)+(if(v.optBoolean("needsLogin")) " · 需要重新登录" else "") else v.optString("protocol").uppercase()+" · "+v.optString("host"),onClick={if(kind.isNotBlank()&&v.optBoolean("needsLogin")) {driveServer=v;sheet="drives"} else m.browse(v)},more={driveServer=v;sheet="sourceOptions"})
                        }
                        if(m.state.optJSONArray("servers").objects().isEmpty()) item { Empty("连接你的存储","直接登录网盘，或使用 SMB、WebDAV、NFS、SFTP、FTP 与 Jellyfin/Emby/Plex。") }
                    } else {
                        item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){TextButton(onClick={m.parent()},modifier=Modifier.weight(1f)) { Icon(Icons.Default.ArrowBack,null);Text(" "+srv.name(),maxLines=1) };TextButton(onClick={m.addCurrentFolderToLibrary()},enabled=!m.busy){Text("加入片库")}};Text(m.directory,color=muted,fontSize=12.sp) }
                        items(m.entries){v->val folder=v.optString("kind") in listOf("dir","folder","directory","share","library","series","season")
                            MediaRow(v,if(folder)"文件夹" else v.optString("kind"),onClick={if(folder)m.browse(srv,v.optString("path")) else m.play(v)},more=if(folder)null else { { selected=v;sheet="media" } },folder=folder)
                        }
                        if(m.entries.isEmpty()) item { Empty("没有可见文件","检查目录或媒体源权限。") }
                    }
                }
                3 -> {
                    item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){Button(onClick={sheet="iptv"},enabled=m.ready){Text("添加 M3U 片单")};OutlinedButton(onClick={m.tv()},enabled=m.ready){Text("刷新")}} }
                    items(m.iptvSources){v->Text(v.name(),color=accent,fontSize=13.sp)}
                    items(m.channels){v->MediaRow(v,v.optString("group"),onClick={m.playTv(v)})}
                    if(m.channels.isEmpty()) item { Empty("你的电视节目单","添加你有权访问的 M3U 地址，节目会显示在这里。") }
                }
                4 -> {
                    item { Section("离线下载","下载到应用专属目录") }
                    item { Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){OutlinedButton(onClick={m.refreshDl()},enabled=m.ready){Text("刷新")};OutlinedButton(onClick={m.pauseDownloads(true)},enabled=m.ready){Text("暂停")};OutlinedButton(onClick={m.pauseDownloads(false)},enabled=m.ready){Text("继续")}} }
                    items(m.downloads){v->MediaRow(v,v.optString("state")+" · "+v.optLong("bytes")/1024+" KB",onClick={m.playDownload(v)})}
                    if(m.downloads.isEmpty()) item { Empty("还没有下载任务","在片库或文件详情中选择下载。") }
                    item { Section("插件","手机本机运行，按需启动") }
                    item { MediaRow(json("title" to "网盘插件 · OpenList"),"添加、管理及重新登录网盘",onClick={driveServer=null;sheet="drives"}) }
                    item { Section("外观","") }
                    item { HairlineCard { Row(Modifier.padding(10.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("system" to "跟随系统","light" to "浅色","dark" to "深色").forEach{(key,name)->FilterChip(selected=appearance==key,onClick={onAppearance(key)},label={Text(name)})}} } }
                    item { Section("播放体验","能力与账户") }
                    item { MediaRow(json("title" to "账户同步"),"同步已配置的账户",onClick={m.sync()},more={sheet="cloud"}) }
                    item { MediaRow(json("title" to "配置海报与元数据"),"使用自己的 TMDB API Key",onClick={sheet="metadata"}) }
                    item { MediaRow(json("title" to "电影票夹"),"查看共享核心生成的记录",onClick={m.tickets();sheet="tickets"}) }
                    item { MediaRow(json("title" to "弹幕服务"),"使用自己的服务地址",onClick={sheet="danmaku"}) }
                    item { MediaRow(json("title" to "设备播放能力"),"HDR、解码器与蓝光能力说明",onClick={sheet="capabilities"}) }
                    item { Text("MyPlayerGO Android 0.3.0",color=muted,fontSize=12.sp) }
                }
            }
        }
    }
    when(sheet) {
        "drives" -> CloudDriveDialog(m,driveServer){sheet="";driveServer=null}
        "sourceOptions" -> driveServer?.let { srv ->
            val kind=driveKind(srv)
            AlertDialog(onDismissRequest={sheet=""},title={Text(srv.name())},text={Column {
                TextButton(onClick={m.browse(srv);sheet=""}){Text("浏览目录")}
                if(kind.isNotBlank()) TextButton(onClick={sheet="drives"}){Text("重新授权网盘")}
                TextButton(onClick={sheet="removeSource"}){Text("移除片源")}
            }},confirmButton={TextButton(onClick={sheet=""}){Text("完成")}})
        }
        "removeSource" -> driveServer?.let { srv -> AlertDialog(onDismissRequest={sheet=""},title={Text("移除 "+srv.name()+"？")},text={Text("只移除应用中的连接及授权，不删除网盘中的文件。")},confirmButton={Button(onClick={m.removeServer(srv.optString("id"));sheet=""}){Text("移除")}},dismissButton={TextButton(onClick={sheet=""}){Text("取消")}}) }

        "server" -> ServerDialog(m){sheet=""}
        "url" -> FormDialog("打开网络媒体",listOf("媒体地址" to "https://"),{sheet=""}){v->
            val u=v[0];if(u.startsWith("https://")||u.startsWith("http://")){m.play(json("title" to u.substringAfterLast('/'),"path" to u),"");sheet=""}else m.error="请填写 HTTP(S) 地址"
        }
        "iptv" -> FormDialog("添加 IPTV 片单",listOf("名称" to "","M3U 地址" to "https://"),{sheet=""}){v->m.addTv(v[0],v[1]);sheet=""}
        "metadata" -> FormDialog("TMDB API Key",listOf("API Key" to ""),{sheet=""}){v->m.configureMetadata(v[0]);sheet=""}
        "cloud" -> FormDialog("新建 HTTPS WebDAV 云账户",listOf("主机" to "","端口" to "443","同步目录" to "/MyPlayerGO","WebDAV 用户名" to "","WebDAV 密码" to "","新账户用户名" to ""),{sheet=""}){v->m.configureCloud(v[0],v[1],v[2],v[3],v[4],v[5],"new");sheet=""}
        "danmaku" -> FormDialog("设置弹幕服务",listOf("服务地址" to "https://"),{sheet=""}){v->m.danmaku(v[0]);sheet=""}
        "media" -> selected?.let { v->AlertDialog(onDismissRequest={sheet=""},title={Text(v.name())},text={Column {Text(v.optString("path"),color=muted);TextButton(onClick={m.download(v);sheet=""}){Text("下载到本机")};TextButton(onClick={m.saveFavorite(v);sheet=""}){Text("切换收藏")}}},confirmButton={Button(onClick={m.play(v);sheet=""}){Text("播放")}}) }
        "tickets" -> AlertDialog(onDismissRequest={sheet=""},title={Text("电影票夹")},text={Column(Modifier.verticalScroll(rememberScrollState())){if(m.tickets.isEmpty())Text("暂无票夹记录") else m.tickets.forEach { Text(it.name());HorizontalDivider() }}},confirmButton={TextButton(onClick={sheet=""}){Text("关闭")}})
        "capabilities" -> {
            val ctx=LocalContext.current
            val display=(ctx as? android.app.Activity)?.windowManager?.defaultDisplay
            val hdr=display?.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty()
            AlertDialog(onDismissRequest={sheet=""},title={Text("设备能力")},text={Text("系统 HDR 类型：${if(hdr.isEmpty())"未报告" else hdr.joinToString()}\n\n解码器与视频色彩参数在播放时显示。HDR 输入不代表原生 HDR 输出；Dolby Vision FEL 与 BD-J 完整菜单尚未经真机验证。")},confirmButton={TextButton(onClick={sheet=""}){Text("知道了")}})
        }
    }
}

@Composable private fun Section(title:String,subtitle:String) {
    Row(Modifier.fillMaxWidth().padding(top=9.dp,bottom=2.dp),verticalAlignment=Alignment.CenterVertically){
        Text(title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
        if(subtitle.isNotBlank())Text(subtitle,style=MaterialTheme.typography.bodySmall,color=muted,maxLines=1)
    }
}
@Composable private fun Empty(title:String,subtitle:String) {
    HairlineCard{
        Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Movie,null,Modifier.size(34.dp),tint=muted)
            Spacer(Modifier.height(8.dp));Text(title,style=MaterialTheme.typography.titleMedium)
            Text(subtitle,style=MaterialTheme.typography.bodySmall,color=muted,modifier=Modifier.padding(top=4.dp))
        }
    }
}
@Composable private fun Artwork(url:String,modifier:Modifier,folder:Boolean=false,provider:String=""){
    val bitmap by produceState<android.graphics.Bitmap?>(null,url) {
        value=if(url.startsWith("http://")||url.startsWith("https://")) withContext(Dispatchers.IO) { runCatching {
            val conn=URL(url).openConnection().apply { connectTimeout=3500;readTimeout=3500 }
            conn.getInputStream().use { BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply { inSampleSize=2 }) }
        }.getOrNull() } else null
    }
    val logo=driveLogo(provider)
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center){
        when{
            logo!=null->Image(painterResource(logo),null,Modifier.padding(9.dp).fillMaxSize(),contentScale=ContentScale.Fit)
            bitmap!=null->Image(bitmap!!.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            else->Icon(if(folder)Icons.Outlined.Folder else Icons.Outlined.Movie,null,tint=muted,modifier=Modifier.size(24.dp))
        }
    }
}
@Composable private fun MediaRow(item:JSONObject,subtitle:String,onClick:()->Unit,more:(()->Unit)?=null,folder:Boolean=false) {
    val poster=item.optString("posterUrl").ifBlank { item.optJSONObject("media")?.optString("posterUrl").orEmpty() }
    val provider=driveKind(item)
    HairlineCard(onClick=onClick){
        Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
            Artwork(poster,Modifier.size(if(provider.isNotBlank()||folder)44.dp else 46.dp,if(provider.isNotBlank()||folder)44.dp else 62.dp),folder,provider)
            Column(Modifier.weight(1f).padding(horizontal=11.dp)){
                Text(item.name().ifBlank{"未命名"},style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(subtitle.isNotBlank())Text(subtitle,color=muted,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                val current=item.optDouble("positionSec",item.optDouble("position",0.0))
                val duration=item.optDouble("durationSec",0.0)
                if(duration>0&&current>0){Spacer(Modifier.height(6.dp));LinearProgressIndicator(progress={(current/duration).coerceIn(0.0,1.0).toFloat()},modifier=Modifier.fillMaxWidth().height(3.dp).clip(CircleShape))}
            }
            IconButton(onClick=more?:onClick,modifier=Modifier.size(40.dp)){Icon(if(more==null)Icons.Outlined.ChevronRight else Icons.Outlined.MoreHoriz,if(more==null)"打开" else "更多",tint=muted)}
        }
    }
}
@Composable private fun PosterTile(item:JSONObject,modifier:Modifier,onDetail:()->Unit,onPlay:()->Unit){
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick=onDetail)){
        Box {
            Artwork(item.optString("posterUrl"),Modifier.fillMaxWidth().aspectRatio(2f/3))
            FilledIconButton(onClick=onPlay,modifier=Modifier.align(Alignment.BottomEnd).padding(7.dp).size(38.dp),
                colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0xCC151719),contentColor=Color.White)){
                Icon(Icons.Default.PlayArrow,"播放",Modifier.size(21.dp))
            }
        }
        Text(item.name(),style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=6.dp))
        val meta=listOf(item.optString("year"),item.optString("kind")).filter{it.isNotBlank()&&it!="0"}.joinToString("  ")
        if(meta.isNotBlank())Text(meta,style=MaterialTheme.typography.bodySmall,color=muted,maxLines=1)
    }
}
@Composable private fun FormDialog(title:String,fields:List<Pair<String,String>>,close:()->Unit,confirm:(List<String>)->Unit) {
    val values=remember { mutableStateListOf(*fields.map { it.second }.toTypedArray()) }
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){fields.forEachIndexed { i,p->
        OutlinedTextField(values[i],{values[i]=it},label={Text(p.first)},singleLine=true,visualTransformation=if(p.first.contains("密码")||p.first.contains("Key")) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,modifier=Modifier.fillMaxWidth())
    }}},confirmButton={Button(onClick={confirm(values.toList())}){Text("确认")}},dismissButton={TextButton(onClick=close){Text("取消")}})
}
@Composable private fun ServerDialog(m:PlayerModel,close:()->Unit) {
    var protocol by remember { mutableStateOf("WebDAV") };var name by remember{mutableStateOf("")};var host by remember{mutableStateOf("")};var port by remember{mutableStateOf("")};var path by remember{mutableStateOf("/")};var user by remember{mutableStateOf("")};var pass by remember{mutableStateOf("")};var tls by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=close,title={Text("添加媒体源")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){items(listOf("WebDAV","SMB","NFS","SFTP","FTP","Jellyfin","Emby","Plex","飞牛影视")){p->FilterChip(selected=p==protocol,onClick={protocol=p},label={Text(p.uppercase())})}}
        OutlinedTextField(name,{name=it},label={Text("显示名称")},singleLine=true)
        OutlinedTextField(host,{host=it},label={Text("主机/IP")},singleLine=true)
        OutlinedTextField(port,{port=it},label={Text("端口（可选）")},singleLine=true)
        OutlinedTextField(path,{path=it},label={Text("根目录")},singleLine=true)
        OutlinedTextField(user,{user=it},label={Text("用户名")},singleLine=true)
        OutlinedTextField(pass,{pass=it},label={Text("密码")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
        Row(verticalAlignment=Alignment.CenterVertically){Text("HTTPS",Modifier.weight(1f));Switch(tls,{tls=it})}
    }},confirmButton={Button(enabled=host.isNotBlank(),onClick={m.saveServer(m.newServer(protocol,name,host,port,path,user,pass,if(tls)"https" else "http"));close()}){Text("测试并保存")}},dismissButton={TextButton(onClick=close){Text("取消")}})
}

@Composable private fun PlaybackScreen(m:PlayerModel,pip:Boolean,activity:MainActivity) {
    val p=m.engine.snapshot
    var controls by remember{mutableStateOf(true)}
    var panel by remember{mutableStateOf("")}
    var seeking by remember{mutableStateOf<Float?>(null)}
    var gesture by remember{mutableStateOf("")}
    var drag by remember{mutableFloatStateOf(0f)}
    var dragKind by remember{mutableStateOf("")}
    var start by remember{mutableDoubleStateOf(0.0)}
    val current by rememberUpdatedState(p)
    BackHandler { m.closePlayer() }
    LaunchedEffect(controls,p.paused,p.loading) { if(controls&&!p.paused&&!p.loading){delay(4500);controls=false} }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory={m.engine.surface(it)},modifier=Modifier.fillMaxSize())
        if(!pip) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onTap={controls=!controls},onDoubleTap={pt->
                val pos=current.position
                if(pt.x<size.width*0.35)m.engine.seek(pos-10) else if(pt.x>size.width*0.65)m.engine.seek(pos+10) else m.engine.toggle()
                controls=true
            },onLongPress={m.engine.property("speed",if(current.speed==2.0)"1" else "2");controls=true})
        }.pointerInput(Unit){
            detectDragGestures(onDragStart={pt->drag=0f;dragKind="";start=current.position;gesture=""},onDragEnd={
                if(dragKind=="seek")m.engine.seek(start+drag/size.width*90.0)
                gesture="";dragKind="";controls=true
            },onDragCancel={gesture="";dragKind=""}){change,amount->
                change.consume()
                if(dragKind.isEmpty()) { dragKind=if(abs(amount.x)>=abs(amount.y))"seek" else if(change.position.x<size.width/2)"brightness" else "volume";
                    start=when(dragKind){"brightness"->activity.window.attributes.screenBrightness.takeIf{it>=0}?.toDouble()?:0.5;"volume"->current.volume;else->current.position}
                }
                if(dragKind=="seek"){drag+=amount.x;gesture=formatTime((start+drag/size.width*90).coerceIn(0.0,current.duration.coerceAtLeast(0.0)))}
                else {drag-=amount.y
                    if(dragKind=="brightness"){val b=(start+drag/size.height).coerceIn(0.03,1.0);activity.window.attributes=activity.window.attributes.apply{screenBrightness=b.toFloat()};gesture="亮度 ${(b*100).toInt()}%"}
                    else{val v=(start+drag/size.height*150).coerceIn(0.0,100.0);m.engine.property("volume",v.toInt().toString());gesture="音量 ${v.toInt()}%"}
                }
            }
        })
        if(!pip && m.comments.isNotEmpty() && !p.loading) {
            val active=m.comments.filter { p.position-it.optDouble("t",-100.0) in 0.0..4.0 }.takeLast(5)
            Column(Modifier.align(Alignment.TopEnd).padding(top=80.dp,end=20.dp),horizontalAlignment=Alignment.End) {
                active.forEach { c -> Text(c.optString("s"),color=Color(0xFF000000 or c.optInt("c",0xFFFFFF).toLong()),fontSize=15.sp,modifier=Modifier.background(Color(0x66000000),RoundedCornerShape(4.dp)).padding(4.dp)) }
            }
        }
        if(p.loading) Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){CircularProgressIndicator(color=accent);Text("正在打开媒体",color=Color.White)}
        if(p.error.isNotBlank()||m.error.isNotBlank()) Text(p.error.ifBlank{m.error},color=Color.White,modifier=Modifier.align(Alignment.Center).background(Color(0xCC502530),RoundedCornerShape(12.dp)).padding(20.dp))
        if(gesture.isNotBlank()) Text(gesture,color=Color.White,fontSize=26.sp,modifier=Modifier.align(Alignment.Center).background(Color(0xAA15151E),RoundedCornerShape(14.dp)).padding(24.dp))
        AnimatedVisibility(controls&&!pip,enter=fadeIn(),exit=fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xD9000000),Color.Transparent))).statusBarsPadding().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={m.closePlayer()}){Icon(Icons.Default.ArrowBack,"返回",tint=Color.White)}
                    Column(Modifier.weight(1f)){Text(m.title,color=Color.White,maxLines=1,fontWeight=FontWeight.SemiBold);Text(listOfNotNull(if(p.width>0)"${p.width}×${p.height}" else null,p.decoder.takeIf{it.isNotBlank()},p.gamma.takeIf{it.isNotBlank()}).joinToString(" · "),color=Color.LightGray,fontSize=11.sp)}
                    IconButton(onClick={activity.enterPip()}){Icon(Icons.Default.PictureInPictureAlt,"画中画",tint=Color.White)}
                    IconButton(onClick={activity.requestedOrientation=if(activity.resources.configuration.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE}){Icon(Icons.Default.ScreenRotation,"横竖屏",tint=Color.White)}
                    IconButton(onClick={panel="settings"}){Icon(Icons.Default.Settings,"播放设置",tint=Color.White)}
                }
                if(!p.loading) Row(Modifier.align(Alignment.Center),horizontalArrangement=Arrangement.spacedBy(20.dp),verticalAlignment=Alignment.CenterVertically) {
                    FilledIconButton(onClick={m.engine.seek(p.position-10)},colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0x77303237),contentColor=Color.White)){Icon(Icons.Default.Replay10,"后退 10 秒",Modifier.size(27.dp))}
                    FilledIconButton(onClick={m.engine.toggle()},modifier=Modifier.size(56.dp),colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0xBB303237),contentColor=Color.White)){Icon(if(p.paused)Icons.Default.PlayArrow else Icons.Default.Pause,"播放/暂停",Modifier.size(32.dp))}
                    FilledIconButton(onClick={m.engine.seek(p.position+10)},colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0x77303237),contentColor=Color.White)){Icon(Icons.Default.Forward10,"前进 10 秒",Modifier.size(27.dp))}
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xE6000000)))).navigationBarsPadding().padding(18.dp)) {
                    if(p.duration>0) Slider(value=seeking?:p.position.toFloat().coerceIn(0f,p.duration.toFloat()),onValueChange={seeking=it},valueRange=0f..p.duration.toFloat(),onValueChangeFinished={seeking?.let{m.engine.seek(it.toDouble())};seeking=null})
                    Row(verticalAlignment=Alignment.CenterVertically){Text("${formatTime(seeking?.toDouble()?:p.position)} / ${formatTime(p.duration)}",color=Color.White,fontFamily=FontFamily.Monospace,fontSize=12.sp,modifier=Modifier.weight(1f));if(m.discTitles.isNotEmpty())TextButton(onClick={panel="disc"}){Text("蓝光标题")};TextButton(onClick={panel="tracks"}){Text("音轨 / 字幕")};TextButton(onClick={panel="speed"}){Text("${p.speed}×")}}

                }
            }
        }
    }
    if(panel.isNotBlank()) AlertDialog(onDismissRequest={panel=""},title={Text(when(panel){"tracks"->"音轨与字幕";"speed"->"播放速度";"disc"->"蓝光标题";else->"高级播放设置"})},text={Column(Modifier.verticalScroll(rememberScrollState())) {
        when(panel) {
            "disc"->m.discTitles.forEach { t->TextButton(onClick={m.selectDiscTitle(t.optString("playlist"));panel=""}){Text(t.optString("label",t.optString("playlist"))+" · "+formatTime(t.optDouble("duration",0.0))) } }
            "speed"-> listOf(0.5,0.75,1.0,1.25,1.5,2.0).forEach{v->TextButton(onClick={m.engine.property("speed",v.toString());panel=""}){Text("${v}×")}}
            "tracks"->{if(p.tracks.isEmpty())Text("没有检测到轨道");p.tracks.filter{it.type=="audio"||it.type=="sub"}.forEach{t->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(t.selected,{m.engine.property(if(t.type=="sub")"sid" else "aid",t.id.toString())});Text(t.title)}};TextButton(onClick={m.engine.property("sid","no")}){Text("关闭字幕")}}
            else->{Text("实际解码：${p.decoder.ifBlank{"未报告"}}\n输入曲线：${p.gamma.ifBlank{"未报告"}}");TextButton(onClick={m.engine.property("hwdec","auto-safe")}){Text("自动硬件解码")};TextButton(onClick={m.engine.property("hwdec","no")}){Text("软件解码")};TextButton(onClick={m.engine.property("tone-mapping","bt.2390")}){Text("BT.2390 色调映射")};TextButton(onClick={m.engine.property("tone-mapping","auto")}){Text("恢复自动映射")}}
        }
    }},confirmButton={TextButton(onClick={panel=""}){Text("完成")}})
}
private fun formatTime(s:Double):String {val t=if(s.isFinite())s.toLong().coerceAtLeast(0) else 0;return "%02d:%02d".format(t/60,t%60)}

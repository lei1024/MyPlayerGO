package lei.myplayergo

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import lei.myplayergo.core.*
import org.json.JSONObject

private val providers=linkedMapOf(
    "quark" to "夸克网盘", "115" to "115 网盘", "aliyun" to "阿里云盘",
    "baidu" to "百度网盘", "uc" to "UC 网盘", "tianyi" to "天翼云盘",
    "pan123" to "123 云盘", "webdav" to "WebDAV 网盘"
)
private val providerColors=mapOf(
    "quark" to 0xFF4774F3,"115" to 0xFF27A7DA,"aliyun" to 0xFF6758E8,
    "baidu" to 0xFF3979F6,"uc" to 0xFFF59B29,"tianyi" to 0xFF0EAEBA,"pan123" to 0xFF46AD7D,"webdav" to 0xFF8A75D8
)
fun driveKind(server:JSONObject):String {
    val host=server.optString("host")
    return if(host.endsWith(".drive.invalid"))host.removeSuffix(".drive.invalid").substringBefore('-') else ""
}
fun driveName(kind:String):String=providers[kind] ?: kind
private val qrKinds=setOf("115","aliyun","tianyi")
private val webKinds=setOf("quark","uc")
private fun fieldName(key:String)=when(key) {
    "username"->"账号";"password"->"密码";"cookie"->"Cookie（授权凭据）";"refresh_token"->"Refresh Token";"root_folder_id"->"根目录 ID"
    "root_folder_path","root_path"->"起始目录";"address"->"服务地址（完整 URL）";"phone"->"手机号";"email"->"邮箱"
    "login_type"->"登录方式";"platform"->"平台";"drive_type"->"网盘空间";"qrcode_token"->"扫码授权 Token"
    "use_online_api"->"使用在线授权 API";"api_url_address"->"授权 API 地址";"access_token"->"Access Token";"authorization"->"Authorization"
    else->key.replace('_',' ')
}
private fun secretField(name:String)=Regex("password|passwd|token|secret|cookie|authorization|private|_key$",RegexOption.IGNORE_CASE).containsMatchIn(name)

@Composable
fun CloudDriveDialog(model:PlayerModel,existing:JSONObject?,close:()->Unit) {
    val context=LocalContext.current
    var kind by remember { mutableStateOf(driveKind(existing?:JSONObject())) }
    val serverId=existing?.optString("id").orEmpty()
    var mode by remember { mutableStateOf(if(kind.isEmpty())"picker" else "method") }
    var query by remember { mutableStateOf("") }
    var space by remember { mutableStateOf("resource") }
    var showMore by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf(existing?.name().orEmpty()) }
    val values=remember { mutableStateMapOf<String,String>() }
    val form=model.driveForms.firstOrNull{it.optString("kind")==kind}
    val phase=model.driveSignIn.optString("phase")
    val opening=model.driveBusy && phase=="opening"
    val dismiss={
        if(mode=="qr")model.cancelDriveQr()
        if(!opening){values.clear();close()}
    }
    LaunchedEffect(Unit){model.resetDriveSignIn();model.refreshDriveForms()}
    LaunchedEffect(phase) {
        if(phase=="done") {
            val server=model.driveSignIn.optJSONObject("server")
            if(server!=null) { values.clear();model.resetDriveSignIn();close();model.browse(server) }
        }
    }
    fun choose(k:String) {
        kind=k;values.clear();showMore=false;displayName=driveName(k)
        model.resetDriveSignIn();mode="method"
    }
    fun back(){
        if(opening)return
        if(mode=="qr")model.cancelDriveQr()
        model.clearDriveError();values.clear()
        mode=when(mode){"picker"->{close();"picker"};"method"->if(existing==null)"picker" else {close();"method"};else->"method"}
    }
    Dialog(onDismissRequest=dismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxWidth(.96f).fillMaxHeight(.88f),shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(mode!="picker")IconButton(onClick={back()},enabled=!opening){Icon(Icons.Default.ArrowBack,"返回")}
                    Column(Modifier.weight(1f)){
                        Text(if(mode=="picker")"我的网盘" else driveName(kind),fontSize=25.sp,fontWeight=FontWeight.Bold)
                        Text(if(mode=="picker")"OPENLIST  •  本机网盘插件" else when(mode){"method"->"选择连接方式";"qr"->"官方扫码授权";"web"->"服务商登录页面";else->"手动授权 / 连接设置"},color=MaterialTheme.colorScheme.primary,fontSize=12.sp)
                    }
                    IconButton(onClick=dismiss,enabled=!opening){Icon(Icons.Default.Close,"关闭")}
                }
                if(model.driveError.isNotBlank()) {
                    Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.errorContainer)) {
                        Text(model.driveError.take(500),Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onErrorContainer,fontSize=13.sp)
                    }
                }
                when(mode) {
                    "picker" -> {
                        Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF39305B)),shape=RoundedCornerShape(18.dp)){
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Icon(Icons.Default.Cloud,null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f).padding(start=12.dp)){
                                        Text("网盘扩展 · OpenList 4.2.10",fontWeight=FontWeight.SemiBold)
                                        Text(if(model.driveStatus.optBoolean("installed"))"引擎已安装在此手机" else if(model.driveBusy)"正在初始化插件" else "此构建未包含插件",fontSize=12.sp)
                                    }
                                    Switch(checked=model.driveStatus.optBoolean("enabled"),onCheckedChange={model.setDriveEnabled(it)},enabled=model.driveStatus.optBoolean("installed")&&!model.driveBusy)
                                }
                                Text("无需自建影视站。将授权网盘作为片源，浏览、播放、离线下载；授权凭据保存在本机应用目录。",fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
                            }
                        }
                        if(model.driveBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(model.driveForms.isEmpty()){
                            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
                                Column(horizontalAlignment=Alignment.CenterHorizontally){
                                    Text(if(model.driveBusy)"正在读取实际驱动目录…" else if(!model.driveStatus.optBoolean("enabled"))"打开网盘插件后即可添加" else "暂未读取到驱动")
                                    TextButton(onClick={model.refreshDriveForms()},enabled=!model.driveBusy){Text("重试")}
                                }
                            }
                        }else{
                            OutlinedTextField(query,{query=it},label={Text("搜索网盘 / 驱动")},leadingIcon={Icon(Icons.Default.Search,null)},modifier=Modifier.fillMaxWidth(),singleLine=true)
                            val available=model.driveForms.filter { f->
                                val k=f.optString("kind");val name=providers[k]?:f.optString("driver")
                                name.contains(query,true)||k.contains(query,true)
                            }.sortedWith(compareBy({ providers.keys.indexOf(it.optString("kind")).let { i->if(i<0)999 else i } },{it.optString("driver")}))
                            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                item{Text("${model.driveForms.size} 个真实驱动 · 热门优先",fontSize=12.sp,color=MaterialTheme.colorScheme.primary)}
                                items(available,key={it.optString("kind")}){f->
                                    val k=f.optString("kind");val name=providers[k]?:f.optString("driver")
                                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.45f),RoundedCornerShape(15.dp)).clickable{choose(k);if(k !in providers)displayName=name}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                                        Box(Modifier.size(42.dp).background(Color(providerColors[k]?:0xFF53657A),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) { Text(name.take(1),fontSize=22.sp,color=Color.White,fontWeight=FontWeight.Bold) }
                                        Column(Modifier.weight(1f).padding(horizontal=11.dp)){
                                            Text(name,fontWeight=FontWeight.SemiBold);Text(when(k){in qrKinds->"扫码授权 / 手动配置";in webKinds->"登录网页 / Cookie 配置";"baidu"->"OpenList OAuth 授权";else->"驱动配置"},fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Default.ChevronRight,null)
                                    }
                                }
                            }
                        }
                    }
                    "method" -> {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            if(form==null) {
                                Text("正在载入网盘驱动…")
                                TextButton(onClick={model.refreshDriveForms()},enabled=!model.driveBusy){Text("重新载入")}
                            }else{
                                Text("授权成功后将自动添加到片源。网盘服务的会员、播放速率和授权规则仍由对应服务商决定。",fontSize=13.sp)
                                if(kind in qrKinds) {
                                    if(kind=="aliyun"){
                                        Text("阿里云盘授权经过 OpenList 团队的授权服务 api.oplist.org。",fontSize=12.sp,color=MaterialTheme.colorScheme.tertiary)
                                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(space=="resource",{space="resource"},{Text("资源盘")});FilterChip(space=="backup",{space="backup"},{Text("备份盘")})}
                                    }
                                    Button(onClick={mode="qr";model.startDriveQr(kind,serverId,space)},enabled=!model.driveBusy,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.QrCodeScanner,null);Text(" 使用官方扫码授权")}
                                    Text("扫码通常需要另一台设备。如果只有这台手机，可以使用下面的凭据方式。",fontSize=12.sp)
                                }
                                if(kind in webKinds) {
                                    Button(onClick={mode="web"},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Language,null);Text(" 打开服务商登录网页")}
                                    Text("网页登录后主动确认连接，应用仅读取对应服务商的授权 Cookie。若网页不支持内嵌浏览器，可手动填写 Cookie。",fontSize=12.sp)
                                }
                                if(kind=="baidu"||kind=="aliyun"||form.optString("tokenUrl").isNotBlank()) {
                                    OutlinedButton(onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://api.oplist.org/")))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.OpenInNew,null);Text(" OpenList 授权页获取 Token")}
                                    Text("使用服务商授权流程取得 Refresh Token，返回后手动填入。本应用不收集网页登录密码。",fontSize=12.sp)
                                }
                                OutlinedButton(onClick={mode="form";values.clear();showMore=false},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Settings,null);Text(if(kind=="pan123")"账号登录 / 配置" else "手动填写凭据 / 高级配置")}
                            }
                        }
                    }
                    "qr" -> {
                        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(15.dp)){
                                val payload=model.driveSignIn.optString("qr")
                                val bitmap=remember(payload){runCatching{val bytes=Base64.decode(payload.substringAfter(','),Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)}.getOrNull()}
                                if(bitmap!=null)Image(bitmap.asImageBitmap(),"服务商生成的二维码",Modifier.size(230.dp).background(Color.White,RoundedCornerShape(12.dp)).padding(10.dp))
                                else if(phase!="error")CircularProgressIndicator()
                                Text(when(phase){"qr"->"打开对应网盘 App 扫码";"scanned"->"已扫描，在网盘 App 确认授权";"opening"->"正在打开你的网盘…";"error"->"登录未完成";else->"正在获取服务商二维码…"},fontWeight=FontWeight.SemiBold)
                                if(kind=="aliyun")Text("此授权由 OpenList 团队服务转发。",fontSize=12.sp)
                                if(phase=="error")Button(onClick={model.startDriveQr(kind,serverId,space)},enabled=!model.driveBusy){Text("重试扫码")}
                                OutlinedButton(onClick={model.cancelDriveQr();mode="form"}){Text("改用手动授权")}
                            }
                        }
                    }
                    "form" -> {
                        val fields=form?.optJSONArray("fields").objects()
                        val more=form?.optJSONArray("more").objects()
                        val all=(fields+more).distinctBy{it.optString("name")}
                        // Credential-based alternatives retain the actual driver
                        // fields. Force prominently visible only when present.
                        val prominent=all.filter { f-> f in fields || f.optString("name") in setOf("cookie","refresh_token","username","password","address","qrcode_token") }
                        val visible=if(showMore)all else prominent
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(displayName,{displayName=it},label={Text("显示名称")},modifier=Modifier.fillMaxWidth(),enabled=!opening)
                            visible.forEach{f->
                                val n=f.optString("name");val selected=values[n]?:f.optString("default")
                                when(f.optString("type")){
                                    "bool"->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(fieldName(n),Modifier.weight(1f));Switch(selected=="true",{values[n]=it.toString()},enabled=!opening)}
                                    "select"->{
                                        Text(fieldName(n),fontSize=12.sp);val options=f.optString("options").split(',').filter{it.isNotBlank()};var expanded by remember(n){mutableStateOf(false)}
                                        Box{OutlinedButton(onClick={expanded=true},enabled=!opening){Text(selected.ifBlank { options.firstOrNull().orEmpty() });Icon(Icons.Default.ArrowDropDown,null)}
                                            DropdownMenu(expanded,{expanded=false}){options.forEach{o->DropdownMenuItem(text={Text(o)},onClick={values[n]=o;expanded=false})}}}
                                    }
                                    else->OutlinedTextField(selected,{values[n]=it},enabled=!opening,label={Text(fieldName(n)+(if(f.optBoolean("required"))" *" else ""))},supportingText=if(f.optString("help").isNotBlank() && !secretField(n)){{Text(f.optString("help").take(160),fontSize=10.sp)}}else null,
                                        visualTransformation=if(secretField(n))PasswordVisualTransformation() else VisualTransformation.None,singleLine=f.optString("type")!="text",modifier=Modifier.fillMaxWidth())
                                }
                            }
                            if(more.isNotEmpty())TextButton(onClick={showMore=!showMore},enabled=!opening){Text(if(showMore)"收起高级配置" else "展开高级配置")}
                            Text("凭据仅交给本机 OpenList 实例，不随片库同步；请勿将 Cookie 或 Token 分享给任何人。",fontSize=12.sp)
                        }
                        Button(onClick={
                            val payload=JSONObject()
                            values.forEach{(n,v)->payload.put(n,v)}
                            model.connectDrive(kind,serverId,displayName,payload)
                        },enabled=form!=null&&!model.driveBusy,modifier=Modifier.fillMaxWidth()){if(opening){CircularProgressIndicator(Modifier.size(19.dp),strokeWidth=2.dp);Spacer(Modifier.width(8.dp))};Text(if(opening)"正在验证连接…" else "连接网盘")}
                    }
                    "web" -> {
                        val loginUrl=if(kind=="quark")"https://pan.quark.cn/" else "https://drive.uc.cn/"
                        val cookieURL=if(kind=="quark")"https://drive.quark.cn/" else "https://pc-api.uc.cn/"
                        val cookieManager=remember{CookieManager.getInstance()}
                        var loaded by remember{mutableStateOf(false)}
                        var webError by remember{mutableStateOf("")}
                        var web by remember{mutableStateOf<WebView?>(null)}
                        DisposableEffect(kind){
                            cookieManager.removeAllCookies { loaded=true }
                            onDispose { web?.stopLoading();web?.destroy();cookieManager.removeAllCookies(null) }
                        }
                        if(webError.isNotBlank())Text(webError,fontSize=12.sp,color=MaterialTheme.colorScheme.error)
                        if(loaded) AndroidView(factory={ctx->WebView(ctx).apply{
                            web=this
                            settings.javaScriptEnabled=true;settings.domStorageEnabled=true
                            settings.allowFileAccess=false;settings.allowContentAccess=false
                            settings.mixedContentMode=android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webViewClient=object:WebViewClient(){
                                override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                                    val u=request.url
                                    val host=u.host?.lowercase().orEmpty()
                                    val base=if(kind=="quark")"quark.cn" else "uc.cn"
                                    val serviceHost=host==base||host.endsWith("."+base)
                                    if(u.scheme!="https" || (request.isForMainFrame&&!serviceHost)) {
                                        if(request.isForMainFrame)webError="已阻止离开服务商的网页；如果对应登录流程必须跨站，请改用手动 Cookie。"
                                        return true
                                    }
                                    return false
                                }
                            }
                            cookieManager.setAcceptCookie(true);cookieManager.setAcceptThirdPartyCookies(this,true)
                            loadUrl(loginUrl)
                        }},modifier=Modifier.weight(1f).fillMaxWidth()) else Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                        Text("请在上方官方网站完成登录，再点下方按钮授权连接。当前只读取 $cookieURL 的登录 Cookie。",fontSize=12.sp)
                        Button(onClick={
                            val cookie=cookieManager.getCookie(cookieURL).orEmpty()
                            if(!Regex("(^|;\\s*)__pus=[^;]+").containsMatchIn(cookie))webError="尚未检测到登录授权，请先完成登录；也可以改用手动凭据。"
                            else { mode="form";values["cookie"]=cookie;model.connectDrive(kind,serverId,displayName,json("cookie" to cookie)) }
                        },enabled=!model.driveBusy,modifier=Modifier.fillMaxWidth()){Text("登录完成 · 授权连接")}
                        TextButton(onClick={mode="form"}){Text("改用手动 Cookie")}
                    }
                }
            }
        }
    }
}

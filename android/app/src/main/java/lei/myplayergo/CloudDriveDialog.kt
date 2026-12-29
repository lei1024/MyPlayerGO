package lei.myplayergo

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebChromeClient
import android.webkit.SslErrorHandler
import android.net.http.SslError
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.outlined.*
import lei.myplayergo.design.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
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
fun driveLogo(kind:String):Int?=when(kind){
    "quark"->R.drawable.drive_quark;"115"->R.drawable.drive_115;"aliyun"->R.drawable.drive_aliyun
    "baidu"->R.drawable.drive_baidu;"uc"->R.drawable.drive_uc
    "tianyi"->R.drawable.drive_tianyi;"pan123"->R.drawable.drive_pan123;else->null
}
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
    val auth=DriveAuth.from(form)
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
    Dialog(onDismissRequest=dismiss,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        val dialogWindow=(LocalView.current.parent as? DialogWindowProvider)?.window
        val canvasColor=MaterialTheme.colorScheme.background
        SideEffect {
            dialogWindow?.let { window->
                window.setDimAmount(0f)
                WindowCompat.setDecorFitsSystemWindows(window,false)
                window.statusBarColor=canvasColor.toArgb()
                window.navigationBarColor=canvasColor.toArgb()
                WindowInsetsControllerCompat(window,window.decorView).apply {
                    isAppearanceLightStatusBars=canvasColor.luminance()>.45f
                    isAppearanceLightNavigationBars=canvasColor.luminance()>.45f
                }
            }
        }
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(mode!="picker")IconButton(onClick={back()},enabled=!opening){Icon(Icons.Default.ArrowBack,"返回")}
                    Column(Modifier.weight(1f)){
                        Text(if(mode=="picker")"我的网盘" else driveName(kind),style=MaterialTheme.typography.headlineMedium)
                        Text(if(mode=="picker")"OpenList 网盘插件" else when(mode){"method"->"选择连接方式";"qr"->"官方扫码授权";"web"->"服务商登录页面";else->"手动授权 / 连接设置"},color=MaterialTheme.colorScheme.primary,fontSize=12.sp)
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
                        HairlineCard {
                            Column(Modifier.padding(13.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.CloudQueue,null,Modifier.size(29.dp),tint=MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f).padding(start=12.dp)){
                                        Text("网盘扩展",style=MaterialTheme.typography.titleMedium)
                                        Text(if(model.driveStatus.optBoolean("installed"))"OpenList 4.2.10  本机运行" else if(model.driveBusy)"正在初始化插件" else "此构建未包含插件",fontSize=12.sp)
                                    }
                                    Switch(checked=model.driveStatus.optBoolean("enabled"),onCheckedChange={model.setDriveEnabled(it)},enabled=model.driveStatus.optBoolean("installed")&&!model.driveBusy)
                                }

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
                            OutlinedTextField(query,{query=it},placeholder={Text("搜索网盘")},leadingIcon={Icon(Icons.Outlined.Search,null)},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(15.dp))
                            val available=model.driveForms.filter { f->
                                val k=f.optString("kind");val name=providers[k]?:f.optString("driver")
                                name.contains(query,true)||k.contains(query,true)
                            }.sortedWith(compareBy({ providers.keys.indexOf(it.optString("kind")).let { i->if(i<0)999 else i } },{it.optString("driver")}))
                            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                                item{Text("支持的网盘（${model.driveForms.size}）",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                                items(available,key={it.optString("kind")}){f->
                                    val k=f.optString("kind");val name=providers[k]?:f.optString("driver")
                                    HairlineCard(onClick={choose(k);if(k !in providers)displayName=name}){
                                    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                                        val icon=driveLogo(k)
                                        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center) {
                                            if(icon!=null)Image(painterResource(icon),null,Modifier.fillMaxSize().padding(5.dp),contentScale=ContentScale.Fit)
                                            else Icon(Icons.Outlined.CloudQueue,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(23.dp))
                                        }
                                        Column(Modifier.weight(1f).padding(horizontal=11.dp)){
                                            Text(name,fontWeight=FontWeight.SemiBold);Text(when{DriveAuth.from(f).qr->"扫码授权 / 手动配置";DriveAuth.from(f).web->"登录网页 / Cookie 配置";DriveAuth.from(f).token->"OpenList OAuth 授权";else->"驱动配置"},fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                                    }}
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
                                if(auth.qr) {
                                    if(kind=="aliyun"){
                                        Text("阿里云盘授权经过 OpenList 团队的授权服务 api.oplist.org。",fontSize=12.sp,color=MaterialTheme.colorScheme.tertiary)
                                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(space=="resource",{space="resource"},{Text("资源盘")});FilterChip(space=="backup",{space="backup"},{Text("备份盘")})}
                                    }
                                    Button(onClick={mode="qr";model.startDriveQr(kind,serverId,space)},enabled=!model.driveBusy,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.QrCodeScanner,null);Text(" 使用官方扫码授权")}
                                    Text("扫码通常需要另一台设备。如果只有这台手机，可以使用下面的凭据方式。",fontSize=12.sp)
                                }
                                if(auth.web) {
                                    Button(onClick={mode="web"},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Language,null);Text(" 桌面网页登录")}
                                    Text("手机网页可能跳转下载推广页；使用官方桌面站点登录。也可在外部浏览器打开或手动填写 Cookie。",fontSize=12.sp)
                                }
                                if(auth.web) OutlinedButton(onClick={openOfficialSite(context,auth.loginUrl)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.OpenInNew,null);Text(" 官方浏览器")}
                                if(auth.token) {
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
                    "web" -> OfficialDriveLogin(kind,auth,Modifier.weight(1f).fillMaxWidth(),
                        busy=model.driveBusy,onManual={mode="form"},onCookie={cookie->
                            mode="form"; values["cookie"]=cookie
                            model.connectDrive(kind,serverId,displayName,json("cookie" to cookie))
                        })

                }
            }
        }
    }
}

private fun openOfficialSite(context:android.content.Context,url:String){
    if(!url.startsWith("https://"))return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }
}
@Composable
private fun OfficialDriveLogin(kind:String,auth:DriveAuth,modifier:Modifier,busy:Boolean,onManual:()->Unit,onCookie:(String)->Unit){
    val context=LocalContext.current
    val target=auth.loginUrl
    val cookieTarget=auth.cookieUrl
    val manager=remember{CookieManager.getInstance()}
    var ready by remember(kind){mutableStateOf(false)}
    var browser by remember{mutableStateOf<WebView?>(null)}
    var progress by remember{mutableIntStateOf(0)}
    var error by remember{mutableStateOf("")}
    var desktop by remember{mutableStateOf(true)}
    var originalAgent by remember{mutableStateOf("")}
    DisposableEffect(kind){
        // Only this app's isolated WebView cookie jar. Never reads the user's
        // system Chrome or another app.
        manager.removeAllCookies{ready=true}
        onDispose{browser?.stopLoading();browser?.destroy();manager.removeAllCookies(null)}
    }
    fun reload(useDesktop:Boolean=desktop){
        desktop=useDesktop;error="";progress=0
        browser?.let { view->
            view.settings.userAgentString=if(useDesktop)desktopSiteAgent(originalAgent) else originalAgent
            view.loadUrl(target)
        }
    }
    Column(modifier,verticalArrangement=Arrangement.spacedBy(8.dp)){
        HairlineCard {
            Row(Modifier.padding(horizontal=12.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Outlined.Lock,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(18.dp))
                Column(Modifier.weight(1f).padding(start=8.dp)){
                    Text(if(kind=="quark")"pan.quark.cn" else "drive.uc.cn",style=MaterialTheme.typography.titleMedium)
                    Text(if(desktop)"桌面站点  双指放大" else "手机站点",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                QuietIcon(Icons.Outlined.ZoomIn,"放大网页",{browser?.zoomIn()},enabled=ready)
                Spacer(Modifier.width(5.dp))
                QuietIcon(Icons.Outlined.Refresh,"重新载入",{reload()})
            }
        }
        if(progress in 1..99)LinearProgressIndicator(progress={progress/100f},modifier=Modifier.fillMaxWidth())
        if(error.isNotBlank())Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.errorContainer){
            Column(Modifier.fillMaxWidth().padding(11.dp)){
                Text(error,color=MaterialTheme.colorScheme.onErrorContainer,style=MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    TextButton(onClick={reload(true)}){Text("重试桌面站点")}
                    TextButton(onClick=onManual){Text("手动 Cookie")}
                }
            }
        }
        if(ready)AndroidView(factory={ctx->WebView(ctx).apply{
            browser=this
            originalAgent=settings.userAgentString
            settings.userAgentString=desktopSiteAgent(originalAgent)
            settings.javaScriptEnabled=true
            settings.domStorageEnabled=true
            settings.useWideViewPort=true
            settings.loadWithOverviewMode=true
            settings.setSupportZoom(true)
            settings.builtInZoomControls=true
            settings.displayZoomControls=false
            settings.allowFileAccess=false
            settings.allowContentAccess=false
            settings.mixedContentMode=android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.setSupportMultipleWindows(false)
            manager.setAcceptCookie(true);manager.setAcceptThirdPartyCookies(this,true)
            webChromeClient=object:WebChromeClient(){override fun onProgressChanged(view:WebView?,newProgress:Int){progress=newProgress}}
            webViewClient=object:WebViewClient(){
                override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean{
                    if(request.isForMainFrame&&!allowedDrivePage(kind,request.url.toString())){
                        error=if(request.url.host=="h5.sm.cn")"手机版被引导至推广页，请重试桌面站点。" else "已阻止离开服务商官网的跳转。可改用官方浏览器或手动授权。"
                        return true
                    }
                    return request.url.scheme!="https"
                }
                override fun onReceivedError(view:WebView,request:WebResourceRequest,errorInfo:WebResourceError){
                    if(request.isForMainFrame)error="网页登录加载失败（${errorInfo.errorCode}）。请检查网络后重试桌面站点。"
                }
                override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,errorResponse:WebResourceResponse){
                    if(request.isForMainFrame) error="服务商暂时无法加载（HTTP ${errorResponse.statusCode}），请稍后重试。"
                }
                override fun onReceivedSslError(view:WebView?,handler:SslErrorHandler?,sslError:SslError?){
                    handler?.cancel();error="证书验证失败，已停止连接。请检查系统时间和网络。"
                }
            }
            setDownloadListener{_,_,_,_,_->error="官方网页请求下载客户端；本应用不自动下载。请使用桌面站点或手动凭据。"}
            loadUrl(target)
        }},modifier=Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp,MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(12.dp)))
        else Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
        Text(if(kind=="quark")"在官网点「手机登录」，也可扫码。登录后确认连接；外部浏览器不自动回传 Cookie。" else "在官网完成登录后确认连接；外部浏览器不自动回传 Cookie。",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick={
            val cookie=manager.getCookie(cookieTarget).orEmpty()
            if(!auth.cookiePresent(cookie))error="尚未检测到官方登录授权，请先完成登录，或改用 Cookie。"
            else onCookie(cookie)
        },enabled=ready&&!busy,modifier=Modifier.fillMaxWidth()){Text("登录完成，连接网盘")}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={openOfficialSite(context,auth.loginUrl)}){Text("官方浏览器")}
            TextButton(onClick={reload(!desktop)}){Text(if(desktop)"手机站点" else "桌面站点")}
            TextButton(onClick=onManual){Text("手动 Cookie")}
        }
    }
}

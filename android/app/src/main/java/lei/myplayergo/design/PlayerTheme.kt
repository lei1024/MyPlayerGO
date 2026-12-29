package lei.myplayergo.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Original MyPlayerGO iOS DESIGN.md: graphite controls, a restrained poster
// canvas, measured motion. Alma's native design tokens inspire the neutral
// canvas/card contrast, without embedding its app or copying UI code.
private val Light=lightColorScheme(
    primary=Color(0xFF41464B),onPrimary=Color.White,primaryContainer=Color(0xFFE3E7E8),onPrimaryContainer=Color(0xFF22292E),
    background=Color(0xFFF5F5F6),onBackground=Color(0xFF191C20),surface=Color(0xFFFFFFFF),onSurface=Color(0xFF191C20),
    surfaceVariant=Color(0xFFEFEFF1),onSurfaceVariant=Color(0xFF62676F),outline=Color(0xFFCECFD3),outlineVariant=Color(0xFFE4E5E8),
    secondary=Color(0xFF526A65),secondaryContainer=Color(0xFFE4F0EC),onSecondaryContainer=Color(0xFF25483E),
    tertiary=Color(0xFF746653),error=Color(0xFFB93B43)
)
private val Dark=darkColorScheme(
    primary=Color(0xFFD8DBDF),onPrimary=Color(0xFF212529),primaryContainer=Color(0xFF3C4248),onPrimaryContainer=Color(0xFFF4F5F6),
    background=Color(0xFF141618),onBackground=Color(0xFFE9EBEF),surface=Color(0xFF1E2023),onSurface=Color(0xFFE9EBEF),
    surfaceVariant=Color(0xFF292C30),onSurfaceVariant=Color(0xFFA0A5AD),outline=Color(0xFF505359),outlineVariant=Color(0xFF33373B),
    secondary=Color(0xFFA5D7C9),secondaryContainer=Color(0xFF263F39),onSecondaryContainer=Color(0xFFB4DED1),
    tertiary=Color(0xFFE0C49C),error=Color(0xFFF18B8C)
)
private val Type=Typography(
    headlineLarge=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=29.sp,lineHeight=36.sp,letterSpacing=(-0.6).sp),
    headlineMedium=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=24.sp,lineHeight=30.sp),
    titleLarge=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=19.sp,lineHeight=25.sp),
    titleMedium=TextStyle(fontWeight=FontWeight.Medium,fontSize=16.sp,lineHeight=22.sp),
    bodyLarge=TextStyle(fontSize=15.sp,lineHeight=22.sp),
    bodyMedium=TextStyle(fontSize=13.sp,lineHeight=19.sp),
    bodySmall=TextStyle(fontSize=12.sp,lineHeight=17.sp),
    labelLarge=TextStyle(fontWeight=FontWeight.Medium,fontSize=14.sp,lineHeight=20.sp),
    labelMedium=TextStyle(fontWeight=FontWeight.Medium,fontSize=12.sp,lineHeight=17.sp)
)
@Composable fun PlayerTheme(dark:Boolean,content:@Composable ()->Unit) {
    MaterialTheme(colorScheme=if(dark)Dark else Light,typography=Type,shapes=Shapes(
        extraSmall=RoundedCornerShape(8.dp),small=RoundedCornerShape(11.dp),medium=RoundedCornerShape(15.dp),
        large=RoundedCornerShape(20.dp),extraLarge=RoundedCornerShape(26.dp)),content=content)
}
@Composable fun HairlineCard(modifier:Modifier=Modifier,onClick:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit) {
    val shape=RoundedCornerShape(18.dp)
    Surface(modifier=modifier.fillMaxWidth().then(if(onClick!=null)Modifier.clip(shape).clickable(onClick=onClick) else Modifier),shape=shape,
        color=MaterialTheme.colorScheme.surface,border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
        Column(content=content)
    }
}
@Composable fun QuietIcon(icon:ImageVector,description:String,onClick:()->Unit,enabled:Boolean=true) {
    val scheme=MaterialTheme.colorScheme
    val shape=CircleShape
    Surface(modifier=Modifier.size(44.dp).clip(shape).clickable(enabled=enabled,onClick=onClick),shape=shape,
        color=scheme.surface,border=BorderStroke(1.dp,scheme.outlineVariant)) {
        Box(contentAlignment=Alignment.Center){Icon(icon,description,Modifier.size(21.dp),tint=scheme.onSurface.copy(alpha=if(enabled)1f else .4f))}
    }
}
@Composable fun NavigationCapsule(selected:Int,onSelect:(Int)->Unit) {
    val labels=listOf("首页","片库","片源","直播","我的")
    val icons=listOf(Icons.Outlined.Home,Icons.Outlined.Movie,Icons.Outlined.Storage,Icons.Outlined.LiveTv,Icons.Outlined.Person)
    val haptic=LocalHapticFeedback.current
    Surface(color=MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp,vertical=8.dp)
            .border(1.dp,MaterialTheme.colorScheme.outlineVariant,RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surface).padding(4.dp)) {
            labels.forEachIndexed { i,label->
                val picked=selected==i
                val shade by animateColorAsState(if(picked)MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,tween(170),label="nav-bg")
                val ink by animateColorAsState(if(picked)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,tween(170),label="nav-fg")
                Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(shade)
                    .clickable { if(!picked)haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);onSelect(i) }.padding(vertical=7.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(icons[i],label,Modifier.size(23.dp),tint=ink)
                    Spacer(Modifier.height(2.dp));Text(label,color=ink,fontSize=10.sp,fontWeight=if(picked)FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}
@Composable fun FlatAction(label:String,icon:ImageVector,subtitle:String?=null,enabled:Boolean=true,onClick:()->Unit) {
    HairlineCard(onClick=if(enabled)onClick else null){
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
                Icon(icon,null,tint=MaterialTheme.colorScheme.onSurface,modifier=Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(start=12.dp)) {
                Text(label,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurface.copy(alpha=if(enabled)1f else .4f))
                if(subtitle!=null)Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

package ru.epbloger.zaranee.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.SharedPreferences

private fun c(value:Long)=Color(value)
private val Light=lightColorScheme(
    primary=c(0xFF315B91),onPrimary=Color.White,primaryContainer=c(0xFFDCE8F8),onPrimaryContainer=c(0xFF1E416D),
    secondary=c(0xFF596779),onSecondary=Color.White,secondaryContainer=c(0xFFE7ECF3),onSecondaryContainer=c(0xFF34465A),
    tertiary=c(0xFF875713),onTertiary=Color.White,tertiaryContainer=c(0xFFF9E5BF),onTertiaryContainer=c(0xFF69420A),
    background=c(0xFFF6F5F2),onBackground=c(0xFF202B38),surface=Color.White,onSurface=c(0xFF202B38),
    surfaceVariant=c(0xFFE8EBEF),onSurfaceVariant=c(0xFF4C5868),outline=c(0xFF727F8D),outlineVariant=c(0xFFD3D9E1),
    error=c(0xFFAA303B),onError=Color.White,errorContainer=c(0xFFFFE0E2),onErrorContainer=c(0xFF831E29),
    inverseSurface=c(0xFF202B38),inverseOnSurface=c(0xFFF6F5F2),inversePrimary=c(0xFFA9C9F5),
    surfaceContainerLowest=Color.White,surfaceContainerLow=c(0xFFF9F8F6),surfaceContainer=c(0xFFF0F0EF),surfaceContainerHigh=c(0xFFE9ECF0),surfaceContainerHighest=c(0xFFDFE4EA),surfaceTint=c(0xFF315B91)
)
private val Dark=darkColorScheme(
    primary=c(0xFFA9C9F5),onPrimary=c(0xFF17365C),primaryContainer=c(0xFF294D78),onPrimaryContainer=c(0xFFE3EEFC),
    secondary=c(0xFFB8C6D9),onSecondary=c(0xFF283A50),secondaryContainer=c(0xFF344357),onSecondaryContainer=c(0xFFE0E8F4),
    tertiary=c(0xFFF2CC89),onTertiary=c(0xFF513304),tertiaryContainer=c(0xFF5C411C),onTertiaryContainer=c(0xFFFFE8BD),
    background=c(0xFF161E28),onBackground=c(0xFFE8EDF5),surface=c(0xFF222D3A),onSurface=c(0xFFE8EDF5),
    surfaceVariant=c(0xFF344151),onSurfaceVariant=c(0xFFC9D3E2),outline=c(0xFF9DAABB),outlineVariant=c(0xFF4A5768),
    error=c(0xFFFFB3BC),onError=c(0xFF641722),errorContainer=c(0xFF662B35),onErrorContainer=c(0xFFFFDCE1),
    inverseSurface=c(0xFFE8EDF5),inverseOnSurface=c(0xFF222D3A),inversePrimary=c(0xFF315B91),
    surfaceContainerLowest=c(0xFF101720),surfaceContainerLow=c(0xFF1B2530),surfaceContainer=c(0xFF222D3A),surfaceContainerHigh=c(0xFF2C3846),surfaceContainerHighest=c(0xFF374454),surfaceTint=c(0xFFA9C9F5)
)
internal object UiSpacing {
    val tiny=4.dp
    val small=8.dp
    val normal=12.dp
    val hairline=2.dp
    val card=16.dp
    val screen=16.dp
    val touch=48.dp
    val brand=48.dp
    val marker=5.dp
    val graph=8.dp
    val buttonShape=RoundedCornerShape(12.dp)
}
private val Type=Typography(
    headlineLarge=TextStyle(fontWeight=FontWeight.Bold,fontSize=30.sp,lineHeight=37.sp),
    headlineMedium=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=26.sp,lineHeight=33.sp),
    titleLarge=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=20.sp,lineHeight=26.sp),
    titleMedium=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=16.sp,lineHeight=22.sp),
    bodyLarge=TextStyle(fontSize=16.sp,lineHeight=23.sp),
    bodyMedium=TextStyle(fontSize=15.sp,lineHeight=21.sp),
    bodySmall=TextStyle(fontSize=14.sp,lineHeight=20.sp),
    labelLarge=TextStyle(fontWeight=FontWeight.Medium,fontSize=14.sp,lineHeight=20.sp),
    labelMedium=TextStyle(fontSize=13.sp,lineHeight=18.sp),labelSmall=TextStyle(fontSize=12.sp,lineHeight=17.sp)
)
@Composable fun ZaraneeTheme(content:@Composable ()->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("appearance",0)}
    var mode by remember{mutableStateOf(prefs.getString("theme","system"))}
    DisposableEffect(prefs){
        val listener=SharedPreferences.OnSharedPreferenceChangeListener{p,key->if(key=="theme")mode=p.getString("theme","system")}
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    val dark=when(mode){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
    MaterialTheme(colorScheme=if(dark)Dark else Light,typography=Type,shapes=Shapes(extraSmall=RoundedCornerShape(8.dp),small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(16.dp),large=RoundedCornerShape(20.dp),extraLarge=RoundedCornerShape(24.dp)),content=content)
}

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
    primary=c(0xFF506F97),onPrimary=Color.White,primaryContainer=c(0xFFD8E4F3),onPrimaryContainer=c(0xFF304F78),
    secondary=c(0xFF536579),onSecondary=Color.White,secondaryContainer=c(0xFFDCE5EF),onSecondaryContainer=c(0xFF304B66),
    tertiary=c(0xFF795A2A),onTertiary=Color.White,tertiaryContainer=c(0xFFF5E2BF),onTertiaryContainer=c(0xFF785014),
    background=c(0xFFF5F4F0),onBackground=c(0xFF303842),surface=Color.White,onSurface=c(0xFF303842),
    surfaceVariant=c(0xFFE8E8E5),onSurfaceVariant=c(0xFF485360),outline=c(0xFF6D7987),outlineVariant=c(0xFFC3CBD5),
    error=c(0xFF962E2E),onError=Color.White,errorContainer=c(0xFFF3D6D6),onErrorContainer=c(0xFF962E2E),
    inverseSurface=c(0xFF303842),inverseOnSurface=c(0xFFF5F4F0),inversePrimary=c(0xFFA9C4E6),
    surfaceContainerLowest=Color.White,surfaceContainerLow=c(0xFFF9F8F5),surfaceContainer=c(0xFFF0F1F0),surfaceContainerHigh=c(0xFFE7E9EA),surfaceContainerHighest=c(0xFFDDE1E5),surfaceTint=c(0xFF506F97)
)
private val Dark=darkColorScheme(
    primary=c(0xFFA9C4E6),onPrimary=c(0xFF20334D),primaryContainer=c(0xFF354B68),onPrimaryContainer=c(0xFFE0EBFA),
    secondary=c(0xFFBDCDE0),onSecondary=c(0xFF263A51),secondaryContainer=c(0xFF354B68),onSecondaryContainer=c(0xFFE0EBFA),
    tertiary=c(0xFFEBCB92),onTertiary=c(0xFF4E370F),tertiaryContainer=c(0xFF584321),onTertiaryContainer=c(0xFFFFE7B7),
    background=c(0xFF1B2027),onBackground=c(0xFFE7EDF5),surface=c(0xFF282F38),onSurface=c(0xFFE7EDF5),
    surfaceVariant=c(0xFF36414E),onSurfaceVariant=c(0xFFCED9E6),outline=c(0xFFA3B2C4),outlineVariant=c(0xFF495767),
    error=c(0xFFFFB3B3),onError=c(0xFF641919),errorContainer=c(0xFF632B2B),onErrorContainer=c(0xFFFFDADA),
    inverseSurface=c(0xFFE7EDF5),inverseOnSurface=c(0xFF282F38),inversePrimary=c(0xFF506F97),
    surfaceContainerLowest=c(0xFF151A20),surfaceContainerLow=c(0xFF20262D),surfaceContainer=c(0xFF282F38),surfaceContainerHigh=c(0xFF303944),surfaceContainerHighest=c(0xFF3A4552),surfaceTint=c(0xFFA9C4E6)
)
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

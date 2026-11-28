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
    primary=c(0xFF126D69),onPrimary=Color.White,primaryContainer=c(0xFFC9EEE6),onPrimaryContainer=c(0xFF064D49),
    secondary=c(0xFF526862),onSecondary=Color.White,secondaryContainer=c(0xFFDCEBE6),onSecondaryContainer=c(0xFF294B43),
    tertiary=c(0xFF795A2A),onTertiary=Color.White,tertiaryContainer=c(0xFFF5E2BF),onTertiaryContainer=c(0xFF785014),
    background=c(0xFFF4F7F5),onBackground=c(0xFF233832),surface=Color.White,onSurface=c(0xFF233832),
    surfaceVariant=c(0xFFE2EAE6),onSurfaceVariant=c(0xFF41564E),outline=c(0xFF697E75),outlineVariant=c(0xFFBDCDC5),
    error=c(0xFF962E2E),onError=Color.White,errorContainer=c(0xFFF3D6D6),onErrorContainer=c(0xFF962E2E),
    inverseSurface=c(0xFF233832),inverseOnSurface=c(0xFFF4F7F5),inversePrimary=c(0xFF8CDDD0),
    surfaceContainerLowest=Color.White,surfaceContainerLow=c(0xFFF8FBF9),surfaceContainer=c(0xFFEDF3EF),surfaceContainerHigh=c(0xFFE3ECE6),surfaceContainerHighest=c(0xFFD7E4DC),surfaceTint=c(0xFF126D69)
)
private val Dark=darkColorScheme(
    primary=c(0xFF8CDDD0),onPrimary=c(0xFF043B36),primaryContainer=c(0xFF164E47),onPrimaryContainer=c(0xFFD4FFF3),
    secondary=c(0xFFB7D3C8),onSecondary=c(0xFF25473C),secondaryContainer=c(0xFF164E47),onSecondaryContainer=c(0xFFD4FFF3),
    tertiary=c(0xFFEBCB92),onTertiary=c(0xFF4E370F),tertiaryContainer=c(0xFF584321),onTertiaryContainer=c(0xFFFFE7B7),
    background=c(0xFF14231F),onBackground=c(0xFFE2F1E9),surface=c(0xFF20322C),onSurface=c(0xFFE2F1E9),
    surfaceVariant=c(0xFF30463D),onSurfaceVariant=c(0xFFC4D8CC),outline=c(0xFF9FB6A9),outlineVariant=c(0xFF435D50),
    error=c(0xFFFFB3B3),onError=c(0xFF641919),errorContainer=c(0xFF632B2B),onErrorContainer=c(0xFFFFDADA),
    inverseSurface=c(0xFFE2F1E9),inverseOnSurface=c(0xFF20322C),inversePrimary=c(0xFF126D69),
    surfaceContainerLowest=c(0xFF0E1C17),surfaceContainerLow=c(0xFF1A2B24),surfaceContainer=c(0xFF20322C),surfaceContainerHigh=c(0xFF293D33),surfaceContainerHighest=c(0xFF354A3E),surfaceTint=c(0xFF8CDDD0)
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

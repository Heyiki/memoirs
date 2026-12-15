package com.heyiki.memoirs.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF493629)
val Teal = Color(0xFFA76938)
val Coral = Color(0xFFD89175)
val Surface = Color(0xFFFCF6EE)
val PaperWhite = Color(0xFFFFFBF5)
val PaperEdge = Color(0xFFEEDCCC)
val Desk = Color(0xFFF5EBDD)

@Composable
fun JournalTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val hand = remember(context) { FontFamily(Typeface.createFromAsset(context.assets, "fonts/zcool_kuaile.ttf")) }
    val soft = remember(context) { FontFamily(Typeface.createFromAsset(context.assets, "fonts/ZCOOLXiaoWei-Regular.ttf")) }
    val defaults = Typography()
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Teal,
            onPrimary = Color.White,
            secondary = Coral,
            secondaryContainer = Color(0xFFF8E7D7),
            onSecondaryContainer = Ink,
            background = Surface,
            onBackground = Ink,
            surface = PaperWhite,
            onSurface = Ink,
            surfaceVariant = Color(0xFFF4E9DE),
            onSurfaceVariant = Color(0xFF8C7564),
            outline = Color(0xFFD2B79F),
        ),
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
        ),
        typography = Typography(
            displayLarge = defaults.displayLarge.copy(fontFamily = hand),
            displayMedium = defaults.displayMedium.copy(fontFamily = hand),
            displaySmall = defaults.displaySmall.copy(fontFamily = hand),
            headlineLarge = defaults.headlineLarge.copy(fontFamily = hand),
            headlineMedium = defaults.headlineMedium.copy(fontFamily = hand),
            headlineSmall = defaults.headlineSmall.copy(fontFamily = hand),
            titleLarge = TextStyle(fontFamily = hand, fontSize = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 1.sp),
            titleMedium = defaults.titleMedium.copy(fontFamily = hand),
            titleSmall = defaults.titleSmall.copy(fontFamily = hand),
            bodyLarge = TextStyle(fontFamily = soft, fontSize = 15.sp, lineHeight = 23.sp),
            bodyMedium = TextStyle(fontFamily = soft, fontSize = 13.sp, lineHeight = 20.sp),
            bodySmall = defaults.bodySmall.copy(fontFamily = soft),
            labelLarge = TextStyle(fontFamily = soft, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            labelMedium = defaults.labelMedium.copy(fontFamily = soft),
            labelSmall = defaults.labelSmall.copy(fontFamily = soft),
        ),
        content = content,
    )
}

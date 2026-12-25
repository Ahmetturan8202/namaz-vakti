package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AppDimens

/**
 * Ortak uygulama logosu (vektör tabanlı hilal + kubbe/minare + yıldız).
 * Splash, İlk Kullanım Tanıtımı ve Hakkında bölümleri bu bileşeni kullanır.
 */
@Composable
fun AppLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    shape: Shape = RoundedCornerShape(AppDimens.ChipRadius),
    showBackground: Boolean = true,
    contentDescription: String? = "Namaz Vakti logosu"
) {
    Box(
        modifier = modifier
            .size(size)
            .then(if (showBackground) Modifier.clip(shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (showBackground) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_background),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(if (showBackground) 1.15f else 1f)
        )
    }
}

package com.homecore.taskcart.media.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.homecore.taskcart.media.MediaActivity
import com.homecore.taskcart.media.R

class MediaContinueWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(56.dp, 56.dp),
            DpSize(150.dp, 72.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            MediaContinueWidgetContent()
        }
    }
}

@Composable
private fun MediaContinueWidgetContent() {
    val size = LocalSize.current
    val isCompact = size.width < 110.dp || size.height < 72.dp

    if (isCompact) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.bg_media_widget_1x1))
                .padding(6.dp)
                .clickable(actionStartActivity<MediaActivity>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_media_widget_play),
                contentDescription = "HomeCore Media",
                modifier = GlanceModifier.size(32.dp)
            )
            Spacer(GlanceModifier.height(3.dp))
            Text(
                text = "Media",
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color(0xFFEAECEF)),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    } else {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.bg_media_widget_1x1))
                .padding(12.dp)
                .clickable(actionStartActivity<MediaActivity>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.Start
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_media_widget_play),
                contentDescription = "HomeCore Media",
                modifier = GlanceModifier.size(36.dp)
            )
            Spacer(GlanceModifier.width(10.dp))
            Column(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "HomeCore Media",
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFEAECEF)),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Continuar assistindo",
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF9AA4B2)),
                        fontSize = 11.sp
                    )
                )
            }
        }
    }
}

class MediaContinueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MediaContinueWidget()
}

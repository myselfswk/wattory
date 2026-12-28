package app.wattory.mobile.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.wattory.mobile.MainActivity
import app.wattory.mobile.data.WattoryDatabase
import kotlinx.coroutines.flow.first

internal enum class WidgetSize { Small, Medium, Large }

abstract class BaseWattoryGlanceWidget internal constructor(
    private val size: WidgetSize,
) : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val dao = WattoryDatabase.getInstance(context).batteryDao()
        val sample = dao.observeLatestSample().first()
        val session = dao.observeSessions(1).first().firstOrNull()
        val config = WidgetPreferences(context).config.first()
        val model = WidgetSummaryFormatter.format(sample, session, config)

        val tapIntent =
            Intent(context, MainActivity::class.java).apply {
                putExtra("wattory_route", config.tapDestination.route)
            }

        provideContent {
            GlanceTheme {
                WidgetCardContent(
                    size = size,
                    model = model,
                    tapIntent = tapIntent,
                )
            }
        }
    }
}

@Composable
private fun WidgetCardContent(
    size: WidgetSize,
    model: WidgetRenderModel,
    tapIntent: Intent,
) {
    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .padding(12.dp)
                .clickable(actionStartActivity(tapIntent)),
    ) {
        Text(
            text = model.percentText,
            style = TextStyle(fontWeight = FontWeight.Bold),
        )
        Text(text = model.stateText)
        if (size != WidgetSize.Small) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(text = "${model.powerText} • ${model.temperatureText}")
        }
        if (size == WidgetSize.Large) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(text = model.healthOrSessionText)
        }
        model.staleNotice?.let { notice ->
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(text = notice)
        }
    }
}

class WattorySmallWidget : BaseWattoryGlanceWidget(WidgetSize.Small)

class WattoryMediumWidget : BaseWattoryGlanceWidget(WidgetSize.Medium)

class WattoryLargeWidget : BaseWattoryGlanceWidget(WidgetSize.Large)

class WattorySmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WattorySmallWidget()
}

class WattoryMediumWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WattoryMediumWidget()
}

class WattoryLargeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WattoryLargeWidget()
}

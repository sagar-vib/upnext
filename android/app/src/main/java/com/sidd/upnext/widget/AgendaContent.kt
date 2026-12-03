package com.sidd.upnext.widget

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sidd.upnext.R
import com.sidd.upnext.SettingsActivity
import com.sidd.upnext.agenda.Event
import com.sidd.upnext.agenda.Featured
import com.sidd.upnext.agenda.Item
import com.sidd.upnext.agenda.Line
import com.sidd.upnext.agenda.Part
import com.sidd.upnext.agenda.Screen
import com.sidd.upnext.agenda.Urgency

/** The sizes the widget is drawn at. Android shows whichever is closest to the widget's real size. */
internal object Sizes {
    private val small = DpSize(100.dp, 80.dp)
    private val wide = DpSize(250.dp, 80.dp)
    private val tall = DpSize(150.dp, 230.dp)

    /** Two tall sizes, so a wide widget picks the list once it's tall enough, and a narrow one does too. */
    val all = setOf(small, wide, tall, DpSize(wide.width, tall.height))

    fun isTall(size: DpSize) = size.height >= tall.height

    fun isWide(size: DpSize) = size.width >= wide.width
}

/**
 * Small: the top meeting. Wide: the top meeting and the next few. Tall: the top meeting with the
 * rest of the day scrolling under it, drawn like the Mac dropdown.
 */
@Composable
internal fun AgendaContent(model: WidgetModel) {
    val palette = Palette(model.appearance)
    val size = LocalSize.current
    val screen = model.screen
    val featured = screen?.featured
    // A small widget is one big button: Join, or the meeting itself. Larger ones open the calendar.
    val tap = when {
        screen == null -> actionStartActivity<SettingsActivity>()
        featured == null || Sizes.isTall(size) || Sizes.isWide(size) -> openCalendar(model.loadedAt)
        else -> featured.line.event.meeting?.let(::join) ?: openEvent(featured.line.event)
    }
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(palette.background).widgetCorners()
            .padding(12.dp).clickable(tap)
    ) {
        when {
            screen == null -> Message(palette)
            Sizes.isTall(size) -> TallAgenda(screen, palette)
            Sizes.isWide(size) -> WideAgenda(screen, palette)
            featured != null -> FeaturedBlock(featured, compact = true, palette, palette.background, GlanceModifier.fillMaxSize())
            else -> NothingLeft(palette)
        }
    }
}

@Composable
private fun WideAgenda(screen: Screen, palette: Palette) {
    Row(GlanceModifier.fillMaxSize()) {
        val featured = screen.featured
        if(featured != null) {
            FeaturedBlock(featured, compact = true, palette, palette.background, GlanceModifier.defaultWeight().fillMaxHeight())
        } else {
            Box(GlanceModifier.defaultWeight()) { NothingLeft(palette) }
        }
        Spacer(GlanceModifier.width(14.dp))
        Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
            screen.laterLines.take(3).forEach { line ->
                Timeline(palette.event(line.event.color), palette) { EventLine(line, palette) }
                Spacer(GlanceModifier.height(1.dp))
            }
        }
    }
}

@Composable
private fun TallAgenda(screen: Screen, palette: Palette) {
    Column(GlanceModifier.fillMaxSize()) {
        val featured = screen.featured
        if(featured != null) {
            val surface = palette.tinted(featured.line.event.color, 0.10f)
            val card = GlanceModifier.fillMaxWidth().background(surface).cornerRadius(10.dp).padding(10.dp)
            FeaturedBlock(featured, compact = false, palette, surface, card)
            Spacer(GlanceModifier.height(8.dp))
        } else if(screen.items.isEmpty()) {
            NothingLeft(palette)
        }
        // Starts right under the top card and scrolls.
        LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
            itemsIndexed(screen.items) { index, item ->
                Box(GlanceModifier.padding(bottom = 1.dp)) { AgendaItem(item, index == 0, palette) }
            }
        }
    }
}

/** The current or next meeting: when, what, a checkmark to end it early, and a Join button. */
@Composable
private fun FeaturedBlock(featured: Featured, compact: Boolean, palette: Palette, surface: ColorProvider, modifier: GlanceModifier) {
    val line = featured.line
    val event = line.event
    Column(modifier) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                featured.label,
                GlanceModifier.defaultWeight(),
                style = TextStyle(color = palette.eventText(event.color), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            if(line.isOngoing) DoneButton(event, palette)
        }
        Spacer(GlanceModifier.height(6.dp))
        Barred(palette.event(event.color), surface, gap = 8.dp, GlanceModifier.fillMaxWidth().clickable(openEvent(event))) {
            Text(event.title, style = TextStyle(color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 2)
            Spacer(GlanceModifier.height(2.dp))
            Text(line.time, style = TextStyle(color = palette.secondary, fontSize = 11.sp), maxLines = if(compact) 2 else 1)
        }
        if(compact) {
            // Keeps Join at the bottom of the small and wide widgets.
            Spacer(GlanceModifier.defaultWeight())
        }
        event.meeting?.let { meeting ->
            Spacer(GlanceModifier.height(6.dp))
            Row(
                GlanceModifier.fillMaxWidth().height(32.dp).background(palette.accent).cornerRadius(8.dp).clickable(join(meeting)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(ImageProvider(R.drawable.ic_video), null, GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(palette.onAccent))
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    if(compact) "Join" else "Join ${meeting.service.label}",
                    style = TextStyle(color = palette.onAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
    }
}

/** One row of the list under the top card. */
@Composable
private fun AgendaItem(item: Item, isFirst: Boolean, palette: Palette) {
    when(item) {
        is Item.Day -> Row(GlanceModifier.fillMaxWidth().padding(start = 8.dp, top = if(isFirst) 2.dp else 8.dp, bottom = 3.dp)) {
            Text(item.title, style = TextStyle(color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            Spacer(GlanceModifier.width(6.dp))
            Text(item.subtitle, style = TextStyle(color = palette.secondary, fontSize = 11.sp), maxLines = 1)
        }
        is Item.Run -> Timeline(palette.event(item.color), palette) {
            item.parts.forEachIndexed { index, part ->
                if(index > 0) Spacer(GlanceModifier.height(2.dp))
                when(part) {
                    // No time between the meetings, so it's in the tight color.
                    is Part.Join -> Text(
                        part.text,
                        GlanceModifier.padding(start = 6.dp, top = 4.dp, bottom = 1.dp),
                        style = TextStyle(color = palette.urgency(Urgency.Tight), fontSize = 10.5.sp),
                        maxLines = 1,
                    )
                    is Part.Meeting -> EventLine(part.line, palette)
                }
            }
        }
        is Item.Gap -> {
            // A dotted line under the bars, joining the meetings above and below.
            val color = palette.urgency(item.urgency)
            Row(GlanceModifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(GlanceModifier.width(8.5.dp))
                Image(
                    ImageProvider(R.drawable.gap_dots),
                    null,
                    GlanceModifier.width(2.dp).fillMaxHeight(),
                    contentScale = ContentScale.FillBounds,
                    colorFilter = ColorFilter.tint(color),
                )
                Spacer(GlanceModifier.width(8.5.dp))
                Text(item.text, style = TextStyle(color = color, fontSize = 10.5.sp), maxLines = 1)
            }
        }
        is Item.Aside -> Box(GlanceModifier.padding(top = 4.dp)) {
            Timeline(palette.event(item.line.event.color, 0.35f), palette) { EventLine(item.line, palette, muted = true) }
        }
    }
}

/** The calendar-colored bar down the left of an event, or of a run of back-to-back events. */
@Composable
private fun Timeline(color: ColorProvider, palette: Palette, content: @Composable () -> Unit) {
    Box(GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Barred(color, palette.background, gap = 2.dp, GlanceModifier.fillMaxWidth(), content)
    }
}

/**
 * [content] with a 3dp bar down its left. A widget can't stretch a view to its neighbours' height,
 * so the bar is this box's background, and the content's opaque [surface] covers all of it but
 * the bar's width. Rounding the bar's ends would let its color bleed through the content's
 * rounded corners, so they're square.
 */
@Composable
private fun Barred(color: ColorProvider, surface: ColorProvider, gap: Dp, modifier: GlanceModifier, content: @Composable () -> Unit) {
    Box(modifier.background(color).padding(start = 3.dp)) {
        Column(GlanceModifier.fillMaxWidth().background(surface).padding(start = gap)) { content() }
    }
}

/**
 * One meeting: title over its time, highlighted while it's on. Muted below the timeline. The
 * meeting on now can be in the list once the next one takes the top card, so it has a checkmark.
 */
@Composable
private fun EventLine(line: Line, palette: Palette, muted: Boolean = false) {
    val event = line.event
    val base = GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp).clickable(openEvent(event))
    Row(
        if(line.isOngoing) base.background(palette.event(event.color, 0.14f)).cornerRadius(6.dp) else base,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight()) {
            Text(
                event.title,
                style = TextStyle(
                    color = if(muted) palette.secondary else palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if(event.isDeclined) TextDecoration.LineThrough else null,
                ),
                maxLines = 1,
            )
            Text(line.time, style = TextStyle(color = palette.secondary, fontSize = 10.5.sp), maxLines = 1)
        }
        if(line.isOngoing) DoneButton(event, palette)
    }
}

/** Ends the meeting early, so the widget moves on. */
@Composable
private fun DoneButton(event: Event, palette: Palette) {
    Image(
        ImageProvider(R.drawable.ic_done),
        "Mark as done",
        GlanceModifier.size(20.dp).clickable(markDone(event)),
        colorFilter = ColorFilter.tint(palette.secondary),
    )
}

@Composable
private fun NothingLeft(palette: Palette) {
    Text("No more meetings", style = TextStyle(color = palette.secondary, fontSize = 12.sp))
}

@Composable
private fun Message(palette: Palette) {
    Column(
        GlanceModifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(ImageProvider(R.drawable.ic_calendar), null, GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(palette.secondary))
        Spacer(GlanceModifier.height(6.dp))
        Text(
            "Tap to allow calendar access.",
            style = TextStyle(color = palette.secondary, fontSize = 12.sp, textAlign = TextAlign.Center),
        )
    }
}

/** The launcher's own corner radius, on Android 12 and up. */
private fun GlanceModifier.widgetCorners(): GlanceModifier =
    if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) cornerRadius(android.R.dimen.system_app_widget_background_radius) else this

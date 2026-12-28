package com.example.ftmstreadmill.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.ftmstreadmill.workout.model.Workout

/** What a card and the screen it opens both show. Each travels as one copy, solid all the way. */
enum class FlightPart { NAME, DESCRIPTION, BELT, STATS }

/**
 * A card that grows into the screen it opens, and the screen shrinking back into it. The screen draws the whole
 * flight: a sheet that grows from the card, with the texts and the belt on it, which neither side draws meanwhile.
 *
 * Shared elements can't do this. They fade one text into the other, or stretch a finished picture of it, and the two
 * sides often break a text into different lines. Here every line knows where it sits at both ends.
 */
@Stable
class CardFlights {
    /** False when cards and what they open are side by side, so nothing has to travel. */
    internal var onePane = true

    /** The cards on screen, by the route they open. */
    internal val cards = HashMap<Any, FlightEnd>()

    /** The screens that a card opened, by route. */
    internal val screens = HashMap<Any, CardFlight>()

    /** What floats over the cards, so it doesn't jump behind the sheet at the start or in front of it at the end. */
    internal val floating = LayerPart()

    /** The card that opens [route], if enough of it can be seen to grow from or return to. */
    internal fun visibleCard(route: Any): FlightEnd? = if (onePane) cards[route]?.takeIf { it.isVisible() } else null
}

/** Null in previews and on screens outside the app shell. */
internal val LocalCardFlights = staticCompositionLocalOf<CardFlights?> { null }

/** The flight of the screen being shown, if a card opened it. */
internal val LocalCardFlight = staticCompositionLocalOf<CardFlight?> { null }

/** The trip between the card and the screen for [route]. */
@Stable
class CardFlight internal constructor(private val flights: CardFlights, private val route: Any, private val gone: () -> Float) {
    internal val screen = FlightEnd()

    /** Where the card came from when the screen opens, so its workout is there from the first frame. */
    internal val from: FlightEnd? = flights.visibleCard(route)

    private var moving by mutableStateOf(false)
    private var decided = false
    private var card by mutableStateOf<FlightEnd?>(null)
    private var match = HashMap<FlightPart, TextMatch>()

    internal fun move(now: Boolean) {
        if (now == moving) return
        decided = false
        card = null
        match.clear()
        moving = now
    }

    /**
     * The card at the other end, or null when the screen is at rest or moves the way other screens do. Decided at the
     * start of a movement: a card that appears halfway doesn't change it. Ask only while drawing.
     *
     * The list comes back with what it last showed, so a card that was deleted, renamed or filtered out is still there
     * for a frame or two. When it goes, so does the flight, before anything has visibly moved.
     */
    internal fun card(gone: Float): FlightEnd? {
        if (!moving) return null
        if (!decided || card?.isPlaced == false) {
            // A screen that opens has its texts in place only a frame or two after the first.
            val placing = gone > 0.5f && screen.find(FlightPart.STATS) == null
            card = flights.visibleCard(route)?.takeIf { placing || screen.shows(it) }
            decided = !placing && (card != null || gone > 0f)
        }
        return card
    }

    /** True while [part] is drawn on its way, so neither side draws it in place. */
    internal fun carries(part: FlightPart): Boolean = moving && card?.find(part) != null

    /** How far below its place on the screen [part] is, for what comes after it there. */
    internal fun shift(part: FlightPart): Float {
        val gone = gone()
        val from = card(gone)?.find(part) ?: return 0f
        val to = screen.find(part) ?: return 0f
        return lerp(0f, from.boundsIn(screen).bottom - to.boundsIn(screen).bottom, gone)
    }

    /**
     * Everything there is to see of the screen while it's [gone] of the way back to [card]. The clip is a plain
     * rectangle, because a rounded one costs frames the first time; nothing is near the sheet's corners anyway.
     */
    internal fun DrawScope.drawFlight(card: FlightEnd, screenColor: Color, gone: Float, drawScreen: () -> Unit) {
        val sheet = sheet(card, size, gone)
        clipRect(sheet.clip.left, sheet.clip.top, sheet.clip.right, sheet.clip.bottom) {
            drawRoundRect(lerp(screenColor, card.color, gone), sheet.rect.topLeft, sheet.rect.size, CornerRadius(sheet.radius))
            drawScreen()
            drawTravelers(card, sheet, gone)
        }
    }

    /** The sheet, [gone] of the way from the full screen of [size] back to the card. */
    private fun sheet(card: FlightEnd, size: Size, gone: Float): Sheet {
        val at = card.drawnBoundsIn(screen)
        // Not cut off, or cut off where the list ends.
        val seen = card.boundsIn(screen, seen = true).intersect(at)
        val rect = lerp(Rect(Offset.Zero, size), at, gone)
        // Where the list cuts the card off, the cut moves out of the way with everything else.
        val clip = Rect(
            left = if (seen.left > at.left + 1f) lerp(0f, seen.left, gone) else rect.left,
            top = if (seen.top > at.top + 1f) lerp(0f, seen.top, gone) else rect.top,
            right = if (seen.right < at.right - 1f) lerp(size.width, seen.right, gone) else rect.right,
            bottom = if (seen.bottom < at.bottom - 1f) lerp(size.height, seen.bottom, gone) else rect.bottom,
        )
        return Sheet(rect, clip, card.radius * gone)
    }

    private fun DrawScope.drawTravelers(card: FlightEnd, sheet: Sheet, gone: Float) {
        val home = card.drawnBoundsIn(screen)
        val belt = card.find(FlightPart.BELT) as? BeltPart
        val beltOnScreen = screen.find(FlightPart.BELT)
        if (belt != null && beltOnScreen != null) {
            val at = lerp(beltOnScreen.boundsIn(screen), card.drawnBounds(belt, screen), gone)
            inset(at.left, at.top, size.width - at.right, size.height - at.bottom) { belt.paint(this) }
        }
        TEXTS.forEach { part ->
            val a = card.find(part) as? TextPart
            val b = screen.find(part) as? TextPart
            if (a != null && b != null) text(part, card, a, b, gone)
        }

        card.controls.draw(this, cardOnly(gone), card.drawnSize.value) { at ->
            Offset(sheet.rect.right - home.right, sheet.rect.top - home.top) + card.drawnBounds(at, screen).topLeft
        }
        flights.floating.draw(this, cardOnly(gone)) { at -> at.boundsIn(screen).topLeft }
    }

    private fun DrawScope.text(part: FlightPart, card: FlightEnd, a: TextPart, b: TextPart, gone: Float) {
        val cardText = a.layout ?: return
        val screenText = b.layout ?: return
        val match = match[part]?.takeIf { it.card === cardText && it.screen === screenText }
            ?: TextMatch(cardText, screenText).also { match[part] = it }
        val color = lerp(b.color, a.color, gone)
        val cardAt = card.drawnBounds(a, screen).topLeft
        val pressed = card.drawnSize.value
        val screenAt = b.boundsIn(screen).topLeft
        val scale = lerp(1f, match.shrink * pressed, gone)
        fun place(run: TextMatch.Run): Offset {
            val straight = lerp(screenAt + run.onScreen, cardAt + run.onCard * pressed, gone)
            val first = match.runs.first()
            if (!run.changesLine) return straight
            val start = lerp(screenAt + first.onScreen, cardAt + first.onCard * pressed, gone)
            val onScreen = run.onScreen - first.onScreen
            val onCard = (run.onCard - first.onCard) / match.shrink
            return start + Offset(lerp(onScreen.x, onCard.x, alongLine(gone)), lerp(onScreen.y, onCard.y, acrossLines(gone))) * scale
        }
        match.runs.forEach { run ->
            val at = place(run)
            piece(screenText, color, run.onScreen, at, scale, run.clip.takeIf { match.runs.size > 1 || match.screenRest.isNotEmpty() })
        }
        // What only one side shows stays with the last word both have.
        val last = match.runs.last()
        val at = place(last)
        match.screenRest.forEach { piece(screenText, color, last.onScreen, at, scale, it, screenOnly(gone)) }
        match.cardRest?.let { piece(cardText, color, last.onCard, at, scale / match.shrink, it, cardOnly(gone)) }
    }

    /** Draws the part of [layout] inside [clip], with the point [anchor] of it at [at]. */
    private fun DrawScope.piece(layout: TextLayoutResult, color: Color, anchor: Offset, at: Offset, scale: Float, clip: Rect?, alpha: Float = 1f) {
        if (alpha <= 0f) return
        withTransform({
            translate(at.x, at.y)
            scale(scale, scale, Offset.Zero)
            translate(-anchor.x, -anchor.y)
            if (clip != null) clipRect(clip.left, clip.top, clip.right, clip.bottom)
        }) { drawText(layout, color, alpha = alpha) }
    }

    private companion object {
        val TEXTS = listOf(FlightPart.NAME, FlightPart.DESCRIPTION, FlightPart.STATS)
    }
}

/** What exists only on the card is out early, before the sheet is under the screen's own parts. */
internal fun cardOnly(gone: Float): Float = (1f - (1f - gone) / 0.4f).coerceIn(0f, 1f)

/** What exists only on the screen comes in over the second half. */
internal fun screenOnly(gone: Float): Float = (((1f - gone) - 0.5f) / 0.5f).coerceIn(0f, 1f)

/**
 * A word that starts a new line only on the screen goes along that line first, and then up to the end of the line
 * before it. Straight there, it would run across the words of that line.
 */
internal fun alongLine(gone: Float): Float = (gone / 0.25f).coerceIn(0f, 1f)

internal fun acrossLines(gone: Float): Float = ((gone - 0.25f) / 0.35f).coerceIn(0f, 1f)

private const val CLIP_FAR = 100_000f

/** The growing sheet: all of it, and the part that the list doesn't cut off. */
internal class Sheet(val rect: Rect, val clip: Rect, val radius: Float)

/** Something at one end of a flight, wherever it is right now. */
@Stable
internal open class PlacedPart {
    var coordinates: LayoutCoordinates? = null
    val isPlaced: Boolean get() = coordinates?.isAttached == true

    /** All of it, or only what isn't cut off if [seen]. */
    fun boundsIn(end: FlightEnd, seen: Boolean = false): Rect {
        val root = end.coordinates?.takeIf { it.isAttached }
        val own = coordinates?.takeIf { it.isAttached }
        return if (root != null && own != null) root.localBoundingBoxOf(own, clipBounds = seen) else Rect.Zero
    }
}

internal class TextPart : PlacedPart() {
    var layout: TextLayoutResult? = null
    var color: Color = Color.Unspecified
}

internal class BeltPart(var paint: DrawScope.() -> Unit) : PlacedPart()

/** Something that is drawn a second time over the sheet while it fades. */
internal class LayerPart : PlacedPart() {
    var layer: GraphicsLayer? = null

    inline fun draw(scope: DrawScope, alpha: Float, size: Float = 1f, at: (LayerPart) -> Offset) {
        val layer = layer?.takeIf { alpha > 0f && !it.isReleased } ?: return
        val to = at(this)
        layer.alpha = alpha
        scope.withTransform({
            translate(to.x, to.y)
            scale(size, size, Offset.Zero)
        }) { drawLayer(layer) }
    }
}

/** One end of a flight, the card or the screen: where it is and what's on it. Everything here is read only while drawing. */
@Stable
internal class FlightEnd : PlacedPart() {
    var color = Color.Unspecified
    var radius = 0f
    val controls = LayerPart()

    /** How large the card is drawn: it sinks a little under the finger, and the sheet starts from that. */
    val drawnSize = Animatable(1f)

    /** What the card shows, for the screen to start with while it loads the same thing. */
    var workout: Workout? = null
    var imperial = false

    /** The screen's bars. */
    var topBarHeight = 0f
    val bottomBar = PlacedPart()

    /** True when a large title has shrunk into the bar. Such a bar holds the name twice, large and small. */
    var titleCollapsed: () -> Boolean = { false }

    private val parts = HashMap<FlightPart, MutableList<PlacedPart>>()

    /** So that what hides or draws a part draws again when [parts] changes. */
    private var changes by mutableIntStateOf(0)

    fun add(part: FlightPart, placed: PlacedPart) {
        parts.getOrPut(part) { mutableListOf() } += placed
        changes++
    }

    fun remove(part: FlightPart, placed: PlacedPart) {
        parts[part]?.remove(placed)
        changes++
    }

    fun find(part: FlightPart): PlacedPart? {
        if (changes == 0) return null
        val all = parts[part] ?: return null
        if (all.size == 1) return all[0].takeIf { it.isPlaced }
        val bySize = all.filter { it.isPlaced }.sortedBy { (it as? TextPart)?.layout?.layoutInput?.style?.fontSize?.value ?: 0f }
        return if (titleCollapsed()) bySize.firstOrNull() else bySize.lastOrNull()
    }

    /** Where [part] of this card is drawn on [screen], with the card as large as it's drawn now. */
    fun drawnBounds(part: PlacedPart, screen: FlightEnd): Rect = part.boundsIn(screen).around(boundsIn(screen).center)

    /** The card as it's drawn now. */
    fun drawnBoundsIn(screen: FlightEnd): Rect = boundsIn(screen).let { it.around(it.center) }

    private fun Rect.around(center: Offset): Rect {
        val scale = drawnSize.value
        return if (scale == 1f) this else Rect(center + (topLeft - center) * scale, center + (bottomRight - center) * scale)
    }

    /**
     * True if this screen has everything that's on [card] in full view. Once it's scrolled further, the texts would
     * have to pass each other on the way back; a deleted workout has nothing left to bring back.
     */
    fun shows(card: FlightEnd): Boolean {
        val floor = if (bottomBar.isPlaced) bottomBar.boundsIn(this).top else Float.MAX_VALUE
        return FlightPart.entries.all { part ->
            if (card.find(part) == null) return@all true
            val at = find(part)?.boundsIn(this) ?: return@all false
            part == FlightPart.NAME || (at.top >= topBarHeight - 1f && at.bottom <= floor + 1f)
        }
    }

    /** True if enough of this card can be seen. */
    fun isVisible(): Boolean {
        val own = coordinates?.takeIf { it.isAttached } ?: return false
        var root: LayoutCoordinates = own
        while (true) root = root.parentLayoutCoordinates ?: break
        val seen = root.localBoundingBoxOf(own, clipBounds = true)
        return seen.width >= own.size.width * MIN_SEEN && seen.height >= own.size.height * MIN_SEEN
    }

    private companion object {
        /** Growing out of a thin edge of a card would look like growing out of nothing. */
        const val MIN_SEEN = 0.25f
    }
}

/**
 * One text on both sides, cut into the pieces that stay on one line at both. A piece moves and grows as a whole, and
 * at each end it is exactly where that side draws it.
 */
internal class TextMatch(val card: TextLayoutResult, val screen: TextLayoutResult) {
    /**
     * [onCard] and [onScreen] are the start of the piece on its baseline, in each side's own text. It [changesLine] if
     * it starts a line on the screen but not on the card.
     */
    class Run(val onCard: Offset, val onScreen: Offset, val clip: Rect, val changesLine: Boolean)

    /** The card's text size as a share of the screen's. */
    val shrink = card.fontPx() / screen.fontPx()

    val runs: List<Run>

    /** What the screen shows after the last piece, and what the card does: the dots where it cuts the text off. */
    val screenRest: List<Rect>
    val cardRest: Rect?

    init {
        val cutOff = card.isLineEllipsized(card.lineCount - 1)
        val alike = sharedLength(card.text(), card.shownEnd(), screen.text(), screen.shownEnd())
        val ranges = sharedRuns(card.lineEnds(), screen.lineEnds(), alike, cutOff)
        val shared = ranges.lastOrNull()?.end ?: 0
        runs = ranges.map { run ->
            Run(
                onCard = card.startOf(run.start),
                onScreen = screen.startOf(run.start),
                clip = screen.areaOf(run.start, run.end),
                changesLine = run.start in screen.lineEnds() && run.start !in card.lineEnds(),
            )
        }.ifEmpty {
            // For a frame after a rename the card still has the old name. The screen's then travels alone.
            listOf(Run(card.startOf(0), screen.startOf(0), Rect(-CLIP_FAR, -CLIP_FAR, CLIP_FAR, CLIP_FAR), changesLine = false))
        }
        screenRest = if (shared > 0 && shared < screen.shownEnd()) screen.areasAfter(shared) else emptyList()
        cardRest = if (shared > 0 && (shared < card.shownEnd() || cutOff)) card.areasAfter(shared).firstOrNull() else null
    }

    private companion object {
        fun TextLayoutResult.text() = layoutInput.text.text
        fun TextLayoutResult.fontPx() = with(layoutInput.density) { layoutInput.style.fontSize.toPx() }
        fun TextLayoutResult.shownEnd() = getLineEnd(lineCount - 1, visibleEnd = true)
        fun TextLayoutResult.lineEnds() = List(lineCount) { getLineEnd(it) }

        fun TextLayoutResult.startOf(offset: Int): Offset {
            val line = getLineForOffset(offset)
            return Offset(getHorizontalPosition(offset, usePrimaryDirection = true), getLineBaseline(line))
        }

        /** The area of the text from [start] to [end], which are on one line. Open at the ends of the line. */
        fun TextLayoutResult.areaOf(start: Int, end: Int): Rect {
            val line = getLineForOffset(start)
            return Rect(
                left = if (start <= getLineStart(line)) -CLIP_FAR else getHorizontalPosition(start, true),
                top = if (line == 0) -CLIP_FAR else getLineTop(line),
                right = if (end >= getLineEnd(line, visibleEnd = true)) CLIP_FAR else getHorizontalPosition(end, true),
                bottom = if (line == lineCount - 1) CLIP_FAR else getLineBottom(line),
            )
        }

        /** Everything from [offset] on, as one area per line. */
        fun TextLayoutResult.areasAfter(offset: Int): List<Rect> {
            // At a line break the offset already belongs to the next line, unless the text was cut off there.
            val first = getLineForOffset(offset)
            return (first until lineCount).map { line ->
                areaOf(maxOf(offset, getLineStart(line)), layoutInput.text.length).copy(
                    top = getLineTop(line),
                    bottom = getLineBottom(line),
                    right = CLIP_FAR,
                )
            }
        }
    }
}

/** How much of the start of a text both sides show. */
internal fun sharedLength(a: String, aShown: Int, b: String, bShown: Int): Int {
    val most = minOf(aShown, bShown)
    for (i in 0 until most) if (a[i] != b[i]) return i
    return most
}

/**
 * Cuts the first [shared] characters wherever either side starts a new line, and leaves out what would run across other
 * words on its way:
 * - everything after a line break that only the card has, which happens when large text leaves the card too little room
 * - the start of a word where a card that is [cutOff] ends, if the screen has that word on its next line
 */
internal fun sharedRuns(cardLineEnds: List<Int>, screenLineEnds: List<Int>, shared: Int, cutOff: Boolean): List<TextRange> {
    if (shared <= 0) return emptyList()
    val cuts = (cardLineEnds + screenLineEnds).filter { it in 1 until shared }.distinct().sorted() + shared
    var start = 0
    return cuts.map { end -> TextRange(start, end).also { start = end } }.takeWhile { run ->
        val newOnCard = run.start in cardLineEnds
        val newOnScreen = run.start in screenLineEnds
        if (newOnCard) newOnScreen else !(newOnScreen && cutOff && run.end == shared)
    }
}

/** Marks a card as the one that opens [route], so its screen can grow from it. */
@Composable
internal fun rememberFlightCard(route: Any, workout: Workout, imperial: Boolean, color: Color): FlightEnd? {
    val flights = LocalCardFlights.current ?: return null
    val card = remember { FlightEnd() }
    val radius = MaterialTheme.shapes.medium.topStart.toPx(Size.Unspecified, LocalDensity.current)
    SideEffect {
        card.color = color
        card.radius = radius
        card.workout = workout
        card.imperial = imperial
    }
    DisposableEffect(flights, route) {
        flights.cards[route] = card
        onDispose { if (flights.cards[route] === card) flights.cards.remove(route) }
    }
    return card
}

/**
 * For what stands below [part] on a screen: it keeps its distance while it fades, so [part] never runs over other text.
 * If it is itself something that travels when the card has it too, give that as [own].
 */
@Composable
internal fun Modifier.follows(part: FlightPart, own: FlightPart? = null): Modifier {
    val flight = LocalCardFlight.current ?: return this
    return graphicsLayer { translationY = if (own != null && flight.carries(own)) 0f else flight.shift(part) }
}

/** This end's place on screen. */
internal fun Modifier.flightEnd(end: FlightEnd?): Modifier = if (end == null) this else onPlaced { end.coordinates = it }

/** Things that only the card has. They fade out over the sheet when it starts to grow. */
@Composable
internal fun Modifier.cardControls(card: FlightEnd?): Modifier = if (card == null) this else fadingOverSheet(card.controls)

/** For what floats over a list of cards, like the New workout button. */
@Composable
internal fun Modifier.floatsOverCards(): Modifier = LocalCardFlights.current?.let { fadingOverSheet(it.floating) } ?: this

@Composable
private fun Modifier.fadingOverSheet(part: LayerPart): Modifier {
    val layer = rememberGraphicsLayer()
    DisposableEffect(part, layer) {
        part.layer = layer
        onDispose { if (part.layer === layer) part.layer = null }
    }
    return onPlaced { part.coordinates = it }.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawContent()
    }
}

/** A text that a card and its screen share. At rest it is an ordinary [Text]. */
@Composable
internal fun FlightText(
    text: String,
    end: FlightEnd?,
    part: FlightPart,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    maxLines: Int = Int.MAX_VALUE,
) {
    val placed = remember { TextPart() }
    SideEffect { placed.color = color }
    Text(
        text,
        color = color,
        // Letters keep their exact places at every size, so they don't shake while the text grows.
        style = style.copy(textMotion = TextMotion.Animated),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { placed.layout = it },
        modifier = modifier.flightPart(end, part, placed),
    )
}

/** Marks the belt that a card and its screen share. */
@Composable
internal fun Modifier.flightBelt(end: FlightEnd?, paint: DrawScope.() -> Unit): Modifier {
    val placed = remember { BeltPart(paint) }
    SideEffect { placed.paint = paint }
    return flightPart(end, FlightPart.BELT, placed)
}

@Composable
private fun Modifier.flightPart(end: FlightEnd?, part: FlightPart, placed: PlacedPart): Modifier {
    if (end == null) return this
    DisposableEffect(end, part, placed) {
        end.add(part, placed)
        onDispose { end.remove(part, placed) }
    }
    // The card doesn't have to hide its own copy: the sheet covers the card the whole way.
    val flight = LocalCardFlight.current?.takeIf { it.screen === end }
    return onPlaced { placed.coordinates = it }.drawWithContent { if (flight?.carries(part) != true) drawContent() }
}

/**
 * Breaks a card's text where the workout's screen will, so its lines stay whole on the way: it gets the same share of
 * the screen's text width as its letters are of the screen's letters.
 */
@Composable
internal fun Modifier.breaksLikeScreen(cardStyle: TextStyle, screenStyle: TextStyle): Modifier {
    val shrink = with(LocalDensity.current) { cardStyle.fontSize.toPx() / screenStyle.fontSize.toPx() }
    val screenWidth = screenTextWidth()
    return layout { measurable, constraints ->
        val width = (screenWidth.toPx() * shrink).toInt().coerceAtMost(constraints.maxWidth)
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = width))
        layout(maxOf(placeable.width, constraints.minWidth), placeable.height) { placeable.place(0, 0) }
    }
}

/** How wide text is on a screen that fills the window. */
@Composable
internal fun screenTextWidth(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - 32.dp

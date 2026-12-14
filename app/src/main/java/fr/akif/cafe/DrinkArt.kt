package fr.akif.cafe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Illustrations vectorielles des boissons : verres à double paroi, couches visibles,
 * même style pour toutes les boissons (dessinées à la volée, nettes à toutes les tailles).
 */
private object Ink {
    val espresso = Color(0xFF3A2216)
    val coffee = Color(0xFF5B3520)
    val americano = Color(0xFF4A2B1A)
    val crema = Color(0xFFC88A4E)
    val milk = Color(0xFFF4ECE1)
    val foam = Color(0xFFFFFCF6)
    val latte = Color(0xFFC9A07A)
    val aulait = Color(0xFFA9774F)
    val choco = Color(0xFF4E2817)
    val milkChoco = Color(0xFF7A4A2E)
    val whiteChoco = Color(0xFFF1E3C8)
    val cherry = Color(0xFF9E1B32)
    val banana = Color(0xFFF2D46B)
    val condensed = Color(0xFFEBD9B4)
    val frappe = Color(0xFFB68B66)
    val water = Color(0xFFD7EBF3)
    val glass = Color(0xFFB4C2CB)
    val steam = Color(0xFFB9ABA0)
    val gold = Color(0xFFC9A45C)
    val clover = Color(0xFF3E8E5A)
}

enum class Vessel { DEMI, CUP, MUG, TUMBLER, TALL }
enum class Top { NONE, STAR, DUST, CREAM, CHERRY, BANANA, DRIZZLE, WHITE_DRIZZLE, CLOVER, SCOOP, VANILLA, STRAW }

data class Layer(val frac: Float, val color: Color)
data class Art(
    val vessel: Vessel,
    val layers: List<Layer>,
    val hot: Boolean = true,
    val ice: Boolean = false,
    val tops: List<Top> = emptyList(),
)

object DrinkArt {
    private fun l(vararg p: Pair<Float, Color>) = p.map { Layer(it.first, it.second) }

    val arts: Map<Int, Art> = mapOf(
        103 to Art(Vessel.DEMI, l(.50f to Ink.espresso, .14f to Ink.crema)),
        108 to Art(Vessel.DEMI, l(.32f to Ink.espresso, .12f to Ink.crema)),
        109 to Art(Vessel.CUP, l(.60f to Ink.coffee, .09f to Ink.crema)),
        102 to Art(Vessel.MUG, l(.76f to Ink.americano, .05f to Ink.crema)),
        112 to Art(Vessel.MUG, l(.80f to Ink.coffee, .06f to Ink.crema)),
        115 to Art(Vessel.CUP, l(.50f to Ink.espresso, .22f to Ink.crema), tops = listOf(Top.STAR)),

        104 to Art(Vessel.CUP, l(.30f to Ink.coffee, .22f to Ink.latte, .34f to Ink.foam), tops = listOf(Top.DUST)),
        105 to Art(Vessel.TUMBLER, l(.22f to Ink.coffee, .52f to Ink.latte, .14f to Ink.foam)),
        111 to Art(Vessel.TALL, l(.44f to Ink.milk, .20f to Ink.latte, .24f to Ink.foam)),
        113 to Art(Vessel.CUP, l(.38f to Ink.coffee, .42f to Ink.latte, .06f to Ink.foam)),
        110 to Art(Vessel.MUG, l(.78f to Ink.aulait, .06f to Ink.foam)),

        114 to Art(Vessel.TALL, l(.62f to Ink.espresso, .24f to Ink.foam), tops = listOf(Top.CLOVER)),
        116 to Art(Vessel.CUP, l(.32f to Ink.espresso), hot = false, tops = listOf(Top.SCOOP)),
        117 to Art(Vessel.CUP, l(.70f to Ink.coffee), tops = listOf(Top.CREAM, Top.DUST)),
        119 to Art(Vessel.TALL, l(.22f to Ink.choco, .34f to Ink.coffee, .22f to Ink.latte), tops = listOf(Top.CREAM, Top.DRIZZLE)),
        120 to Art(Vessel.TALL, l(.16f to Ink.cherry, .44f to Ink.coffee, .26f to Ink.foam), tops = listOf(Top.CHERRY)),
        121 to Art(Vessel.TALL, l(.24f to Ink.whiteChoco, .40f to Ink.coffee, .22f to Ink.foam), tops = listOf(Top.WHITE_DRIZZLE)),
        122 to Art(Vessel.DEMI, l(.50f to Ink.espresso, .14f to Ink.crema), tops = listOf(Top.VANILLA)),
        123 to Art(Vessel.TALL, l(.20f to Ink.banana, .40f to Ink.coffee, .18f to Ink.foam), tops = listOf(Top.CREAM, Top.BANANA)),
        124 to Art(Vessel.TALL, l(.40f to Ink.coffee, .26f to Ink.milk, .20f to Ink.foam), tops = listOf(Top.WHITE_DRIZZLE)),
        125 to Art(Vessel.DEMI, l(.30f to Ink.condensed, .40f to Ink.espresso)),

        126 to Art(Vessel.TUMBLER, l(.42f to Ink.espresso, .08f to Ink.crema), hot = false, ice = true),
        127 to Art(Vessel.TUMBLER, l(.72f to Ink.americano), hot = false, ice = true),
        128 to Art(Vessel.TUMBLER, l(.30f to Ink.coffee, .28f to Ink.latte, .20f to Ink.foam), hot = false, ice = true),
        129 to Art(Vessel.TALL, l(.50f to Ink.milk, .30f to Ink.latte), hot = false, ice = true, tops = listOf(Top.STRAW)),
        130 to Art(Vessel.TUMBLER, l(.30f to Ink.milk, .30f to Ink.coffee, .10f to Ink.foam), hot = false, ice = true),
        131 to Art(Vessel.TALL, l(.76f to Ink.frappe), hot = false, ice = true, tops = listOf(Top.CREAM, Top.DRIZZLE, Top.STRAW)),

        118 to Art(Vessel.MUG, l(.78f to Ink.milkChoco, .05f to Ink.foam)),
        106 to Art(Vessel.MUG, l(.80f to Ink.milk)),
        107 to Art(Vessel.TUMBLER, l(.78f to Ink.water)),
    )
}

/** Géométrie (coordonnées normalisées 0..1) : bord haut, fond, paroi, anse, soucoupe. */
private data class Geo(
    val rimY: Float, val rimL: Float, val rimR: Float,
    val botY: Float, val botL: Float, val botR: Float,
    val corner: Float, val handle: Boolean, val saucer: Boolean, val base: Float = 0f,
)

private fun geo(v: Vessel) = when (v) {
    Vessel.DEMI -> Geo(.44f, .29f, .71f, .76f, .35f, .65f, .07f, handle = true, saucer = true)
    Vessel.CUP -> Geo(.36f, .19f, .81f, .76f, .30f, .70f, .10f, handle = true, saucer = true)
    Vessel.MUG -> Geo(.28f, .24f, .72f, .82f, .27f, .69f, .06f, handle = true, saucer = false)
    Vessel.TUMBLER -> Geo(.24f, .26f, .74f, .84f, .31f, .69f, .05f, handle = false, saucer = false, base = .035f)
    Vessel.TALL -> Geo(.20f, .33f, .67f, .89f, .36f, .64f, .04f, handle = false, saucer = false, base = .03f)
}

/**
 * Photos de boissons (rendus réalistes en WebP dans res/drawable-nodpi), décodées une seule fois
 * puis gardées en mémoire : le défilement reste fluide.
 */
object DrinkImages {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, ImageBitmap>()

    fun get(context: Context, id: Int): ImageBitmap? = cache[id] ?: run {
        val res = context.resources.getIdentifier("drink_$id", "drawable", context.packageName)
        if (res == 0) return null
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        BitmapFactory.decodeResource(context.resources, res, opts)?.asImageBitmap()?.also { cache[id] = it }
    }

    /** À lancer au démarrage, hors du fil principal. */
    fun preload(context: Context) = Drinks.all.forEach { get(context, it.id) }
}

@Composable
fun DrinkIcon(drink: Drink, size: Dp = 72.dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(drink.id) { DrinkImages.get(ctx, drink.id) }
    if (bmp != null) {
        Image(bmp, contentDescription = drink.name, modifier = modifier.size(size), filterQuality = FilterQuality.Medium)
    } else {
        val art = DrinkArt.arts[drink.id] ?: Art(Vessel.CUP, listOf(Layer(.6f, Ink.coffee)))
        Canvas(modifier.size(size)) { drawDrink(art) }
    }
}

private fun DrawScope.drawDrink(art: Art) {
    val w = size.width; val h = size.height
    fun P(x: Float, y: Float) = Offset(x * w, y * h)
    val g = geo(art.vessel)
    val sw = w * 0.022f

    // halo doux derrière le verre
    drawCircle(
        Brush.radialGradient(listOf(Color(0x33C58B4E), Color(0x00C58B4E)), center = P(.5f, .58f), radius = w * .48f),
        radius = w * .48f, center = P(.5f, .58f)
    )

    // soucoupe
    if (g.saucer) {
        drawOval(Color(0xFFE9E1D8), topLeft = P(.12f, g.botY - .015f), size = Size(w * .76f, h * .085f))
        drawOval(Ink.glass.copy(alpha = .8f), topLeft = P(.12f, g.botY - .015f), size = Size(w * .76f, h * .085f), style = Stroke(sw * .8f))
        drawOval(Color(0xFFF6F1EB), topLeft = P(.28f, g.botY - .005f), size = Size(w * .44f, h * .04f))
    } else {
        drawOval(Color(0x22000000), topLeft = P(g.botL - .02f, g.botY + g.base - .012f), size = Size(w * (g.botR - g.botL + .04f), h * .03f))
    }

    // paroi intérieure
    val inner = Path().apply {
        val r = g.corner
        moveTo(g.rimL * w, g.rimY * h)
        lineTo(g.botL * w, (g.botY - r) * h)
        quadraticBezierTo(g.botL * w, g.botY * h, (g.botL + r) * w, g.botY * h)
        lineTo((g.botR - r) * w, g.botY * h)
        quadraticBezierTo(g.botR * w, g.botY * h, g.botR * w, (g.botY - r) * h)
        lineTo(g.rimR * w, g.rimY * h)
        close()
    }

    // anse (derrière le verre)
    if (g.handle) {
        val hx = if (art.vessel == Vessel.MUG) g.rimR - .02f else g.rimR - .035f
        val top = g.rimY + (g.botY - g.rimY) * .18f
        val bot = g.rimY + (g.botY - g.rimY) * .66f
        val handle = Path().apply {
            moveTo(hx * w, top * h)
            cubicTo((hx + .17f) * w, (top - .02f) * h, (hx + .17f) * w, (bot + .02f) * h, (hx - .03f) * w, bot * h)
        }
        drawPath(handle, Ink.glass, style = Stroke(sw * 2.6f, cap = StrokeCap.Round))
        drawPath(handle, Color.White.copy(alpha = .55f), style = Stroke(sw * 1.0f, cap = StrokeCap.Round))
    }

    // verre et contenu
    clipPath(inner) {
        drawRect(Color.White.copy(alpha = .55f))
        val height = (g.botY - g.rimY)
        var y = g.botY
        art.layers.forEachIndexed { i, layer ->
            val top = y - layer.frac * height
            drawRect(layer.color, topLeft = P(0f, top), size = Size(w, (y - top) * h + 1f))
            // fondu léger entre les couches
            if (i > 0) drawRect(
                Brush.verticalGradient(listOf(art.layers[i - 1].color.copy(alpha = .0f), art.layers[i - 1].color.copy(alpha = .45f)),
                    startY = (y - .03f) * h, endY = y * h),
                topLeft = P(0f, y - .03f), size = Size(w, .03f * h)
            )
            y = top
        }
        // surface du liquide
        if (art.layers.isNotEmpty()) {
            val surf = art.layers.last().color
            val t = (y - g.rimY) / height
            val lx = g.rimL + (g.botL - g.rimL) * t; val rx = g.rimR + (g.botR - g.rimR) * t
            drawOval(lighten(surf, .12f), topLeft = P(lx, y - .022f), size = Size((rx - lx) * w, .044f * h))
        }
        if (art.ice) {
            val cube = w * .13f
            listOf(Offset(.36f, .0f), Offset(.52f, .07f), Offset(.40f, .16f)).forEach { o ->
                val tl = P(o.x, g.rimY + .08f + o.y)
                drawRoundRect(Color.White.copy(alpha = .55f), topLeft = tl, size = Size(cube, cube), cornerRadius = CornerRadius(cube * .22f))
                drawRoundRect(Color.White.copy(alpha = .9f), topLeft = tl, size = Size(cube, cube), cornerRadius = CornerRadius(cube * .22f), style = Stroke(sw * .7f))
            }
        }
        // reflet de la double paroi
        drawLine(Color.White.copy(alpha = .65f), P(g.rimL + .06f, g.rimY + .06f), P(g.botL + .05f, g.botY - .08f), strokeWidth = sw * 1.6f, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = .35f), P(g.rimL + .10f, g.rimY + .06f), P(g.botL + .09f, g.botY - .20f), strokeWidth = sw * .8f, cap = StrokeCap.Round)
    }
    drawPath(inner, Ink.glass, style = Stroke(sw))
    // double paroi : contour extérieur
    val outer = Path().apply {
        val d = .025f
        moveTo((g.rimL - d) * w, g.rimY * h)
        lineTo((g.botL - d * .6f) * w, (g.botY - g.corner) * h)
        quadraticBezierTo((g.botL - d * .6f) * w, (g.botY + d + g.base) * h, (g.botL + g.corner) * w, (g.botY + d + g.base) * h)
        lineTo((g.botR - g.corner) * w, (g.botY + d + g.base) * h)
        quadraticBezierTo((g.botR + d * .6f) * w, (g.botY + d + g.base) * h, (g.botR + d * .6f) * w, (g.botY - g.corner) * h)
        lineTo((g.rimR + d) * w, g.rimY * h)
    }
    drawPath(outer, Ink.glass.copy(alpha = .75f), style = Stroke(sw * .8f))
    // bord supérieur
    drawOval(Ink.glass, topLeft = P(g.rimL - .025f, g.rimY - .025f), size = Size((g.rimR - g.rimL + .05f) * w, .05f * h), style = Stroke(sw * .9f))

    // décors
    val cx = (g.rimL + g.rimR) / 2
    art.tops.forEach { t -> drawTop(t, cx, g.rimY, g.rimR - g.rimL, sw) }

    // vapeur
    if (art.hot && art.tops.none { it == Top.CREAM || it == Top.SCOOP }) {
        listOf(-.09f, 0f, .09f).forEachIndexed { i, dx ->
            val x = cx + dx
            val y0 = g.rimY - .05f; val y1 = (g.rimY - .25f).coerceAtLeast(.02f)
            val s = Path().apply {
                moveTo(x * w, y0 * h)
                cubicTo((x + .05f) * w, (y0 - .06f) * h, (x - .05f) * w, (y1 + .08f) * h, (x + .01f) * w, y1 * h)
            }
            drawPath(s, Ink.steam.copy(alpha = if (i == 1) .55f else .35f), style = Stroke(sw * 1.1f, cap = StrokeCap.Round))
        }
    }
}

private fun lighten(c: Color, f: Float) = Color(
    c.red + (1 - c.red) * f, c.green + (1 - c.green) * f, c.blue + (1 - c.blue) * f, c.alpha
)

private fun DrawScope.drawTop(t: Top, cx: Float, rimY: Float, width: Float, sw: Float) {
    val w = size.width; val h = size.height
    fun P(x: Float, y: Float) = Offset(x * w, y * h)
    when (t) {
        Top.CREAM -> {
            val r = width * .2f
            listOf(-.6f to 0f, 0f to -.25f, .6f to 0f, -.3f to -.12f, .3f to -.12f).forEach { (dx, dy) ->
                drawCircle(Ink.foam, radius = r * w, center = P(cx + dx * width * .45f, rimY - .01f + dy * width * .45f))
            }
            listOf(-.6f to 0f, 0f to -.25f, .6f to 0f).forEach { (dx, dy) ->
                drawCircle(Ink.glass.copy(alpha = .35f), radius = r * w, center = P(cx + dx * width * .45f, rimY - .01f + dy * width * .45f), style = Stroke(sw * .5f))
            }
        }
        Top.DUST -> listOf(-.12f to .02f, -.04f to -.01f, .05f to .015f, .12f to -.005f, 0f to .03f, -.08f to .035f, .09f to .04f)
            .forEach { (dx, dy) -> drawCircle(Ink.choco.copy(alpha = .7f), radius = sw * .7f, center = P(cx + dx * width * 1.2f, rimY + .01f + dy)) }
        Top.DRIZZLE, Top.WHITE_DRIZZLE -> {
            val c = if (t == Top.DRIZZLE) Ink.choco else Ink.whiteChoco
            val p = Path().apply {
                moveTo((cx - width * .35f) * w, (rimY - .06f) * h)
                var dir = 1
                var x = cx - width * .35f
                while (x < cx + width * .35f) {
                    val nx = x + width * .12f
                    quadraticBezierTo(((x + nx) / 2) * w, (rimY - .06f + dir * .05f) * h, nx * w, (rimY - .06f) * h)
                    dir = -dir; x = nx
                }
            }
            drawPath(p, c, style = Stroke(sw * 1.2f, cap = StrokeCap.Round))
        }
        Top.CHERRY -> {
            drawLine(Ink.clover, P(cx + .03f, rimY - .12f), P(cx + .09f, rimY - .22f), strokeWidth = sw, cap = StrokeCap.Round)
            drawCircle(Ink.cherry, radius = w * .06f, center = P(cx + .02f, rimY - .08f))
            drawCircle(Color.White.copy(alpha = .6f), radius = w * .015f, center = P(cx, rimY - .1f))
        }
        Top.BANANA -> listOf(-.08f, .06f).forEach { dx ->
            drawCircle(Ink.banana, radius = w * .045f, center = P(cx + dx, rimY - .12f))
            drawCircle(Color(0xFFD9B54A), radius = w * .045f, center = P(cx + dx, rimY - .12f), style = Stroke(sw * .6f))
        }
        Top.CLOVER -> {
            val c = P(cx + width * .32f, rimY - .05f)
            listOf(0f, 120f, 240f).forEach { a ->
                val rad = Math.toRadians(a.toDouble() - 90)
                drawCircle(Ink.clover, radius = w * .028f, center = Offset(c.x + (w * .03f * Math.cos(rad)).toFloat(), c.y + (w * .03f * Math.sin(rad)).toFloat()))
            }
        }
        Top.SCOOP -> {
            drawCircle(Color(0xFFFFF4DC), radius = width * .2f * w, center = P(cx, rimY + .01f))
            drawCircle(Ink.glass.copy(alpha = .5f), radius = width * .2f * w, center = P(cx, rimY + .01f), style = Stroke(sw * .6f))
            listOf(-.04f to -.01f, .03f to -.04f, .02f to .03f).forEach { (dx, dy) ->
                drawCircle(Color(0xFF3A2216).copy(alpha = .6f), radius = sw * .6f, center = P(cx + dx, rimY + dy))
            }
        }
        Top.STAR, Top.VANILLA -> {
            val c = P(cx + width * .34f, rimY - .07f)
            val r = w * (if (t == Top.STAR) .05f else .045f)
            val p = Path()
            for (i in 0 until 10) {
                val rr = if (i % 2 == 0) r else r * .45f
                val a = Math.toRadians(i * 36.0 - 90)
                val pt = Offset(c.x + (rr * Math.cos(a)).toFloat(), c.y + (rr * Math.sin(a)).toFloat())
                if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
            }
            p.close()
            drawPath(p, if (t == Top.STAR) Ink.gold else Color(0xFFF5E6B8))
            if (t == Top.VANILLA) drawPath(p, Ink.gold, style = Stroke(sw * .5f))
        }
        Top.STRAW -> {
            drawLine(Color(0xFF2F2A28), P(cx + width * .12f, rimY + .25f), P(cx + width * .35f, rimY - .12f), strokeWidth = sw * 2.2f, cap = StrokeCap.Round)
        }
        Top.NONE -> {}
    }
}

/** Icône de l'appli dessinée de la même façon (pour l'écran d'accueil de l'appli). */
@Composable
fun AppMark(size: Dp = 40.dp) {
    DrinkIcon(Drinks.byId(104)!!, size)
}


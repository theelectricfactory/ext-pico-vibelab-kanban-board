package com.pico.theelectricfactory.vibelab.content

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.theelectricfactory.vibelab.platform.LaunchActivity

/**
 * The container's half-extents, in dp — the walls no board and no note may cross, or the container
 * clips it away with no hint as to where it went.
 *
 * The size the manifest *declares* — the starting point for [ContainerWalls], which then measures
 * the real one.
 *
 * **Read from the manifest, not written down twice.** The container is declared entirely by
 * `pico.spatial.windowcontainer.*` meta-data on [LaunchActivity], and its size is
 * `pico.spatial.windowcontainer.defaultsize` (`"<width>x<height>x<depth>"`, in the unit
 * `pico.spatial.windowcontainer.defaultsize.unit` names). The manifest is the one place the size is
 * declared, and everything starts from it, so the two can never drift apart.
 */
internal class ContainerHalfSize(val width: Dp, val height: Dp, val depth: Dp)

/**
 * The container's walls as they really are, in meters: half its width ([x]), height ([y]) and
 * depth ([z]) about its centre.
 *
 * **The manifest is only where they start.** `defaultsize` is a request, which the system does not
 * always honour as is — it may cap a volume's size, or restore the size it had last time. So the width
 * and height are **measured**, from the `SpatialView`'s own layout ([measure], called from its
 * `onSizeChanged`): it fills the container, so its 2D size is the container's front face, and it
 * follows the system if the volume is resized. Depth has no 2D measure, so it stays the manifest's.
 *
 * Plain fields, not Compose state: only the 3D side reads them, on every frame of a drag, and a
 * change must not recompose anything.
 */
internal class ContainerWalls(declared: ContainerHalfSize, metersPerDp: Float) {
    var x = declared.width.value * metersPerDp
        private set

    var y = declared.height.value * metersPerDp
        private set

    val z = declared.depth.value * metersPerDp

    /** The container's front face measured at [widthPx] × [heightPx] view pixels. */
    fun measure(widthPx: Int, heightPx: Int, metersPerPixel: Float) {
        if (widthPx <= 0 || heightPx <= 0) return
        x = widthPx * metersPerPixel / 2
        y = heightPx * metersPerPixel / 2
    }
}

/**
 * The container's walls: the manifest's size until the `SpatialView` has been measured, then the
 * measured one — see [ContainerWalls].
 */
@Composable
internal fun rememberContainerWalls(): ContainerWalls {
    val context = LocalContext.current
    val converter = LocalPhysicalLengthConverter.current
    return remember {
        val metersPerDp = converter.dpToLength(1.dp, LengthUnit.Meters)
        val declared = readContainerHalfSize(context, metersPerDp) ?: FALLBACK_CONTAINER_HALF_SIZE
        ContainerWalls(declared, metersPerDp)
    }
}

/**
 * Parses the manifest's `defaultsize` into half-extents in dp, or null if it cannot — a missing or
 * malformed value is logged and the caller falls back.
 */
private fun readContainerHalfSize(context: Context, metersPerDp: Float): ContainerHalfSize? =
    try {
        val metaData =
            context.packageManager
                .getActivityInfo(
                    ComponentName(context, LaunchActivity::class.java),
                    PackageManager.GET_META_DATA,
                )
                .metaData
        val size = metaData?.getString(DEFAULT_SIZE_KEY)
        val sides = size?.split('x')?.map { it.trim().toFloat() }
        if (sides == null || sides.size != 3) {
            Log.w(TAG, "No usable $DEFAULT_SIZE_KEY in the manifest ($size); using the fallback")
            null
        } else {
            // "meters" is the one other unit the manifest allows; dp is the default.
            val inMeters = metaData.getString(DEFAULT_SIZE_UNIT_KEY) == "meters"
            val toDp = { side: Float -> if (inMeters) Dp(side / metersPerDp) else Dp(side) }
            ContainerHalfSize(
                width = toDp(sides[0]) / 2,
                height = toDp(sides[1]) / 2,
                depth = toDp(sides[2]) / 2,
            )
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read the container size from the manifest; using the fallback", e)
        null
    }

private const val DEFAULT_SIZE_KEY = "pico.spatial.windowcontainer.defaultsize"
private const val DEFAULT_SIZE_UNIT_KEY = "pico.spatial.windowcontainer.defaultsize.unit"

/** Only if the manifest cannot be read: the size the boards were first laid out for. */
private val FALLBACK_CONTAINER_HALF_SIZE = ContainerHalfSize(1100.dp, 700.dp, 450.dp)

private const val TAG = "ContainerSize"

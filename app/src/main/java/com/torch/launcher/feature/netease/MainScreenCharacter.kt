package com.torch.launcher.feature.netease

import androidx.compose.ui.res.stringResource
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

class CharacterActions {
    var running by mutableStateOf(false)
    var squatting by mutableStateOf(false)
    var waving by mutableStateOf(false)
    var jumpTick by mutableIntStateOf(0)
    var spinTick by mutableIntStateOf(0)

    fun jump() { jumpTick++ }
    fun spin() { spinTick++ }
    fun toggleRun() { running = !running }
    fun toggleSquat() { squatting = !squatting }
    fun toggleWave() { waving = !waving }
    fun resetPose() { running = false; squatting = false; waving = false }
}

@Composable
fun MainScreenCharacter(
    modifier: Modifier = Modifier,
    actions: CharacterActions = remember { CharacterActions() },
    skinRes: Int = R.drawable.nt_steve_skin,
    capeRes: Int? = null,
    showActionBar: Boolean = true,
    onCharacterClick: (() -> Unit)? = null,
    skinPath: String? = null,
) {
    val context = LocalContext.current

    val skin = remember(skinRes, skinPath) {
        val fromFile = skinPath?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
        if (fromFile != null) prepareSkinBitmap(fromFile) else prepareSkin(context.resources, skinRes)
    }
    val cape = remember(capeRes) { capeRes?.let { BitmapFactory.decodeResource(context.resources, it) } }
    val running = actions.running
    val squatting = actions.squatting
    val waving = actions.waving
    val jump = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val transition = rememberInfiniteTransition(label = "neteaseChar")
    val idlePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "idlePhase",
    )
    val runPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(540, easing = LinearEasing), RepeatMode.Restart),
        label = "runPhase",
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase",
    )

    fun startJump() {
        if (jump.value == 0f) {
            scope.launch {
                jump.snapTo(0f)
                jump.animateTo(1f, tween(620, easing = LinearEasing))
                jump.snapTo(0f)
            }
        }
    }

    fun startSpin() {
        if (spin.value == 0f && jump.value == 0f) {
            scope.launch {
                spin.snapTo(0f)
                spin.animateTo(1f, tween(760, easing = LinearEasing))
                spin.snapTo(0f)
            }
        }
    }

    LaunchedEffect(actions.jumpTick) {
        if (actions.jumpTick > 0) startJump()
    }
    LaunchedEffect(actions.spinTick) {
        if (actions.spinTick > 0) startSpin()
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { if (onCharacterClick != null) onCharacterClick() else startJump() },
        ) {
            drawSteve3D(skin, cape, idlePhase, runPhase, wavePhase, running, squatting, jump.value, waving, spin.value)
        }

        if (showActionBar) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ActionBtn(stringResource(R.string.nt_interact_jump)) { startJump() }
                ActionBtn(if (waving) stringResource(R.string.nt_interact_wave_stop) else stringResource(R.string.nt_interact_wave)) { actions.toggleWave() }
                ActionBtn(stringResource(R.string.nt_interact_spin)) { startSpin() }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ActionBtn(if (running) stringResource(R.string.nt_interact_run_stop) else stringResource(R.string.nt_interact_run)) { actions.toggleRun() }
                ActionBtn(if (squatting) stringResource(R.string.nt_interact_squat_stop) else stringResource(R.string.nt_interact_squat)) { actions.toggleSquat() }
            }
        }
    }
}

private fun prepareSkin(res: Resources, resId: Int): Bitmap =
    prepareSkinBitmap(BitmapFactory.decodeResource(res, resId))

private fun prepareSkinBitmap(raw: Bitmap): Bitmap {
    if (raw.width != 64 || raw.height != 64) return raw
    if ((raw.getPixel(8, 8) ushr 24) != 0) return raw
    val out = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    val p = Paint()
    fun mv(sx: Int, sy: Int, w: Int, h: Int, dx: Int, dy: Int) {
        c.drawBitmap(raw, Rect(sx, sy, sx + w, sy + h), Rect(dx, dy, dx + w, dy + h), p)
    }
    mv(32, 0, 32, 16, 0, 0)
    mv(16, 32, 24, 16, 16, 16)
    mv(40, 32, 16, 16, 40, 16)
    mv(0, 32, 16, 16, 0, 16)
    mv(48, 48, 16, 16, 32, 48)
    mv(0, 48, 16, 16, 16, 48)
    return out
}

@Composable
private fun ActionBtn(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(Color(0xE61C1C1C), RoundedCornerShape(5.dp))
            .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

private class V3(val x: Float, val y: Float, val z: Float)

private class Face3(
    val p0: V3, val p1: V3, val p2: V3, val p3: V3,
    val nx: Float, val ny: Float, val nz: Float,
    val u: Int, val v: Int, val uw: Int, val vh: Int,
    val tex: Int = 0,
)

private class DrawFace(
    val pts: FloatArray,
    val depth: Float,
    val shading: Int,
    val u: Int, val v: Int, val uw: Int, val vh: Int,
    val tex: Int = 0,
)

private val UV_HEAD = arrayOf(
    intArrayOf(8, 0, 8, 8), intArrayOf(16, 0, 8, 8),
    intArrayOf(0, 8, 8, 8), intArrayOf(8, 8, 8, 8),
    intArrayOf(16, 8, 8, 8), intArrayOf(24, 8, 8, 8),
)
private val UV_BODY = arrayOf(
    intArrayOf(20, 16, 8, 4), intArrayOf(28, 16, 8, 4),
    intArrayOf(16, 20, 4, 12), intArrayOf(20, 20, 8, 12),
    intArrayOf(28, 20, 4, 12), intArrayOf(32, 20, 8, 12),
)
private val UV_ARM_R = arrayOf(
    intArrayOf(44, 16, 4, 4), intArrayOf(48, 16, 4, 4),
    intArrayOf(40, 20, 4, 12), intArrayOf(44, 20, 4, 12),
    intArrayOf(48, 20, 4, 12), intArrayOf(52, 20, 4, 12),
)
private val UV_ARM_L = arrayOf(
    intArrayOf(36, 48, 4, 4), intArrayOf(40, 48, 4, 4),
    intArrayOf(32, 52, 4, 12), intArrayOf(36, 52, 4, 12),
    intArrayOf(40, 52, 4, 12), intArrayOf(44, 52, 4, 12),
)
private val UV_LEG_R = arrayOf(
    intArrayOf(4, 16, 4, 4), intArrayOf(8, 16, 4, 4),
    intArrayOf(0, 20, 4, 12), intArrayOf(4, 20, 4, 12),
    intArrayOf(8, 20, 4, 12), intArrayOf(12, 20, 4, 12),
)
private val UV_LEG_L = arrayOf(
    intArrayOf(20, 48, 4, 4), intArrayOf(24, 48, 4, 4),
    intArrayOf(16, 52, 4, 12), intArrayOf(20, 52, 4, 12),
    intArrayOf(24, 52, 4, 12), intArrayOf(28, 52, 4, 12),
)

private fun boxFaces(
    x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float,
    uv: Array<IntArray>,
    pivot: V3? = null,
    rotDeg: Float = 0f,
    yawPivot: V3? = null,
    yawDeg: Float = 0f,
): List<Face3> {
    val a = Math.toRadians(rotDeg.toDouble())
    val c = cos(a).toFloat()
    val s = sin(a).toFloat()
    val rotating = pivot != null && rotDeg != 0f
    val ay = Math.toRadians(yawDeg.toDouble())
    val cyv = cos(ay).toFloat()
    val syv = sin(ay).toFloat()
    val yawRotating = yawPivot != null && yawDeg != 0f

    fun tf(p: V3): V3 {
        var r = p
        if (yawRotating) {
            val px = r.x - yawPivot.x
            val pz = r.z - yawPivot.z
            r = V3(yawPivot.x + px * cyv + pz * syv, r.y, yawPivot.z - px * syv + pz * cyv)
        }
        if (rotating) {
            val py = r.y - pivot.y
            val pz = r.z - pivot.z
            r = V3(r.x, pivot.y + py * c - pz * s, pivot.z + py * s + pz * c)
        }
        return r
    }

    fun face(pa: V3, pb: V3, pc: V3, pd: V3, nx: Float, ny: Float, nz: Float, r: IntArray): Face3 {
        var rnx = nx
        var rny = ny
        var rnz = nz
        if (yawRotating) {
            val tx = rnx * cyv + rnz * syv
            val tz = -rnx * syv + rnz * cyv
            rnx = tx; rnz = tz
        }
        if (rotating) {
            val ty = rny * c - rnz * s
            val tz = rny * s + rnz * c
            rny = ty; rnz = tz
        }
        return Face3(tf(pa), tf(pb), tf(pc), tf(pd), rnx, rny, rnz, r[0], r[1], r[2], r[3])
    }

    val top = uv[0]; val bottom = uv[1]; val right = uv[2]
    val front = uv[3]; val left = uv[4]; val back = uv[5]

    return listOf(
        face(V3(x0, y1, z1), V3(x1, y1, z1), V3(x1, y0, z1), V3(x0, y0, z1), 0f, 0f, 1f, front),
        face(V3(x1, y1, z0), V3(x0, y1, z0), V3(x0, y0, z0), V3(x1, y0, z0), 0f, 0f, -1f, back),
        face(V3(x1, y1, z1), V3(x1, y1, z0), V3(x1, y0, z0), V3(x1, y0, z1), 1f, 0f, 0f, left),
        face(V3(x0, y1, z0), V3(x0, y1, z1), V3(x0, y0, z1), V3(x0, y0, z0), -1f, 0f, 0f, right),
        face(V3(x0, y1, z0), V3(x1, y1, z0), V3(x1, y1, z1), V3(x0, y1, z1), 0f, 1f, 0f, top),
        face(V3(x0, y0, z1), V3(x1, y0, z1), V3(x1, y0, z0), V3(x0, y0, z0), 0f, -1f, 0f, bottom),
    )
}

private fun DrawScope.drawSteve3D(
    tex: Bitmap,
    cape: Bitmap?,
    idlePhase: Float,
    runPhase: Float,
    wavePhase: Float,
    running: Boolean,
    squatting: Boolean,
    jumpProgress: Float,
    waving: Boolean,
    spinProgress: Float,
) {

    val s = min(size.width / 24f, size.height / 36f)
    val cx = size.width / 2f
    val cy = size.height / 2f

    val air = if (jumpProgress > 0.001f && jumpProgress < 0.999f) sin(jumpProgress * PI).toFloat() else 0f
    val lift = air * 5.5f

    val idle = !running && !squatting && air <= 0.001f
    val breath = if (idle) sin(idlePhase * 2f) else 0f
    val bodyBob = breath * 0.22f
    val swayX = if (idle) sin(idlePhase + 0.7f) * 0.45f else 0f
    val headYaw = if (idle) sin(idlePhase) * 11f else 0f
    val headPitch = if (idle) sin(idlePhase * 2f + 0.8f) * 3.5f else 0f

    drawOval(
        color = Color(0x66000000),
        topLeft = Offset(cx - 4.4f * s + swayX * s, cy + 15.2f * s),
        size = Size(8.8f * s, 2f * s),
    )

    val run = if (running) sin(runPhase) else 0f
    val idleArm = if (running || squatting) 0f else sin(idlePhase + 1f) * 3f
    val legR = run * 34f - air * 12f
    val legL = -run * 34f - air * 12f
    val waveArm = if (waving) -148f + sin(wavePhase) * 16f else null
    val armR = waveArm ?: (-run * 30f - air * 26f + idleArm)
    val armL = run * 30f - air * 26f - idleArm

    val drop = if (squatting) -4f else 0f
    val legH = 12f + drop
    val up = drop

    val faces = ArrayList<Face3>(36)
    faces += boxFaces(-4f, 0f, 0f, legH, -2f, 2f, UV_LEG_R, V3(-2f, legH, 0f), legR)
    faces += boxFaces(0f, 4f, 0f, legH, -2f, 2f, UV_LEG_L, V3(2f, legH, 0f), legL)
    faces += boxFaces(-4f, 4f, 12f + up + bodyBob, 24f + up + bodyBob, -2f, 2f, UV_BODY)
    faces += boxFaces(
        -8f,
        -4f,
        12f + up + bodyBob,
        24f + up + bodyBob,
        -2f,
        2f,
        UV_ARM_R,
        V3(-6f, 22f + up + bodyBob, 0f),
        armR,
    )
    faces += boxFaces(
        4f,
        8f,
        12f + up + bodyBob,
        24f + up + bodyBob,
        -2f,
        2f,
        UV_ARM_L,
        V3(6f, 22f + up + bodyBob, 0f),
        armL,
    )
    val neck = V3(0f, 24f + up + bodyBob, 0f)
    faces += boxFaces(-4f, 4f, 24f + up + bodyBob, 32f + up + bodyBob, -4f, 4f, UV_HEAD, neck, headPitch, neck, headYaw)

    if (cape != null) {
        val cz = -2.85f
        val ct = 24f + up + bodyBob
        val cb = 8f + up + bodyBob
        faces += Face3(V3(5f, ct, cz), V3(-5f, ct, cz), V3(-5f, cb, cz), V3(5f, cb, cz), 0f, 0f, -1f, 1, 1, 10, 16, 1)
        faces += Face3(
            V3(-5f, ct, cz + 0.05f),
            V3(5f, ct, cz + 0.05f),
            V3(5f, cb, cz + 0.05f),
            V3(-5f, cb, cz + 0.05f),
            0f,
            0f,
            1f,
            12,
            1,
            10,
            16,
            1,
        )
    }

    val baseYaw = -24f + if (running) 0f else sin(idlePhase) * 4f
    val yaw = Math.toRadians((baseYaw + spinProgress * 360f).toDouble())
    val pitch = Math.toRadians(8.0)
    val cyw = cos(yaw).toFloat()
    val syw = sin(yaw).toFloat()
    val cp = cos(pitch).toFloat()
    val sp = sin(pitch).toFloat()

    val lx = -0.35f
    val ly = 0.65f
    val lz = 0.68f
    val ll = sqrt(lx * lx + ly * ly + lz * lz)

    val out = ArrayList<DrawFace>(faces.size)
    for (f in faces) {

        val nx1 = f.nx * cyw + f.nz * syw
        val nz1 = -f.nx * syw + f.nz * cyw
        val ny2 = f.ny * cp - nz1 * sp
        val nz2 = f.ny * sp + nz1 * cp
        if (nz2 <= 0.0001f) continue

        val pts = FloatArray(8)
        var depth = 0f
        for (i in 0..3) {
            val p = when (i) {
                0 -> f.p0
                1 -> f.p1
                2 -> f.p2
                else -> f.p3
            }
            val py = p.y - 16f + lift
            val x1 = p.x * cyw + p.z * syw
            val z1 = -p.x * syw + p.z * cyw
            val y2 = py * cp - z1 * sp
            val z2 = py * sp + z1 * cp
            pts[i * 2] = cx + (x1 + swayX) * s
            pts[i * 2 + 1] = cy - y2 * s
            depth += z2
        }
        depth *= 0.25f

        val dot = (nx1 * lx + ny2 * ly + nz2 * lz) / ll
        val bright = 0.60f + 0.40f * max(0f, dot)
        val shading = ((1f - bright) * 255f * 0.9f).toInt().coerceIn(0, 140)

        out += DrawFace(pts, depth, shading, f.u, f.v, f.uw, f.vh, f.tex)
    }
    out.sortBy { it.depth }

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        val matrix = Matrix()
        val bmpPaint = Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }
        val shadePaint = Paint().apply { isAntiAlias = true }
        val path = Path()
        // 正交投影下每个立方体面都是平行四边形，取 3 个顶点做仿射映射即可（(u,v)、(u+uw,v)、(u,v+vh)）。
        val src = FloatArray(6)
        val dst = FloatArray(6)
        for (d in out) {
            if (d.pts.any { !it.isFinite() }) continue
            path.reset()
            path.moveTo(d.pts[0], d.pts[1])
            path.lineTo(d.pts[2], d.pts[3])
            path.lineTo(d.pts[4], d.pts[5])
            path.lineTo(d.pts[6], d.pts[7])
            path.close()
            src[0] = d.u.toFloat(); src[1] = d.v.toFloat()
            src[2] = (d.u + d.uw).toFloat(); src[3] = d.v.toFloat()
            src[4] = d.u.toFloat(); src[5] = (d.v + d.vh).toFloat()
            dst[0] = d.pts[0]; dst[1] = d.pts[1]
            dst[2] = d.pts[2]; dst[3] = d.pts[3]
            dst[4] = d.pts[6]; dst[5] = d.pts[7]
            matrix.reset()
            if (!matrix.setPolyToPoly(src, 0, dst, 0, 3)) continue
            val bmp = if (d.tex == 1 && cape != null) cape else tex
            // drawBitmap(bitmap, matrix, paint) 会画出整张 64×64 图集，必须先把范围裁到当前面，
            // 否则其余 UV 区域会跟着矩阵铺满整块画布（史蒂夫变成一堵贴图墙）。
            val save = nc.save()
            nc.clipPath(path)
            nc.concat(matrix)
            nc.drawBitmap(bmp, 0f, 0f, bmpPaint)
            nc.restoreToCount(save)
            if (d.shading > 4) {
                shadePaint.color = android.graphics.Color.argb(d.shading, 0, 0, 0)
                nc.drawPath(path, shadePaint)
            }
        }
    }
}

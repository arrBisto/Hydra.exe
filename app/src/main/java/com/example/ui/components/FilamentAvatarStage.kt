package com.example.ui.components

import android.content.Context
import android.graphics.PixelFormat
import android.net.Uri
import android.view.Choreographer
import android.view.SurfaceView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentMagenta
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.TextSecondary
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private val LIP_MORPH_TOKENS = listOf(
    "mouth_open", "mouthopen", "jawopen", "jaw_open", "viseme_aa", "vrc.v_aa",
    "fcl_mth_a", "mth_a", "aa", "ah", "oh", "fcl_mth_o", "mouth"
)

private val BLINK_MORPH_TOKENS = listOf(
    "blink", "fcl_eye_close", "eye_close", "eyes_closed", "eyeblink"
)

@Composable
fun FilamentAvatarStage(
    modelUri: Uri?,
    modelName: String,
    isSpeaking: Boolean,
    isListening: Boolean,
    lipLevel: Float,
    toneName: String,
    onLoadStarted: () -> Unit,
    onLoadFinished: (String?) -> Unit,
    modifier: Modifier = Modifier,
    fallbackStyle: String = "Portrait",
    onFallbackStyleChanged: (String) -> Unit = {},
    scanlinesEnabled: Boolean = true,
    lipSyncIntensity: Float = 1.0f,
    breathingEnabled: Boolean = true,
    eyeGlowEnabled: Boolean = true,
    showEqualizer: Boolean = true,
    reduceMotion: Boolean = false
) {
    val context = LocalContext.current
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var orbitYaw by remember { mutableFloatStateOf(0f) }
    var orbitPanY by remember { mutableFloatStateOf(0f) }
    var fallbackZoom by remember { mutableFloatStateOf(1.0f) }
    var fallbackPanX by remember { mutableFloatStateOf(0f) }
    var fallbackPanY by remember { mutableFloatStateOf(0f) }
    var renderError by remember(modelUri) { mutableStateOf<String?>(null) }
    var modelReady by remember(modelUri) { mutableStateOf(false) }
    val useFullBodyFallback = fallbackStyle.equals("Full Body", ignoreCase = true)

    val loadedBytesState = remember(modelUri) { mutableStateOf<ByteBuffer?>(null) }

    LaunchedEffect(modelUri) {
        modelReady = false
        renderError = null
        loadedBytesState.value = null
        if (modelUri == null) return@LaunchedEffect

        onLoadStarted()
        try {
            val buffer = withContext(Dispatchers.IO) {
                readUriToDirectBuffer(context, modelUri)
            }
            if (buffer == null || buffer.capacity() == 0) {
                val msg = "Selected 3D model could not be read or is empty."
                renderError = msg
                onLoadFinished(msg)
            } else {
                loadedBytesState.value = buffer
            }
        } catch (t: Throwable) {
            val msg = "Failed to open 3D model: ${t.localizedMessage ?: t::class.java.simpleName}"
            renderError = msg
            onLoadFinished(msg)
        }
    }

    val modelBuffer = loadedBytesState.value

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF060912), Color(0xFF030408), OledBlack)
                )
            )
            .border(1.dp, if (isSpeaking) AccentMagenta.copy(alpha = 0.7f) else OledBorder, RoundedCornerShape(18.dp))
            .pointerInput(modelReady) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (modelReady) {
                        zoomScale = (zoomScale * zoom).coerceIn(0.45f, 3.0f)
                        orbitYaw += pan.x * 0.008f
                        orbitPanY = (orbitPanY + pan.y * 0.002f).coerceIn(-1.2f, 1.2f)
                    } else {
                        val nextZoom = (fallbackZoom * zoom).coerceIn(1.0f, 3.2f)
                        fallbackZoom = nextZoom
                        if (nextZoom > 1.02f) {
                            val maxPan = (nextZoom - 1f) * 320f
                            fallbackPanX = (fallbackPanX + pan.x).coerceIn(-maxPan, maxPan)
                            fallbackPanY = (fallbackPanY + pan.y).coerceIn(-maxPan, maxPan)
                        } else {
                            fallbackPanX = 0f
                            fallbackPanY = 0f
                        }
                    }
                }
            }
    ) {
        if (modelUri != null && modelBuffer != null && renderError == null) {
            FilamentSurfaceViewport(
                modelBuffer = modelBuffer,
                zoomScale = zoomScale,
                orbitYaw = orbitYaw,
                orbitPanY = orbitPanY,
                isSpeaking = isSpeaking,
                lipLevel = lipLevel,
                onReady = {
                    modelReady = true
                    onLoadFinished(null)
                },
                onError = { err ->
                    renderError = err
                    onLoadFinished(err)
                },
                modifier = Modifier.fillMaxSize()
            )
            if (!modelReady) {
                HologramAvatarCanvas(
                    isSpeaking = isSpeaking,
                    isListening = isListening,
                    lipLevel = lipLevel,
                    toneName = toneName,
                    label = "Loading $modelName...",
                    useFullBody = useFullBodyFallback,
                    fallbackZoom = fallbackZoom,
                    fallbackPanX = fallbackPanX,
                    fallbackPanY = fallbackPanY,
                    scanlinesEnabled = scanlinesEnabled,
                    lipSyncIntensity = lipSyncIntensity,
                    breathingEnabled = breathingEnabled,
                    eyeGlowEnabled = eyeGlowEnabled,
                    showEqualizer = showEqualizer,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            HologramAvatarCanvas(
                isSpeaking = isSpeaking,
                isListening = isListening,
                lipLevel = lipLevel,
                toneName = toneName,
                label = when {
                    renderError != null -> "Hologram Fallback • ${renderError?.take(48)}"
                    modelUri == null -> "Pick a 3D folder or .glb / .vrm file"
                    else -> "Preparing $modelName..."
                },
                useFullBody = useFullBodyFallback,
                fallbackZoom = fallbackZoom,
                fallbackPanX = fallbackPanX,
                fallbackPanY = fallbackPanY,
                scanlinesEnabled = scanlinesEnabled,
                lipSyncIntensity = lipSyncIntensity,
                breathingEnabled = breathingEnabled,
                eyeGlowEnabled = eyeGlowEnabled,
                showEqualizer = showEqualizer,
                reduceMotion = reduceMotion,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Minimal corner status pill
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(OledBlack.copy(alpha = 0.72f))
                .border(
                    1.dp,
                    when {
                        isSpeaking -> AccentMagenta.copy(alpha = 0.75f)
                        isListening -> AccentEmerald.copy(alpha = 0.75f)
                        else -> AccentCyan.copy(alpha = 0.45f)
                    },
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = when {
                    isSpeaking -> "SPEAKING • LIP-SYNC"
                    isListening -> "LISTENING"
                    modelReady -> "3D LIVE • ${modelName.take(18)}"
                    else -> "HOLOGRAM STAGE"
                },
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = when {
                    isSpeaking -> AccentMagenta
                    isListening -> AccentEmerald
                    else -> AccentCyan
                }
            )
        }

        // Portrait / Full Body toggle + Reset View chip when displaying the character hologram fallback
        if (!modelReady) {
            val activeAccent = when {
                isSpeaking -> AccentMagenta
                isListening -> AccentEmerald
                else -> AccentCyan
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OledBlack.copy(alpha = 0.76f))
                        .border(1.dp, activeAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) {
                            val next = if (useFullBodyFallback) "Portrait" else "Full Body"
                            fallbackZoom = 1f
                            fallbackPanX = 0f
                            fallbackPanY = 0f
                            onFallbackStyleChanged(next)
                        }
                        .testTag("avatar_fallback_view_toggle")
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Portrait",
                        fontFamily = JetBrainsMono,
                        fontWeight = if (!useFullBodyFallback) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 9.sp,
                        color = if (!useFullBodyFallback) activeAccent else TextSecondary.copy(alpha = 0.65f)
                    )
                    Text(
                        text = "/",
                        fontFamily = JetBrainsMono,
                        fontSize = 9.sp,
                        color = TextSecondary.copy(alpha = 0.4f)
                    )
                    Text(
                        text = "Full Body",
                        fontFamily = JetBrainsMono,
                        fontWeight = if (useFullBodyFallback) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 9.sp,
                        color = if (useFullBodyFallback) activeAccent else TextSecondary.copy(alpha = 0.65f)
                    )
                }

                if (fallbackZoom > 1.04f || abs(fallbackPanX) > 4f || abs(fallbackPanY) > 4f) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(OledBlack.copy(alpha = 0.78f))
                            .border(1.dp, activeAccent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                fallbackZoom = 1f
                                fallbackPanX = 0f
                                fallbackPanY = 0f
                            }
                            .testTag("avatar_reset_view_chip")
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Reset View",
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            color = activeAccent
                        )
                    }
                }
            }
        }

        if (modelReady) {
            Text(
                text = "Drag to orbit • Pinch to zoom",
                fontFamily = JetBrainsMono,
                fontSize = 9.sp,
                color = TextSecondary.copy(alpha = 0.75f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun FilamentSurfaceViewport(
    modelBuffer: ByteBuffer,
    zoomScale: Float,
    orbitYaw: Float,
    orbitPanY: Float,
    isSpeaking: Boolean,
    lipLevel: Float,
    onReady: () -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestYaw by rememberUpdatedState(orbitYaw)
    val latestPanY by rememberUpdatedState(orbitPanY)
    val latestSpeaking by rememberUpdatedState(isSpeaking)
    val latestLip by rememberUpdatedState(lipLevel)
    val latestOnReady by rememberUpdatedState(onReady)
    val latestOnError by rememberUpdatedState(onError)

    var holderRef by remember { mutableStateOf<FilamentViewportHolder?>(null) }

    DisposableEffect(modelBuffer) {
        onDispose {
            holderRef?.destroy()
            holderRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceView(ctx).apply {
                holder.setFormat(PixelFormat.TRANSLUCENT)
                try {
                    val holder = FilamentViewportHolder(
                        surfaceView = this,
                        modelBuffer = modelBuffer,
                        zoomProvider = { latestZoom },
                        yawProvider = { latestYaw },
                        panYProvider = { latestPanY },
                        speakingProvider = { latestSpeaking },
                        lipProvider = { latestLip },
                        onReady = { latestOnReady() },
                        onError = { latestOnError(it) }
                    )
                    holderRef = holder
                    holder.start()
                } catch (t: Throwable) {
                    latestOnError("Filament unavailable on this GPU: ${t.localizedMessage ?: t::class.java.simpleName}")
                }
            }
        }
    )
}

private class FilamentViewportHolder(
    private val surfaceView: SurfaceView,
    private val modelBuffer: ByteBuffer,
    private val zoomProvider: () -> Float,
    private val yawProvider: () -> Float,
    private val panYProvider: () -> Float,
    private val speakingProvider: () -> Boolean,
    private val lipProvider: () -> Float,
    private val onReady: () -> Unit,
    private val onError: (String) -> Unit
) {
    private val choreographer = Choreographer.getInstance()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var cameraEntity: Int = 0
    private var lightEntity: Int = 0
    private var swapChain: SwapChain? = null
    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null
    private var asset: FilamentAsset? = null
    private var baseCenter = FloatArray(3)
    private var baseDistance = 2.5f
    private var modelHeight = 1.6f
    private var destroyed = false
    private val startNs = System.nanoTime()

    private var morphTargetEntities: List<Triple<Int, Int, IntArray>> = emptyList()
    private var blinkTargetEntities: List<Triple<Int, Int, IntArray>> = emptyList()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (destroyed) return
            choreographer.postFrameCallback(this)
            renderFrame(frameTimeNanos)
        }
    }

    fun start() {
        try {
            val eng = Engine.create()
            engine = eng
            val ren = eng.createRenderer().apply {
                clearOptions = Renderer.ClearOptions().apply {
                    clear = true
                    clearColor = floatArrayOf(0.015f, 0.02f, 0.045f, 1.0f)
                }
            }
            renderer = ren
            val scn = eng.createScene()
            scene = scn
            val v = eng.createView()
            view = v

            val camEnt = EntityManager.get().create()
            cameraEntity = camEnt
            val cam = eng.createCamera(camEnt)
            camera = cam
            v.scene = scn
            v.camera = cam

            // Key light so glTF/VRM rigs pop sharply on OLED black
            val keyLight = EntityManager.get().create()
            lightEntity = keyLight
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 0.98f, 0.96f)
                .intensity(95_000f)
                .direction(-0.4f, -0.8f, -0.6f)
                .castShadows(false)
                .build(eng, keyLight)
            scn.addEntity(keyLight)

            val matProvider = UbershaderProvider(eng)
            materialProvider = matProvider
            val loader = AssetLoader(eng, matProvider, EntityManager.get())
            assetLoader = loader
            val resLoader = ResourceLoader(eng)
            resourceLoader = resLoader

            modelBuffer.rewind()
            val loaded = loader.createAsset(modelBuffer)
                ?: throw IllegalStateException("Unsupported or corrupt glTF/GLB/VRM binary.")
            asset = loaded
            resLoader.loadResources(loaded)
            loaded.releaseSourceData()
            scn.addEntities(loaded.entities)

            val box = loaded.boundingBox
            baseCenter = box.center.copyOf()
            val half = box.halfExtent
            modelHeight = max(half[1] * 2f, 0.4f)
            val maxExtent = max(half[0], max(half[1], half[2])).coerceAtLeast(0.25f)
            baseDistance = maxExtent * 3.1f

            // Cache morph targets for real-time lip-sync & blinking
            val renderableMgr = eng.renderableManager
            val lipList = mutableListOf<Triple<Int, Int, IntArray>>()
            val blinkList = mutableListOf<Triple<Int, Int, IntArray>>()
            loaded.entities.forEach { entity ->
                if (renderableMgr.hasComponent(entity)) {
                    val names = runCatching { loaded.getMorphTargetNames(entity) }.getOrNull().orEmpty()
                    val count = names.size
                    if (count > 0) {
                        val lipIdx = mutableListOf<Int>()
                        val blinkIdx = mutableListOf<Int>()
                        names.forEachIndexed { idx, rawName ->
                            val lower = rawName.lowercase(Locale.US)
                            if (LIP_MORPH_TOKENS.any { lower.contains(it) }) lipIdx.add(idx)
                            if (BLINK_MORPH_TOKENS.any { lower.contains(it) }) blinkIdx.add(idx)
                        }
                        if (lipIdx.isNotEmpty()) lipList.add(Triple(entity, count, lipIdx.toIntArray()))
                        if (blinkIdx.isNotEmpty()) blinkList.add(Triple(entity, count, blinkIdx.toIntArray()))
                    }
                }
            }
            morphTargetEntities = lipList
            blinkTargetEntities = blinkList

            uiHelper.renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: android.view.Surface) {
                    swapChain?.let { eng.destroySwapChain(it) }
                    swapChain = eng.createSwapChain(surface)
                }

                override fun onDetachedFromSurface() {
                    swapChain?.let { eng.destroySwapChain(it) }
                    swapChain = null
                }

                override fun onResized(width: Int, height: Int) {
                    v.viewport = Viewport(0, 0, width, height)
                    val aspect = width.toDouble() / height.coerceAtLeast(1).toDouble()
                    cam.setProjection(42.0, aspect, 0.05, 50.0, Camera.Fov.VERTICAL)
                }
            }
            uiHelper.attachTo(surfaceView)
            choreographer.postFrameCallback(frameCallback)
            onReady()
        } catch (t: Throwable) {
            onError("3D load failed: ${t.localizedMessage ?: t::class.java.simpleName}")
            destroy()
        }
    }

    private fun renderFrame(frameTimeNanos: Long) {
        val eng = engine ?: return
        val ren = renderer ?: return
        val v = view ?: return
        val cam = camera ?: return
        val sc = swapChain ?: return

        val elapsedSec = ((frameTimeNanos - startNs) / 1_000_000_000.0).toFloat()
        val speaking = speakingProvider()
        val rawLip = lipProvider()

        // Smooth camera orbit + breathing bob
        val yaw = yawProvider() + sin(elapsedSec * 0.35f) * 0.08f
        val dist = (baseDistance / zoomProvider()).coerceIn(0.4f, 12.0f)
        val targetY = baseCenter[1] + modelHeight * 0.12f - panYProvider() * modelHeight * 0.5f
        val eyeX = baseCenter[0] + sin(yaw) * dist
        val eyeZ = baseCenter[2] + cos(yaw) * dist
        val eyeY = targetY + sin(elapsedSec * 1.1f) * 0.015f
        cam.lookAt(
            eyeX.toDouble(), eyeY.toDouble(), eyeZ.toDouble(),
            baseCenter[0].toDouble(), targetY.toDouble(), baseCenter[2].toDouble(),
            0.0, 1.0, 0.0
        )

        // Drive morph-target lip-sync & gentle blink cycle
        val loadedAsset = asset
        if (loadedAsset != null) {
            val syllableWave = if (speaking) {
                val flutter = (0.5f + 0.5f * sin(elapsedSec * 17f)) * (0.4f + 0.6f * rawLip)
                flutter.coerceIn(0f, 1f)
            } else {
                0f
            }
            val blinkPhase = elapsedSec % 4.2f
            val blinkWeight = if (blinkPhase in 4.0f..4.16f) 1f else 0f

            val rm = eng.renderableManager
            morphTargetEntities.forEach { (entity, count, indices) ->
                val inst = rm.getInstance(entity)
                if (inst != 0 && count > 0) {
                    val weights = FloatArray(count)
                    indices.forEach { i -> if (i in weights.indices) weights[i] = syllableWave }
                    rm.setMorphWeights(inst, weights, 0)
                }
            }
            blinkTargetEntities.forEach { (entity, count, indices) ->
                val inst = rm.getInstance(entity)
                if (inst != 0 && count > 0) {
                    val weights = FloatArray(count)
                    indices.forEach { i -> if (i in weights.indices) weights[i] = blinkWeight }
                    rm.setMorphWeights(inst, weights, 0)
                }
            }
            // Subtle head/body nodding transform while speaking
            val rootInst = eng.transformManager.getInstance(loadedAsset.root)
            if (rootInst != 0) {
                val scaleY = if (speaking) 1f + syllableWave * 0.012f else 1f + sin(elapsedSec * 1.6f) * 0.005f
                val mat = floatArrayOf(
                    1f, 0f, 0f, 0f,
                    0f, scaleY, 0f, 0f,
                    0f, 0f, 1f, 0f,
                    0f, 0f, 0f, 1f
                )
                eng.transformManager.setTransform(rootInst, mat)
            }
        }

        if (ren.beginFrame(sc, frameTimeNanos)) {
            ren.render(v)
            ren.endFrame()
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        choreographer.removeFrameCallback(frameCallback)
        runCatching { uiHelper.detach() }
        val eng = engine
        if (eng != null) {
            runCatching { asset?.let { assetLoader?.destroyAsset(it) } }
            runCatching { resourceLoader?.destroy() }
            runCatching { assetLoader?.destroy() }
            runCatching { materialProvider?.destroyMaterials() }
            runCatching { materialProvider?.destroy() }
            runCatching { swapChain?.let { eng.destroySwapChain(it) } }
            runCatching { view?.let { eng.destroyView(it) } }
            runCatching { scene?.let { eng.destroyScene(it) } }
            runCatching { renderer?.let { eng.destroyRenderer(it) } }
            if (cameraEntity != 0) runCatching { eng.destroyCameraComponent(cameraEntity); EntityManager.get().destroy(cameraEntity) }
            if (lightEntity != 0) runCatching { eng.destroyEntity(lightEntity); EntityManager.get().destroy(lightEntity) }
            runCatching { eng.destroy() }
        }
        asset = null
        engine = null
        swapChain = null
    }
}

private fun readUriToDirectBuffer(context: Context, uri: Uri): ByteBuffer? {
    val maxBytes = 48 * 1024 * 1024 // Safety cap (48 MB) for mobile GPU RAM
    return context.contentResolver.openInputStream(uri)?.use { stream ->
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(chunk)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalStateException("3D file exceeds 48 MB mobile viewport safety limit.")
            out.write(chunk, 0, read)
        }
        val bytes = out.toByteArray()
        ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            rewind()
        }
    }
}

private data class AvatarRigCoords(
    val resId: Int,
    val aspectRatio: Float,
    val mouthCenterX: Float,
    val mouthCenterY: Float,
    val mouthWidthNorm: Float,
    val mouthAngleDeg: Float,
    val eyeCenterX: Float,
    val eyeCenterY: Float,
    val eyeRadiusNorm: Float
)

private val PORTRAIT_RIG = AvatarRigCoords(
    resId = R.drawable.avatar_fallback_portrait,
    aspectRatio = 1.0f,
    mouthCenterX = 0.490f,
    mouthCenterY = 0.481f,
    mouthWidthNorm = 0.086f,
    mouthAngleDeg = -7f,
    eyeCenterX = 0.566f,
    eyeCenterY = 0.352f,
    eyeRadiusNorm = 0.048f
)

private val FULL_BODY_RIG = AvatarRigCoords(
    resId = R.drawable.avatar_fallback_fullbody,
    aspectRatio = 896f / 1200f,
    mouthCenterX = 0.494f,
    mouthCenterY = 0.165f,
    mouthWidthNorm = 0.029f,
    mouthAngleDeg = -7f,
    eyeCenterX = 0.533f,
    eyeCenterY = 0.146f,
    eyeRadiusNorm = 0.022f
)

@Composable
private fun HologramAvatarCanvas(
    isSpeaking: Boolean,
    isListening: Boolean,
    lipLevel: Float,
    toneName: String,
    label: String,
    useFullBody: Boolean,
    fallbackZoom: Float,
    fallbackPanX: Float,
    fallbackPanY: Float,
    scanlinesEnabled: Boolean,
    lipSyncIntensity: Float,
    breathingEnabled: Boolean,
    eyeGlowEnabled: Boolean,
    showEqualizer: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val rig = if (useFullBody) FULL_BODY_RIG else PORTRAIT_RIG
    val phase = if (reduceMotion && !isSpeaking && !isListening) {
        0f
    } else {
        val inf = rememberInfiniteTransition(label = "holo_avatar")
        val animated by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "holo_phase"
        )
        animated
    }
    val smoothSpeaking by animateFloatAsState(
        targetValue = if (isSpeaking) 1f else 0f,
        animationSpec = tween(durationMillis = if (isSpeaking) 70 else 150),
        label = "holo_speak_gate"
    )
    val smoothLip by animateFloatAsState(
        targetValue = if (isSpeaking) lipLevel.coerceIn(0.08f, 1f) else 0f,
        animationSpec = tween(durationMillis = 75),
        label = "holo_lip_level"
    )
    val accent = when {
        isSpeaking -> AccentMagenta
        isListening -> AccentEmerald
        else -> AccentCyan
    }

    // Cache Path instances across frames to avoid GC churn at 60/120 fps
    val haloPath = remember { Path() }
    val mouthPath = remember { Path() }
    val upperLipLine = remember { Path() }
    val lowerHighlight = remember { Path() }

    // Natural multi-harmonic syllable flutter driven by live TTS/PCM RMS amplitude
    val syllableWave = (
        0.52f +
            0.30f * sin(phase * 7f) +
            0.18f * sin(phase * 13f + 0.8f)
        ).coerceIn(0.14f, 1f)
    val rawOpen = smoothSpeaking * (0.28f + 0.72f * smoothLip) * (0.35f + 0.65f * syllableWave)
    val mouthOpen = (rawOpen * lipSyncIntensity.coerceIn(0.5f, 1.6f)).coerceIn(0f, 1.15f)
    val activeAmp = if (isSpeaking) mouthOpen.coerceAtMost(1f) else if (isListening) 0.16f + 0.08f * sin(phase * 4f) else 0.06f

    Box(modifier = modifier) {
        // Holographic aura, scanlines, and pulsing ring behind the character
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = if (useFullBody) size.height * 0.44f else size.height * 0.46f
            val auraRadius = size.minDimension * 0.46f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.22f + activeAmp * 0.16f),
                        accent.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = Offset(cx, cy)
            )

            drawCircle(
                color = accent.copy(alpha = 0.14f + activeAmp * 0.18f),
                radius = size.minDimension * (0.38f + activeAmp * 0.05f),
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx())
            )

            if (scanlinesEnabled) {
                val step = 16.dp.toPx()
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = accent.copy(alpha = 0.038f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += step
                }
            }
        }

        // Exact ContentScale.Fit geometry box so mouth lip-sync & eye pulse stay pixel-locked even when zoomed/panned
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val containerW = constraints.maxWidth.toFloat()
            val containerH = constraints.maxHeight.toFloat()

            val topPadPx = with(density) { 10.dp.toPx() }
            val availW = containerW
            val availH = (containerH - topPadPx).coerceAtLeast(1f)
            val containerAspect = availW / availH

            val drawW: Float
            val drawH: Float
            if (containerAspect > rig.aspectRatio) {
                drawH = availH
                drawW = drawH * rig.aspectRatio
            } else {
                drawW = availW
                drawH = drawW / rig.aspectRatio
            }
            val offsetX = (containerW - drawW) / 2f
            val offsetY = topPadPx + (availH - drawH)

            val breathEnabled = breathingEnabled && !reduceMotion
            val breathY = if (breathEnabled) with(density) { (sin(phase * 1.4f) * 2.5f).dp.toPx() } else 0f
            val speakPulse = if (reduceMotion) 0f else mouthOpen.coerceAtMost(1f) * 0.014f + (if (breathEnabled) sin(phase * 1.4f) * 0.004f else 0f)
            val totalScale = (1f + speakPulse) * fallbackZoom

            val drawWDp = with(density) { drawW.toDp() }
            val drawHDp = with(density) { drawH.toDp() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .width(drawWDp)
                    .height(drawHDp)
                    .graphicsLayer {
                        translationX = fallbackPanX
                        translationY = breathY + fallbackPanY
                        scaleX = totalScale
                        scaleY = totalScale
                        transformOrigin = TransformOrigin(0.5f, if (fallbackZoom > 1.05f) 0.45f else 1.0f)
                    }
            ) {
                Image(
                    painter = painterResource(id = rig.resId),
                    contentDescription = if (useFullBody) "Full-body holographic avatar" else "Portrait holographic avatar",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                // Pixel-locked live TTS lip-sync mouth & subtle emerald eye pulse
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (eyeGlowEnabled) {
                        val eyeCenter = Offset(size.width * rig.eyeCenterX, size.height * rig.eyeCenterY)
                        val eyeR = size.width * rig.eyeRadiusNorm
                        val eyeAlpha = 0.09f +
                            0.05f * sin(phase * 2.2f) +
                            (if (isSpeaking || isListening) 0.14f else 0f) +
                            mouthOpen.coerceAtMost(1f) * 0.12f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    AccentEmerald.copy(alpha = eyeAlpha.coerceIn(0f, 0.42f)),
                                    AccentEmerald.copy(alpha = (eyeAlpha * 0.35f).coerceIn(0f, 0.16f)),
                                    Color.Transparent
                                ),
                                center = eyeCenter,
                                radius = eyeR
                            ),
                            radius = eyeR,
                            center = eyeCenter
                        )
                    }

                    if (mouthOpen > 0.015f) {
                        val clampedOpen = mouthOpen.coerceAtMost(1.12f)
                        val mouthCenter = Offset(size.width * rig.mouthCenterX, size.height * rig.mouthCenterY)
                        val mWidth = size.width * rig.mouthWidthNorm * (0.94f + clampedOpen * 0.10f)
                        val mHeight = (size.width * rig.mouthWidthNorm * (0.14f + clampedOpen * 0.56f))
                            .coerceAtLeast(1.6f)
                        val halfW = mWidth / 2f
                        val halfH = mHeight / 2f
                        val alpha = (clampedOpen * 1.9f).coerceIn(0f, 0.96f)

                        rotate(degrees = rig.mouthAngleDeg, pivot = mouthCenter) {
                            val cx = mouthCenter.x
                            val cy = mouthCenter.y

                            haloPath.reset()
                            haloPath.moveTo(cx - halfW * 1.08f, cy - halfH * 0.15f)
                            haloPath.quadraticTo(cx, cy - halfH * 0.72f, cx + halfW * 1.08f, cy - halfH * 0.18f)
                            haloPath.cubicTo(
                                cx + halfW * 0.75f, cy + halfH * 1.25f,
                                cx - halfW * 0.75f, cy + halfH * 1.25f,
                                cx - halfW * 1.08f, cy - halfH * 0.15f
                            )
                            haloPath.close()
                            drawPath(
                                path = haloPath,
                                color = Color(0xFFB38686).copy(alpha = alpha * 0.42f)
                            )

                            mouthPath.reset()
                            mouthPath.moveTo(cx - halfW, cy - halfH * 0.16f)
                            mouthPath.quadraticTo(cx, cy - halfH * 0.48f, cx + halfW, cy - halfH * 0.16f)
                            mouthPath.cubicTo(
                                cx + halfW * 0.80f, cy + halfH * 1.08f,
                                cx - halfW * 0.80f, cy + halfH * 1.08f,
                                cx - halfW, cy - halfH * 0.16f
                            )
                            mouthPath.close()

                            drawPath(
                                path = mouthPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF280814).copy(alpha = alpha),
                                        Color(0xFF56152A).copy(alpha = alpha),
                                        Color(0xFF7D253E).copy(alpha = alpha)
                                    ),
                                    startY = cy - halfH * 0.48f,
                                    endY = cy + halfH * 1.08f
                                )
                            )

                            clipPath(mouthPath) {
                                drawRect(
                                    color = Color(0xFFF6ECEC).copy(alpha = alpha * 0.88f),
                                    topLeft = Offset(cx - halfW * 0.85f, cy - halfH * 0.48f),
                                    size = Size(mWidth * 0.85f, mHeight * 0.28f)
                                )
                                drawOval(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFB94D65).copy(alpha = alpha * 0.78f),
                                            Color(0xFF93334B).copy(alpha = alpha * 0.86f)
                                        ),
                                        startY = cy + halfH * 0.18f,
                                        endY = cy + halfH * 1.15f
                                    ),
                                    topLeft = Offset(cx - halfW * 0.68f, cy + halfH * 0.18f),
                                    size = Size(mWidth * 0.68f, mHeight * 0.88f)
                                )
                            }

                            upperLipLine.reset()
                            upperLipLine.moveTo(cx - halfW * 1.02f, cy - halfH * 0.18f)
                            upperLipLine.quadraticTo(cx, cy - halfH * 0.48f, cx + halfW * 1.02f, cy - halfH * 0.18f)
                            drawPath(
                                path = upperLipLine,
                                color = Color(0xFF2B1218).copy(alpha = alpha * 0.82f),
                                style = Stroke(width = (mWidth * 0.032f).coerceIn(0.8f, 2.6f))
                            )

                            lowerHighlight.reset()
                            lowerHighlight.moveTo(cx - halfW * 0.56f, cy + halfH * 0.96f)
                            lowerHighlight.quadraticTo(cx, cy + halfH * 1.24f, cx + halfW * 0.56f, cy + halfH * 0.96f)
                            drawPath(
                                path = lowerHighlight,
                                color = Color(0xFFE8A4AE).copy(alpha = alpha * 0.55f),
                                style = Stroke(width = (mWidth * 0.042f).coerceIn(0.8f, 2.8f))
                            )
                        }
                    }
                }
            }
        }

        // Bottom dark scrim for clean equalizer & label legibility
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OledBlack.copy(alpha = 0.68f),
                            OledBlack.copy(alpha = 0.92f)
                        )
                    )
                )
                .padding(top = 18.dp, bottom = 12.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showEqualizer) {
                Canvas(
                    modifier = Modifier
                        .width(164.dp)
                        .height(22.dp)
                ) {
                    val barCount = 13
                    val barW = 3.dp.toPx()
                    val spacing = size.width / barCount
                    val midY = size.height / 2f
                    for (i in 0 until barCount) {
                        val centerWeight = 1f - (abs(i - barCount / 2f) / (barCount / 2f))
                        val wave = if (isSpeaking || isListening) {
                            (0.28f + 0.72f * abs(sin(phase * 5f + i * 0.7f))) *
                                centerWeight *
                                (0.45f + 0.55f * lipLevel.coerceAtLeast(0.42f))
                        } else {
                            0.16f * centerWeight
                        }
                        val h = (3.dp.toPx() + wave * (size.height - 3.dp.toPx())).coerceAtMost(size.height)
                        val x = spacing * i + (spacing - barW) / 2f
                        drawRoundRect(
                            color = accent.copy(alpha = if (isSpeaking || isListening) 0.88f else 0.45f),
                            topLeft = Offset(x, midY - h / 2f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }

            Text(
                text = "Tone: $toneName",
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                fontFamily = JetBrainsMono,
                fontSize = 9.sp,
                color = TextSecondary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

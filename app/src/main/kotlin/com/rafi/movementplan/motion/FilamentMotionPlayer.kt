package com.rafi.movementplan.motion

import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.graphics.Outline
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.Colors
import com.google.android.filament.Engine
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View as FilamentView
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * One Filament viewport. The screen keeps a single instance and moves its
 * [TextureView] between accordion cards so only one GL context is live.
 * [Filament.init] stays here, not in [android.app.Application], so unit tests
 * that boot the app never load `libfilament-jni`.
 */
class FilamentMotionPlayer(context: android.content.Context) : MotionPlayer {
    private val app = context.applicationContext
    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: FilamentView
    private val camera: Camera
    private val uiHelper: UiHelper
    private var swapChain: SwapChain? = null
    private var host: TextureView? = null
    private var released = false
    private var resumed = false
    private val choreographer = Choreographer.getInstance()
    private val skeleton: SkeletonFile
    private val clock = PlaybackClock()
    private var clip: MotionClip? = null
    private var defaultPreset = CameraPreset.ThreeQuarterFront
    private var azimuth = 35f
    private var elevation = 8f
    private var resetting = false
    private var resetStartNanos = 0L
    private var resetFromAz = 35f
    private var resetFromEl = 8f
    private var resetToAz = 35f
    private var resetToEl = 8f
    private var lookTarget = Vec3(0f, 0.9f, 0f)
    private var bounds = Vec3(0.8f, 1.6f, 0.8f)
    private var viewWidth = 1
    private var viewHeight = 1
    private var lastFrameNanos = 0L
    private var lastEmitMs = 0L
    private var lastCue = ""
    private var wasPlaying = true
    private val gpu = ArrayList<GpuMesh>()
    private val bodyParts = ArrayList<BodyPart>()
    private val chairParts = ArrayList<ChairPart>()
    private var chairShown = false
    private lateinit var bodyMat: MaterialInstance
    private lateinit var workingMat: MaterialInstance
    private lateinit var material: Material

    var onUserOrbit: (() -> Unit)? = null

    private val _state = MutableStateFlow(MotionPlaybackState())
    override val state: StateFlow<MotionPlaybackState> = _state

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (released || !resumed || host == null) return
            choreographer.postFrameCallback(this)
            try {
                draw(frameTimeNanos)
            } catch (error: Exception) {
                Log.e(TAG, "Filament frame failed", error)
                stopFrames()
            }
        }
    }

    init {
        ensureInit()
        engine = Engine.create(Engine.Backend.OPENGL)
        try {
            renderer = engine.createRenderer()
            scene = engine.createScene()
            view = engine.createView()
            val cameraEntity = engine.entityManager.create()
            camera = engine.createCamera(cameraEntity)
            view.scene = scene
            view.camera = camera
            view.blendMode = FilamentView.BlendMode.OPAQUE
            view.antiAliasing = FilamentView.AntiAliasing.FXAA
            view.setShadowingEnabled(true)
            view.setShadowType(FilamentView.ShadowType.PCF)
            view.setPostProcessingEnabled(true)
            val clear = Renderer.ClearOptions()
            clear.clear = true
            clear.clearColor = floatArrayOf(CREAM_R, CREAM_G, CREAM_B, 1f)
            renderer.clearOptions = clear
            scene.skybox = Skybox.Builder().color(CREAM_R, CREAM_G, CREAM_B, 1f).build(engine)
            scene.indirectLight = indirectLight()
            addLights()
            val loaded = loadMaterial()
            material = loaded
            bodyMat = instance(loaded, BODY, 0.82f)
            workingMat = instance(loaded, WORKING, 0.78f)
            val propMat = instance(loaded, PROP, 0.85f)
            val floorMat = instance(loaded, FLOOR, 0.9f)
            val groundMat = instance(loaded, CREAM, 1f)
            val library = MotionLibrary(app)
            skeleton = library.skeleton()
            val capsule = upload(MannequinGeometry.capsule(), halfExtent(1.05f, 1.55f, 1.05f))
            val sphere = upload(MannequinGeometry.sphere(), halfExtent(1f, 1f, 1f))
            val box = upload(MannequinGeometry.box(), halfExtent(0.5f, 0.5f, 0.5f))
            val cylinder = upload(MannequinGeometry.cylinder(), halfExtent(1f, 0.55f, 1f))
            val disc = upload(MannequinGeometry.disc(), halfExtent(1f, 0.02f, 1f))
            val quad = upload(MannequinGeometry.quad(), halfExtent(0.5f, 0.02f, 0.5f))
            buildBody(capsule, sphere)
            buildChair(box, cylinder, propMat)
            val ground = makeEntity(quad, groundMat, cast = false)
            val floor = makeEntity(disc, floorMat, cast = false)
            engine.transformManager.setTransform(
                engine.transformManager.getInstance(ground),
                MotionMath.scale(6f, 1f, 6f),
            )
            engine.transformManager.setTransform(
                engine.transformManager.getInstance(floor),
                MotionMath.mul(MotionMath.translate(Vec3(0f, 0.002f, 0f)), MotionMath.scale(0.75f, 1f, 0.75f)),
            )
            uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
            uiHelper.isOpaque = true
            uiHelper.setRenderCallback(object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    if (released) return
                    swapChain?.let { engine.destroySwapChain(it) }
                    swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                }

                override fun onDetachedFromSurface() {
                    val chain = swapChain ?: return
                    swapChain = null
                    if (!released) {
                        engine.destroySwapChain(chain)
                        engine.flushAndWait()
                    }
                }

                override fun onResized(width: Int, height: Int) {
                    viewWidth = width.coerceAtLeast(1)
                    viewHeight = height.coerceAtLeast(1)
                    view.viewport = Viewport(0, 0, viewWidth, viewHeight)
                    placeCamera()
                }
            })
            camera.setExposure(16f, 1f / 125f, 100f)
            placeCamera()
        } catch (error: Throwable) {
            engine.destroy()
            throw error
        }
    }

    fun attach(texture: TextureView) {
        if (released) return
        if (host === texture) return
        host?.let { detach(it) }
        host = texture
        texture.isOpaque = true
        texture.setOnTouchListener { view, event -> onTouch(view, event) }
        val radius = 16f * texture.resources.displayMetrics.density
        texture.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        texture.clipToOutline = true
        uiHelper.attachTo(texture)
        if (resumed) startFrames()
    }

    fun detach(texture: TextureView) {
        if (host !== texture) return
        texture.setOnTouchListener(null)
        host = null
        stopFrames()
        uiHelper.detach()
    }

    fun onHostPause() {
        wasPlaying = clock.playing
        clock.playing = false
        resumed = false
        stopFrames()
        emit(force = true)
    }

    fun onHostResume() {
        resumed = true
        if (wasPlaying) clock.playing = true
        lastFrameNanos = 0L
        emit(force = true)
        if (host != null) startFrames()
    }

    override fun load(exerciseId: String, file: MotionFile) {
        if (released) return
        val parsed = MotionJson.parseClip(file.json)
        clip = parsed
        clock.timeSec = 0f
        clock.playing = true
        clock.speed = 1f
        wasPlaying = true
        defaultPreset = MotionSampler.presetOf(parsed.cameraDefault)
        val angles = MotionSampler.camera(parsed, MotionSampler.presetKey(defaultPreset))
        azimuth = angles.azimuth
        elevation = angles.elevation
        resetting = false
        applyWorking(parsed.working)
        updateChair(parsed)
        computeBounds(parsed)
        placeCamera()
        updatePose()
        emit(force = true)
    }

    override fun play() {
        clock.playing = true
        wasPlaying = true
        emit(force = true)
    }

    override fun pause() {
        clock.playing = false
        wasPlaying = false
        emit(force = true)
    }

    override fun setSpeed(speed: Float) {
        clock.chooseSpeed(speed)
        emit(force = true)
    }

    override fun scrub(progress: Float) {
        val duration = clip?.duration ?: return
        clock.scrub(progress, duration)
        emit(force = true)
    }

    override fun setCamera(preset: CameraPreset) {
        val current = clip ?: return
        defaultPreset = preset
        val angles = MotionSampler.camera(current, MotionSampler.presetKey(preset))
        azimuth = angles.azimuth
        elevation = angles.elevation
        resetting = false
        placeCamera()
        emit(force = true)
    }

    override fun resetCamera() {
        val current = clip ?: return
        val angles = MotionSampler.camera(current, MotionSampler.presetKey(defaultPreset))
        resetFromAz = azimuth
        resetFromEl = elevation
        resetToAz = angles.azimuth
        resetToEl = angles.elevation
        resetStartNanos = System.nanoTime()
        resetting = true
        emit(force = true)
    }

    override fun orbitBy(deltaAzimuthDeg: Float, deltaElevationDeg: Float) {
        if (deltaAzimuthDeg == 0f && deltaElevationDeg == 0f) return
        resetting = false
        azimuth = wrap(azimuth + deltaAzimuthDeg)
        elevation = (elevation + deltaElevationDeg).coerceIn(-10f, 65f)
        onUserOrbit?.invoke()
    }

    override fun setStyle(style: MannequinStyle) = Unit

    override fun release() {
        if (released) return
        released = true
        stopFrames()
        host?.setOnTouchListener(null)
        host = null
        runCatching { uiHelper.detach() }
        swapChain?.let { runCatching { engine.destroySwapChain(it) } }
        swapChain = null
        runCatching { engine.destroy() }
    }

    private fun draw(frameTimeNanos: Long) {
        if (lastFrameNanos != 0L) {
            val dt = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            val duration = clip?.duration ?: 0f
            val loop = clip?.loop == true
            clock.advance(dt, duration, loop)
        }
        lastFrameNanos = frameTimeNanos
        if (resetting) stepReset()
        updatePose()
        placeCamera()
        emit(force = false)
        val chain = swapChain ?: return
        if (!uiHelper.isReadyToRender) return
        if (renderer.beginFrame(chain, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    private fun stepReset() {
        val u = ((System.nanoTime() - resetStartNanos) / 1_000_000_000f / 0.25f).coerceIn(0f, 1f)
        val eased = MotionMath.ease("inOutSine", u)
        azimuth = lerpAngle(resetFromAz, resetToAz, eased)
        elevation = resetFromEl + (resetToEl - resetFromEl) * eased
        if (u >= 1f) {
            azimuth = resetToAz
            elevation = resetToEl
            resetting = false
        }
    }

    private fun emit(force: Boolean) {
        val current = clip
        val phase = current?.let { MotionSampler.phase(it, clock.timeSec) }
        val cue = phase?.cue ?: ""
        val now = android.os.SystemClock.uptimeMillis()
        if (!force && cue == lastCue && now - lastEmitMs < 66L) return
        lastEmitMs = now
        lastCue = cue
        val duration = current?.duration ?: 1f
        _state.value = MotionPlaybackState(
            exerciseId = current?.id ?: "",
            isPlaying = clock.playing,
            speed = clock.speed,
            progress = if (duration <= 0f) 0f else (clock.timeSec / duration).coerceIn(0f, 1f),
            currentTimeSec = clock.timeSec,
            durationSec = duration,
            phaseCue = cue,
            breath = phase?.breath ?: "breathe",
            phaseKind = phase?.kind ?: "move",
            cameraPreset = defaultPreset,
        )
    }

    private fun updatePose() {
        val current = clip ?: return
        val pose = MotionSampler.pose(skeleton, current, clock.timeSec)
        val belly = MotionSampler.bellyScale(current, clock.timeSec)
        val tm = engine.transformManager
        bodyParts.forEach { part ->
            val world = pose.joints[part.joint] ?: return@forEach
            val joint = MotionMath.jointMatrix(world.rotation, world.position)
            val local = when (part.mode) {
                MODE_HEAD -> {
                    val radii = part.radii ?: Vec3(0.165f, 0.165f, 0.158f)
                    MotionMath.mul(MotionMath.translate(part.from), MotionMath.scale(radii.x, radii.y, radii.z))
                }
                MODE_SPHERE -> MotionMath.scale(part.radius, part.radius, part.radius)
                else -> MotionMath.segmentMatrix(
                    part.from,
                    part.to,
                    part.radius,
                    part.depth,
                    if (part.pulse) belly else 1f,
                )
            }
            val instance = tm.getInstance(part.entity)
            if (instance != 0) tm.setTransform(instance, MotionMath.mul(joint, local))
        }
    }

    private fun placeCamera() {
        val aspect = viewWidth.toDouble() / viewHeight.coerceAtLeast(1).toDouble()
        val margin = clip?.let { MotionSampler.camera(it, MotionSampler.presetKey(defaultPreset)).margin } ?: 0.1f
        val tanHalf = tan(Math.toRadians(17.0))
        val halfY = bounds.y * 0.5 * (1.0 + margin)
        val halfX = max(bounds.x, bounds.z) * 0.5 * (1.0 + margin)
        val distY = halfY / tanHalf
        val distX = halfX / (tanHalf * aspect.coerceAtLeast(0.2))
        val dist = max(1.85, max(distY, distX))
        val az = Math.toRadians(azimuth.toDouble())
        val el = Math.toRadians(elevation.toDouble())
        val eyeX = lookTarget.x + dist * cos(el) * sin(az)
        val eyeY = lookTarget.y + dist * sin(el)
        val eyeZ = lookTarget.z + dist * cos(el) * cos(az)
        camera.lookAt(eyeX, eyeY, eyeZ, lookTarget.x.toDouble(), lookTarget.y.toDouble(), lookTarget.z.toDouble(), 0.0, 1.0, 0.0)
        camera.setProjection(34.0, aspect, 0.05, 50.0, Camera.Fov.VERTICAL)
    }

    private fun computeBounds(current: MotionClip) {
        val pose = MotionSampler.pose(skeleton, current, 0f)
        var minX = Float.POSITIVE_INFINITY
        var minY = 0f
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = 0.2f
        var maxZ = Float.NEGATIVE_INFINITY
        fun grow(point: Vec3, radius: Float) {
            minX = min(minX, point.x - radius)
            minY = min(minY, point.y - radius)
            minZ = min(minZ, point.z - radius)
            maxX = max(maxX, point.x + radius)
            maxY = max(maxY, point.y + radius)
            maxZ = max(maxZ, point.z + radius)
        }
        skeleton.joints.forEach { joint ->
            val world = pose.joints[joint.name] ?: return@forEach
            val radius = joint.radii?.let { max(it.x, max(it.y, it.z)) } ?: (joint.radius + 0.02f)
            grow(world.position, radius)
        }
        current.props.filter { it.type == "chair" }.forEach { prop ->
            grow(prop.position + Vec3(0f, prop.seatHeight + 0.3f, 0f), 0.45f)
        }
        if (minX == Float.POSITIVE_INFINITY) return
        lookTarget = Vec3(
            (minX + maxX) / 2f,
            (minY + maxY) / 2f + (maxY - minY) * 0.05f,
            (minZ + maxZ) / 2f,
        )
        bounds = Vec3(maxX - minX, maxY - minY, maxZ - minZ)
    }

    private fun applyWorking(working: Set<String>) {
        val rm = engine.renderableManager
        bodyParts.forEach { part ->
            val instance = rm.getInstance(part.entity)
            if (instance == 0) return@forEach
            rm.setMaterialInstanceAt(instance, 0, if (part.joint in working) workingMat else bodyMat)
        }
    }

    private fun updateChair(current: MotionClip) {
        val chair = current.props.firstOrNull { it.type == "chair" }
        if (chair == null) {
            if (chairShown) {
                chairParts.forEach { scene.removeEntity(it.entity) }
                chairShown = false
            }
            return
        }
        if (!chairShown) {
            chairParts.forEach { scene.addEntity(it.entity) }
            chairShown = true
        }
        val world = rotationY(chair.position, chair.rotY)
        val tm = engine.transformManager
        chairParts.forEach { part ->
            val instance = tm.getInstance(part.entity)
            if (instance != 0) tm.setTransform(instance, MotionMath.mul(world, chairLocal(part, chair.seatHeight)))
        }
    }

    private fun buildBody(capsule: GpuMesh, sphere: GpuMesh) {
        val children = skeleton.joints.groupBy { it.parent }
        skeleton.joints.forEach { joint ->
            when {
                joint.shape == "ellipsoid" || joint.name == "head" -> {
                    val center = joint.end?.times(0.5f) ?: Vec3(0f, 0.125f, 0f)
                    bodyParts += BodyPart(
                        entity = makeEntity(sphere, bodyMat, cast = true),
                        joint = joint.name,
                        mode = MODE_HEAD,
                        from = center,
                        to = center,
                        radius = joint.radius,
                        depth = 1f,
                        radii = joint.radii ?: Vec3(0.165f, 0.165f, 0.158f),
                        pulse = false,
                    )
                }
                joint.name in TORSO -> {
                    val seg = TORSO.getValue(joint.name)
                    bodyParts += segmentPart(capsule, joint.name, seg.first, seg.second, joint.radius, joint.depthScale, joint.name == "spine_lower")
                }
                else -> {
                    val child = children[joint.name]?.firstOrNull()
                    val end = child?.offset ?: joint.end
                    if (end != null && end.length() > 0.001f) {
                        bodyParts += segmentPart(capsule, joint.name, Vec3(0f, 0f, 0f), end, joint.radius, joint.depthScale, false)
                    }
                }
            }
            if (joint.name in LIMBS) {
                bodyParts += BodyPart(
                    entity = makeEntity(sphere, bodyMat, cast = true),
                    joint = joint.name,
                    mode = MODE_SPHERE,
                    from = Vec3(0f, 0f, 0f),
                    to = Vec3(0f, 0f, 0f),
                    radius = joint.radius,
                    depth = 1f,
                    radii = null,
                    pulse = false,
                )
            }
        }
        bodyParts += segmentPart(
            capsule,
            "spine_upper",
            Vec3(-0.145f, 0.185f, 0f),
            Vec3(0.145f, 0.185f, 0f),
            0.044f,
            1f,
            false,
        )
    }

    private fun segmentPart(
        mesh: GpuMesh,
        joint: String,
        from: Vec3,
        to: Vec3,
        radius: Float,
        depth: Float,
        pulse: Boolean,
    ) = BodyPart(
        entity = makeEntity(mesh, bodyMat, cast = true),
        joint = joint,
        mode = MODE_CAPSULE,
        from = from,
        to = to,
        radius = radius,
        depth = depth,
        radii = null,
        pulse = pulse,
    )

    private fun buildChair(box: GpuMesh, cylinder: GpuMesh, propMat: MaterialInstance) {
        chairParts += ChairPart(makeEntity(box, propMat, cast = true), ChairPiece.SEAT, Vec3(0f, 0f, 0f))
        chairParts += ChairPart(makeEntity(box, propMat, cast = true), ChairPiece.BACK, Vec3(0f, 0f, 0f))
        val hx = 0.16f
        val hz = 0.15f
        listOf(Vec3(hx, 0f, hz), Vec3(-hx, 0f, hz), Vec3(hx, 0f, -hz), Vec3(-hx, 0f, -hz)).forEach { corner ->
            chairParts += ChairPart(makeEntity(cylinder, propMat, cast = true), ChairPiece.LEG, corner)
        }
        chairParts.forEach { scene.removeEntity(it.entity) }
        chairShown = false
    }

    private fun makeEntity(mesh: GpuMesh, materialInstance: MaterialInstance, cast: Boolean): Int {
        val entity = engine.entityManager.create()
        RenderableManager.Builder(1)
            .boundingBox(mesh.box)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.vertexBuffer, mesh.indexBuffer, 0, mesh.indexCount)
            .material(0, materialInstance)
            .castShadows(cast)
            .receiveShadows(true)
            .build(engine, entity)
        scene.addEntity(entity)
        return entity
    }

    private fun upload(mesh: MannequinGeometry.Mesh, box: Box): GpuMesh {
        val count = mesh.positions.size / 3
        val packed = ByteBuffer.allocateDirect(count * 28).order(ByteOrder.nativeOrder())
        val floats = packed.asFloatBuffer()
        for (index in 0 until count) {
            floats.put(mesh.positions[index * 3])
            floats.put(mesh.positions[index * 3 + 1])
            floats.put(mesh.positions[index * 3 + 2])
            val tangent = tangentQuat(
                mesh.normals[index * 3],
                mesh.normals[index * 3 + 1],
                mesh.normals[index * 3 + 2],
            )
            floats.put(tangent[0])
            floats.put(tangent[1])
            floats.put(tangent[2])
            floats.put(tangent[3])
        }
        packed.rewind()
        val vertexBuffer = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(count)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 28)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0, VertexBuffer.AttributeType.FLOAT4, 12, 28)
            .build(engine)
        vertexBuffer.setBufferAt(engine, 0, packed)
        val indices = ByteBuffer.allocateDirect(mesh.indices.size * 2).order(ByteOrder.nativeOrder())
        val shorts = indices.asShortBuffer()
        mesh.indices.forEach { shorts.put(it.toShort()) }
        indices.rewind()
        val indexBuffer = IndexBuffer.Builder()
            .indexCount(mesh.indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        indexBuffer.setBuffer(engine, indices)
        val gpuMesh = GpuMesh(vertexBuffer, indexBuffer, mesh.indices.size, box)
        gpu += gpuMesh
        return gpuMesh
    }

    private fun loadMaterial(): Material {
        val bytes = app.assets.open("filament/mannequin.filamat").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.flip()
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    private fun instance(source: Material, color: Int, roughness: Float): MaterialInstance {
        val created = source.createInstance()
        created.setParameter("baseColor", Colors.RgbType.SRGB, red(color), green(color), blue(color))
        created.setParameter("roughness", roughness)
        return created
    }

    private fun addLights() {
        val key = engine.entityManager.create()
        val keyDir = normalize(-0.45f, -0.78f, -0.52f)
        val shadows = LightManager.ShadowOptions()
        shadows.mapSize = 1024
        shadows.shadowCascades = 1
        shadows.constantBias = 0.005f
        shadows.normalBias = 1f
        shadows.stable = true
        shadows.screenSpaceContactShadows = false
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1f, 0.9843f, 0.9490f)
            .intensity(95_000f)
            .direction(keyDir[0], keyDir[1], keyDir[2])
            .castShadows(true)
            .shadowOptions(shadows)
            .build(engine, key)
        scene.addEntity(key)
        val fill = engine.entityManager.create()
        val fillDir = normalize(0.6f, -0.5f, -0.3f)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.9098f, 0.9373f, 0.9373f)
            .intensity(35_000f)
            .direction(fillDir[0], fillDir[1], fillDir[2])
            .castShadows(false)
            .build(engine, fill)
        scene.addEntity(fill)
    }

    private fun indirectLight(): IndirectLight {
        val sh = FloatArray(27)
        sh[0] = 0.96f
        sh[1] = 0.93f
        sh[2] = 0.88f
        return IndirectLight.Builder().irradiance(3, sh).intensity(28_000f).build(engine)
    }

    private fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                view.parent?.requestDisallowInterceptTouchEvent(true)
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x
                lastY = event.y
                if (dx != 0f || dy != 0f) orbitBy(-dx * 0.35f, -dy * 0.28f)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                view.parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun startFrames() {
        choreographer.removeFrameCallback(frameCallback)
        lastFrameNanos = 0L
        choreographer.postFrameCallback(frameCallback)
    }

    private fun stopFrames() {
        choreographer.removeFrameCallback(frameCallback)
        lastFrameNanos = 0L
    }

    private var lastX = 0f
    private var lastY = 0f

    private class GpuMesh(
        val vertexBuffer: VertexBuffer,
        val indexBuffer: IndexBuffer,
        val indexCount: Int,
        val box: Box,
    )

    private class BodyPart(
        val entity: Int,
        val joint: String,
        val mode: Int,
        val from: Vec3,
        val to: Vec3,
        val radius: Float,
        val depth: Float,
        val radii: Vec3?,
        val pulse: Boolean,
    )

    private enum class ChairPiece { SEAT, BACK, LEG }

    private class ChairPart(val entity: Int, val piece: ChairPiece, val corner: Vec3)

    companion object {
        private const val TAG = "FilamentMotion"
        private const val MODE_CAPSULE = 0
        private const val MODE_SPHERE = 1
        private const val MODE_HEAD = 2
        private const val BODY = 0xD6D0C6
        private const val WORKING = 0x0F766E
        private const val PROP = 0xBFB6A8
        private const val FLOOR = 0xEAE4DA
        private const val CREAM = 0xF4F1EB
        private const val CREAM_R = 244f / 255f
        private const val CREAM_G = 241f / 255f
        private const val CREAM_B = 235f / 255f
        private val LIMBS = setOf(
            "shoulder_l", "elbow_l", "wrist_l", "shoulder_r", "elbow_r", "wrist_r",
            "hip_l", "knee_l", "ankle_l", "hip_r", "knee_r", "ankle_r",
        )
        private val TORSO = mapOf(
            "pelvis" to (Vec3(0f, -0.04f, 0f) to Vec3(0f, 0.11f, 0f)),
            "spine_lower" to (Vec3(0f, -0.01f, 0f) to Vec3(0f, 0.21f, 0f)),
            "spine_upper" to (Vec3(0f, 0f, 0f) to Vec3(0f, 0.175f, 0f)),
            "neck" to (Vec3(0f, -0.02f, 0f) to Vec3(0f, 0.055f, 0f)),
        )
        private val initLock = Any()

        @Volatile
        private var ready = false

        private fun ensureInit() {
            if (ready) return
            synchronized(initLock) {
                if (!ready) {
                    Filament.init()
                    ready = true
                }
            }
        }

        private fun halfExtent(x: Float, y: Float, z: Float) = Box(0f, 0f, 0f, x, y, z)

        private fun red(hex: Int) = ((hex shr 16) and 255) / 255f
        private fun green(hex: Int) = ((hex shr 8) and 255) / 255f
        private fun blue(hex: Int) = (hex and 255) / 255f

        private fun normalize(x: Float, y: Float, z: Float): FloatArray {
            val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
            return floatArrayOf(x / len, y / len, z / len)
        }

        private fun tangentQuat(nx: Float, ny: Float, nz: Float): FloatArray {
            if (nz > 0.9999f) return floatArrayOf(0f, 0f, 0f, 1f)
            if (nz < -0.9999f) return floatArrayOf(1f, 0f, 0f, 0f)
            val cx = -ny
            val cy = nx
            val w = 1f + nz
            val len = sqrt(cx * cx + cy * cy + w * w)
            return floatArrayOf(cx / len, cy / len, 0f, w / len)
        }

        private fun wrap(degrees: Float): Float {
            var value = degrees % 360f
            if (value > 180f) value -= 360f
            if (value < -180f) value += 360f
            return value
        }

        private fun lerpAngle(from: Float, to: Float, u: Float): Float {
            var delta = (to - from) % 360f
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            return from + delta * u
        }

        private fun rotationY(position: Vec3, degrees: Float): FloatArray {
            val rad = Math.toRadians(degrees.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            return floatArrayOf(
                c, 0f, -s, 0f,
                0f, 1f, 0f, 0f,
                s, 0f, c, 0f,
                position.x, position.y, position.z, 1f,
            )
        }

        private fun chairLocal(part: ChairPart, seatHeight: Float): FloatArray = when (part.piece) {
            ChairPiece.SEAT -> MotionMath.mul(
                MotionMath.translate(Vec3(0f, seatHeight - 0.018f, 0f)),
                MotionMath.scale(0.44f, 0.036f, 0.42f),
            )
            ChairPiece.BACK -> MotionMath.mul(
                MotionMath.translate(Vec3(0f, seatHeight + 0.20f, -0.185f)),
                MotionMath.scale(0.44f, 0.44f, 0.028f),
            )
            ChairPiece.LEG -> {
                val height = (seatHeight - 0.036f).coerceAtLeast(0.05f)
                MotionMath.mul(
                    MotionMath.translate(Vec3(part.corner.x, height / 2f, part.corner.z)),
                    MotionMath.scale(0.016f, height, 0.016f),
                )
            }
        }
    }
}

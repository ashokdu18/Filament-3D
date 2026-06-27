package com.example.filamentmodeldemo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Float3
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin
import com.google.android.filament.utils.HDRLoader

data class OrbitState(
    var yaw: Float = 0f,
    var pitch: Float = 15f,
    var distance: Float = 4f,
    var target: Float3 = Float3(0f, 0f, 0f)
)

class FilamentSurfaceView (context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private lateinit var loader: AssetLoader
    private lateinit var engine: Engine
    private lateinit var renderer: Renderer
    private lateinit var swapChain: SwapChain
    private lateinit var scene: Scene
    private lateinit var camera: Camera

    private lateinit var view: View
    private lateinit var  materialProvider : MaterialProvider
    private var renderCallback: Choreographer.FrameCallback? = null

    private var asset: FilamentAsset? = null

    private val orbitState = OrbitState()
    private var lastX = 0f
    private var lastY = 0f

    init {
        holder.addCallback(this)
        setZOrderOnTop(false)
        holder.setFormat(PixelFormat.OPAQUE)
    }

    override fun surfaceChanged(
        holder: SurfaceHolder,
        format: Int,
        width: Int,
        height: Int
    ) {
        view.viewport = Viewport(0, 0, width, height)
       // camera.setProjection()
        camera.setProjection( 45.0, width.toDouble() / height.toDouble(), 0.1, 1000.0 ,Camera.Fov.VERTICAL)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.d("FilamentView", "surfaceCreated called")
        initFilament(holder.surface)
        loadCarModel()
        startRenderLoop()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Stop your render loop if you have one
        renderCallback?.let {
            Choreographer.getInstance().removeFrameCallback(it)
        }
        // Destroy asset
         asset?.let {
             a -> a.releaseSourceData()
             a.entities.forEach {
                 entity -> engine.destroyEntity(entity)
             }
         }
        // Destroy camera
         engine.destroyEntity(camera.entity)
        // Destroy swap chain
        engine.destroySwapChain(swapChain)
        // Destroy renderer
        engine.destroyRenderer(renderer)
        //Destroy engine
        engine.destroy()

    }

    private fun initFilament(surface: Surface) {
        engine = Engine.create()
        //renderer = engine.createRenderer()
        renderer = engine.createRenderer().apply {
            clearOptions = clearOptions.apply {
                clearColor = floatArrayOf(0.1f, 0.1f, 0.1f, 1.0f)
                clear = true
            }
        }

        swapChain = engine.createSwapChain(surface)
        scene = engine.createScene()
        camera = engine.createCamera(EntityManager.get().create())
        view = engine.createView()
        view.scene = scene
        view.camera = camera
    }

    private fun loadCarModel() {

        materialProvider = UbershaderProvider(engine)
        loader = AssetLoader(engine, materialProvider, EntityManager.get())
        val bytes = context.assets.open("CarConcept.glb").readBytes()
        // Convert ByteArray → ByteBuffer
        val buffer = ByteBuffer.allocateDirect(bytes.size)
        buffer.put(bytes)
        buffer.flip()

        asset = loader.createAsset(buffer)
        Log.d("FILAMENT", "asset = $asset")
        ResourceLoader(engine).loadResources(asset!!)

        val box = asset!!.boundingBox
        val center = box.center
        val halfExtent = box.halfExtent

        Log.d("FILAMENT", "center = ${center.toList()}")
        Log.d("FILAMENT", "halfExtent = ${halfExtent.toList()}")

        camera.lookAt(center[0].toDouble(), center[1] + 0.5, center[2] + halfExtent[2] + 3.0,
            center[0].toDouble(), center[1].toDouble(), center[2].toDouble(), 0.0, 1.0, 0.0 )

        val iblBuffer = context.assets.open("env/output_ibl.ktx").use {
            ByteBuffer.wrap(it.readBytes())
        }
        val skyBuffer = context.assets.open("env/output_skybox.ktx").use {
            ByteBuffer.wrap(it.readBytes())
        }
//        val ibl = KtxLoader.createTexture(engine, iblBuffer)
//        val sky = KTX1Loader.createTexture(engine, skyBuffer)
//        scene.indirectLight = IndirectLight.Builder()
//            .reflections(ibl)
//            .intensity(30_000f)
//            .build(engine)
//        scene.skybox = Skybox.Builder()
//            .environment(sky)
//            .build(engine)

        val sunlight = EntityManager.get().create()

        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 1.0f, 1.0f)
            .intensity(20_000.0f)             // softer, indoor look
            .direction(-0.2f, -1.0f, -0.1f)
            .castShadows(false)
            .build(engine, sunlight)

        scene.addEntity(sunlight)

        scene.addEntities(asset!!.entities)

        asset!!.releaseSourceData()
    }

    private fun startRenderLoop() {
        renderCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (renderer.beginFrame(swapChain, frameTimeNanos)) {
                    renderer.render(view)
                    renderer.endFrame()
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        }

        Choreographer.getInstance().postFrameCallback(renderCallback)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY

                orbitState.yaw   += dx * 0.3f
                orbitState.pitch += dy * 0.3f
                orbitState.pitch = orbitState.pitch.coerceIn(-80f, 80f)

                updateCamera()

                lastX = event.x
                lastY = event.y
            }
        }
        return true
    }

    private fun updateCamera() {
        val yawRad = Math.toRadians(orbitState.yaw.toDouble())
        val pitchRad = Math.toRadians(orbitState.pitch.toDouble())

        val x = (orbitState.distance * cos(pitchRad) * sin(yawRad)).toFloat()
        val y = (orbitState.distance * sin(pitchRad)).toFloat()
        val z = (orbitState.distance * cos(pitchRad) * cos(yawRad)).toFloat()

        val eye = orbitState.target + Float3(x, y, z)

        camera.lookAt(
            eye.x.toDouble(), eye.y.toDouble(), eye.z.toDouble(),
            orbitState.target.x.toDouble(), orbitState.target.y.toDouble(),
            orbitState.target.z.toDouble(),
            0.0, 1.0, 0.0
        )
    }



}
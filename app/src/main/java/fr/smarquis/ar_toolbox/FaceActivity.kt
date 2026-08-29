package fr.smarquis.ar_toolbox

import android.content.Context
import android.content.Intent
import android.media.CamcorderProfile
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.ImageView
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import androidx.core.view.MenuCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN
import com.google.ar.core.AugmentedFace
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.TrackingFailureReason
import com.google.ar.sceneform.ArSceneView
import com.google.ar.sceneform.rendering.ModelRenderable
import com.google.ar.sceneform.rendering.Renderable
import com.google.ar.sceneform.rendering.Texture
import com.google.ar.sceneform.ux.AugmentedFaceNode
import fr.smarquis.ar_toolbox.databinding.ActivityFaceBinding
import com.google.android.gms.oss.licenses.OssLicensesMenuActivity

class FaceActivity : ArActivity<ActivityFaceBinding>(ActivityFaceBinding::inflate) {

    private val nodes = mutableMapOf<AugmentedFace, AugmentedFaceNode>()

    private val settings by lazy { Settings.instance(this) }

    private var lastTrackingState: TrackingState? = null
    private var lastTrackingReason: TrackingFailureReason? = null

    override val arSceneView: ArSceneView get() = binding.arSceneView

    override val recordingIndicator: ImageView get() = binding.recordingIndicator

    override val features: Set<Session.Feature> = setOf(Session.Feature.FRONT_CAMERA)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSupportActionBar(binding.toolbar)
        arSceneView.cameraStreamRenderPriority = Renderable.RENDER_PRIORITY_FIRST
        arSceneView.scene.addOnUpdateListener { onArUpdate() }
        settings.faceRegions.applyTo(arSceneView)
        settings.faceMesh.applyTo(arSceneView)
        binding.backButton.setOnClickListener {
            startActivity(Intent(this, SceneActivity::class.java))
            finish()
        }
        // Mask picker: default select mask1 if present
        binding.mask1.setOnClickListener { loadMaskTexture(R.drawable.mask1) }
        binding.mask2.setOnClickListener { loadMaskTexture(R.drawable.mask2) }
        binding.mask3.setOnClickListener { loadMaskTexture(R.drawable.mask3) }
        binding.mask4.setOnClickListener { loadMaskTexture(R.drawable.mask4) }
        binding.mask5.setOnClickListener { loadMaskTexture(R.drawable.mask5) }
        // Try loading first mask at start (ignore failure silently)
        loadMaskTextureSafe(R.drawable.mask1)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_ar, menu)
        menuInflater.inflate(R.menu.menu_face, menu)
        MenuCompat.setGroupDividerEnabled(menu, true)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        // Active mode is Faces
        menu.findItem(R.id.menu_item_mode_scene)?.isChecked = false
        menu.findItem(R.id.menu_item_mode_faces)?.isChecked = true

        // Dynamic items from ArActivity/recorder
        menu.findItem(R.id.menu_item_mode_native_viewer)?.isEnabled = arCoreViewerIntent.resolveActivity(packageManager) != null
        menu.findItem(R.id.menu_item_record)?.isEnabled = !videoRecorder.isRecording
        menu.findItem(R.id.menu_item_quality_2160p)?.isEnabled = CamcorderProfile.hasProfile(CamcorderProfile.QUALITY_2160P)
        menu.findItem(R.id.menu_item_quality_1080p)?.isEnabled = CamcorderProfile.hasProfile(CamcorderProfile.QUALITY_1080P)
        menu.findItem(R.id.menu_item_quality_720p)?.isEnabled = CamcorderProfile.hasProfile(CamcorderProfile.QUALITY_720P)
        menu.findItem(R.id.menu_item_quality_480p)?.isEnabled = CamcorderProfile.hasProfile(CamcorderProfile.QUALITY_480P)

        // Face menu dynamic checks
        settings.faceRegions.applyTo(menu.findItem(R.id.menu_item_face_regions))
        settings.faceMesh.applyTo(menu.findItem(R.id.menu_item_face_mesh))
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            // From menu_ar
            R.id.menu_item_screenshot -> arSceneView.screenshot()
            R.id.menu_item_quality_2160p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_2160P))
            R.id.menu_item_quality_1080p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_1080P))
            R.id.menu_item_quality_720p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_720P))
            R.id.menu_item_quality_480p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_480P))
            R.id.menu_item_mode_scene -> {
                item.isChecked = true
                startActivity(Intent(this, SceneActivity::class.java))
                finish()
                return true
            }
            R.id.menu_item_mode_faces -> {
                item.isChecked = true
                // already here
                return true
            }
            R.id.menu_item_mode_native_viewer -> {
                item.isChecked = true
                arCoreViewerIntent.safeStartActivity(this)
            }
            R.id.menu_item_mode_web_viewer -> {
                item.isChecked = true
                CustomTabsIntent.Builder().build().launchUrl(this, getString(R.string.scene_viewer_web).toUri())
            }
            R.id.menu_item_performance_overlay -> sendBroadcast(Intent("com.google.ar.core.ENABLE_PERFORMANCE_OVERLAY"))
            R.id.menu_item_oss -> startActivity(Intent(this@FaceActivity, OssLicensesMenuActivity::class.java))

            // From menu_face
            R.id.menu_item_face_regions -> settings.faceRegions.toggle(item, arSceneView)
            R.id.menu_item_face_mesh -> settings.faceMesh.toggle(item, arSceneView)

            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun config(session: Session): Config = Config(session).apply {
        updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
        augmentedFaceMode = Config.AugmentedFaceMode.MESH3D
        focusMode = Config.FocusMode.AUTO
    }

    override fun onArResumed() {}

    private fun onArUpdate() {
        val state = arSceneView.arFrame?.camera?.trackingState
        val reason = arSceneView.arFrame?.camera?.trackingFailureReason
        val updatedFaces = arSceneView.arFrame?.getUpdatedTrackables(AugmentedFace::class.java)
        updatedFaces?.forEach {
            when (it.trackingState) {
                TrackingState.TRACKING -> nodes.computeIfAbsent(it) { face -> FaceNode(this, face).apply { setParent(arSceneView.scene) } }
                TrackingState.PAUSED -> Unit
                TrackingState.STOPPED -> nodes[it]?.setParent(null)
                else -> Unit
            }
        }

        // Apply currently selected mask (if any) to all tracked faces, respecting faceMesh setting
        applyMaskToAllFaces()

        maybeShowTrackingToast(state, reason)
    }

    private var currentMaskTexture: Texture? = null

    private fun loadMaskTexture(@androidx.annotation.DrawableRes resId: Int) {
        Texture.builder().setSource(applicationContext, resId).build().thenAccept {
            currentMaskTexture = it
            applyMaskToAllFaces()
        }
    }

    private fun loadMaskTextureSafe(@androidx.annotation.DrawableRes resId: Int) {
        try { loadMaskTexture(resId) } catch (_: Throwable) { /* ignore */ }
    }

    private fun applyMaskToAllFaces() {
        val texture = if (settings.faceMesh.get()) currentMaskTexture else null
        nodes.values.forEach { node ->
            // Ensure only one visual layer: disable regions overlay
            node.faceRegionsRenderable = null
            node.faceMeshTexture = texture
        }
    }

    private fun maybeShowTrackingToast(state: TrackingState?, reason: TrackingFailureReason?) {
        if (state == lastTrackingState && reason == lastTrackingReason) return
        when {
            state == TrackingState.TRACKING && lastTrackingState != TrackingState.TRACKING ->
                Toast.makeText(this, R.string.tracking_success, Toast.LENGTH_SHORT).show()
            state == TrackingState.PAUSED && reason == TrackingFailureReason.INSUFFICIENT_LIGHT && lastTrackingReason != TrackingFailureReason.INSUFFICIENT_LIGHT ->
                Toast.makeText(this, R.string.tracking_failure_insufficient_light, Toast.LENGTH_SHORT).show()
            else -> Unit
        }
        lastTrackingState = state
        lastTrackingReason = reason
    }

    class FaceNode(context: Context, augmentedFace: AugmentedFace) : AugmentedFaceNode(augmentedFace) {
        init {
            // No default fox assets; mask texture is applied dynamically by the activity
        }
    }
}

package fr.smarquis.ar_toolbox

import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.media.CamcorderProfile
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.View.GONE
import android.view.View.VISIBLE
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.addCallback
import androidx.core.view.MenuCompat
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.net.toUri
import androidx.browser.customtabs.CustomTabsIntent
import com.google.android.gms.oss.licenses.OssLicensesMenuActivity
import com.google.android.material.bottomsheet.BottomSheetBehavior.BottomSheetCallback
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN
import com.google.ar.core.Anchor
import com.google.ar.core.AugmentedImage
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Config
import com.google.ar.core.Config.AugmentedFaceMode
import com.google.ar.core.Config.CloudAnchorMode
import com.google.ar.core.Config.DepthMode
import com.google.ar.core.Config.FocusMode
import com.google.ar.core.Config.LightEstimationMode
import com.google.ar.core.Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
import com.google.ar.core.Config.UpdateMode
import com.google.ar.core.DepthPoint
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingFailureReason.BAD_STATE
import com.google.ar.core.TrackingFailureReason.CAMERA_UNAVAILABLE
import com.google.ar.core.TrackingFailureReason.EXCESSIVE_MOTION
import com.google.ar.core.TrackingFailureReason.INSUFFICIENT_FEATURES
import com.google.ar.core.TrackingFailureReason.INSUFFICIENT_LIGHT
import com.google.ar.core.TrackingFailureReason.NONE
import com.google.ar.core.TrackingState
import com.google.ar.core.TrackingState.PAUSED
import com.google.ar.core.TrackingState.STOPPED
import com.google.ar.core.TrackingState.TRACKING
import com.google.ar.sceneform.ArSceneView
import com.google.ar.sceneform.HitTestResult
import com.google.ar.sceneform.rendering.PlaneRenderer
import fr.smarquis.ar_toolbox.databinding.ActivitySceneBinding
import fr.smarquis.ar_toolbox.databinding.DialogInputBinding

class SceneActivity : ArActivity<ActivitySceneBinding>(ActivitySceneBinding::inflate) {

    private val coordinator by lazy { Coordinator(this, ::onArTap, ::onNodeSelected, ::onNodeFocused) }
    private val model: SceneViewModel by viewModels()
    private val settings by lazy { Settings.instance(this) }
    private var drawing: Drawing? = null

    private var lastTrackingState: TrackingState? = null
    private var lastTrackingReason: TrackingFailureReason? = null

    private val setOfMaterialViews by lazy {
        with(bottomSheetNode.body) {
            setOf(
                colorValue,
                colorLabel,
                metallicValue,
                metallicLabel,
                roughnessValue,
                roughnessLabel,
                reflectanceValue,
                reflectanceLabel,
            )
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // Only keep Resolve Cloud Anchor in the Scene menu
        menuInflater.inflate(R.menu.menu_scene, menu)
        MenuCompat.setGroupDividerEnabled(menu, true)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        // Only Resolve Cloud Anchor remains; nothing dynamic to update
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            // From menu_ar
            R.id.menu_item_screenshot -> arSceneView.screenshot()
            R.id.menu_item_scan_qr -> {
                startActivity(Intent(this, QrScanActivity::class.java))
                return true
            }
            R.id.menu_item_quality_2160p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_2160P))
            R.id.menu_item_quality_1080p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_1080P))
            R.id.menu_item_quality_720p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_720P))
            R.id.menu_item_quality_480p -> videoRecorder.start(CamcorderProfile.get(CamcorderProfile.QUALITY_480P))
            R.id.menu_item_mode_scene -> {
                item.isChecked = true
                // already in scene
                return true
            }
            R.id.menu_item_mode_faces -> {
                item.isChecked = true
                startActivity(Intent(this, FaceActivity::class.java))
                finish()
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
            R.id.menu_item_oss -> startActivity(Intent(this@SceneActivity, OssLicensesMenuActivity::class.java))

            // From menu_scene
            R.id.menu_item_resolve_cloud_anchor -> promptCloudAnchorId()

            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }
    private val setOfCloudAnchorViews by lazy {
        with(bottomSheetNode.body) {
            setOf(
                cloudAnchorStateLabel,
                cloudAnchorStateValue,
                cloudAnchorIdLabel,
                cloudAnchorIdValue,
            )
        }
    }
    private val setOfMeasureViews by lazy {
        with(bottomSheetNode) {
            setOf(
                header.undo,
                body.measureLabel,
                body.measureValue,
            )
        }
    }

    override val arSceneView: ArSceneView get() = binding.arSceneView

    override val recordingIndicator: ImageView get() = bottomSheetScene.header.recording

    private val bottomSheetScene get() = binding.bottomSheetScene

    private val bottomSheetNode get() = binding.bottomSheetNode

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setSupportActionBar(binding.toolbar)
        initSceneBottomSheet()
        initNodeBottomSheet()
        initAr()
        initWithIntent(intent)
        initOnBackPressed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        initWithIntent(intent)
    }

    private fun initOnBackPressed() = with(onBackPressedDispatcher) {
        addCallback(owner = this@SceneActivity) {
            if (coordinator.selectedNode != null) {
                coordinator.selectNode(null)
            } else {
                isEnabled = false
                onBackPressed()
            }
        }
    }

    override fun config(session: Session): Config = Config(session).apply {
        lightEstimationMode = LightEstimationMode.DISABLED
        planeFindingMode = HORIZONTAL_AND_VERTICAL
        updateMode = UpdateMode.LATEST_CAMERA_IMAGE
        cloudAnchorMode = CloudAnchorMode.ENABLED
        augmentedImageDatabase = AugmentedImageDatabase(session).apply {
            Augmented.target(this@SceneActivity)
                ?.runCatching { addImage("augmented", this) }
                ?.onFailure(Throwable::printStackTrace) // Might throw ImageInsufficientQualityException
        }
        augmentedFaceMode = AugmentedFaceMode.DISABLED
        focusMode = FocusMode.AUTO
        if (session.isDepthModeSupported(DepthMode.AUTOMATIC)) {
            depthMode = DepthMode.AUTOMATIC
        }
    }

    override fun onArResumed() {
        bottomSheetScene.behavior().update(state = STATE_EXPANDED, isHideable = false)
    }

    private fun initWithIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        intent.data?.let {
            Toast.makeText(this, it.toString(), Toast.LENGTH_SHORT).show()
            selectExternalModel(it.toString())
            this.intent = null
        }
    }

    private fun initSceneBottomSheet() = with(bottomSheetScene) {
        behavior().apply {
            state = STATE_HIDDEN
            configureBottomSheetAnimatedForegroundMask(body)
            configureBottomSheetInset(inset)
        }
        header.root.setOnClickListener { behavior().toggle() }
        // Hide the old bottom sheet overflow button; menu is now in the top app bar
        header.more.visibility = GONE

        model.selection.observe(this@SceneActivity) { }

        body.addFab.setOnClickListener { anchor ->
            val pm = PopupMenu(this@SceneActivity, anchor)
            pm.menu.add(0, 2, 0, R.string.tooltip_model_drawing)
            pm.menu.add(0, 4, 1, R.string.tooltip_model_video)
            pm.menu.add(0, 5, 2, R.string.tooltip_model_image)
            pm.menu.add(0, 6, 3, R.string.tooltip_model_note)
            pm.menu.add(0, 7, 4, R.string.tooltip_model_link)
            pm.menu.add(0, 8, 5, R.string.tooltip_model_cloud_anchor)
            pm.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    2 -> model.selection.value = Drawing::class
                    4 -> promptVideoPicker()
                    5 -> promptImagePicker()
                    6 -> promptNote()
                    7 -> promptExternalModel()
                    8 -> model.selection.value = CloudAnchor::class
                }
                true
            }
            pm.show()
        }

        body.faceFab.setOnClickListener {
            startActivity(Intent(this@SceneActivity, FaceActivity::class.java))
            finish()
        }

        body.captureFab.setOnClickListener {
            arSceneView.screenshot()
        }
    }

    private fun initNodeBottomSheet() = with(bottomSheetNode) {
        behavior().apply {
            skipCollapsed = true
            addBottomSheetCallback(object : BottomSheetCallback() {
                override fun onSlide(bottomSheet: View, slideOffset: Float) {}
                override fun onStateChanged(bottomSheet: View, newState: Int) {
                    bottomSheet.requestLayout()
                    if (newState == STATE_HIDDEN) {
                        coordinator.selectNode(null)
                    }
                }
            })
            state = STATE_HIDDEN
            configureBottomSheetInset(inset)
        }
        header.apply {
            root.setOnClickListener { coordinator.selectNode(null) }
            copy.setOnClickListener { (coordinator.focusedNode as? CloudAnchor)?.copyToClipboard(this@SceneActivity) }
            playPause.setOnClickListener { (coordinator.focusedNode as? Video)?.toggle() }
            delete.setOnClickListener { coordinator.focusedNode?.detach() }
            undo.setOnClickListener { (coordinator.focusedNode as? Measure)?.undo() }
        }

        body.apply {
            colorValue.setOnColorChangeListener { focusedMaterialNode()?.update { color = it } }
            metallicValue.progress = MaterialProperties.DEFAULT.metallic
            metallicValue.setOnSeekBarChangeListener(SimpleSeekBarChangeListener { focusedMaterialNode()?.update { metallic = it } })
            roughnessValue.progress = MaterialProperties.DEFAULT.roughness
            roughnessValue.setOnSeekBarChangeListener(SimpleSeekBarChangeListener { focusedMaterialNode()?.update { roughness = it } })
            reflectanceValue.progress = MaterialProperties.DEFAULT.reflectance
            reflectanceValue.setOnSeekBarChangeListener(SimpleSeekBarChangeListener { focusedMaterialNode()?.update { reflectance = it } })
        }
    }

    private fun focusedMaterialNode() = (coordinator.focusedNode as? MaterialNode)

    private fun materialProperties() = with(bottomSheetNode.body) {
        MaterialProperties(
            color = if (focusedMaterialNode() != null) colorValue.getColor() else MaterialProperties.DEFAULT.color,
            metallic = metallicValue.progress,
            roughness = roughnessValue.progress,
            reflectance = reflectanceValue.progress,
        )
    }

    private fun initAr() = with(arSceneView) {
        scene.addOnUpdateListener { onArUpdate() }
        scene.addOnPeekTouchListener { hitTestResult, motionEvent ->
            coordinator.onTouch(hitTestResult, motionEvent)
            if (shouldHandleDrawing(motionEvent, hitTestResult)) {
                val x = motionEvent.x
                val y = motionEvent.y
                when (motionEvent.action) {
                    MotionEvent.ACTION_DOWN -> drawing = Drawing.create(x, y, true, materialProperties(), this, coordinator, settings)
                    MotionEvent.ACTION_MOVE -> drawing?.extend(x, y)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drawing = drawing?.deleteIfEmpty().let { null }
                }
            }
        }
        settings.apply {
            sunlight.applyTo(this@with)
            shadows.applyTo(this@with)
            planes.applyTo(this@with)
            selection.applyTo(coordinator.selectionVisualizer)
            reticle.initAndApplyTo(this@with)
            pointCloud.initAndApplyTo(this@with)
        }
    }

    private fun shouldHandleDrawing(motionEvent: MotionEvent? = null, hitTestResult: HitTestResult? = null): Boolean {
        if (model.selection.value != Drawing::class) return false
        if (coordinator.selectedNode?.isTransforming == true) return false
        if (arSceneView.arFrame?.camera?.trackingState != TRACKING) return false
        if (motionEvent?.action == MotionEvent.ACTION_DOWN && hitTestResult?.node != null) return false
        return true
    }

    private fun promptExternalModel() {
        AlertDialog.Builder(ContextThemeWrapper(this, R.style.AlertDialog))
            .setTitle(R.string.model_link_choose_source)
            .setItems(arrayOf(getString(R.string.model_link_pick_local), getString(R.string.model_link_enter_url))) { _, which ->
                when (which) {
                    0 -> promptModelPicker()
                    1 -> promptExternalModelUriWithExamples()
                }
            }
            .create()
            .show()
    }

    private fun prompt(block: DialogInputBinding.(AlertDialog.Builder) -> Unit) = DialogInputBinding.inflate(LayoutInflater.from(ContextThemeWrapper(this, R.style.AlertDialog)), null, false).apply {
        block(AlertDialog.Builder(root.context).setView(root))
    }

    private fun promptExternalModelUri() = prompt { builder ->
        layout.hint = getText(R.string.model_link_custom_hint)
        value.inputType = InputType.TYPE_TEXT_VARIATION_URI
        value.setText(model.externalModelUri.value.takeUnless { it in resources.getStringArray(R.array.models_uris) })
        builder.setPositiveButton(android.R.string.ok) { _, _ -> selectExternalModel(value.text.toString()) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> }
            .setCancelable(false)
            .show()
        value.requestFocus()
    }

    private fun promptExternalModelUriWithExamples() {
        AlertDialog.Builder(ContextThemeWrapper(this, R.style.AlertDialog))
            .setItems(R.array.models_labels) { _, i ->
                if (i == 0) {
                    promptExternalModelUri()
                } else {
                    selectExternalModel(resources.getStringArray(R.array.models_uris)[i])
                }
            }
            .create()
            .show()
    }

    private fun promptModelPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("model/*", "application/octet-stream", "application/glb", "model/gltf-binary", "model/gltf+json"))
        }
        startActivityForResult(intent, REQUEST_MODEL)
    }

    private fun selectExternalModel(value: String) {
        model.externalModelUri.value = value
        model.selection.value = Link::class
        Link.warmup(this, value.toUri())
    }

    private fun promptCloudAnchorId() = prompt { builder ->
        layout.hint = getText(R.string.cloud_anchor_id_hint)
        value.inputType = InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val dialog = builder.setPositiveButton(R.string.cloud_anchor_id_resolve) { _, _ ->
            CloudAnchor.resolve(value.text.toString(), applicationContext, arSceneView, coordinator, settings)?.also {
                coordinator.focusNode(it)
            }
        }
            .setNegativeButton(android.R.string.cancel) { _, _ -> }
            .setCancelable(false)
            .show()
        value.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.isEnabled = !s.isNullOrBlank()
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        value.text = value.text
        value.requestFocus()
    }

    private fun onArTap(motionEvent: MotionEvent) {
        val frame = arSceneView.arFrame ?: return
        if (frame.camera.trackingState != TRACKING) {
            coordinator.selectNode(null)
            return
        }

        frame.hitTest(motionEvent).firstOrNull {
            val trackable = it.trackable
            when {
                trackable is Plane && trackable.isPoseInPolygon(it.hitPose) -> true
                trackable is DepthPoint -> true
                trackable is Point -> true
                else -> false
            }
        }?.let { hit ->
            try {
                createNodeAndAddToScene(anchor = { hit.createAnchor() })
            } catch (t: Throwable) {
                // Guard against ARCore fatal errors when creating anchors
                Toast.makeText(this, R.string.tracking_failure_insufficient_light, Toast.LENGTH_SHORT).show()
                coordinator.selectNode(null)
            }
        } ?: coordinator.selectNode(null)
    }

    private fun createNodeAndAddToScene(anchor: () -> Anchor, focus: Boolean = true) {
        when (model.selection.value) {
            Sphere::class -> Sphere(this, materialProperties(), coordinator, settings)
            Cylinder::class -> Cylinder(this, materialProperties(), coordinator, settings)
            Cube::class -> Cube(this, materialProperties(), coordinator, settings)
            Layout::class -> Layout(this, coordinator, settings)
            Andy::class -> Andy(this, coordinator, settings)
            Video::class -> Video(this, model.videoUri.value?.toUri(), coordinator, settings)
            ImageNode::class -> ImageNode(this, model.imageUri.value?.toUri() ?: return, model.imageTitle.value, model.imageCaption.value, coordinator, settings)
            NoteNode::class -> NoteNode(this, model.noteText.value ?: return, coordinator, settings)
            Measure::class -> Measure(this, materialProperties(), coordinator, settings)
            Link::class -> Link(this, model.externalModelUri.value.orEmpty().toUri(), coordinator, settings)
            CloudAnchor::class -> CloudAnchor(this, arSceneView.session ?: return, coordinator, settings)
            else -> return
        }.attach(anchor(), arSceneView.scene, focus)
    }

    private fun promptNote() = prompt { builder ->
        layout.hint = getText(android.R.string.dialog_alert_title)
        value.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        value.setText(model.noteText.value.orEmpty())
        builder.setPositiveButton(android.R.string.ok) { _, _ ->
            model.noteText.value = value.text.toString()
            model.selection.value = NoteNode::class
        }
            .setNegativeButton(android.R.string.cancel) { _, _ -> }
            .setCancelable(false)
            .show()
        value.requestFocus()
    }

    private fun promptImagePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, REQUEST_IMAGE)
    }

    private fun promptVideoPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
        }
        startActivityForResult(intent, REQUEST_VIDEO)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMAGE && data?.data != null) {
            val uri: Uri = data.data!!
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            model.imageUri.value = uri.toString()
            promptImageMeta()
        } else if (requestCode == REQUEST_VIDEO && data?.data != null) {
            val uri: Uri = data.data!!
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            model.videoUri.value = uri.toString()
            model.selection.value = Video::class
        } else if (requestCode == REQUEST_MODEL && data?.data != null) {
            val uri: Uri = data.data!!
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            selectExternalModel(uri.toString())
        }
    }

    private fun promptImageMeta() {
        val view = LayoutInflater.from(ContextThemeWrapper(this, R.style.AlertDialog)).inflate(R.layout.dialog_image_meta, null, false)
        val titleView = view.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.inputTitle)
        val captionView = view.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.inputCaption)
        titleView.setText(model.imageTitle.value.orEmpty())
        captionView.setText(model.imageCaption.value.orEmpty())

        AlertDialog.Builder(ContextThemeWrapper(this, R.style.AlertDialog))
            .setView(view)
            .setTitle(R.string.app_name)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                model.imageTitle.value = titleView.text?.toString()
                model.imageCaption.value = captionView.text?.toString()
                model.selection.value = ImageNode::class
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> }
            .setCancelable(false)
            .show()
    }

    companion object {
        private const val REQUEST_IMAGE = 1001
        private const val REQUEST_VIDEO = 1002
        private const val REQUEST_MODEL = 1003
    }

    private fun onArUpdate() {
        val frame = arSceneView.arFrame
        val camera = frame?.camera
        val state = camera?.trackingState
        val reason = camera?.trackingFailureReason

        onArUpdateBottomSheet(state)
        onArUpdateDrawing()
        onArUpdateAugmentedImages()
        maybeShowTrackingToast(state, reason)
    }

    private fun maybeShowTrackingToast(state: TrackingState?, reason: TrackingFailureReason?) {
        // Only toast on changes to avoid spamming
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

    // Bottom sheet tracking text/icon removed; using toast notifications instead (see maybeShowTrackingToast)

    private fun onArUpdateBottomSheet(state: TrackingState?) = with(bottomSheetScene) {
        // '+' add button removed; only keep sheet enablement via other interactions
        // Position/rotation/scene/camera UI removed; nothing to update here.
    }

    private fun onArUpdateDrawing() {
        // Removed auto-drawing via the now-removed '+' button
        // Touch-driven drawing remains in initAr() via scene.addOnPeekTouchListener
    }

    private fun onArUpdateAugmentedImages() {
        arSceneView.arFrame?.getUpdatedTrackables(AugmentedImage::class.java)?.forEach {
            Augmented.update(this, it, coordinator, settings)?.apply {
                attach(it.createAnchor(it.centerPose), arSceneView.scene)
            }
        }
    }

    private fun onNodeUpdate(node: Nodes) = with(bottomSheetNode) {
        when {
            node != coordinator.selectedNode || node != coordinator.focusedNode || behavior().state == STATE_HIDDEN -> Unit
            else -> {
                with(header) {
                    status.setImageResource(node.statusIcon())
                    distance.text = arSceneView.arFrame?.camera.formatDistance(this@SceneActivity, node)
                    copy.isEnabled = (node as? CloudAnchor)?.id() != null
                    playPause.isActivated = (node as? Video)?.isPlaying() == true
                    delete.isEnabled = !node.isTransforming
                }
                with(body) {
                    cloudAnchorStateValue.text = (node as? CloudAnchor)?.state()?.name
                    cloudAnchorIdValue.text = (node as? CloudAnchor)?.let { it.id() ?: "…" }
                    measureValue.text = (node as? Measure)?.formatMeasure()
                }
            }
        }
    }

    private fun onNodeSelected(old: Nodes? = coordinator.selectedNode, new: Nodes?) {
        old?.onNodeUpdate = null
        new?.onNodeUpdate = ::onNodeUpdate
    }

    private fun onNodeFocused(node: Nodes?) {
        val nodeSheetBehavior = bottomSheetNode.behavior()
        val sceneBehavior = bottomSheetScene.behavior()
        when (node) {
            null -> {
                nodeSheetBehavior.state = STATE_HIDDEN
                if ((bottomSheetScene.root.tag as? Boolean) == true) {
                    bottomSheetScene.root.tag = false
                    sceneBehavior.state = STATE_EXPANDED
                }
            }
            coordinator.selectedNode -> {
                with(bottomSheetNode.header) {
                    name.text = node.name
                    copy.visibility = if (node is CloudAnchor) VISIBLE else GONE
                    playPause.visibility = if (node is Video) VISIBLE else GONE
                }
                if (node is Drawing) {
                    // Only keep delete button for drawing; hide other header elements and name
                    with(bottomSheetNode.header) {
                        name.text = ""
                        name.visibility = GONE
                        copy.visibility = GONE
                        playPause.visibility = GONE
                        undo.visibility = GONE
                        delete.visibility = VISIBLE
                    }
                    // Hide entire body for drawing so color/metallic/roughness etc. are not shown
                    bottomSheetNode.body.root.visibility = GONE
                    nodeSheetBehavior.state = STATE_EXPANDED
                    if (sceneBehavior.state != STATE_COLLAPSED) {
                        sceneBehavior.state = STATE_COLLAPSED
                        bottomSheetScene.root.tag = true
                    }
                    return
                }
                with(bottomSheetNode.body) {
                    (node as? MaterialNode)?.properties?.let {
                        colorValue.setColor(it.color)
                        metallicValue.progress = it.metallic
                        roughnessValue.progress = it.roughness
                        reflectanceValue.progress = it.reflectance
                    }
                }
                // Ensure body is visible for non-drawing nodes
                bottomSheetNode.body.root.visibility = VISIBLE
                val materialVisibility = if (node is MaterialNode) VISIBLE else GONE
                setOfMaterialViews.forEach { it.visibility = materialVisibility }
                val cloudAnchorVisibility = if (node is CloudAnchor) VISIBLE else GONE
                setOfCloudAnchorViews.forEach { it.visibility = cloudAnchorVisibility }
                val measureVisibility = if (node is Measure) VISIBLE else GONE
                setOfMeasureViews.forEach { it.visibility = measureVisibility }
                nodeSheetBehavior.state = STATE_EXPANDED
                if (sceneBehavior.state != STATE_COLLAPSED) {
                    sceneBehavior.state = STATE_COLLAPSED
                    bottomSheetScene.root.tag = true
                }
            }
            else -> Unit
        }
    }
}

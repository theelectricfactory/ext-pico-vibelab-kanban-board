package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The packed Spatial Editor scene, in `app/src/main/assets/`. */
private const val SCENE_BUNDLE = "editor-asset.bundle"

/** The scene's key in that bundle: `runtimeSceneKey` in `editor-asset.scenes.json`. */
private const val SCENE_NAME = "Scenes/MyScene"

/**
 * Loads the scene authored in Spatial Editor, from the project in the `editor-asset` folder.
 *
 * The bundle is packed ahead of time and included in the app's assets, so the build does not need
 * Spatial Editor; after editing the scene, it has to be packed again. Load off the main thread, and
 * close the bundle straight after — the [Entity] outlives the handle.
 *
 * Every call returns a fresh [Entity], so each caller owns its own copy.
 */
internal suspend fun loadEditorScene(): Entity {
    val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
    val scene = Entity.loadSuspend(modelName = SCENE_NAME, bundle = bundle)
    bundle.close()
    return scene
}

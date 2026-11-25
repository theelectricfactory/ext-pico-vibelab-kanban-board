package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One sound effect, played as spatial audio from a point in the scene.
 *
 * **Its own silent entity.** A sound never rides the thing it is about: the trash is scaled to 0 the
 * moment a note is dropped on it, and the note is destroyed a third of a second later — either would
 * cut the sound off. The entity carries an [ObjectAudioComponent] and nothing else, so nothing shrinks
 * or destroys it mid-play. The caller decides where it hangs: straight in the volume for a fixed
 * source (the trash), or under a board's anchor for one that moves across that board ([playAt]).
 *
 * **One controller, played again and again.** The SDK hands back the same controller for the same
 * resource until it is closed, recommends holding it for repeated playback, and caps an app at 40
 * object-audio controllers — so it is prepared once and rewound on each play.
 *
 * Nothing happens until [load] and [prepare] have both run, so playing early is a silent no-op
 * rather than a crash. Controller and resource are `Closeable`: [HomeVolume] calls [close].
 */
internal class SpatialSound(private val clip: SoundClip) {
    private var resource: AudioResource? = null
    private var controller: AudioPlayerController? = null
    private var source: Entity? = null

    /**
     * Loads the clip off the main thread and returns the silent entity it plays from. Parent the
     * entity where the sound belongs, then call [prepare] with it. Null if the file cannot be
     * loaded, in which case the sound is simply never heard.
     */
    suspend fun load(): Entity? {
        val loaded =
            try {
                withContext(Dispatchers.IO) {
                    AudioResource.load(clip.name, clip.path, LoadType.FROM_ASSETS)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not load ${clip.path}", e)
                return null
            }
        resource = loaded
        return Entity().apply {
            setName("sound_${clip.name}")
            // Defaults: omnidirectional, falling off with distance like a real source would.
            components.set(ObjectAudioComponent(volume = clip.volume))
        }
    }

    /** Readies playback on [entity], the one [load] returned, once it is in the scene. */
    fun prepare(entity: Entity) {
        val sound = resource ?: return
        controller = entity.prepareAudio(sound).takeIf { it.valid }
        source = entity
        if (controller == null) Log.e(TAG, "Could not prepare ${clip.path}")
    }

    /** Plays from the start — even if the previous play is still ringing. */
    fun play() {
        val player = controller ?: return
        player.seekTo(0L)
        if (!player.isPlaying()) player.play()
    }

    /** Moves the source to [position], in its parent's frame, then [play]s. */
    fun playAt(position: Vector3) {
        source?.components?.get(TransformComponent::class.java)?.setPosition(position)
        play()
    }

    fun close() {
        controller?.close()
        controller = null
        resource?.close()
        resource = null
        source = null
    }
}

/**
 * A sound file and how loud it plays. [name] is the SDK's key for the loaded resource, so each clip
 * needs its own even while several share one file.
 */
internal class SoundClip(val name: String, val path: String, val volume: Float = 1f)

/*
 * The app's sounds, from the files in `assets/audio/`. Object audio is mono-only; stereo files are
 * downmixed automatically.
 */

/** A new note appearing on To Do — heard from where it lands. */
internal val STICKY_CREATE_SOUND = SoundClip(name = "create", path = "asset://audio/create.wav")

/** A carried note arriving over the trash — heard from the trash. Not played on the way out. */
internal val TRASH_ENTER_SOUND = SoundClip(name = "trash_enter", path = "asset://audio/trash_enter.wav")

/** A note let go over the trash — heard from the trash. */
internal val TRASH_DELETE_SOUND = SoundClip(name = "delete", path = "asset://audio/delete.wav")

/**
 * A note let go anywhere but the trash — on a board or loose — heard from where it was left. Not
 * played on a cancelled drag. Shares `create.wav` with [STICKY_CREATE_SOUND] on purpose.
 */
internal val STICK_SOUND = SoundClip(name = "stick", path = "asset://audio/create.wav")

/**
 * A note brought up close by a tap — heard from the front centre of the volume, where it goes. See
 * [StickyFocus].
 */
internal val STICKY_ZOOM_IN_SOUND = SoundClip(name = "zoom_in", path = "asset://audio/zoom_in.wav")

/** A note up close sent back to its board — heard from where it was, up close. */
internal val STICKY_ZOOM_OUT_SOUND = SoundClip(name = "zoom_out", path = "asset://audio/zoom_out.wav")

/**
 * A note let go over no board, flying back to where it was picked up — heard from where it lands.
 * Played instead of [STICK_SOUND] for that drop. See [sendHome].
 */
internal val STICKY_RETURN_SOUND = SoundClip(name = "return", path = "asset://audio/return.wav")

/** A lane's notes aligned into a grid — heard from the middle of that board. */
internal val STICKY_ALIGN_SOUND = SoundClip(name = "align", path = "asset://audio/align.wav")

/** Every board put back to the default layout — heard from the Ideas board, where it was asked for. */
internal val LAYOUT_RESET_SOUND = SoundClip(name = "reset_layout", path = "asset://audio/reset_layout.wav")

private const val TAG = "SpatialSound"

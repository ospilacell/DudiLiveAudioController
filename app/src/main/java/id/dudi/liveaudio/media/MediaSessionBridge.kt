package id.dudi.liveaudio.media

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService

data class PlayerInfo(val packageName:String,val title:String,val artist:String,val actions:Long,val state:Int)

enum class MediaAction { PLAY, PAUSE, NEXT, PREVIOUS, STOP }
sealed class MediaResult { data object Sent:MediaResult(); data object NoSession:MediaResult(); data object Unsupported:MediaResult(); data class Failed(val message:String):MediaResult() }

class MediaSessionBridge: NotificationListenerService() {
 override fun onListenerConnected(){ super.onListenerConnected(); ActiveMedia.attach(this) }
 override fun onListenerDisconnected(){ ActiveMedia.detach(); super.onListenerDisconnected() }
}

object ActiveMedia {
 private const val TARGET_PACKAGE = "com.google.android.apps.youtube.music"
 @Volatile private var controllers:List<MediaController> = emptyList()
 @Volatile var selectedPackage:String? = TARGET_PACKAGE
 fun attach(service:NotificationListenerService){
  val manager=service.getSystemService(MediaSessionManager::class.java) ?: return
  val component=ComponentName(service,MediaSessionBridge::class.java)
  fun refresh(list:List<MediaController>?){ controllers=list?.filter { it.packageName == TARGET_PACKAGE } ?: emptyList(); selectedPackage=TARGET_PACKAGE }
  runCatching { refresh(manager.getActiveSessions(component)) }
  runCatching { manager.addOnActiveSessionsChangedListener({ refresh(it) },component,Handler(Looper.getMainLooper())) }
 }
 fun detach(){ controllers=emptyList() }
 fun players():List<PlayerInfo> = controllers.map { c -> val m=c.metadata; val s=c.playbackState; PlayerInfo(c.packageName,m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "(judul tidak tersedia)",m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "",s?.actions ?: 0L,s?.state ?: PlaybackState.STATE_NONE) }
 fun control(action:MediaAction):MediaResult {
  val c=controllers.firstOrNull { it.packageName==selectedPackage } ?: return MediaResult.NoSession
  val flag=when(action){MediaAction.PLAY->PlaybackState.ACTION_PLAY;MediaAction.PAUSE->PlaybackState.ACTION_PAUSE;MediaAction.NEXT->PlaybackState.ACTION_SKIP_TO_NEXT;MediaAction.PREVIOUS->PlaybackState.ACTION_SKIP_TO_PREVIOUS;MediaAction.STOP->PlaybackState.ACTION_STOP}
  if((c.playbackState?.actions ?: 0L) and flag == 0L) return MediaResult.Unsupported
  return runCatching { when(action){MediaAction.PLAY->c.transportControls.play();MediaAction.PAUSE->c.transportControls.pause();MediaAction.NEXT->c.transportControls.skipToNext();MediaAction.PREVIOUS->c.transportControls.skipToPrevious();MediaAction.STOP->c.transportControls.stop()}; MediaResult.Sent }.getOrElse { MediaResult.Failed(it.message ?: "Media control failed") }
 }
}

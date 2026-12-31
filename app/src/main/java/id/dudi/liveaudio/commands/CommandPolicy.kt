package id.dudi.liveaudio.commands

enum class LiveRole { HOST, MODERATOR, DFAN, VIEWER }
enum class LiveCommand { PLAY, PAUSE, NEXT, PREVIOUS, STOP, PLAYLIST }
data class IncomingCommand(val userId:String,val role:LiveRole,val text:String,val atMs:Long)
data class AcceptedCommand(val command:LiveCommand,val role:LiveRole,val userId:String,val atMs:Long)
class CommandPolicy(val permissions:Map<LiveCommand,Set<LiveRole>> = mapOf(LiveCommand.PLAY to LiveRole.entries.toSet(),LiveCommand.NEXT to LiveRole.entries.toSet(),LiveCommand.PAUSE to setOf(LiveRole.HOST,LiveRole.MODERATOR),LiveCommand.PREVIOUS to setOf(LiveRole.HOST,LiveRole.MODERATOR),LiveCommand.STOP to setOf(LiveRole.HOST),LiveCommand.PLAYLIST to setOf(LiveRole.HOST,LiveRole.MODERATOR)),val userCooldownMs:Long=3000,val globalCooldownMs:Long=700,val maxQueue:Int=32)
class CommandGate(private val policy:CommandPolicy=CommandPolicy()){
 private val queue=ArrayDeque<AcceptedCommand>();private val userTimes=mutableMapOf<String,Long>();private var globalAt=Long.MIN_VALUE
 @Synchronized fun accept(input:IncomingCommand):Boolean{val command=when(input.text.trim().lowercase()){"!play"->LiveCommand.PLAY;"!pause"->LiveCommand.PAUSE;"!next"->LiveCommand.NEXT;"!prev"->LiveCommand.PREVIOUS;"!stop"->LiveCommand.STOP;"!playlist"->LiveCommand.PLAYLIST;else->return false};if(input.userId.isBlank()||input.role !in (policy.permissions[command]?:emptySet()))return false;val prev=userTimes[input.userId];if(prev!=null&&input.atMs-prev<policy.userCooldownMs)return false;if(globalAt!=Long.MIN_VALUE&&input.atMs-globalAt<policy.globalCooldownMs)return false;if(command==LiveCommand.STOP&&input.role==LiveRole.HOST)queue.clear();if(queue.size>=policy.maxQueue)queue.removeFirst();val accepted=AcceptedCommand(command,input.role,input.userId,input.atMs);if(input.role==LiveRole.HOST)queue.addFirst(accepted)else queue.addLast(accepted);userTimes[input.userId]=input.atMs;globalAt=input.atMs;return true}
 @Synchronized fun poll():AcceptedCommand?=if(queue.isEmpty())null else queue.removeFirst()
}

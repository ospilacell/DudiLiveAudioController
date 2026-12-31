package id.dudi.liveaudio.commands

import org.junit.Assert.*
import org.junit.Test

class CommandPolicyTest {
    @Test fun playIsAvailableToAllRolesByDefault() {
        val gate = CommandGate()
        LiveRole.entries.forEachIndexed { index, role ->
            assertTrue(gate.accept(IncomingCommand("user-$index", role, "!play", 10_000L + index * 1_000L)))
        }
    }

    @Test fun pauseIsRestrictedToHostAndModerator() {
        val gate = CommandGate()
        assertFalse(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!pause", 10_000L)))
        assertFalse(gate.accept(IncomingCommand("fan", LiveRole.DFAN, "!pause", 12_000L)))
        assertTrue(gate.accept(IncomingCommand("mod", LiveRole.MODERATOR, "!pause", 14_000L)))
    }

    @Test fun stopIsHostOnlyAndClearsPendingQueue() {
        val gate = CommandGate()
        assertTrue(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!play", 10_000L)))
        assertFalse(gate.accept(IncomingCommand("viewer2", LiveRole.VIEWER, "!stop", 12_000L)))
        assertTrue(gate.accept(IncomingCommand("host", LiveRole.HOST, "!stop", 14_000L)))
        assertEquals(LiveCommand.STOP, gate.poll()?.command)
        assertNull(gate.poll())
    }

    @Test fun userAndGlobalCooldownsRejectRapidDuplicates() {
        val gate = CommandGate()
        assertTrue(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!next", 10_000L)))
        assertFalse(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!next", 12_000L)))
        assertFalse(gate.accept(IncomingCommand("other", LiveRole.VIEWER, "!next", 10_500L)))
        assertTrue(gate.accept(IncomingCommand("other", LiveRole.VIEWER, "!next", 11_000L)))
    }

    @Test fun unknownCommandsAreIgnored() {
        val gate = CommandGate()
        assertFalse(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "lagu dong", 10_000L)))
        assertNull(gate.poll())
    }
}

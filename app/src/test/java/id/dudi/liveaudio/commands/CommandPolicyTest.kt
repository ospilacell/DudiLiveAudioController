package id.dudi.liveaudio.commands

import org.junit.Assert.*
import org.junit.Test

class CommandPolicyTest {
    @Test fun unknownAndBlankUserCommandsAreRejected() {
        val gate = CommandGate()
        assertFalse(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "hello", 1_000)))
        assertFalse(gate.accept(IncomingCommand(" ", LiveRole.HOST, "!play", 2_000)))
        assertEquals(0, gate.queuedCount())
    }

    @Test fun rolePermissionsAreEnforced() {
        val gate = CommandGate()
        assertFalse(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!stop", 1_000)))
        assertTrue(gate.accept(IncomingCommand("host", LiveRole.HOST, "!stop", 2_000)))
        assertEquals(LiveCommand.STOP, gate.poll()?.command)
    }

    @Test fun userAndGlobalCooldownsAreEnforced() {
        val gate = CommandGate()
        assertTrue(gate.accept(IncomingCommand("a", LiveRole.HOST, "!play", 1_000)))
        assertFalse(gate.accept(IncomingCommand("a", LiveRole.HOST, "!next", 4_000)))
        assertFalse(gate.accept(IncomingCommand("b", LiveRole.HOST, "!play", 1_500)))
        assertTrue(gate.accept(IncomingCommand("b", LiveRole.HOST, "!play", 4_000)))
    }

    @Test fun hostCommandsArePrioritized() {
        val gate = CommandGate()
        assertTrue(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!play", 1_000)))
        assertTrue(gate.accept(IncomingCommand("host", LiveRole.HOST, "!next", 1_700)))
        assertEquals(LiveCommand.NEXT, gate.poll()?.command)
        assertEquals(LiveCommand.PLAY, gate.poll()?.command)
    }

    @Test fun hostStopClearsPendingQueue() {
        val gate = CommandGate()
        assertTrue(gate.accept(IncomingCommand("viewer", LiveRole.VIEWER, "!play", 1_000)))
        assertTrue(gate.accept(IncomingCommand("host", LiveRole.HOST, "!stop", 1_700)))
        assertEquals(1, gate.queuedCount())
        assertEquals(LiveCommand.STOP, gate.poll()?.command)
        assertNull(gate.poll())
    }

    @Test fun queueDropsOldestWhenAtCapacity() {
        val gate = CommandGate(CommandPolicy(maxQueue = 2, globalCooldownMs = 0))
        assertTrue(gate.accept(IncomingCommand("a", LiveRole.HOST, "!play", 1_000)))
        assertTrue(gate.accept(IncomingCommand("b", LiveRole.HOST, "!next", 1_001)))
        assertTrue(gate.accept(IncomingCommand("c", LiveRole.HOST, "!pause", 1_002)))
        assertEquals(2, gate.queuedCount())
        assertEquals(LiveCommand.PAUSE, gate.poll()?.command)
        assertEquals(LiveCommand.NEXT, gate.poll()?.command)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroQueueCapacityIsRejected() {
        CommandPolicy(maxQueue = 0)
    }
}

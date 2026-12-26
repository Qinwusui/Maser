package xyz.liusui.maser.n2n

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import xyz.liusui.maser.n2n.network.*
import xyz.liusui.maser.n2n.ui.*

class RoomMethodTest {
    private val options = RoomEngineOptions(listOf(RoomEngineOption("n2n", true), RoomEngineOption("tailcat", true)))

    @Test fun formDefaultsToN2nAndSwitchingPreservesInput() {
        val form = options.createForm(hasGame = true).copy(name = "周末", password = "123", capacity = "50")
        assertEquals(RoomMethod.N2N, form.method)
        assertTrue(form.canCreate)
        val s = AppState(dialog = Dialog.CREATE, roomForm = form)
        val changed = reduceApp(s, IntentM.SelectRoomMethod(RoomMethod.TAILCAT))
        assertEquals(form.copy(method = RoomMethod.TAILCAT), changed.roomForm)
        assertFalse(changed.roomForm.canCreate)
        assertEquals(s, reduceApp(changed, IntentM.SelectRoomMethod(RoomMethod.N2N)))
        assertEquals(RoomMethod.TAILCAT, options.copy(defaultEngine = "tailcat").createForm(true).method)
    }

    @Test fun availabilityAndCapacityBelongToChosenEngine() {
        val n2n = options.createForm(false)
        assertTrue(n2n.canCreate)
        assertFalse(n2n.copy(method = RoomMethod.TAILCAT).canCreate)
        for (method in RoomMethod.entries) {
            val f = n2n.copy(hasGame = true, method = method)
            val range = if (method == RoomMethod.N2N) 1..100 else 2..40
            for (value in listOf(0, 1, 2, 40, 41, 100, 101)) {
                assertEquals(value in range, f.copy(capacity = value.toString()).canCreate)
            }
            assertTrue(f.canCreate)
            assertFalse(f.copy(available = emptySet()).canCreate)
        }
    }

    @Test fun joinAndRoomManagementCannotSwitchEngines() {
        val action = IntentM.SelectRoomMethod(RoomMethod.TAILCAT)
        for (dialog in listOf(null, Dialog.JOIN, Dialog.DETAIL)) {
            val before = AppState(dialog = dialog, roomForm = options.createForm(true))
            assertEquals(before, reduceApp(before, action))
        }
        val s = AppState(dialog = Dialog.CREATE, roomForm = options.createForm(true).copy(available = setOf(RoomMethod.N2N)))
        assertEquals(s, reduceApp(s, action))
        assertFalse(wire.encodeToString(UpdateRoomSettings(maxMembers = 10)).contains("engineId"))
    }

    @Test fun selectedEngineIsSentOnCreate() {
        for (method in RoomMethod.entries) {
            val obj = wire.parseToJsonElement(wire.encodeToString(CreateRoom(name = "周末", engineId = method.id))).jsonObject
            assertEquals(setOf("name", "engineId"), obj.keys)
            assertEquals(method.id, obj.getValue("engineId").jsonPrimitive.content)
        }
    }
}

package xyz.liusui.maser.n2n

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import xyz.liusui.maser.n2n.vpn.matchedProxyApps
import xyz.liusui.maser.n2n.data.*
import xyz.liusui.maser.n2n.network.*
import xyz.liusui.maser.n2n.ui.*

@OptIn(ExperimentalCoroutinesApi::class)
class StateAndSessionTest {
    private val user = User("id", "test@example.invalid", "测试", "user", "active", "2026-12-22T00:00:00Z")
    private val session = Session("access1", "refresh1", 0, user, "session1")
    private class MemorySession(initial: Session) : SessionStore {
        override val session = MutableStateFlow<Session?>(initial)
        override suspend fun getSession() = session.value
        override suspend fun putSession(session: Session?) { this.session.value = session }
    }

    @Test fun concurrentUnauthorizedRequestsRotateRefreshTokenOnlyOnce() = runTest {
        val store = MemorySession(session)
        var rotations = 0
        val refresh = RefreshGate(store) { token ->
            assertEquals("refresh1", token); rotations++; delay(100)
            Tokens("access2", "refresh2", 120, 360, user)
        }
        val results = (1..40).map { async { refresh.afterUnauthorized(session) } }.awaitAll()
        assertEquals(1, rotations)
        assertTrue(results.all { it?.refreshToken == "refresh2" && it.generation == session.generation })
    }

    @Test fun tokenReuseClearsSessionAndNotifiesObserversOnce() = runTest {
        val store = MemorySession(session)
        var rotations = 0
        val refresh = RefreshGate(store) { rotations++; delay(20); throw ApiFailure(401, "TOKEN_REUSED") }
        val event = async(start = CoroutineStart.UNDISPATCHED) { refresh.authExpired.first() }
        assertTrue((1..5).map { async { refresh.afterUnauthorized(session) } }.awaitAll().all { it == null })
        event.await(); assertNull(store.session.value); assertEquals(1, rotations)
    }

    @Test fun oldUnauthorizedResponseCannotRefreshNewSession() = runTest {
        val store = MemorySession(session.copy(generation = "new-session"))
        val gate = RefreshGate(store) { error("Must not rotate") }
        assertNull(gate.afterUnauthorized(session)); assertNotNull(store.getSession())
    }

    @Test fun readOnlyProxyListNeverExpandsToGlobalOrToUnconfiguredApps() {
        val installed = setOf("example.installed", "example.unconfigured")
        assertEquals(listOf("example.installed"), matchedProxyApps(listOf("*", "example.missing", "example.installed", "example.installed"), installed::contains))
    }

    @Test fun sortGamesPlacesInstalledFirstAndFiltersDisabled() {
        val apps = listOf(
            ProxyApp("pkg.uninstalled", "未装游戏", true, category = "emulator", iconUrl = "/api/v1/icons/pkg.uninstalled.png"),
            ProxyApp("pkg.sandbox", "沙盒游戏", true, category = "sandbox"),
            ProxyApp("pkg.disabled", "已禁用", false, category = "racing"),
            ProxyApp("pkg.installed", "已装游戏", true, category = "party"),
        )
        val sorted = sortGames(apps, { it == "pkg.installed" }, { if (it == "pkg.installed") "泰拉瑞亚" else null })
        assertEquals(3, sorted.size)
        assertEquals("pkg.installed", sorted[0].packageName)
        assertEquals("泰拉瑞亚", sorted[0].label)
        assertEquals(GameCategory.PARTY, sorted[0].category)
        assertTrue(sorted[0].installed)
        assertEquals("pkg.sandbox", sorted[1].packageName)
        assertEquals(GameCategory.SANDBOX, sorted[1].category)
        assertEquals("pkg.uninstalled", sorted[2].packageName)
        assertEquals(GameCategory.EMULATOR, sorted[2].category)
        assertEquals("/api/v1/icons/pkg.uninstalled.png", sorted[2].iconUrl)
        assertFalse(sorted[2].installed)
        assertEquals(GameCategory.OTHER, GameCategory.fromKey("unknown_cat"))
        assertEquals("https://api.example.org/api/v1/icons/com.a.b.png", resolveIconUrl("https://api.example.org", "com.a.b", "/api/v1/icons/com.a.b.png"))
        assertEquals("https://api.example.org/api/v1/icons/com.a.b.png", resolveIconUrl("https://api.example.org/", "com.a.b", ""))
        assertEquals("https://cdn.example.com/icon.png", resolveIconUrl("https://api.example.org", "com.a.b", "https://cdn.example.com/icon.png"))
        assertNull(resolveIconUrl("https://api.example.org", "com.a.b", "http://insecure.example/x.png"))
    }

    @Test fun parsesAllSseEventsSafely() {
        assertEquals(ServerEvent.Connected, parseSseEvent("connected", """{"ok":true}"""))
        assertEquals(ServerEvent.RoomClosed("ABCD23", "已结束"), parseSseEvent("room_closed", """{"roomCode":"ABCD23","reason":"已结束"}"""))
        assertEquals(ServerEvent.MemberKicked("ABCD23", true, "拉黑"), parseSseEvent("member_kicked", """{"roomCode":"ABCD23","banned":true,"reason":"拉黑"}"""))
        assertEquals(ServerEvent.RoomUpdated("ABCD23"), parseSseEvent("room_updated", """{"roomCode":"ABCD23"}"""))
        assertEquals(ServerEvent.SessionRevoked("他端登录"), parseSseEvent("session_revoked", """{"reason":"他端登录"}"""))
        assertNull(parseSseEvent("unknown", "{}"))
        assertNull(parseSseEvent("room_closed", "not-json"))
    }

    @Test fun authRegistrationGateAndTabNormalization() {
        val closed = reduceApp(AppState(), IntentM.AuthTab(AuthPage.REGISTER))
        assertEquals(AuthPage.LOGIN, closed.auth.page)
        val cfg = Config(emptyList(), Features(true, true, true, true, false), Announcement(false, "", "", "info"), 1, 2, emptyList(), "")
        val available = reduceApp(closed.copy(config = cfg), IntentM.AuthTab(AuthPage.REGISTER))
        val code = reduceApp(available, IntentM.Edit(Field.CODE, "00a12345"))
        assertEquals(AuthPage.REGISTER, code.auth.page)
        assertEquals("001234", code.auth.code)
        assertEquals(Tab.GAMES, reduceApp(code, IntentM.Navigate(Tab.GAMES)).tab)
        assertEquals(Dialog.SKIN_LIBRARY, reduceApp(code, IntentM.Show(Dialog.SKIN_LIBRARY)).dialog)
        assertEquals("emulator", reduceApp(code, IntentM.SelectGameCategory("emulator")).selectedGameCategory)
    }
}

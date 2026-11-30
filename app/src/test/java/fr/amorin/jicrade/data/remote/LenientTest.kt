package fr.amorin.jicrade.data.remote

import fr.amorin.jicrade.data.remote.dto.OverrideRequest
import fr.amorin.jicrade.data.remote.dto.OverrideResponderDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LenientTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    @Test
    fun teamsFromWrappedObject() {
        val teams = json.decodeTeams(json.parseToJsonElement("""{"platformTeams":[{"teamId":"t1","teamName":"Red Team"}]}"""))
        assertEquals("Red Team", teams.single().teamName)
    }

    @Test
    fun teamsFromBareArray() {
        val teams = json.decodeTeams(json.parseToJsonElement("""[{"teamId":"t1","teamName":"Red Team"},{"teamId":"t2","teamName":"Blue"}]"""))
        assertEquals(listOf("t1", "t2"), teams.map { it.teamId })
    }

    @Test
    fun usersFromArrayOrPage() {
        val a = json.decodeUsers(json.parseToJsonElement("""[{"accountId":"u1","displayName":"Ann"}]"""))
        val b = json.decodeUsers(json.parseToJsonElement("""{"values":[{"accountId":"u1","displayName":"Ann"}],"total":1}"""))
        assertEquals(a, b)
        assertTrue(json.decodeUsers(json.parseToJsonElement("""{"message":"nope"}""")).isEmpty())
    }

    @Test
    fun overridesFromPageOrArray() {
        val item = """{"alias":"a1","responder":{"type":"user","id":"u1"},"startDate":"2026-12-04T08:00:00Z","endDate":"2026-12-04T17:00:00Z","rotationIds":null}"""
        val page = json.decodeOverrides(json.parseToJsonElement("""{"values":[$item],"links":{}}"""))
        val bare = json.decodeOverrides(json.parseToJsonElement("[$item]"))
        assertEquals(page, bare)
        assertEquals("u1", page.single().responder?.id)
    }

    @Test
    fun noOneOverrideOmitsResponderId() {
        val body = json.encodeToString(OverrideRequest.serializer(), OverrideRequest(OverrideResponderDto("noone"), "2026-12-04T08:00:00Z", "2026-12-04T17:00:00Z"))
        assertEquals("""{"responder":{"type":"noone"},"startDate":"2026-12-04T08:00:00Z","endDate":"2026-12-04T17:00:00Z"}""", body)
    }

    @Test
    fun userOverrideKeepsResponderType() {
        val body = json.encodeToString(OverrideRequest.serializer(), OverrideRequest(OverrideResponderDto("user", "u1"), "2026-12-04T08:00:00Z", "2026-12-04T17:00:00Z"))
        assertTrue(body.contains(""""responder":{"type":"user","id":"u1"}"""))
    }

    @Test
    fun overrideSendsRotationIdsOnlyWhenSet() {
        val body = json.encodeToString(OverrideRequest.serializer(), OverrideRequest(OverrideResponderDto("noone"), "a", "b", listOf("r1")))
        assertTrue(body.contains(""""rotationIds":["r1"]"""))
    }
}

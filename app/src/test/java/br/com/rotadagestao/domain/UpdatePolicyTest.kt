package br.com.rotadagestao.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdatePolicyTest {
    private val sha = "a".repeat(64)
    private fun rel(vc: Long, minSdk: Int = 26) = ReleaseInfo(vc, "1.3.0", "RotaDaGestao-build$vc.apk", sha, 22_000_000, minSdk, "Novidades")

    @Test
    fun decisoes() {
        assertEquals(UpdateDecision.AVAILABLE, UpdatePolicy.decide(3, rel(4), 34))
        assertEquals(UpdateDecision.UP_TO_DATE, UpdatePolicy.decide(4, rel(4), 34))
        assertEquals(UpdateDecision.DOWNGRADE, UpdatePolicy.decide(5, rel(4), 34))
        assertEquals(UpdateDecision.INCOMPATIBLE, UpdatePolicy.decide(3, rel(4, minSdk = 35), 30))
        assertEquals(UpdateDecision.INVALID, UpdatePolicy.decide(3, null, 34))
        assertEquals(UpdateDecision.INVALID, UpdatePolicy.decide(3, rel(4).copy(sha256 = "123"), 34))
    }

    @Test
    fun leUpdateJsonGeradoPeloGitHub() {
        val json = """{
          "versionCode": 12,
          "versionName": "1.3.0",
          "apk": "RotaDaGestao-build12.apk",
          "sha256": "${"AB".repeat(32)}",
          "size": 23068672,
          "minSdk": 26,
          "publishedAt": "2026-12-13T15:10:00Z",
          "notes": "- Backup automatico\n- Atualizador \"via GitHub\""
        }"""
        val r = UpdatePolicy.parseUpdateJson(json)!!
        assertEquals(12L, r.versionCode)
        assertEquals("ab".repeat(32), r.sha256)
        assertEquals("- Backup automatico\n- Atualizador \"via GitHub\"", r.notes)
        assertEquals("13/12/2026", UpdatePolicy.displayDate(r.publishedAt))
        assertEquals("22 MB", UpdatePolicy.displaySize(r.sizeBytes))
        assertNull(UpdatePolicy.parseUpdateJson("""{"versionName":"x"}"""))
    }

    @Test
    fun integridadeSha256() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", UpdatePolicy.sha256Hex("abc".toByteArray()))
    }
}

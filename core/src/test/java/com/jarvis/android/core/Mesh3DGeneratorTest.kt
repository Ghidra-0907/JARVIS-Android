package com.jarvis.android.core

import com.jarvis.android.core.math.Mesh3DGenerator
import com.jarvis.android.core.model.AutonomyLevel
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.PersonalizationConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class Mesh3DGeneratorTest {

    @Test
    fun `sphere mesh generates valid finite vertices normals and indices across quality levels`() {
        for (quality in GraphicsQuality.entries) {
            val mesh = Mesh3DGenerator.createSphere(0.58f, quality.sphereBands, quality.sphereBands + 6)
            assertTrue(mesh.vertexCount > 50)
            assertEquals(mesh.vertexCount * 3, mesh.vertices.size)
            assertEquals(mesh.vertexCount * 3, mesh.normals.size)
            assertTrue(mesh.indices.isNotEmpty())

            for (v in mesh.vertices) {
                assertTrue("Vertex coordinate must be finite", v.isFinite())
            }
            for (idx in mesh.indices) {
                val uIdx = idx.toInt() and 0xFFFF
                assertTrue("Index $uIdx out of range ${mesh.vertexCount}", uIdx < mesh.vertexCount)
            }
        }
    }

    @Test
    fun `torus orbital ring generates non-empty valid geometry`() {
        val torus = Mesh3DGenerator.createTorus(1.18f, 0.02f, 48, 12)
        assertTrue(torus.vertexCount > 100)
        assertTrue(torus.indices.size >= 48 * 12 * 6)
        assertTrue(torus.vertices.all { it.isFinite() })
    }

    @Test
    fun `particle field keeps every particle inside spherical shell bounds`() {
        val minR = 0.72f
        val maxR = 1.78f
        val count = 300
        val particles = Mesh3DGenerator.createParticleField(count, minR, maxR)
        assertEquals(count * 4, particles.size)

        for (i in 0 until count) {
            val x = particles[i * 4]
            val y = particles[i * 4 + 1]
            val z = particles[i * 4 + 2]
            val r = sqrt(x * x + y * y + z * z)
            assertTrue("Particle radius $r out of bounds [$minR, $maxR]", r in (minR - 0.02f)..(maxR + 0.02f))
        }
    }

    @Test
    fun `personalization config serializes and deserializes without loss`() {
        val original = PersonalizationConfig(
            assistantName = "JARVIS MK-II",
            autonomyLevel = AutonomyLevel.TRUSTED,
            cloudDataConsent = true
        )
        val encoded = Json.encodeToString(original)
        val decoded = Json.decodeFromString<PersonalizationConfig>(encoded)
        assertEquals(original, decoded)
    }
}

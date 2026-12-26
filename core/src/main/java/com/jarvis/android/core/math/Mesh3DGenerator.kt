package com.jarvis.android.core.math

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin 3D procedural geometry generator for JARVIS OpenGL ES 3.0 Hologram Core.
 * Generates real 3D meshes (positions + normals) for the energy sphere, orbital gimbal rings,
 * and volumetric spherical particle clouds.
 */
object Mesh3DGenerator {

    data class MeshData(
        val vertices: FloatArray, // x, y, z interleaved
        val normals: FloatArray,  // nx, ny, nz interleaved
        val indices: ShortArray,
        val vertexCount: Int
    )

    /**
     * Generates a UV sphere mesh with [stacks] and [slices] and radius [radius].
     */
    fun createSphere(radius: Float, stacks: Int, slices: Int): MeshData {
        val safeStacks = stacks.coerceIn(6, 64)
        val safeSlices = slices.coerceIn(8, 64)
        val vertexCount = (safeStacks + 1) * (safeSlices + 1)
        val vertices = FloatArray(vertexCount * 3)
        val normals = FloatArray(vertexCount * 3)

        var vIdx = 0
        for (i in 0..safeStacks) {
            val phi = PI * i / safeStacks
            val sinPhi = sin(phi).toFloat()
            val cosPhi = cos(phi).toFloat()

            for (j in 0..safeSlices) {
                val theta = 2.0 * PI * j / safeSlices
                val sinTheta = sin(theta).toFloat()
                val cosTheta = cos(theta).toFloat()

                val nx = cosTheta * sinPhi
                val ny = cosPhi
                val nz = sinTheta * sinPhi

                normals[vIdx] = nx
                normals[vIdx + 1] = ny
                normals[vIdx + 2] = nz

                vertices[vIdx] = nx * radius
                vertices[vIdx + 1] = ny * radius
                vertices[vIdx + 2] = nz * radius
                vIdx += 3
            }
        }

        val indexList = ShortArray(safeStacks * safeSlices * 6)
        var iIdx = 0
        for (i in 0 until safeStacks) {
            for (j in 0 until safeSlices) {
                val first = (i * (safeSlices + 1) + j).toShort()
                val second = (first + safeSlices + 1).toShort()

                indexList[iIdx++] = first
                indexList[iIdx++] = second
                indexList[iIdx++] = (first + 1).toShort()

                indexList[iIdx++] = second
                indexList[iIdx++] = (second + 1).toShort()
                indexList[iIdx++] = (first + 1).toShort()
            }
        }

        return MeshData(
            vertices = vertices,
            normals = normals,
            indices = indexList,
            vertexCount = vertexCount
        )
    }

    /**
     * Generates a 3D Torus ring in the XZ plane for orbital holographic gimbals.
     */
    fun createTorus(
        majorRadius: Float,
        minorRadius: Float,
        majorSegments: Int,
        minorSegments: Int
    ): MeshData {
        val majSeg = majorSegments.coerceIn(12, 96)
        val minSeg = minorSegments.coerceIn(6, 32)
        val vertexCount = (majSeg + 1) * (minSeg + 1)
        val vertices = FloatArray(vertexCount * 3)
        val normals = FloatArray(vertexCount * 3)

        var vIdx = 0
        for (i in 0..majSeg) {
            val u = 2.0 * PI * i / majSeg
            val cosU = cos(u).toFloat()
            val sinU = sin(u).toFloat()

            for (j in 0..minSeg) {
                val v = 2.0 * PI * j / minSeg
                val cosV = cos(v).toFloat()
                val sinV = sin(v).toFloat()

                val nx = cosU * cosV
                val ny = sinV
                val nz = sinU * cosV

                val x = (majorRadius + minorRadius * cosV) * cosU
                val y = minorRadius * sinV
                val z = (majorRadius + minorRadius * cosV) * sinU

                normals[vIdx] = nx
                normals[vIdx + 1] = ny
                normals[vIdx + 2] = nz

                vertices[vIdx] = x
                vertices[vIdx + 1] = y
                vertices[vIdx + 2] = z
                vIdx += 3
            }
        }

        val indices = ShortArray(majSeg * minSeg * 6)
        var iIdx = 0
        for (i in 0 until majSeg) {
            for (j in 0 until minSeg) {
                val first = (i * (minSeg + 1) + j).toShort()
                val second = (first + minSeg + 1).toShort()

                indices[iIdx++] = first
                indices[iIdx++] = second
                indices[iIdx++] = (first + 1).toShort()

                indices[iIdx++] = second
                indices[iIdx++] = (second + 1).toShort()
                indices[iIdx++] = (first + 1).toShort()
            }
        }

        return MeshData(vertices, normals, indices, vertexCount)
    }

    /**
     * Generates deterministic Fibonacci-distributed 3D particle coordinates in spherical shells
     * between [minRadius] and [maxRadius], returning [x, y, z, phase] per particle.
     */
    fun createParticleField(count: Int, minRadius: Float, maxRadius: Float): FloatArray {
        val safeCount = count.coerceIn(16, 2000)
        val data = FloatArray(safeCount * 4)
        val goldenAngle = PI * (3.0 - sqrt(5.0))

        for (i in 0 until safeCount) {
            val t = i.toFloat() / safeCount.toFloat()
            val yNorm = 1.0f - (i / (safeCount - 1.0f).coerceAtLeast(1f)) * 2.0f
            val rSlice = sqrt((1.0f - yNorm * yNorm).coerceAtLeast(0f))
            val theta = goldenAngle * i

            val shellMix = ((i * 37) % 100) / 100f
            val r = minRadius + (maxRadius - minRadius) * shellMix

            val idx = i * 4
            data[idx] = (cos(theta).toFloat() * rSlice) * r
            data[idx + 1] = yNorm * r
            data[idx + 2] = (sin(theta).toFloat() * rSlice) * r
            data[idx + 3] = t * (2f * PI.toFloat())
        }
        return data
    }
}

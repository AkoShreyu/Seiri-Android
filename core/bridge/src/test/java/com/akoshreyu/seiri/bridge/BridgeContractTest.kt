/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import com.akoshreyu.seiri.tags.SidecarDocument
import com.akoshreyu.seiri.tags.SidecarParser
import com.akoshreyu.seiri.tags.SidecarSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BridgeContractTest {
    private fun fixture(name: String): String {
        val candidates = listOf(
            File("docs/seiri-bridge/fixtures/$name"),
            File("../../docs/seiri-bridge/fixtures/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not find fixture $name from ${File(".").absolutePath}")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun infoPublicFixtureDeserializes() {
        val dto = BridgeJson.decodeFromString<BridgeInfoResponse>(fixture("info-public.json"))
        assertEquals("7b2a9d10-4c1e-4b88-9a2e-3c1f5d6e7a8b", dto.bridgeId)
        assertEquals("DESKTOP-SEIRI", dto.name)
        assertEquals(1, dto.protocol.min)
        assertEquals(1, dto.protocol.max)
        assertTrue(dto.pairingOpen)
        assertNull(dto.tagger)
    }

    @Test
    fun infoAuthedFixtureDeserializes() {
        val dto = BridgeJson.decodeFromString<BridgeInfoResponse>(fixture("info-authed.json"))
        assertFalse(dto.pairingOpen)
        assertEquals("1.0.0", dto.bridgeVersion)
        val tagger = dto.tagger
        assertNotNull(tagger)
        assertTrue(tagger!!.ready)
        assertEquals("DirectML", tagger.provider)
        assertEquals(1, tagger.models.size)
        assertEquals("wd-eva02-large-tagger-v3", tagger.models.first().id)
        assertEquals(448, dto.limits?.tagInputEdge)
        assertEquals(2000, dto.limits?.maxItemsPerJob)
        assertEquals(false, dto.backup?.allowed)
    }

    @Test
    fun pairFixturesDeserialize() {
        val req = BridgeJson.decodeFromString<PairRequest>(fixture("pair-request.json"))
        assertEquals("moto g45", req.deviceName)
        assertEquals("android", req.platform)

        val res = BridgeJson.decodeFromString<PairResponse>(fixture("pair-response.json"))
        assertEquals("d4e5f6a7-b8c9-4d0e-9f1a-2b3c4d5e6f70", res.deviceId)
        assertEquals("DESKTOP-SEIRI", res.bridgeName)
        assertEquals(1, res.protocol.max)
    }

    @Test
    fun createJobFixturesDeserialize() {
        val req = BridgeJson.decodeFromString<CreateJobRequest>(fixture("create-job-request.json"))
        assertEquals("Pictures/Reddit", req.source?.albumPath)
        assertEquals("android", req.options.profile)
        assertEquals("merge", req.options.policy)
        assertEquals(1, req.items.size)
        assertEquals(448, req.items.first().width)

        val res = BridgeJson.decodeFromString<CreateJobResponse>(fixture("create-job-response.json"))
        assertEquals("uploading", res.state)
        assertEquals(1_048_576, res.uploadChunkBytes)
        assertEquals(listOf("needUpload", "haveResult", "rejected"), res.items.map { it.state })
        assertEquals("unsupported_type", res.items.last().error)
    }

    @Test
    fun jobStatusAndResultsAndErrorFixturesDeserialize() {
        val status = BridgeJson.decodeFromString<JobStatusResponse>(fixture("job-status.json"))
        assertEquals("running", status.state)
        assertEquals(1300, status.counts.total)
        assertEquals(412, status.counts.tagged)
        assertEquals(415, status.lastSeq)

        val results = BridgeJson.decodeFromString<ResultsResponse>(fixture("results.json"))
        assertFalse(results.done)
        assertEquals(2, results.results.size)
        val tagged = results.results[0]
        assertEquals("tagged", tagged.status)
        assertEquals(4, tagged.tagCount)
        assertEquals("general", tagged.rating)
        val parsed = SidecarParser.parse(tagged.sidecar!!)
        assertEquals("general", parsed.rating)
        assertEquals(listOf("hatsune miku"), parsed.characters.map { it.name })
        assertEquals(listOf("1girl", "solo", "long hair", "smile"), parsed.general.map { it.name })
        // Golden check: Android serializer reproduces the fixture sidecar text byte-for-byte.
        assertEquals(tagged.sidecar, SidecarSerializer.serialize(SidecarDocument.fromParsed(parsed)))

        val failed = results.results[1]
        assertEquals("failed", failed.status)
        assertEquals("decode_failed", failed.error)
        assertEquals(false, failed.retryable)

        val error = BridgeJson.decodeFromString<BridgeErrorEnvelope>(fixture("error.json"))
        assertEquals("hash_mismatch", error.error.code)
        assertNull(error.error.retryAfterSec)
    }

    @Test
    fun ignoresUnknownFieldsPerVersioningRule() {
        val raw = BridgeJson.parseToJsonElement(fixture("info-public.json")) as JsonObject
        val extended = buildJsonObject {
            raw.forEach { (k, v) -> put(k, v) }
            put("futureField", JsonPrimitive("ignored"))
        }
        val decoded = BridgeJson.decodeFromString<BridgeInfoResponse>(extended.toString())
        assertEquals("DESKTOP-SEIRI", decoded.name)
    }
}

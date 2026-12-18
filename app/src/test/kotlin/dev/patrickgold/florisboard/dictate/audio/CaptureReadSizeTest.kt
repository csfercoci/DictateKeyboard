/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.audio

import kotlin.test.Test
import kotlin.test.assertEquals

class CaptureReadSizeTest {
    @Test
    fun shortFramesLimitBlockingReadsWithoutEnlargingSmallBuffers() {
        // At 16 kHz, 20 ms is 320 samples of 16 bits each.
        assertEquals(640, RecordingController.captureReadBytes(4096, 20))
        assertEquals(320, RecordingController.captureReadBytes(320, 20))
    }

    @Test
    fun ordinaryRecordingsKeepTheNativeReadSize() {
        assertEquals(4096, RecordingController.captureReadBytes(4096, null))
    }
}

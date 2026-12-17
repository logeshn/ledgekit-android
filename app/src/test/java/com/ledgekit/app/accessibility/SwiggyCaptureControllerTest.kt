package com.ledgekit.app.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwiggyCaptureControllerTest {

    @Test
    fun captureSessionLifecycle_tracksSeenAndNewOrdersCleanly() {
        SwiggyCaptureController.setServiceConnected(true)
        assertTrue(SwiggyCaptureController.state.value.serviceConnected)

        SwiggyCaptureController.startCapture()
        assertTrue(SwiggyCaptureController.state.value.isCapturing)
        assertEquals(0, SwiggyCaptureController.state.value.capturedThisSession)

        SwiggyCaptureController.recordBatch(listOf("ord-1", "ord-2"), newlyAdded = 2)
        SwiggyCaptureController.recordBatch(listOf("ord-2", "ord-3"), newlyAdded = 1)
        assertEquals(3, SwiggyCaptureController.state.value.capturedThisSession)
        assertEquals(3, SwiggyCaptureController.state.value.newlyAddedThisSession)

        SwiggyCaptureController.stopCapture("Done")
        assertFalse(SwiggyCaptureController.state.value.isCapturing)

        SwiggyCaptureController.setServiceConnected(false)
        assertFalse(SwiggyCaptureController.state.value.serviceConnected)
    }
}

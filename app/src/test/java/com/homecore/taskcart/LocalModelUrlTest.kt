package com.homecore.taskcart

import com.homecore.taskcart.assist.LocalModelManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelUrlTest {

    @Test
    fun isAllowedModelUrlAcceptsHttpsAndValidLanIpAndRejectsSpoofedHosts() {
        assertTrue(LocalModelManager.isAllowedModelUrl("https://huggingface.co/model/gemma.task"))
        assertTrue(LocalModelManager.isAllowedModelUrl("http://192.168.0.56:8090/models/gemma.task"))
        assertTrue(LocalModelManager.isAllowedModelUrl("http://192.168.255.1/m.litertlm"))

        assertFalse(LocalModelManager.isAllowedModelUrl("http://192.168.evil.com/model.task"))
        assertFalse(LocalModelManager.isAllowedModelUrl("http://192.168.0.999/model.task"))
        assertFalse(LocalModelManager.isAllowedModelUrl("http://example.com/model.task"))
        assertFalse(LocalModelManager.isAllowedModelUrl("file:///sdcard/model.task"))
        assertFalse(LocalModelManager.isAllowedModelUrl("https:///missing-host.task"))
    }
}

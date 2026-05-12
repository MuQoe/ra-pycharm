package com.muqoe.rapycharm

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class RaPluginTest : BasePlatformTestCase() {

    fun testPluginLoads() {
        val factory = RaToolWindowFactory()
        assertNotNull(factory)
    }

    fun testBundleResolvesKeys() {
        val title = RaBundle["toolwindow.title"]
        assertTrue("Expected non-empty bundle value, got '$title'", title.isNotBlank())
    }
}

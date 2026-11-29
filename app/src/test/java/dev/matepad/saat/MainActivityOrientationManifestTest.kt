package dev.matepad.saat

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class MainActivityOrientationManifestTest {
    private fun mainActivityElement(): Element {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.isFile }
            ?: error("AndroidManifest.xml bulunamadı; çalışma dizini: ${File("").absolutePath}")

        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(manifestFile)
        val activities = doc.getElementsByTagName("activity")
        for (i in 0 until activities.length) {
            val element = activities.item(i) as Element
            val name = element.getAttributeNS(ANDROID_NS, "name")
            if (name == ".MainActivity" || name == "dev.matepad.saat.MainActivity") {
                return element
            }
        }
        error("Manifest içinde MainActivity bulunamadı.")
    }

    @Test
    fun `MainActivity sabit yon veya sensor kilidi asimi olmadan sistem otomatik dondurmesine uyar`() {
        val activity = mainActivityElement()
        val orientation = activity.getAttributeNS(ANDROID_NS, "screenOrientation").ifEmpty { null }
        assertTrue(
            "MainActivity screenOrientation değeri 'unspecified' veya tanımsız olmalı (mevcut: '$orientation').",
            orientation == null || orientation == "unspecified"
        )
    }

    @Test
    fun `MainActivity configChanges eklemeden yeniden yaratilmaya acik kalir`() {
        val activity = mainActivityElement()
        val configChanges = activity.getAttributeNS(ANDROID_NS, "configChanges").ifEmpty { null }
        assertNull("MainActivity için configChanges tanımlanmamalı.", configChanges)
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}

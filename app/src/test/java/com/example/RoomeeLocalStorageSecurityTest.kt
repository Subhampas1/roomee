package com.example

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import com.example.utils.OperationType
import com.example.utils.handleFirestoreError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomeeLocalStorageSecurityTest {

    private fun readXmlEvents(xmlResId: Int): String {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val parser = app.resources.getXml(xmlResId)
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                sb.append("<").append(parser.name)
                for (i in 0 until parser.attributeCount) {
                    sb.append(" ").append(parser.getAttributeName(i))
                        .append("=\"").append(parser.getAttributeValue(i)).append("\"")
                }
                sb.append(">")
            } else if (event == XmlPullParser.END_TAG) {
                sb.append("</").append(parser.name).append(">")
            }
            event = parser.next()
        }
        return sb.toString()
    }

    @Test
    fun manifestAndXmlConfigs_disableBackupPinSystemCertsAndExcludeDatastore() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        assertEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)

        val nscXml = readXmlEvents(R.xml.network_security_config)
        assertTrue(nscXml.contains("cleartextTrafficPermitted=\"false\""))
        assertTrue(nscXml.contains("src=\"system\""))

        val backupXml = readXmlEvents(R.xml.backup_rules)
        assertTrue(backupXml.contains("roomee_user_prefs.preferences_pb"))

        val extractionXml = readXmlEvents(R.xml.data_extraction_rules)
        assertTrue(extractionXml.contains("roomee_user_prefs.preferences_pb"))
        assertTrue(extractionXml.contains("<cloud-backup>"))
        assertTrue(extractionXml.contains("<device-transfer>"))
    }

    @Test
    fun firestoreErrorHandler_returnsValidDiagnosticPayloadWithoutCrash() {
        val json = handleFirestoreError(
            exception = RuntimeException("PERMISSION_DENIED"),
            operationType = OperationType.GET,
            path = "users/victim@roomee.com"
        )
        assertTrue(json.contains("PERMISSION_DENIED"))
        assertFalse(json.isBlank())
    }
}

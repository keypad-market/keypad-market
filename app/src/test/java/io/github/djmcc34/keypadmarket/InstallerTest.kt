package io.github.djmcc34.keypadmarket

import android.content.pm.PackageInstaller
import java.io.IOException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallerTest {
    @Test
    fun blockedInstallsSayBlocked() {
        assertTrue("blocked" in statusMessage(PackageInstaller.STATUS_FAILURE_BLOCKED, null))
        assertTrue("blocked" in errorMessage(SecurityException("User restriction")))
    }

    @Test
    fun uninstallResultsAreClear() {
        assertEquals("Uninstalled.", uninstallMessage(PackageInstaller.STATUS_SUCCESS, null))
        assertTrue("cancelled" in uninstallMessage(PackageInstaller.STATUS_FAILURE_ABORTED, null))
        assertTrue("DELETE_X" in uninstallMessage(PackageInstaller.STATUS_FAILURE, "DELETE_X"))
    }

    @Test
    fun messagesKeepTheSystemDetail() {
        assertEquals("Installed.", statusMessage(PackageInstaller.STATUS_SUCCESS, "INSTALL_SUCCEEDED"))
        assertTrue("INSTALL_X" in statusMessage(PackageInstaller.STATUS_FAILURE_CONFLICT, "INSTALL_X"))
        assertTrue("404" in errorMessage(IOException("The server answered with error 404.")))
        assertTrue("no internet" in errorMessage(UnknownHostException("host")))
    }
}

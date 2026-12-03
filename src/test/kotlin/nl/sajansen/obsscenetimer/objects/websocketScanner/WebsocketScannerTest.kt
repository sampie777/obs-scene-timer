package nl.sajansen.obsscenetimer.objects.websocketScanner

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebsocketScannerTest {

    @Test
    fun testIsLocalSubnetAddressSupportsPrivateSubnets() {
        assertTrue(WebsocketScanner.isLocalSubnetAddress("192.168.0.1"))
        assertTrue(WebsocketScanner.isLocalSubnetAddress("192.168.255.254"))
        assertTrue(WebsocketScanner.isLocalSubnetAddress("10.0.0.1"))
        assertTrue(WebsocketScanner.isLocalSubnetAddress("10.255.12.34"))
        assertTrue(WebsocketScanner.isLocalSubnetAddress("172.16.0.1"))
        assertTrue(WebsocketScanner.isLocalSubnetAddress("172.24.10.5"))
        assertTrue(WebsocketScanner.isLocalSubnetAddress("172.31.255.254"))

        assertFalse(WebsocketScanner.isLocalSubnetAddress("172.15.0.1"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("172.32.0.1"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("127.0.0.1"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("169.254.1.1"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("8.8.8.8"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("192.169.1.1"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("fe80::1"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("invalid"))
        assertFalse(WebsocketScanner.isLocalSubnetAddress("10.0.0.256"))
    }

    @Test
    fun testBuildTargetIpsIncludesBroadSubnetsAndSkips255() {
        val scanner = WebsocketScanner()
        val targets = scanner.buildTargetIps(
            listOf(
                "127.0.0.1",
                "10.0.1.42",
                "10.0.1.99",
                "172.16.5.12",
                "172.15.5.12",
                "192.168.1.10",
                "fe80::1",
            )
        )

        assertEquals("localhost", targets.first())
        // localhost + 3 distinct /24 subnets * 254 hosts
        assertEquals(1 + 3 * 254, targets.size)

        assertTrue(targets.contains("10.0.1.1"))
        assertTrue(targets.contains("10.0.1.254"))
        assertFalse(targets.contains("10.0.1.0"))
        assertFalse(targets.contains("10.0.1.255"))

        assertTrue(targets.contains("172.16.5.1"))
        assertTrue(targets.contains("172.16.5.254"))
        assertFalse(targets.contains("172.16.5.255"))

        assertTrue(targets.contains("192.168.1.1"))
        assertTrue(targets.contains("192.168.1.254"))
        assertFalse(targets.contains("192.168.1.255"))

        assertFalse(targets.contains("172.15.5.1"))
    }

    @Test
    fun testScanFindsLocalhostOnCustomPort() = runBlocking {
        ServerSocket(0).use { serverSocket ->
            val port = serverSocket.localPort
            val discovered = mutableListOf<ScanResult>()
            val scanner = WebsocketScanner(
                onResult = { discovered.add(it) },
                timeout = 200,
                port = port,
                networkIpProvider = { emptyList() },
            )

            val results = scanner.scan()

            assertEquals(1, results.size)
            assertEquals("localhost", results.first().ip)
            assertEquals(port, results.first().port)
            assertTrue(results.first().open)
            assertEquals(1, discovered.size)
        }
    }

    @Test
    fun testScanSupportsCoroutineCancellation() = runBlocking {
        val scanner = WebsocketScanner(
            timeout = 5000,
            port = 4455,
            networkIpProvider = { listOf("10.255.254.1") },
        )

        var caughtCancellation = false
        val job = launch {
            try {
                scanner.scan()
            } catch (e: CancellationException) {
                caughtCancellation = true
                throw e
            }
        }

        delay(50)
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(caughtCancellation)
    }
}

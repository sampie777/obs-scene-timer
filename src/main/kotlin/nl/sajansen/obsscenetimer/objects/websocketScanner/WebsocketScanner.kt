package nl.sajansen.obsscenetimer.objects.websocketScanner

import org.slf4j.LoggerFactory
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future


class ScanResult(
    val ip: String,
    val port: Int,
    val open: Boolean,
    val hostName: String? = null
) {
    override fun toString(): String = "${ip}:${port} (${hostName})"
}


class WebsocketScanner(
    private val onStatus: (String) -> Unit = {},
    private val onResult: (ScanResult) -> Unit = {},
    private val timeout: Int = 200,
    private val port: Int = 4455
) {
    private val logger = LoggerFactory.getLogger(WebsocketScanner::class.java.name)

    private val threadPoolSize = 20

    fun scan(): List<ScanResult> {
        logger.info("Creating websocket scanner with timeout: $timeout ms for ports: $port")
        val networkIpAddresses = getNetworkIpAddresses()

        val localNetworkIpAddresses = networkIpAddresses
            .filter { it.startsWith("192.168.") }
            .distinct()

        val es: ExecutorService = Executors.newFixedThreadPool(threadPoolSize)
        try {
            val scanResultFutures: ArrayList<Future<ScanResult>> = scanIpAddresses(es, localNetworkIpAddresses)

            onStatus("Filtering scan results")
            val addressesFound = scanResultFutures
                .map { it.get() }
                .filter { it.open }

            if (addressesFound.isEmpty()) {
                logger.info("No open websockets found")
                return addressesFound
            }

            return addressesFound
        } finally {
            es.shutdownNow()
        }
    }

    private fun getNetworkIpAddresses(): List<String> {
        logger.info("Getting network IP addresses from host")
        onStatus("Getting network IP addresses")
        val networkIpAddresses = ArrayList<String>()

        NetworkInterface.getNetworkInterfaces()
            .iterator()
            .forEach { networkInterface ->
                networkInterface.inetAddresses
                    .iterator()
                    .forEach { networkIpAddresses.add(it.hostAddress) }
            }

        return networkIpAddresses
    }

    private fun scanIpAddresses(
        es: ExecutorService,
        localNetworkIpAddresses: List<String>
    ): ArrayList<Future<ScanResult>> {
        val scanResultFutures: ArrayList<Future<ScanResult>> = ArrayList()

        // Try localhost first
        scanResultFutures.add(scanAddressPort(es, "localhost", port, timeout))

        // Try IP addresses
        localNetworkIpAddresses
            .map { it.substringBeforeLast(".") }
            .distinct()
            .forEach {
                logger.info("Scanning IP addresses for IP range: $it.*")
                for (ip in 1..255) {
                    scanResultFutures.add(scanAddressPort(es, "$it.$ip", port, timeout))
                }
            }
        es.shutdown()
        return scanResultFutures
    }

    private fun scanAddressPort(es: ExecutorService, ip: String, port: Int, timeout: Int): Future<ScanResult> {
        return es.submit(Callable {
            try {
                logger.debug("Probing: $ip:$port")
                onStatus("Probing: $ip:$port")

                val inetSocketAddress = InetSocketAddress(ip, port)
                Socket().use { socket ->
                    socket.connect(inetSocketAddress, timeout)
                }

                val scanResult = ScanResult(ip, port, true, inetSocketAddress.hostName)
                logger.info("Found websocket on: $scanResult")
                onResult(scanResult)

                return@Callable scanResult
            } catch (ex: Exception) {
                return@Callable ScanResult(ip, port, false)
            }
        })
    }
}
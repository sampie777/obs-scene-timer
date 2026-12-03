package nl.sajansen.obsscenetimer.objects.websocketScanner

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.slf4j.LoggerFactory
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket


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
    private val port: Int = 4455,
    private val networkIpProvider: (() -> List<String>)? = null,
) {
    private val logger = LoggerFactory.getLogger(WebsocketScanner::class.java.name)

    private val threadPoolSize = 20

    suspend fun scan(): List<ScanResult> = coroutineScope {
        ensureActive()
        logger.info("Creating websocket scanner with timeout: $timeout ms for ports: $port")
        val networkIpAddresses = networkIpProvider?.invoke() ?: getNetworkIpAddresses()
        ensureActive()

        val targetIps = buildTargetIps(networkIpAddresses)
        val semaphore = Semaphore(threadPoolSize)

        val scanResults = targetIps.map { ip ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    ensureActive()
                    probeAddressPort(ip, port, timeout)
                }
            }
        }.awaitAll()

        ensureActive()
        onStatus("Filtering scan results")
        val addressesFound = scanResults.filter { it.open }

        if (addressesFound.isEmpty()) {
            logger.info("No open websockets found")
            return@coroutineScope addressesFound
        }

        addressesFound
    }

    private fun getNetworkIpAddresses(): List<String> {
        logger.info("Getting network IP addresses from host")
        onStatus("Getting network IP addresses")
        val networkIpAddresses = ArrayList<String>()

        NetworkInterface.getNetworkInterfaces()
            ?.iterator()
            ?.forEach { networkInterface ->
                networkInterface.inetAddresses
                    .iterator()
                    .forEach { networkIpAddresses.add(it.hostAddress) }
            }

        return networkIpAddresses
    }

    internal fun buildTargetIps(networkIpAddresses: List<String>): List<String> {
        val targets = ArrayList<String>()
        // Try localhost first
        targets.add("localhost")

        // Try local private IPv4 /24 subnets (skipping .0 and .255)
        networkIpAddresses
            .filter { isLocalSubnetAddress(it) }
            .map { it.substringBeforeLast(".") }
            .distinct()
            .forEach { prefix ->
                logger.info("Scanning IP addresses for IP range: $prefix.*")
                for (host in 1..254) {
                    targets.add("$prefix.$host")
                }
            }

        return targets
    }

    private suspend fun probeAddressPort(ip: String, port: Int, timeout: Int): ScanResult {
        currentCoroutineContext().ensureActive()
        logger.debug("Probing: $ip:$port")
        onStatus("Probing: $ip:$port")

        val socket = Socket()
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { socket.close() }
            }
        }
        return try {
            socket.use { s ->
                val inetSocketAddress = InetSocketAddress(ip, port)
                s.connect(inetSocketAddress, timeout)

                val scanResult = ScanResult(ip, port, true, inetSocketAddress.hostName)
                logger.info("Found websocket on: $scanResult")
                onResult(scanResult)

                scanResult
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            currentCoroutineContext().ensureActive()
            ScanResult(ip, port, false)
        } finally {
            cancelHandle?.dispose()
        }
    }

    companion object {
        internal fun isLocalSubnetAddress(ip: String): Boolean {
            val parts = ip.split('.')
            if (parts.size != 4) return false

            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false

            val first = octets[0]
            val second = octets[1]
            return when {
                first == 10 -> true
                first == 172 && second in 16..31 -> true
                first == 192 && second == 168 -> true
                else -> false
            }
        }
    }
}
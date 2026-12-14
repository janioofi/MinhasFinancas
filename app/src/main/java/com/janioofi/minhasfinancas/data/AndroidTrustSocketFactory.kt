package com.janioofi.minhasfinancas.data

import java.net.InetAddress
import java.net.Socket
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory

class AndroidTrustSocketFactory : SSLSocketFactory() {
    private val delegate: SSLSocketFactory = SSLContext.getInstance("TLS").run {
        val certificate = CertificateFactory.getInstance("X.509").generateCertificate(
            ByteArrayInputStream(RAILWAY_ROOT_CA.toByteArray(Charsets.US_ASCII))
        )
        val trustStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("railway-root-ca", certificate)
        }
        val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(trustStore)
        }.trustManagers
        init(null, trustManagers, SecureRandom())
        socketFactory
    }

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket =
        delegate.createSocket(socket, host, port, autoClose)

    override fun createSocket(host: String, port: Int): Socket = delegate.createSocket(host, port)

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        delegate.createSocket(host, port, localHost, localPort)

    override fun createSocket(host: InetAddress, port: Int): Socket = delegate.createSocket(host, port)

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        delegate.createSocket(address, port, localAddress, localPort)

    private companion object {
        const val RAILWAY_ROOT_CA = """-----BEGIN CERTIFICATE-----
MIIBxTCCAUygAwIBAgIUF3ZrIohf/e5O/c1GHdirgEk3I4QwCgYIKoZIzj0EAwMw
EjEQMA4GA1UEAwwHcm9vdC1jYTAeFw0yNjEyMTMyMTExNDdaFw0zNjEyMTAyMTEx
NDdaMBIxEDAOBgNVBAMMB3Jvb3QtY2EwdjAQBgcqhkjOPQIBBgUrgQQAIgNiAARN
5PrBI2vRUmTncxU+/oPvZd6hts7kVQnkRW4v+CP/dw938Ph9CnW/3Cs4bGCUgCp2
Mc+Dh1p/P771mTeuw1dcxYB20sIBmJrqj++NTNrjVU/s9LsG1O9gpIEbHt7dkfKj
YzBhMB0GA1UdDgQWBBQe+bdWHxxilFEUbD4Db+xg+6Y9ADAfBgNVHSMEGDAWgBQe
+bdWHxxilFEUbD4Db+xg+6Y9ADAPBgNVHRMBAf8EBTADAQH/MA4GA1UdDwEB/wQE
AwIBBjAKBggqhkjOPQQDAwNnADBkAjBygOgAu4p7obQgU2waKaOHvA9Glx56e+ac
/2IeI9TcvN8WJe9ph40dcDW1rvFe7RsCMDLYo1SI2JPTloG2dxcdc5JX/PYmDFmg
Oa3syW8wkynlzh32vM5IL3VgkXRmKygHLQ==
-----END CERTIFICATE-----"""
    }
}

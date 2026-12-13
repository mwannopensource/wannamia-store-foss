package com.wannlabs.wannamia.store

import com.wannlabs.wannamia.store.protocol.DeepLinkAction
import com.wannlabs.wannamia.store.protocol.SignatureVerifier
import com.wannlabs.wannamia.store.protocol.StoreManifestParser
import com.wannlabs.wannamia.store.protocol.StoreProtocol
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class StoreProtocolTest {

    @Test
    fun verifiesEd25519SignedWannamiaManifestAndRejectsTampering() {
        val kpg = KeyPairGenerator.getInstance("Ed25519")
        val kp = kpg.generateKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        val fp = SignatureVerifier.fingerprintFromBase64Spki(pubB64)

        val unsigned = JSONObject().apply {
            put("schema", "wannamia-store-v1")
            put("store", JSONObject().apply {
                put("id", "indie")
                put("name", "Indie Store")
                put("description", "Independent Android apps")
                put("publisher", "Indie Guild")
                put("publicKeyEd25519", pubB64)
                put("fingerprintSha256", fp)
                put("verified", true)
            })
            put("apps", JSONArray().put(JSONObject().apply {
                put("packageName", "com.indie.app")
                put("name", "Indie App")
                put("summary", "Open app")
                put("releases", JSONArray().put(JSONObject().apply {
                    put("versionCode", 5)
                    put("versionName", "1.4.0")
                    put("apkUrl", "https://indie.example.com/app.apk")
                    put("sha256", "a".repeat(64))
                }))
            }))
        }

        val canonical = SignatureVerifier.canonicalJson(unsigned)
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(kp.private)
        signer.update(canonical.toByteArray(Charsets.UTF_8))
        val sigB64 = Base64.getEncoder().encodeToString(signer.sign())

        val signed = JSONObject(unsigned.toString()).apply {
            put("signature", JSONObject().apply {
                put("algorithm", "Ed25519")
                put("publicKey", pubB64)
                put("value", sigB64)
            })
        }

        val parsed = StoreManifestParser.parseManifest(
            rawJson = signed.toString(),
            sourceUrl = "https://indie.example.com/index.json",
            expectedFingerprint = fp,
            requireValidSignature = true
        )
        assertEquals(StoreProtocol.WANNAMIA_V1, parsed.protocol)
        assertTrue(parsed.signatureValid)
        assertEquals(1, parsed.apps.size)
        assertEquals("com.indie.app", parsed.apps.first().packageName)

        // Tamper app URL and verify rejection
        signed.getJSONArray("apps").getJSONObject(0).put("name", "Hijacked App")
        assertFalse(SignatureVerifier.verifyWannamiaIndexSignature(signed, fp))
    }

    @Test
    fun parsesFdroidV2RepositoryIndex() {
        val raw = """
            {
              "repo": {
                "address": "https://f-droid.org/repo",
                "name": {"en-US": "F-Droid"},
                "description": {"en-US": "Free and Open Source Android Apps"}
              },
              "packages": {
                "org.foss.reader": {
                  "metadata": {
                    "name": {"en-US": "FOSS Reader"},
                    "summary": {"en-US": "Clean RSS reader"},
                    "license": "MIT",
                    "categories": ["Reading"]
                  },
                  "versions": {
                    "hash1": {
                      "file": {"name": "/org.foss.reader_10.apk", "sha256": "${"b".repeat(64)}", "size": 12345},
                      "manifest": {"versionCode": 10, "versionName": "2.0.0"}
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = StoreManifestParser.parseManifest(raw, "https://f-droid.org/repo/index-v2.json")
        assertEquals(StoreProtocol.FDROID_V2, parsed.protocol)
        assertEquals("F-Droid", parsed.name)
        assertEquals(1, parsed.apps.size)
        assertEquals("https://f-droid.org/repo/org.foss.reader_10.apk", parsed.apps.first().latestRelease?.apkUrl)
    }

    @Test
    fun enforcesSigningCertPinningAndDeepLinkParsing() {
        assertTrue(SignatureVerifier.isSigningCertCompatible("abc123", "ABC123"))
        assertFalse(SignatureVerifier.isSigningCertCompatible("abc123", "def456"))

        val addStore = StoreManifestParser.parseDeepLink(
            "wannamia://add-store?url=https%3A%2F%2Fstore.wannlabs.com%2Fstores%2Findie%2Findex.json&fp=deadbeef"
        ) as DeepLinkAction.AddStore
        assertEquals("https://store.wannlabs.com/stores/indie/index.json", addStore.indexUrl)
        assertEquals("deadbeef", addStore.fingerprintSha256)

        val fdroid = StoreManifestParser.parseDeepLink("fdroidrepo://f-droid.org/repo?fingerprint=4323")
            as DeepLinkAction.AddStore
        assertEquals("https://f-droid.org/repo/index-v2.json", fdroid.indexUrl)
        assertEquals("4323", fdroid.fingerprintSha256)

        // Release builds must reject non-HTTPS store URLs including loopback HTTP
        assertNull(StoreManifestParser.parseDeepLink("wannamia://add-store?url=http%3A%2F%2F127.0.0.1%3A8080%2Findex.json", allowLocalHttp = false))
        assertNull(StoreManifestParser.parseDeepLink("wannamia://add-store?url=http%3A%2F%2Fevil.example.com%2Findex.json", allowLocalHttp = false))
    }

    @Test
    fun installerDeclaresStorePackageSourceAndFormatsGrapheneBlockedError() {
        assertEquals(
            com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.SOURCE_UNSPECIFIED,
            com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.resolveSessionPackageSource(32)
        )
        assertEquals(
            com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.SOURCE_STORE,
            com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.resolveSessionPackageSource(33)
        )
        assertEquals(
            com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.SOURCE_STORE,
            com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.resolveSessionPackageSource(36)
        )
        val blockedMsg = com.wannlabs.wannamia.store.installer.WannamiaPackageInstaller.formatInstallFailure(
            android.content.pm.PackageInstaller.STATUS_FAILURE_BLOCKED,
            ""
        )
        assertTrue(blockedMsg.contains("Allow restricted settings", ignoreCase = true))
    }
}

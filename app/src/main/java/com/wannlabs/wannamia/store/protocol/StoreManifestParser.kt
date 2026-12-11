package com.wannlabs.wannamia.store.protocol

import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

/**
 * Parses both:
 *  1. Native Wannamia Federated Store manifests (`wannamia-store-v1`, Ed25519 signed)
 *  2. Standard F-Droid `index-v2.json` repositories
 * Plus deep links (`wannamia://add-store?...`, `wannamia://app/<pkg>`, `fdroidrepo://...`).
 */
object StoreManifestParser {

    fun parseManifest(
        rawJson: String,
        sourceUrl: String,
        expectedFingerprint: String = "",
        requireValidSignature: Boolean = true
    ): ParsedStoreManifest {
        val root = JSONObject(rawJson)
        return when {
            root.optString("schema") == "wannamia-store-v1" ->
                parseWannamiaV1(root, expectedFingerprint, requireValidSignature)
            root.has("repo") && root.has("packages") ->
                parseFdroidV2(root, sourceUrl)
            else -> error("Unsupported store format (expected wannamia-store-v1 or F-Droid index-v2)")
        }
    }

    private fun parseWannamiaV1(
        root: JSONObject,
        expectedFingerprint: String,
        requireValidSignature: Boolean
    ): ParsedStoreManifest {
        val sigValid = SignatureVerifier.verifyWannamiaIndexSignature(root, expectedFingerprint)
        if (requireValidSignature && !sigValid) {
            error("Store Ed25519 signature or fingerprint verification failed")
        }

        val storeObj = root.getJSONObject("store")
        val storeId = storeObj.optString("id", "custom")
        val storeName = storeObj.optString("name", "Custom Store")
        val storeVerified = storeObj.optBoolean("verified", false)
        val appsArr = root.optJSONArray("apps")
        val apps = buildList {
            if (appsArr != null) {
                for (i in 0 until appsArr.length()) {
                    val a = appsArr.getJSONObject(i)
                    val relArr = a.optJSONArray("releases")
                    val releases = buildList {
                        if (relArr != null) {
                            for (j in 0 until relArr.length()) {
                                val r = relArr.getJSONObject(j)
                                val permsArr = r.optJSONArray("permissions")
                                val perms = buildList {
                                    if (permsArr != null) {
                                        for (p in 0 until permsArr.length()) add(permsArr.optString(p))
                                    }
                                }
                                add(
                                    AppRelease(
                                        versionCode = r.optLong("versionCode", 0L),
                                        versionName = r.optString("versionName", "1.0.0"),
                                        minSdk = r.optInt("minSdk", 26),
                                        targetSdk = r.optInt("targetSdk", 35),
                                        apkUrl = r.optString("apkUrl", ""),
                                        sha256 = r.optString("sha256", ""),
                                        sizeBytes = r.optLong("sizeBytes", 0L),
                                        releaseNotes = r.optString("releaseNotes", ""),
                                        permissions = perms
                                    )
                                )
                            }
                        }
                    }
                    add(
                        StoreApp(
                            packageName = a.getString("packageName"),
                            name = a.optString("name", a.getString("packageName")),
                            summary = a.optString("summary", ""),
                            description = a.optString("description", ""),
                            category = a.optString("category", "Utilities"),
                            developer = a.optString("developer", ""),
                            license = a.optString("license", "Open Source"),
                            iconUrl = a.optString("iconUrl", ""),
                            website = a.optString("website", ""),
                            sourceUrl = a.optString("sourceUrl", ""),
                            apkSigningCertSha256 = a.optString("apkSigningCertSha256", ""),
                            storeId = storeId,
                            storeName = storeName,
                            storeVerified = storeVerified,
                            releases = releases
                        )
                    )
                }
            }
        }

        return ParsedStoreManifest(
            id = storeId,
            name = storeName,
            description = storeObj.optString("description", ""),
            publisher = storeObj.optString("publisher", ""),
            protocol = StoreProtocol.WANNAMIA_V1,
            publicKeyEd25519 = storeObj.optString("publicKeyEd25519", ""),
            fingerprintSha256 = storeObj.optString("fingerprintSha256", ""),
            signatureValid = sigValid,
            verified = storeVerified,
            apps = apps
        )
    }

    private fun parseFdroidV2(root: JSONObject, sourceUrl: String): ParsedStoreManifest {
        val repo = root.getJSONObject("repo")
        val baseAddress = repo.optString("address", sourceUrl.substringBeforeLast("/")).trimEnd('/')
        val storeName = extractLocalized(repo.opt("name")) ?: "F-Droid Repository"
        val storeDesc = extractLocalized(repo.opt("description")) ?: "Open-source F-Droid repository"
        val storeId = "fdroid:${URI(sourceUrl).host ?: "repo"}"

        val pkgs = root.getJSONObject("packages")
        val apps = buildList {
            val keys = pkgs.keys()
            var count = 0
            while (keys.hasNext() && count < 150) {
                val pkgName = keys.next()
                val pkgObj = pkgs.optJSONObject(pkgName) ?: continue
                val meta = pkgObj.optJSONObject("metadata") ?: JSONObject()
                val versions = pkgObj.optJSONObject("versions") ?: continue

                val releases = mutableListOf<AppRelease>()
                var certSha = ""
                val verKeys = versions.keys()
                while (verKeys.hasNext()) {
                    val vObj = versions.optJSONObject(verKeys.next()) ?: continue
                    val fileObj = vObj.optJSONObject("file") ?: continue
                    val manifestObj = vObj.optJSONObject("manifest") ?: continue
                    val relPath = fileObj.optString("name", "")
                    if (relPath.isBlank()) continue
                    val apkUrl = if (relPath.startsWith("http")) relPath else "$baseAddress$relPath"
                    val signerArr = manifestObj.optJSONObject("signer")?.optJSONArray("sha256")
                    if (certSha.isBlank() && signerArr != null && signerArr.length() > 0) {
                        certSha = signerArr.optString(0, "")
                    }
                    releases.add(
                        AppRelease(
                            versionCode = manifestObj.optLong("versionCode", 0L),
                            versionName = manifestObj.optString("versionName", "1.0"),
                            apkUrl = apkUrl,
                            sha256 = fileObj.optString("sha256", ""),
                            sizeBytes = fileObj.optLong("size", 0L),
                            releaseNotes = extractLocalized(vObj.opt("whatsNew")).orEmpty()
                        )
                    )
                }
                if (releases.isEmpty()) continue
                val cats = meta.optJSONArray("categories")
                val category = if (cats != null && cats.length() > 0) cats.optString(0, "Open Source") else "Open Source"
                add(
                    StoreApp(
                        packageName = pkgName,
                        name = extractLocalized(meta.opt("name")) ?: pkgName,
                        summary = extractLocalized(meta.opt("summary")).orEmpty(),
                        description = extractLocalized(meta.opt("description")).orEmpty(),
                        category = category,
                        developer = meta.optString("authorName", "Community"),
                        license = meta.optString("license", "FOSS"),
                        website = meta.optString("webSite", ""),
                        sourceUrl = meta.optString("sourceCode", ""),
                        apkSigningCertSha256 = certSha,
                        storeId = storeId,
                        storeName = storeName,
                        releases = releases.sortedByDescending { it.versionCode }
                    )
                )
                count++
            }
        }

        return ParsedStoreManifest(
            id = storeId,
            name = storeName,
            description = storeDesc,
            publisher = URI(sourceUrl).host ?: "F-Droid",
            protocol = StoreProtocol.FDROID_V2,
            signatureValid = true,
            apps = apps
        )
    }

    private fun extractLocalized(raw: Any?): String? = when (raw) {
        is String -> raw.takeIf { it.isNotBlank() }
        is JSONObject -> raw.optString("en-US").takeIf { it.isNotBlank() }
            ?: raw.optString("en").takeIf { it.isNotBlank() }
            ?: raw.keys().asSequence().firstOrNull()?.let { raw.optString(it) }
        else -> null
    }

    /**
     * Parses wannamia://add-store?url=...&fp=..., wannamia://app/<pkg>, or fdroidrepo://...
     */
    fun parseDeepLink(uriString: String, allowLocalHttp: Boolean = false): DeepLinkAction? {
        return runCatching {
            val uri = URI(uriString.trim())
            when (uri.scheme?.lowercase()) {
                "wannamia" -> {
                    val host = uri.host?.lowercase().orEmpty()
                    val query = parseQueryParams(uri.rawQuery.orEmpty())
                    when (host) {
                        "add-store" -> {
                            val url = query["url"]?.takeIf {
                                it.startsWith("https://") ||
                                    (allowLocalHttp && (it.startsWith("http://127.0.0.1") || it.startsWith("http://10.0.2.2")))
                            } ?: return null
                            DeepLinkAction.AddStore(url, query["fp"].orEmpty())
                        }
                        "app" -> {
                            val pkg = uri.path.orEmpty().trim('/').takeIf { it.contains(".") } ?: return null
                            DeepLinkAction.OpenApp(pkg)
                        }
                        else -> null
                    }
                }
                "fdroidrepo", "fdroidrepos" -> {
                    val query = parseQueryParams(uri.rawQuery.orEmpty())
                    val cleanPath = uri.path.orEmpty().trimEnd('/')
                    val base = "https://${uri.host}$cleanPath"
                    val indexUrl = if (base.endsWith(".json")) base else "$base/index-v2.json"
                    DeepLinkAction.AddStore(indexUrl, query["fingerprint"].orEmpty())
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        }.toMap()
    }
}

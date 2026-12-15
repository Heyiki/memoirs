package com.heyiki.memoirs.app.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun newerVersionCodeOffersGithubReleaseAndNotes() {
        val result = checker().check(packageName, 2)

        assertEquals(UpdateResult.Available("0.10.0", "新增纸样", "$project/releases/tag/v0.10.0"), result)
    }

    @Test
    fun equalOrOlderVersionCodeDoesNotOfferAnUpdate() {
        assertEquals(UpdateResult.UpToDate, checker().check(packageName, 3))
        assertEquals(UpdateResult.UpToDate, checker().check(packageName, 4))
    }

    @Test
    fun manifestForAnotherApplicationIsRejected() {
        assertEquals(UpdateResult.Unavailable, checker().check("com.example.other", 1))
    }

    @Test
    fun inconsistentVersionTagIsRejected() {
        assertEquals(UpdateResult.Unavailable, checker(version = "0.9.0").check(packageName, 1))
    }

    @Test
    fun absentPublicReleaseOrMissingApkDoesNotOfferAnUpdate() {
        assertEquals(UpdateResult.Unavailable, UpdateChecker { null }.check(packageName, 1))
        assertEquals(UpdateResult.Unavailable, checker(hasApk = false).check(packageName, 1))
    }

    @Test
    fun releaseWithoutManifestDoesNotOfferAnUpdate() {
        assertEquals(UpdateResult.Unavailable, checker(hasManifest = false).check(packageName, 1))
    }

    @Test
    fun draftAndPrereleaseAreNotOffered() {
        assertEquals(UpdateResult.Unavailable, checker(draft = true).check(packageName, 1))
        assertEquals(UpdateResult.Unavailable, checker(prerelease = true).check(packageName, 1))
    }

    private fun checker(
        version: String = "0.10.0",
        hasApk: Boolean = true,
        hasManifest: Boolean = true,
        draft: Boolean = false,
        prerelease: Boolean = false,
    ) = UpdateChecker { url ->
        when (url) {
            "https://api.github.com/repos/Heyiki/memoirs/releases/latest" -> {
                val assets = buildList {
                    if (hasManifest) add("""{"name":"update.json","state":"uploaded"}""")
                    if (hasApk) add("""{"name":"拾光手记_0.10.0.apk","state":"uploaded"}""")
                }
                """{"tag_name":"v0.10.0","draft":$draft,"prerelease":$prerelease,"body":"新增纸样","assets":[${assets.joinToString(",")}]}"""
            }
            "$project/releases/download/v0.10.0/update.json" ->
                """{"applicationId":"$packageName","versionCode":3,"versionName":"$version"}"""
            else -> error("Unexpected request: $url")
        }
    }

    private companion object {
        const val packageName = "com.heyiki.memoirs.app"
        const val project = "https://github.com/Heyiki/memoirs"
    }
}

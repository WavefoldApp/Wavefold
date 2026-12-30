package app.wavefold.player

import app.wavefold.player.data.AppUpdateChecker
import app.wavefold.player.data.AppUpdateChecker.UpdateChannel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.*
import org.junit.Test

/** Official Wavefold channel, version and release asset selection. No network needed. */
class UpdateRepoChoiceTest {
    private fun release(version: String, pre: Boolean = version.contains("-beta") || version.contains("-redesign."), draft: Boolean = false,
                        repo: String = "WavefoldApp/Wavefold", digest: String = "sha256:" + "a".repeat(64),
                        assetVersion: String = version, suffix: String = ""): String {
        val name = "Wavefold-${assetVersion}${suffix}.apk"
        return """{"tag_name":"v$version","draft":$draft,"prerelease":$pre,"assets":[
            {"name":"$name","browser_download_url":"https://github.com/$repo/releases/download/v$version/$name",
             "state":"uploaded","digest":"$digest","size":40000000}]}"""
    }
    private fun choose(current: String, vararg releases: String) =
        AppUpdateChecker.findWavefoldUpdate(Json.parseToJsonElement(releases.joinToString(",", "[", "]")).jsonArray,
            current, listOf("arm64-v8a"))

    private fun chooseChannel(current: String, channel: UpdateChannel, vararg releases: String) =
        AppUpdateChecker.findWavefoldUpdate(Json.parseToJsonElement(releases.joinToString(",", "[", "]")).jsonArray,
            current, listOf("arm64-v8a"), channel)

    @Test fun explicitStableSelectionOverridesInstalledBetaWithoutDowngrading() {
        assertNull(chooseChannel("2.1.0-beta.2", UpdateChannel.STABLE,
            release("2.1.0-beta.3"), release("2.0.9")))
        assertEquals("2.1.0", chooseChannel("2.1.0-beta.2", UpdateChannel.STABLE,
            release("2.2.0-beta"), release("2.1.0"))?.version)
    }

    @Test fun explicitBetaSelectionAllowsPreviewFromStableButNotDowngrade() {
        assertNull(chooseChannel("2.0.0", UpdateChannel.BETA, release("2.0.0-beta.10")))
        assertEquals("2.0.1-beta", chooseChannel("2.0.0", UpdateChannel.BETA,
            release("2.0.1-beta"), release("2.0.0"))?.version)
        assertEquals("2.0.1", chooseChannel("2.0.0", UpdateChannel.BETA,
            release("2.0.1-beta.10"), release("2.0.1"))?.version)
    }

    @Test fun persistedChoiceOverridesDefaultAndInvalidChoiceFallsBack() {
        assertEquals(UpdateChannel.BETA, AppUpdateChecker.resolveChannel(null, "2.0.0-beta"))
        assertEquals(UpdateChannel.STABLE, AppUpdateChecker.resolveChannel(null, "2.0.0"))
        assertEquals(UpdateChannel.STABLE, AppUpdateChecker.resolveChannel("STABLE", "2.0.0-beta"))
        assertEquals(UpdateChannel.BETA, AppUpdateChecker.resolveChannel("BETA", "2.0.0"))
        assertEquals(UpdateChannel.BETA, AppUpdateChecker.resolveChannel("unknown", "2.0.0-preview"))
    }

    @Test fun redesignReleasesAreNeverOfferedToNormalChannels() {
        val redesign = release("3.0.0-redesign.1", pre = true)
        assertNull(chooseChannel("2.0.0", UpdateChannel.STABLE, redesign))
        assertNull(chooseChannel("2.0.0-beta.3", UpdateChannel.BETA, redesign))
    }

    @Test fun redesignUsesItsOwnChannelAndNumericSequence() {
        assertEquals(UpdateChannel.EXPERIMENTAL, AppUpdateChecker.resolveChannel(null, "2.0.0-redesign.1"))
        assertEquals(UpdateChannel.EXPERIMENTAL, AppUpdateChecker.resolveChannel("BETA", "2.0.0-redesign.1"))
        assertEquals(UpdateChannel.STABLE, AppUpdateChecker.resolveChannel("STABLE", "2.0.0-redesign.1", "redesign"))
        assertEquals("2.0.0-redesign.10", choose("2.0.0-redesign.1", release("2.0.0-redesign.2"),
            release("2.0.0-redesign.10"), release("2.0.0-beta.99"), release("2.0.1"))?.version)
        assertNull(choose("2.0.0-redesign.10", release("2.0.0-redesign.2")))
        assertNull(choose("2.0.0-redesign.1", release("2.0.0-redesign.2", pre = false),
            release("2.0.0-redesign.3", draft = true), release("2.0.0-redesign.0")))
        assertNull(chooseChannel("2.0.0-redesign.2", UpdateChannel.BETA, release("2.0.0-beta.3")))
        assertEquals("2.0.1-beta", chooseChannel("2.0.0-redesign.2", UpdateChannel.BETA, release("2.0.1-beta"))?.version)
        assertEquals("Wavefold-2.0.0-redesign.2_arm64-v8a.apk", choose("2.0.0-redesign.1",
            release("2.0.0-redesign.2", suffix = "_arm64-v8a"))?.asset?.name)
    }

    @Test fun stableNeverReceivesBeta() {
        assertNull(choose("2.0.0", release("2.0.1-beta")))
        assertEquals("2.0.1", choose("2.0.0", release("2.1.0-beta"), release("2.0.1"))?.version)
    }
    @Test fun betaNumbersAreComparedNumerically() {
        assertEquals("2.0.0-beta.10", choose("2.0.0-beta.1", release("2.0.0-beta.2"), release("2.0.0-beta.10"))?.version)
        assertNull(choose("2.0.0-beta.10", release("2.0.0-beta.2")))
        assertEquals("2.0.0-beta.1", choose("2.0.0-beta", release("2.0.0-beta.1"))?.version)
    }
    @Test fun previewMovesToFirstBetaAndStableBeatsBeta() {
        assertEquals("2.0.0-beta", choose("2.0.0-preview", release("2.0.0-beta"))?.version)
        assertEquals("2.0.0", choose("2.0.0-beta.10", release("2.0.0"))?.version)
        assertNull(choose("2.0.0-beta", release("2.0.0-beta")))
    }
    @Test fun ignoresDraftForeignAndInconsistentAssets() {
        assertNull(choose("2.0.0-beta", release("2.0.1", draft = true), release("9.0.0", repo = "Another/Project"),
            release("3.0.0", assetVersion = "2.0.0"), release("4.0.0", digest = ""), release("5.0.0-beta", pre = false),
            release("6.0.0", suffix = "_x86_64"), release("7.0.0-beta.0")))
    }
    @Test fun selectsDeviceCompatibleOfficialApk() {
        assertEquals("Wavefold-2.0.0-beta.1_arm64-v8a.apk",
            choose("2.0.0-beta", release("2.0.0-beta.1", suffix = "_arm64-v8a"))?.asset?.name)
        assertEquals("Wavefold-2.0.0-beta.1.apk",
            choose("2.0.0-beta", release("2.0.0-beta.1"))?.asset?.name)
    }
    @Test fun noPublishedReleasesMeansNoUpdate() {
        assertNull(choose("2.0.0"))
        assertTrue(AppUpdateChecker.usesBetaChannel("2.0.0-beta"))
        assertTrue(AppUpdateChecker.usesBetaChannel("2.0.0-preview"))
        assertFalse(AppUpdateChecker.usesBetaChannel("2.0.0"))
        assertTrue(AppUpdateChecker.isNewer("2.0.1", "2.0.0"))
    }
}

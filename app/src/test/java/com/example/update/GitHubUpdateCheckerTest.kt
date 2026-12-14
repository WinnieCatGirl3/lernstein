package com.example.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {
    @Test
    fun normalizeRepoSlug_handlesFullUrlsAndRejectsInjection() {
        assertEquals("owner/repo", GitHubUpdateChecker.normalizeRepoSlug("owner/repo"))
        assertEquals("owner/repo", GitHubUpdateChecker.normalizeRepoSlug("https://github.com/owner/repo"))
        assertEquals("owner/repo", GitHubUpdateChecker.normalizeRepoSlug("https://github.com/owner/repo.git/"))
        assertEquals("", GitHubUpdateChecker.normalizeRepoSlug("invalid"))
        assertEquals("", GitHubUpdateChecker.normalizeRepoSlug("owner/repo?tab=1"))
        assertEquals("", GitHubUpdateChecker.normalizeRepoSlug("owner/repo#frag"))
        assertEquals("", GitHubUpdateChecker.normalizeRepoSlug("../evil/repo"))
        assertEquals("", GitHubUpdateChecker.normalizeRepoSlug("owner/repo/extra"))
    }

    @Test
    fun isTrustedGitHubUrl_allowsOnlyHttpsGitHubHosts() {
        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl("https://github.com/owner/repo/releases/latest"))
        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/app.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("http://github.com/owner/repo/releases"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("https://evil.example/app.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("https://github.com@evil.example/app.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("file:///sdcard/app.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("javascript:alert(1)"))
    }

    @Test
    fun isRemoteNewer_comparesSemanticAndLegacyBuildTags() {
        assertTrue(GitHubUpdateChecker.isRemoteNewer("v1.1.24", "1.1.0", 1))
        assertTrue(GitHubUpdateChecker.isRemoteNewer("v1.1.24", "1.1.23", 23))
        assertFalse(GitHubUpdateChecker.isRemoteNewer("v1.1.24", "1.1.24", 24))
        assertFalse(GitHubUpdateChecker.isRemoteNewer("v1.1.23", "1.1.24", 24))
        assertTrue(GitHubUpdateChecker.isRemoteNewer("v1.2.0", "1.1.99", 99))
        assertTrue(GitHubUpdateChecker.isRemoteNewer("build-25-1", "1.1.24", 24))
        assertFalse(GitHubUpdateChecker.isRemoteNewer("build-24-1", "1.1.24", 24))
    }
}

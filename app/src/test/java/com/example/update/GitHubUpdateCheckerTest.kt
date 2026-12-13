package com.example.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {
    @Test
    fun normalizeRepoSlug_handlesFullUrlsAndPlainSlugs() {
        assertEquals("owner/repo", GitHubUpdateChecker.normalizeRepoSlug("owner/repo"))
        assertEquals("owner/repo", GitHubUpdateChecker.normalizeRepoSlug("https://github.com/owner/repo"))
        assertEquals("owner/repo", GitHubUpdateChecker.normalizeRepoSlug("https://github.com/owner/repo.git/"))
        assertEquals("", GitHubUpdateChecker.normalizeRepoSlug("invalid"))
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

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.akoshreyu.seiri.data.Album
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.AlbumTitle
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.album.AlbumContent
import com.akoshreyu.seiri.ui.album.AlbumUiState
import com.akoshreyu.seiri.ui.home.AlbumsHomeContent
import com.akoshreyu.seiri.ui.home.AlbumsHomeUiState
import com.akoshreyu.seiri.ui.home.ShortcutUi
import com.akoshreyu.seiri.ui.permissions.PermissionsContent
import com.akoshreyu.seiri.ui.permissions.PermissionsUiState
import com.akoshreyu.seiri.ui.viewer.ViewerContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class GalleryScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun albumsHome_light() = captureHome(dark = false)

    @Test
    fun albumsHome_dark() = captureHome(dark = true)

    @Test
    fun albumGrid_light() = captureAlbum(dark = false)

    @Test
    fun albumGrid_dark() = captureAlbum(dark = true)

    @Test
    fun viewer_light() = captureViewer(dark = false)

    @Test
    fun viewer_dark() = captureViewer(dark = true)

    @Test
    fun viewerImage_light() = captureViewerImage(dark = false)

    @Test
    fun viewerImage_dark() = captureViewerImage(dark = true)

    @Test
    fun permissions_light() = capturePermissions(dark = false, ready = false)

    @Test
    fun permissions_dark() = capturePermissions(dark = true, ready = true)

    @Test
    fun albumsHome_indexing_light() = captureIndexing(dark = false)

    @Test
    fun albumsHome_indexing_dark() = captureIndexing(dark = true)

    @Test
    fun albumCardMenuHidesAndPins() {
        var hidden: String? = null
        var pinned: String? = null
        var menuPath by mutableStateOf<String?>(null)
        rule.setContent {
            val openMenu = menuPath
            SeiriTheme(darkTheme = false) {
                AlbumsHomeContent(
                    state = homeState().copy(menuAlbumPath = openMenu),
                    overflowExpanded = false,
                    onOverflowExpandedChange = {},
                    onOpenShortcut = {},
                    onOpenAlbum = {},
                    onOpenMenu = { menuPath = it },
                    onDismissMenu = { menuPath = null },
                    onTogglePin = { pinned = it },
                    onHide = { hidden = it },
                    onOpenHiddenFolders = {},
                    onOpenSettings = {},
                    onRefresh = {},
                    thumbnail = { item, modifier -> Swatch(item, modifier) },
                )
            }
        }
        rule.onNodeWithText("Screenshots").performTouchInput { longClick() }
        rule.onNodeWithText("Hide").assertIsDisplayed()
        rule.onNodeWithText("Pin").assertIsDisplayed()
        rule.onNodeWithText("Hide").performClick()
        assertEquals("/storage/emulated/0/Pictures/Screenshots", hidden)

        menuPath = "/storage/emulated/0/Pictures/Vacation"
        rule.waitForIdle()
        rule.onNodeWithText("Unpin").performClick()
        assertEquals("/storage/emulated/0/Pictures/Vacation", pinned)
    }

    private fun captureHome(dark: Boolean) {
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                AlbumsHomeContent(
                    state = homeState(),
                    overflowExpanded = false,
                    onOverflowExpandedChange = {},
                    onOpenShortcut = {},
                    onOpenAlbum = {},
                    onOpenMenu = {},
                    onDismissMenu = {},
                    onTogglePin = {},
                    onHide = {},
                    onOpenHiddenFolders = {},
                    onOpenSettings = {},
                    onRefresh = {},
                    thumbnail = { item, modifier -> Swatch(item, modifier) },
                )
            }
        }
        rule.onNodeWithText("Seiri Gallery").assertIsDisplayed()
        rule.onNodeWithText("Favorites").assertIsDisplayed()
        rule.onNodeWithText("Screenshots").assertIsDisplayed()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
    }

    private fun captureAlbum(dark: Boolean) {
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                AlbumContent(
                    state = AlbumUiState(
                        title = AlbumTitle.Folder("Camera"),
                        loading = false,
                        items = albumItems(),
                        totalSizeBytes = albumItems().sumOf { it.sizeBytes },
                    ),
                    onBack = {},
                    onOpenItem = {},
                    thumbnail = { item, modifier -> Swatch(item, modifier) },
                )
            }
        }
        rule.onNodeWithText("Camera").assertIsDisplayed()
        rule.onNodeWithText("8.0 MB · 8 items").assertIsDisplayed()
        rule.onNodeWithText("1:05").assertIsDisplayed()
        rule.onNodeWithText("1:02:03").assertIsDisplayed()
        rule.onNodeWithText("15").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Tagged", useUnmergedTree = true).assertCountEquals(6)
        rule.onAllNodesWithContentDescription("Untagged", useUnmergedTree = true).assertCountEquals(2)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
    }

    private fun captureViewer(dark: Boolean) {
        var playedId: Long? = null
        val video = albumItems().first { it.isVideo }
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                ViewerContent(
                    items = listOf(video),
                    loading = false,
                    initialIndex = 0,
                    chromeVisible = true,
                    snackbarHostState = remember { SnackbarHostState() },
                    onToggleChrome = {},
                    onBack = {},
                    onPlay = { playedId = it.id },
                    thumbnail = { item, modifier, _ -> Swatch(item, modifier) },
                    image = { item, modifier, _, _ -> Swatch(item, modifier) },
                )
            }
        }
        rule.onAllNodesWithText(video.displayName).assertCountEquals(2)
        rule.onNodeWithContentDescription("Play").assertIsDisplayed()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
        rule.onNodeWithContentDescription("Play").performClick()
        assertEquals(video.id, playedId)
    }

    private fun captureViewerImage(dark: Boolean) {
        val image = albumItems().first { !it.isVideo }
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                ViewerContent(
                    items = listOf(image),
                    loading = false,
                    initialIndex = 0,
                    chromeVisible = true,
                    snackbarHostState = remember { SnackbarHostState() },
                    onToggleChrome = {},
                    onBack = {},
                    onPlay = {},
                    thumbnail = { item, modifier, _ -> Swatch(item, modifier) },
                    image = { item, modifier, _, _ -> Swatch(item, modifier) },
                )
            }
        }
        rule.onAllNodesWithText(image.displayName).assertCountEquals(2)
        rule.onAllNodesWithContentDescription("Play").assertCountEquals(0)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
    }

    private fun homeState(): AlbumsHomeUiState {
        val camera = folderAlbum("/storage/emulated/0/DCIM/Camera", "Camera", count = 12, coverId = 1)
        val screenshots = folderAlbum("/storage/emulated/0/Pictures/Screenshots", "Screenshots", count = 4, coverId = 2)
            .copy(untaggedCount = 4)
        val vacation = folderAlbum("/storage/emulated/0/Pictures/Vacation", "Vacation", count = 30, coverId = 3)
        val cats = folderAlbum("/storage/emulated/0/Pictures/Cats", "Cats", count = 8, coverId = 4)
        return AlbumsHomeUiState(
            loading = false,
            shortcuts = listOf(
                ShortcutUi(AlbumSources.ALL, AlbumTitle.All, 54, camera.cover),
                ShortcutUi(AlbumSources.FAVORITES, AlbumTitle.Favorites, 3, cats.cover),
                ShortcutUi(AlbumSources.TRASH, AlbumTitle.Trash, 1, screenshots.cover),
                ShortcutUi(AlbumSources.folder(vacation.path), AlbumTitle.Folder(vacation.name), 30, vacation.cover),
            ),
            albums = listOf(vacation, camera, cats, screenshots),
            pinnedPaths = setOf(vacation.path),
            menuAlbumPath = null,
        )
    }

    private fun folderAlbum(path: String, name: String, count: Int, coverId: Long) = Album(
        path = path,
        name = name,
        count = count,
        cover = media(coverId, "$path/$name.jpg", taken = coverId * 10, video = false, duration = 0),
    )

    private fun albumItems(): List<MediaItem> = listOf(
        media(1, "/storage/emulated/0/DCIM/Camera/IMG_100.jpg", taken = 100, video = false, duration = 0),
        media(2, "/storage/emulated/0/DCIM/Camera/VID_100.mp4", taken = 90, video = true, duration = 65_000),
        media(3, "/storage/emulated/0/DCIM/Camera/IMG_099.jpg", taken = 80, video = false, duration = 0),
        media(4, "/storage/emulated/0/DCIM/Camera/IMG_098.jpg", taken = 70, video = false, duration = 0),
        media(5, "/storage/emulated/0/DCIM/Camera/IMG_097.jpg", taken = 60, video = false, duration = 0),
        media(6, "/storage/emulated/0/DCIM/Camera/VID_080.mp4", taken = 50, video = true, duration = 3_723_000),
        media(7, "/storage/emulated/0/DCIM/Camera/IMG_096.jpg", taken = 40, video = false, duration = 0),
        media(8, "/storage/emulated/0/DCIM/Camera/IMG_095.jpg", taken = 30, video = false, duration = 0),
    )

    private fun capturePermissions(dark: Boolean, ready: Boolean) {
        var continued = false
        var grantedAll = false
        var grantedMedia = false
        val state = if (ready) {
            PermissionsUiState(allFiles = true, mediaManagement = true)
        } else {
            PermissionsUiState(allFiles = true, mediaManagement = false)
        }
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                PermissionsContent(
                    state = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onGrantAllFiles = { grantedAll = true },
                    onGrantMedia = { grantedMedia = true },
                    onContinue = { continued = true },
                )
            }
        }
        rule.onNodeWithText("All files access").assertIsDisplayed()
        rule.onNodeWithText("Media management").assertIsDisplayed()
        rule.onNodeWithText("Required. Lets Seiri list every photo and video and read the tag files saved beside them.").assertIsDisplayed()
        if (ready) {
            rule.onNodeWithText("Continue").assertIsDisplayed().performClick()
            assertEquals(true, continued)
        } else {
            rule.onAllNodesWithText("Continue").assertCountEquals(0)
            rule.onAllNodesWithText("Grant")[1].performClick()
            assertEquals(true, grantedMedia)
            assertEquals(false, grantedAll)
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
    }

    private fun captureIndexing(dark: Boolean) {
        rule.setContent {
            SeiriTheme(darkTheme = dark) {
                AlbumsHomeContent(
                    state = homeState().copy(
                        indexStatus = IndexStatus(indexed = 4120, total = 9372, running = true, firstScan = true),
                        showUntaggedCounts = true,
                    ),
                    overflowExpanded = false,
                    onOverflowExpandedChange = {},
                    onOpenShortcut = {},
                    onOpenAlbum = {},
                    onOpenMenu = {},
                    onDismissMenu = {},
                    onTogglePin = {},
                    onHide = {},
                    onOpenHiddenFolders = {},
                    onOpenSettings = {},
                    onRefresh = {},
                    thumbnail = { item, modifier -> Swatch(item, modifier) },
                )
            }
        }
        rule.onNodeWithText("4,120 of 9,372 indexed").assertIsDisplayed()
        rule.onNodeWithText("4 untagged").assertIsDisplayed()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage()
    }

    private fun media(id: Long, path: String, taken: Long, video: Boolean, duration: Long) = MediaItem(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = if (video) "video/mp4" else "image/jpeg",
        dateTakenMillis = taken,
        dateModifiedMillis = taken,
        durationMillis = duration,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
        sizeBytes = 1024L * 1024L,
        hasSidecar = id % 4 != 0L,
        tagCount = if (id % 4 == 0L) 0 else (id * 3).toInt(),
    )
}

@Composable
private fun Swatch(item: MediaItem, modifier: Modifier) {
    val hue = ((item.id * 47L) % 360L).toFloat()
    Box(
        modifier.background(Color.hsl(hue, 0.45f, 0.42f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = item.displayName, color = Color.White, maxLines = 2)
    }
}

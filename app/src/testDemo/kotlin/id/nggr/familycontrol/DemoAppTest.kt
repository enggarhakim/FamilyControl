package id.nggr.familycontrol

import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "in-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DemoAppTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun awaitText(text: String) = rule.waitUntil("text: $text", 15_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun awaitGone(text: String) = rule.waitUntil("gone: $text", 15_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isEmpty()
    }

    private fun tap(text: String) {
        awaitText(text)
        val node = rule.onNode(hasText(text) and hasClickAction())
        // Tabs, dialogs and the banner live outside the scrolling page.
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    private fun acceptDisclosure() {
        awaitText("Lanjut")
        rule.onNode(hasText("Lanjut") and hasClickAction()).assertIsNotEnabled()
        rule.onNode(isToggleable()).performScrollTo().performClick()
        tap("Lanjut")
    }

    private fun enterCode(code: String) {
        rule.waitUntil(15_000) {
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNode(hasSetTextAction()).performTextReplacement(code)
    }

    private fun enrollParent() {
        tap("Saya Orang Tua")
        acceptDisclosure()
        tap("Masuk dengan akun demo")
        awaitText("Pemakaian hari ini")
    }

    private fun enrollChild() {
        tap("Saya Anak")
        acceptDisclosure()
        enterCode("482913")
        tap("Periksa kode")
        awaitText("Kode ini dari Ibu Demo")
        tap("Ya, hubungkan")
        awaitText("Family Guard aktif di HP ini")
    }

    private fun screenshot(name: String) {
        val dir = System.getProperty("screenshotDir").orEmpty()
        if (dir.isEmpty()) return
        rule.waitForIdle()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun parentSeesDashboardChartAndRules() {
        awaitText("Mode demo")
        screenshot("01-pilih-peran")
        enrollParent()
        awaitText("1 jam 30 mnt")
        screenshot("02-orangtua-beranda")
        tap("Aktivitas")
        awaitText("7 hari terakhir")
        screenshot("03-orangtua-aktivitas")
        tap("Aturan")
        awaitText("Simpan aturan")
        rule.onNode(
            hasContentDescription("Tambah Batas harian"),
        ).performScrollTo().performClick()
        awaitText("2 jam 15 mnt")
        tap("Simpan aturan")
        awaitText("Aturan tersimpan")
        screenshot("04-orangtua-aturan")
        tap("Pengaturan")
        awaitText("Peran HP ini")
        screenshot("05-orangtua-pengaturan")
    }

    @Test
    fun childPairsAndSeesNoParentControls() {
        enrollChild()
        screenshot("06-anak-beranda")
        assertTrue(rule.onAllNodes(hasText("Pengaturan")).fetchSemanticsNodes().isEmpty())
        tap("Aturan")
        awaitText("Sisa 30 mnt hari ini")
        assertTrue(rule.onAllNodes(hasText("Simpan aturan")).fetchSemanticsNodes().isEmpty())
        tap("Privasi")
        awaitText("Yang tidak pernah diambil")
        screenshot("07-anak-privasi")
    }

    @Test
    fun wrongAndExpiredCodesAreExplained() {
        tap("Saya Anak")
        acceptDisclosure()
        enterCode("999999")
        tap("Periksa kode")
        awaitText("Kode tidak cocok atau sudah dipakai")
        screenshot("08-anak-kode-salah")
        enterCode("111111")
        tap("Periksa kode")
        awaitText("Kode sudah kedaluwarsa")
    }

    @Test
    fun childUnlinkNeedsApprovalAndReturnsToRolePicker() {
        enrollChild()
        tap("Privasi")
        tap("Lepas tautan dan ganti peran")
        enterCode("000000")
        tap("Lepas tautan")
        awaitText("Kode persetujuan tidak cocok")
        enterCode("246810")
        tap("Lepas tautan")
        awaitText("HP ini dipakai siapa?")
        // The role can now be chosen again, from scratch.
        enrollParent()
    }

    @Test
    fun parentCreatesUnlinkCodeAndRevokesPhone() {
        enrollParent()
        tap("Pengaturan")
        tap("HP yang terhubung")
        awaitText("Raka")
        rule.onAllNodes(hasText("Buat kode persetujuan"))[0].performScrollTo().performClick()
        awaitText("246 810")
        screenshot("11-orangtua-hp-terhubung")
        rule.onAllNodes(hasText("Cabut akses HP ini"))[0].performScrollTo().performClick()
        awaitText("Cabut akses Naya?")
        rule.onNode(hasText("Cabut akses") and hasClickAction()).performClick()
        awaitGone("Naya")
        awaitText("Raka")
    }

    @Test
    fun parentDeletesFamilyOnlyAfterConfirming() {
        enrollParent()
        tap("Pengaturan")
        tap("Hapus akun dan data keluarga")
        awaitText("dihapus permanen")
        screenshot("12-orangtua-hapus-akun")
        tap("Hapus semuanya")
        tap("Batal")
        awaitGone("tidak bisa dikembalikan")
        tap("Hapus semuanya")
        tap("Hapus permanen")
        awaitText("HP ini dipakai siapa?")
    }

    @Test
    fun failedDeletionKeepsTheRole() {
        enrollParent()
        tap("Pengaturan")
        tap("Hapus akun dan data keluarga")
        tap("Ubah keadaan")
        tap("Tidak ada koneksi")
        tap("Hapus semuanya")
        tap("Hapus permanen")
        awaitText("Penghapusan belum selesai")
    }

    @Test
    fun enrollmentSurvivesRecreation() {
        enrollChild()
        rule.activityRule.scenario.recreate()
        awaitText("Family Guard aktif di HP ini")
    }

    @Test
    fun missingPermissionShowsNoNumbers() {
        enrollParent()
        tap("Ubah keadaan")
        tap("Izin penggunaan ditolak")
        awaitText("Izin akses penggunaan belum diberikan")
        awaitGone("Pemakaian hari ini")
        screenshot("09-izin-ditolak")
    }

    @Test
    @Config(qualifiers = "in-w411dp-h891dp-night-420dpi")
    fun darkModeHome() {
        enrollParent()
        screenshot("10-mode-gelap")
    }

    /** Release gate: the demo must not be able to capture, listen, locate or read usage. */
    @Test
    fun manifestRequestsNoPermissionsAndNoServices() {
        val app = RuntimeEnvironment.getApplication()
        val info = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
                PackageManager.GET_META_DATA,
        )
        assertEquals("id.nggr.familycontrol", app.packageName)
        val requested = info.requestedPermissions.orEmpty().toList()
        assertEquals(
            emptyList<String>(),
            requested.filterNot { it.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") },
        )
        assertTrue(info.services.isNullOrEmpty())
        assertEquals(
            "child_monitoring",
            info.applicationInfo?.metaData?.getString("isMonitoringTool"),
        )
    }
}

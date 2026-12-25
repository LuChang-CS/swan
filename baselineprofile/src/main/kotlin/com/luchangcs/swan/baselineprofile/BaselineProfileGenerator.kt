package com.luchangcs.swan.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code paths of a typical session (start, library scrolling, Now Playing, search, stats) so they are
 * compiled ahead of time on install. Run on an emulator or device that has some music:
 * `./gradlew :app:generateBaselineProfile`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    private val packageName = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.luchangcs.swan"

    @Test
    fun generate() = rule.collect(packageName = packageName, includeInStartupProfile = true) {
        grantPermissions(device, packageName)
        pressHome()
        startActivityAndWait()
        // First run: finish onboarding (button text differs by language, so match on the class + position).
        device.findObject(By.text("Scan my music"))?.click() ?: device.findObject(By.text("扫描我的音乐"))?.click()
        device.waitForIdle()

        tab(device, "Library", "曲库")
        device.wait(Until.hasObject(By.scrollable(true)), 5_000)
        // Coordinate swipes: Compose lists recompose while scrolling, which makes UiObject2 handles go stale.
        val x = device.displayWidth / 2
        repeat(4) { device.swipe(x, device.displayHeight * 3 / 4, x, device.displayHeight / 4, 8); device.waitForIdle() }
        repeat(3) { device.swipe(x, device.displayHeight / 4, x, device.displayHeight * 3 / 4, 8); device.waitForIdle() }

        // Play the first visible song and open Now Playing through the mini player.
        runCatching {
            (device.findObject(By.desc("More options")) ?: device.findObject(By.desc("更多选项")))
                ?.visibleBounds?.let { device.click(it.centerX() - 400, it.centerY()) }
        }
        device.waitForIdle()
        device.click(device.displayWidth / 2, (device.displayHeight * 0.815).toInt())
        Thread.sleep(1_500)
        device.pressBack()
        device.waitForIdle()

        tab(device, "Stats", "统计")
        Thread.sleep(1_000)
        tab(device, "Search", "搜索")
        Thread.sleep(500)
        tab(device, "Home", "首页")
        Thread.sleep(500)
    }

    private fun tab(device: UiDevice, en: String, zh: String) {
        (device.findObject(By.text(en)) ?: device.findObject(By.text(zh)))?.click()
        device.waitForIdle()
    }

    private fun grantPermissions(device: UiDevice, pkg: String) {
        listOf("android.permission.READ_MEDIA_AUDIO", "android.permission.POST_NOTIFICATIONS").forEach {
            device.executeShellCommand("pm grant $pkg $it")
        }
        device.executeShellCommand("appops set --uid $pkg MANAGE_EXTERNAL_STORAGE allow")
    }
}

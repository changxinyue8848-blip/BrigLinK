package com.example.briglink.demo

import com.bubblelens.api.BrigLinkEntryPoint
import com.bubblelens.api.BrigLinkExtension

/**
 * 示例扩展入口。
 *
 * 宿主通过 manifest 里的 `briglink.extension.entry` 找到这个类，
 * 实例化后调用 [extensions] 拿到本 APK 提供的全部扩展。
 *
 * 一个 APK 可以同时提供引擎、主题、图标和 DLC，互不影响。
 */
class DemoEntry : BrigLinkEntryPoint {
    override fun extensions(): List<BrigLinkExtension> = listOf(
        DemoEngineProvider(),
        DemoThemeProvider(),
        DemoDlcModule(),
    )
}

package com.bubblelens.api

/**
 * 扩展入口点。
 *
 * 一个扩展 APK 往往想同时提供多类东西（比如一个引擎 + 一个 DLC 模块）。
 * 让入口类实现本接口并返回全部扩展即可；宿主会逐个注册。
 *
 * 如果入口类本身就是一个 [BrigLinkExtension]，也可以不实现本接口，
 * 宿主会把它当作单个扩展处理。
 */
interface BrigLinkEntryPoint {

    /** 本 APK 提供的全部扩展。 */
    fun extensions(): List<BrigLinkExtension>
}

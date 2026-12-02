package com.bubblelens.app.dlc

import android.content.Context
import com.bubblelens.api.dlc.DlcModule
import com.bubblelens.api.dlc.HookEvent
import com.bubblelens.api.dlc.HookHandler
import com.bubblelens.api.dlc.HookPoint
import com.bubblelens.app.extension.LoadedExtension

/**
 * DLC 挂载点分发器。
 *
 * 宿主在截图翻译流程的关键位置调用 [dispatch]，把事件依次交给
 * 已注册的处理器。处理器可以返回修改后的数据，也可以返回 null 表示不改。
 *
 * 单个处理器抛异常不会中断流程：捕获后记录，继续下一个。
 */
object DlcHost {

    private data class Registration(
        val moduleId: String,
        val priority: Int,
        val handler: HookHandler,
    )

    private val handlers = mutableMapOf<HookPoint, MutableList<Registration>>()
    private val modules = linkedMapOf<String, DlcModule>()
    private val failures = mutableListOf<String>()

    /** 已挂载的模块 id 列表。 */
    fun attachedIds(): List<String> = modules.keys.toList()

    /** 挂载失败原因，供设置页展示。 */
    fun failures(): List<String> = failures.toList()

    /** 挂载所有实现了 [DlcModule] 的扩展。幂等。 */
    fun attachAll(
        context: Context,
        loaded: List<LoadedExtension>,
        hostVersion: String,
    ) {
        val appContext = context.applicationContext
        loaded.forEach { ext ->
            val module = ext.extension as? DlcModule ?: return@forEach
            if (modules.containsKey(module.id)) return@forEach

            val dlcContext = DlcContextImpl(
                appContext = appContext,
                module = module,
                extensionResources = ext.resources,
                hostVersionName = hostVersion,
                onRegister = { point, priority, handler ->
                    handlers.getOrPut(point) { mutableListOf() }
                        .add(Registration(module.id, priority, handler))
                },
                onUnregister = { point ->
                    handlers[point]?.removeAll { it.moduleId == module.id }
                },
            )

            runCatching { module.onAttach(dlcContext) }
                .onSuccess { modules[module.id] = module }
                .onFailure {
                    failures += "${module.id}: ${it.message ?: it::class.java.simpleName}"
                    // 挂载失败时清掉它可能已经注册的处理器，保持状态一致。
                    handlers.values.forEach { list ->
                        list.removeAll { it.moduleId == module.id }
                    }
                }
        }
    }

    /**
     * 分发事件。
     *
     * 处理器按 priority 从高到低执行，后一个拿到前一个的输出。
     */
    fun dispatch(event: HookEvent): HookEvent {
        val list = handlers[event.point] ?: return event
        if (list.isEmpty()) return event

        var current = event
        list.sortedByDescending { it.priority }.forEach { registration ->
            val next = runCatching { registration.handler.handle(current) }
                .onFailure {
                    android.util.Log.w(
                        "BrigLinkDlc",
                        "处理器异常 ${registration.moduleId} @ ${event.point}",
                        it,
                    )
                }
                .getOrNull()
            if (next != null) current = next
        }
        return current
    }

    /** 便捷重载：只关心文本载荷。 */
    fun dispatchTexts(point: HookPoint, texts: List<String>): List<String> =
        dispatch(HookEvent(point = point, texts = texts)).texts

    /** 卸载全部模块。 */
    fun detachAll() {
        modules.values.forEach { module ->
            runCatching { module.onDetach() }
        }
        modules.clear()
        handlers.clear()
    }
}

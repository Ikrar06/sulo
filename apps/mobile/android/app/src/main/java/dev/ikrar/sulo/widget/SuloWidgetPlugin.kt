package dev.ikrar.sulo.widget

import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin

/**
 * The app's side of the "Tugas terdekat" widget (src/widget-native.ts): the nearest unfinished tasks and the
 * widget's words, written whenever the app's data changes, then every placed widget drawn again.
 */
@CapacitorPlugin(name = "SuloWidget")
class SuloWidgetPlugin : Plugin() {
    @PluginMethod
    fun setTasks(call: PluginCall) {
        val data = WidgetRules.from(call.data) ?: return call.reject("invalid")
        if (!TaskWidgetStore(context).save(data)) return call.reject("not written")
        Widgets.refreshAll(context)
        call.resolve()
    }

    @PluginMethod
    fun clear(call: PluginCall) {
        Widgets.clearAll(context)
        call.resolve()
    }
}

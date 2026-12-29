package dev.ikrar.sulo.coba

import android.content.Context
import dev.ikrar.sulo.core.device.PracticeAddresses
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.live.AndroidSulo
import java.net.InetAddress
import java.net.URI

private const val SIKOLA = "https://sikola-v2.unhas.ac.id"

/** Sulo's own public data, to try a sky before it is published. Without an address the real one is read. */
private val publicTwin = BuildConfig.SULO_DATA.takeIf { it.isNotEmpty() }?.let { mapOf("https://ikrar06.github.io" to it) }.orEmpty()

/** The three sites' practice twins on the home network. This build never reaches the campus. */
private class PracticeTwins(private val twins: Map<String, String>) : PracticeAddresses {
    init {
        for (address in twins.values) {
            val host = URI(address).host
            require(host.all { it.isDigit() || it == '.' } && InetAddress.getByName(host).isSiteLocalAddress) { "not on the home network" }
        }
    }

    override fun outgoing(url: String): String {
        val twin = twins.entries.firstOrNull { url.startsWith("${it.key}/") }
        check(twin != null || !URI(url).host.endsWith("unhas.ac.id")) { "no practice twin" }
        return if (twin == null) url else twin.value + url.removePrefix(twin.key)
    }

    /** Plain, as JSON, and as JSON inside JSON, which is how a batch with the token answers. */
    override fun incoming(text: String): String = twins.entries.fold(text) { all, (campus, practice) ->
        listOf("/", "\\/", "\\\\\\/").fold(all) { words, slash -> words.replace(practice.replace("/", slash), campus.replace("/", slash)) }
    }
}

/** The script knows only the campus's own address, so here it is told of the twin's instead. */
private fun practiceScript(script: String): String {
    val twin = URI(BuildConfig.NEOSIA_API)
    val rule = Regex("""(\w+)\.protocol!==`https:`\|\|\1\.hostname!==`api\.neosia\.unhas\.ac\.id`""")
    check(rule.findAll(script).count() == 1) { "the page script changed" }
    return rule.replace(script) { found -> "${found.groupValues[1]}.protocol!==`${twin.scheme}:`||${found.groupValues[1]}.host!==`${twin.authority}`" }
}

@Volatile
private var opened: AndroidSulo? = null

fun openSulo(context: Context): AndroidSulo? = opened ?: AndroidSulo.open(
    context, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
    calendar = context.assets.open("2026-2027.json").bufferedReader().use { it.readText() },
    neosiaClient = "0" to "latihan",
    practice = PracticeTwins(mapOf(SIKOLA to BuildConfig.SIKOLA, "https://api.neosia.unhas.ac.id" to BuildConfig.NEOSIA_API, "https://sipakamase.unhas.ac.id" to BuildConfig.SIPAKAMASE) + publicTwin),
    neosiaScript = practiceScript(context.assets.open("neosia-main.js").bufferedReader().use { it.readText() }),
    practiceSites = mapOf(Account.SIKOLA to BuildConfig.SIKOLA, Account.NEOSIA to BuildConfig.NEOSIA, Account.SIPAKAMASE to BuildConfig.SIPAKAMASE),
).also {
    opened = it
    it.remindOn(noticeDesk(context, it))
}

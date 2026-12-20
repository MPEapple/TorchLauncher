package com.torch.launcher.core

import android.content.Context
import com.torch.launcher.core.account.AccountStore
import com.torch.launcher.core.account.AuthlibAuth
import com.torch.launcher.core.account.MicrosoftAuth
import com.torch.launcher.core.account.TokenVault
import com.torch.launcher.core.content.ContentRepository
import com.torch.launcher.core.crash.CrashAnalyzer
import com.torch.launcher.core.download.DownloadQueue
import com.torch.launcher.core.download.FileDownloader
import com.torch.launcher.core.install.GameInstaller
import com.torch.launcher.core.install.loader.FabricLikeInstaller
import com.torch.launcher.core.install.loader.ForgeLikeInstaller
import com.torch.launcher.core.install.loader.LoaderCatalog
import com.torch.launcher.core.instance.InstanceArchive
import com.torch.launcher.core.instance.InstanceRepository
import com.torch.launcher.core.mod.ModRepository
import com.torch.launcher.core.modpack.ModpackImporter
import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.core.profile.PlayerProfile
import com.torch.launcher.core.profile.SkinVault
import com.torch.launcher.core.resource.PackScanner
import com.torch.launcher.core.runtime.GameLauncher
import com.torch.launcher.core.runtime.JreManager
import com.torch.launcher.core.runtime.JvmCatalog
import com.torch.launcher.core.save.SaveRepository
import com.torch.launcher.core.server.ServerList
import com.torch.launcher.core.update.UpdateChecker
import com.torch.launcher.core.util.Paths
import com.torch.launcher.core.version.VersionRepository
import java.io.File

object AppGraph {

    @Volatile
    private var app: Context? = null

    private fun ctx(): Context = app ?: error("AppGraph.init 尚未调用")

    fun init(context: Context) {
        if (app != null) return
        synchronized(this) {
            if (app == null) app = context.applicationContext
        }
    }

    val settings: LauncherSettings by lazy { LauncherSettings() }
    val paths: Paths by lazy { Paths(ctx()).also { it.ensure() } }
    val http: TorchHttp by lazy { TorchHttp() }
    val downloader: FileDownloader by lazy { FileDownloader(TorchHttp.defaultClient()) }
    val queue: DownloadQueue by lazy { DownloadQueue(downloader) }
    val versions: VersionRepository by lazy { VersionRepository(http, paths) }
    val instances: InstanceRepository by lazy { InstanceRepository(paths) }
    val installer: GameInstaller by lazy { GameInstaller(ctx(), paths, http, downloader, queue, versions) }
    val jre: JreManager by lazy { JreManager(ctx(), paths) }
    val launcher: GameLauncher by lazy { GameLauncher(ctx(), paths, jre) }
    val mods: ModRepository by lazy { ModRepository(paths) }
    val saves: SaveRepository by lazy { SaveRepository(paths, ctx().cacheDir) }
    val content: ContentRepository by lazy { ContentRepository(http, downloader, paths) }

    val loaderCatalog: LoaderCatalog by lazy { LoaderCatalog(http) }
    val fabricInstaller: FabricLikeInstaller by lazy { FabricLikeInstaller(http, paths, queue) }
    val forgeInstaller: ForgeLikeInstaller by lazy { ForgeLikeInstaller(http, paths, queue) { jre.runtimeHome() } }
    val microsoftAuth: MicrosoftAuth by lazy { MicrosoftAuth(http) }
    val authlibAuth: AuthlibAuth by lazy { AuthlibAuth(http) }
    val accounts: AccountStore by lazy {
        AccountStore(
            file = File(paths.root, "accounts.torch"),
            vault = TokenVault(),
            microsoft = microsoftAuth,
            authlib = authlibAuth,
        )
    }
    val servers: ServerList by lazy { ServerList(File(paths.root, "servers.json")) }
    val packs: PackScanner by lazy { PackScanner() }
    val modpack: ModpackImporter by lazy { ModpackImporter(http, paths, queue) }
    val archives: InstanceArchive by lazy { InstanceArchive() }
    val updates: UpdateChecker by lazy { UpdateChecker(http) }
    val jvmCatalog: JvmCatalog by lazy { JvmCatalog(http, paths) }
    val layouts: com.torch.launcher.input.store.LayoutRepository by lazy {
        com.torch.launcher.input.store.LayoutRepository(ctx())
    }
    val layoutMarket: com.torch.launcher.input.store.LayoutMarket by lazy {
        com.torch.launcher.input.store.LayoutMarket(http)
    }
    val profile: PlayerProfile by lazy { PlayerProfile() }
    val skinVault: SkinVault by lazy { SkinVault(ctx()) }
    val skinApply: com.torch.launcher.core.profile.SkinApply by lazy {
        com.torch.launcher.core.profile.SkinApply(accounts, microsoftAuth, authlibAuth, skinVault)
    }
    val host: com.torch.launcher.core.host.HostManager by lazy {
        com.torch.launcher.core.host.HostManager(paths, jre, downloader, http)
    }

    val crashAnalyzer: CrashAnalyzer get() = CrashAnalyzer
}

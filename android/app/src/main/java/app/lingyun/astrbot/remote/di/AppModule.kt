package app.lingyun.astrbot.remote.di

import android.content.Context
import app.lingyun.astrbot.remote.core.auth.KeystoreSecretBox
import app.lingyun.astrbot.remote.core.auth.SecretBox
import app.lingyun.astrbot.remote.core.net.AstrClient
import app.lingyun.astrbot.remote.core.notify.NotifyPrefs
import app.lingyun.astrbot.remote.core.profile.DataStoreStringStore
import app.lingyun.astrbot.remote.core.profile.ProfileStore
import app.lingyun.astrbot.remote.core.profile.StringStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = AstrClient.json

    @Provides
    @Singleton
    fun provideSecretBox(): SecretBox = KeystoreSecretBox()

    @Provides
    @Singleton
    fun provideStringStore(@ApplicationContext context: Context): StringStore =
        DataStoreStringStore(context)

    @Provides
    @Singleton
    fun provideProfileStore(
        store: StringStore,
        box: SecretBox,
        json: Json,
    ): ProfileStore = ProfileStore(store, box, json)

    @Provides
    @Singleton
    fun provideNotifyPrefs(store: StringStore): NotifyPrefs = NotifyPrefs(store)

    @Provides
    @Singleton
    fun provideHttpClient(): OkHttpClient = AstrClient.defaultHttpClient()
}

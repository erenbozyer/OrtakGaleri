package com.example.ortakgaleri.di

import com.example.ortakgaleri.BuildConfig
import com.example.ortakgaleri.data.backend.BackendFactory
import com.example.ortakgaleri.data.backend.supabase.SupabaseBackendFactory
import com.example.ortakgaleri.data.facade.TransferFacade
import com.example.ortakgaleri.data.proxy.AccessControlProxy
import com.example.ortakgaleri.data.proxy.OriginalMediaProxyManager
import com.example.ortakgaleri.data.proxy.RealGalleryActions
import com.example.ortakgaleri.data.repository.DefaultSessionManager
import com.example.ortakgaleri.data.repository.DefaultSpaceRepository
import com.example.ortakgaleri.data.upload.ExifExtractingUploader
import com.example.ortakgaleri.data.upload.RawUploader
import com.example.ortakgaleri.data.upload.RetryUploader
import com.example.ortakgaleri.data.upload.ThumbnailUploader
import com.example.ortakgaleri.domain.command.CommandQueue
import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.observer.FolderChannel
import com.example.ortakgaleri.domain.repository.GalleryActions
import com.example.ortakgaleri.domain.repository.MediaUploader
import com.example.ortakgaleri.domain.repository.SessionManager
import com.example.ortakgaleri.domain.repository.SpaceRepository
import com.example.ortakgaleri.domain.strategy.CompositeQualityCheck
import com.example.ortakgaleri.domain.strategy.DuplicateNameOrSizeCheck
import com.example.ortakgaleri.domain.strategy.MinResolutionCheck
import com.example.ortakgaleri.domain.strategy.QualityCheck
import com.example.ortakgaleri.domain.time.Clock
import com.example.ortakgaleri.domain.time.MutableClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideMutableClock(): MutableClock = MutableClock(Instant.parse("2026-12-21T12:00:00Z"))

    @Provides
    @Singleton
    fun provideClock(mutableClock: MutableClock): Clock = mutableClock

    @Provides
    @Singleton
    fun providePatternTraceRecorder(): PatternTraceRecorder = PatternTraceRecorder()

    @Provides
    @Singleton
    fun provideFolderChannel(): FolderChannel = FolderChannel()

    @Provides
    @Singleton
    fun provideBackendFactory(
        clock: Clock,
        folderChannel: FolderChannel
    ): BackendFactory = SupabaseBackendFactory(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        apiKey = BuildConfig.SUPABASE_ANON_KEY,
        clock = clock,
        folderChannel = folderChannel
    )

    @Provides
    @Singleton
    fun provideSessionManager(
        backendFactory: BackendFactory,
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): SessionManager = DefaultSessionManager(backendFactory, clock, traceRecorder)

    @Provides
    @Singleton
    fun provideSpaceRepository(
        backendFactory: BackendFactory,
        folderChannel: FolderChannel,
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): SpaceRepository = DefaultSpaceRepository(
        backendFactory = backendFactory,
        folderChannel = folderChannel,
        clock = clock,
        traceRecorder = traceRecorder,
        loadSynchronously = false
    )

    @Provides
    @Singleton
    fun provideOriginalMediaProxyManager(
        backendFactory: BackendFactory,
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): OriginalMediaProxyManager =
        OriginalMediaProxyManager(backendFactory.storage(), clock, traceRecorder)

    @Provides
    @Singleton
    fun provideMediaUploader(
        backendFactory: BackendFactory,
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): MediaUploader {
        // Decorator chain: Retry -> Thumbnail -> Exif -> Raw
        val raw = RawUploader(backendFactory.storage(), traceRecorder)
        val exif = ExifExtractingUploader(raw, traceRecorder)
        val thumb = ThumbnailUploader(exif, backendFactory.storage(), traceRecorder)
        return RetryUploader(thumb, maxRetries = 2, clock = clock, traceRecorder = traceRecorder)
    }

    @Provides
    @Singleton
    fun provideGalleryActions(
        backendFactory: BackendFactory,
        spaceRepository: SpaceRepository,
        uploader: MediaUploader,
        originalProxy: OriginalMediaProxyManager,
        sessionManager: SessionManager,
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): GalleryActions {
        val real = RealGalleryActions(
            backendFactory = backendFactory,
            spaceRepository = spaceRepository,
            uploader = uploader,
            originalProxy = originalProxy,
            sessionManager = sessionManager,
            clock = clock,
            traceRecorder = traceRecorder
        )
        return AccessControlProxy(
            delegate = real,
            sessionManager = sessionManager,
            spaceRepository = spaceRepository,
            clock = clock,
            traceRecorder = traceRecorder
        )
    }

    @Provides
    @Singleton
    fun provideCommandQueue(
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): CommandQueue = CommandQueue(clock = clock, traceRecorder = traceRecorder)

    @Provides
    @Singleton
    fun provideQualityCheck(): QualityCheck = CompositeQualityCheck(
        listOf(DuplicateNameOrSizeCheck(), MinResolutionCheck())
    )

    @Provides
    @Singleton
    fun provideTransferFacade(
        galleryActions: GalleryActions,
        spaceRepository: SpaceRepository,
        commandQueue: CommandQueue,
        qualityCheck: QualityCheck,
        clock: Clock,
        traceRecorder: PatternTraceRecorder
    ): TransferFacade = TransferFacade(
        galleryActions = galleryActions,
        spaceRepository = spaceRepository,
        commandQueue = commandQueue,
        qualityCheck = qualityCheck,
        clock = clock,
        traceRecorder = traceRecorder
    )
}

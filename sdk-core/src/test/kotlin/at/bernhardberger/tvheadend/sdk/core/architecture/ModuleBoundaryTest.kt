package at.bernhardberger.tvheadend.sdk.core.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoConstructorDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.declaration.KoParameterDeclaration
import com.lemonappdev.konsist.api.declaration.KoPropertyDeclaration
import com.lemonappdev.konsist.api.declaration.KoTypeArgumentDeclaration
import com.lemonappdev.konsist.api.declaration.combined.KoClassAndInterfaceAndObjectDeclaration
import com.lemonappdev.konsist.api.declaration.type.KoTypeDeclaration
import com.lemonappdev.konsist.api.provider.KoContainingDeclarationProvider
import com.lemonappdev.konsist.api.provider.KoDeclarationCastProvider
import com.lemonappdev.konsist.api.provider.KoSourceDeclarationProvider
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider
import com.lemonappdev.konsist.api.verify.assertTrue
import java.io.File
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class ModuleBoundaryTest {
    private val repositoryRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { file ->
        file.parentFile
    }.first { file -> File(file, "settings.gradle.kts").isFile }

    private val modulePackages = mapOf(
        "sdk-android" to "at.bernhardberger.tvheadend.sdk.android",
        "sdk-core" to "at.bernhardberger.tvheadend.sdk.core",
        "sdk-media3" to "at.bernhardberger.tvheadend.sdk.media3",
        "sdk-playback" to "at.bernhardberger.tvheadend.sdk.playback",
        "sdk-testing" to "at.bernhardberger.tvheadend.sdk.testing",
    )

    @Test
    fun `production sources stay inside their module package`() {
        modulePackages.forEach { (module, packagePrefix) ->
            val javaProductionSources = File(repositoryRoot, "$module/src/main")
                .walkTopDown()
                .filter { file -> file.isFile && file.extension == "java" }
                .map { it.relativeTo(repositoryRoot).invariantSeparatorsPath }
                .toSet()
            // Narrow package-private access to maintained Media3 parsing/seeking helpers.
            val maintainedReader = "sdk-media3/src/main/java/androidx/media3/extractor/ts/PrefixPreservingH264Reader.java"
            val maintainedSeeker = "sdk-media3/src/main/java/androidx/media3/extractor/ts/GrowingTsBinarySearch.java"
            val maintainedVarint = "sdk-media3/src/main/java/androidx/media3/extractor/mkv/GrowingMatroskaVarint.java"
            assertEquals(
                if (module == "sdk-media3") setOf(maintainedReader, maintainedSeeker, maintainedVarint) else emptySet(),
                javaProductionSources,
                "$module has an unexpected Java production source",
            )
            val files = productionScope(module).files
            assertFalse(files.isEmpty(), "$module must have production source")
            files.assertTrue { file ->
                val packageName = file.packagee?.name.orEmpty()
                packageName == packagePrefix || packageName.startsWith("$packagePrefix.")
            }
        }
    }

    @Test
    fun `pure JVM modules import no Android or Media3 types`() {
        val forbiddenPrefixes = listOf("android.", "androidx.", "com.android.")
        listOf("sdk-core", "sdk-playback", "sdk-testing").forEach { module ->
            productionScope(module).files.assertTrue { file ->
                forbiddenPrefixes.none(file.text::contains) &&
                    file.imports.none { declaration ->
                        forbiddenPrefixes.any(declaration.name::startsWith)
                    }
            }
        }
    }

    @Test
    fun `only the Android service module imports Coil`() {
        modulePackages.keys.filterNot { module -> module == "sdk-android" }.forEach { module ->
            productionScope(module).files.assertTrue { file ->
                !file.text.contains("coil3.") &&
                    file.imports.none { declaration -> declaration.name.startsWith("coil3.") }
            }
        }
    }

    @Test
    fun `only the core gateway implementation may import HTSP`() {
        modulePackages.keys.forEach { module ->
            productionScope(module).files.assertTrue { file ->
                val htspPrefix = "at.bernhardberger.tvheadend.htsp."
                val referencesHtsp = file.text.contains(htspPrefix) || file.imports.any { declaration ->
                    declaration.name.startsWith(htspPrefix)
                }
                val packageName = file.packagee?.name.orEmpty()
                val gatewayPackage = "at.bernhardberger.tvheadend.sdk.core.gateway.htsp"
                !referencesHtsp || packageName == gatewayPackage || packageName.startsWith("$gatewayPackage.")
            }
        }
    }

    @Test
    fun `playback and testing never depend on core gateway internals`() {
        listOf("sdk-playback", "sdk-testing").forEach { module ->
            productionScope(module).files.assertTrue { file ->
                val forbiddenPrefix = "at.bernhardberger.tvheadend.sdk.core.gateway"
                !file.text.contains(forbiddenPrefix) &&
                    file.imports.none { declaration -> declaration.name.startsWith(forbiddenPrefix) }
            }
        }
    }

    @Test
    fun `HTSP implementation contains no public top level SDK declarations`() {
        val publicDeclaration = Regex(
            pattern = "^public\\s+(?:(?:data|sealed)\\s+)*(?:class|interface|object|fun|val|var|typealias)\\b",
            option = RegexOption.MULTILINE,
        )
        productionScope("sdk-core").files
            .filter { file ->
                val packageName = file.packagee?.name.orEmpty()
                packageName == "at.bernhardberger.tvheadend.sdk.core.gateway.htsp" ||
                    packageName.startsWith("at.bernhardberger.tvheadend.sdk.core.gateway.htsp.")
            }
            .assertTrue { file -> !publicDeclaration.containsMatchIn(file.text) }
    }

    @Test
    fun `public SDK type set remains deliberate and reachable from the session API`() {
        val publicType = Regex(
            "public\\s+(?:(?:data|sealed|value|annotation)\\s+)*(?:class|interface|enum\\s+class|object)\\s+(\\w+)",
        )
        val coreApi = productionScope("sdk-core").files
            .filter { file -> file.packagee?.name == "at.bernhardberger.tvheadend.sdk.core" }
            .joinToString("\n") { file -> file.text }
        val actual = publicType.findAll(coreApi).map { match -> match.groupValues[1] }.toSet()
        val expected = setOf(
            "ChannelId",
            "ArtworkId",
            "ChannelIcon",
            "ImageCache",
            "RemoteUrl",
            "RemoteArtworkUrl",
            "ProgrammeImage",
            "Remote",
            "ArtworkContent",
            "ArtworkLoadResult",
            "ArtworkLoader",
            "CachedArtworkReference",
            "MetadataCachePolicy",
            "SessionCache",
            "CacheStatistics",
            "ChannelTagId",
            "EventId",
            "EpgEpisodeId",
            "EpgCredit",
            "EpgCreditRole",
            "EpgSeriesLinkId",
            "DvrEntryId",
            "AutorecRuleId",
            "TimerecRuleId",
            "DvrConfigId",
            "DvrEntryState",
            "DvrSubscriptionError",
            "DvrRecordingFile",
            "DvrRecordingStream",
            "DvrEntry",
            "DvrEventEntries",
            "AutorecRule",
            "TimerecRule",
            "DvrSnapshot",
            "DvrRepositoryState",
            "DvrConfiguration",
            "DvrDiskSpace",
            "DvrConfigurationsState",
            "DvrDiskSpaceState",
            "DvrRepository",
            "DvrSchedule",
            "Programme",
            "ExplicitTime",
            "DvrScheduleRequest",
            "DvrEntryUpdate",
            "DvrChange",
            "DvrChangeKind",
            "DvrChangeOrigin",
            "DvrMutationKind",
            "External",
            "ThisClient",
            "RecordingRuleChannel",
            "SpecificChannel",
            "AllChannels",
            "AutorecRuleCreate",
            "AutorecTime",
            "AnyTime",
            "At",
            "DvrPriority",
            "DuplicateDetection",
            "BroadcastType",
            "DvrRemoval",
            "ServerDefault",
            "Days",
            "UntilSpaceNeeded",
            "Forever",
            "DvrRetention",
            "UntilFilesRemoved",
            "AutorecRuleUpdate",
            "TimerecRuleCreate",
            "TimerecRuleUpdate",
            "DvrMutationResult",
            "Confirmed",
            "AcceptedButUnconfirmed",
            "DvrPlaybackProgress",
            "DvrPlaybackExit",
            "DvrProgressResult",
            "Accepted",
            "DvrProgressPolicy",
            "DvrResumeOffer",
            "Resume",
            "StartOver",
            "DvrProgressTracker",
            "DvrCutpointAction",
            "DvrCutpoint",
            "DvrCutpointsResult",
            "Available",
            "Failed",
            "ChannelService",
            "ChannelMediaKind",
            "MetadataRefreshTimes",
            "Channel",
            "ChannelTag",
            "ChannelCatalog",
            "ChannelRepositoryState",
            "RetainedMetadataAuthority",
            "Empty",
            "Unknown",
            "Denied",
            "Synchronizing",
            "Current",
            "Stale",
            "SessionObservation",
            "SessionGenerationIdentity",
            "CurrentSessionObservation",
            "PlaybackBinding",
            "Live",
            "Recording",
            "PlaybackBindingResult",
            "Bound",
            "TargetUnavailable",
            "RecordingPlaybackAdmission",
            "GrowingRecordingContainer",
            "Completed",
            "Growing",
            "GrowingDeferred",
            "EpgRating",
            "EpgEpisode",
            "EpgEvent",
            "ContentCategory",
            "ContentGenre",
            "ContentSubgenre",
            "EpgCoverage",
            "EpgCoveragePolicy",
            "EpgCoverageAcquisitionResult",
            "EpgCoverageBatchSettlement",
            "EpgCoverageBatchResult",
            "CoveredWithData",
            "CoveredEmpty",
            "TargetAbsent",
            "Rejected",
            "Ineligible",
            "CapacityExhausted",
            "ObservationExpired",
            "EpgSearchRequest",
            "EpgSearchResult",
            "EpgSnapshot",
            "EpgRepositoryState",
            "EpgRepository",
            "TvheadendSession",
            "ServerProfile",
            "ServerAuthentication",
            "ServerProfileStore",
            "ServerProfileId",
            "ServerProfileSummary",
            "ServerProfileListResult",
            "ServerProfileWriteResult",
            "Applied",
            "NotFound",
            "ServerProfileAuthenticationMode",
            "ServerProfileReadResult",
            "Missing",
            "Anonymous",
            "Password",
            "SessionCommandResult",
            "SessionState",
            "Disconnected",
            "Connecting",
            "Synchronizing",
            "Ready",
            "Unavailable",
            "SessionFailure",
            "SessionFailureKind",
            "SessionRecoveryDisposition",
            "ServerCapabilities",
            "CapabilityAccess",
            "RecordingProgressCapability",
            "StreamProfileId",
            "StreamProfile",
            "StreamProfilesResult",
            "TvheadendTestingApi",
            "SessionGenerationTestAuthority",
            "TvheadendTestResultFactory",
        )

        assertEquals(expected, actual)
    }

    @Test
    fun `public suspending SDK calls use typed outcomes or lifecycle Unit`() {
        val publicApi = listOf(
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/TvheadendSession.kt",
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/DvrRepository.kt",
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/PlaybackBinding.kt",
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/EpgRepository.kt",
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/Artwork.kt",
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/ServerProfileStore.kt",
            "../sdk-media3/src/main/kotlin/at/bernhardberger/tvheadend/sdk/media3/TvheadendPlaybackCoordinator.kt",
        ).joinToString(" ") { path -> File(path).readText() }.replace(Regex("\\s+"), " ")
        val expectedSignatures = listOf(
            "public suspend fun connect(profile: ServerProfile): SessionCommandResult",
            "public suspend fun retry(): SessionCommandResult",
            "public suspend fun disconnect()",
            "public suspend fun shutdown()",
            "public suspend fun awaitCurrentSession( replaced: CurrentSessionObservation? = null, ): CurrentSessionObservation",
            "public suspend fun getStreamProfiles( currentSession: CurrentSessionObservation, ): StreamProfilesResult",
            "public suspend fun search( currentSession: CurrentSessionObservation, request: EpgSearchRequest, ): EpgSearchResult",
            "public suspend fun acquireCoverage( currentSession: CurrentSessionObservation, channelId: ChannelId, through: Instant, ): EpgCoverageAcquisitionResult",
            "public suspend fun acquireCoverageBatch( currentSession: CurrentSessionObservation, channelIds: List<ChannelId>, through: Instant, ): EpgCoverageBatchResult",
            "public suspend fun acquireCoverageBatchFromIds( currentSession: CurrentSessionObservation, channelIds: LongArray, through: Instant, ): EpgCoverageBatchResult",
            "public suspend fun loadArtwork( currentSession: CurrentSessionObservation, artworkId: ArtworkId, ): ArtworkLoadResult",
            "public suspend fun loadCachedArtwork(reference: CachedArtworkReference): ArtworkLoadResult",
            "public suspend fun profiles(): ServerProfileListResult",
            "public suspend fun loadActive(): ServerProfileReadResult",
            "public suspend fun load(id: ServerProfileId): ServerProfileReadResult",
            "public suspend fun addAnonymous( host: String, port: Int = DEFAULT_HTSP_PORT, label: String? = null, activate: Boolean = false, ): ServerProfileWriteResult",
            "public suspend fun addPassword( host: String, port: Int = DEFAULT_HTSP_PORT, username: String, password: String, label: String? = null, activate: Boolean = false, ): ServerProfileWriteResult",
            "public suspend fun updateAnonymous( id: ServerProfileId, host: String, port: Int, label: String?, ): ServerProfileWriteResult",
            "public suspend fun updatePassword( id: ServerProfileId, host: String, port: Int, username: String, password: String, label: String?, ): ServerProfileWriteResult",
            "public suspend fun updateLabel(id: ServerProfileId, label: String?): ServerProfileWriteResult",
            "public suspend fun setActive(id: ServerProfileId): ServerProfileWriteResult",
            "public suspend fun remove(id: ServerProfileId): ServerProfileWriteResult",
            "public suspend fun clearAll(): ServerProfileListResult",
            "public suspend fun scheduleEntry( currentSession: CurrentSessionObservation, request: DvrScheduleRequest, ): DvrMutationResult<DvrEntryId>",
            "public suspend fun updateEntry( currentSession: CurrentSessionObservation, id: DvrEntryId, update: DvrEntryUpdate, ): DvrMutationResult<Unit>",
            "public suspend fun updateWatchState( currentSession: CurrentSessionObservation, id: DvrEntryId, watched: Boolean, ): DvrProgressResult",
            "public suspend fun resetResume( currentSession: CurrentSessionObservation, id: DvrEntryId, ): DvrProgressResult",
            "public suspend fun stopEntry( currentSession: CurrentSessionObservation, id: DvrEntryId, ): DvrMutationResult<Unit>",
            "public suspend fun cancelEntry( currentSession: CurrentSessionObservation, id: DvrEntryId, ): DvrMutationResult<Unit>",
            "public suspend fun deleteEntry( currentSession: CurrentSessionObservation, id: DvrEntryId, ): DvrMutationResult<Unit>",
            "public suspend fun createAutorecRule( currentSession: CurrentSessionObservation, request: AutorecRuleCreate, ): DvrMutationResult<AutorecRuleId>",
            "public suspend fun updateAutorecRule( currentSession: CurrentSessionObservation, id: AutorecRuleId, update: AutorecRuleUpdate, ): DvrMutationResult<Unit>",
            "public suspend fun deleteAutorecRule( currentSession: CurrentSessionObservation, id: AutorecRuleId, ): DvrMutationResult<Unit>",
            "public suspend fun createTimerecRule( currentSession: CurrentSessionObservation, request: TimerecRuleCreate, ): DvrMutationResult<TimerecRuleId>",
            "public suspend fun updateTimerecRule( currentSession: CurrentSessionObservation, id: TimerecRuleId, update: TimerecRuleUpdate, ): DvrMutationResult<Unit>",
            "public suspend fun deleteTimerecRule( currentSession: CurrentSessionObservation, id: TimerecRuleId, ): DvrMutationResult<Unit>",
            "public suspend fun open( consumer: SubscriptionEventConsumer, options: SubscriptionOptions, ): SubscriptionOpenResult",
            "public suspend fun cutpoints(): DvrCutpointsResult",
            "public suspend fun openRecording(): RecordingFileResult<RecordingFile>",
            "public suspend fun reportProgress( growingLease: GrowingRecordingFileLease?, progress: DvrPlaybackProgress, ): DvrProgressResult",
            "public suspend fun run()",
            "public suspend fun withLifetime( drainTimeout: Duration, block: suspend CoroutineScope.(TvheadendPlaybackCoordinator) -> Unit, ): PlaybackShutdownResult",
            "public suspend fun setLiveTarget( binding: PlaybackBinding.Live, options: LivePlaybackOptions = LivePlaybackOptions(), ): PlaybackTargetResult",
            "public suspend fun setLiveTarget( session: TvheadendSession, currentSession: CurrentSessionObservation, channelId: ChannelId, options: LivePlaybackOptions = LivePlaybackOptions(), ): LivePlaybackTargetResult",
            "public suspend fun setRecordingTarget( binding: PlaybackBinding.Recording, start: RecordingPlaybackStart = RecordingPlaybackStart.RESUME, ): PlaybackTargetResult",
            "public suspend fun setRecordingTarget( binding: PlaybackBinding.Recording, position: Duration, ): PlaybackTargetResult",
            "public suspend fun recoverRecordingTarget( binding: PlaybackBinding.Recording, position: Duration, fallbackStart: RecordingPlaybackStart = RecordingPlaybackStart.RESUME, ): PlaybackTargetResult",
            "public suspend fun releaseRecordingTarget(): RecordingReleaseResult",
            "public suspend fun continueRecordingTarget( binding: PlaybackBinding.Recording? = null, ): PlaybackTargetResult",
            "public suspend fun seekTimeshiftBy(offset: Duration): TimeshiftContentSeekResult",
            "public suspend fun seekTimeshift(target: TimeshiftContentTarget): TimeshiftContentSeekResult",
            "public suspend fun seekTimeshift(selection: TimeshiftSeekSelection): TimeshiftContentSeekResult",
            "public suspend fun timeshiftPlaybackPosition(): TimeshiftPlaybackPosition",
            "public suspend fun returnToLive(): TimeshiftCommandResult",
            "public suspend fun pauseTimeshift(): TimeshiftCommandResult",
            "public suspend fun resumeTimeshift(): TimeshiftCommandResult",
            "public suspend fun setLivePriority(priority: LiveSubscriptionPriority): TimeshiftCommandResult",
            "public suspend fun stop(): PlaybackStopResult",
            "public suspend fun shutdown(drainTimeout: Duration): PlaybackShutdownResult",
            "public suspend fun shutdown(drainTimeout: Duration): PlaybackShutdownResult",
            "public suspend fun shutdownMillis(drainTimeoutMillis: Long): PlaybackShutdownResult",
            "public suspend fun join(): Unit",
        )

        assertEquals(expectedSignatures.size, Regex("public suspend fun ").findAll(publicApi).count())
        expectedSignatures.forEach { signature ->
            org.junit.jupiter.api.Assertions.assertTrue(
                publicApi.contains(signature),
                "Missing typed public suspending signature",
            )
        }
        assertEquals(
            2,
            Regex(
                Regex.escape(
                    "public suspend fun shutdown(drainTimeout: Duration): PlaybackShutdownResult",
                ),
            ).findAll(publicApi).count(),
        )
        assertTrue("public sealed interface PlaybackCoordinatorLifetime" in publicApi)
    }

    @Test
    fun `playback and testing infrastructure APIs remain deliberate and opt in`() {
        val expectedPlayback = setOf(
            "ExperimentalTvheadendApi",
            "TvheadendFailure",
            "SubscriptionInfrastructureApi",
            "SubscriptionId",
            "SubscriptionChannelId",
            "StreamIndex",
            "SubscriptionBinary",
            "SubscriptionEvent",
            "SubscriptionStream",
            "SubscriptionStreamType",
            "SubscriptionIssueCategory",
            "SubscriptionIssue",
            "SubscriptionCondition",
            "MuxFrameType",
            "SkipOutcome",
            "SubscriptionTermination",
            "SubscriptionOperationResult",
            "SubscriptionConfirmation",
            "SubscriptionOptions",
            "SubscriptionSeekTarget",
            "SubscriptionConnection",
            "SubscriptionEventConsumer",
            "SubscriptionTracks",
            "SubscriptionState",
            "SubscriptionTerminalReason",
            "SubscriptionSeekInvalidation",
            "SubscriptionSeekResult",
            "SubscriptionDiagnostics",
            "LiveSubscriptionSource",
            "LiveFrontendState",
            "LiveFrontendDiagnostics",
            "LiveQueueDiagnostics",
            "LiveTrackDiagnostics",
            "LiveSubscriptionDiagnostics",
            "LiveSubscriptionPriority",
            "LiveRetuneBudget",
            "LiveRetuneDecision",
            "SubscriptionOpenResult",
            "SubscriptionCloseResult",
            "ActiveSubscription",
            "SubscriptionOpener",
            "SubscriptionManager",
            "createSubscriptionManager",
            "RecordingFileResult",
            "RecordingFile",
            "RecordingFileOpener",
            "GrowingRecordingFileLease",
            "GrowingRecordingFileReader",
            "RecordingFileReader",
            "createRecordingFileReader",
            "MAX_RECORDING_READ_BYTES",
            "DEFAULT_RECORDING_READ_AHEAD_BYTES",
            "RECORDING_END_OF_INPUT",
        )
        val expectedTesting = setOf(
            "FakeArtworkLoader",
            "ChannelCatalogFixture",
            "DvrRecordingFixture",
            "FakeSessionCache",
            "FakeDvrRepository",
            "FakeEpgRepository",
            "FakeGrowingRecording",
            "FakePlaybackApi",
            "FakeServerProfileStore",
            "FakeServerProfileStoreCall",
            "FakeSessionCall",
            "FakeSessionObservation",
            "FakeTvheadendSession",
            "ScriptedSubscriptionCall",
            "ScriptedSubscriptionConnection",
            "ScriptedSubscriptionRegistration",
            "SubscriptionBinaryFixture",
        )
        val expectedMedia3 = setOf(
            "TvheadendLiveStartBuffer",
            "TvheadendLoadControl",
            "LivePlaybackObservation",
            "LiveTimeshiftState",
            "TimeshiftContentTarget",
            "TimeshiftSeekSelection",
            "TimeshiftSeekToken",
            "TimeshiftTimeline",
            "TimeshiftWallClockMapping",
            "TimeshiftPlaybackPosition",
            "TimeshiftContentSeekResult",
            "TimeshiftTestFixture",
            "LivePlaybackTargetResult",
            "TimeshiftCommandDisposition",
            "PlaybackOutcomeCategory",
            "TimeshiftCommandResult",
            "PlaybackShutdownResult",
            "PausedSeekConfirmation",
            "PlaybackCoordinatorLifetime",
            "PlaybackRecoveryPolicy",
            "PlaybackRecoveryReason",
            "PlaybackStopResult",
            "PlaybackStopOutcome",
            "PlaybackTargetDisposition",
            "PlaybackTargetResult",
            "RecordingReleaseResult",
            "RecordingPlaybackStart",
            "RecordingPlaybackFailure",
            "RecordingPlaybackFailureCategory",
            "LivePlaybackOptions",
            "TvheadendPlaybackRecovery",
            "TvheadendAudioOutputProvider",
            "TvheadendPlaybackCoordinator",
            "TvheadendRecordingException",
            "VideoScanType",
            "createTvheadendPlaybackRecovery",
            "createTvheadendPlaybackCoordinator",
            "createTvheadendRenderersFactory",
            "createTvheadendLoadControl",
            "isTvheadendLive",
            "videoScanType",
        )
        val expectedAndroid = setOf(
            "ServerProfileEditReadResult",
            "TvheadendDiscovery",
            "TvheadendDiscoveryTestFactory",
            "DiscoveredTvheadendServer",
            "TvheadendDiscoveryState",
            "TvheadendDiscoveryFailure",
            "TvheadendConnectivity",
            "TvheadendConnectivityStatus",
            "TvheadendElapsedTimeSource",
            "TvheadendServerProfileStore",
            "TvheadendArtwork",
            "TvheadendArtworkLoadException",
            "addTvheadendArtwork",
        )

        assertPublicInfrastructure("sdk-android", expectedAndroid, unannotatedCount = expectedAndroid.size - 1)
        // Codec classification, live priority and display diagnostics are stable for sdk-media3 callers.
        assertPublicInfrastructure("sdk-playback", expectedPlayback, unannotatedCount = 13)
        assertPublicInfrastructure("sdk-testing", expectedTesting, unannotatedCount = 10)
        val fakeSessionSource = File(
            repositoryRoot,
            "sdk-testing/src/main/kotlin/at/bernhardberger/tvheadend/sdk/testing/FakeTvheadendSession.kt",
        ).readText()
        val fakePlaybackFunctions = Regex("^[\\t ]*@FakePlaybackApi\\s+public fun (\\w+)", RegexOption.MULTILINE)
            .findAll(fakeSessionSource)
            .map { match -> match.groupValues[1] }
            .toSet()
        assertEquals(
            setOf(
                "scriptLivePlaybackSuccess",
                "scriptRecordingPlaybackSuccess",
                "scriptGrowingRecordingPlayback",
                "scriptLivePlaybackFailure",
                "scriptRecordingPlaybackFailure",
            ),
            fakePlaybackFunctions,
        )
        // The coordinator factory retains stable and experimental overloads under the same name.
        assertPublicInfrastructure("sdk-media3", expectedMedia3, unannotatedCount = 30, annotatedOverloadCount = 1)

        val coordinatorApi = File(
            "../sdk-media3/src/main/kotlin/at/bernhardberger/tvheadend/sdk/media3/" +
                "TvheadendPlaybackCoordinator.kt",
        ).readText().replace(Regex("\\s+"), " ")
        assertTrue(
            coordinatorApi.contains(
                "public fun createTvheadendPlaybackCoordinator( player: ExoPlayer,",
            ) && !coordinatorApi.contains(
                "public fun createTvheadendPlaybackCoordinator( session:",
            ),
            "Playback coordinator creation must not retain unused session authority",
        )

        val sessionApi = java.io.File(
            "src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/TvheadendSession.kt",
        ).readText().replace(Regex("\\s+"), " ")
        org.junit.jupiter.api.Assertions.assertTrue(
            !sessionApi.contains("public val subscriptions:") &&
                !sessionApi.contains("public val recordings:"),
            "Raw playback openers must not be exposed by the public session",
        )
        org.junit.jupiter.api.Assertions.assertTrue(
            sessionApi.contains(
                "public fun bindLivePlayback( currentSession: CurrentSessionObservation, " +
                    "channelId: ChannelId, ): PlaybackBindingResult<PlaybackBinding.Live>",
            ) && sessionApi.contains(
                "public fun bindRecordingPlayback( currentSession: CurrentSessionObservation, " +
                    "recordingId: DvrEntryId, ): PlaybackBindingResult<PlaybackBinding.Recording>",
            ),
            "Public playback authority must be created from one current-session observation",
        )
        org.junit.jupiter.api.Assertions.assertTrue(
            sessionApi.contains("public val observation: StateFlow<SessionObservation>"),
            "Missing aggregate observation on the public session",
        )
        org.junit.jupiter.api.Assertions.assertTrue(
            sessionApi.contains("public val epgRepository: EpgRepository"),
            "Missing EPG repository on the public session",
        )
        org.junit.jupiter.api.Assertions.assertTrue(
            sessionApi.contains("public val dvrRepository: DvrRepository"),
            "Missing DVR repository on the public session",
        )
        org.junit.jupiter.api.Assertions.assertTrue(
            !sessionApi.contains("public val state: StateFlow<SessionState>") &&
                !sessionApi.contains("public val channelRepository:") &&
                !sessionApi.contains("public val recordingProgressCapability:"),
            "Independent public session observation flows were not removed",
        )
        val artworkApi = File(
            "../sdk-android/src/main/kotlin/at/bernhardberger/tvheadend/sdk/android/TvheadendArtwork.kt",
        ).readText().replace(Regex("\\s+"), " ")
        assertTrue(
            artworkApi.contains(
                "public fun create( session: TvheadendSession, " +
                    "currentSession: CurrentSessionObservation, id: ArtworkId, ): TvheadendArtwork",
            ) && artworkApi.contains(
                "public fun ComponentRegistry.Builder.addTvheadendArtwork(): ComponentRegistry.Builder",
            ) && artworkApi.contains(
                "public class TvheadendArtworkLoadException( public val failure: TvheadendFailure, )",
            ),
            "Artwork integration must retain provenance, register atomically, and preserve failures",
        )
        assertEquals(1, Regex("public fun create\\(").findAll(artworkApi).count())
    }

    @Test
    fun `every hand written public SDK type is reachable from a public entry point`() {
        val scope = listOf("sdk-android", "sdk-core", "sdk-playback", "sdk-testing", "sdk-media3")
            .map(::productionScope)
            .reduce(KoScope::plus)
        val publicTypes = scope.classesAndInterfacesAndObjects(includeNested = true, includeLocal = false)
            .filter(::isEffectivelyPublic)
            .mapNotNull { declaration ->
                declaration.fullyQualifiedName?.let { name -> name to declaration }
            }
            .toMap()
        val reachable = LinkedHashSet<String>()
        val pending = ArrayDeque<KoClassAndInterfaceAndObjectDeclaration>()

        fun enqueue(declaration: KoClassAndInterfaceAndObjectDeclaration?) {
            declaration ?: return
            val name = declaration.fullyQualifiedName ?: return
            if (name in publicTypes && reachable.add(name)) pending.addLast(declaration)
        }

        scope.functions(includeLocal = false, includeNested = false)
            .filter { function ->
                function.hasPublicOrDefaultModifier &&
                    function.name in setOf(
                        "createTvheadendSession",
                        "addTvheadendArtwork",
                        "createSubscriptionManager",
                        "createRecordingFileReader",
                        "createTvheadendPlaybackRecovery",
                        "createTvheadendPlaybackCoordinator",
                        "createTvheadendRenderersFactory",
                        "createTvheadendLoadControl",
                        "videoScanType",
                    )
            }
            .forEach { function -> function.referencedPublicTypes().forEach(::enqueue) }
        setOf(
            "at.bernhardberger.tvheadend.sdk.android.TvheadendConnectivity",
            "at.bernhardberger.tvheadend.sdk.android.TvheadendElapsedTimeSource",
            "at.bernhardberger.tvheadend.sdk.android.TvheadendServerProfileStore",
            "at.bernhardberger.tvheadend.sdk.android.TvheadendDiscovery",
            "at.bernhardberger.tvheadend.sdk.android.TvheadendArtwork",
            "at.bernhardberger.tvheadend.sdk.android.TvheadendArtworkLoadException",
            "at.bernhardberger.tvheadend.sdk.playback.SubscriptionInfrastructureApi",
            "at.bernhardberger.tvheadend.sdk.playback.ExperimentalTvheadendApi",
            "at.bernhardberger.tvheadend.sdk.playback.LiveRetuneBudget",
            "at.bernhardberger.tvheadend.sdk.media3.PlaybackRecoveryReason",
            "at.bernhardberger.tvheadend.sdk.media3.TvheadendRecordingException",
            "at.bernhardberger.tvheadend.sdk.media3.testing.TimeshiftTestFixture",
            "at.bernhardberger.tvheadend.sdk.core.TvheadendSession",
            "at.bernhardberger.tvheadend.sdk.core.EpgRepository",
            "at.bernhardberger.tvheadend.sdk.core.DvrRepository",
            "at.bernhardberger.tvheadend.sdk.core.ChannelService",
            // Public extension-property results are not traversed from their receiver by this walk.
            "at.bernhardberger.tvheadend.sdk.core.ChannelMediaKind",
            "at.bernhardberger.tvheadend.sdk.core.DvrRecordingFile",
            "at.bernhardberger.tvheadend.sdk.core.DvrProgressPolicy",
            // Konsist does not resolve these nullable sealed-interface parameters from DVR types.
            "at.bernhardberger.tvheadend.sdk.core.AutorecTime",
            "at.bernhardberger.tvheadend.sdk.core.DvrRetention",
            "at.bernhardberger.tvheadend.sdk.core.DvrRemoval",
            // Konsist does not resolve this nullable property type from the EPG and DVR models.
            "at.bernhardberger.tvheadend.sdk.core.RemoteArtworkUrl",
            "at.bernhardberger.tvheadend.sdk.core.ProgrammeImage",
            "at.bernhardberger.tvheadend.sdk.core.ProgrammeImage.ImageCache",
            "at.bernhardberger.tvheadend.sdk.core.ProgrammeImage.Remote",
            "at.bernhardberger.tvheadend.sdk.testing.ScriptedSubscriptionConnection",
            "at.bernhardberger.tvheadend.sdk.testing.SubscriptionBinaryFixture",
            "at.bernhardberger.tvheadend.sdk.testing.ChannelCatalogFixture",
            "at.bernhardberger.tvheadend.sdk.testing.DvrRecordingFixture",
            "at.bernhardberger.tvheadend.sdk.testing.FakeSessionObservation",
            "at.bernhardberger.tvheadend.sdk.testing.FakeTvheadendSession",
            "at.bernhardberger.tvheadend.sdk.testing.FakeServerProfileStore",
            "at.bernhardberger.tvheadend.sdk.core.SessionGenerationTestAuthority",
            "at.bernhardberger.tvheadend.sdk.core.TvheadendTestResultFactory",
            "at.bernhardberger.tvheadend.sdk.android.TvheadendDiscoveryTestFactory",
            "at.bernhardberger.tvheadend.sdk.core.TvheadendTestingApi",
            "at.bernhardberger.tvheadend.sdk.testing.FakePlaybackApi",
        ).forEach { name -> enqueue(publicTypes[name]) }

        while (pending.isNotEmpty()) {
            val declaration = pending.removeFirst()
            declaration.parents(false)
                .flatMap { parent -> parent.referencedPublicTypes() }
                .forEach(::enqueue)
            declaration.classesAndInterfacesAndObjects(includeNested = false, includeLocal = false)
                .filter(::isEffectivelyPublic)
                .forEach(::enqueue)
            declaration.functions(includeNested = false, includeLocal = false)
                .filter { function -> function.hasPublicOrDefaultModifier }
                .flatMap { function -> function.referencedPublicTypes() }
                .forEach(::enqueue)
            declaration.properties(includeNested = false)
                .filter { property -> property.hasPublicOrDefaultModifier }
                .flatMap { property -> property.referencedPublicTypes() }
                .forEach(::enqueue)
            if (declaration is com.lemonappdev.konsist.api.declaration.KoClassDeclaration) {
                declaration.constructors
                    .filter { constructor -> constructor.hasPublicOrDefaultModifier }
                    .flatMap { constructor -> constructor.referencedPublicTypes() }
                    .forEach(::enqueue)
            }
        }

        assertEquals(emptySet<String>(), publicTypes.keys - reachable)
    }

    private fun assertPublicInfrastructure(
        module: String,
        expected: Set<String>,
        unannotatedCount: Int,
        annotatedOverloadCount: Int = 0,
    ) {
        val source = productionScope(module).files.joinToString("\n") { file -> file.text }
        val declaration = Regex(
            pattern = "^public\\s+(?:(?:data|sealed|value|fun)\\s+)*(?:annotation\\s+class|enum\\s+class|class|interface|object|fun|const\\s+val|val)\\s+(?:[\\w.]+\\.)?(\\w+)",
            option = RegexOption.MULTILINE,
        )
        val actual = declaration.findAll(source).map { match -> match.groupValues[1] }.toSet()
        val annotatedCount = Regex(
            "^@(?:SubscriptionInfrastructureApi|FakePlaybackApi|TvheadendTestingApi|ExperimentalTvheadendApi)" +
                "(?:\\s+@[^\\n]+)*\\s+public",
            RegexOption.MULTILINE,
        )
            .findAll(source)
            .count()

        assertEquals(expected, actual)
        assertEquals(expected.size - unannotatedCount + annotatedOverloadCount, annotatedCount)
    }

    private fun productionScope(module: String) =
        Konsist.scopeFromDirectory("$module/src/main/kotlin")

    private fun isEffectivelyPublic(
        declaration: KoClassAndInterfaceAndObjectDeclaration,
    ): Boolean {
        if (!declaration.hasPublicOrDefaultModifier) return false
        var containing: KoBaseDeclaration? =
            (declaration as KoContainingDeclarationProvider).containingDeclaration
        while (containing is KoVisibilityModifierProvider) {
            if (!containing.hasPublicOrDefaultModifier) return false
            containing = (containing as? KoContainingDeclarationProvider)?.containingDeclaration
        }
        return true
    }

    private fun KoFunctionDeclaration.referencedPublicTypes(): List<KoClassAndInterfaceAndObjectDeclaration> =
        returnType?.referencedPublicTypes().orEmpty() +
            parameters.flatMap { parameter -> parameter.referencedPublicTypes() }

    private fun KoPropertyDeclaration.referencedPublicTypes(): List<KoClassAndInterfaceAndObjectDeclaration> =
        type?.referencedPublicTypes().orEmpty()

    private fun KoConstructorDeclaration.referencedPublicTypes(): List<KoClassAndInterfaceAndObjectDeclaration> =
        parameters.flatMap { parameter -> parameter.referencedPublicTypes() }

    private fun KoParameterDeclaration.referencedPublicTypes(): List<KoClassAndInterfaceAndObjectDeclaration> =
        type.referencedPublicTypes()

    private fun KoSourceDeclarationProvider.referencedPublicTypes(): List<KoClassAndInterfaceAndObjectDeclaration> {
        val sourceType = sourceDeclaration?.toPublicTypeOrNull()?.let(::listOf).orEmpty()
        val typeArguments = (this as? KoTypeArgumentDeclaration)?.typeArguments.orEmpty()
            .flatMap { argument -> argument.referencedPublicTypes() }
        return sourceType + typeArguments
    }

    private fun KoTypeDeclaration.referencedPublicTypes(): List<KoClassAndInterfaceAndObjectDeclaration> =
        (this as KoSourceDeclarationProvider).referencedPublicTypes() +
            typeArguments.orEmpty().flatMap { argument -> argument.referencedPublicTypes() }

    private fun KoDeclarationCastProvider.toPublicTypeOrNull(): KoClassAndInterfaceAndObjectDeclaration? =
        if (isClassOrInterfaceOrObject) asClassOrInterfaceOrObjectDeclaration() else null
}

# SDK module map

Use this map when the owning module or call path is unknown, before broad source
exploration. Supplied paths can be searched directly. Start with the named entry
point and search directly for its callers or tests. Delegate mapping only when a
question still spans an unknown flow after these paths are checked.

| Concern | Owner | Start here |
|---|---|---|
| Session lifecycle and atomic observations | `sdk-core` | `sdk-core/src/main/kotlin/at/bernhardberger/tvheadend/sdk/core/TvheadendSession.kt`, `SessionObservation.kt`, then `session/ConnectionOwner.kt` |
| Channels and tags | `sdk-core` | `ChannelRepository.kt`, then `metadata/ChannelTagReducer.kt` |
| EPG acquisition and reduction | `sdk-core` | `EpgRepository.kt`, `session/EpgWorker.kt`, then `metadata/EpgReducer.kt` |
| DVR state, mutations, progress, and cutpoints | `sdk-core` | `DvrRepository.kt`, `DvrMutations.kt`, `DvrProgress.kt`, and `DvrCutpoints.kt` |
| HTSP mapping | `sdk-core` gateway implementation | `gateway/ProtocolGateway.kt`, then `gateway/htsp/HtspProtocolGateway.kt`; wire defects belong in the HTSP repository |
| Subscription, seek, timeshift, and timestamps | `sdk-playback` | `SubscriptionStateMachine.kt`, `SubscriptionTimestampRebasing.kt`, and `RecordingFileReader.kt` |
| Media3 application boundary | `sdk-media3` | `TvheadendPlaybackCoordinator.kt`, then `PlaybackCoordinatorInternals.kt` |
| Live Media3 source and periods | `sdk-media3` | `TvheadendLiveMediaSource.kt`, `TvheadendLiveMediaPeriod.kt`, and `LiveTimeshiftControls.kt` |
| Recording and growing playback | `sdk-media3` | `TvheadendRecordingDataSource.kt`, `TvheadendGrowingRecordingDataSource.kt`, `GrowingRecordingExtractor.kt`, `GrowingTsExtent.kt`, and `GrowingMatroskaExtent.kt` |
| Decoder and elementary streams | `sdk-media3` | `TvheadendDecoderPolicy.kt`, `ElementaryStreamReaderFactory.kt`, and `SubscriptionElementaryStreamAdapter.kt` |
| Android discovery and connectivity | `sdk-android` | `TvheadendDiscovery.kt` and `TvheadendConnectivity.kt` |
| Server-time estimate and its clock | `sdk-core`, `sdk-android` | `ServerTimeEstimate.kt` and `TvheadendElapsedTimeSource.kt` |
| Profiles, credentials, and artwork | `sdk-android` | `TvheadendServerProfileStore.kt` and `TvheadendArtwork.kt` |
| Persistent metadata and artwork cache | `sdk-core`, `sdk-android` | `docs/persistent-cache-design.md` |
| Consumer fakes and scripted protocol events | `sdk-testing` | `FakeSessionObservation.kt` and `ScriptedSubscriptionConnection.kt` |
| Internal timeshift host fixtures | `sdk-media3` tests | `testing/TimeshiftTestFixture.kt` |
| Video scan-type fixtures and regressions | `sdk-media3` tests | `VideoScanInspectionTest.kt`, `ActualElementaryStreamReaderFixtureTest.kt`, and `sdk-media3/src/androidTest/assets/video-scan/README.md` |
| Published-coordinate contract | `consumer-contract` | `consumer-contract/src/main/kotlin/at/bernhardberger/tvheadend/sdk/consumer/StagedSdkConsumer.kt` |

## Commands and release tooling

- Build and test through the checked-in Gradle wrapper and `AGENTS.md` gates.
  [Ordinary CI](ci.md) documents dependency caching and staging-run isolation.
  This checkout does not bundle `gradle-run`; a sibling workspace is not a build
  prerequisite. Keep diagnostics bounded and do not start concurrent Gradle work.
- Ordinary core tests exclude live EPG/DVR verification regardless of inherited
  credentials. See [offline verification](offline-verification.md) for isolation,
  selection regressions, and the separately authorized live task.
- Use `tools/sdk-device --help` for SDK instrumentation operations. Credential
  provisioning is intentionally outside that tool.
- For releases, follow `AGENTS.md` and `docs/releasing.md`, then use command
  `--help`. Do not read tool implementations unless editing them or diagnosing a
  failure already attributed to the tool.

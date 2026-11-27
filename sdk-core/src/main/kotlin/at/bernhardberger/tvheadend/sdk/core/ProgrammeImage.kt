package at.bernhardberger.tvheadend.sdk.core

/** One typed programme image: Tvheadend image-cache artwork or an absolute HTTP(S) URL. */
public sealed interface ProgrammeImage {
    /** Identifies artwork to load through [ArtworkLoader]. */
    public data class ImageCache(
        /** Identifies the image in Tvheadend's cache. */
        public val artworkId: ArtworkId,
    ) : ProgrammeImage {
        override fun toString(): String = "ProgrammeImage.ImageCache(<redacted>)"
    }

    /** Holds a URL for the application to load. */
    public data class Remote(
        /** Holds the original URL. Do not log it. */
        public val url: RemoteArtworkUrl,
    ) : ProgrammeImage {
        override fun toString(): String = "ProgrammeImage.Remote(<redacted>)"
    }
}

internal fun parseProgrammeImage(value: String?): ProgrammeImage? =
    ArtworkId.parse(value)?.let(ProgrammeImage::ImageCache)
        ?: RemoteArtworkUrl.parse(value)?.let(ProgrammeImage::Remote)

# Wavefold internal identity

The experimental Android branch uses the `app.wavefold.player` source namespace,
including shared UI/resources, JNI entry points, app-owned native targets, and
build configuration. The production and development Android application IDs and
signing identity are unchanged.

Ordinary preferences migrate once, transactionally, without overwriting already
migrated values. Original data remains available for rollback; encrypted
preferences retain their existing storage IDs because the filename participates
in the encryption contract. Previously scheduled workers, pinned home shortcuts,
widgets, and launcher aliases retain compatible identifiers. Existing backup
and enhanced lyric metadata remains readable. Existing remote playback and watch
wire formats retain their compatibility identifiers; these are not product branding.

Upstream copyrights, licenses, third-party identifiers, attribution, and existing
external source endpoints must not be renamed to imply ownership or fabricate
a new Wavefold service. Deprecated provider authentication is not impersonated.

Experimental releases use `vMAJOR.MINOR.PATCH-redesign.N` and must originate
from `re-design`. They are prereleases and are intentionally excluded from
normal Stable and Beta update discovery.

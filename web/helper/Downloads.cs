// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/** Where the starter looks for the small installer are: the files of the matching GitHub release, with a slash at the end. A folder "umbraLUT-looks" next to
    the installer is used first, so it also works without internet. This is the only place with the address: web/build.js reads it too, for the page's
    download button. Change it for every release, and for your own version. */
static class Downloads { public const string Address = "https://github.com/SaltyItalianGuy/umbraLUT/releases/download/v0.19.1/"; }

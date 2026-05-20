# Keep the public PathKit surface so consumers' R8/ProGuard configs don't
# strip the SDK's API. Internal classes (HttpClient etc.) may be obfuscated.

-keep public class dev.pathkit.PathKit { public *; }
-keep public class dev.pathkit.PathKit$* { *; }
-keep public class dev.pathkit.ShareContent { *; }
-keep public class dev.pathkit.ShareResult { *; }
-keep public class dev.pathkit.MatchResult { *; }
-keep public class dev.pathkit.DeepLinkEvent { *; }
-keep public class dev.pathkit.DeepLinkSource { *; }
-keep public class dev.pathkit.PathKitException { *; }
-keep public class dev.pathkit.UniversalLinks { public *; }

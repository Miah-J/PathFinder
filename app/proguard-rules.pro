# R8 keep rules for release and benchmark builds.
#
# Gson reads and writes these classes by their field names, through reflection, so R8 must keep each class with its
# fields and constructors under their own names. Every class Gson touches is listed; nothing else in data/ is kept
# by hand (Room, Retrofit, WorkManager, Navigation and Gson ship their own rules). A class added to Gson's reach must
# be added here, or it breaks only in a minified build.

# Generic field types (List<CareerFamily>, Map<String, OptionShape>) and @SerializedName names.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Model API: request and response of POST /recommend (data/Api.kt)
-keep class ke.ac.strathmore.pathfinder.data.RecommendRequest { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.RecommendResponse { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.ApiRecommendation { <fields>; <init>(...); }

# Study sync: POST /study/sync (data/StudyApi.kt)
-keep class ke.ac.strathmore.pathfinder.data.SyncRequest { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SyncRun { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SyncResult { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SyncFeedback { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SyncResponse { <fields>; <init>(...); }

# Stored in Room as JSON: a run's results and its profile (data/Repository.kt, data/StudySync.kt)
-keep class ke.ac.strathmore.pathfinder.data.Recommendation { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.ProfileSnapshot { <fields>; <init>(...); }

# Asset shapes: careers.json, skill_catalog.json, calibration.json, family_facts.json
-keep class ke.ac.strathmore.pathfinder.data.CareerCatalog$FileShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.CareerFamily { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.Role { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SkillCatalog$FileShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SkillCatalog$CategoryShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.SkillCatalog$OptionShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.Calibration$FileShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.Calibration$BandShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.Calibration$EarlyShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.FamilyFacts$FileShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.FamilyFacts$FamilyShape { <fields>; <init>(...); }
-keep class ke.ac.strathmore.pathfinder.data.FamilyFacts$OptionShape { <fields>; <init>(...); }

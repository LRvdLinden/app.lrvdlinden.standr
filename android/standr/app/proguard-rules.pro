# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class app.lrvdlinden.standr.data.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.lrvdlinden.standr.data.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class app.lrvdlinden.standr.data.** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class app.lrvdlinden.standr.net.** { *; }
-keep,includedescriptorclasses class app.lrvdlinden.standr.net.**$$serializer { *; }

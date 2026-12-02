# regras mínimas: o app não usa reflexão própria; Room gera código via KSP.
# Room: o código gerado é referenciado por reflexão (Class.forName) em RoomDatabase.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

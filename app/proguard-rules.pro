# regras mínimas: o app não usa reflexão própria; Room gera código via KSP.
# Room: o código gerado é referenciado por reflexão (Class.forName) em RoomDatabase.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Registro de erros (Diagnostico): a pilha precisa sair legivel. Mantem arquivo e linha; o nome do arquivo vira "SourceFile"
# (sem vazar caminho) e o numero da linha continua traduzivel com o mapping.txt da versao.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Nomes de classes e membros do proprio app ficam legiveis no registro (o codigo nao tem segredo; o shrink continua).
-keepnames class com.systekna.zion.clientes.** { *; }
